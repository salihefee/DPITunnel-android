package com.nomoresat.dpitunnelcli.domain.usecases

interface IProxyUseCase {
    /**
     * Brings the system-wide redirection in line with the daemon's state: applies it (if enabled
     * in settings) when the daemon is running, and undoes exactly what was applied once it is not.
     * Idempotent and safe to call from several components at once.
     */
    fun sync(daemonRunning: Boolean)
    /** Whether the applied system-wide redirection matches the current settings. */
    fun isUpToDate(): Boolean
}
