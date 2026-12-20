package com.nomoresat.dpitunnelcli.ui.editprofile

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nomoresat.dpitunnelcli.R
import com.nomoresat.dpitunnelcli.domain.entities.DesyncFirstAttack
import com.nomoresat.dpitunnelcli.domain.entities.DesyncZeroAttack
import com.nomoresat.dpitunnelcli.domain.entities.Profile
import com.nomoresat.dpitunnelcli.ui.components.ConnectedChoice
import com.nomoresat.dpitunnelcli.ui.components.ContentItem
import com.nomoresat.dpitunnelcli.ui.components.ItemLabel
import com.nomoresat.dpitunnelcli.ui.components.NumberField
import com.nomoresat.dpitunnelcli.ui.components.Position
import com.nomoresat.dpitunnelcli.ui.components.ScreenPadding
import com.nomoresat.dpitunnelcli.ui.components.SectionHeader
import com.nomoresat.dpitunnelcli.ui.components.SegmentedGroup
import com.nomoresat.dpitunnelcli.ui.components.SwitchItem
import com.nomoresat.dpitunnelcli.ui.components.UnsavedChangesDialog
import com.nomoresat.dpitunnelcli.utils.Constants
import kotlinx.coroutines.launch

@Composable
fun EditProfileScreen(id: Long?, onClose: () -> Unit) {
    val context = LocalContext.current
    val viewModel: EditProfileViewModel = viewModel(key = "edit-$id") { EditProfileViewModel(context, id) }
    val form by viewModel.form.collectAsStateWithLifecycle()
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showUnsaved by rememberSaveable { mutableStateOf(false) }
    var showAutoConfig by rememberSaveable { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val noNetworkText = stringResource(R.string.edit_no_network)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                EditEvent.Saved -> onClose()
                EditEvent.NoNetworkDetected -> snackbarHostState.showSnackbar(noNetworkText)
            }
        }
    }

    // Reading form above makes this recompose whenever a field changes
    val modified = form != null && viewModel.isModified
    BackHandler(enabled = modified) { showUnsaved = true }
    val close = { if (modified) showUnsaved = true else onClose() }

    // Network detection: the Wi-Fi name is only shared with location permission and location on
    val permissionText = stringResource(R.string.edit_location_permission)
    val locationOffText = stringResource(R.string.edit_location_disabled)
    val settingsText = stringResource(R.string.nav_settings)
    val detectNetwork = {
        viewModel.useCurrentNetwork()
        if (!isLocationEnabled(context)) scope.launch {
            val result = snackbarHostState.showSnackbar(locationOffText, settingsText)
            if (result == SnackbarResult.ActionPerformed)
                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) detectNetwork() else {
            viewModel.useCurrentNetwork()
            scope.launch { snackbarHostState.showSnackbar(permissionText) }
        }
    }
    val onUseCurrentNetwork = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
            detectNetwork()
        else
            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (viewModel.isNew) R.string.edit_title_new else R.string.edit_title_edit)) },
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(painterResource(R.drawable.ic_sym_close), contentDescription = stringResource(R.string.action_close))
                    }
                },
                actions = {
                    Button(onClick = viewModel::save, enabled = form != null, modifier = Modifier.padding(end = 8.dp)) {
                        Text(stringResource(R.string.action_save))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        // Until the profile is loaded, lay out a hidden form with placeholder values. Composing
        // the form for the first time is the expensive part of opening this screen; done here, it
        // happens in the same frame that starts the transition in, instead of halfway through it,
        // where the stall would make the transition jump. Filling in the loaded values is cheap.
        val placeholder = remember { ProfileForm.from(Constants.DEFAULT_PROFILE.copy()) }
        val loaded = form != null
        val f = form ?: placeholder
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (loaded) 1f else 0f }
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            NetworkSection(f, errors, viewModel::update, onUseCurrentNetwork)
            AutoConfigCard(onClick = { showAutoConfig = true })
            AttacksSection(f, viewModel::update)
            AnimatedVisibility(visible = f.sendsDecoys) {
                Column { DecoysSection(f, viewModel::update) }
            }
            SplitSection(f, viewModel::update)
            WindowSection(f, viewModel::update)
            DnsSection(f, errors, viewModel::update)
        }
    }

    if (showUnsaved) {
        UnsavedChangesDialog(
            onKeepEditing = { showUnsaved = false },
            onDiscard = { showUnsaved = false; onClose() },
            onSave = { showUnsaved = false; viewModel.save() },
        )
    }
    if (showAutoConfig) {
        AutoConfigSheet(viewModel, onDismiss = { showAutoConfig = false })
    }
}

private fun isLocationEnabled(context: Context): Boolean =
    (context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager)
        ?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false

private typealias Update = ((ProfileForm) -> ProfileForm) -> Unit

