package com.nomoresat.dpitunnelcli.ui.editprofile

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nomoresat.dpitunnelcli.data.usecases.AutoConfigUseCase
import com.nomoresat.dpitunnelcli.data.usecases.FetchDefaultIfaceWifiAPUseCase
import com.nomoresat.dpitunnelcli.data.usecases.FetchProfileUseCase
import com.nomoresat.dpitunnelcli.data.usecases.SaveProfileUseCase
import com.nomoresat.dpitunnelcli.data.usecases.SettingsUseCase
import com.nomoresat.dpitunnelcli.domain.entities.AutoConfigDefaults
import com.nomoresat.dpitunnelcli.domain.entities.ConfiguredProfile
import com.nomoresat.dpitunnelcli.domain.entities.DesyncFirstAttack
import com.nomoresat.dpitunnelcli.domain.entities.DesyncZeroAttack
import com.nomoresat.dpitunnelcli.domain.entities.Profile
import com.nomoresat.dpitunnelcli.ui.components.numberError
import com.nomoresat.dpitunnelcli.utils.AutoConfigOutputFilter
import com.nomoresat.dpitunnelcli.utils.Constants
import com.nomoresat.dpitunnelcli.utils.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FirstMethod { NONE, DISORDER, SPLIT }

/** The editor's fields. Numbers are kept as typed so half-typed values can be shown and checked. */
data class ProfileForm(
    val title: String = "",
    val isDefault: Boolean = false,
    val network: String = "",
    val zeroAttack: DesyncZeroAttack? = null,
    val firstMethod: FirstMethod = FirstMethod.NONE,
    val fakes: Boolean = false,
    val wrongSeq: Boolean = false,
    val autoTtl: Boolean = false,
    val ttl: String = "",
    val windowSize: String = "",
    val windowScale: String = "",
    val splitPosition: String = "",
    val splitAtSni: Boolean = false,
    val doh: Boolean = false,
    val dohServer: String = "",
    val dnsServer: String = "",
) {
    val firstAttack: DesyncFirstAttack?
        get() = when (firstMethod) {
            FirstMethod.NONE -> null
            FirstMethod.DISORDER -> if (fakes) DesyncFirstAttack.DESYNC_FIRST_DISORDER_FAKE else DesyncFirstAttack.DESYNC_FIRST_DISORDER
            FirstMethod.SPLIT -> if (fakes) DesyncFirstAttack.DESYNC_FIRST_SPLIT_FAKE else DesyncFirstAttack.DESYNC_FIRST_SPLIT
        }

    /** Whether any attack sends packets that must not reach the site, so TTL options matter. */
    val sendsDecoys: Boolean get() = zeroAttack != null || (firstMethod != FirstMethod.NONE && fakes)

    companion object {
        fun from(p: Profile) = ProfileForm(
            title = p.title.orEmpty(),
            isDefault = p.default,
            network = p.name,
            zeroAttack = p.desyncZeroAttack.takeIf { p.desyncAttacks },
            firstMethod = when (p.desyncFirstAttack.takeIf { p.desyncAttacks }) {
                null -> FirstMethod.NONE
                DesyncFirstAttack.DESYNC_FIRST_DISORDER, DesyncFirstAttack.DESYNC_FIRST_DISORDER_FAKE -> FirstMethod.DISORDER
                DesyncFirstAttack.DESYNC_FIRST_SPLIT, DesyncFirstAttack.DESYNC_FIRST_SPLIT_FAKE -> FirstMethod.SPLIT
            },
            fakes = p.desyncFirstAttack == DesyncFirstAttack.DESYNC_FIRST_DISORDER_FAKE ||
                p.desyncFirstAttack == DesyncFirstAttack.DESYNC_FIRST_SPLIT_FAKE,
            wrongSeq = p.wrongSeq,
            autoTtl = p.autoTtl,
            ttl = p.fakePacketsTtl?.toString().orEmpty(),
            windowSize = p.windowSize?.toString().orEmpty(),
            windowScale = p.windowScaleFactor?.toString().orEmpty(),
            splitPosition = p.splitPosition?.toString().orEmpty(),
            splitAtSni = p.splitAtSni,
            doh = p.doh,
            dohServer = p.dohServer.orEmpty(),
            dnsServer = p.inBuiltDNSIP.orEmpty() + (p.inBuiltDNSPort?.let { ":$it" } ?: ""),
        )
    }
}

enum class NetworkError { MISSING, RESERVED }

data class FormErrors(
    val network: NetworkError? = null,
    val ttl: Boolean = false,
    val windowSize: Boolean = false,
    val windowScale: Boolean = false,
    val splitPosition: Boolean = false,
    val dohServer: Boolean = false,
    val dnsServer: Boolean = false,
) {
    val any get() = network != null || ttl || windowSize || windowScale || splitPosition || dohServer || dnsServer
}

sealed interface AutoConfigState {
    data object Idle : AutoConfigState
    data class Running(val progress: Int) : AutoConfigState
    data object Success : AutoConfigState
    data class Failed(val error: AutoConfigError, val detail: String? = null) : AutoConfigState
}

