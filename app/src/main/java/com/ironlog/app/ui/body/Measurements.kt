package com.ironlog.app.ui.body

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.formatDecimal
import com.ironlog.app.domain.parseDecimal
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ChartPoint
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.DatePickerDialogFor
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.LineChart
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.StatItem
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.exercises.formatDate
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

// ---- Formatting ----

fun formatMeasurement(value: Double, unit: String): String =
    if (unit.isBlank()) formatDecimal(value) else if (unit == "%") "${formatDecimal(value)}%" else "${formatDecimal(value)} $unit"

/** "+1.5 cm", "-0.3 kg" or "±0 cm". */
fun formatChange(delta: Double, unit: String): String {
    val sign = when {
        delta > 1e-9 -> "+"
        delta < -1e-9 -> "-"
        else -> "±"
    }
    return sign + formatMeasurement(kotlin.math.abs(delta), unit)
}

private val shortDay = DateTimeFormatter.ofPattern("d MMM")

fun formatShortDay(millis: Long): String = formatDate(millis, shortDay)

/** Units offered as one-tap chips. Any other text works too. */
val UnitSuggestions = listOf("cm", "in", "mm", "kg", "lb", "%")

/** Suggested measurements; lengths follow the weight unit (kg goes with cm, lb with in). */
fun suggestedMeasurements(unit: WeightUnit): List<Pair<String, String>> {
    val length = if (unit == WeightUnit.KG) "cm" else "in"
    return listOf(
        "Body weight" to unit.label,
        "Body fat" to "%",
        "Neck" to length,
        "Shoulders" to length,
        "Chest" to length,
        "Left arm" to length,
        "Right arm" to length,
        "Left forearm" to length,
        "Right forearm" to length,
        "Waist" to length,
        "Hips" to length,
        "Left thigh" to length,
        "Right thigh" to length,
        "Left calf" to length,
        "Right calf" to length,
    )
}

// ---- Dialogs ----

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeasurementTypeDialog(
    title: String,
    initialName: String,
    initialUnit: String,
    confirmLabel: String,
    onConfirm: (name: String, unit: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var unit by remember { mutableStateOf(initialUnit) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g. Left arm") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Unit") },
                    placeholder = { Text("e.g. cm") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    UnitSuggestions.forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim(), unit.trim()); onDismiss() }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Adds or edits one value. [existing] null means a new entry dated now. */
