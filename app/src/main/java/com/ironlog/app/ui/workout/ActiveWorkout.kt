package com.ironlog.app.ui.workout

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.material.icons.filled.EmojiEvents
import com.ironlog.app.data.repo.Removed
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.channels.Channel
import com.ironlog.app.timer.WorkoutNotification
import com.ironlog.app.domain.liveRecords
import com.ironlog.app.domain.RecordKind
import com.ironlog.app.domain.ExerciseRecords
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.WorkoutExerciseWithSets
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.domain.ProgressionTarget
import com.ironlog.app.domain.canLinkWithNext
import com.ironlog.app.domain.completedSetCount
import com.ironlog.app.domain.formatClock
import com.ironlog.app.domain.formatSeconds
import com.ironlog.app.domain.formatVolume
import com.ironlog.app.domain.formatWeight
import com.ironlog.app.domain.formatWeightValue
import com.ironlog.app.domain.kgToUnit
import com.ironlog.app.domain.nearlyEqual
import com.ironlog.app.domain.parseDecimal
import com.ironlog.app.domain.parseInt
import com.ironlog.app.domain.parseSeconds
import com.ironlog.app.domain.progressionTarget
import com.ironlog.app.domain.restsAfter
import com.ironlog.app.domain.supersetLabels
import com.ironlog.app.domain.unitToKg
import com.ironlog.app.domain.workoutVolumeKg
import com.ironlog.app.timer.RestState
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.PICKED_EXERCISES
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.NoteField
import com.ironlog.app.ui.components.RestTimePickerDialog
import com.ironlog.app.ui.components.SetTypeBadge
import com.ironlog.app.ui.components.StatItem
import com.ironlog.app.ui.components.SupersetLabel
import com.ironlog.app.ui.components.SyncedNumberField
import com.ironlog.app.ui.components.TextInputDialog
import com.ironlog.app.ui.components.setTypeColor
import com.ironlog.app.ui.components.supersetBar
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import com.ironlog.app.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Values shown greyed in an empty field and used when the set is ticked without typing. */
data class SetHint(val weightKg: Double?, val reps: Int?, val durationSec: Int?)

/** Something just removed from the workout, with what it takes to put it back. */
data class UndoOffer(val message: String, val removed: Removed)

class ActiveWorkoutViewModel(private val c: AppContainer, val workoutId: Long) : ViewModel() {
    /** Null until loaded; then null again means the workout was deleted. */
    val workout: StateFlow<WorkoutWithExercises?> =
        c.workouts.observeFull(workoutId).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    var loadedOnce = false