enum class AutoConfigError { NO_ATTACKS, RESOLVE, HOPS, PARSE, EXCEPTION }

sealed interface EditEvent {
    data object Saved : EditEvent
    data object NoNetworkDetected : EditEvent
}

class EditProfileViewModel(context: Context, private val id: Long?) : ViewModel() {
    private val appContext = context.applicationContext
    private val settingsUseCase = SettingsUseCase(appContext)
    private val fetchProfileUseCase = FetchProfileUseCase(appContext)
    private val saveProfileUseCase = SaveProfileUseCase(appContext)
    private val fetchDefaultIfaceWifiAPUseCase = FetchDefaultIfaceWifiAPUseCase()
    private val autoConfigUseCase = AutoConfigUseCase()
    private val outputFilter = AutoConfigOutputFilter { input -> autoConfigUseCase.input(input) }

    /** The profile as loaded, for fields the editor doesn't show. Null until loaded. */
    private var original: Profile? = null
    private var initialForm: ProfileForm? = null

    private val _form = MutableStateFlow<ProfileForm?>(null)
    /** Null while loading. */
    val form: StateFlow<ProfileForm?> = _form

    private val _errors = MutableStateFlow(FormErrors())
    /** Only filled in after a save attempt, so fields don't turn red while first typed. */
    val errors: StateFlow<FormErrors> = _errors

    private val _autoConfig = MutableStateFlow<AutoConfigState>(AutoConfigState.Idle)
    val autoConfig: StateFlow<AutoConfigState> = _autoConfig
    val autoConfigLog: StateFlow<String?> = outputFilter.output

    private val _events = Channel<EditEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val isNew get() = id == null
    val isModified get() = _form.value != null && _form.value != initialForm

