package com.nomoresat.dpitunnelcli.data.usecases

import android.content.Context
import com.topjohnwu.superuser.Shell
import com.nomoresat.dpitunnelcli.domain.entities.ProxifiedApp
import com.nomoresat.dpitunnelcli.domain.entities.ProxyMode
import com.nomoresat.dpitunnelcli.domain.usecases.IProxyUseCase
import com.nomoresat.dpitunnelcli.preferences.AppPreferences
import com.nomoresat.dpitunnelcli.utils.Constants

class ProxyUseCase(context: Context): IProxyUseCase {

    private val appContext = context.applicationContext
    private val settingsUseCase = SettingsUseCase(appContext)
    private val appPreferences = AppPreferences.getInstance(appContext)

    override fun sync(daemonRunning: Boolean) = synchronized(LOCK) {
        val applied = appPreferences.appliedProxyMode
        if (daemonRunning) {
            if (applied == null && settingsUseCase.getSystemWide()) {
                val mode = settingsUseCase.getProxyMode() ?: Constants.DPITUNNEL_DEFAULT_PROXY_MODE
                // Record before applying: if we are killed halfway, the next sync still cleans up
                appPreferences.appliedProxyMode = mode
                appPreferences.appliedProxyConfig = desiredConfig()
                set(proxyAddress(), settingsUseCase.getPort() ?: Constants.DPITUNNEL_DEFAULT_PORT,
                    mode, LoadProxifiedAppsUseCase(appContext).load())
            }
        } else if (applied != null) {
            // Undo what was applied, whatever the settings say now
            unset(applied)
            appPreferences.appliedProxyMode = null
            appPreferences.appliedProxyConfig = null
        }
    }

    override fun isUpToDate(): Boolean = synchronized(LOCK) {
        appPreferences.appliedProxyConfig == desiredConfig()
    }

    /** What sync would apply with the current settings, as a comparable string; null for nothing. */
    private fun desiredConfig(): String? {
        if (!settingsUseCase.getSystemWide()) return null
        val mode = settingsUseCase.getProxyMode() ?: Constants.DPITUNNEL_DEFAULT_PROXY_MODE
        val port = settingsUseCase.getPort() ?: Constants.DPITUNNEL_DEFAULT_PORT
        val apps = if (mode == ProxyMode.TRANSPARENT) settingsUseCase.getProxifiedApps().sorted().joinToString(",") else ""
        // The version marks what the rules for a configuration contain, so a tunnel whose rules
        // were applied by an older version (v1: no QUIC block) is reported as needing a restart
        return "$RULES_VERSION|${mode.name}|${proxyAddress()}|$port|$apps"
    }

    /** The address the daemon can be reached at, given the IP it is told to bind to. */
    private fun proxyAddress(): String =
        settingsUseCase.getIP().let { ip ->
            if (ip == null || ip == ANY_ADDRESS) LOOPBACK_ADDRESS else ip
        }

    private fun set(ip: String, port: Int, proxyMode: ProxyMode, proxifiedApps: List<ProxifiedApp>) {
        when (proxyMode) {
            ProxyMode.HTTP -> {
                Shell.cmd("settings put global http_proxy $ip:$port").exec()
            }
            ProxyMode.TRANSPARENT -> {
                // Start from a clean IPv6 chain in case a previous run wasn't unset
                val commands = mutableListOf(CMD_IPTABLES_RETURN.format(ip))
                commands.addAll(CMDS_IPV6_CHAIN_REMOVE)
                commands.addAll(CMDS_IPV6_CHAIN_CREATE)
                commands.addAll(CMDS_QUIC_CHAIN_REMOVE)
                commands.addAll(CMDS_QUIC_CHAIN_CREATE)
                proxifiedApps.forEach { app ->
                    if (app.isProxified) {
                        PROXIFIED_PORTS.forEach { dport ->
                            commands.add(CMD_IPTABLES_ADD.format(app.uid, dport, ip, port))
                            commands.add(CMD_IP6TABLES_REJECT.format(app.uid, dport))
                        }
                        commands.add(CMD_QUIC_REJECT.format(app.uid))
                        commands.add(CMD_QUIC6_REJECT.format(app.uid))
                    }
                }
                Shell.cmd(*commands.toTypedArray()).exec()
            }
        }
    }