@Composable
private fun NetworkSection(f: ProfileForm, errors: FormErrors, update: Update, onUseCurrentNetwork: () -> Unit) {
    SectionHeader(stringResource(R.string.edit_section_network))
    SegmentedGroup {
        val count = if (f.isDefault) 2 else 3
        ContentItem(Position(0, count)) {
            OutlinedTextField(
                value = f.title,
                onValueChange = { v -> update { it.copy(title = v) } },
                label = { Text(stringResource(R.string.edit_name)) },
                placeholder = { Text(stringResource(R.string.edit_name_placeholder)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SwitchItem(
            position = Position(1, count),
            title = stringResource(R.string.edit_default),
            supporting = stringResource(R.string.edit_default_supporting),
            checked = f.isDefault,
            onCheckedChange = { v -> update { it.copy(isDefault = v) } },
        )
        AnimatedVisibility(visible = !f.isDefault) {
            ContentItem(Position(2, 3)) {
                OutlinedTextField(
                    value = f.network,
                    onValueChange = { v -> update { it.copy(network = v) } },
                    label = { Text(stringResource(R.string.edit_network_id)) },
                    placeholder = { Text("wlan0:MyWiFi") },
                    supportingText = {
                        Text(
                            stringResource(
                                when (errors.network) {
                                    NetworkError.MISSING -> R.string.edit_network_id_error
                                    NetworkError.RESERVED -> R.string.edit_network_id_default_error
                                    null -> R.string.edit_network_id_supporting
                                }
                            )
                        )
                    },
                    isError = errors.network != null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                FilledTonalButton(onClick = onUseCurrentNetwork) {
                    Icon(painterResource(R.drawable.ic_sym_wifi), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.edit_use_current_network))
                }
            }
        }
    }
}

@Composable
private fun AutoConfigCard(onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ScreenPadding, end = ScreenPadding, top = 24.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_sym_auto_awesome), contentDescription = null)
                Spacer(Modifier.size(12.dp))
                Text(stringResource(R.string.edit_auto_title), style = MaterialTheme.typography.titleMediumEmphasized)
            }
            Text(stringResource(R.string.edit_auto_message), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(onClick = onClick) { Text(stringResource(R.string.edit_auto_action)) }
            }
        }
    }
}

@Composable
private fun AttacksSection(f: ProfileForm, update: Update) {
    SectionHeader(stringResource(R.string.edit_section_attacks))
    SegmentedGroup {
        ContentItem(Position(0, 3)) {
            ItemLabel(stringResource(R.string.edit_zero_attack), stringResource(R.string.edit_zero_attack_supporting))
            ConnectedChoice(
                options = listOf(null) + DesyncZeroAttack.entries,
                selected = f.zeroAttack,
                onSelect = { v -> update { it.copy(zeroAttack = v) } },
                label = { zeroAttackLabel(it) },
            )
        }
        ContentItem(Position(1, 3)) {
            ItemLabel(stringResource(R.string.edit_first_attack), stringResource(R.string.edit_first_attack_supporting))
            ConnectedChoice(
                options = FirstMethod.entries,
                selected = f.firstMethod,
                onSelect = { v -> update { it.copy(firstMethod = v) } },
                label = { firstMethodLabel(it) },
            )
        }
        SwitchItem(
            position = Position(2, 3),
            title = stringResource(R.string.edit_send_fakes),
            supporting = stringResource(R.string.edit_send_fakes_supporting),
            checked = f.fakes && f.firstMethod != FirstMethod.NONE,
            enabled = f.firstMethod != FirstMethod.NONE,
            onCheckedChange = { v -> update { it.copy(fakes = v) } },
        )
    }
}

@Composable
private fun DecoysSection(f: ProfileForm, update: Update) {
    SectionHeader(stringResource(R.string.edit_section_fakes))
    val count = if (f.autoTtl) 2 else 3
    SegmentedGroup {
        SwitchItem(
            position = Position(0, count),
            title = stringResource(R.string.edit_auto_ttl),
            supporting = stringResource(R.string.edit_auto_ttl_supporting),
            checked = f.autoTtl,
            onCheckedChange = { v -> update { it.copy(autoTtl = v) } },
        )
        AnimatedVisibility(visible = !f.autoTtl) {
            ContentItem(Position(1, 3)) {
                NumberField(
                    value = f.ttl,
                    onValueChange = { v -> update { it.copy(ttl = v) } },
                    label = stringResource(R.string.edit_ttl),
                    range = Constants.TTL_VALUE_RANGE,
                )
            }
        }
        SwitchItem(
            position = Position(count - 1, count),
            title = stringResource(R.string.edit_wrong_seq),
            supporting = stringResource(R.string.edit_wrong_seq_supporting),
            checked = f.wrongSeq,
            onCheckedChange = { v -> update { it.copy(wrongSeq = v) } },
        )
    }
}

