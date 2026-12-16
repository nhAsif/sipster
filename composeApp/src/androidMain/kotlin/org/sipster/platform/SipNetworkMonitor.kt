package org.sipster.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.Executors

/**
 * Watches Android's default network via [ConnectivityManager.registerDefaultNetworkCallback]
 * and triggers a debounced SIP/RTP socket rebind + re-registration off the main thread when
 * the underlying network switches (e.g. Wi-Fi <-> cellular) or recovers after loss.
 */
object SipNetworkMonitor {

    private const val TAG = "SipNetworkMonitor"
    private const val DEBOUNCE_MS = 1_500L

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "sipster-network")
    }
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var onNetworkChangedCallback: (() -> Unit)? = null

    @Volatile
    private var isRegisteredCheck: (() -> Boolean)? = null

    private val debounce = Runnable {
        pending = false
        val cb = onNetworkChangedCallback ?: return@Runnable
        executor.execute { cb.invoke() }
    }

    private var manager: ConnectivityManager? = null
    private var callback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var activeNetwork: Network? = null

    @Volatile
    private var seenInitial = false

    @Volatile
    private var pending = false

    fun start(
        context: Context,
        isRegistered: () -> Boolean = { false },
        onNetworkChanged: () -> Unit,
    ) {
        isRegisteredCheck = isRegistered
        onNetworkChangedCallback = onNetworkChanged
        if (callback != null) return

        val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val previous = activeNetwork
                activeNetwork = network
                if (!seenInitial) {
                    seenInitial = true
                    // An offline launch may have failed before this callback;
                    // register/rebind as soon as connectivity appears.
                    if (isRegisteredCheck?.invoke() == false) {
                        schedule()
                    }
                    return
                }
                if (previous != network) {
                    schedule()
                }
            }

            override fun onLost(network: Network) {
                if (activeNetwork == network) {
                    activeNetwork = null
                    schedule()
                }
            }
        }

        try {
            cm.registerDefaultNetworkCallback(networkCallback)
            this.manager = cm
            this.callback = networkCallback
        } catch (error: Exception) {
            Log.w(TAG, "network callback unavailable: ${error.message}")
        }
    }

    fun stop() {
        activeNetwork = null
        seenInitial = false
        handler.removeCallbacks(debounce)
        pending = false
        onNetworkChangedCallback = null
        isRegisteredCheck = null
        val cb = this.callback ?: return
        runCatching { manager?.unregisterNetworkCallback(cb) }
        this.callback = null
        this.manager = null
    }

    /** True when the system currently has a validated internet connection. */
    fun hasValidatedInternet(): Boolean {
        val cm = manager ?: return false
        val current = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(current) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun schedule() {
        if (pending) return
        pending = true
        handler.postDelayed(debounce, DEBOUNCE_MS)
    }
}
