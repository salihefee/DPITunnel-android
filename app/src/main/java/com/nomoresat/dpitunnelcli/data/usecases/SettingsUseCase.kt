package com.nomoresat.dpitunnelcli.data.usecases

import android.content.Context
import com.nomoresat.dpitunnelcli.domain.entities.ProxyMode
import com.nomoresat.dpitunnelcli.domain.usecases.ISettingsUseCase
import com.nomoresat.dpitunnelcli.preferences.AppPreferences
import com.nomoresat.dpitunnelcli.utils.Constants
import java.io.File

class SettingsUseCase(val context: Context): ISettingsUseCase {
    private val appPreferences = AppPreferences.getInstance(context)
    private val filesDir = context.filesDir.absolutePath
    private val userCABundle = File(filesDir, Constants.USER_CA_BUNDLE_FILE_NAME)

    override val changes = appPreferences.changes

    override fun getStartOnBoot(): Boolean = appPreferences.startOnBoot
    override fun setStartOnBoot(value: Boolean) { appPreferences.startOnBoot = value }
    override fun getCABundlePath() = appPreferences.caBundlePath
    override fun getCustomCABundle(): Boolean = appPreferences.customCaBundle
    override fun setCustomCABundle(value: Boolean) {
        appPreferences.customCaBundle = value
        appPreferences.caBundlePath = if (value) userCABundle.absolutePath
            else "$filesDir/${Constants.INBUILT_CA_BUNDLE_FILE_NAME}"
    }
    override fun hasImportedCABundle(): Boolean = userCABundle.exists()
    override fun importCABundle(bytes: ByteArray) {
        userCABundle.writeBytes(bytes)
        setCustomCABundle(true)
    }
    override fun getProxyMode(): ProxyMode? = appPreferences.proxyMode
    override fun setProxyMode(value: ProxyMode) { appPreferences.proxyMode = value }
    override fun getProxifiedApps(): List<String> = appPreferences.proxifiedApps
    override fun setProxifiedApps(value: List<String>) { appPreferences.proxifiedApps = value }
    override fun getSystemWide(): Boolean = appPreferences.systemWide
    override fun setSystemWide(value: Boolean) { appPreferences.systemWide = value }
    override fun getIP(): String? = appPreferences.ip
    override fun setIP(value: String?) { appPreferences.ip = value }
    override fun getPort(): Int? = appPreferences.port
    override fun setPort(value: Int?) { appPreferences.port = value }
    override fun getCustomIPsPath(): String? = appPreferences.customIPsPath
    override fun getDefaultProfileId(): Long? = appPreferences.defaultProfileId
    override fun setDefaultProfileId(value: Long?) { appPreferences.defaultProfileId = value }
}
