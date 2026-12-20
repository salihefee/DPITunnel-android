package com.nomoresat.dpitunnelcli.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nomoresat.dpitunnelcli.R
import com.nomoresat.dpitunnelcli.domain.entities.ProxyMode
import com.nomoresat.dpitunnelcli.ui.components.MorphShape
import com.nomoresat.dpitunnelcli.ui.components.InfoItem
import com.nomoresat.dpitunnelcli.ui.components.NavigationItem
import com.nomoresat.dpitunnelcli.ui.profiles.displayName
import com.nomoresat.dpitunnelcli.ui.components.Position
import com.nomoresat.dpitunnelcli.ui.components.ScreenPadding
import com.nomoresat.dpitunnelcli.ui.components.SectionHeader
import com.nomoresat.dpitunnelcli.ui.components.SegmentedGroup

@Composable
fun HomeScreen(
    onOpenProfiles: () -> Unit,
    onNewProfile: () -> Unit,
    onChooseApps: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: HomeViewModel = viewModel { HomeViewModel(context) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.monitor() }
    }
    val startFailed = stringResource(R.string.home_start_failed)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                HomeEvent.StartFailed -> snackbarHostState.showSnackbar(startFailed)
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            TunnelToggle(
                status = state.status,
                enabled = !state.busy && (state.status == TunnelStatus.RUNNING || state.hasUsableProfile),
                onToggle = viewModel::toggle,
            )
            Spacer(Modifier.height(24.dp))
            StatusText(state.status, canStart = state.hasUsableProfile)
            Spacer(Modifier.height(16.dp))

            AnimatedVisibility(
                visible = state.needsRestart && state.status == TunnelStatus.RUNNING,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                NoticeCard(
                    icon = R.drawable.ic_sym_restart_alt,
                    title = stringResource(R.string.home_restart_title),
                    message = stringResource(R.string.home_restart_message),
                    action = stringResource(R.string.home_restart),
                    onAction = viewModel::restart,
                    tertiary = true,
                )
            }
            AnimatedVisibility(visible = state.status != TunnelStatus.CHECKING && !state.hasUsableProfile) {
                if (state.profileCount == 0) {
                    NoticeCard(
                        icon = R.drawable.ic_sym_tune,
                        title = stringResource(R.string.home_no_profiles_title),
                        message = stringResource(R.string.home_no_profiles_message),
                        action = stringResource(R.string.home_no_profiles_action),
                        onAction = onNewProfile,
                    )
                } else {
                    NoticeCard(
                        icon = R.drawable.ic_sym_tune,
                        title = stringResource(R.string.home_no_usable_title),
                        message = stringResource(R.string.home_no_usable_message),
                        action = stringResource(R.string.home_no_usable_action),
                        onAction = onOpenProfiles,
                    )
                }
            }
            AnimatedVisibility(
                visible = state.proxyMode == ProxyMode.TRANSPARENT && state.systemWide && state.proxifiedApps == 0,
            ) {
                NoticeCard(
                    icon = R.drawable.ic_sym_apps,
                    title = stringResource(R.string.home_no_apps_title),
                    message = stringResource(R.string.home_no_apps_message),
                    action = stringResource(R.string.home_no_apps_action),
                    onAction = onChooseApps,
                )
            }

            Details(
                state,
                onOpenProfiles = onOpenProfiles,
            )
        }
    }
}

@Composable
private fun StatusText(status: TunnelStatus, canStart: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(
                when (status) {
                    TunnelStatus.CHECKING -> R.string.home_status_checking
                    TunnelStatus.STOPPED -> R.string.home_status_off
                    TunnelStatus.STARTING -> R.string.home_status_starting
                    TunnelStatus.RUNNING -> R.string.home_status_on
                    TunnelStatus.STOPPING -> R.string.home_status_stopping
                }
            ),
            style = MaterialTheme.typography.headlineMediumEmphasized,
        )
        val hint = when (status) {
            TunnelStatus.STOPPED -> if (canStart) R.string.home_hint_off else null
            TunnelStatus.RUNNING -> R.string.home_hint_on
            else -> null
        }
        Text(
            text = hint?.let { stringResource(it) } ?: "",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The tunnel switch: a large shape that morphs from a circle into a scalloped "cookie" and slowly
 * turns while the tunnel runs.
 */
@Composable
private fun TunnelToggle(status: TunnelStatus, enabled: Boolean, onToggle: () -> Unit) {
    val on = status == TunnelStatus.RUNNING || status == TunnelStatus.STARTING
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme

    val morphProgress by animateFloatAsState(
        targetValue = if (on) 1f else 0f,
        animationSpec = motion.slowSpatialSpec(),
        label = "morph",
    )
    val container by animateColorAsState(
        if (on) colors.primary else colors.surfaceContainerHighest,
        animationSpec = motion.slowEffectsSpec(),
        label = "container",
    )
    val content by animateColorAsState(
        if (on) colors.onPrimary else colors.onSurfaceVariant,
        animationSpec = motion.slowEffectsSpec(),
        label = "content",
    )
    val rotation = if (status == TunnelStatus.RUNNING) {
        val transition = rememberInfiniteTransition(label = "spin")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 24_000, easing = LinearEasing), RepeatMode.Restart),
            label = "rotation",
        ).value
    } else 0f

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.92f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "press",
    )
    val shape: Shape = remember(morphProgress, rotation) {
        MorphShape(MaterialShapes.Circle, MaterialShapes.Cookie12Sided, morphProgress, rotation)
    }
    val description = stringResource(if (on) R.string.home_toggle_stop else R.string.home_toggle_start)
    val stateText = stringResource(if (on) R.string.home_status_on else R.string.home_status_off)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(232.dp)
            .scale(scale)
            .clip(shape)
            .background(if (enabled || on) container else container.copy(alpha = 0.6f))
            .toggleable(
                value = on,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = ripple(color = content),
                onValueChange = { onToggle() },
            )
            .semantics {
                contentDescription = description
                stateDescription = stateText
            },
    ) {
        if (status == TunnelStatus.STARTING || status == TunnelStatus.STOPPING || status == TunnelStatus.CHECKING) {
            LoadingIndicator(color = content, modifier = Modifier.size(96.dp))
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_sym_power_settings_new),
                contentDescription = null,
                tint = if (enabled || on) content else content.copy(alpha = 0.5f),
                modifier = Modifier.size(72.dp),
            )
        }
    }
}