    private var validateAsYouType = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val profile = id?.let { fetchProfileUseCase.fetch(it) } ?: Constants.DEFAULT_PROFILE.copy().also {
                // The first profile someone makes is most likely meant for everywhere
                if (settingsUseCase.getDefaultProfileId() == null) it.default = true
            }
            original = profile
            val form = ProfileForm.from(profile)
            initialForm = form
            _form.value = form
        }
        viewModelScope.launch(Dispatchers.IO) {
            autoConfigUseCase.inputFlow.collect { outputFilter.feed(it) }
        }
        viewModelScope.launch(Dispatchers.IO) {
            outputFilter.configuredProfile.collect { state ->
                when (state) {
                    is AutoConfigOutputFilter.ConfiguredProfileState.InProcess ->
                        if (_autoConfig.value !is AutoConfigState.Idle) _autoConfig.value = AutoConfigState.Running(state.progress)
                    is AutoConfigOutputFilter.ConfiguredProfileState.Success -> {
                        applyConfigured(state.configuredProfile)
                        _autoConfig.value = AutoConfigState.Success
                    }
                    is AutoConfigOutputFilter.ConfiguredProfileState.Error -> _autoConfig.value = AutoConfigState.Failed(
                        when (state.error) {
                            AutoConfigOutputFilter.ErrorType.ERROR_NO_ATTACKS_FOUND -> AutoConfigError.NO_ATTACKS
                            AutoConfigOutputFilter.ErrorType.ERROR_RESOLVE_DOMAIN_FAILED -> AutoConfigError.RESOLVE
                            AutoConfigOutputFilter.ErrorType.ERROR_CALCULATE_HOPS_FAILED -> AutoConfigError.HOPS
                            AutoConfigOutputFilter.ErrorType.ERROR_CONFIG_PARSE_FAILED -> AutoConfigError.PARSE
                        }
                    )
                    AutoConfigOutputFilter.ConfiguredProfileState.Stopped -> {}
                }
            }
        }
    }

    fun update(transform: (ProfileForm) -> ProfileForm) {
        _form.update { it?.let(transform) }
        if (validateAsYouType) _form.value?.let { _errors.value = validate(it) }
    }

    fun useCurrentNetwork() {
        viewModelScope.launch(Dispatchers.IO) {
            val (iface, ssid) = fetchDefaultIfaceWifiAPUseCase.fetch(appContext)
            if (iface == null) {
                _events.send(EditEvent.NoNetworkDetected)
                return@launch
            }
            // Mobile data interfaces get renumbered, so match any of them
            val name = if (iface.startsWith(RMNET_IFACE_NAME) && iface.last().isDigit())
                iface.dropLastWhile { it.isDigit() } + "*"
            else iface
            update { it.copy(network = name + (ssid?.let { s -> ":$s" } ?: "")) }
        }
    }

    fun save() {
        val form = _form.value ?: return
        val errors = validate(form)
        _errors.value = errors
        validateAsYouType = true
        if (errors.any) return
        val base = original ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val network = form.network.trim()
            val (dnsIp, dnsPort) = parseDns(form.dnsServer)
            val profile = base.copy(
                title = form.title.trim().ifEmpty { null },
                default = form.isDefault,
                name = network,
                // A new profile is used right away; an existing one keeps its on/off state
                enabled = network.isNotEmpty() && (base.id == null || base.enabled || base.name.isBlank()),
                desyncZeroAttack = form.zeroAttack,
                desyncFirstAttack = form.firstAttack,
                desyncAttacks = form.zeroAttack != null || form.firstAttack != null,
                wrongSeq = form.wrongSeq,
                autoTtl = form.autoTtl,
                fakePacketsTtl = form.ttl.toIntOrNull().takeUnless { form.autoTtl },
                windowSize = form.windowSize.toIntOrNull(),
                windowScaleFactor = form.windowScale.toIntOrNull(),
                splitPosition = form.splitPosition.toIntOrNull(),
                splitAtSni = form.splitAtSni,
                doh = form.doh,
                dohServer = form.dohServer.trim().ifEmpty { null },
                inBuiltDNS = true,
                inBuiltDNSIP = dnsIp ?: Constants.DEFAULT_PROFILE.inBuiltDNSIP,
                inBuiltDNSPort = dnsPort,
            )
            saveProfileUseCase.save(profile)
            if (base.default && !form.isDefault) settingsUseCase.setDefaultProfileId(null)
            initialForm = form
            _events.send(EditEvent.Saved)
        }
    }

    fun startAutoConfig(domain: String) {
        val form = _form.value ?: return
        _autoConfig.value = AutoConfigState.Running(0)
        outputFilter.reset(
            AutoConfigDefaults(
                domain = domain.trim(),
                caBundlePath = settingsUseCase.getCABundlePath()!!,
                dohServer = form.dohServer.trim().ifEmpty { Constants.DEFAULT_PROFILE.dohServer!! },
                inBuiltDNS = form.dnsServer.trim().ifEmpty { Constants.DEFAULT_PROFILE.inBuiltDNSIP!! },
            )
        )
        autoConfigUseCase.run(
            viewModelScope,
            listOf(
                "su", "-c",
                appContext.applicationInfo.nativeLibraryDir + '/' + Constants.DPITUNNEL_BINARY_NAME + " --auto"
            )
        ) { throwable ->
            _autoConfig.value = AutoConfigState.Failed(AutoConfigError.EXCEPTION, throwable.stackTraceToString())
        }
    }

    fun stopAutoConfig() {
        if (_autoConfig.value is AutoConfigState.Running)
            viewModelScope.launch(Dispatchers.IO) { autoConfigUseCase.stop() }
        _autoConfig.value = AutoConfigState.Idle
    }

    override fun onCleared() {
        if (_autoConfig.value is AutoConfigState.Running) autoConfigUseCase.stop()
    }

    private fun applyConfigured(c: ConfiguredProfile) {
        val configured = ProfileForm.from(
            (original ?: Constants.DEFAULT_PROFILE).copy(
                desyncAttacks = c.desyncAttacks,
                desyncZeroAttack = c.desyncZeroAttack,
                desyncFirstAttack = c.desyncFirstAttack,
            )
        )
        update {
            it.copy(
                zeroAttack = configured.zeroAttack,
                firstMethod = configured.firstMethod,
                fakes = configured.fakes,
                splitAtSni = c.splitAtSni,
                wrongSeq = c.wrongSeq,
                autoTtl = c.autoTtl,
                ttl = c.fakePacketsTtl?.toString().orEmpty(),
                windowSize = c.windowSize?.toString().orEmpty(),
                windowScale = c.windowScaleFactor?.toString().orEmpty(),
            )
        }
    }

    private fun validate(f: ProfileForm) = FormErrors(
        network = when {
            f.isDefault -> null
            f.network.isBlank() -> NetworkError.MISSING
            f.network.trim() == RESERVED_DEFAULT_ID -> NetworkError.RESERVED
            else -> null
        },
        ttl = !f.autoTtl && f.sendsDecoys && numberError(f.ttl, Constants.TTL_VALUE_RANGE),
        windowSize = numberError(f.windowSize, Constants.TCP_WINDOW_SIZE_VALUE_RANGE),
        windowScale = numberError(f.windowScale, Constants.TCP_WINDOW_SCALE_FACTOR_VALUE_RANGE),
        splitPosition = numberError(f.splitPosition, Constants.SPLIT_POSITION_VALUE_RANGE),
        dohServer = f.doh && !f.dohServer.trim().startsWith("https://"),
        dnsServer = f.dnsServer.isNotBlank() && parseDns(f.dnsServer).first == null,
    )

    /** Splits "ip[:port]"; the IP is null if either part is invalid. */
    private fun parseDns(text: String): Pair<String?, Int?> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null to null
        val parts = trimmed.split(':')
        val ip = parts[0].takeIf { Utils.validateIp(it) && !it.contains(':') }
        val port = parts.getOrNull(1)?.toIntOrNull()
        val portValid = parts.size == 1 || (parts.size == 2 && port != null && port in Constants.SERVER_PORT_RANGE)
        return (if (portValid) ip else null) to port
    }

    companion object {
        private const val RMNET_IFACE_NAME = "rmnet"
        private const val RESERVED_DEFAULT_ID = "default"
    }
}
