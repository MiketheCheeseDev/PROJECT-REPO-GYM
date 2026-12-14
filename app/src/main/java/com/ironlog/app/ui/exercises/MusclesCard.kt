package com.ironlog.app.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.ui.body.BodyFigure
import com.ironlog.app.ui.body.figureShade
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.theme.Dimens

/** "Main: Lats. Also works: Biceps, Upper back." for TalkBack. */
fun musclesDescription(main: MuscleGroup, secondary: List<MuscleGroup>): String =
    "Main: ${main.label}." + if (secondary.isEmpty()) "" else " Also works: ${secondary.joinToString { it.label }}."

/** Front and back figure with the main muscle in full colour and the secondary ones at half, plus their names. */
@Composable
fun MusclesCard(main: MuscleGroup, secondary: List<MuscleGroup>, modifier: Modifier = Modifier, figureHeight: Dp = FigureHeight) {
    val others = secondary.filter { it != main }.distinct()
    SurfaceCard(modifier) {
        BodyFigure(
            intensity = others.associateWith { 0.5f } + (main to 1f),
            description = musclesDescription(main, others),
            modifier = Modifier.fillMaxWidth().height(figureHeight),
        )
        val scheme = MaterialTheme.colorScheme
        MuscleTags("Main", listOf(main), figureShade(scheme.surfaceContainerHighest, scheme.primary, 1f), Modifier.padding(top = Dimens.m))
        if (others.isNotEmpty()) {
            MuscleTags("Also works", others, figureShade(scheme.surfaceContainerHighest, scheme.primary, 0.5f), Modifier.padding(top = Dimens.s))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleTags(title: String, muscles: List<MuscleGroup>, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(TitleWidth),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            muscles.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(Swatch).background(color, CircleShape))
                    Text(m.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = Dimens.xs))
                }
            }
        }
    }
}

private val FigureHeight = 240.dp
private val TitleWidth = 88.dp
private val Swatch = 10.dp