    /** Last time's sets per exercise id. */
    val previous: StateFlow<Map<Long, List<WorkoutSetEntity>>> = c.workouts.observeFull(workoutId)
        .map { w -> w?.exercises?.map { it.exercise.id }?.toSet().orEmpty() }
        .distinctUntilChanged()
        .map { ids -> ids.associateWith { c.workouts.previousSets(it, workoutId) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Today's target per exercise id, while the workout is running and targets are on. */
    val targets: StateFlow<Map<Long, ProgressionTarget>> = combine(
        c.workouts.observeFull(workoutId)
            .map { w -> if (w == null || w.workout.endedAt != null) emptyList() else w.exercises.map { it.exercise }.distinctBy { it.id } }
            .distinctUntilChanged(),
        c.settings.settings.map { it.unit to it.showTargets }.distinctUntilChanged(),
    ) { exercises, (unit, show) ->
        if (!show) emptyMap()
        else exercises.mapNotNull { e ->
            progressionTarget(c.workouts.recentSessions(e.id, workoutId), e.type, e.equipment, unit)?.let { e.id to it }
        }.toMap()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val rest: StateFlow<RestState?> = c.restTimer.state

    /** Each exercise's records from earlier workouts; null until loaded. */
    private val recordsBefore: StateFlow<Map<Long, ExerciseRecords>?> = c.workouts.observeFull(workoutId)
        .map { w -> w?.let { it.workout.startedAt to it.exercises.map { e -> e.exercise.id }.toSet() } }
        .distinctUntilChanged()
        .map { key -> key?.let { (start, ids) -> ids.associateWith { c.workouts.recordsBefore(it, start) } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** True once a tick can be compared with earlier records. */
    val recordsReady: StateFlow<Boolean> = recordsBefore.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The sets that hold a record of this session, and which records. */
    val liveRecords: StateFlow<Map<Long, List<RecordKind>>> = combine(workout, recordsBefore) { w, before ->
        if (w == null || before == null) emptyMap() else liveRecordsIn(w, before)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private fun liveRecordsIn(
        w: WorkoutWithExercises,
        before: Map<Long, ExerciseRecords>,
        changed: WorkoutSetEntity? = null,
    ): Map<Long, List<RecordKind>> = w.orderedExercises.groupBy { it.exercise.id }.flatMap { (id, entries) ->
        val sets = entries.flatMap { it.orderedSets }.map { if (it.id == changed?.id) changed else it }
        liveRecords(entries.first().exercise.type, before[id] ?: ExerciseRecords(), sets).entries
    }.associate { it.key to it.value }

    private val celebrationMessages = Channel<String>(Channel.CONFLATED)

    /** "New record: heaviest weight", when a ticked set beats a record. */
    val celebrations: Flow<String> = celebrationMessages.receiveAsFlow()

    private val writes = Mutex()
    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch { writes.withLock { block() } }
    }

    private val editing: Boolean get() = workout.value?.workout?.endedAt != null

    /** Exercise being replaced while the picker is open. */
    var pendingReplace: Long? = null

    fun onPicked(ids: LongArray) {
        val replace = pendingReplace
        pendingReplace = null
        if (ids.isEmpty()) return
        if (replace != null) write { c.workouts.replaceExercise(replace, ids.first()) }
        else write { c.workouts.addExercises(workoutId, ids.toList()) }
    }

    fun setWeight(setId: Long, kg: Double?) = write { c.workouts.setWeight(setId, kg) }
    fun setReps(setId: Long, reps: Int?) = write { c.workouts.setReps(setId, reps) }
    fun setDuration(setId: Long, sec: Int?) = write { c.workouts.setDuration(setId, sec) }
    fun setType(setId: Long, type: SetType) = write { c.workouts.setType(setId, type) }
    fun deleteSet(setId: Long) = write {
        c.workouts.deleteSetForUndo(setId)?.let { undoOffers.trySend(UndoOffer("Set deleted", it)) }
    }
    fun addSet(workoutExerciseId: Long) = write { c.workouts.addSet(workoutExerciseId) }
    fun rename(name: String) = write { c.workouts.setWorkoutName(workoutId, name) }
    fun setNotes(text: String) = write { c.workouts.setWorkoutNotes(workoutId, text) }
    fun setExerciseNotes(id: Long, text: String) = write { c.workouts.setExerciseNotes(id, text) }
    fun setExerciseRest(id: Long, sec: Int?) = write { c.workouts.setExerciseRest(id, sec) }
    fun move(id: Long, delta: Int) = write { c.workouts.moveExercise(workoutId, id, delta) }
    fun remove(id: Long) = write {
        val name = workout.value?.exercises?.firstOrNull { it.workoutExercise.id == id }?.exercise?.name ?: "Exercise"
        c.workouts.removeExerciseForUndo(workoutId, id)?.let { undoOffers.trySend(UndoOffer("$name removed", it)) }
    }

    private val undoOffers = Channel<UndoOffer>(Channel.CONFLATED)

    /** The last removal the user can take back. */
    val undo: Flow<UndoOffer> = undoOffers.receiveAsFlow()

    fun undo(offer: UndoOffer) = write { c.workouts.restore(offer.removed) }
    fun linkWithNext(id: Long) = write { c.workouts.linkSupersetWithNext(workoutId, id) }
    fun unlinkSuperset(id: Long) = write { c.workouts.unlinkSuperset(workoutId, id) }

    fun fillTarget(workoutExerciseId: Long, target: ProgressionTarget) =
        write { c.workouts.fillTarget(workoutExerciseId, target.weightKg, target.reps) }

    fun copyPrevious(set: WorkoutSetEntity, hint: SetHint) = write {
        c.workouts.setWeight(set.id, hint.weightKg)
        c.workouts.setReps(set.id, hint.reps)
        c.workouts.setDuration(set.id, hint.durationSec)
    }

    /** Ticks or unticks a set. Returns an error message when the set cannot be completed yet. */
    fun toggleDone(ex: WorkoutExerciseWithSets, set: WorkoutSetEntity, hint: SetHint?, settings: Settings): String? {
        if (set.done) {
            write { c.workouts.setDone(set.id, false) }
            return null
        }
        val weight = set.weightKg ?: hint?.weightKg
        val reps = set.reps ?: hint?.reps
        val duration = set.durationSec ?: hint?.durationSec
        when (ex.exercise.type) {
            ExerciseType.WEIGHT_REPS, ExerciseType.REPS_ONLY -> if (reps == null || reps <= 0) return "Enter reps first"
            ExerciseType.DURATION -> if (duration == null || duration <= 0) return "Enter a time first"
        }
        write {
            if (set.weightKg == null && weight != null) c.workouts.setWeight(set.id, weight)
            if (set.reps == null && reps != null) c.workouts.setReps(set.id, reps)
            if (set.durationSec == null && duration != null) c.workouts.setDuration(set.id, duration)
            c.workouts.setDone(set.id, true)
        }
        val w = workout.value
        val before = recordsBefore.value
        if (w != null && before != null) {
            val ticked = set.copy(weightKg = weight, reps = reps, durationSec = duration, done = true)
            val kinds = liveRecordsIn(w, before, ticked)[set.id].orEmpty()
            if (kinds.isNotEmpty()) {
                celebrationMessages.trySend("New record: " + recordNames(kinds))
            }
        }
        if (!editing && settings.restTimerEnabled && restsAfter(ex)) {
            val seconds = ex.workoutExercise.restSeconds ?: ex.exercise.restSeconds ?: settings.defaultRestSeconds
            if (seconds > 0) c.restTimer.start(seconds, ex.exercise.name)
        }
        return null
    }

    /** In a superset the rest timer waits for a set of its last exercise. */
    private fun restsAfter(ex: WorkoutExerciseWithSets): Boolean {
        val ordered = workout.value?.orderedExercises ?: return true
        val index = ordered.indexOfFirst { it.workoutExercise.id == ex.workoutExercise.id }
        return index < 0 || restsAfter(ordered.map { it.workoutExercise.supersetId }, index)
    }

    fun adjustRest(delta: Int) = c.restTimer.adjust(delta)
    fun skipRest() = c.restTimer.skip()

    suspend fun hasCompletedSets(): Boolean = writes.withLock { c.workouts.hasCompletedSets(workoutId) }

    suspend fun finish() {
        writes.withLock { c.workouts.finish(workoutId) }
        c.restTimer.skip()
        // Before the summary opens, so its "Goals reached" card sees the goals this workout reached.
        c.goals.checkAchievements()
    }

    suspend fun discard() {
        c.restTimer.skip()
        writes.withLock { c.workouts.delete(workoutId) }
    }

    override fun onCleared() {
        // A finished workout that was edited must not keep unticked sets.
        if (editing) c.appScope.launch {
            c.workouts.finish(workoutId)
            c.goals.checkAchievements()
        }
    }
}

/**
 * Last time's set for each set: warm-ups are matched with last time's warm-ups and working sets with
 * last time's working sets, each in order. So adding a warm-up does not shift every comparison.
 */
fun matchPrevious(sets: List<WorkoutSetEntity>, previous: List<WorkoutSetEntity>): List<WorkoutSetEntity?> {
    val warmups = previous.filter { it.type == SetType.WARMUP }
    val working = previous.filter { it.type != SetType.WARMUP }
    var w = 0
    var k = 0
    return sets.map { if (it.type == SetType.WARMUP) warmups.getOrNull(w++) else working.getOrNull(k++) }
}

/** Hint for each set: the matching set from last time, else the nearest filled set above it. */
fun hintsFor(sets: List<WorkoutSetEntity>, matched: List<WorkoutSetEntity?>): List<SetHint?> {
    val hints = ArrayList<SetHint?>(sets.size)
    sets.forEachIndexed { i, _ ->
        val p = matched.getOrNull(i)
        val hint = if (p != null) {
            SetHint(p.weightKg, p.reps, p.durationSec)
        } else {
            val above = sets.take(i).lastOrNull { it.weightKg != null || it.reps != null || it.durationSec != null }
            above?.let { SetHint(it.weightKg, it.reps, it.durationSec) } ?: hints.lastOrNull()
        }
        hints.add(hint)
    }
    return hints
}

fun previousText(set: WorkoutSetEntity?, type: ExerciseType, unit: WeightUnit): String {
    if (set == null) return "–"
    return when (type) {
        ExerciseType.WEIGHT_REPS -> {
            val w = set.weightKg?.let { formatWeightValue(it, unit) }
            val r = set.reps
            when {
                w != null && r != null -> "$w × $r"
                r != null -> "$r reps"
                w != null -> "$w ${unit.label}"
                else -> "–"
            }
        }
        ExerciseType.REPS_ONLY -> set.reps?.let { "$it reps" } ?: "–"
        ExerciseType.DURATION -> set.durationSec?.let { formatSeconds(it) } ?: "–"
    }
}

/** Accepts "90", "1:30", "1.30" or "1,30" (minutes and seconds). */
fun parseDurationInput(text: String): Int? = parseSeconds(text.replace('.', ':').replace(',', ':'))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveWorkoutScreen(
    workoutId: Long,
    backStackEntry: NavBackStackEntry,
    onBack: () -> Unit,
    onPickExercises: (single: Boolean, title: String) -> Unit,
    onFinished: (Long) -> Unit,
    onSaved: () -> Unit,
    onDiscarded: () -> Unit,
    onOpenExercise: (Long) -> Unit,
) {
    val vm = appViewModel { ActiveWorkoutViewModel(it, workoutId) }
    val workout by vm.workout.collectAsStateWithLifecycle()
    val previous by vm.previous.collectAsStateWithLifecycle()
    val targets by vm.targets.collectAsStateWithLifecycle()
    val rest by vm.rest.collectAsStateWithLifecycle()
    val liveRecords by vm.liveRecords.collectAsStateWithLifecycle()
    val settings = LocalSettings.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        vm.celebrations.collect { message -> launch { snackbar.showSnackbar(message) } }
    }
    LaunchedEffect(vm) {
        vm.undo.collect { offer ->
            // A newer removal replaces the offer on screen; each Undo takes back only its own removal.
            snackbar.currentSnackbarData?.dismiss()
            launch {
                val result = snackbar.showSnackbar(offer.message, actionLabel = "Undo", duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) vm.undo(offer)
            }
        }
    }

    var closing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf<Int?>(null) } // number of unticked sets
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var restFor by remember { mutableStateOf<WorkoutExerciseWithSets?>(null) }
    var plates by remember { mutableStateOf<PlateRequest?>(null) }

    // Exercises chosen in the picker come back through the saved state of this screen.
    val picked by backStackEntry.savedStateHandle.getStateFlow<LongArray?>(PICKED_EXERCISES, null)
        .collectAsStateWithLifecycle()
    LaunchedEffect(picked) {
        picked?.let {
            vm.onPicked(it)
            backStackEntry.savedStateHandle[PICKED_EXERCISES] = null
        }
    }

    val current = workout
    LaunchedEffect(current) {
        if (current != null) vm.loadedOnce = true
        else if (vm.loadedOnce && !closing) onDiscarded()
    }

    val editing = current?.workout?.endedAt != null

    // Keep the display on while logging, if wanted.
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn, editing) {
        view.keepScreenOn = settings.keepScreenOn && !editing
        onDispose { view.keepScreenOn = false }
    }

    // Ask once for permission to show the rest timer notification.
    val context = LocalContext.current
    // Notifications carry the rest timer and the running workout.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) WorkoutNotification.onAllowed(context, vm.workout.value?.workout)
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun save() {
        scope.launchUi {
            closing = true
            if (vm.hasCompletedSets()) {
                vm.finish()
                onSaved()
            } else {
                closing = false
                confirmEmpty = true
            }
        }
    }

    fun onFinishClick() {
        if (editing) return save()
        scope.launchUi {
            if (!vm.hasCompletedSets()) {
                confirmEmpty = true
            } else {
                confirmFinish = current?.exercises?.sumOf { e -> e.sets.count { !it.done } } ?: 0
            }
        }
    }

    BackHandler(enabled = editing) { save() }

    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1000)
            value = System.currentTimeMillis()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (editing) save() else onBack() }) {
                        Icon(
                            if (editing) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.KeyboardArrowDown,
                            contentDescription = if (editing) "Back" else "Minimize",
                        )
                    }
                },
                title = {
                    Column(Modifier.clickable { renaming = true }) {
                        Text(
                            current?.workout?.name.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (editing) "Editing" else formatClock((now - (current?.workout?.startedAt ?: now)) / 1000),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                actions = {
                    Button(onClick = ::onFinishClick, modifier = Modifier.padding(end = Dimens.s)) {
                        Text(if (editing) "Save" else "Finish")
                    }
                },
            )
        },
        bottomBar = {
            rest?.let { RestBar(it, onAdjust = vm::adjustRest, onSkip = vm::skipRest) }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (current == null) return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentPadding = PaddingValues(bottom = Dimens.xxl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            item {
                Column(Modifier.padding(horizontal = Dimens.screen)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = Dimens.s)) {
                        val end = current.workout.endedAt ?: now
                        StatItem("Duration", formatClock((end - current.workout.startedAt) / 1000), Modifier.weight(1f))
                        StatItem("Volume", formatVolume(workoutVolumeKg(current), settings.unit), Modifier.weight(1f))
                        StatItem("Sets", completedSetCount(current).toString(), Modifier.weight(1f))
                    }
                    NoteField(current.workout.notes, vm::setNotes, "Workout notes")
                }
            }
            val supersetIds = current.orderedExercises.map { it.workoutExercise.supersetId }
            val supersetLabels = supersetLabels(supersetIds)
            itemsIndexed(current.orderedExercises, key = { _, ex -> ex.workoutExercise.id }) { index, ex ->
                ExerciseBlock(
                    ex = ex,
                    superset = supersetLabels[index],
                    canLinkWithNext = canLinkWithNext(supersetIds, index),
                    previous = previous[ex.exercise.id].orEmpty(),
                    target = targets[ex.exercise.id],
                    settings = settings,
                    showRest = !editing,
                    vm = vm,
                    onError = { msg -> scope.launchUi { snackbar.showSnackbar(msg) } },
                    onRest = { restFor = ex },
                    onPlates = { kg -> plates = PlateRequest(kg?.let { kgToUnit(it, settings.unit) }) },
                    onReplace = {
                        vm.pendingReplace = ex.workoutExercise.id
                        onPickExercises(true, "Replace exercise")
                    },
                    onOpenExercise = { onOpenExercise(ex.exercise.id) },
                    records = liveRecords,
                    modifier = Modifier.animateItem(),
                )
            }
            item {
                Column(
                    Modifier.padding(horizontal = Dimens.screen),
                    verticalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    Button(onClick = { onPickExercises(false, "Add exercises") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.size(Dimens.s))
                        Text("Add exercises")
                    }
                    if (!editing) {
                        TextButton(onClick = { confirmDiscard = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Discard workout", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (renaming && current != null) {
        TextInputDialog(
            title = "Workout name",
            initial = current.workout.name,
            confirmLabel = "Save",
            onConfirm = vm::rename,
            onDismiss = { renaming = false },
        )
    }
    confirmFinish?.let { unticked ->
        ConfirmDialog(
            title = "Finish workout?",
            text = if (unticked > 0) "$unticked unticked ${if (unticked == 1) "set" else "sets"} will be removed." else "All sets are ticked. Nice work.",
            confirmLabel = "Finish",
            destructive = false,
            onConfirm = {
                scope.launchUi {
                    closing = true
                    vm.finish()
                    onFinished(workoutId)
                }
            },
            onDismiss = { confirmFinish = null },
        )
    }
    if (confirmEmpty) {
        ConfirmDialog(
            title = if (editing) "No completed sets" else "Nothing logged yet",
            text = if (editing) "This workout has no ticked sets left. Delete it?" else "No set is ticked yet. Discard this workout?",
            confirmLabel = if (editing) "Delete" else "Discard",
            dismissLabel = "Keep logging",
            onConfirm = {
                scope.launchUi {
                    closing = true
                    vm.discard()
                    onDiscarded()
                }
            },
            onDismiss = { confirmEmpty = false },
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard workout?",
            text = "Everything logged in this workout will be deleted.",
            confirmLabel = "Discard",
            onConfirm = {
                scope.launchUi {
                    closing = true
                    vm.discard()
                    onDiscarded()
                }
            },
            onDismiss = { confirmDiscard = false },
        )
    }
    plates?.let { request ->
        PlateCalculatorDialog(initial = request.initial, onDismiss = { plates = null })
    }
    restFor?.let { ex ->
        RestTimePickerDialog(
            current = ex.workoutExercise.restSeconds ?: ex.exercise.restSeconds,
            defaultSeconds = settings.defaultRestSeconds,
            allowDefault = true,
            allowOff = true,
            onPick = { vm.setExerciseRest(ex.workoutExercise.id, it) },
            onDismiss = { restFor = null },
        )
    }
}

/** The plate calculator is open, starting at [initial] in the user's unit. */
private data class PlateRequest(val initial: Double?)

/** Equipment loaded with plates, where the plate calculator is offered. */
private val PlateLoaded = setOf(Equipment.BARBELL, Equipment.EZ_BAR, Equipment.SMITH, Equipment.MACHINE)

// Column widths of the set table, shared by the header and the rows.
private val ColSet = 32.dp
private val ColWeight = 68.dp
private val ColReps = 56.dp
private val ColCheck = 40.dp

@Composable
private fun ExerciseBlock(
    ex: WorkoutExerciseWithSets,
    superset: String?,
    canLinkWithNext: Boolean,
    previous: List<WorkoutSetEntity>,
    target: ProgressionTarget?,
    settings: Settings,
    showRest: Boolean,
    vm: ActiveWorkoutViewModel,
    onError: (String) -> Unit,
    onRest: () -> Unit,
    onPlates: (Double?) -> Unit,
    onReplace: () -> Unit,
    onOpenExercise: () -> Unit,
    records: Map<Long, List<RecordKind>>,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    var showTarget by remember { mutableStateOf(false) }
    val type = ex.exercise.type
    val sets = ex.orderedSets
    val matched = matchPrevious(sets, previous)
    val hints = hintsFor(sets, matched)
    val restSeconds = ex.workoutExercise.restSeconds ?: ex.exercise.restSeconds ?: settings.defaultRestSeconds

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.s),
    ) {
        // Added and removed sets grow and shrink the card instead of jumping.
        Column(Modifier.animateContentSize(tween(Motion.SHORT)).supersetBar(superset != null).padding(vertical = Dimens.s)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = Dimens.m),
            ) {
                ExerciseTitle(ex.exercise.name, superset, onOpen = onOpenExercise, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Exercise options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Rest timer") },
                            leadingIcon = { Icon(Icons.Outlined.Timer, null) },
                            onClick = { menu = false; onRest() },
                        )
                        if (type == ExerciseType.WEIGHT_REPS && ex.exercise.equipment in PlateLoaded) {
                            DropdownMenuItem(
                                text = { Text("Plate calculator") },
                                leadingIcon = { Icon(Icons.Outlined.Calculate, null) },
                                onClick = {
                                    menu = false
                                    // The next set to lift: its weight, else last time's; with all done, the last set.
                                    val next = sets.indexOfFirst { !it.done }
                                    onPlates(
                                        if (next >= 0) sets[next].weightKg ?: hints.getOrNull(next)?.weightKg
                                        else sets.lastOrNull()?.weightKg,
                                    )
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Move up") },
                            leadingIcon = { Icon(Icons.Outlined.ArrowUpward, null) },
                            onClick = { menu = false; vm.move(ex.workoutExercise.id, -1) },
                        )
                        DropdownMenuItem(
                            text = { Text("Move down") },
                            leadingIcon = { Icon(Icons.Outlined.ArrowDownward, null) },
                            onClick = { menu = false; vm.move(ex.workoutExercise.id, 1) },
                        )
                        if (canLinkWithNext) {
                            DropdownMenuItem(
                                text = { Text("Superset with next") },
                                leadingIcon = { Icon(Icons.Outlined.Link, null) },
                                onClick = { menu = false; vm.linkWithNext(ex.workoutExercise.id) },
                            )
                        }
                        if (superset != null) {
                            DropdownMenuItem(
                                text = { Text("Remove from superset") },
                                leadingIcon = { Icon(Icons.Outlined.LinkOff, null) },
                                onClick = { menu = false; vm.unlinkSuperset(ex.workoutExercise.id) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Replace exercise") },
                            leadingIcon = { Icon(Icons.Outlined.SwapHoriz, null) },
                            onClick = { menu = false; onReplace() },
                        )
                        DropdownMenuItem(
                            text = { Text("Remove exercise", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; vm.remove(ex.workoutExercise.id) },
                        )
                    }
                }
            }
            Column(Modifier.padding(horizontal = Dimens.m)) {
                if (target != null) TargetRow(target, settings.unit, onClick = { showTarget = true })
                NoteField(ex.workoutExercise.notes, { vm.setExerciseNotes(ex.workoutExercise.id, it) }, "Add notes")
                if (showRest) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = Dimens.s).clip(MaterialTheme.shapes.small).clickable(onClick = onRest),
                    ) {
                        Icon(
                            Icons.Outlined.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(Dimens.iconSmall),
                        )
                        Spacer(Modifier.width(Dimens.xs))
                        Text(
                            if (restSeconds > 0 && settings.restTimerEnabled) "Rest: ${formatSeconds(restSeconds)}" else "Rest: off",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(Dimens.s))
            SetTableHeader(type, settings.unit)
            var normalNumber = 0
            sets.forEachIndexed { index, set ->
                if (set.type != SetType.WARMUP) normalNumber++
                val number = normalNumber
                key(set.id) {
                    SetRow(
                        set = set,
                        number = number,
                        type = type,
                        unit = settings.unit,
                        previous = matched.getOrNull(index),
                        hint = hints.getOrNull(index),
                        onWeight = { vm.setWeight(set.id, it) },
                        onReps = { vm.setReps(set.id, it) },
                        onDuration = { vm.setDuration(set.id, it) },
                        onType = { vm.setType(set.id, it) },
                        onDelete = { vm.deleteSet(set.id) },
                        onCopyPrevious = { h -> vm.copyPrevious(set, h) },
                        onToggle = {
                            val error = vm.toggleDone(ex, set, hints.getOrNull(index), settings)
                            if (error != null) onError(error)
                            else haptics.performHapticFeedback(if (set.done) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                        },
                        records = records[set.id].orEmpty(),
                    )
                }
            }
            FilledTonalButton(
                onClick = { vm.addSet(ex.workoutExercise.id) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.m, vertical = Dimens.xs),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(Dimens.iconSmall))
                Spacer(Modifier.width(Dimens.xs))
                Text("Add set")
            }
        }
    }
    if (showTarget && target != null) {
        ConfirmDialog(
            title = "Target: ${targetText(target, settings.unit)}",
            text = target.reason,
            confirmLabel = "Fill sets",
            onConfirm = { showTarget = false; vm.fillTarget(ex.workoutExercise.id, target) },
            onDismiss = { showTarget = false },
            destructive = false,
            dismissLabel = "Close",
        )
    }
}

/** "82.5 kg × 8" or "13 reps". */
fun targetText(target: ProgressionTarget, unit: WeightUnit): String =
    target.weightKg?.let { "${formatWeight(it, unit)} × ${target.reps}" } ?: "${target.reps} reps"

/** "heaviest weight, best est. 1RM" */
internal fun recordNames(kinds: List<RecordKind>): String = kinds.joinToString { k -> k.label.replaceFirstChar { it.lowercase() } }

/** A small trophy on a set that holds a record of this session. */
@Composable
internal fun RecordTrophy(kinds: List<RecordKind>, modifier: Modifier = Modifier) {
    if (kinds.isEmpty()) return
    Icon(
        Icons.Filled.EmojiEvents,
        contentDescription = "Record: " + recordNames(kinds),
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(14.dp),
    )
}

/** The exercise's name (with its superset label); a tap opens its history, charts and records. */
@Composable
internal fun ExerciseTitle(name: String, superset: String?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClickLabel = "Show history", onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(vertical = Dimens.xs),
        verticalArrangement = Arrangement.Center,
    ) {
        superset?.let { SupersetLabel(it) }
        Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

/** Today's target under the exercise name, styled like the rest-time row below it; tap for why. */
@Composable
private fun TargetRow(target: ProgressionTarget, unit: WeightUnit, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = Dimens.xs).clip(MaterialTheme.shapes.small).clickable(onClick = onClick),
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.TrendingUp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(Dimens.iconSmall),
        )
        Spacer(Modifier.width(Dimens.xs))
        Text(
            "Target: ${targetText(target, unit)}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SetTableHeader(type: ExerciseType, unit: WeightUnit) {
    val style = MaterialTheme.typography.labelMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.m, vertical = Dimens.xs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("SET", style = style, color = color, modifier = Modifier.width(ColSet), textAlign = TextAlign.Center)
        Text("PREVIOUS", style = style, color = color, modifier = Modifier.weight(1f))
        when (type) {
            ExerciseType.WEIGHT_REPS -> {
                Text(unit.label.uppercase(), style = style, color = color, modifier = Modifier.width(ColWeight), textAlign = TextAlign.Center)
                Text("REPS", style = style, color = color, modifier = Modifier.width(ColReps), textAlign = TextAlign.Center)
            }
            ExerciseType.REPS_ONLY ->
                Text("REPS", style = style, color = color, modifier = Modifier.width(ColWeight), textAlign = TextAlign.Center)
            ExerciseType.DURATION ->
                Text("TIME", style = style, color = color, modifier = Modifier.width(ColWeight), textAlign = TextAlign.Center)
        }
        Box(Modifier.width(ColCheck), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = color, modifier = Modifier.size(Dimens.iconSmall))
        }
    }
}

@Composable
private fun SetRow(
    set: WorkoutSetEntity,
    number: Int,
    type: ExerciseType,
    unit: WeightUnit,
    previous: WorkoutSetEntity?,
    hint: SetHint?,
    onWeight: (Double?) -> Unit,
    onReps: (Int?) -> Unit,
    onDuration: (Int?) -> Unit,
    onType: (SetType) -> Unit,
    onDelete: () -> Unit,
    onCopyPrevious: (SetHint) -> Unit,
    onToggle: () -> Unit,
    records: List<RecordKind> = emptyList(),
) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val rowColor by animateColorAsState(if (set.done) colors.tertiaryContainer else colors.surfaceContainer, tween(Motion.SHORT), label = "setRow")
    val checkColor by animateColorAsState(if (set.done) colors.tertiary else colors.surfaceContainerHighest, tween(Motion.SHORT), label = "setCheck")
    // The check pops when a set is ticked, not when the screen first shows a done set.
    val pop = remember { Animatable(1f) }
    var wasDone by remember { mutableStateOf(set.done) }
    LaunchedEffect(set.done) {
        if (set.done && !wasDone) {
            pop.snapTo(0.6f)
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
        wasDone = set.done
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowColor)
            .padding(horizontal = Dimens.m, vertical = Dimens.xs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(ColSet)) {
            SetTypeBadge(set.type, number, Modifier.clickable { menu = true })
            RecordTrophy(records, Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp))
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                listOf(SetType.WARMUP, SetType.NORMAL, SetType.DROP, SetType.FAILURE).forEach { t ->
                    DropdownMenuItem(
                        text = { Text(t.label, color = setTypeColor(t)) },
                        leadingIcon = { SetTypeBadge(t, number) },
                        onClick = { menu = false; onType(t) },
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Delete set", color = colors.error) },
                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = colors.error) },
                    onClick = { menu = false; onDelete() },
                )
            }
        }
        Text(
            previousText(previous, type, unit),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.small)
                .clickable(enabled = previous != null) {
                    previous?.let { onCopyPrevious(SetHint(it.weightKg, it.reps, it.durationSec)) }
                }
                .padding(vertical = Dimens.s),
        )
        when (type) {
            ExerciseType.WEIGHT_REPS -> {
                SyncedNumberField(
                    value = set.weightKg,
                    format = { formatWeightValue(it, unit) },
                    parse = { t -> parseDecimal(t)?.let { unitToKg(it, unit) } },
                    same = { a, b -> nearlyEqual(a?.let { kgToUnit(it, unit) }, b?.let { kgToUnit(it, unit) }, 0.005) },
                    onValueChange = onWeight,
                    placeholder = hint?.weightKg?.let { formatWeightValue(it, unit) } ?: "",
                    decimal = true,
                    highlight = set.done,
                    modifier = Modifier.width(ColWeight),
                )
                RepsField(set.reps, hint?.reps, set.done, onReps, Modifier.width(ColReps))
            }
            ExerciseType.REPS_ONLY -> RepsField(set.reps, hint?.reps, set.done, onReps, Modifier.width(ColWeight))
            ExerciseType.DURATION -> SyncedNumberField(
                value = set.durationSec,
                format = { it?.let(::formatSeconds) ?: "" },
                parse = ::parseDurationInput,
                same = { a, b -> a == b },
                onValueChange = onDuration,
                placeholder = hint?.durationSec?.let(::formatSeconds) ?: "0:00",
                decimal = true,
                highlight = set.done,
                modifier = Modifier.width(ColWeight),
            )
        }
        Box(
            modifier = Modifier
                .width(ColCheck)
                .height(Dimens.fieldHeight)
                .clip(MaterialTheme.shapes.small)
                .background(checkColor)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Check,
                contentDescription = if (set.done) "Untick set" else "Tick set",
                tint = if (set.done) colors.onTertiary else colors.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            )
        }
    }
}

@Composable
private fun RepsField(reps: Int?, hint: Int?, done: Boolean, onReps: (Int?) -> Unit, modifier: Modifier) {
    SyncedNumberField(
        value = reps,
        format = { it?.toString() ?: "" },
        parse = ::parseInt,
        same = { a, b -> a == b },
        onValueChange = onReps,
        placeholder = hint?.toString() ?: "",
        highlight = done,
        modifier = modifier,
    )
}

@Composable
private fun RestBar(state: RestState, onAdjust: (Int) -> Unit, onSkip: () -> Unit) {
    val remaining by produceState(state.remainingMillis(), state) {
        while (true) {
            value = state.remainingMillis()
            delay(200)
        }
    }
    val total = state.totalSeconds * 1000f
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.navigationBarsPadding()) {
            LinearProgressIndicator(
                progress = { if (total > 0) (remaining / total).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Rest", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        formatClock((remaining + 999) / 1000),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                OutlinedButton(onClick = { onAdjust(-15) }) { Text("−15") }
                OutlinedButton(onClick = { onAdjust(15) }) { Text("+15") }
                Button(onClick = onSkip) { Text("Skip") }
            }
        }
    }
}
