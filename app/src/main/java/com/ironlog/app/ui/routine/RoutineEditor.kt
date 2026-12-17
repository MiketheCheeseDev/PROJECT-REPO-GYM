package com.ironlog.app.ui.routine

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import com.ironlog.app.AppContainer
import com.ironlog.app.data.model.DraftExercise
import com.ironlog.app.data.model.DraftSet
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.RoutineDraft
import com.ironlog.app.data.model.SetType
import com.ironlog.app.domain.canLinkWithNext
import com.ironlog.app.domain.formatSeconds
import com.ironlog.app.domain.formatWeightValue
import com.ironlog.app.domain.kgToUnit
import com.ironlog.app.domain.linkWithNext as linkSupersets
import com.ironlog.app.domain.nearlyEqual
import com.ironlog.app.domain.normalizeSupersets
import com.ironlog.app.domain.parseDecimal
import com.ironlog.app.domain.parseInt
import com.ironlog.app.domain.supersetLabels
import com.ironlog.app.domain.unitToKg
import com.ironlog.app.domain.unlinkSuperset as removeFromSuperset
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.PICKED_EXERCISES
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.RestTimePickerDialog
import com.ironlog.app.ui.components.SetTypeBadge
import com.ironlog.app.ui.components.SupersetLabel
import com.ironlog.app.ui.components.SyncedNumberField
import com.ironlog.app.ui.components.setTypeColor
import com.ironlog.app.ui.components.supersetBar
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import com.ironlog.app.ui.workout.parseDurationInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RoutineEditorViewModel(private val c: AppContainer, routineId: Long?) : ViewModel() {
    private val _draft = MutableStateFlow<RoutineDraft?>(if (routineId == null) RoutineDraft() else null)
    val draft: StateFlow<RoutineDraft?> = _draft.asStateFlow()
    private var original: RoutineDraft? = _draft.value
    private var nextKey = 1_000_000L

    /** Key of the exercise being replaced while the picker is open. */
    var pendingReplace: Long? = null

    init {
        if (routineId != null) viewModelScope.launch {
            val loaded = c.routines.loadDraft(routineId) ?: RoutineDraft()
            original = loaded
            _draft.value = loaded
        }
    }

    val isDirty: Boolean get() = _draft.value != original

    private fun edit(change: (RoutineDraft) -> RoutineDraft) = _draft.update { it?.let(change) }

    private fun editExercise(key: Long, change: (DraftExercise) -> DraftExercise) =
        edit { d -> d.copy(exercises = d.exercises.map { if (it.key == key) change(it) else it }) }

    private fun editSet(exKey: Long, setKey: Long, change: (DraftSet) -> DraftSet) =
        editExercise(exKey) { e -> e.copy(sets = e.sets.map { if (it.key == setKey) change(it) else it }) }

    fun setName(v: String) = edit { it.copy(name = v) }
    fun setNotes(v: String) = edit { it.copy(notes = v) }

    fun onPicked(ids: LongArray) {
        val replace = pendingReplace
        pendingReplace = null
        viewModelScope.launch {
            val exercises = ids.toList().mapNotNull { c.exercises.get(it) }
            if (exercises.isEmpty()) return@launch
            if (replace != null) {
                editExercise(replace) { it.copy(exercise = exercises.first()) }
            } else {
                edit { d ->
                    d.copy(exercises = d.exercises + exercises.map { e ->
                        DraftExercise(key = nextKey++, exercise = e, sets = List(DEFAULT_SETS) { DraftSet(nextKey++) })
                    })
                }
            }
        }
    }

    fun addSet(exKey: Long) = editExercise(exKey) { e ->
        val last = e.sets.lastOrNull()
        e.copy(sets = e.sets + DraftSet(nextKey++, SetType.NORMAL, last?.weightKg, last?.reps, last?.durationSec))
    }

    fun removeSet(exKey: Long, setKey: Long) = editExercise(exKey) { e -> e.copy(sets = e.sets.filterNot { it.key == setKey }) }
    fun setType(exKey: Long, setKey: Long, t: SetType) = editSet(exKey, setKey) { it.copy(type = t) }
    fun setWeight(exKey: Long, setKey: Long, kg: Double?) = editSet(exKey, setKey) { it.copy(weightKg = kg) }
    fun setReps(exKey: Long, setKey: Long, r: Int?) = editSet(exKey, setKey) { it.copy(reps = r) }
    fun setDuration(exKey: Long, setKey: Long, s: Int?) = editSet(exKey, setKey) { it.copy(durationSec = s) }
    fun setRest(exKey: Long, s: Int?) = editExercise(exKey) { it.copy(restSeconds = s) }
    fun remove(exKey: Long) = edit { d -> d.copy(exercises = d.exercises.filterNot { it.key == exKey }).withValidSupersets() }

    fun linkWithNext(exKey: Long) = changeSupersets(exKey, ::linkSupersets)
    fun unlinkSuperset(exKey: Long) = changeSupersets(exKey, ::removeFromSuperset)

    private fun changeSupersets(exKey: Long, change: (List<Int?>, Int) -> List<Int?>) = edit { d ->
        val index = d.exercises.indexOfFirst { it.key == exKey }
        if (index < 0) d else d.withSupersets(change(d.exercises.map { it.supersetId }, index))
    }

    private fun RoutineDraft.withSupersets(ids: List<Int?>) =
        copy(exercises = exercises.zip(ids) { e, id -> e.copy(supersetId = id) })

    private fun RoutineDraft.withValidSupersets() = withSupersets(normalizeSupersets(exercises.map { it.supersetId }))

    fun move(exKey: Long, delta: Int) = edit { d ->
        val list = d.exercises.toMutableList()
        val from = list.indexOfFirst { it.key == exKey }
        val to = from + delta
        if (from < 0 || to !in list.indices) return@edit d
        list.add(to, list.removeAt(from))
        d.copy(exercises = list).withValidSupersets()
    }

    suspend fun save() {
        _draft.value?.let { c.routines.save(it) }
        original = _draft.value
    }

    private companion object {
        const val DEFAULT_SETS = 3
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditorScreen(
    routineId: Long?,
    backStackEntry: NavBackStackEntry,
    onClose: () -> Unit,
    onPickExercises: (single: Boolean, title: String) -> Unit,
) {
    val vm = appViewModel { RoutineEditorViewModel(it, routineId) }
    val draft by vm.draft.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val settings = LocalSettings.current
    var confirmLeave by remember { mutableStateOf(false) }
    var restFor by remember { mutableStateOf<DraftExercise?>(null) }

    val picked by backStackEntry.savedStateHandle.getStateFlow<LongArray?>(PICKED_EXERCISES, null)
        .collectAsStateWithLifecycle()
    LaunchedEffect(picked) {
        picked?.let {
            vm.onPicked(it)
            backStackEntry.savedStateHandle[PICKED_EXERCISES] = null
        }
    }

    fun close() {
        if (vm.isDirty) confirmLeave = true else onClose()
    }
    BackHandler { close() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = ::close) { Icon(Icons.Filled.Close, contentDescription = "Close") } },
                title = { Text(if (routineId == null) "New routine" else "Edit routine") },
                actions = {
                    Button(
                        enabled = draft?.name?.isNotBlank() == true,
                        onClick = { scope.launchUi { vm.save(); onClose() } },
                        modifier = Modifier.padding(end = Dimens.s),
                    ) { Text("Save") }
                },
            )
        },
    ) { padding ->
        val d = draft ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentPadding = PaddingValues(bottom = Dimens.xxl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            item {
                Column(Modifier.padding(horizontal = Dimens.screen), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    OutlinedTextField(
                        value = d.name,
                        onValueChange = vm::setName,
                        label = { Text("Routine name") },
                        placeholder = { Text("e.g. Push day") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = d.notes,
                        onValueChange = vm::setNotes,
                        label = { Text("Notes") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            val supersetIds = d.exercises.map { it.supersetId }
            val supersetLabels = supersetLabels(supersetIds)
            itemsIndexed(d.exercises, key = { _, ex -> ex.key }) { index, ex ->
                RoutineExerciseCard(
                    superset = supersetLabels[index],
                    canLinkWithNext = canLinkWithNext(supersetIds, index),
                    ex = ex,
                    vm = vm,
                    onRest = { restFor = ex },
                    onReplace = {
                        vm.pendingReplace = ex.key
                        onPickExercises(true, "Replace exercise")
                    },
                )
            }
            item {
                Button(
                    onClick = { onPickExercises(false, "Add exercises") },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screen),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.size(Dimens.s))
                    Text("Add exercises")
                }
            }
        }
    }

    if (confirmLeave) {
        ConfirmDialog(
            title = "Discard changes?",
            text = "Your changes to this routine are not saved.",
            confirmLabel = "Discard",
            dismissLabel = "Keep editing",
            onConfirm = onClose,
            onDismiss = { confirmLeave = false },
        )
    }
    restFor?.let { ex ->
        RestTimePickerDialog(
            current = ex.restSeconds,
            defaultSeconds = ex.exercise.restSeconds ?: settings.defaultRestSeconds,
            allowDefault = true,
            allowOff = true,
            onPick = { vm.setRest(ex.key, it) },
            onDismiss = { restFor = null },
        )
    }
}

private val ColSet = 32.dp
private val ColWeight = 72.dp
private val ColReps = 60.dp

@Composable
private fun RoutineExerciseCard(
    superset: String?,
    canLinkWithNext: Boolean,
    ex: DraftExercise,
    vm: RoutineEditorViewModel,
    onRest: () -> Unit,
    onReplace: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val unit = LocalSettings.current.unit
    val type = ex.exercise.type
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.s),
    ) {
        Column(Modifier.supersetBar(superset != null).padding(vertical = Dimens.s)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Dimens.m)) {
                Column(Modifier.weight(1f)) {
                    superset?.let { SupersetLabel(it) }
                    Text(ex.exercise.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Rest: " + when (val r = ex.restSeconds ?: ex.exercise.restSeconds) {
                            null -> "default"
                            0 -> "off"
                            else -> formatSeconds(r)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable(onClick = onRest),
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Exercise options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Rest timer") }, leadingIcon = { Icon(Icons.Outlined.Timer, null) }, onClick = { menu = false; onRest() })
                        DropdownMenuItem(text = { Text("Move up") }, leadingIcon = { Icon(Icons.Outlined.ArrowUpward, null) }, onClick = { menu = false; vm.move(ex.key, -1) })
                        DropdownMenuItem(text = { Text("Move down") }, leadingIcon = { Icon(Icons.Outlined.ArrowDownward, null) }, onClick = { menu = false; vm.move(ex.key, 1) })
                        if (canLinkWithNext) {
                            DropdownMenuItem(text = { Text("Superset with next") }, leadingIcon = { Icon(Icons.Outlined.Link, null) }, onClick = { menu = false; vm.linkWithNext(ex.key) })
                        }
                        if (superset != null) {
                            DropdownMenuItem(text = { Text("Remove from superset") }, leadingIcon = { Icon(Icons.Outlined.LinkOff, null) }, onClick = { menu = false; vm.unlinkSuperset(ex.key) })
                        }
                        DropdownMenuItem(text = { Text("Replace exercise") }, leadingIcon = { Icon(Icons.Outlined.SwapHoriz, null) }, onClick = { menu = false; onReplace() })
                        DropdownMenuItem(
                            text = { Text("Remove exercise", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; vm.remove(ex.key) },
                        )
                    }
                }
            }
            // Header
            val labelStyle = MaterialTheme.typography.labelMedium
            val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Dimens.m, vertical = Dimens.xs),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text("SET", style = labelStyle, color = labelColor, modifier = Modifier.width(ColSet), textAlign = TextAlign.Center)
                Spacer(Modifier.weight(1f))
                when (type) {
                    ExerciseType.WEIGHT_REPS -> {
                        Text(unit.label.uppercase(), style = labelStyle, color = labelColor, modifier = Modifier.width(ColWeight), textAlign = TextAlign.Center)
                        Text("REPS", style = labelStyle, color = labelColor, modifier = Modifier.width(ColReps), textAlign = TextAlign.Center)
                    }
                    ExerciseType.REPS_ONLY -> Text("REPS", style = labelStyle, color = labelColor, modifier = Modifier.width(ColWeight), textAlign = TextAlign.Center)
                    ExerciseType.DURATION -> Text("TIME", style = labelStyle, color = labelColor, modifier = Modifier.width(ColWeight), textAlign = TextAlign.Center)
                }
            }
            var number = 0
            ex.sets.forEach { set ->
                if (set.type != SetType.WARMUP) number++
                val n = number
                key(set.key) {
                    var setMenu by remember { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Dimens.m, vertical = Dimens.xs),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(ColSet)) {
                            SetTypeBadge(set.type, n, Modifier.clickable { setMenu = true })
                            DropdownMenu(expanded = setMenu, onDismissRequest = { setMenu = false }) {
                                listOf(SetType.WARMUP, SetType.NORMAL, SetType.DROP, SetType.FAILURE).forEach { t ->
                                    DropdownMenuItem(
                                        text = { Text(t.label, color = setTypeColor(t)) },
                                        leadingIcon = { SetTypeBadge(t, n) },
                                        onClick = { setMenu = false; vm.setType(ex.key, set.key, t) },
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Delete set", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { setMenu = false; vm.removeSet(ex.key, set.key) },
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        when (type) {
                            ExerciseType.WEIGHT_REPS -> {
                                SyncedNumberField(
                                    value = set.weightKg,
                                    format = { formatWeightValue(it, unit) },
                                    parse = { t -> parseDecimal(t)?.let { unitToKg(it, unit) } },
                                    same = { a, b -> nearlyEqual(a?.let { kgToUnit(it, unit) }, b?.let { kgToUnit(it, unit) }, 0.005) },
                                    onValueChange = { vm.setWeight(ex.key, set.key, it) },
                                    placeholder = "–",
                                    decimal = true,
                                    modifier = Modifier.width(ColWeight),
                                )
                                SyncedNumberField(
                                    value = set.reps,
                                    format = { it?.toString() ?: "" },
                                    parse = ::parseInt,
                                    same = { a, b -> a == b },
                                    onValueChange = { vm.setReps(ex.key, set.key, it) },
                                    placeholder = "–",
                                    modifier = Modifier.width(ColReps),
                                )
                            }
                            ExerciseType.REPS_ONLY -> SyncedNumberField(
                                value = set.reps,
                                format = { it?.toString() ?: "" },
                                parse = ::parseInt,
                                same = { a, b -> a == b },
                                onValueChange = { vm.setReps(ex.key, set.key, it) },
                                placeholder = "–",
                                modifier = Modifier.width(ColWeight),
                            )
                            ExerciseType.DURATION -> SyncedNumberField(
                                value = set.durationSec,
                                format = { it?.let(::formatSeconds) ?: "" },
                                parse = ::parseDurationInput,
                                same = { a, b -> a == b },
                                onValueChange = { vm.setDuration(ex.key, set.key, it) },
                                placeholder = "0:00",
                                decimal = true,
                                modifier = Modifier.width(ColWeight),
                            )
                        }
                    }
                }
            }
            FilledTonalButton(
                onClick = { vm.addSet(ex.key) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.m, vertical = Dimens.xs),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(Dimens.iconSmall))
                Spacer(Modifier.width(Dimens.xs))
                Text("Add set")
            }
            if (ex.sets.isEmpty()) {
                TextButton(onClick = { vm.remove(ex.key) }, modifier = Modifier.padding(start = Dimens.s)) {
                    Text("Remove exercise", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
