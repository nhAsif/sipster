package org.sipster.platform

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import org.sipster.domain.ProximityWakeLockPolicy
import org.sipster.domain.SipCallPhase

/**
 * Thread-safe manager for CPU, Wi-Fi, incoming screen wake, and proximity screen-off wake locks
 * used during SIP registration and voice calls.
 */
class SipWakeLockManager(private val context: Context) {

    companion object {
        private const val TAG = "SipWakeLockManager"
        const val DEFAULT_CALL_WAKELOCK_TIMEOUT_MS = 30 * 60 * 1000L
        const val DEFAULT_PROXIMITY_TIMEOUT_MS = 60 * 60 * 1000L
        const val DEFAULT_REGISTRATION_TIMEOUT_MS = 20_000L
        const val DEFAULT_INCOMING_CPU_TIMEOUT_MS = 20_000L
        const val DEFAULT_INCOMING_SCREEN_TIMEOUT_MS = 10_000L
    }

    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var proximityWakeLock: PowerManager.WakeLock? = null
    private var incomingWakeLock: PowerManager.WakeLock? = null
    private var incomingScreenWakeLock: PowerManager.WakeLock? = null
    private var regWakeLock: PowerManager.WakeLock? = null

    @Synchronized
    fun acquireCallWakeLocks(
        acquireWifi: Boolean = true,
        timeoutMs: Long = DEFAULT_CALL_WAKELOCK_TIMEOUT_MS,
    ) {
        try {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            val wl = cpuWakeLock ?: pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "SIPster:cpu_call",
            ).apply {
                setReferenceCounted(false)
            }.also { cpuWakeLock = it }
            wl.acquire(timeoutMs)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to acquire call CPU wake lock", e)
        }

        if (acquireWifi) {
            try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                if (wm != null) {
                    val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                    } else {
                        @Suppress("DEPRECATION")
                        WifiManager.WIFI_MODE_FULL_HIGH_PERF
                    }
                    val wfl = wifiLock ?: wm.createWifiLock(lockMode, "SIPster:wifi_call").apply {
                        setReferenceCounted(false)
                    }.also { wifiLock = it }
                    if (!wfl.isHeld) {
                        wfl.acquire()
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to acquire call Wi-Fi lock", e)
            }
        }
    }

    @Synchronized
    fun acquireRegistrationWakeLock(timeoutMs: Long = DEFAULT_REGISTRATION_TIMEOUT_MS) {
        try {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            val wl = regWakeLock ?: pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "SIPster:sip_reg",
            ).apply {
                setReferenceCounted(false)
            }.also { regWakeLock = it }
            wl.acquire(timeoutMs)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to acquire registration wake lock", e)
        }
    }

    @Synchronized
    fun releaseRegistrationWakeLock() {
        try {
            regWakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        regWakeLock = null
    }

    @Synchronized
    fun acquireWakeLockForIncoming() {
        try {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            val inWl = incomingWakeLock ?: pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "SIPster:cpu_incoming",
            ).apply {
                setReferenceCounted(false)
            }.also { incomingWakeLock = it }
            inWl.acquire(DEFAULT_INCOMING_CPU_TIMEOUT_MS)

            if (!pm.isInteractive && incomingScreenWakeLock?.isHeld != true) {
                @Suppress("DEPRECATION")
                incomingScreenWakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                    "SIPster:incoming_call_wake",
                ).apply {
                    setReferenceCounted(false)
                    acquire(DEFAULT_INCOMING_SCREEN_TIMEOUT_MS)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to acquire incoming wake lock", e)
        }
    }

    @Synchronized
    fun acquireProximityWakeLock(timeoutMs: Long = DEFAULT_PROXIMITY_TIMEOUT_MS) {
        if (proximityWakeLock?.isHeld == true) return
        try {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                return
            }
            proximityWakeLock = pm.newWakeLock(
                PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                "SIPster:proximity_call",
            ).apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to acquire proximity wake lock", e)
        }
    }

    @Synchronized
    fun releaseProximityWakeLock() {
        try {
            proximityWakeLock?.let { if (it.isHeld) it.release() }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to release proximity wake lock", e)
        }
        proximityWakeLock = null
    }

    /**
     * Synchronizes call CPU/Wi-Fi and proximity screen-off wake locks with the current call phase
     * and audio output route.
     */
    @Synchronized
    fun updateForCall(
        phase: SipCallPhase,
        isSpeakerOn: Boolean,
        isBluetoothOn: Boolean,
        isWiredHeadsetConnected: Boolean = false,
    ) {
        if (!ProximityWakeLockPolicy.shouldHoldCallCpuWakeLock(phase)) {
            releaseCallWakeLocks()
            return
        }
        if (phase == SipCallPhase.INCOMING) {
            acquireWakeLockForIncoming()
        } else {
            acquireCallWakeLocks(acquireWifi = true)
        }
        if (ProximityWakeLockPolicy.shouldHoldProximityWakeLock(
                phase = phase,
                isSpeakerOn = isSpeakerOn,
                isBluetoothOn = isBluetoothOn,
                isWiredHeadsetConnected = isWiredHeadsetConnected,
            )
        ) {
            acquireProximityWakeLock()
        } else {
            releaseProximityWakeLock()
        }
    }

    @Synchronized
    fun releaseCallWakeLocks() {
        try {
            cpuWakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        cpuWakeLock = null

        try {
            wifiLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        wifiLock = null

        try {
            incomingWakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        incomingWakeLock = null

        try {
            incomingScreenWakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        incomingScreenWakeLock = null

        releaseProximityWakeLock()
    }

    @Synchronized
    fun releaseAll() {
        releaseCallWakeLocks()
        releaseRegistrationWakeLock()
    }
}