@Composable
private fun NoticeCard(
    icon: Int,
    title: String,
    message: String,
    action: String,
    onAction: () -> Unit,
    tertiary: Boolean = false,
) {
    val colors = if (tertiary)
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    else
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    Card(
        colors = colors,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenPadding, vertical = 6.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(icon), contentDescription = null)
                Spacer(Modifier.size(12.dp))
                Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            }
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (tertiary)
                    Button(onClick = onAction) { Text(action) }
                else
                    FilledTonalButton(onClick = onAction) { Text(action) }
            }
        }
    }
}

@Composable
private fun Details(
    state: HomeState,
    onOpenProfiles: () -> Unit,
) {
    SectionHeader(stringResource(R.string.home_details), Modifier.fillMaxWidth())
    val mode = stringResource(
        if (state.proxyMode == ProxyMode.TRANSPARENT) R.string.home_mode_transparent else R.string.home_mode_http
    )
    val scope = stringResource(if (state.systemWide) R.string.home_mode_system_wide else R.string.home_mode_manual)
    val profiles = when {
        state.networkProfiles > 0 && state.hasDefault -> stringResource(
            R.string.home_profiles_and_default,
            pluralStringResource(R.plurals.home_profiles_count, state.networkProfiles, state.networkProfiles)
        )
        state.networkProfiles > 0 ->
            pluralStringResource(R.plurals.home_profiles_count, state.networkProfiles, state.networkProfiles)
        state.hasDefault -> stringResource(R.string.home_profiles_default_only)
        else -> stringResource(R.string.home_profiles_none)
    }
    // Keep showing the last active profile while its row animates away
    var lastActive by remember { mutableStateOf(state.active) }
    if (state.active != null) lastActive = state.active
    val showActive = state.active != null
    val count = if (showActive) 4 else 3
    val offset = count - 3
    SegmentedGroup {
        AnimatedVisibility(
            visible = showActive,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            lastActive?.let { active ->
                val name = active.profile?.displayName() ?: active.name
                val network = active.network?.let { stringResource(R.string.home_active_on, networkLabel(it)) }
                    ?: stringResource(R.string.home_active_no_network)
                InfoItem(
                    position = Position(0, 4),
                    title = stringResource(R.string.home_active),
                    supporting = "$name · $network",
                    icon = if (active.profile?.default == true) R.drawable.ic_sym_star_fill else R.drawable.ic_sym_router,
                )
            }
        }
        // Status rows only report the setup; Profiles in use is the way to change it
        InfoItem(
            position = Position(offset + 0, count),
            title = stringResource(R.string.home_mode),
            supporting = "$mode · $scope",
            icon = R.drawable.ic_sym_swap_horiz,
        )
        InfoItem(
            position = Position(offset + 1, count),
            title = stringResource(R.string.home_address),
            supporting = state.address,
            icon = R.drawable.ic_sym_lan,
        )
        NavigationItem(
            position = Position(offset + 2, count),
            title = stringResource(R.string.home_profiles),
            supporting = profiles,
            icon = R.drawable.ic_sym_tune,
            onClick = onOpenProfiles,
        )
    }
}

/** A readable name for a network the tunnel reports as "<interface>" or "<interface>:<Wi-Fi name>". */
@Composable
private fun networkLabel(network: String): String {
    val iface = network.substringBefore(':')
    val wifi = network.substringAfter(':', "")
    return when {
        wifi.isNotEmpty() -> stringResource(R.string.home_network_wifi, wifi)
        MOBILE_INTERFACES.any { iface.startsWith(it) } -> stringResource(R.string.home_network_mobile)
        else -> iface
    }
}

/** Interface name prefixes Android devices use for mobile data. */
private val MOBILE_INTERFACES = listOf("rmnet", "ccmni", "seth", "v4-rmnet", "wwan", "pdp")
