package com.nomoresat.dpitunnelcli.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nomoresat.dpitunnelcli.R
import com.nomoresat.dpitunnelcli.domain.entities.Profile
import com.nomoresat.dpitunnelcli.ui.components.ItemAlignment
import com.nomoresat.dpitunnelcli.ui.components.EmptyState
import com.nomoresat.dpitunnelcli.ui.components.ScreenPadding
import com.nomoresat.dpitunnelcli.ui.components.segmentedItemColors
import com.nomoresat.dpitunnelcli.ui.editprofile.attackSummary

@Composable
fun ProfilesScreen(onEdit: (Long) -> Unit, onNew: () -> Unit) {
    val context = LocalContext.current
    val viewModel: ProfilesViewModel = viewModel { ProfilesViewModel(context) }
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()

    val deletedText = stringResource(R.string.profiles_deleted)
    val undoText = stringResource(R.string.action_undo)
    val needsNetworkText = stringResource(R.string.profiles_needs_network)
    val editText = stringResource(R.string.action_edit)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ProfilesEvent.Deleted -> {
                    val result = snackbarHostState.showSnackbar(deletedText, undoText, duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(event.profile)
                }
                is ProfilesEvent.NeedsNetwork -> {
                    val result = snackbarHostState.showSnackbar(needsNetworkText, editText)
                    if (result == SnackbarResult.ActionPerformed) onEdit(event.id)
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.profiles_title)) },
                subtitle = { Text(stringResource(R.string.profiles_subtitle), maxLines = 2) },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNew,
                expanded = !listState.canScrollBackward,
                icon = { Icon(painterResource(R.drawable.ic_sym_add), contentDescription = null) },
                text = { Text(stringResource(R.string.profiles_new)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val list = profiles
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
            list.isEmpty() -> Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = R.drawable.ic_sym_tune,
                    title = stringResource(R.string.profiles_empty_title),
                    message = stringResource(R.string.profiles_empty_message),
                )
            }
            else -> LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = ScreenPadding,
                    end = ScreenPadding,
                    top = padding.calculateTopPadding() + 8.dp,
                    // Room for the FAB above the last item
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                itemsIndexed(list, key = { _, p -> p.id ?: 0L }) { index, profile ->
                    ProfileItem(
                        profile = profile,
                        index = index,
                        count = list.size,
                        onClick = { profile.id?.let(onEdit) },
                        onEnabledChange = { viewModel.setEnabled(profile, it) },
                        onMakeDefault = { viewModel.makeDefault(profile) },
                        onDelete = { viewModel.delete(profile) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileItem(
    profile: Profile,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onMakeDefault: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = profile.default || profile.enabled
    val title = profile.displayName().ifBlank {
        stringResource(if (profile.default) R.string.profiles_default else R.string.profiles_unnamed)
    }
    val network = when {
        profile.default -> stringResource(R.string.profiles_default_supporting)
        profile.name.isBlank() -> stringResource(R.string.profiles_no_network)
        else -> profile.name
    }
    SegmentedListItem(
        verticalAlignment = ItemAlignment,
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedItemColors(),
        modifier = modifier,
        leadingContent = { ProfileIcon(profile, active) },
        overlineContent = if (profile.default) {
            { Text(stringResource(R.string.profiles_default), color = MaterialTheme.colorScheme.primary) }
        } else null,
        supportingContent = {
            Text(
                "$network\n${attackSummary(profile)}",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!profile.default) {
                    Switch(checked = profile.enabled, onCheckedChange = onEnabledChange)
                }
                ProfileMenu(isDefault = profile.default, onMakeDefault = onMakeDefault, onDelete = onDelete)
            }
        },
    ) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ProfileIcon(profile: Profile, active: Boolean) {
    val icon = when {
        profile.default -> R.drawable.ic_sym_star_fill
        profile.name.contains(':') -> R.drawable.ic_sym_wifi
        else -> R.drawable.ic_sym_router
    }
    Surface(
        shape = (if (profile.default) MaterialShapes.Cookie9Sided else MaterialShapes.Circle).toShape(),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ProfileMenu(isDefault: Boolean, onMakeDefault: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_sym_more_vert), contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (!isDefault) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.profiles_set_default)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_sym_star), contentDescription = null) },
                    onClick = { expanded = false; onMakeDefault() },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_sym_delete), contentDescription = null) },
                onClick = { expanded = false; onDelete() },
            )
        }
    }
}
