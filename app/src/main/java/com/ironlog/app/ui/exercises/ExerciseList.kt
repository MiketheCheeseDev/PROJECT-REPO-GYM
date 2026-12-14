package com.ironlog.app.ui.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.repo.ExerciseRepository
import com.ironlog.app.ui.CREATED_EXERCISE
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.LetterAvatar
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class ExerciseListViewModel(repo: ExerciseRepository) : ViewModel() {
    val exercises: StateFlow<List<ExerciseEntity>?> =
        repo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Matches every word of the query against name, muscle and equipment. */
fun filterExercises(all: List<ExerciseEntity>, query: String, muscle: MuscleGroup?): List<ExerciseEntity> {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return all.filter { e ->
        (muscle == null || e.muscle == muscle) &&
            words.all { w ->
                e.name.lowercase().contains(w) || e.muscle.label.lowercase().contains(w) ||
                    e.equipment.label.lowercase().contains(w)
            }
    }
}

@Composable
private fun SearchAndFilter(
    query: String,
    onQuery: (String) -> Unit,
    muscle: MuscleGroup?,
    onMuscle: (MuscleGroup?) -> Unit,
) {
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text("Search exercises") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screen),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Dimens.screen, vertical = Dimens.s),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            item { FilterChip(selected = muscle == null, onClick = { onMuscle(null) }, label = { Text("All") }) }
            items(MuscleGroup.entries) { m ->
                FilterChip(selected = muscle == m, onClick = { onMuscle(if (muscle == m) null else m) }, label = { Text(m.label) })
            }
        }
    }
}

@Composable
private fun ExerciseRow(exercise: ExerciseEntity, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(exercise.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                "${exercise.muscle.label} · ${exercise.equipment.label}" + if (exercise.isCustom) " · Custom" else "",
                maxLines = 1,
            )
        },
        leadingContent = { LetterAvatar(exercise.name) },
        trailingContent = if (selected) {
            { Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
        } else {
            null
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
    var query by rememberSaveable { mutableStateOf("") }
    var muscle by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Exercises") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreate) { Icon(Icons.Filled.Add, contentDescription = "New exercise") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchAndFilter(query, { query = it }, muscle, { muscle = it })
            val list = all?.let { filterExercises(it, query, muscle) }
            ExerciseLazyList(list, selected = emptySet(), onClick = { onOpen(it.id) })
        }
    }
}

@Composable
private fun ExerciseLazyList(list: List<ExerciseEntity>?, selected: Set<Long>, onClick: (ExerciseEntity) -> Unit) {
    if (list == null) return
    if (list.isEmpty()) {
        EmptyState(Icons.Outlined.SearchOff, "No exercises found", "Try another word, or create your own exercise.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = Dimens.fabClearance)) {
        items(list, key = { it.id }) { e -> ExerciseRow(e, e.id in selected) { onClick(e) } }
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
    var query by rememberSaveable { mutableStateOf("") }
    var muscle by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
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
            SearchAndFilter(query, { query = it }, muscle, { muscle = it })
            val list = all?.let { filterExercises(it, query, muscle) }
            ExerciseLazyList(list, selected.toSet()) { e ->
                when {
                    single -> onPicked(listOf(e.id))
                    e.id in selected -> selected.remove(e.id)
                    else -> selected.add(e.id)
                }
            }
        }
    }
}
