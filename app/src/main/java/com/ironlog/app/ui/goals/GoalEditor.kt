package com.ironlog.app.ui.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.GoalEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.model.GoalKind
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.RecordKind
import com.ironlog.app.domain.formatDecimal
import com.ironlog.app.domain.kgToUnit
import com.ironlog.app.domain.parseDecimal
import com.ironlog.app.domain.recordKindsFor
import com.ironlog.app.domain.unitToKg
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.PICKED_EXERCISES
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.DatePickerDialogFor
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.exercises.formatDate
import com.ironlog.app.ui.exercises.formatRecordValue
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the goal editor holds. [target] is the text typed, in the user's weight unit for weight
 * records. [current] is the best lift or latest measurement now, the start of a new goal.
 */
data class GoalForm(
    val loaded: Boolean = false,
    val existing: GoalEntity? = null,
    val kind: GoalKind = GoalKind.WEEKLY_WORKOUTS,
    val perWeek: Int = 3,
    val exercise: ExerciseEntity? = null,
    val recordKind: RecordKind? = null,
    val typeId: Long? = null,
    val target: String = "",
    val deadline: Long? = null,
    val current: Double? = null,
)

private fun isWeight(kind: RecordKind?) = kind == RecordKind.HEAVIEST || kind == RecordKind.ONE_REP_MAX

/** Record kinds a lift goal can aim at. Set volume is a poor target, so it is left out. */
fun goalRecordKinds(exercise: ExerciseEntity): List<RecordKind> = recordKindsFor(exercise.type) - RecordKind.SET_VOLUME

/** The editor's form for a saved goal. */
fun formOf(goal: GoalEntity, exercise: ExerciseEntity?, unit: WeightUnit): GoalForm = GoalForm(
    loaded = true,
    existing = goal,
    kind = goal.kind,
    perWeek = if (goal.kind == GoalKind.WEEKLY_WORKOUTS) goal.target.toInt() else 3,
    exercise = exercise,
    recordKind = goal.recordKind,
    typeId = goal.measurementTypeId,
    target = if (goal.kind == GoalKind.WEEKLY_WORKOUTS) "" else formatDecimal(if (isWeight(goal.recordKind)) kgToUnit(goal.target, unit) else goal.target),
    deadline = goal.deadline,
)

/**
 * The goal to save, or null while the form is incomplete. A body goal needs a logged value to start
 * from. Editing keeps the goal's start and creation time; changing the target clears "reached", so
 * a raised target is worked towards again.
 */
fun GoalForm.toGoal(unit: WeightUnit, now: Long): GoalEntity? {
    val typed = parseDecimal(target)
    val value = when (kind) {
        GoalKind.WEEKLY_WORKOUTS -> perWeek.toDouble().takeIf { it > 0 } ?: return null
        GoalKind.LIFT -> {
            if (exercise == null || recordKind == null) return null
            val t = typed?.takeIf { it > 0 } ?: return null
            if (isWeight(recordKind)) unitToKg(t, unit) else t
        }
        GoalKind.MEASUREMENT -> {
            if (typeId == null) return null
            typed?.takeIf { it > 0 } ?: return null
        }
    }
    val old = existing
    if (old != null) {
        val changed = kotlin.math.abs(old.target - value) > 1e-6
        return old.copy(
            target = value,
            deadline = deadline.takeIf { kind != GoalKind.WEEKLY_WORKOUTS },
            achievedAt = if (changed) null else old.achievedAt,
        )
    }
    val start = when (kind) {
        GoalKind.WEEKLY_WORKOUTS -> 0.0
        GoalKind.LIFT -> current ?: 0.0
        GoalKind.MEASUREMENT -> current ?: return null
    }
    return GoalEntity(
        kind = kind,
        exerciseId = exercise?.id.takeIf { kind == GoalKind.LIFT },
        recordKind = recordKind.takeIf { kind == GoalKind.LIFT },
        measurementTypeId = typeId.takeIf { kind == GoalKind.MEASUREMENT },
        target = value,
        startValue = start,
        deadline = deadline.takeIf { kind != GoalKind.WEEKLY_WORKOUTS },
        createdAt = now,
    )
}

