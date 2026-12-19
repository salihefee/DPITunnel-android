package com.nomoresat.dpitunnelcli.domain.usecases

import kotlinx.coroutines.flow.StateFlow
import com.nomoresat.dpitunnelcli.cli.CliDaemon
import com.nomoresat.dpitunnelcli.domain.entities.Profile

interface IDaemonUseCase {
    val daemonState: StateFlow<DaemonState>
    fun check()
    fun start(persistentOptions: CliDaemon.PersistentOptions, profiles: List<Profile>)
    /** The command that [start] would run with these options and profiles. */
    fun commandLine(persistentOptions: CliDaemon.PersistentOptions, profiles: List<Profile>): String
    /** Whether the running daemon was started with [commandLine]; null if none is running. */
    fun isRunningWith(commandLine: String): Boolean?
    fun stop()
    /** The profile the running daemon uses now; null if none runs or it doesn't say. */
    fun activeProfile(): CliDaemon.ActiveProfile?
}

sealed class DaemonState {
    object Running: DaemonState()
    object Stopped: DaemonState()
    object Loading: DaemonState()
    class Error(exitCode: Int): DaemonState()
}