package com.nomoresat.dpitunnelcli.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nomoresat.dpitunnelcli.cli.CliDaemon
import com.nomoresat.dpitunnelcli.data.usecases.DaemonUseCase
import com.nomoresat.dpitunnelcli.data.usecases.FetchAllProfilesUseCase
import com.nomoresat.dpitunnelcli.data.usecases.ProxyUseCase
import com.nomoresat.dpitunnelcli.data.usecases.SettingsUseCase
import com.nomoresat.dpitunnelcli.domain.entities.Profile
import com.nomoresat.dpitunnelcli.domain.entities.ProxyMode
import com.nomoresat.dpitunnelcli.domain.usecases.DaemonState
import com.nomoresat.dpitunnelcli.utils.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class TunnelStatus { CHECKING, STOPPED, STARTING, RUNNING, STOPPING }

data class HomeState(
    val status: TunnelStatus = TunnelStatus.CHECKING,
    val proxyMode: ProxyMode = Constants.DPITUNNEL_DEFAULT_PROXY_MODE,
    val systemWide: Boolean = true,
    val address: String = "",
    val proxifiedApps: Int = 0,
    val profileCount: Int = 0,
    val networkProfiles: Int = 0,
    val hasDefault: Boolean = false,
    /** The running tunnel uses settings or profiles that have changed since it started. */
    val needsRestart: Boolean = false,
    /** The profile the running tunnel uses right now, if it reports one. */
    val active: ActiveProfile? = null,
) {
    val hasUsableProfile get() = hasDefault || networkProfiles > 0
    val busy get() = status == TunnelStatus.STARTING || status == TunnelStatus.STOPPING || status == TunnelStatus.CHECKING
}

/**
 * The profile in use: [profile] is the saved profile it matches, null if it was deleted or
 * renamed since the tunnel started, in which case [name] is what the tunnel calls it. [network]
 * is the network it was chosen for, null when the tunnel found none.
 */
data class ActiveProfile(val profile: Profile?, val name: String, val network: String?)

sealed interface HomeEvent {
    data object StartFailed : HomeEvent
}

class HomeViewModel(context: Context) : ViewModel() {
    private val appContext = context.applicationContext
    private val daemonUseCase = DaemonUseCase(
        appContext.applicationInfo.nativeLibraryDir + '/' + Constants.DPITUNNEL_BINARY_NAME,
        Constants.DPITUNNEL_DAEMON_PID_FILE
    )
    private val settingsUseCase = SettingsUseCase(appContext)
    private val fetchAllProfilesUseCase = FetchAllProfilesUseCase(appContext)
    private val proxyUseCase = ProxyUseCase(appContext)

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state

    private val _events = Channel<HomeEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** Serialises start, stop and status checks so they never interleave. */
    private val daemonMutex = Mutex()
    private var profiles: List<Profile> = emptyList()

    init {
        viewModelScope.launch {
            fetchAllProfilesUseCase.fetchFlow().collect {
                profiles = it
                refreshSummary()
            }
        }
        viewModelScope.launch {
            settingsUseCase.changes.collect { refreshSummary() }
        }
    }

    /** Keeps the status current while the screen is visible. Cancel to stop. */
    suspend fun monitor() {
        while (true) {
            daemonMutex.withLock { check() }
            delay(POLL_INTERVAL_MS)
        }
    }

    fun toggle() {
        when (_state.value.status) {
            TunnelStatus.RUNNING -> stop()
            TunnelStatus.STOPPED -> start()
            else -> {}
        }
    }

    fun restart() {
        viewModelScope.launch {
            daemonMutex.withLock {
                stopLocked()
                startLocked()
            }
        }
    }

    private fun start() {
        viewModelScope.launch { daemonMutex.withLock { startLocked() } }
    }

    private fun stop() {
        viewModelScope.launch { daemonMutex.withLock { stopLocked() } }
    }

    private suspend fun startLocked() = withContext(Dispatchers.IO) {
        if (!_state.value.hasUsableProfile) return@withContext
        _state.update { it.copy(status = TunnelStatus.STARTING) }
        daemonUseCase.start(CliDaemon.PersistentOptions.fromSettings(settingsUseCase), profiles)
        if (!waitFor(DaemonState.Running)) {
            _events.send(HomeEvent.StartFailed)
        }
        check()
    }

    private suspend fun stopLocked() = withContext(Dispatchers.IO) {
        _state.update { it.copy(status = TunnelStatus.STOPPING) }
        daemonUseCase.stop()
        waitFor(DaemonState.Stopped)
        check()
    }

    private suspend fun waitFor(target: DaemonState): Boolean {
        repeat(WAIT_STEPS) {
            daemonUseCase.check()
            if (daemonUseCase.daemonState.value == target) return true
            delay(WAIT_STEP_MS)
        }
        return false
    }

    /** Reads the daemon state, keeps the system proxy in step with it and updates the UI. */
    private suspend fun check() = withContext(Dispatchers.IO) {
        daemonUseCase.check()
        val running = daemonUseCase.daemonState.value == DaemonState.Running
        proxyUseCase.sync(daemonRunning = running)
        val needsRestart = running && (
            daemonUseCase.isRunningWith(
                daemonUseCase.commandLine(CliDaemon.PersistentOptions.fromSettings(settingsUseCase), profiles)
            ) == false || !proxyUseCase.isUpToDate()
        )
        val active = if (running) daemonUseCase.activeProfile()?.let { reported ->
            val match = if (reported.name == CliDaemon.DEFAULT_PROFILE_NAME) profiles.firstOrNull { p -> p.default }
            else profiles.firstOrNull { p -> !p.default && p.name == reported.name }
            ActiveProfile(match, reported.name, reported.network)
        } else null
        _state.update {
            it.copy(
                active = active,
                status = when (daemonUseCase.daemonState.value) {
                    DaemonState.Running -> TunnelStatus.RUNNING
                    DaemonState.Loading -> TunnelStatus.CHECKING
                    else -> TunnelStatus.STOPPED
                },
                needsRestart = needsRestart,
            )
        }
    }

    private fun refreshSummary() {
        val ip = settingsUseCase.getIP()
        val port = settingsUseCase.getPort() ?: Constants.DPITUNNEL_DEFAULT_PORT
        _state.update {
            it.copy(
                proxyMode = settingsUseCase.getProxyMode() ?: Constants.DPITUNNEL_DEFAULT_PROXY_MODE,
                systemWide = settingsUseCase.getSystemWide(),
                address = "${ip ?: "0.0.0.0"}:$port",
                proxifiedApps = settingsUseCase.getProxifiedApps().size,
                profileCount = profiles.size,
                networkProfiles = profiles.count { p -> !p.default && p.enabled },
                hasDefault = profiles.any { p -> p.default },
            )
        }
    }

    companion object {
        private const val POLL_INTERVAL_MS = 2000L
        private const val WAIT_STEPS = 15
        private const val WAIT_STEP_MS = 200L
    }
}
