package org.sipster.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Process
import android.util.Log
import org.sipster.domain.RingbackTone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Low-latency 20 ms mono PCM16 audio bridge (8 kHz) between Android's [AudioRecord]/[AudioTrack]
 * and the Rust `sipral` PCM ring buffer, complete with hardware AEC/NS and [AudioDeviceCallback]
 * routing across Earpiece, Speaker, Wired/USB headsets, and Bluetooth SCO/BLE.
 */
class SipAudioEngine(
    context: Context,
    private val pushCapturePcm: (ShortArray) -> Unit,
    private val popPlaybackPcm: (Int) -> ShortArray,
) {
    companion object {
        const val SAMPLE_RATE = 8_000
        const val FRAME_SAMPLES = 160
        private const val TAG = "SipsterAudio"
        private const val CHANNEL_IN = AudioFormat.CHANNEL_IN_MONO
        private const val CHANNEL_OUT = AudioFormat.CHANNEL_OUT_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val guard = Any()

    @Volatile
    private var running = false

    @Volatile
    private var ringbackRunning = false

    @Volatile
    private var muted = false

    @Volatile
    private var audioEffectsEnabled = true

    @Volatile
    private var speakerOn = false

    @Volatile
    private var bluetoothOn = false

    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var recordThread: Thread? = null
    private var trackThread: Thread? = null
    private var ringbackThread: Thread? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    @Volatile
    private var onRouteChanged: (() -> Unit)? = null

    private var deviceCallbackRegistered = false
    private val knownWiredOrUsbIds = mutableSetOf<Int>()

    @Volatile
    private var rxRecentEnv = 0f

    private var txEchoGain = 1f

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val notify: Boolean
            synchronized(guard) {
                var newWired = false
                var newBt = false
                for (device in addedDevices) {
                    if (device.isSink &&
                        isWiredOrUsbOutput(device.type) &&
                        knownWiredOrUsbIds.add(device.id)
                    ) {
                        newWired = true
                    }
                    if (isBluetoothCommDevice(device.type)) {
                        newBt = true
                    }
                }
                if (newWired) {
                    speakerOn = false
                    bluetoothOn = false
                    if (isAudioRouteActive()) applyCommunicationDevice()
                }
                notify = newWired || newBt
            }
            if (notify) onRouteChanged?.invoke()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val notify: Boolean
            synchronized(guard) {
                var removedWired = false
                var removedBt = false
                for (device in removedDevices) {
                    val wasKnown = knownWiredOrUsbIds.remove(device.id)
                    if (wasKnown || (device.isSink && isWiredOrUsbOutput(device.type))) {
                        removedWired = true
                    }
                    if (isBluetoothCommDevice(device.type)) {
                        removedBt = true
                    }
                }
                if (removedBt && !hasBluetoothHeadsetLocked()) {
                    bluetoothOn = false
                }
                if ((removedWired || removedBt) && isAudioRouteActive()) {
                    applyCommunicationDevice()
                }
                notify = removedWired || removedBt
            }
            if (notify) onRouteChanged?.invoke()
        }
    }

    fun setOnRouteChangedListener(listener: (() -> Unit)?) {
        onRouteChanged = listener
    }

    /** Starts playing the local ringback ("boop-boop") tone through the active call output route. */
    fun startRingback() {
        synchronized(guard) {
            if (running || ringbackRunning) return
            ringbackRunning = true
            try {
                requestCallAudioFocus()
                @Suppress("DEPRECATION")
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                registerDeviceCallback()
                applyCommunicationDevice()
                createTrack()
                val output = track
                if (output == null) {
                    ringbackRunning = false
                    releaseTrack()
                    return
                }
                startRingbackThread(output)
            } catch (error: Exception) {
                Log.w(TAG, "ringback start failed: ${error.message}")
                ringbackRunning = false
                releaseTrack()
            }
        }
    }

    /** Stops the local ringback tone if active. */
    fun stopRingback() {
        synchronized(guard) {
            stopRingbackLocked()
        }
    }

    /** Enters `MODE_IN_COMMUNICATION`, requests audio focus, and starts capture/playback loops. */
    fun start() {
        synchronized(guard) {
            if (running) return
            stopRingbackLocked()
            if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "RECORD_AUDIO permission not granted; skipping audio start")
                return
            }
            running = true
            rxRecentEnv = 0f
            txEchoGain = 1f
            try {
                requestCallAudioFocus()
                @Suppress("DEPRECATION")
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                registerDeviceCallback()
                applyCommunicationDevice()
                createTrack()
                createRecord()
                if (record == null || track == null) {
                    running = false
                    releaseRecord()
                    releaseTrack()
                    return
                }
                startThreads()
            } catch (error: Exception) {
                Log.w(TAG, "audio start failed: ${error.message}")
                running = false
                releaseRecord()
                releaseTrack()
            }
        }
    }

    /** Stops the audio I/O loops while preserving communication mode until [release]. */
    fun stop() {
        synchronized(guard) {
            stopRingbackLocked()
            running = false
            rxRecentEnv = 0f
            txEchoGain = 1f
            stopThreads()
            releaseRecord()
            releaseTrack()
        }
    }

    /** Full teardown: stops threads, clears communication device, abandons focus, restores normal mode. */
    fun release() {
        synchronized(guard) {
            stopRingbackLocked()
            running = false
            rxRecentEnv = 0f
            txEchoGain = 1f
            stopThreads()
            releaseRecord()
            releaseTrack()
            muted = false
            speakerOn = false
            bluetoothOn = false
            runCatching { restoreNormalMode() }
                .onFailure { Log.w(TAG, "audio release failed: ${it.message}") }
        }
    }

    fun setSpeaker(on: Boolean) {
        synchronized(guard) {
            speakerOn = on
            if (on) bluetoothOn = false
            if (isAudioRouteActive()) applyCommunicationDevice()
        }
    }

    fun isSpeakerOn(): Boolean = speakerOn

    fun setBluetooth(on: Boolean) {
        synchronized(guard) {
            bluetoothOn = on
            if (on) speakerOn = false
            if (isAudioRouteActive()) applyCommunicationDevice()
        }
    }

    fun isBluetoothOn(): Boolean = bluetoothOn

    fun hasBluetoothHeadset(): Boolean = synchronized(guard) {
        hasBluetoothHeadsetLocked()
    }

    fun applyPreferredOutputDevice(outputId: String?) {
        when (outputId?.lowercase()) {
            "speaker" -> setSpeaker(true)
            "bluetooth" -> setBluetooth(true)
            "earpiece" -> synchronized(guard) {
                speakerOn = false
                bluetoothOn = false
                if (isAudioRouteActive()) applyCommunicationDevice()
            }
            else -> synchronized(guard) {
                if (hasBluetoothHeadsetLocked() && !speakerOn) {
                    bluetoothOn = false
                }
                if (isAudioRouteActive()) applyCommunicationDevice()
            }
        }
    }

    fun setMuted(muted: Boolean) {
        this.muted = muted
    }

    fun setAudioEffectsEnabled(enabled: Boolean) {
        synchronized(guard) {
            audioEffectsEnabled = enabled
            if (enabled && running && echoCanceler == null && noiseSuppressor == null) {
                val sessionId = record?.audioSessionId ?: 0
                if (sessionId != 0) attachEffects(sessionId)
            }
            runCatching { echoCanceler?.enabled = enabled }
            runCatching { noiseSuppressor?.enabled = enabled }
        }
    }

    private fun hasBluetoothHeadsetLocked(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.availableCommunicationDevices.any { isBluetoothCommDevice(it.type) }
        } else {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                isBluetoothCommDevice(it.type)
            }
        }

    private fun isWiredOrUsbOutput(type: Int): Boolean =
        type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES

    private fun isBluetoothCommDevice(type: Int): Boolean =
        type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                type == AudioDeviceInfo.TYPE_BLE_HEADSET)

    private fun registerDeviceCallback() {
        if (deviceCallbackRegistered) return
        knownWiredOrUsbIds.clear()
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.isSink && isWiredOrUsbOutput(it.type) }
            .mapTo(knownWiredOrUsbIds) { it.id }
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        deviceCallbackRegistered = true
    }

    private fun unregisterDeviceCallback() {
        if (!deviceCallbackRegistered) return
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
        knownWiredOrUsbIds.clear()
        deviceCallbackRegistered = false
    }

    private fun createRecord() {
        val buffer = recordBufferSize(AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_IN, ENCODING))
        val created = try {
            @SuppressLint("MissingPermission")
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                CHANNEL_IN,
                ENCODING,
                buffer,
            )
        } catch (error: Exception) {
            Log.w(TAG, "AudioRecord unavailable: ${error.message}")
            null
        }
        if (created == null || created.state != AudioRecord.STATE_INITIALIZED) {
            created?.release()
            running = false
            return
        }
        record = created
        attachEffects(created.audioSessionId)
    }

    private fun createTrack() {
        val buffer = bufferSize(AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_OUT, ENCODING))
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val created = try {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(ENCODING)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(CHANNEL_OUT)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(buffer)
                .build()
        } catch (error: Exception) {
            Log.w(TAG, "AudioTrack unavailable: ${error.message}")
            null
        }
        if (created == null || created.state != AudioTrack.STATE_INITIALIZED) {
            created?.release()
            running = false
            return
        }
        track = created
    }

    private fun bufferSize(minimum: Int): Int =
        max(if (minimum > 0) minimum else 0, FRAME_SAMPLES * 2 * 4)

    private fun recordBufferSize(minimum: Int): Int =
        max(if (minimum > 0) minimum else 0, FRAME_SAMPLES * 2 * 8)

    private fun attachEffects(sessionId: Int) {
        if (sessionId == 0 || !audioEffectsEnabled) return
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply {
                    enabled = audioEffectsEnabled
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply {
                    enabled = audioEffectsEnabled
                }
            }
        }.onFailure { error ->
            Log.w(TAG, "audio effects unavailable: ${error.message}")
        }
    }

    private fun isAudioRouteActive(): Boolean = running || ringbackRunning

    private fun requestCallAudioFocus() {
        if (audioFocusRequest != null) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setAcceptsDelayedFocusGain(false)
            .build()
        audioFocusRequest = req
        audioManager.requestAudioFocus(req)
    }

    private fun abandonCallAudioFocus() {
        audioFocusRequest?.let { req ->
            audioManager.abandonAudioFocusRequest(req)
        }
        audioFocusRequest = null
    }

    private fun startRingbackThread(output: AudioTrack) {
        ringbackThread = object : Thread("sipster-ringback") {
            override fun run() {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                val frame = ShortArray(FRAME_SAMPLES)
                var sampleOffset = 0L
                try {
                    RingbackTone.fillFrame(frame, sampleOffset, SAMPLE_RATE)
                    sampleOffset += FRAME_SAMPLES
                    output.write(frame, 0, FRAME_SAMPLES)
                    output.play()
                } catch (error: Exception) {
                    Log.w(TAG, "Ringback AudioTrack play failed: ${error.message}")
                    return
                }

                while (ringbackRunning) {
                    RingbackTone.fillFrame(frame, sampleOffset, SAMPLE_RATE)
                    sampleOffset += FRAME_SAMPLES
                    try {
                        val written = output.write(frame, 0, FRAME_SAMPLES)
                        if (written < 0) break
                    } catch (_: Exception) {
                        break
                    }
                }
                runCatching {
                    output.pause()
                    output.flush()
                }
            }
        }.also { it.start() }
    }

    private fun stopRingbackLocked() {
        if (!ringbackRunning && ringbackThread == null) return
        ringbackRunning = false
        runCatching {
            track?.pause()
            track?.flush()
        }
        runCatching { ringbackThread?.join(500) }
        ringbackThread = null
        releaseTrack()
    }

    private fun startThreads() {
        val input = record ?: return
        val output = track ?: return
        val playbackReady = CountDownLatch(1)

        trackThread = object : Thread("sipster-rx") {
            override fun run() {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
                val silence = ShortArray(FRAME_SAMPLES)
                try {
                    repeat(3) {
                        output.write(silence, 0, FRAME_SAMPLES)
                    }
                    output.play()
                } catch (error: Exception) {
                    Log.w(TAG, "AudioTrack play failed: ${error.message}")
                    return
                } finally {
                    playbackReady.countDown()
                }

                while (running) {
                    val frame = try {
                        popPlaybackPcm(FRAME_SAMPLES)
                    } catch (_: Exception) {
                        silence
                    }
                    try {
                        if (frame.isNotEmpty()) {
                            val rxRms = frameRms(frame, frame.size)
                            rxRecentEnv = max(rxRms, rxRecentEnv * 0.82f)
                            output.write(frame, 0, frame.size)
                        } else {
                            rxRecentEnv *= 0.82f
                            output.write(silence, 0, FRAME_SAMPLES)
                        }
                    } catch (_: Exception) {
                        break
                    }
                }
                runCatching {
                    output.pause()
                    output.flush()
                }
            }
        }.also { it.start() }

        recordThread = object : Thread("sipster-tx") {
            override fun run() {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
                val frame = ShortArray(FRAME_SAMPLES)
                val silenceTx = ShortArray(FRAME_SAMPLES)
                runCatching { playbackReady.await(200, TimeUnit.MILLISECONDS) }
                try {
                    input.startRecording()
                } catch (error: Exception) {
                    Log.w(TAG, "AudioRecord start failed: ${error.message}")
                    return
                }

                while (running) {
                    val read = try {
                        input.read(frame, 0, FRAME_SAMPLES)
                    } catch (_: Exception) {
                        -1
                    }
                    if (read > 0) {
                        if (muted) {
                            pushCapturePcm(silenceTx)
                        } else {
                            if (speakerOn && audioEffectsEnabled && echoCanceler?.enabled != true) {
                                val txRms = frameRms(frame, read)
                                val rxEnv = rxRecentEnv
                                val targetGain = if (rxEnv > 500f && txRms < rxEnv * 0.28f && txRms < 1800f) {
                                    0.12f
                                } else {
                                    1.0f
                                }
                                for (i in 0 until read) {
                                    txEchoGain += (targetGain - txEchoGain) * 0.06f
                                    if (txEchoGain < 0.999f) {
                                        frame[i] = (frame[i] * txEchoGain).toInt()
                                            .coerceIn(-32768, 32767)
                                            .toShort()
                                    }
                                }
                            } else {
                                txEchoGain = 1f
                            }
                            if (read == FRAME_SAMPLES) {
                                pushCapturePcm(frame)
                            } else {
                                pushCapturePcm(frame.copyOf(read))
                            }
                        }
                    } else if (read < 0) {
                        break
                    }
                }
                runCatching { input.stop() }
            }
        }.also { it.start() }
    }

    private fun stopThreads() {
        running = false
        runCatching { record?.stop() }
        runCatching {
            track?.pause()
            track?.flush()
        }
        runCatching { recordThread?.join(500) }
        runCatching { trackThread?.join(500) }
        recordThread = null
        trackThread = null
    }

    private fun releaseRecord() {
        runCatching { echoCanceler?.release() }
        runCatching { noiseSuppressor?.release() }
        echoCanceler = null
        noiseSuppressor = null
        runCatching { record?.release() }
        record = null
    }

    private fun releaseTrack() {
        runCatching { track?.release() }
        track = null
    }

    private fun applyCommunicationDevice() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = audioManager.availableCommunicationDevices
            val btDevice = if (bluetoothOn) {
                devices.firstOrNull { isBluetoothCommDevice(it.type) }
            } else {
                null
            }
            val speakerDevice = if (btDevice == null && speakerOn) {
                devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            } else {
                null
            }
            if (btDevice != null) {
                audioManager.setCommunicationDevice(btDevice)
                return
            }
            if (speakerDevice != null) {
                audioManager.setCommunicationDevice(speakerDevice)
                return
            }
            val wiredPriority = intArrayOf(
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            )
            var wiredDevice: AudioDeviceInfo? = null
            for (type in wiredPriority) {
                wiredDevice = devices.firstOrNull { it.type == type }
                if (wiredDevice != null) break
            }
            if (wiredDevice != null) {
                if (!audioManager.setCommunicationDevice(wiredDevice)) {
                    audioManager.clearCommunicationDevice()
                }
            } else if (audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                    .any { it.isSink && isWiredOrUsbOutput(it.type) }
            ) {
                audioManager.clearCommunicationDevice()
            } else {
                val earpiece = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                if (earpiece != null) {
                    audioManager.setCommunicationDevice(earpiece)
                }
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerOn
            if (bluetoothOn) {
                @Suppress("DEPRECATION")
                runCatching {
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                }
            } else {
                @Suppress("DEPRECATION")
                runCatching {
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                }
            }
        }
    }

    private fun frameRms(samples: ShortArray, len: Int): Float {
        if (len <= 0) return 0f
        var sumSq = 0.0
        for (i in 0 until len) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        return sqrt(sumSq / len).toFloat()
    }

    private fun restoreNormalMode() {
        unregisterDeviceCallback()
        abandonCallAudioFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        } else {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
        }
        @Suppress("DEPRECATION")
        audioManager.mode = AudioManager.MODE_NORMAL
    }
}
