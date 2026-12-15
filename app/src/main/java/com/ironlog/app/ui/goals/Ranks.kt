package com.ironlog.app.ui.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.LiftRank
import com.ironlog.app.domain.RankLevel
import com.ironlog.app.domain.RankLift
import com.ironlog.app.domain.RankStandard
import com.ironlog.app.domain.bodyWeightUnit
import com.ironlog.app.domain.computeRecords
import com.ironlog.app.domain.formatDecimal
import com.ironlog.app.domain.kgToUnit
import com.ironlog.app.domain.latestBodyWeightKg
import com.ironlog.app.domain.levelWeightsKg
import com.ironlog.app.domain.rankLift
import com.ironlog.app.domain.unitToKg
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.NumberInputDialog
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.StatItem
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Ranks need a standard and a body weight; [ranks] is empty until both are known. */
data class RanksState(val standard: RankStandard?, val bodyWeightKg: Double?, val ranks: List<LiftRank>)

class RanksViewModel(private val c: AppContainer) : ViewModel() {
    private val bests = combine(c.workouts.observeFinished(), c.exercises.observeAll()) { workouts, exercises ->
        RankLift.entries.associateWith { lift ->
            val ids = exercises.filter { it.name == lift.exerciseName }.map { it.id }.toSet()
            val sets = workouts.flatMap { w -> w.exercises.filter { it.exercise.id in ids }.flatMap { it.sets } }
            computeRecords(sets).bestOneRepMaxKg
        }
    }

    val state: StateFlow<RanksState?> = combine(
        c.settings.settings.map { it.rankStandard },
        bests,
        c.body.observeTypes(),
        c.body.observeMeasurements(),
    ) { standard, best, types, values ->
        val body = latestBodyWeightKg(types, values)
        val ranks = if (standard != null && body != null) {
            RankLift.entries.map { rankLift(it, best[it], body, standard) }
        } else {
            emptyList()
        }
        RanksState(standard, body, ranks)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setStandard(standard: RankStandard) = viewModelScope.launch { c.settings.setRankStandard(standard) }

    /**
     * Logs a body weight typed in [unit]. Uses the existing "Body weight" measurement, converting to
     * its unit, or adds one in [unit].
     */
    suspend fun logBodyWeight(value: Double, unit: WeightUnit) {
        val existing = c.body.observeTypes().first().firstNotNullOfOrNull { t -> bodyWeightUnit(t)?.let { t to it } }
        val (typeId, stored) = if (existing != null) {
            existing.first.id to kgToUnit(unitToKg(value, unit), existing.second)
        } else {
            c.body.addTypes(listOf("Body weight" to unit.label))
            c.body.observeTypes().first().last { bodyWeightUnit(it) != null }.id to value
        }
        c.body.log(mapOf(typeId to stored), System.currentTimeMillis())
        c.goals.checkAchievements()
    }
}

/** Ladder weights are rule-of-thumb numbers, so one decimal is plenty. */
private fun rankWeight(kg: Double, unit: WeightUnit) = "${formatDecimal(kgToUnit(kg, unit), 1)} ${unit.label}"

/** Five small bars, filled up to the level reached. */
@Composable
private fun LevelPips(level: RankLevel?, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs), modifier = modifier) {
        RankLevel.entries.forEach { l ->
            val on = level != null && l <= level
            Box(
                Modifier
                    .size(width = Dimens.m, height = Dimens.xs)
                    .clip(CircleShape)
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
            )
        }
    }
}

/** Asks for the standard, or for a body weight, before ranks can be shown. False when nothing is missing. */
@Composable
private fun RankSetup(state: RanksState, vm: RanksViewModel, onAskWeight: () -> Unit): Boolean {
    when {
        state.standard == null -> SurfaceCard {
            Text("Which standards should ranks use?", style = MaterialTheme.typography.titleSmall)
            Text(
                "Ranks compare your best lifts with your body weight. Standards differ for men and women. You can change this later.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Dimens.xs),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s), modifier = Modifier.padding(top = Dimens.m)) {
                RankStandard.entries.forEach { s ->
                    FilledTonalButton(onClick = { vm.setStandard(s) }, modifier = Modifier.weight(1f)) { Text(s.label) }
                }
            }
        }
        state.bodyWeightKg == null -> SurfaceCard {
            Text("Add your body weight", style = MaterialTheme.typography.titleSmall)
            Text(
                "Ranks are your best lifts divided by your body weight. It is saved as a \"Body weight\" measurement.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Dimens.xs),
            )
            FilledTonalButton(onClick = onAskWeight, modifier = Modifier.padding(top = Dimens.m)) { Text("Enter body weight") }
        }
        else -> return false
    }
    return true
}

