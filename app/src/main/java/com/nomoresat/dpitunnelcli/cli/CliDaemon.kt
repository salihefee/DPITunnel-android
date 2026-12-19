package com.nomoresat.dpitunnelcli.cli

import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.nomoresat.dpitunnelcli.domain.entities.Profile
import com.nomoresat.dpitunnelcli.domain.entities.ProxyMode
import com.nomoresat.dpitunnelcli.domain.usecases.DaemonState
import com.nomoresat.dpitunnelcli.domain.usecases.ISettingsUseCase
import com.nomoresat.dpitunnelcli.utils.Constants

class CliDaemon(private val execPath: String,
                private val pidFilePath: String) {

    private val _daemonState = MutableStateFlow<DaemonState>(DaemonState.Loading)
    val daemonState: StateFlow<DaemonState> = _daemonState

    fun check() {
        return when (val exitCode = Shell.cmd("[ -f /proc/\$(cat \"$pidFilePath\")/status ]").exec().code) {
            0 -> _daemonState.value = DaemonState.Running
            1 -> _daemonState.value = DaemonState.Stopped
            else -> _daemonState.value = DaemonState.Error(exitCode)
        }
    }

    /** The shell command that starts the daemon with these options and profiles. */
    fun commandLine(persistentOptions: PersistentOptions, profiles: List<Profile>): String {
        val argsStr = StringBuilder()
        argsStr.append("$execPath --pid \"$pidFilePath\"")
        argsStr.append(' ')
        argsStr.append(persistentOptions.toString())
        profiles.forEach {
            if (!it.default && !it.enabled)
                return@forEach
            argsStr.append(' ')
            argsStr.append(it.toString())
        }
        return argsStr.toString()
    }

    fun start(persistentOptions: PersistentOptions, profiles: List<Profile>) {
        Shell.cmd(commandLine(persistentOptions, profiles)).exec()
    }

    /**
     * Whether the running daemon was started with exactly [commandLine]. Null if no daemon runs.
     * Compares against the process's real binary and argument list, so it also works for a
     * daemon started from the quick settings tile or on boot, and notices an app update (the
     * binary path changes). The daemon overwrites the start of its argv[0], so the binary is
     * compared via /proc/PID/exe and the arguments from --pid onwards.
     */
    fun isRunningWith(commandLine: String): Boolean? {
        val result = Shell.cmd(
            "P=\$(cat \"$pidFilePath\") && [ -d /proc/\$P ] && readlink /proc/\$P/exe && tr '\\0' ' ' < /proc/\$P/cmdline"
        ).exec()
        if (!result.isSuccess || result.out.size < 2) return null
        val runningExe = result.out[0].trim()
        val runningArgs = result.out.drop(1).joinToString("\n").argsFrom(PID_ARG)
        val expectedArgs = commandLine.replace("\"", "").argsFrom(PID_ARG)
        return runningExe == execPath && runningArgs == expectedArgs
    }

    /**
     * The arguments from [marker] on, normalised for comparison: the daemon splits comma-separated
     * values (such as the desync attack list) in place, turning the commas into separators.
     */
    private fun String.argsFrom(marker: String): String =
        indexOf(marker).let { if (it < 0) this else substring(it) }
            .replace(',', ' ')
            .split(WHITESPACE).filter { it.isNotEmpty() }.joinToString(" ")

    fun stop() {
        Shell.cmd("kill -INT \$(cat \"$pidFilePath\")").exec()
    }

    /**
     * The profile the running daemon is using right now and the network it chose it for, as the
     * daemon reports them in `<pid file>.profile`. Null if no daemon runs or it doesn't report one
     * (a daemon from an older version). The report carries the daemon's pid, so a file left over
     * from another run is ignored.
     */
    fun activeProfile(): ActiveProfile? {
        val result = Shell.cmd("cat \"$pidFilePath\" && echo && cat \"$pidFilePath$PROFILE_SUFFIX\"").exec()
        if (!result.isSuccess) return null
        val lines = result.out.map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 3 || lines[0] != lines[1]) return null
        return ActiveProfile(name = lines[2], network = lines.getOrNull(3))
    }

    /** [name] is the profile's name as passed to the daemon: a network pattern, or "default". */
    data class ActiveProfile(val name: String, val network: String?)

    companion object {
        private const val PID_ARG = "--pid "
        private const val PROFILE_SUFFIX = ".profile"
        const val DEFAULT_PROFILE_NAME = "default"
        private val WHITESPACE = Regex("\\s+")
    }

    data class PersistentOptions(
        val caBundlePath: String,
        val ip: String?,
        val port: Int?,
        val customIPsPath: String?,
        val proxyMode: ProxyMode
    ) {
        companion object {
            /** The options the daemon is started with, as configured in settings. */
            fun fromSettings(settings: ISettingsUseCase) = PersistentOptions(
                caBundlePath = settings.getCABundlePath()!!,
                ip = settings.getIP(),
                port = settings.getPort(),
                customIPsPath = settings.getCustomIPsPath(),
                proxyMode = settings.getProxyMode() ?: Constants.DPITUNNEL_DEFAULT_PROXY_MODE
            )
        }

        override fun toString(): String {
            val stringBuilder = StringBuilder()
            stringBuilder.append("--daemon --ca-bundle-path \"${this.caBundlePath}\"")
            ip?.let { stringBuilder.append(" --ip $it") }
            port?.let { stringBuilder.append(" --port $it") }
            customIPsPath?.let { stringBuilder.append(" --custom-ips \"$it\"") }
            stringBuilder.append(" --mode ")
            when(proxyMode) {
                ProxyMode.HTTP -> { stringBuilder.append("proxy") }
                ProxyMode.TRANSPARENT -> { stringBuilder.append("transparent") }
            }
            return stringBuilder.toString()
        }
    }
}