    private fun unset(proxyMode: ProxyMode) {
        when (proxyMode) {
            ProxyMode.HTTP -> {
                Shell.cmd("settings put global http_proxy :0").exec()
            }
            ProxyMode.TRANSPARENT -> {
                Shell.cmd(
                    CMD_IPTABLES_RESET,
                    *CMDS_IPV6_CHAIN_REMOVE.toTypedArray(),
                    *CMDS_QUIC_CHAIN_REMOVE.toTypedArray(),
                    CMD_LEGACY_ENABLE_IPV6,
                ).exec()
            }
        }
    }

    companion object {
        // Shared by every instance: the dashboard, the quick settings tile and the boot receiver
        // may all react to the same daemon state change
        private val LOCK = Any()

        private const val ANY_ADDRESS = "0.0.0.0"
        private const val LOOPBACK_ADDRESS = "127.0.0.1"

        private val PROXIFIED_PORTS = listOf(80, 443)

        private const val CMD_IPTABLES_RETURN = "iptables -t nat -A OUTPUT -p tcp -d %s -j RETURN"
        private const val CMD_IPTABLES_ADD = "iptables -t nat -m owner --uid-owner %d -A OUTPUT -p tcp --dport %d -j DNAT --to-destination %s:%d"
        private const val CMD_IPTABLES_RESET = "iptables -t nat -F OUTPUT"

        // DPITunnel only handles IPv4, and only IPv4 is redirected to it. Without blocking IPv6,
        // proxified apps would reach blocked sites that have IPv6 addresses directly, bypassing
        // the proxy. Reject only the traffic that would otherwise be redirected (proxified apps,
        // ports 80/443), with a TCP reset so apps fall back to IPv4 immediately.
        // The rules live in their own chain so unset removes exactly what set added.
        private const val IPV6_CHAIN = "dpitunnel_v6"
        private val CMDS_IPV6_CHAIN_CREATE = listOf(
            "ip6tables -N $IPV6_CHAIN",
            "ip6tables -A OUTPUT -j $IPV6_CHAIN"
        )
        private val CMDS_IPV6_CHAIN_REMOVE = listOf(
            "ip6tables -D OUTPUT -j $IPV6_CHAIN 2>/dev/null",
            "ip6tables -F $IPV6_CHAIN 2>/dev/null",
            "ip6tables -X $IPV6_CHAIN 2>/dev/null"
        )
        private const val CMD_IP6TABLES_REJECT = "ip6tables -A $IPV6_CHAIN -p tcp -m owner --uid-owner %d --dport %d -j REJECT --reject-with tcp-reset"

        // QUIC (HTTP/3) runs over UDP 443, which isn't redirected: DPITunnel only proxies TCP.
        // Left alone, proxified apps would reach blocked sites over QUIC, bypassing the tunnel.
        // Rejecting it makes them fall back to TCP, which is redirected. The ICMP "port
        // unreachable" reply makes that fallback immediate instead of waiting for a timeout.
        // IPv4 rules live in their own chain of the filter table; IPv6 ones go in the IPv6 chain.
        private const val QUIC_CHAIN = "dpitunnel_quic"
        private val CMDS_QUIC_CHAIN_CREATE = listOf(
            "iptables -N $QUIC_CHAIN",
            "iptables -A OUTPUT -j $QUIC_CHAIN"
        )
        private val CMDS_QUIC_CHAIN_REMOVE = listOf(
            "iptables -D OUTPUT -j $QUIC_CHAIN 2>/dev/null",
            "iptables -F $QUIC_CHAIN 2>/dev/null",
            "iptables -X $QUIC_CHAIN 2>/dev/null"
        )
        private const val CMD_QUIC_REJECT = "iptables -A $QUIC_CHAIN -p udp -m owner --uid-owner %d --dport 443 -j REJECT --reject-with icmp-port-unreachable"
        private const val CMD_QUIC6_REJECT = "ip6tables -A $IPV6_CHAIN -p udp -m owner --uid-owner %d --dport 443 -j REJECT --reject-with icmp6-port-unreachable"

        private const val RULES_VERSION = "v2"

        // Versions up to 1.3 blocked IPv6 for the whole device with this rule; remove it if a
        // tunnel started by an older version is stopped by this one.
        private const val CMD_LEGACY_ENABLE_IPV6 = "ip6tables -D OUTPUT -j REJECT 2>/dev/null"
    }
}
