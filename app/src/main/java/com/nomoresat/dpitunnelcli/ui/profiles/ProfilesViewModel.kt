package com.nomoresat.dpitunnelcli.ui.profiles

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nomoresat.dpitunnelcli.data.usecases.DeleteProfileUseCase
import com.nomoresat.dpitunnelcli.data.usecases.EnableDisableProfileUseCase
import com.nomoresat.dpitunnelcli.data.usecases.FetchAllProfilesUseCase
import com.nomoresat.dpitunnelcli.data.usecases.SaveProfileUseCase
import com.nomoresat.dpitunnelcli.data.usecases.SettingsUseCase
import com.nomoresat.dpitunnelcli.domain.entities.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ProfilesEvent {
    data class Deleted(val profile: Profile) : ProfilesEvent
    data class NeedsNetwork(val id: Long) : ProfilesEvent
}

class ProfilesViewModel(context: Context) : ViewModel() {
    private val appContext = context.applicationContext
    private val settingsUseCase = SettingsUseCase(appContext)
    private val saveProfileUseCase = SaveProfileUseCase(appContext)
    private val deleteProfileUseCase = DeleteProfileUseCase(appContext)
    private val enableDisableProfileUseCase = EnableDisableProfileUseCase(appContext)

    /** Null while loading. Default profile first, then by name. */
    val profiles: StateFlow<List<Profile>?> = FetchAllProfilesUseCase(appContext).fetchFlow()
        .map { list -> list.sortedWith(compareBy<Profile>({ !it.default }, { it.displayName().lowercase() })) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _events = Channel<ProfilesEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun setEnabled(profile: Profile, enabled: Boolean) {
        val id = profile.id ?: return
        viewModelScope.launch(Dispatchers.IO) {
            if (enabled && profile.name.isBlank()) {
                _events.send(ProfilesEvent.NeedsNetwork(id))
                return@launch
            }
            if (enabled) enableDisableProfileUseCase.enable(id) else enableDisableProfileUseCase.disable(id)
        }
    }

    fun makeDefault(profile: Profile) {
        settingsUseCase.setDefaultProfileId(profile.id)
    }

    fun delete(profile: Profile) {
        val id = profile.id ?: return
        viewModelScope.launch(Dispatchers.IO) {
            if (profile.default) settingsUseCase.setDefaultProfileId(null)
            deleteProfileUseCase.delete(id)
            _events.send(ProfilesEvent.Deleted(profile))
        }
    }

    fun undoDelete(profile: Profile) {
        viewModelScope.launch(Dispatchers.IO) {
            // Saving with the old id restores the same row; a default profile becomes default again
            saveProfileUseCase.save(profile)
        }
    }
}

/** The name shown for a profile: its title, else its network. */
fun Profile.displayName(): String = title?.takeIf { it.isNotBlank() } ?: name
