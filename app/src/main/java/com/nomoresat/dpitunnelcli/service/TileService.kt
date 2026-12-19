package com.nomoresat.dpitunnelcli.service

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.*
import com.nomoresat.dpitunnelcli.R
import com.nomoresat.dpitunnelcli.cli.CliDaemon
import com.nomoresat.dpitunnelcli.data.usecases.*
import com.nomoresat.dpitunnelcli.domain.usecases.*
import com.nomoresat.dpitunnelcli.utils.Constants


class SwitchTileService: TileService() {

    private var coroutineScope: CoroutineScope? = null
    private lateinit var fetchAllProfilesUseCase: IFetchAllProfilesUseCase
    private lateinit var settingsUseCase: ISettingsUseCase
    private lateinit var daemonUseCase: IDaemonUseCase
    private lateinit var proxyUseCase: IProxyUseCase

    override fun onCreate() {
        super.onCreate()
        fetchAllProfilesUseCase = FetchAllProfilesUseCase(this)
        settingsUseCase = SettingsUseCase(this)
        daemonUseCase = DaemonUseCase(
            execPath = this.applicationInfo.nativeLibraryDir + '/' + Constants.DPITUNNEL_BINARY_NAME,
            pidFilePath = Constants.DPITUNNEL_DAEMON_PID_FILE)
        proxyUseCase = ProxyUseCase(this)
    }

    override fun onStartListening() {
        super.onStartListening()
        coroutineScope?.cancel()
        coroutineScope = CoroutineScope(Job() + Dispatchers.Main.immediate).apply {
            launch(CoroutineName("SwitchTileService.DaemonStateFlow")) {
                daemonUseCase.daemonState.collect { state ->
                    when(state) {
                        is DaemonState.Running -> withContext(Dispatchers.IO) { proxyUseCase.sync(daemonRunning = true) }
                        is DaemonState.Stopped -> withContext(Dispatchers.IO) { proxyUseCase.sync(daemonRunning = false) }
                        is DaemonState.Loading, is DaemonState.Error -> {}
                    }
                    updateTile()
                }
            }
            launch(CoroutineName("SwitchTileService.DaemonStateCheck")) {
                while (true) {
                    daemonUseCase.check()
                    delay(1000)
                }
            }
        }
        daemonUseCase.check()
        updateTile()
    }

    override fun onStopListening() {
        super.onStopListening()
        coroutineScope?.cancel()
        coroutineScope = null
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        coroutineScope?.launch(Job() + Dispatchers.Main.immediate) {
            when(daemonUseCase.daemonState.value) {
                is DaemonState.Running -> daemonUseCase.stop()
                is DaemonState.Stopped -> fetchAllProfilesUseCase.fetch().let {
                    if (it.isNotEmpty())
                        daemonUseCase.start(
                            CliDaemon.PersistentOptions.fromSettings(settingsUseCase),
                            it
                        )
                }
                is DaemonState.Error -> {}
                is DaemonState.Loading -> {}
            }
        }
    }

    private fun updateTile() {
        qsTile.icon = Icon.createWithResource(this@SwitchTileService, R.drawable.ic_quick_tile)
        qsTile.label = getString(R.string.tile_enable_disable)
        qsTile.state = when (daemonUseCase.daemonState.value) {
            is DaemonState.Loading -> { qsTile.state }
            is DaemonState.Running -> { Tile.STATE_ACTIVE }
            is DaemonState.Stopped -> { Tile.STATE_INACTIVE }
            is DaemonState.Error -> { Tile.STATE_INACTIVE }
        }
        qsTile.updateTile()
    }
}