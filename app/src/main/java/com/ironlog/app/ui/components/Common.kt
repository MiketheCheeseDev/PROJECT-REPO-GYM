package com.ironlog.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.model.SetType
import com.ironlog.app.domain.formatSeconds
import com.ironlog.app.ui.theme.Dimens
import com.ironlog.app.ui.theme.NumberFieldStyle

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = Dimens.l, bottom = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = Dimens.xxl, horizontal = Dimens.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(Dimens.s))
            action()
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
    dismissLabel: String = "Cancel",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(
                    confirmLabel,
                    color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    label: String? = null,
    placeholder: String? = null,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = label?.let { { Text(it) } },
                placeholder = placeholder?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()); onDismiss() }) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Rest time choices. [allowDefault] adds a "Default" option that stores null. 0 means no timer. */
@Composable
fun RestTimePickerDialog(
    current: Int?,
    defaultSeconds: Int,
    allowDefault: Boolean,
    allowOff: Boolean,
    onPick: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = buildList<Pair<String, Int?>> {
        if (allowDefault) add("Default (${formatSeconds(defaultSeconds)})" to null)
        if (allowOff) add("Off" to 0)
        listOf(30, 45, 60, 75, 90, 105, 120, 150, 180, 210, 240, 300).forEach { add(formatSeconds(it) to it) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rest timer") },
        text = {
            LazyColumn {
                items(options) { (label, value) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onPick(value); onDismiss() }
                            .padding(vertical = Dimens.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == current, onClick = { onPick(value); onDismiss() })
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** "1", "2", ... for normal sets; W/D/F in their colour for the other types. */
@Composable
fun SetTypeBadge(type: SetType, number: Int, modifier: Modifier = Modifier) {
    val color = setTypeColor(type)
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (type == SetType.NORMAL) number.toString() else type.short,
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
    }
}

@Composable
fun setTypeColor(type: SetType): Color = when (type) {
    SetType.NORMAL -> MaterialTheme.colorScheme.onSurface
    SetType.WARMUP -> Color(0xFFF2B33D)
    SetType.DROP -> Color(0xFF7FA8FF)
    SetType.FAILURE -> MaterialTheme.colorScheme.error
}

/**
 * Small centred number field for set rows. Keeps its own text while typing and only takes the
 * stored value when it really differs (e.g. filled from "previous"), so the cursor never jumps.
 */
@Composable
fun <T> SyncedNumberField(
    value: T?,
    format: (T?) -> String,
    parse: (String) -> T?,
    same: (T?, T?) -> Boolean,
    onValueChange: (T?) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    enabled: Boolean = true,
    highlight: Boolean = false,
) {
    var text by remember { mutableStateOf(format(value)) }
    LaunchedEffect(value) {
        if (!same(parse(text), value)) text = format(value)
    }
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = text,
        onValueChange = { new ->
            val allowed = new.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) || it == ':' }
            text = allowed
            onValueChange(parse(allowed))
        },
        enabled = enabled,
        singleLine = true,
        textStyle = NumberFieldStyle.copy(color = colors.onSurface, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Next,
        ),
        cursorBrush = SolidColor(colors.primary),
        modifier = modifier.height(Dimens.fieldHeight),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.fieldHeight)
                    .clip(MaterialTheme.shapes.small)
                    .background(if (highlight) Color.Transparent else colors.surfaceContainerHighest)
                    .padding(horizontal = Dimens.xs),
                contentAlignment = Alignment.Center,
            ) {
                if (text.isEmpty()) {
                    Text(
                        placeholder,
                        style = NumberFieldStyle,
                        color = colors.onSurfaceVariant.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
                inner()
            }
        },
    )
}

/** Value over label, used in rows of workout numbers. The number leads, the label follows. */
@Composable
fun StatItem(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Color.Unspecified) {
    Column(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Plain multi-line note field without a box. */
@Composable
fun NoteField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf(value) }
    LaunchedEffect(value) { if (value != text) text = value }
    BasicTextField(
        value = text,
        onValueChange = { text = it; onValueChange(it) },
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box {
                if (text.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                inner()
            }
        },
    )
}

/** Accent bar along the left edge of an exercise card in a superset. Put it on the card's content, inside its clip. */
@Composable
fun Modifier.supersetBar(show: Boolean): Modifier {
    if (!show) return this
    val color = MaterialTheme.colorScheme.primary
    return drawWithContent {
        drawContent()
        drawRect(color, size = Size(Dimens.xs.toPx(), size.height))
    }
}

/** "Superset A" above the exercise name. */
@Composable
fun SupersetLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = modifier)
}
