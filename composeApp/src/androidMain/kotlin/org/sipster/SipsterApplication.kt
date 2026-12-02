package org.sipster

import android.app.Application
import org.sipster.platform.SipRuntime

/**
 * Application entrypoint initializing [SipRuntime] once for the process so incoming calls,
 * Telecom callbacks, and notification actions work even before an Activity starts.
 */
class SipsterApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        SipRuntime.getOrInit(this)
    }
}
