package com.nomoresat.dpitunnelcli.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import com.nomoresat.dpitunnelcli.R
import com.nomoresat.dpitunnelcli.ui.apps.AppsScreen
import com.nomoresat.dpitunnelcli.ui.components.EmptyState
import com.nomoresat.dpitunnelcli.ui.customips.CustomIPsScreen
import com.nomoresat.dpitunnelcli.ui.editprofile.EditProfileScreen
import com.nomoresat.dpitunnelcli.ui.home.HomeScreen
import com.nomoresat.dpitunnelcli.ui.profiles.ProfilesScreen
import com.nomoresat.dpitunnelcli.ui.settings.SettingsScreen
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** The Home destination and the base of the back stack. */
@Serializable data object TabsKey : NavKey
@Serializable private data object ProfilesKey : NavKey
@Serializable private data object SettingsKey : NavKey
/** [id] null creates a new profile. */
@Serializable data class EditProfileKey(val id: Long?) : NavKey
@Serializable data object AppsKey : NavKey
@Serializable data object CustomIPsKey : NavKey

private enum class Tab(
    val key: NavKey,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    @DrawableRes val selectedIcon: Int,
) {
    HOME(TabsKey, R.string.nav_home, R.drawable.ic_sym_home, R.drawable.ic_sym_home_fill),
    PROFILES(ProfilesKey, R.string.nav_profiles, R.drawable.ic_sym_tune, R.drawable.ic_sym_tune_fill),
    SETTINGS(SettingsKey, R.string.nav_settings, R.drawable.ic_sym_settings, R.drawable.ic_sym_settings_fill),
}

private enum class RootState { CHECKING, GRANTED, DENIED }

@Composable
fun App() {
    var rootState by rememberSaveable { mutableStateOf(RootState.CHECKING) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        rootState = RootState.CHECKING
        rootState = withContext(Dispatchers.IO) {
            // A shell cached from a denied attempt stays non-root: drop it so we ask again
            if (attempt > 0) Shell.getCachedShell()?.takeIf { !it.isRoot }?.close()
            if (Shell.getShell().isRoot) RootState.GRANTED else RootState.DENIED
        }
    }
    AnimatedContent(
        targetState = rootState,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "root",
    ) { state ->
        when (state) {
            RootState.CHECKING -> Surface(Modifier.fillMaxSize()) {
                Box(contentAlignment = Alignment.Center) {
                    LoadingIndicator(Modifier.size(64.dp))
                }
            }
            RootState.DENIED -> Surface(Modifier.fillMaxSize()) {
                Box(contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = R.drawable.ic_sym_lock,
                        title = stringResource(R.string.root_title),
                        message = stringResource(R.string.root_message),
                    ) {
                        Button(onClick = { attempt++ }) { Text(stringResource(R.string.action_retry)) }
                    }
                }
            }
            RootState.GRANTED -> MainNavigation()
        }
    }
}