@Composable
private fun EntryDialog(
    type: MeasurementTypeEntity,
    existing: MeasurementEntity?,
    onSave: (value: Double, takenAt: Long) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(existing?.let { formatDecimal(it.value) }.orEmpty()) }
    var takenAt by remember { mutableStateOf(existing?.takenAt ?: System.currentTimeMillis()) }
    var pickDate by remember { mutableStateOf(false) }
    val value = parseDecimal(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(type.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    suffix = { Text(type.unit) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { pickDate = true }) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.padding(end = Dimens.s))
                    Text(formatDate(takenAt))
                }
                if (onDelete != null) {
                    TextButton(onClick = { onDelete(); onDismiss() }) {
                        Text("Delete this value", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = value != null, onClick = { value?.let { onSave(it, takenAt) }; onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (pickDate) DatePickerDialogFor(takenAt, onPick = { takenAt = it }, onDismiss = { pickDate = false })
}

// ---- Detail ----

class MeasurementDetailViewModel(private val c: AppContainer, private val typeId: Long) : ViewModel() {
    val type: StateFlow<MeasurementTypeEntity?> =
        c.body.observeType(typeId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val entries: StateFlow<List<MeasurementEntity>?> =
        c.body.observeMeasurements(typeId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(value: Double, takenAt: Long) = viewModelScope.launch {
        c.body.log(mapOf(typeId to value), takenAt)
        c.goals.checkAchievements()
    }
    fun update(row: MeasurementEntity) = viewModelScope.launch {
        c.body.updateMeasurement(row)
        c.goals.checkAchievements()
    }
    fun delete(id: Long) = viewModelScope.launch { c.body.deleteMeasurement(id) }
    fun rename(name: String, unit: String) {
        val t = type.value ?: return
        viewModelScope.launch { c.body.updateType(t.copy(name = name, unit = unit)) }
    }
    suspend fun deleteType() = c.body.deleteType(typeId)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeasurementDetailScreen(typeId: Long, onBack: () -> Unit) {
    val vm = appViewModel { MeasurementDetailViewModel(it, typeId) }
    val type by vm.type.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var editType by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MeasurementEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text(type?.name ?: "") },
                actions = {
                    IconButton(onClick = { editType = true }) { Icon(Icons.Outlined.Edit, contentDescription = "Rename") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete measurement") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, contentDescription = "Add value") }
        },
    ) { padding ->
        val t = type ?: return@Scaffold
        val list = entries ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.fabClearance),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Add,
                        title = "No values yet",
                        text = "Add your first ${t.name.lowercase()} value with the + button.",
                    )
                }
                return@LazyColumn
            }
            item {
                SurfaceCard {
                    Row(Modifier.fillMaxWidth()) {
                        StatItem("Current", formatMeasurement(list.last().value, t.unit), Modifier.weight(1f))
                        StatItem(
                            "Since ${formatShortDay(list.first().takenAt)}",
                            formatChange(list.last().value - list.first().value, t.unit),
                            Modifier.weight(1f),
                        )
                    }
                    Row(Modifier.fillMaxWidth().padding(top = Dimens.m)) {
                        StatItem("Lowest", formatMeasurement(list.minOf { it.value }, t.unit), Modifier.weight(1f))
                        StatItem("Highest", formatMeasurement(list.maxOf { it.value }, t.unit), Modifier.weight(1f))
                    }
                }
            }
            if (list.size >= 2) {
                item {
                    SurfaceCard {
                        LineChart(
                            points = list.map { ChartPoint(it.takenAt, it.value) },
                            formatY = { formatDecimal(it, 1) },
                        )
                    }
                }
            }
            item { SectionHeader("History") }
            val reversed = list.asReversed()
            items(reversed, key = { it.id }) { row ->
                val index = list.indexOf(row)
                val previous = list.getOrNull(index - 1)
                ListItem(
                    headlineContent = { Text(formatMeasurement(row.value, t.unit)) },
                    supportingContent = { Text(formatDate(row.takenAt)) },
                    trailingContent = {
                        if (previous != null) {
                            Text(
                                formatChange(row.value - previous.value, t.unit),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable { editing = row },
                )
            }
        }
    }

    val t = type
    if (t != null) {
        if (adding) EntryDialog(t, null, onSave = { v, at -> vm.add(v, at) }, onDelete = null, onDismiss = { adding = false })
        editing?.let { row ->
            EntryDialog(
                t, row,
                onSave = { v, at -> vm.update(row.copy(value = v, takenAt = at)) },
                onDelete = { vm.delete(row.id) },
                onDismiss = { editing = null },
            )
        }
        if (editType) {
            MeasurementTypeDialog(
                title = "Edit measurement",
                initialName = t.name,
                initialUnit = t.unit,
                confirmLabel = "Save",
                onConfirm = vm::rename,
                onDismiss = { editType = false },
            )
        }
        if (confirmDelete) {
            ConfirmDialog(
                title = "Delete ${t.name}?",
                text = "This deletes the measurement and all ${entries?.size ?: 0} values logged for it.",
                confirmLabel = "Delete",
                onConfirm = { scope.launchUi { vm.deleteType(); onBack() } },
                onDismiss = { confirmDelete = false },
            )
        }
    }
}

// ---- Log several at once ----

class LogMeasurementsViewModel(private val c: AppContainer) : ViewModel() {
    /** Each type with its latest value, shown as a hint. */
    val rows: StateFlow<List<Pair<MeasurementTypeEntity, MeasurementEntity?>>?> =
        combine(c.body.observeTypes(), c.body.observeMeasurements()) { types, values ->
            val latest = values.groupBy { it.typeId }.mapValues { (_, v) -> v.maxByOrNull { it.takenAt } }
            types.map { it to latest[it.id] }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun save(values: Map<Long, Double>, takenAt: Long) {
        c.body.log(values, takenAt)
        c.goals.checkAchievements()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogMeasurementsScreen(onClose: () -> Unit) {
    val vm = appViewModel { LogMeasurementsViewModel(it) }
    val rows by vm.rows.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val texts = remember { mutableStateMapOf<Long, String>() }
    var takenAt by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    var pickDate by remember { mutableStateOf(false) }
    val values = texts.mapNotNull { (id, t) -> parseDecimal(t)?.let { id to it } }.toMap()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") } },
                title = { Text("Log measurements") },
                actions = {
                    TextButton(enabled = values.isNotEmpty(), onClick = { scope.launchUi { vm.save(values, takenAt); onClose() } }) {
                        Text("Save")
                    }
                },
            )
        },
    ) { padding ->
        val list = rows ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = Dimens.xl),
        ) {
            item {
                ListItem(
                    headlineContent = { Text("Date") },
                    supportingContent = { Text(formatDate(takenAt)) },
                    leadingContent = { Icon(Icons.Outlined.CalendarToday, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.clickable { pickDate = true },
                )
            }
            item {
                Text(
                    "Fill in what you measured today. Empty fields are skipped.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.screen, vertical = Dimens.s),
                )
            }
            items(list, key = { it.first.id }) { (type, last) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screen, vertical = Dimens.xs),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(type.name, style = MaterialTheme.typography.bodyLarge)
                        if (last != null) {
                            Text(
                                "Last: ${formatMeasurement(last.value, type.unit)}, ${formatShortDay(last.takenAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    OutlinedTextField(
                        value = texts[type.id].orEmpty(),
                        onValueChange = { texts[type.id] = it },
                        singleLine = true,
                        placeholder = { Text(last?.let { formatDecimal(it.value) }.orEmpty()) },
                        suffix = { Text(type.unit) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.width(LogFieldWidth),
                    )
                }
            }
        }
    }
    if (pickDate) DatePickerDialogFor(takenAt, onPick = { takenAt = it }, onDismiss = { pickDate = false })
}

private val LogFieldWidth = 132.dp

// ---- Add types ----

class AddMeasurementTypesViewModel(private val c: AppContainer) : ViewModel() {
    val existing: StateFlow<List<MeasurementTypeEntity>?> =
        c.body.observeTypes().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun add(types: List<Pair<String, String>>) = c.body.addTypes(types)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMeasurementTypesScreen(onClose: () -> Unit) {
    val vm = appViewModel { AddMeasurementTypesViewModel(it) }
    val existing by vm.existing.collectAsStateWithLifecycle()
    val unit = LocalSettings.current.unit
    val scope = rememberCoroutineScope()
    val custom = remember { mutableStateListOf<Pair<String, String>>() }
    val checked = remember { mutableStateListOf<Pair<String, String>>() }
    var newCustom by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") } },
                title = { Text("Add measurements") },
                actions = {
                    TextButton(enabled = checked.isNotEmpty(), onClick = {
                        // Keep the order of the list, not the order of tapping.
                        val all = custom + suggestedMeasurements(unit)
                        scope.launchUi { vm.add(all.filter { it in checked }); onClose() }
                    }) { Text("Add") }
                },
            )
        },
    ) { padding ->
        val taken = existing?.map { it.name.lowercase() }?.toSet() ?: return@Scaffold
        val options = custom + suggestedMeasurements(unit).filter { it.first.lowercase() !in taken }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = Dimens.xl),
        ) {
            item {
                ListItem(
                    headlineContent = { Text("Your own measurement") },
                    supportingContent = { Text("Any name, any unit") },
                    leadingContent = { Icon(Icons.Filled.Add, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.clickable { newCustom = true },
                )
            }
            item { SectionHeader("Suggestions", Modifier.padding(horizontal = Dimens.screen)) }
            items(options, key = { it.first + "|" + it.second }) { option ->
                val on = option in checked
                ListItem(
                    headlineContent = { Text(option.first) },
                    supportingContent = { Text(option.second) },
                    leadingContent = { Checkbox(checked = on, onCheckedChange = null) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.clickable { if (on) checked.remove(option) else checked.add(option) },
                )
            }
        }
    }
    if (newCustom) {
        MeasurementTypeDialog(
            title = "Your own measurement",
            initialName = "",
            initialUnit = if (unit == WeightUnit.KG) "cm" else "in",
            confirmLabel = "Add",
            onConfirm = { name, u ->
                val option = name to u
                if (option !in custom) custom.add(0, option)
                if (option !in checked) checked.add(option)
            },
            onDismiss = { newCustom = false },
        )
    }
}
