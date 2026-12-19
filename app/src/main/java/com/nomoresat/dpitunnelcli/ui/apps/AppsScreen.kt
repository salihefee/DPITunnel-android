package com.nomoresat.dpitunnelcli.ui.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nomoresat.dpitunnelcli.R
import com.nomoresat.dpitunnelcli.ui.components.ItemAlignment
import com.nomoresat.dpitunnelcli.ui.components.EmptyState
import com.nomoresat.dpitunnelcli.ui.components.ScreenPadding
import com.nomoresat.dpitunnelcli.ui.components.segmentedItemColors
import com.nomoresat.dpitunnelcli.ui.components.UnsavedChangesDialog

@Composable
fun AppsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val viewModel: AppsViewModel = viewModel { AppsViewModel(context) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var showUnsaved by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    BackHandler(enabled = state.isModified) { showUnsaved = true }
    val close = { if (state.isModified) showUnsaved = true else onClose() }
    val filtered = remember(state.apps, query) {
        state.apps?.filter {
            query.isBlank() || it.name.contains(query, ignoreCase = true) || it.username.contains(query, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(stringResource(R.string.apps_title))
                            Text(
                                pluralStringResource(R.plurals.apps_selected, state.selected.size, state.selected.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = close) {
                            Icon(painterResource(R.drawable.ic_sym_close), contentDescription = stringResource(R.string.action_close))
                        }
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(painterResource(R.drawable.ic_sym_more_vert), contentDescription = stringResource(R.string.action_more))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.apps_select_all)) },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_sym_select_all), contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        filtered?.let { list -> viewModel.setAllSelected(list.map { it.username }, true) }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.apps_select_none)) },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_sym_deselect), contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        filtered?.let { list -> viewModel.setAllSelected(list.map { it.username }, false) }
                                    },
                                )
                            }
                        }
                        Button(
                            onClick = { viewModel.save(); onClose() },
                            enabled = state.isModified,
                            modifier = Modifier.padding(end = 8.dp),
                        ) { Text(stringResource(R.string.action_save)) }
                    },
                )
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.apps_search)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_sym_search), contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(painterResource(R.drawable.ic_sym_cancel), contentDescription = stringResource(R.string.action_close))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ScreenPadding, vertical = 8.dp),
                )
            }
        },
    ) { padding ->
        when {
            filtered == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
            filtered.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                EmptyState(
                    icon = R.drawable.ic_sym_search,
                    title = stringResource(R.string.apps_no_results),
                    message = "",
                )
            }
            else -> LazyColumn(
                modifier = Modifier.imePadding(),
                contentPadding = PaddingValues(
                    start = ScreenPadding,
                    end = ScreenPadding,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                itemsIndexed(filtered, key = { i, app -> "${app.username}/${app.name}/$i" }) { index, app ->
                    val checked = app.username in state.selected
                    SegmentedListItem(
                        verticalAlignment = ItemAlignment,
                        checked = checked,
                        onCheckedChange = { viewModel.setSelected(app.username, it) },
                        shapes = ListItemDefaults.segmentedShapes(index, filtered.size),
                        colors = segmentedItemColors(),
                        leadingContent = {
                            Image(
                                bitmap = app.icon,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape),
                            )
                        },
                        supportingContent = { Text(app.username, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingContent = { Checkbox(checked = checked, onCheckedChange = null) },
                    ) {
                        Text(app.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (showUnsaved) {
        UnsavedChangesDialog(
            onKeepEditing = { showUnsaved = false },
            onDiscard = { showUnsaved = false; onClose() },
            onSave = { showUnsaved = false; viewModel.save(); onClose() },
        )
    }
}
