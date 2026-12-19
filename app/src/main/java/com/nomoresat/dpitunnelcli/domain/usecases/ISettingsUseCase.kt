package com.nomoresat.dpitunnelcli.domain.usecases

import com.nomoresat.dpitunnelcli.domain.entities.ProxyMode
import kotlinx.coroutines.flow.Flow

interface ISettingsUseCase {
    /** Emits whenever any setting changes. */
    val changes: Flow<Unit>
    fun getStartOnBoot(): Boolean
    fun setStartOnBoot(value: Boolean)
    fun getCABundlePath(): String?
    fun getCustomCABundle(): Boolean
    /** Switches between the built-in CA bundle and the imported one. */
    fun setCustomCABundle(value: Boolean)
    /** Whether a custom CA bundle has been imported. */
    fun hasImportedCABundle(): Boolean
    fun importCABundle(bytes: ByteArray)
    fun getProxyMode(): ProxyMode?
    fun setProxyMode(value: ProxyMode)
    fun getProxifiedApps(): List<String>
    fun setProxifiedApps(value: List<String>)
    fun getSystemWide(): Boolean
    fun setSystemWide(value: Boolean)
    fun getIP(): String?
    fun setIP(value: String?)
    fun getPort(): Int?
    fun setPort(value: Int?)
    fun getCustomIPsPath(): String?
    fun getDefaultProfileId(): Long?
    fun setDefaultProfileId(value: Long?)
}
