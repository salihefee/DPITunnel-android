package com.nomoresat.dpitunnelcli.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nomoresat.dpitunnelcli.R

/** Horizontal padding for screen content. */
val ScreenPadding = 16.dp

/** Title above a group of segmented list items. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(start = ScreenPadding + 4.dp, end = ScreenPadding, top = 20.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

/**
 * A group of segmented list items: items sit close together, with large corners on the outside
 * of the group. Each item takes its position to pick its shape.
 */
@Composable
fun SegmentedGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.padding(horizontal = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        content = content,
    )
}

/** Colours for segmented list items: a tonal container that stands out from the screen background. */
@Composable
fun segmentedItemColors() = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
)

/**
 * Leading icons and trailing controls are always centred. By default list items top-align them
 * once the text wraps to three lines, which looks ragged when such items sit next to shorter ones.
 */
val ItemAlignment = Alignment.CenterVertically

/** Position of an item within a [SegmentedGroup]. */
data class Position(val index: Int, val count: Int)

@Composable
fun SwitchItem(
    position: Position,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    supporting: String? = null,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) {
    // The clickable (not the "checked") item style: a switched-on setting isn't a selection, and
    // the switch already shows the state
    val state = if (checked) ToggleableState.On else ToggleableState.Off
    SegmentedListItem(
        verticalAlignment = ItemAlignment,
        onClick = { onCheckedChange(!checked) },
        shapes = ListItemDefaults.segmentedShapes(position.index, position.count),
        enabled = enabled,
        modifier = Modifier.semantics {
            role = Role.Switch
            toggleableState = state
        },
        leadingContent = icon?.let { { Icon(painterResource(it), contentDescription = null) } },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        colors = segmentedItemColors(),
    ) { Text(title) }
}

@Composable
fun NavigationItem(
    position: Position,
    title: String,
    onClick: () -> Unit,
    supporting: String? = null,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = {
        Icon(painterResource(R.drawable.ic_sym_chevron_right), contentDescription = null)
    },
) {
    SegmentedListItem(
        verticalAlignment = ItemAlignment,
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(position.index, position.count),
        enabled = enabled,
        leadingContent = icon?.let { { Icon(painterResource(it), contentDescription = null) } },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = trailing,
        colors = segmentedItemColors(),
    ) { Text(title) }
}

/** A segmented group item that only shows information. */
@Composable
fun InfoItem(position: Position, title: String, supporting: String? = null, @DrawableRes icon: Int? = null) {
    SegmentedListItem(
        verticalAlignment = ItemAlignment,
        shapes = ListItemDefaults.segmentedShapes(position.index, position.count),
        leadingContent = icon?.let { { Icon(painterResource(it), contentDescription = null) } },
        supportingContent = supporting?.let { { Text(it) } },
        colors = segmentedItemColors(),
    ) { Text(title) }
}

/** A segmented group item holding arbitrary content, such as text fields or a button group. */
@Composable
fun ContentItem(
    position: Position,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    @DrawableRes icon: Int? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = ListItemDefaults.segmentedShapes(position.index, position.count).shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(contentPadding)) {
            if (icon != null) {
                // Same geometry as a list item's leading icon, so the text lines up with the
                // titles of the items around it
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = ItemIconGap),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

/** Space between a list item's leading icon and its text. */
private val ItemIconGap = 12.dp

/** Label and supporting text above a control inside a [ContentItem]. */
@Composable
fun ItemLabel(title: String, supporting: String? = null) {
    Column {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        supporting?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Single-choice connected button group, the Expressive replacement for a spinner. */
@Composable
fun <T> ConnectedChoice(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, option ->
            ToggleButton(
                checked = option == selected,
                onCheckedChange = { onSelect(option) },
                enabled = enabled,
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                // Tighter than the default so four options fit on a phone
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Text(label(option), maxLines = 1)
            }
        }
    }
}

/**
 * Text field for a whole number in [range]. Shows an error while the text is not a number in
 * range; [onValueChange] gets the text as typed.
 */
@Composable
fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    range: IntRange,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    enabled: Boolean = true,
    allowEmpty: Boolean = true,
) {
    val error = numberError(value, range, allowEmpty)
    OutlinedTextField(
        value = value,
        onValueChange = { new -> onValueChange(new.filter { it.isDigit() }.take(range.last.toString().length)) },
        label = { Text(label) },
        placeholder = { Text(stringResource(R.string.value_range, range.first, range.last)) },
        supportingText = (if (error) stringResource(R.string.error_value_range, range.first, range.last) else supporting)
            ?.let { { Text(it) } },
        isError = error,
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = modifier.fillMaxWidth(),
    )
}

fun numberError(value: String, range: IntRange, allowEmpty: Boolean = true): Boolean =
    if (value.isEmpty()) !allowEmpty else value.toIntOrNull()?.let { it !in range } ?: true

/** Large shape with an icon, used for empty and blocking states. */
@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialShapes.Cookie9Sided.toShape(),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(112.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(48.dp))
            }
        }
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action?.let {
            Box(Modifier.padding(top = 8.dp)) { it() }
        }
    }
}

/** Asks whether to discard unsaved changes. */
@Composable
fun UnsavedChangesDialog(onKeepEditing: () -> Unit, onDiscard: () -> Unit, onSave: (() -> Unit)?) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text(stringResource(R.string.unsaved_title)) },
        text = { Text(stringResource(R.string.unsaved_message)) },
        confirmButton = {
            if (onSave != null)
                TextButton(onClick = onSave) { Text(stringResource(R.string.action_save)) }
            else
                TextButton(onClick = onDiscard) { Text(stringResource(R.string.action_discard)) }
        },
        dismissButton = {
            Row {
                if (onSave != null)
                    TextButton(onClick = onDiscard) { Text(stringResource(R.string.action_discard)) }
                TextButton(onClick = onKeepEditing) { Text(stringResource(R.string.unsaved_keep_editing)) }
            }
        },
    )
}
