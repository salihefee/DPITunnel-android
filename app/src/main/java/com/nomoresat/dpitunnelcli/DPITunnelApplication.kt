package com.nomoresat.dpitunnelcli

import android.app.Application
import com.topjohnwu.superuser.Shell

class DPITunnelApplication : Application() {
    companion object {
        init {
            // Must run before any shell is created; Application's static init covers the
            // activity, the boot receiver and the quick settings tile alike.
            Shell.setDefaultBuilder(
                Shell.Builder.create().setTimeout(10)
            )
        }
    }
}