@Composable
private fun MainNavigation() {
    val backStack = rememberNavBackStack(TabsKey)
    val tabState = rememberSaveableStateHolder()
    val tabViewModelOwner = checkNotNull(LocalViewModelStoreOwner.current)
    val motion = MaterialTheme.motionScheme
    val offsetSpec = motion.defaultSpatialSpec<IntOffset>()
    val fadeSpec = motion.defaultEffectsSpec<Float>()
    val tabFade = tween<Float>(durationMillis = 300)

    fun selectTab(tab: Tab) {
        val current = backStack.last()
        if (current == tab.key || Tab.entries.none { it.key == current }) return
        // Home is the back destination from either of the other tabs. Replace the
        // selected tab in one update so a tab switch never passes through Home.
        Snapshot.withMutableSnapshot {
            if (tab == Tab.HOME) backStack.removeAt(1)
            else if (backStack.size == 1) backStack.add(tab.key)
            else backStack[1] = tab.key
        }
    }

    fun goBack() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    @Composable
    fun ShowTab(tab: Tab, content: @Composable () -> Unit) {
        TabScreen(tab, ::selectTab) {
            // Keep each tab's state when moving between tabs removes it from the stack.
            CompositionLocalProvider(LocalViewModelStoreOwner provides tabViewModelOwner) {
                tabState.SaveableStateProvider(tab.name, content)
            }
        }
    }

    val tabMetadata = mapOf(TAB_METADATA_KEY to true)
    NavDisplay(
        backStack = backStack,
        modifier = Modifier.fillMaxSize(),
        onBack = ::goBack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = {
            if (initialState.isTab() && targetState.isTab()) {
                // Keep the old tab opaque until the new tab finishes fading in over it.
                fadeIn(tabFade) togetherWith ExitTransition.KeepUntilTransitionsFinished
            } else {
                (slideInHorizontally(offsetSpec) { it / 10 } + fadeIn(fadeSpec)) togetherWith
                    (slideOutHorizontally(offsetSpec) { -it / 10 } + fadeOut(fadeSpec))
            }
        },
        popTransitionSpec = {
            if (initialState.isTab() && targetState.isTab()) {
                // On a pop, NavDisplay draws the previous scene below the outgoing tab.
                EnterTransition.None togetherWith fadeOut(tabFade)
            } else {
                ContentTransform(
                    slideInHorizontally(offsetSpec) { -it / 10 } + fadeIn(fadeSpec),
                    slideOutHorizontally(offsetSpec) { it / 10 } + fadeOut(fadeSpec),
                    targetContentZIndex = -1f,
                )
            }
        },
        predictivePopTransitionSpec = {
            // Fade the outgoing screen over the previous one with both layouts held in place.
            ContentTransform(
                EnterTransition.None,
                fadeOut(tween(durationMillis = 300, easing = LinearEasing)),
                targetContentZIndex = -1f,
            )
        },
        entryProvider = entryProvider {
            entry<TabsKey>(metadata = tabMetadata) {
                ShowTab(Tab.HOME) {
                    HomeScreen(
                        onOpenProfiles = { selectTab(Tab.PROFILES) },
                        onNewProfile = { backStack.add(EditProfileKey(null)) },
                        onOpenProfile = { backStack.add(EditProfileKey(it)) },
                        onOpenSettings = { selectTab(Tab.SETTINGS) },
                        onChooseApps = { backStack.add(AppsKey) },
                    )
                }
            }
            entry<ProfilesKey>(metadata = tabMetadata) {
                ShowTab(Tab.PROFILES) {
                    ProfilesScreen(
                        onEdit = { backStack.add(EditProfileKey(it)) },
                        onNew = { backStack.add(EditProfileKey(null)) },
                    )
                }
            }
            entry<SettingsKey>(metadata = tabMetadata) {
                ShowTab(Tab.SETTINGS) {
                    SettingsScreen(
                        onOpenApps = { backStack.add(AppsKey) },
                        onOpenCustomIPs = { backStack.add(CustomIPsKey) },
                    )
                }
            }
            entry<EditProfileKey> { key ->
                EditProfileScreen(id = key.id, onClose = ::goBack)
            }
            entry<AppsKey> {
                AppsScreen(onClose = ::goBack)
            }
            entry<CustomIPsKey> {
                CustomIPsScreen(onClose = ::goBack)
            }
        },
    )
}

private const val TAB_METADATA_KEY = "topLevelTab"

private fun Scene<NavKey>.isTab(): Boolean =
    entries.lastOrNull()?.metadata?.get(TAB_METADATA_KEY) == true

@Composable
private fun TabScreen(tab: Tab, onSelect: (Tab) -> Unit, content: @Composable () -> Unit) {
    NavigationSuiteScaffold(
        navigationItems = {
            Tab.entries.forEach { item ->
                val selected = item == tab
                NavigationSuiteItem(
                    selected = selected,
                    onClick = { onSelect(item) },
                    icon = {
                        Icon(painterResource(if (selected) item.selectedIcon else item.icon), contentDescription = null)
                    },
                    label = { Text(stringResource(item.label)) },
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        content = content,
    )
}
