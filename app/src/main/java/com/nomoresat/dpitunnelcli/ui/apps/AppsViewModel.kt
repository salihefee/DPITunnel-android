package com.nomoresat.dpitunnelcli.ui.apps

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nomoresat.dpitunnelcli.data.usecases.LoadProxifiedAppsUseCase
import com.nomoresat.dpitunnelcli.data.usecases.SettingsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [username] is the Linux user the app runs as; apps sharing a user are selected together. */
data class AppItem(val name: String, val username: String, val icon: ImageBitmap)

data class AppsState(
    /** Null while loading. Selected apps first, in the order they were when the screen opened. */
    val apps: List<AppItem>? = null,
    val selected: Set<String> = emptySet(),
    val initialSelected: Set<String> = emptySet(),
) {
    val isModified get() = selected != initialSelected
}

class AppsViewModel(context: Context) : ViewModel() {
    private val appContext = context.applicationContext
    private val settings = SettingsUseCase(appContext)

    private val _state = MutableStateFlow(AppsState())
    val state: StateFlow<AppsState> = _state

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val iconSize = (48 * appContext.resources.displayMetrics.density).toInt()
            val loaded = LoadProxifiedAppsUseCase(appContext).load()
            val apps = loaded.map { AppItem(it.name, it.username, it.icon.toBitmap(iconSize, iconSize).asImageBitmap()) }
            val selected = loaded.filter { it.isProxified }.map { it.username }.toSet()
            _state.value = AppsState(apps, selected, selected)
        }
    }

    fun setSelected(username: String, selected: Boolean) {
        _state.update { it.copy(selected = if (selected) it.selected + username else it.selected - username) }
    }

    fun setAllSelected(usernames: Collection<String>, selected: Boolean) {
        _state.update { it.copy(selected = if (selected) it.selected + usernames else it.selected - usernames.toSet()) }
    }

    fun save() {
        val state = _state.value
        settings.setProxifiedApps(state.selected.sorted())
        _state.update { it.copy(initialSelected = it.selected) }
    }
}
