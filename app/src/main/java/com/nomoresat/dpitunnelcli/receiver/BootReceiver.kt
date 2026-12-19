package com.nomoresat.dpitunnelcli.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import com.nomoresat.dpitunnelcli.cli.CliDaemon
import com.nomoresat.dpitunnelcli.data.usecases.*
import com.nomoresat.dpitunnelcli.domain.usecases.DaemonState
import com.nomoresat.dpitunnelcli.utils.Constants
import com.nomoresat.dpitunnelcli.utils.goAsync

class BootReceiver: BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        // The receiver is exported, so ignore anything other than the boot broadcasts it is declared for
        if (intent?.action !in BOOT_ACTIONS)
            return
        context?.let {
            goAsync(GlobalScope, Dispatchers.IO) {
                val daemonUseCase = DaemonUseCase(context.applicationInfo.nativeLibraryDir + '/' + Constants.DPITUNNEL_BINARY_NAME,
                    Constants.DPITUNNEL_DAEMON_PID_FILE)
                val fetchAllProfilesUseCase = FetchAllProfilesUseCase(context)
                val settingsUseCase = SettingsUseCase(context)
                val proxyUseCase = ProxyUseCase(context)
                // Nothing runs right after boot: firewall rules are gone, but the record of them and
                // Android's global HTTP proxy setting survive a reboot. Clear both before starting.
                proxyUseCase.sync(daemonRunning = false)
                if (settingsUseCase.getStartOnBoot()) {
                    daemonUseCase.start(
                        CliDaemon.PersistentOptions.fromSettings(settingsUseCase),
                        fetchAllProfilesUseCase.fetch()
                    )
                    // Check is daemon started
                    var isStarted = false
                    withTimeoutOrNull(2000) {
                        while (true) {
                            daemonUseCase.check()
                            if (daemonUseCase.daemonState.value == DaemonState.Running) {
                                isStarted = true
                                break
                            }
                            delay(500)
                        }
                    }
                    proxyUseCase.sync(daemonRunning = isStarted)
                }
            }
        }
    }

    companion object {
        private val BOOT_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.ACTION_BOOT_COMPLETED",
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )
    }
}