@Composable
private fun SplitSection(f: ProfileForm, update: Update) {
    SectionHeader(stringResource(R.string.edit_section_split))
    SegmentedGroup {
        ContentItem(Position(0, 2)) {
            NumberField(
                value = f.splitPosition,
                onValueChange = { v -> update { it.copy(splitPosition = v) } },
                label = stringResource(R.string.edit_split_position),
                supporting = stringResource(R.string.edit_split_position_supporting),
                range = Constants.SPLIT_POSITION_VALUE_RANGE,
            )
        }
        SwitchItem(
            position = Position(1, 2),
            title = stringResource(R.string.edit_split_at_sni),
            supporting = stringResource(R.string.edit_split_at_sni_supporting),
            checked = f.splitAtSni,
            onCheckedChange = { v -> update { it.copy(splitAtSni = v) } },
        )
    }
}

@Composable
private fun WindowSection(f: ProfileForm, update: Update) {
    SectionHeader(stringResource(R.string.edit_section_window))
    SegmentedGroup {
        ContentItem(Position(0, 1)) {
            NumberField(
                value = f.windowSize,
                onValueChange = { v -> update { it.copy(windowSize = v) } },
                label = stringResource(R.string.edit_window_size),
                range = Constants.TCP_WINDOW_SIZE_VALUE_RANGE,
            )
            NumberField(
                value = f.windowScale,
                onValueChange = { v -> update { it.copy(windowScale = v) } },
                label = stringResource(R.string.edit_window_scale),
                range = Constants.TCP_WINDOW_SCALE_FACTOR_VALUE_RANGE,
            )
        }
    }
}

@Composable
private fun DnsSection(f: ProfileForm, errors: FormErrors, update: Update) {
    SectionHeader(stringResource(R.string.edit_section_dns))
    SegmentedGroup {
        SwitchItem(
            position = Position(0, 2),
            title = stringResource(R.string.edit_doh),
            supporting = stringResource(R.string.edit_doh_supporting),
            checked = f.doh,
            onCheckedChange = { v -> update { it.copy(doh = v) } },
        )
        ContentItem(Position(1, 2)) {
            OutlinedTextField(
                value = f.dohServer,
                onValueChange = { v -> update { it.copy(dohServer = v) } },
                label = { Text(stringResource(R.string.edit_doh_server)) },
                placeholder = { Text(Constants.DEFAULT_PROFILE.dohServer!!) },
                isError = errors.dohServer,
                enabled = f.doh,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.dnsServer,
                onValueChange = { v -> update { it.copy(dnsServer = v) } },
                label = { Text(stringResource(R.string.edit_dns_server)) },
                placeholder = { Text(Constants.DEFAULT_PROFILE.inBuiltDNSIP!!) },
                supportingText = {
                    Text(stringResource(if (errors.dnsServer) R.string.error_invalid_ip else R.string.edit_dns_server_supporting))
                },
                isError = errors.dnsServer,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
fun zeroAttackLabel(attack: DesyncZeroAttack?): String = stringResource(
    when (attack) {
        null -> R.string.attack_zero_none
        DesyncZeroAttack.DESYNC_ZERO_FAKE -> R.string.attack_zero_fake
        DesyncZeroAttack.DESYNC_ZERO_RST -> R.string.attack_zero_rst
        DesyncZeroAttack.DESYNC_ZERO_RSTACK -> R.string.attack_zero_rstack
    }
)

@Composable
fun firstMethodLabel(method: FirstMethod): String = stringResource(
    when (method) {
        FirstMethod.NONE -> R.string.attack_first_none
        FirstMethod.DISORDER -> R.string.attack_first_disorder
        FirstMethod.SPLIT -> R.string.attack_first_split
    }
)

/** One line describing a profile's attacks, e.g. "Fake · Disorder + fakes". */
@Composable
fun attackSummary(profile: Profile): String {
    if (!profile.desyncAttacks || (profile.desyncZeroAttack == null && profile.desyncFirstAttack == null))
        return stringResource(R.string.attack_none)
    val parts = mutableListOf<String>()
    profile.desyncZeroAttack?.let { parts += zeroAttackLabel(it) }
    profile.desyncFirstAttack?.let { first ->
        val method = firstMethodLabel(
            when (first) {
                DesyncFirstAttack.DESYNC_FIRST_DISORDER, DesyncFirstAttack.DESYNC_FIRST_DISORDER_FAKE -> FirstMethod.DISORDER
                DesyncFirstAttack.DESYNC_FIRST_SPLIT, DesyncFirstAttack.DESYNC_FIRST_SPLIT_FAKE -> FirstMethod.SPLIT
            }
        )
        parts += if (first == DesyncFirstAttack.DESYNC_FIRST_DISORDER_FAKE || first == DesyncFirstAttack.DESYNC_FIRST_SPLIT_FAKE)
            stringResource(R.string.attack_with_fakes, method) else method
    }
    return parts.joinToString(" · ")
}
