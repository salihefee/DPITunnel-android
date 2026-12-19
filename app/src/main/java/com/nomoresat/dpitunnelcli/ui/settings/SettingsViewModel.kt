package com.nomoresat.dpitunnelcli.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nomoresat.dpitunnelcli.BuildConfig
import com.nomoresat.dpitunnelcli.data.usecases.DaemonUseCase
import com.nomoresat.dpitunnelcli.data.usecases.LoadCustomIPsUseCase
import com.nomoresat.dpitunnelcli.data.usecases.SettingsUseCase
import com.nomoresat.dpitunnelcli.domain.entities.ProxyMode
import com.nomoresat.dpitunnelcli.domain.usecases.DaemonState
import com.nomoresat.dpitunnelcli.utils.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsState(
    val startOnBoot: Boolean = false,
    val proxyMode: ProxyMode = Constants.DPITUNNEL_DEFAULT_PROXY_MODE,
    val systemWide: Boolean = true,
    val proxifiedApps: Int = 0,
    val ip: String? = null,
    val port: Int = Constants.DPITUNNEL_DEFAULT_PORT,
    val customIPs: Int = 0,
    val customCa: Boolean = false,
    val hasImportedCa: Boolean = false,
    val tunnelRunning: Boolean = false,
    val version: String = BuildConfig.VERSION_NAME,
)

sealed interface SettingsEvent {
    data object CaImported : SettingsEvent
    data object ImportFailed : SettingsEvent
}

class SettingsViewModel(context: Context) : ViewModel() {
    private val appContext = context.applicationContext
    private val settings = SettingsUseCase(appContext)
    private val loadCustomIPsUseCase = LoadCustomIPsUseCase(appContext)
    private val daemonUseCase = DaemonUseCase(
        appContext.applicationInfo.nativeLibraryDir + '/' + Constants.DPITUNNEL_BINARY_NAME,
        Constants.DPITUNNEL_DAEMON_PID_FILE
    )

    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state

    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        refresh()
        viewModelScope.launch { settings.changes.collect { refresh() } }
    }

    /** Re-reads everything, including what other screens may have changed. */
    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            daemonUseCase.check()
            val running = daemonUseCase.daemonState.value == DaemonState.Running
            _state.update {
                it.copy(
                    startOnBoot = settings.getStartOnBoot(),
                    proxyMode = settings.getProxyMode() ?: Constants.DPITUNNEL_DEFAULT_PROXY_MODE,
                    systemWide = settings.getSystemWide(),
                    proxifiedApps = settings.getProxifiedApps().size,
                    ip = settings.getIP(),
                    port = settings.getPort() ?: Constants.DPITUNNEL_DEFAULT_PORT,
                    customIPs = loadCustomIPsUseCase.load().size,
                    customCa = settings.getCustomCABundle(),
                    hasImportedCa = settings.hasImportedCABundle(),
                    tunnelRunning = running,
                )
            }
        }
    }

    fun setStartOnBoot(value: Boolean) = settings.setStartOnBoot(value)
    fun setProxyMode(value: ProxyMode) = settings.setProxyMode(value)
    fun setSystemWide(value: Boolean) = settings.setSystemWide(value)
    fun setCustomCa(value: Boolean) = settings.setCustomCABundle(value)

    fun setAddress(ip: String?, port: Int) {
        settings.setIP(ip)
        settings.setPort(port)
    }

    fun importCa(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes == null || bytes.isEmpty()) {
                _events.send(SettingsEvent.ImportFailed)
                return@launch
            }
            settings.importCABundle(bytes)
            _events.send(SettingsEvent.CaImported)
            refresh()
        }
    }
}
