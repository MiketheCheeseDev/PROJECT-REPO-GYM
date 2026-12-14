package com.ironlog.app.ui.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.ExerciseRecords
import com.ironlog.app.domain.RecordKind
import com.ironlog.app.domain.SessionStat
import com.ironlog.app.domain.computeRecords
import com.ironlog.app.domain.formatDecimal
import com.ironlog.app.domain.formatSeconds
import com.ironlog.app.domain.formatVolume
import com.ironlog.app.domain.formatWeight
import com.ironlog.app.domain.kgToUnit
import com.ironlog.app.domain.recordKindsFor
import com.ironlog.app.domain.sessionsOf
import com.ironlog.app.domain.valueOf
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ChartPoint
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.LineChart
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.StatItem
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class ExerciseDetailViewModel(c: AppContainer, exerciseId: Long) : ViewModel() {
    val exercise: StateFlow<ExerciseEntity?> =
        c.exercises.observe(exerciseId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val sessions: StateFlow<List<SessionStat>?> = c.exercises.observeHistory(exerciseId)
        .map { sessionsOf(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** What a chart value measures; weights are stored in kg and converted for display. */
private enum class MetricKind { WEIGHT, VOLUME, REPS, DURATION }

/** One line on the progress chart. */
private data class Metric(val label: String, val kind: MetricKind, val value: (SessionStat) -> Double?)

private fun metricsFor(type: ExerciseType): List<Metric> = when (type) {
    ExerciseType.WEIGHT_REPS -> listOf(
        Metric("Heaviest weight", MetricKind.WEIGHT) { it.records.heaviestKg },
        Metric("Est. 1RM", MetricKind.WEIGHT) { it.records.bestOneRepMaxKg },
        Metric("Session volume", MetricKind.VOLUME) { it.volumeKg.takeIf { v -> v > 0 } },
        Metric("Best reps", MetricKind.REPS) { it.records.mostReps?.toDouble() },
    )
    ExerciseType.REPS_ONLY -> listOf(
        Metric("Best set", MetricKind.REPS) { it.records.mostReps?.toDouble() },
        Metric("Total reps", MetricKind.REPS) { it.totalReps.toDouble().takeIf { v -> v > 0 } },
    )
    ExerciseType.DURATION -> listOf(
        Metric("Longest", MetricKind.DURATION) { it.records.longestSec?.toDouble() },
    )
}

private fun displayValue(kind: MetricKind, raw: Double, unit: WeightUnit): Double =
    if (kind == MetricKind.WEIGHT || kind == MetricKind.VOLUME) kgToUnit(raw, unit) else raw

/** Formats a value that is already in the display unit. */
private fun formatDisplay(kind: MetricKind, value: Double, unit: WeightUnit): String = when (kind) {
    MetricKind.WEIGHT -> "${formatDecimal(value, 1)} ${unit.label}"
    MetricKind.VOLUME -> "${formatDecimal(value, 0)} ${unit.label}"
    MetricKind.REPS -> value.toInt().toString()
    MetricKind.DURATION -> formatSeconds(value.toInt())
}

fun formatRecord(kind: RecordKind, records: ExerciseRecords, unit: WeightUnit): String =
    records.valueOf(kind)?.let { formatRecordValue(kind, it, unit) } ?: "–"

/** A record value (kg, reps or seconds, by [kind]) as shown to the user. */
fun formatRecordValue(kind: RecordKind, value: Double, unit: WeightUnit): String = when (kind) {
    RecordKind.HEAVIEST -> formatWeight(value, unit)
    RecordKind.ONE_REP_MAX -> "${formatDecimal(kgToUnit(value, unit), 1)} ${unit.label}"
    RecordKind.SET_VOLUME -> formatVolume(value, unit)
    RecordKind.REPS -> "${value.toInt()} reps"
    RecordKind.DURATION -> formatSeconds(value.toInt())
}

private val dateFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
private val shortDate = DateTimeFormatter.ofPattern("d MMM")

fun formatDate(millis: Long, pattern: DateTimeFormatter = dateFormat): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(pattern)

/** "80 kg × 8", "12 reps" or "1:30", with W/D/F for special sets. */
fun setLine(type: ExerciseType, weightKg: Double?, reps: Int?, durationSec: Int?, unit: WeightUnit): String = when (type) {
    ExerciseType.WEIGHT_REPS -> when {
        weightKg != null && reps != null -> "${formatDecimal(kgToUnit(weightKg, unit))} ${unit.label} × $reps"
        reps != null -> "$reps reps"
        else -> "–"
    }
    ExerciseType.REPS_ONLY -> reps?.let { "$it reps" } ?: "–"
    ExerciseType.DURATION -> durationSec?.let { formatSeconds(it) } ?: "–"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseDetailScreen(exerciseId: Long, onBack: () -> Unit, onEdit: () -> Unit, onOpenWorkout: (Long) -> Unit) {
    val vm = appViewModel { ExerciseDetailViewModel(it, exerciseId) }
    val exercise by vm.exercise.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val unit = LocalSettings.current.unit
    var metricIndex by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text(exercise?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = { IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = "Edit exercise") } },
            )
        },
    ) { padding ->
        val ex = exercise ?: return@Scaffold
        val list = sessions ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.xxl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            item {
                Column {
                    Text(
                        "${ex.muscle.label} · ${ex.equipment.label} · ${ex.type.label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (ex.secondaryMuscles.isNotEmpty()) {
                        Text(
                            "Also works: " + ex.secondaryMuscles.joinToString(", ") { it.label },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (ex.notes.isNotBlank()) {
                        Text(ex.notes, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Dimens.s))
                    }
                }
            }
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        Icons.AutoMirrored.Outlined.ShowChart,
                        "No history yet",
                        "Finish a workout with this exercise to see records and progress here.",
                    )
                }
                return@LazyColumn
            }
            item {
                val records = computeRecords(list.flatMap { it.sets })
                SectionHeader("Personal records")
                DetailCard {
                    val kinds = recordKindsFor(ex.type)
                    kinds.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = Dimens.xs)) {
                            row.forEach { kind ->
                                StatItem(kind.label, formatRecord(kind, records, unit), Modifier.weight(1f))
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                val metrics = metricsFor(ex.type)
                val metric = metrics[metricIndex.coerceIn(metrics.indices)]
                SectionHeader("Progress")
                DetailCard {
                    if (metrics.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                            items(metrics.size) { i ->
                                FilterChip(
                                    selected = i == metricIndex,
                                    onClick = { metricIndex = i },
                                    label = { Text(metrics[i].label) },
                                )
                            }
                        }
                    }
                    val points = list.takeLast(MAX_CHART_POINTS).mapNotNull { s ->
                        metric.value(s)?.let { v ->
                            ChartPoint(s.startedAt, displayValue(metric.kind, v, unit), formatDate(s.startedAt, shortDate))
                        }
                    }
                    if (points.isEmpty()) {
                        Text("No data for this view yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        LineChart(
                            points = points,
                            formatY = { formatDisplay(metric.kind, it, unit) },
                            modifier = Modifier.padding(top = Dimens.m),
                        )
                    }
                }
            }
            item { SectionHeader("History") }
            items(list.asReversed(), key = { it.workoutId }) { session ->
                DetailCard(Modifier.clickable { onOpenWorkout(session.workoutId) }) {
                    Text(session.workoutName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        formatDate(session.startedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    var n = 0
                    session.sets.forEach { s ->
                        val label = if (s.type == SetType.NORMAL) (++n).toString() else s.type.short.also { if (s.type != SetType.WARMUP) n++ }
                        Row(Modifier.padding(top = Dimens.xs)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(Dimens.xl))
                            Text(setLine(ex.type, s.weightKg, s.reps, s.durationSec, unit), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_CHART_POINTS = 30

@Composable
private fun DetailCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Dimens.l)) { content() }
    }
}