class GoalEditorViewModel(private val c: AppContainer, private val goalId: Long?) : ViewModel() {
    private val _form = MutableStateFlow(GoalForm(loaded = goalId == null))
    val form: StateFlow<GoalForm> = _form.asStateFlow()

    val types: StateFlow<List<MeasurementTypeEntity>> =
        c.body.observeTypes().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        if (goalId != null) viewModelScope.launch {
            val goal = c.goals.get(goalId)
            _form.value = if (goal == null) {
                GoalForm(loaded = true)
            } else {
                val exercise = goal.exerciseId?.let { c.exercises.get(it) }
                formOf(goal, exercise, c.settings.settings.first().unit).copy(current = c.goals.currentValue(goal))
            }
        }
    }

    fun edit(change: (GoalForm) -> GoalForm) = _form.update(change)

    fun setKind(kind: GoalKind) {
        _form.update { it.copy(kind = kind, target = "", current = null) }
        refreshCurrent()
    }

    fun onPicked(ids: LongArray) {
        val id = ids.firstOrNull() ?: return
        viewModelScope.launch {
            val exercise = c.exercises.get(id) ?: return@launch
            _form.update { f ->
                val kinds = goalRecordKinds(exercise)
                f.copy(exercise = exercise, recordKind = f.recordKind?.takeIf { it in kinds } ?: kinds.firstOrNull())
            }
            refreshCurrent()
        }
    }

    fun setRecordKind(kind: RecordKind) {
        _form.update { it.copy(recordKind = kind) }
        refreshCurrent()
    }

    fun setType(id: Long) {
        _form.update { it.copy(typeId = id) }
        refreshCurrent()
    }

    /** Looks up where a new goal would start: the best lift or latest measurement now. */
    private fun refreshCurrent() {
        val f = _form.value
        if (f.existing != null) return
        val probe = GoalEntity(
            kind = f.kind, exerciseId = f.exercise?.id, recordKind = f.recordKind, measurementTypeId = f.typeId,
            target = 0.0, createdAt = 0,
        )
        viewModelScope.launch {
            val now = c.goals.currentValue(probe)
            _form.update { if (it.kind == f.kind && it.exercise == f.exercise && it.recordKind == f.recordKind && it.typeId == f.typeId) it.copy(current = now) else it }
        }
    }

    suspend fun save(unit: WeightUnit) {
        val goal = _form.value.toGoal(unit, System.currentTimeMillis()) ?: return
        c.goals.save(goal)
        c.goals.checkAchievements()
    }

    suspend fun delete() {
        _form.value.existing?.let { c.goals.delete(it) }
    }
}

private val GoalKindLabels = mapOf(
    GoalKind.WEEKLY_WORKOUTS to "Per week",
    GoalKind.LIFT to "Lift",
    GoalKind.MEASUREMENT to "Body",
)

