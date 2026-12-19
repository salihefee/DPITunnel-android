package com.nomoresat.dpitunnelcli.ui.customips

import android.content.Context
import android.net.Uri
import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nomoresat.dpitunnelcli.data.usecases.LoadCustomIPsUseCase
import com.nomoresat.dpitunnelcli.data.usecases.SaveCustomIPsUseCase
import com.nomoresat.dpitunnelcli.domain.entities.CustomIPEntry
import com.nomoresat.dpitunnelcli.utils.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CustomIPsState(
    val entries: List<CustomIPEntry>? = null,
    val initial: List<CustomIPEntry> = emptyList(),
) {
    val isModified get() = entries != null && entries != initial
}

sealed interface CustomIPsEvent {
    data class Imported(val count: Int) : CustomIPsEvent
    data object ImportFailed : CustomIPsEvent
    data class Deleted(val index: Int, val entry: CustomIPEntry) : CustomIPsEvent
}

class CustomIPsViewModel(context: Context) : ViewModel() {
    private val appContext = context.applicationContext
    private val saveUseCase = SaveCustomIPsUseCase(appContext)

    private val _state = MutableStateFlow(CustomIPsState())
    val state: StateFlow<CustomIPsState> = _state

    private val _events = Channel<CustomIPsEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = LoadCustomIPsUseCase(appContext).load().filter { it.domain.isNotBlank() }
            _state.value = CustomIPsState(loaded, loaded)
        }
    }

    /** Adds an entry, or replaces the one at [index]. An existing entry for the domain is replaced. */
    fun put(entry: CustomIPEntry, index: Int?) {
        _state.update { s ->
            val list = s.entries.orEmpty().toMutableList()
            if (index != null) list.removeAt(index)
            val existing = list.indexOfFirst { it.domain.equals(entry.domain, ignoreCase = true) }
            if (existing >= 0) list[existing] = entry
            else list.add(index?.coerceAtMost(list.size) ?: list.size, entry)
            s.copy(entries = list)
        }
    }

    fun delete(index: Int) {
        val entry = _state.value.entries?.getOrNull(index) ?: return
        _state.update { s -> s.copy(entries = s.entries.orEmpty().toMutableList().apply { removeAt(index) }) }
        viewModelScope.launch { _events.send(CustomIPsEvent.Deleted(index, entry)) }
    }

    fun restore(index: Int, entry: CustomIPEntry) {
        _state.update { s ->
            s.copy(entries = s.entries.orEmpty().toMutableList().apply { add(index.coerceAtMost(size), entry) })
        }
    }

    /** Reads "domain ip" lines and merges them in. */
    fun import(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val imported = runCatching {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.useLines { lines ->
                    lines.mapNotNull { line ->
                        val parts = line.trim().split(Regex("\\s+"))
                        if (parts.size >= 2 && isValidDomain(parts[0]) && isValidIp(parts[1]))
                            CustomIPEntry(parts[0], parts[1]) else null
                    }.toList()
                }
            }.getOrNull()
            if (imported.isNullOrEmpty()) {
                _events.send(CustomIPsEvent.ImportFailed)
                return@launch
            }
            imported.forEach { put(it, null) }
            _events.send(CustomIPsEvent.Imported(imported.size))
        }
    }

    fun save() {
        val entries = _state.value.entries ?: return
        saveUseCase.save(entries)
        _state.update { it.copy(initial = entries) }
    }

    companion object {
        fun isValidDomain(text: String) = Patterns.DOMAIN_NAME.matcher(text).matches()
        fun isValidIp(text: String) = !text.contains(':') && Utils.validateIp(text)
    }
}
