package com.nomoresat.dpitunnelcli.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nomoresat.dpitunnelcli.R
import com.nomoresat.dpitunnelcli.domain.entities.ProxyMode
import com.nomoresat.dpitunnelcli.ui.components.ConnectedChoice
import com.nomoresat.dpitunnelcli.ui.components.ContentItem
import com.nomoresat.dpitunnelcli.ui.components.InfoItem
import com.nomoresat.dpitunnelcli.ui.components.ItemLabel
import com.nomoresat.dpitunnelcli.ui.components.NavigationItem
import com.nomoresat.dpitunnelcli.ui.components.NumberField
import com.nomoresat.dpitunnelcli.ui.components.Position
import com.nomoresat.dpitunnelcli.ui.components.ScreenPadding
import com.nomoresat.dpitunnelcli.ui.components.SectionHeader
import com.nomoresat.dpitunnelcli.ui.components.SegmentedGroup
import com.nomoresat.dpitunnelcli.ui.components.SwitchItem
import com.nomoresat.dpitunnelcli.ui.components.numberError
import com.nomoresat.dpitunnelcli.utils.Constants
import com.nomoresat.dpitunnelcli.utils.Utils

@Composable
fun SettingsScreen(onOpenApps: () -> Unit, onOpenCustomIPs: () -> Unit) {
    val context = LocalContext.current
    val viewModel: SettingsViewModel = viewModel { SettingsViewModel(context) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showAddress by rememberSaveable { mutableStateOf(false) }

    // Pick up changes made on the apps and custom IPs screens, and the tunnel state
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.refresh() }
    }
    val importedText = stringResource(R.string.settings_import_ca_done)
    val failedText = stringResource(R.string.settings_import_failed)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            snackbarHostState.showSnackbar(
                when (event) {
                    SettingsEvent.CaImported -> importedText
                    SettingsEvent.ImportFailed -> failedText
                }
            )
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importCa)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            AnimatedVisibility(visible = state.tunnelRunning) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ScreenPadding, vertical = 8.dp),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_sym_info), contentDescription = null)
                        Spacer(Modifier.size(12.dp))
                        Text(stringResource(R.string.settings_running_note), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            SectionHeader(stringResource(R.string.settings_section_general))
            SegmentedGroup {
                SwitchItem(
                    position = Position(0, 1),
                    title = stringResource(R.string.settings_start_on_boot),
                    supporting = stringResource(R.string.settings_start_on_boot_supporting),
                    icon = R.drawable.ic_sym_power_settings_new,
                    checked = state.startOnBoot,
                    onCheckedChange = viewModel::setStartOnBoot,
                )
            }

            SectionHeader(stringResource(R.string.settings_section_proxy))
            val transparent = state.proxyMode == ProxyMode.TRANSPARENT
            val proxyCount = if (transparent) 4 else 3
            SegmentedGroup {
                ContentItem(Position(0, proxyCount), icon = R.drawable.ic_sym_swap_horiz) {
                    ItemLabel(stringResource(R.string.settings_mode))
                    ConnectedChoice(
                        options = ProxyMode.entries,
                        selected = state.proxyMode,
                        onSelect = viewModel::setProxyMode,
                        label = {
                            stringResource(
                                if (it == ProxyMode.TRANSPARENT) R.string.settings_mode_transparent else R.string.settings_mode_http
                            )
                        },
                    )
                    Text(
                        stringResource(
                            if (transparent) R.string.settings_mode_transparent_supporting else R.string.settings_mode_http_supporting
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AnimatedVisibility(visible = transparent) {
                    NavigationItem(
                        position = Position(1, 4),
                        title = stringResource(R.string.settings_apps),
                        supporting = if (state.proxifiedApps == 0) stringResource(R.string.settings_apps_none)
                            else pluralStringResource(R.plurals.settings_apps_count, state.proxifiedApps, state.proxifiedApps),
                        icon = R.drawable.ic_sym_apps,
                        onClick = onOpenApps,
                    )
                }
                SwitchItem(
                    position = Position(proxyCount - 2, proxyCount),
                    title = stringResource(R.string.settings_system_wide),
                    supporting = stringResource(R.string.settings_system_wide_supporting),
                    icon = R.drawable.ic_sym_public,
                    checked = state.systemWide,
                    onCheckedChange = viewModel::setSystemWide,
                )
                NavigationItem(
                    position = Position(proxyCount - 1, proxyCount),
                    title = stringResource(R.string.settings_address),
                    supporting = "${state.ip ?: stringResource(R.string.settings_address_any)}:${state.port}",
                    icon = R.drawable.ic_sym_lan,
                    onClick = { showAddress = true },
                    trailing = { Icon(painterResource(R.drawable.ic_sym_edit), contentDescription = null) },
                )
            }

            SectionHeader(stringResource(R.string.settings_section_dns))
            SegmentedGroup {
                NavigationItem(
                    position = Position(0, 1),
                    title = stringResource(R.string.settings_custom_ips),
                    supporting = stringResource(R.string.settings_custom_ips_supporting),
                    icon = R.drawable.ic_sym_dns,
                    onClick = onOpenCustomIPs,
                )
            }

            SectionHeader(stringResource(R.string.settings_section_certificates))
            SegmentedGroup {
                SwitchItem(
                    position = Position(0, 2),
                    title = stringResource(R.string.settings_custom_ca),
                    supporting = stringResource(
                        if (state.hasImportedCa) R.string.settings_custom_ca_supporting else R.string.settings_custom_ca_none
                    ),
                    icon = R.drawable.ic_sym_shield,
                    checked = state.customCa,
                    enabled = state.hasImportedCa,
                    onCheckedChange = viewModel::setCustomCa,
                )
                NavigationItem(
                    position = Position(1, 2),
                    title = stringResource(R.string.settings_import_ca),
                    supporting = stringResource(R.string.settings_import_ca_supporting),
                    icon = R.drawable.ic_sym_upload_file,
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    trailing = null,
                )
            }

            SectionHeader(stringResource(R.string.settings_section_about))
            SegmentedGroup {
                InfoItem(
                    position = Position(0, 1),
                    title = stringResource(R.string.settings_version),
                    supporting = state.version,
                    icon = R.drawable.ic_sym_info,
                )
            }
        }
    }

    if (showAddress) {
        AddressDialog(
            ip = state.ip,
            port = state.port,
            onDismiss = { showAddress = false },
            onConfirm = { ip, port ->
                viewModel.setAddress(ip, port)
                showAddress = false
            },
        )
    }
}

@Composable
private fun AddressDialog(ip: String?, port: Int, onDismiss: () -> Unit, onConfirm: (String?, Int) -> Unit) {
    var ipText by rememberSaveable { mutableStateOf(ip.orEmpty()) }
    var portText by rememberSaveable { mutableStateOf(port.toString()) }
    val ipError = ipText.isNotBlank() && (!Utils.validateIp(ipText.trim()) || ipText.contains(':'))
    val portError = numberError(portText, Constants.SERVER_PORT_RANGE, allowEmpty = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_address)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ipText,
                    onValueChange = { ipText = it.trim() },
                    label = { Text(stringResource(R.string.settings_ip)) },
                    placeholder = { Text("127.0.0.1") },
                    supportingText = {
                        Text(stringResource(if (ipError) R.string.error_invalid_ip else R.string.settings_ip_supporting))
                    },
                    isError = ipError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                )
                NumberField(
                    value = portText,
                    onValueChange = { portText = it },
                    label = stringResource(R.string.settings_port),
                    range = Constants.SERVER_PORT_RANGE,
                    allowEmpty = false,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(ipText.trim().ifEmpty { null }, portText.toInt()) },
                enabled = !ipError && !portError,
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