/** Suffix of the target field: the weight unit, "reps" or "sec". */
private fun targetSuffix(kind: RecordKind?, unit: WeightUnit): String = when (kind) {
    RecordKind.REPS -> "reps"
    RecordKind.DURATION -> "sec"
    else -> unit.label
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GoalEditorScreen(
    goalId: Long?,
    backStackEntry: NavBackStackEntry,
    onClose: () -> Unit,
    onPickExercise: () -> Unit,
) {
    val vm = appViewModel { GoalEditorViewModel(it, goalId) }
    val form by vm.form.collectAsStateWithLifecycle()
    val types by vm.types.collectAsStateWithLifecycle()
    val unit = LocalSettings.current.unit
    val scope = rememberCoroutineScope()
    var pickDeadline by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val picked by backStackEntry.savedStateHandle.getStateFlow<LongArray?>(PICKED_EXERCISES, null).collectAsStateWithLifecycle()
    LaunchedEffect(picked) {
        picked?.let {
            vm.onPicked(it)
            backStackEntry.savedStateHandle[PICKED_EXERCISES] = null
        }
    }

    val editing = form.existing != null
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") } },
                title = { Text(if (editing) "Edit goal" else "New goal") },
                actions = {
                    TextButton(
                        enabled = form.loaded && form.toGoal(unit, 0) != null,
                        onClick = { scope.launchUi { vm.save(unit); onClose() } },
                    ) { Text("Save") }
                },
            )
        },
    ) { padding ->
        if (!form.loaded) return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.screen, vertical = Dimens.s),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                GoalKind.entries.forEachIndexed { i, k ->
                    SegmentedButton(
                        selected = form.kind == k,
                        enabled = !editing,
                        onClick = { vm.setKind(k) },
                        shape = SegmentedButtonDefaults.itemShape(i, GoalKind.entries.size),
                    ) { Text(GoalKindLabels.getValue(k)) }
                }
            }
            if (editing) Hint("To aim at something else, make a new goal.")

            when (form.kind) {
                GoalKind.WEEKLY_WORKOUTS -> {
                    SectionHeader("Workouts per week")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        (1..7).forEach { n ->
                            FilterChip(selected = form.perWeek == n, onClick = { vm.edit { it.copy(perWeek = n) } }, label = { Text("$n") })
                        }
                    }
                    Hint("Weeks run Monday to Sunday. Hitting the target week after week builds a streak.")
                    if (!editing) Hint("A new weekly goal replaces the one you have.")
                }
                GoalKind.LIFT -> {
                    SectionHeader("Exercise")
                    ListItem(
                        headlineContent = { Text(form.exercise?.name ?: "Choose exercise") },
                        leadingContent = { Icon(Icons.Outlined.FitnessCenter, contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(enabled = !editing, onClick = onPickExercise),
                    )
                    val exercise = form.exercise
                    if (exercise != null) {
                        SectionHeader("Record")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                            goalRecordKinds(exercise).forEach { k ->
                                FilterChip(selected = form.recordKind == k, enabled = !editing, onClick = { vm.setRecordKind(k) }, label = { Text(k.label) })
                            }
                        }
                        TargetField(form, targetSuffix(form.recordKind, unit)) { v -> vm.edit { it.copy(target = v) } }
                        val kind = form.recordKind
                        if (kind != null) {
                            Hint(form.current?.let { "Your best now: ${formatRecordValue(kind, it, unit)}" } ?: "No sets of this yet, so you start from zero.")
                        }
                    }
                }
                GoalKind.MEASUREMENT -> {
                    SectionHeader("Measurement")
                    if (types.isEmpty()) {
                        Hint("Add a measurement in the Body tab first.")
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                            types.forEach { t ->
                                FilterChip(selected = form.typeId == t.id, enabled = !editing, onClick = { vm.setType(t.id) }, label = { Text(t.name) })
                            }
                        }
                    }
                    val type = types.firstOrNull { it.id == form.typeId }
                    if (type != null) {
                        TargetField(form, type.unit) { v -> vm.edit { it.copy(target = v) } }
                        Hint(
                            form.current?.let { "Latest: ${formatDecimal(it, 1)} ${type.unit}".trim() + ". Aim lower to lose, higher to gain." }
                                ?: "Log ${type.name} once in the Body tab, so the goal knows where you start.",
                        )
                    }
                }
            }

            if (form.kind != GoalKind.WEEKLY_WORKOUTS) {
                SectionHeader("Deadline")
                ListItem(
                    headlineContent = { Text(form.deadline?.let { formatDate(it) } ?: "No deadline") },
                    leadingContent = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                    trailingContent = form.deadline?.let {
                        { IconButton(onClick = { vm.edit { f -> f.copy(deadline = null) } }) { Icon(Icons.Filled.Close, contentDescription = "Remove deadline") } }
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable { pickDeadline = true },
                )
            }

            if (editing) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.xl),
                ) { Text("Delete goal", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    if (pickDeadline) {
        DatePickerDialogFor(
            millis = form.deadline ?: (System.currentTimeMillis() + FourWeeks),
            onPick = { d -> vm.edit { it.copy(deadline = d) } },
            onDismiss = { pickDeadline = false },
            future = true,
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete goal?",
            text = "Its progress is worked out from your workouts and measurements, so nothing else is lost.",
            confirmLabel = "Delete",
            onConfirm = { scope.launchUi { vm.delete(); onClose() } },
            onDismiss = { confirmDelete = false },
        )
    }
}

private const val FourWeeks = 28L * 24 * 60 * 60 * 1000

@Composable
private fun TargetField(form: GoalForm, suffix: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = form.target,
        onValueChange = onChange,
        label = { Text("Target") },
        suffix = { Text(suffix) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().padding(top = Dimens.l),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Dimens.s),
    )
}
