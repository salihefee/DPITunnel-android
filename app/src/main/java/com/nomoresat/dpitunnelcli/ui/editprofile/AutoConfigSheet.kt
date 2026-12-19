package com.nomoresat.dpitunnelcli.ui.editprofile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nomoresat.dpitunnelcli.R
import kotlinx.coroutines.launch

@Composable
fun AutoConfigSheet(viewModel: EditProfileViewModel, onDismiss: () -> Unit) {
    val state by viewModel.autoConfig.collectAsStateWithLifecycle()
    val log by viewModel.autoConfigLog.collectAsStateWithLifecycle()
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    var domain by rememberSaveable { mutableStateOf("") }
    var showLog by rememberSaveable { mutableStateOf(false) }

    val dismiss: () -> Unit = {
        viewModel.stopAutoConfig()
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = { viewModel.stopAutoConfig(); onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AnimatedContent(
                targetState = state,
                contentKey = { it::class },
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "autoconfig",
            ) { current ->
                when (current) {
                    AutoConfigState.Idle -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.auto_title), style = MaterialTheme.typography.headlineSmallEmphasized)
                        Text(
                            stringResource(R.string.edit_auto_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val start = { if (domain.isNotBlank()) viewModel.startAutoConfig(domain) }
                        OutlinedTextField(
                            value = domain,
                            onValueChange = { domain = it.trim() },
                            label = { Text(stringResource(R.string.auto_domain)) },
                            placeholder = { Text(stringResource(R.string.auto_domain_placeholder)) },
                            supportingText = { Text(stringResource(R.string.auto_domain_supporting)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { start() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                            TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) }
                            Button(onClick = start, enabled = domain.isNotBlank()) { Text(stringResource(R.string.auto_start)) }
                        }
                    }
                    is AutoConfigState.Running -> {
                        val progress = (state as? AutoConfigState.Running)?.progress ?: current.progress
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ContainedLoadingIndicator(Modifier.size(72.dp))
                            Text(
                                stringResource(R.string.auto_running, progress),
                                style = MaterialTheme.typography.titleMediumEmphasized,
                            )
                            LinearWavyProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                OutlinedButton(onClick = viewModel::stopAutoConfig) { Text(stringResource(R.string.auto_stop)) }
                            }
                        }
                    }
                    AutoConfigState.Success -> Result(
                        icon = R.drawable.ic_sym_check,
                        title = stringResource(R.string.auto_success_title),
                        message = stringResource(R.string.auto_success_message),
                        success = true,
                    ) {
                        Button(onClick = dismiss) { Text(stringResource(R.string.action_done)) }
                    }
                    is AutoConfigState.Failed -> Result(
                        icon = R.drawable.ic_sym_warning,
                        title = stringResource(R.string.auto_error_title),
                        message = stringResource(
                            when (current.error) {
                                AutoConfigError.NO_ATTACKS -> R.string.auto_error_no_attacks
                                AutoConfigError.RESOLVE -> R.string.auto_error_resolve
                                AutoConfigError.HOPS -> R.string.auto_error_hops
                                AutoConfigError.PARSE -> R.string.auto_error_parse
                                AutoConfigError.EXCEPTION -> R.string.auto_error_exception
                            }
                        ),
                        success = false,
                    ) {
                        TextButton(onClick = dismiss) { Text(stringResource(R.string.action_close)) }
                        Button(onClick = viewModel::stopAutoConfig) { Text(stringResource(R.string.action_retry)) }
                    }
                }
            }

            val logText = (state as? AutoConfigState.Failed)?.detail ?: log
            if (state != AutoConfigState.Idle && !logText.isNullOrBlank()) {
                TextButton(onClick = { showLog = !showLog }) {
                    Text(stringResource(if (showLog) R.string.auto_hide_log else R.string.auto_show_log))
                }
                AnimatedVisibility(visible = showLog) {
                    LogView(logText)
                }
            }
        }
    }
}

@Composable
private fun Result(
    icon: Int,
    title: String,
    message: String,
    success: Boolean,
    actions: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = (if (success) MaterialShapes.Cookie9Sided else MaterialShapes.Pill).toShape(),
            color = if (success) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
            contentColor = if (success) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(36.dp))
            }
        }
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { actions() }
    }
}

@Composable
private fun LogView(text: String) {
    val scroll = rememberScrollState()
    LaunchedEffect(text) { scroll.animateScrollTo(scroll.maxValue) }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            softWrap = false,
            modifier = Modifier
                .heightIn(max = 240.dp)
                .verticalScroll(scroll)
                .horizontalScroll(rememberScrollState())
                .padding(12.dp),
        )
    }
}
