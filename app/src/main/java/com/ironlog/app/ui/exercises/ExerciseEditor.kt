package com.ironlog.app.ui.exercises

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
import androidx.compose.material.icons.outlined.Timer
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.MuscleArea
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.domain.formatSeconds
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.RestTimePickerDialog
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExerciseForm(
    val loaded: Boolean = false,
    val existing: ExerciseEntity? = null,
    val name: String = "",
    val muscle: MuscleGroup = MuscleGroup.CHEST,
    val secondary: List<MuscleGroup> = emptyList(),
    val equipment: Equipment = Equipment.BARBELL,
    val type: ExerciseType = ExerciseType.WEIGHT_REPS,
    val restSeconds: Int? = null,
    val notes: String = "",
    /** Workouts that use this exercise; its type is locked once it has history. */
    val usage: Int = 0,
)

class ExerciseEditorViewModel(private val c: AppContainer, private val exerciseId: Long?) : ViewModel() {
    private val _form = MutableStateFlow(ExerciseForm(loaded = exerciseId == null))
    val form: StateFlow<ExerciseForm> = _form.asStateFlow()

    init {
        if (exerciseId != null) viewModelScope.launch {
            val e = c.exercises.get(exerciseId)
            _form.value = if (e == null) {
                ExerciseForm(loaded = true)
            } else {
                ExerciseForm(
                    loaded = true, existing = e, name = e.name, muscle = e.muscle, secondary = e.secondaryMuscles,
                    equipment = e.equipment,
                    type = e.type, restSeconds = e.restSeconds, notes = e.notes, usage = c.exercises.usageCount(e.id),
                )
            }
        }
    }

    fun edit(change: (ExerciseForm) -> ExerciseForm) = _form.update(change)

    /** Saves and returns the id of a newly created exercise, or null after an update. */
    suspend fun save(): Long? {
        val f = _form.value
        val existing = f.existing
        return if (existing == null) {
            val id = c.exercises.create(f.name, f.muscle, f.equipment, f.type, f.secondary)
            val created = c.exercises.get(id)
            if (created != null && (f.restSeconds != null || f.notes.isNotBlank())) {
                c.exercises.update(created.copy(restSeconds = f.restSeconds, notes = f.notes))
            }
            id
        } else {
            c.exercises.update(
                existing.copy(
                    name = f.name, muscle = f.muscle, equipment = f.equipment, type = f.type,
                    restSeconds = f.restSeconds, notes = f.notes,
                    secondaryMuscles = f.secondary.filter { it != f.muscle }.distinct(),
                )
            )
            null
        }
    }

    suspend fun delete() {
        _form.value.existing?.let { c.exercises.delete(it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExerciseEditorScreen(exerciseId: Long?, onClose: () -> Unit, onCreated: (Long) -> Unit, onDeleted: () -> Unit) {
    val vm = appViewModel { ExerciseEditorViewModel(it, exerciseId) }
    val form by vm.form.collectAsStateWithLifecycle()
    val settings = LocalSettings.current
    val scope = rememberCoroutineScope()
    var pickRest by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") } },
                title = { Text(if (form.existing == null) "New exercise" else "Edit exercise") },
                actions = {
                    TextButton(
                        enabled = form.loaded && form.name.isNotBlank(),
                        onClick = {
                            scope.launchUi {
                                val created = vm.save()
                                if (created != null) onCreated(created) else onClose()
                            }
                        },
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
            OutlinedTextField(
                value = form.name,
                onValueChange = { v -> vm.edit { it.copy(name = v) } },
                label = { Text("Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionHeader("Muscles")
            MusclesCard(form.muscle, form.secondary, figureHeight = PreviewHeight)

            SectionHeader("Main muscle")
            MuscleChoices(muscles = MuscleGroup.entries, isOn = { it == form.muscle }) { m ->
                vm.edit { it.copy(muscle = m, secondary = it.secondary - m) }
            }

            SectionHeader("Also works")
            Text(
                "Count as half a set each in your statistics.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MuscleChoices(muscles = MuscleGroup.entries.filter { it != form.muscle && it !in NotSecondary }, isOn = { it in form.secondary }) { m ->
                vm.edit { it.copy(secondary = if (m in it.secondary) it.secondary - m else it.secondary + m) }
            }

            SectionHeader("Equipment")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Equipment.entries.forEach { e ->
                    FilterChip(selected = form.equipment == e, onClick = { vm.edit { it.copy(equipment = e) } }, label = { Text(e.label) })
                }
            }

            SectionHeader("What you log")
            val typeLocked = form.usage > 0
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                ExerciseType.entries.forEach { t ->
                    FilterChip(
                        selected = form.type == t,
                        enabled = !typeLocked,
                        onClick = { vm.edit { it.copy(type = t) } },
                        label = { Text(t.label) },
                    )
                }
            }
            if (typeLocked) {
                Text(
                    "Locked because this exercise has logged workouts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionHeader("Rest timer")
            ListItem(
                headlineContent = {
                    Text(
                        when (val r = form.restSeconds) {
                            null -> "Default (${formatSeconds(settings.defaultRestSeconds)})"
                            0 -> "Off"
                            else -> formatSeconds(r)
                        }
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Timer, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable { pickRest = true },
            )

            SectionHeader("Notes")
            OutlinedTextField(
                value = form.notes,
                onValueChange = { v -> vm.edit { it.copy(notes = v) } },
                placeholder = { Text("Seat height, grip, cues…") },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            if (form.existing != null) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth().padding(top = Dimens.xl, bottom = Dimens.xl),
                ) { Text("Delete exercise", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    if (pickRest) {
        RestTimePickerDialog(
            current = form.restSeconds,
            defaultSeconds = settings.defaultRestSeconds,
            allowDefault = true,
            allowOff = true,
            onPick = { v -> vm.edit { it.copy(restSeconds = v) } },
            onDismiss = { pickRest = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete exercise?",
            text = if (form.usage > 0) {
                "\"${form.name}\" is used in ${form.usage} ${if (form.usage == 1) "workout" else "workouts"}. Its sets will be removed from them."
            } else {
                "\"${form.name}\" will be removed from the library and from routines."
            },
            confirmLabel = "Delete",
            onConfirm = { scope.launchUi { vm.delete(); onDeleted() } },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** Groups that are not a muscle, so they make no sense as a secondary one. */
private val NotSecondary = setOf(MuscleGroup.FULL_BODY, MuscleGroup.CARDIO, MuscleGroup.OTHER)

/**
 * Muscle chips under a small heading per body area. Full body, cardio and other are not body areas,
 * so they share one "Other" heading instead of each repeating its own name.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleChoices(muscles: List<MuscleGroup>, isOn: (MuscleGroup) -> Boolean, onToggle: (MuscleGroup) -> Unit) {
    val groups = muscles.groupBy { m -> m.area.takeUnless { it in NotAnArea } }
    groups.entries.sortedBy { it.key?.ordinal ?: Int.MAX_VALUE }.forEach { (area, list) ->
        Text(
            area?.label ?: "Other",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Dimens.s),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
            list.forEach { m -> FilterChip(selected = isOn(m), onClick = { onToggle(m) }, label = { Text(m.label) }) }
        }
    }
}

private val NotAnArea = setOf(MuscleArea.FULL_BODY, MuscleArea.CARDIO, MuscleArea.OTHER)
private val PreviewHeight = 200.dp
