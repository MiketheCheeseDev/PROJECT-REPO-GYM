package com.ironlog.app.ui.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.ExerciseUse
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleArea
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.repo.ExerciseRepository
import com.ironlog.app.ui.CREATED_EXERCISE
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.body.BodyFigure
import com.ironlog.app.ui.body.preferredView
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.theme.Dimens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ExerciseListViewModel(repo: ExerciseRepository) : ViewModel() {
    val exercises: StateFlow<List<ExerciseEntity>?> =
        repo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val usage: StateFlow<Map<Long, ExerciseUse>> = repo.observeUsage()
        .map { list -> list.associateBy { it.exerciseId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

enum class ExerciseSort(val label: String) { NAME("Name"), RECENT("Recently used"), MOST("Most used") }

/**
 * Exercises in [area] with [equipment] (null for any) whose name, muscle, area or equipment matches
 * every word of [query], sorted by [sort]. Exercises never used come last when sorting by use.
 */
fun filterExercises(
    all: List<ExerciseEntity>,
    query: String,
    area: MuscleArea?,
    equipment: Equipment?,
    sort: ExerciseSort,
    usage: Map<Long, ExerciseUse>,
): List<ExerciseEntity> {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val found = all.filter { e ->
        (area == null || e.muscle.area == area) && (equipment == null || e.equipment == equipment) &&
            words.all { w ->
                e.name.lowercase().contains(w) || e.muscle.label.lowercase().contains(w) ||
                    e.muscle.area.label.lowercase().contains(w) || e.equipment.label.lowercase().contains(w)
            }
    }
    val byName = compareBy<ExerciseEntity> { it.name.lowercase() }
    return when (sort) {
        ExerciseSort.NAME -> found.sortedWith(byName)
        ExerciseSort.RECENT -> found.sortedWith(compareByDescending<ExerciseEntity> { usage[it.id]?.lastUsed ?: Long.MIN_VALUE }.then(byName))
        ExerciseSort.MOST -> found.sortedWith(
            compareByDescending<ExerciseEntity> { usage[it.id]?.sessions ?: 0 }
                .thenByDescending { usage[it.id]?.lastUsed ?: Long.MIN_VALUE }
                .then(byName)
        )
    }
}

/** "Today", "Yesterday", "3 days ago", "2 weeks ago", "4 months ago", "1 year ago" by calendar day. */
fun formatAgo(millis: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    fun day(m: Long): LocalDate = Instant.ofEpochMilli(m).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(day(millis), day(now)).coerceAtLeast(0)
    fun plural(n: Long, word: String) = if (n == 1L) "1 $word ago" else "$n ${word}s ago"
    return when {
        days == 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 14 -> plural(days, "day")
        days < 60 -> plural(days / 7, "week")
        days < 365 -> plural(days / 30, "month")
        else -> plural(days / 365, "year")
    }
}

/** Search field, then chips for area, equipment and sort, shared by the library and the picker. */
@Composable
private fun SearchAndFilter(state: ListFilters) {
    Column {
        OutlinedTextField(
            value = state.query,
            onValueChange = { state.query = it },
            placeholder = { Text("Search exercises") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { state.query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screen),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Dimens.screen, vertical = Dimens.s),
        ) {
            MenuChip(
                label = state.area?.label ?: "Area",
                active = state.area != null,
                options = listOf<MuscleArea?>(null) + MuscleArea.entries,
                optionLabel = { it?.label ?: "All areas" },
                current = state.area,
                onPick = { state.area = it },
            )
            MenuChip(
                label = state.equipment?.label ?: "Equipment",
                active = state.equipment != null,
                options = listOf<Equipment?>(null) + Equipment.entries,
                optionLabel = { it?.label ?: "All equipment" },
                current = state.equipment,
                onPick = { state.equipment = it },
            )
            MenuChip(
                label = state.sort.label,
                active = state.sort != ExerciseSort.NAME,
                options = ExerciseSort.entries,
                optionLabel = { it.label },
                current = state.sort,
                onPick = { state.sort = it },
                leadingIcon = Icons.AutoMirrored.Filled.Sort,
            )
        }
    }
}

/** Filter chip that opens a menu of [options]; the [current] one is ticked. */
@Composable
private fun <T> MenuChip(
    label: String,
    active: Boolean,
    options: List<T>,
    optionLabel: (T) -> String,
    current: T,
    onPick: (T) -> Unit,
    leadingIcon: ImageVector? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = active,
            onClick = { open = true },
            label = { Text(label) },
            leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) } },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = { onPick(option); open = false },
                    trailingIcon = if (option == current) {
                        { Icon(Icons.Filled.Check, contentDescription = "Selected") }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/** Search text and filters of an exercise list, kept across rotation. */
private class ListFilters(query: String, area: MuscleArea?, equipment: Equipment?, sort: ExerciseSort) {
    var query by mutableStateOf(query)
    var area by mutableStateOf(area)
    var equipment by mutableStateOf(equipment)
    var sort by mutableStateOf(sort)

    val anyFilter get() = area != null || equipment != null

    fun apply(all: List<ExerciseEntity>, usage: Map<Long, ExerciseUse>) = filterExercises(all, query, area, equipment, sort, usage)

    companion object {
        val Saver = listSaver<ListFilters, Any?>(
            save = { listOf(it.query, it.area, it.equipment, it.sort) },
            restore = { ListFilters(it[0] as String, it[1] as MuscleArea?, it[2] as Equipment?, it[3] as ExerciseSort) },
        )
    }
}

@Composable
private fun rememberListFilters() = rememberSaveable(saver = ListFilters.Saver) { ListFilters("", null, null, ExerciseSort.NAME) }

/** Small figure with the main muscle in full colour and the secondary ones at half. */
@Composable
fun MuscleThumbnail(exercise: ExerciseEntity, modifier: Modifier = Modifier) {
    BodyFigure(
        intensity = muscleRoles(exercise),
        views = listOf(preferredView(exercise.muscle)),
        showLabels = false,
        focus = exercise.muscle,
        description = "",
        modifier = modifier.size(ThumbWidth, ThumbHeight),
    )
}

/** Main muscle at full intensity, secondary muscles at half: how the figure shows one exercise. */
fun muscleRoles(exercise: ExerciseEntity): Map<MuscleGroup, Float> =
    exercise.secondaryMuscles.associateWith { 0.5f } + (exercise.muscle to 1f)

@Composable
private fun ExerciseRow(exercise: ExerciseEntity, use: ExerciseUse?, now: Long, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(exercise.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                "${exercise.muscle.label} · ${exercise.equipment.label}" + if (exercise.isCustom) " · Custom" else "",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = { MuscleThumbnail(exercise) },
        trailingContent = when {
            selected -> {
                { Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
            }
            use != null -> {
                { Text(formatAgo(use.lastUsed, now), style = MaterialTheme.typography.bodySmall) }
            }
            else -> null
        },
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}

/** Library tab: browse, search and open exercises. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseLibraryScreen(onOpen: (Long) -> Unit, onCreate: () -> Unit) {
    val vm = appViewModel { ExerciseListViewModel(it.exercises) }
    val all by vm.exercises.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val filters = rememberListFilters()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Exercises") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreate) { Icon(Icons.Filled.Add, contentDescription = "New exercise") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchAndFilter(filters)
            ExerciseLazyList(all?.let { filters.apply(it, usage) }, usage, filters, selected = emptySet(), onClick = { onOpen(it.id) })
        }
    }
}

@Composable
private fun ExerciseLazyList(
    list: List<ExerciseEntity>?,
    usage: Map<Long, ExerciseUse>,
    filters: ListFilters,
    selected: Set<Long>,
    onClick: (ExerciseEntity) -> Unit,
) {
    if (list == null) return
    if (list.isEmpty()) {
        EmptyState(
            Icons.Outlined.SearchOff,
            "No exercises found",
            if (filters.anyFilter) "Try another word or filter, or create your own exercise." else "Try another word, or create your own exercise.",
            action = if (filters.anyFilter) {
                { TextButton(onClick = { filters.area = null; filters.equipment = null }) { Text("Clear filters") } }
            } else {
                null
            },
        )
        return
    }
    val now = remember { System.currentTimeMillis() }
    LazyColumn(contentPadding = PaddingValues(bottom = Dimens.fabClearance)) {
        items(list, key = { it.id }) { e -> ExerciseRow(e, usage[e.id], now, e.id in selected) { onClick(e) } }
    }
}

/** Picker: choose one exercise ([single]) or several to hand back to the previous screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerScreen(
    single: Boolean,
    title: String,
    backStackEntry: NavBackStackEntry,
    onBack: () -> Unit,
    onPicked: (List<Long>) -> Unit,
    onCreate: () -> Unit,
) {
    val vm = appViewModel { ExerciseListViewModel(it.exercises) }
    val all by vm.exercises.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val filters = rememberListFilters()
    val selected = remember { mutableStateListOf<Long>() }

    // A newly created exercise is selected right away.
    val created by backStackEntry.savedStateHandle.getStateFlow<Long?>(CREATED_EXERCISE, null).collectAsStateWithLifecycle()
    LaunchedEffect(created) {
        created?.let { id ->
            backStackEntry.savedStateHandle[CREATED_EXERCISE] = null
            if (single) onPicked(listOf(id)) else if (id !in selected) selected.add(id)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text(title) },
                actions = { TextButton(onClick = onCreate) { Text("Create") } },
            )
        },
        bottomBar = {
            if (!single && selected.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Box(Modifier.navigationBarsPadding().padding(Dimens.screen)) {
                        Button(onClick = { onPicked(selected.toList()) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (selected.size == 1) "Add 1 exercise" else "Add ${selected.size} exercises")
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Spacer(Modifier.size(Dimens.xs))
            SearchAndFilter(filters)
            ExerciseLazyList(all?.let { filters.apply(it, usage) }, usage, filters, selected.toSet()) { e ->
                when {
                    single -> onPicked(listOf(e.id))
                    e.id in selected -> selected.remove(e.id)
                    else -> selected.add(e.id)
                }
            }
        }
    }
}

private val ThumbWidth = 40.dp
private val ThumbHeight = 56.dp

