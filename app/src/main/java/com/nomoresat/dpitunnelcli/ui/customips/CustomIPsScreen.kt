package com.nomoresat.dpitunnelcli.ui.customips

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nomoresat.dpitunnelcli.R
import com.nomoresat.dpitunnelcli.domain.entities.CustomIPEntry
import com.nomoresat.dpitunnelcli.ui.components.ItemAlignment
import com.nomoresat.dpitunnelcli.ui.components.EmptyState
import com.nomoresat.dpitunnelcli.ui.components.ScreenPadding
import com.nomoresat.dpitunnelcli.ui.components.segmentedItemColors
import com.nomoresat.dpitunnelcli.ui.components.UnsavedChangesDialog

@Composable
fun CustomIPsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val viewModel: CustomIPsViewModel = viewModel { CustomIPsViewModel(context) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var showUnsaved by rememberSaveable { mutableStateOf(false) }
    // -1 adds a new entry; null means the dialog is closed
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }

    BackHandler(enabled = state.isModified) { showUnsaved = true }
    val close = { if (state.isModified) showUnsaved = true else onClose() }

    val deletedText = stringResource(R.string.ips_deleted)
    val undoText = stringResource(R.string.action_undo)
    val failedText = stringResource(R.string.settings_import_failed)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CustomIPsEvent.Deleted -> {
                    if (snackbarHostState.showSnackbar(deletedText, undoText) == SnackbarResult.ActionPerformed)
                        viewModel.restore(event.index, event.entry)
                }
                is CustomIPsEvent.Imported -> snackbarHostState.showSnackbar(
                    resources.getQuantityString(R.plurals.ips_imported, event.count, event.count)
                )
                CustomIPsEvent.ImportFailed -> snackbarHostState.showSnackbar(failedText)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::import)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ips_title)) },
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(painterResource(R.drawable.ic_sym_close), contentDescription = stringResource(R.string.action_close))
                    }
                },
                actions = {
                    IconButton(onClick = { importLauncher.launch(arrayOf("text/*", "application/octet-stream")) }) {
                        Icon(painterResource(R.drawable.ic_sym_upload_file), contentDescription = stringResource(R.string.ips_import))
                    }
                    Button(
                        onClick = { viewModel.save(); onClose() },
                        enabled = state.isModified,
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(stringResource(R.string.action_save)) }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = -1 },
                expanded = !listState.canScrollBackward,
                icon = { Icon(painterResource(R.drawable.ic_sym_add), contentDescription = null) },
                text = { Text(stringResource(R.string.ips_add)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val entries = state.entries
        when {
            entries == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
            entries.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = R.drawable.ic_sym_dns,
                    title = stringResource(R.string.ips_empty_title),
                    message = stringResource(R.string.ips_empty_message),
                )
            }
            else -> LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = ScreenPadding,
                    end = ScreenPadding,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                itemsIndexed(entries, key = { i, e -> "${e.domain}/$i" }) { index, entry ->
                    SegmentedListItem(
                        verticalAlignment = ItemAlignment,
                        onClick = { editing = index },
                        shapes = ListItemDefaults.segmentedShapes(index, entries.size),
                        colors = segmentedItemColors(),
                        leadingContent = { Icon(painterResource(R.drawable.ic_sym_language), contentDescription = null) },
                        supportingContent = { Text(entry.ip) },
                        trailingContent = {
                            IconButton(onClick = { viewModel.delete(index) }) {
                                Icon(painterResource(R.drawable.ic_sym_delete), contentDescription = stringResource(R.string.action_delete))
                            }
                        },
                    ) {
                        Text(entry.domain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    editing?.let { index ->
        EntryDialog(
            entry = state.entries?.getOrNull(index),
            onDismiss = { editing = null },
            onConfirm = { entry ->
                viewModel.put(entry, index.takeIf { it >= 0 })
                editing = null
            },
        )
    }
    if (showUnsaved) {
        UnsavedChangesDialog(
            onKeepEditing = { showUnsaved = false },
            onDiscard = { showUnsaved = false; onClose() },
            onSave = { showUnsaved = false; viewModel.save(); onClose() },
        )
    }
}

@Composable
private fun EntryDialog(entry: CustomIPEntry?, onDismiss: () -> Unit, onConfirm: (CustomIPEntry) -> Unit) {
    var domain by rememberSaveable { mutableStateOf(entry?.domain.orEmpty()) }
    var ip by rememberSaveable { mutableStateOf(entry?.ip.orEmpty()) }
    val domainError = domain.isNotEmpty() && !CustomIPsViewModel.isValidDomain(domain)
    val ipError = ip.isNotEmpty() && !CustomIPsViewModel.isValidIp(ip)
    val valid = domain.isNotEmpty() && ip.isNotEmpty() && !domainError && !ipError
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (entry == null) R.string.ips_dialog_add else R.string.ips_dialog_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it.trim().lowercase() },
                    label = { Text(stringResource(R.string.ips_domain)) },
                    placeholder = { Text("example.com") },
                    supportingText = if (domainError) { { Text(stringResource(R.string.ips_domain_error)) } } else null,
                    isError = domainError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it.trim() },
                    label = { Text(stringResource(R.string.ips_ip)) },
                    placeholder = { Text("93.184.215.14") },
                    supportingText = if (ipError) { { Text(stringResource(R.string.error_invalid_ip)) } } else null,
                    isError = ipError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(CustomIPEntry(domain, ip)) }, enabled = valid) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