@Composable
private fun BodyWeightDialog(vm: RanksViewModel, onDismiss: () -> Unit) {
    val unit = LocalSettings.current.unit
    val scope = rememberCoroutineScope()
    NumberInputDialog(
        title = "Body weight",
        initial = null,
        suffix = unit.label,
        onConfirm = { v -> scope.launchUi { vm.logBodyWeight(v, unit) } },
        onDismiss = onDismiss,
    )
}

/** Profile card: each lift's level, or what is still needed to show ranks. */
@Composable
fun RanksCard(onOpen: () -> Unit) {
    val vm = appViewModel { RanksViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    var askWeight by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
        SectionHeader("Strength ranks") {
            if (s.ranks.isNotEmpty()) TextButton(onClick = onOpen) { Text("Details") }
        }
        if (!RankSetup(s, vm, onAskWeight = { askWeight = true })) {
            SurfaceCard(onClick = onOpen) {
                s.ranks.forEachIndexed { i, r ->
                    if (i > 0) Spacer(Modifier.size(Dimens.m))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.lift.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            r.level?.label ?: "Not logged",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (r.level != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = Dimens.m),
                        )
                        LevelPips(r.level)
                    }
                }
            }
        }
    }
    if (askWeight) BodyWeightDialog(vm) { askWeight = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RanksScreen(onBack: () -> Unit) {
    val vm = appViewModel { RanksViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val unit = LocalSettings.current.unit
    var askWeight by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text("Strength ranks") },
            )
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            item {
                SectionHeader("Standards")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    RankStandard.entries.forEachIndexed { i, std ->
                        SegmentedButton(
                            selected = s.standard == std,
                            onClick = { vm.setStandard(std) },
                            shape = SegmentedButtonDefaults.itemShape(i, RankStandard.entries.size),
                        ) { Text(std.label) }
                    }
                }
            }
            item {
                if (s.standard != null && s.bodyWeightKg == null) {
                    RankSetup(s, vm, onAskWeight = { askWeight = true })
                } else if (s.bodyWeightKg != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Body weight ${rankWeight(s.bodyWeightKg, unit)}, your latest measurement.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { askWeight = true }) { Text("Update") }
                    }
                }
            }
            items(s.ranks, key = { it.lift }) { r -> RankLadder(r, s.bodyWeightKg ?: 0.0, s.standard ?: RankStandard.MEN, unit) }
            item {
                Text(
                    "Levels are your best estimated one-rep max as a multiple of body weight. They are rough rule-of-thumb numbers chosen for this app, not a published table.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Dimens.s),
                )
            }
        }
    }
    if (askWeight) BodyWeightDialog(vm) { askWeight = false }
}

/** One lift: its level, the weight for each level at this body weight, and the way to the next. */
@Composable
private fun RankLadder(r: LiftRank, bodyWeightKg: Double, standard: RankStandard, unit: WeightUnit) {
    val weights = levelWeightsKg(r.lift, bodyWeightKg, standard)
    SurfaceCard {
        Text(r.lift.label, style = MaterialTheme.typography.titleMedium)
        val oneRm = r.oneRepMaxKg
        if (oneRm != null && r.level != null) {
            Row(Modifier.fillMaxWidth().padding(top = Dimens.s)) {
                StatItem("Level", r.level.label, Modifier.weight(1f), valueColor = MaterialTheme.colorScheme.primary)
                StatItem("Best est. 1RM", rankWeight(oneRm, unit), Modifier.weight(1f))
            }
        } else {
            Text(
                "Log ${r.lift.exerciseName} to get a rank.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val next = r.nextLevel
        if (next != null && r.kgToNext != null) {
            val from = r.level?.let { l -> if (l == RankLevel.BEGINNER) 0.0 else weights[l.ordinal - 1] } ?: 0.0
            val to = weights[next.ordinal - 1]
            LinearProgressIndicator(
                progress = { (((r.oneRepMaxKg ?: 0.0) - from) / (to - from)).toFloat().coerceIn(0f, 1f) },
                strokeCap = StrokeCap.Round,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().padding(top = Dimens.m),
            )
            Text(
                "${rankWeight(r.kgToNext, unit)} to ${next.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Dimens.xs),
            )
        }
        Column(Modifier.padding(top = Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            RankLevel.entries.forEach { level ->
                val current = level == r.level
                val reached = r.level != null && level <= r.level
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(Dimens.iconSmall), contentAlignment = Alignment.Center) {
                        if (reached) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Dimens.iconSmall))
                    }
                    Spacer(Modifier.width(Dimens.s))
                    Text(
                        level.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (current) FontWeight.SemiBold else null,
                        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (level == RankLevel.BEGINNER) "under ${rankWeight(weights.first(), unit)}" else rankWeight(weights[level.ordinal - 1], unit),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
