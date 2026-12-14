package com.ironlog.app.ui.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ironlog.app.domain.PlateLoad
import com.ironlog.app.domain.formatDecimal
import com.ironlog.app.domain.loadPlates
import com.ironlog.app.domain.parseDecimal
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.theme.Dimens

/**
 * Which plates go on each side of the bar for a target weight. Starts with [initial] (in the
 * user's unit) and the bar from settings; both can be changed here for this one lift.
 */
@Composable
fun PlateCalculatorDialog(initial: Double?, onDismiss: () -> Unit) {
    val settings = LocalSettings.current
    val unit = settings.unit.label
    var targetText by remember { mutableStateOf(initial?.let { formatDecimal(it) }.orEmpty()) }
    var barText by remember { mutableStateOf(formatDecimal(settings.barFor(settings.unit))) }
    val target = parseDecimal(targetText)
    val bar = parseDecimal(barText) ?: 0.0
    val plates = settings.platesFor(settings.unit)
    val load = target?.let { loadPlates(it, bar, plates) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plate calculator") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it },
                        // Unit in the label: a label and a suffix together keep the field re-measuring.
                        label = { Text("Total ($unit)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = barText,
                        onValueChange = { barText = it },
                        // Unit in the label: a label and a suffix together keep the field re-measuring.
                        label = { Text("Bar ($unit)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                when {
                    load == null -> Hint("Enter the total weight, bar included.")
                    load.short < 0 && load.perSide.isEmpty() -> Hint("That is less than the bar.")
                    else -> LoadResult(load, unit)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LoadResult(load: PlateLoad, unit: String) {
    val counts = load.perSide.groupingBy { it }.eachCount()
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
        if (load.perSide.isEmpty()) {
            Hint("Just the bar.")
        } else {
            PlateDrawing(load.perSide)
            Text("Each side", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                counts.entries.joinToString("   ") { (plate, n) -> "$n × ${formatDecimal(plate)}" } + " $unit",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (!load.exact) {
            Text(
                "Closest is ${formatDecimal(load.total)} $unit, ${formatDecimal(load.short)} $unit short. Your plates cannot make the exact weight.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** One side of the bar seen from the front: heavier plates are taller, the biggest sits inside. */
@Composable
private fun PlateDrawing(perSide: List<Double>) {
    val plateColor = MaterialTheme.colorScheme.primary
    val barColor = MaterialTheme.colorScheme.outline
    val biggest = perSide.max()
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(DrawingHeight)
            .padding(vertical = Dimens.xs)
            .semantics { contentDescription = "Plates on one side: " + perSide.joinToString { formatDecimal(it) } },
    ) {
        val gap = PlateGap.toPx()
        val collarW = CollarWidth.toPx()
        // Narrower plates when a heavy load would not fit otherwise.
        val plateW = minOf(PlateWidth.toPx(), (size.width - collarW - gap * (perSide.size + 1)) / perSide.size)
        val midY = size.height / 2
        val barH = BarThickness.toPx()
        val collarH = size.height * 0.3f
        // Bar sleeve and the collar the plates rest against.
        drawRect(barColor, Offset(0f, midY - barH / 2), Size(size.width, barH))
        drawRect(barColor, Offset(0f, midY - collarH / 2), Size(collarW, collarH))
        var x = collarW + gap
        perSide.forEach { plate ->
            val h = size.height * (MinPlateHeight + (1 - MinPlateHeight) * (plate / biggest).toFloat())
            drawRoundRect(plateColor, Offset(x, midY - h / 2), Size(plateW, h), CornerRadius(gap, gap))
            x += plateW + gap
        }
    }
}

private val DrawingHeight = 88.dp
private val PlateWidth = 14.dp
private val PlateGap = 2.dp
private val BarThickness = 8.dp
private val CollarWidth = 12.dp
/** Height of the lightest possible plate as a share of the biggest one. */
private const val MinPlateHeight = 0.35f
