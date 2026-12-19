package com.nomoresat.dpitunnelcli.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.nomoresat.dpitunnelcli.domain.entities.ProxyMode
import com.nomoresat.dpitunnelcli.utils.Constants
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File

/**
 * App settings. Keys match the ones the old Preference-based settings screen wrote,
 * so settings carry over from earlier versions.
 */
class AppPreferences private constructor() {
    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var customIPsFilePath: String

    /** Emits whenever any setting changes. */
    val changes: Flow<Unit>
        get() = callbackFlow {
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(Unit) }
            sharedPreferences.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
        }

    var startOnBoot: Boolean
        get() = sharedPreferences.getBoolean(START_ON_BOOT_PROPERTY_NAME, false)
        set(value) = sharedPreferences.edit { putBoolean(START_ON_BOOT_PROPERTY_NAME, value) }

    var caBundlePath: String?
        get() = sharedPreferences.getString(CA_BUNDLE_PROPERTY_NAME, "")?.ifEmpty { null }
        set(value) = sharedPreferences.edit { putString(CA_BUNDLE_PROPERTY_NAME, value) }

    var customCaBundle: Boolean
        get() = sharedPreferences.getBoolean(CUSTOM_CA_BUNDLE_PROPERTY_NAME, false)
        set(value) = sharedPreferences.edit { putBoolean(CUSTOM_CA_BUNDLE_PROPERTY_NAME, value) }

    var proxyMode: ProxyMode?
        get() = sharedPreferences.getString(PROXY_MODE_PROPERTY_NAME, PROXY_MODE_HTTP)?.let { mode ->
            when (mode) {
                PROXY_MODE_HTTP -> ProxyMode.HTTP
                PROXY_MODE_TRANSPARENT -> ProxyMode.TRANSPARENT
                else -> null
            }
        }
        set(value) = sharedPreferences.edit {
            putString(PROXY_MODE_PROPERTY_NAME, when (value) {
                ProxyMode.TRANSPARENT -> PROXY_MODE_TRANSPARENT
                else -> PROXY_MODE_HTTP
            })
        }

    var proxifiedApps: List<String>
        get() = sharedPreferences.getString(PROXIFIED_APPS_PROPERTY_NAME, "")?.ifEmpty { null }
            ?.split('|') ?: listOf()
        set(value) = sharedPreferences.edit { putString(PROXIFIED_APPS_PROPERTY_NAME, value.joinToString("|")) }

    /**
     * The proxy mode whose system-wide redirection is currently in place, or null if none.
     * Written synchronously so it survives the process being killed right after.
     */
    var appliedProxyMode: ProxyMode?
        set(value) {
            sharedPreferences.edit(commit = true) {
                if (value == null) remove(APPLIED_PROXY_MODE_PROPERTY_NAME)
                else putString(APPLIED_PROXY_MODE_PROPERTY_NAME, value.name)
            }
        }
        get() = sharedPreferences.getString(APPLIED_PROXY_MODE_PROPERTY_NAME, null)?.let { name ->
            ProxyMode.entries.firstOrNull { it.name == name }
        }

    /** The configuration recorded alongside [appliedProxyMode], to detect settings changed since. */
    var appliedProxyConfig: String?
        set(value) {
            sharedPreferences.edit(commit = true) {
                if (value == null) remove(APPLIED_PROXY_CONFIG_PROPERTY_NAME)
                else putString(APPLIED_PROXY_CONFIG_PROPERTY_NAME, value)
            }
        }
        get() = sharedPreferences.getString(APPLIED_PROXY_CONFIG_PROPERTY_NAME, null)

    var systemWide: Boolean
        get() = sharedPreferences.getBoolean(SYSTEM_WIDE_PROXY_PROPERTY_NAME, true)
        set(value) = sharedPreferences.edit { putBoolean(SYSTEM_WIDE_PROXY_PROPERTY_NAME, value) }

    /** IP the proxy binds to. Null means all addresses (the daemon's default, 0.0.0.0). */
    var ip: String?
        get() = sharedPreferences.getString(IP_PROPERTY_NAME, DEFAULT_IP)?.ifEmpty { null }
        set(value) = sharedPreferences.edit { putString(IP_PROPERTY_NAME, value ?: "") }

    var port: Int?
        get() = sharedPreferences.getString(PORT_PROPERTY_NAME, Constants.DPITUNNEL_DEFAULT_PORT.toString())
            ?.ifEmpty { null }?.toIntOrNull()
        set(value) = sharedPreferences.edit { putString(PORT_PROPERTY_NAME, value?.toString() ?: "") }

    val customIPsPath: String?
        get() = File(customIPsFilePath).let {
            if (it.exists())
                customIPsFilePath
            else
                null
        }

    val firstRun: Boolean
        get() {
            val first = sharedPreferences.getBoolean(FIRST_RUN_PROPERTY_NAME, true)
            if (first) sharedPreferences.edit { putBoolean(FIRST_RUN_PROPERTY_NAME, false) }
            return first
        }

    var defaultProfileId: Long?
        set(value) = sharedPreferences.edit { putLong(DEFAULT_PROFILE_ID_PROPERTY_NAME, value ?: 0L) }
        get() = sharedPreferences.getLong(DEFAULT_PROFILE_ID_PROPERTY_NAME, 0L).let { if (it == 0L) null else it }

    companion object {
        const val SETTINGS_STORAGE_NAME = "PERSISTENT_SETTINGS"
        const val DEFAULT_IP = "127.0.0.1"
        private const val PROXY_MODE_HTTP = "http"
        private const val PROXY_MODE_TRANSPARENT = "transparent"
        private const val START_ON_BOOT_PROPERTY_NAME = "preference_start_on_boot"
        private const val CA_BUNDLE_PROPERTY_NAME = "preference_ca_bundle_path"
        private const val CUSTOM_CA_BUNDLE_PROPERTY_NAME = "preference_custom_ca_bundle"
        private const val PROXY_MODE_PROPERTY_NAME = "preference_proxy_mode"
        private const val PROXIFIED_APPS_PROPERTY_NAME = "preference_proxified_apps"
        private const val SYSTEM_WIDE_PROXY_PROPERTY_NAME = "preference_proxy_system_wide"
        private const val IP_PROPERTY_NAME = "preference_proxy_ip"
        private const val PORT_PROPERTY_NAME = "preference_proxy_port"
        private const val FIRST_RUN_PROPERTY_NAME = "first_run"
        private const val DEFAULT_PROFILE_ID_PROPERTY_NAME = "default_profile_id"
        private const val APPLIED_PROXY_MODE_PROPERTY_NAME = "applied_proxy_mode"
        private const val APPLIED_PROXY_CONFIG_PROPERTY_NAME = "applied_proxy_config"

        fun getInstance(context: Context): AppPreferences {
            val instance = AppPreferences()
            instance.sharedPreferences = context.getSharedPreferences(SETTINGS_STORAGE_NAME, Context.MODE_PRIVATE)
            instance.customIPsFilePath = context.filesDir.absolutePath + "/${Constants.CUSTOM_IPS_FILENAME}"
            return instance
        }
    }
}
