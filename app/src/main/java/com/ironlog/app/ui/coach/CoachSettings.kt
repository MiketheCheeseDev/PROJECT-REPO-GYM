package com.ironlog.app.ui.coach

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.coach.CoachError
import com.ironlog.app.data.coach.CoachUsage
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import java.text.NumberFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Shown before the first question and in Settings. */
const val COACH_DISCLOSURE =
    "Your question and a summary of your training go to Google's Gemini API. On a free API key Google may use " +
        "them to improve its products. Progress photos are never sent."

private val ModelListHeight = 280.dp

/** The coach's key, model and usage, shared by the Coach screen and Settings. */
class CoachSettingsViewModel(private val c: AppContainer) : ViewModel() {
    private val _hasKey = MutableStateFlow<Boolean?>(null)
    val hasKey: StateFlow<Boolean?> = _hasKey.asStateFlow()
    private val _usage = MutableStateFlow<CoachUsage?>(null)
    val usage: StateFlow<CoachUsage?> = _usage.asStateFlow()
    /** Set when the phone could not store a key; the screen shows it until [clearKeyError]. */
    private val _keyError = MutableStateFlow<CoachError?>(null)
    val keyError: StateFlow<CoachError?> = _keyError.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _hasKey.value = c.coach.hasKey()
            _usage.value = c.coach.usageThisMonth()
        }
    }

    fun saveKey(key: String) {
        viewModelScope.launch {
            try {
                c.coach.saveKey(key)
            } catch (e: CoachError) {
                _keyError.value = e
            }
            refresh()
        }
    }

    fun clearKeyError() {
        _keyError.value = null
    }

    fun removeKey() {
        viewModelScope.launch {
            c.coach.removeKey()
            refresh()
        }
    }

    fun setModel(model: String) {
        viewModelScope.launch { c.settings.setCoachModel(model) }
    }

    suspend fun listModels(): List<String> = c.coach.listModels()
}

/** Settings > Coach: the key, the model, this month's usage and what gets sent. */
@Composable
fun CoachSettingsSection(inset: Modifier) {
    val vm = appViewModel { CoachSettingsViewModel(it) }
    val hasKey by vm.hasKey.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val keyError by vm.keyError.collectAsStateWithLifecycle()
    val settings = LocalSettings.current
    var editKey by remember { mutableStateOf(false) }
    var pickModel by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    SectionHeader("Coach", inset)
    ListItem(
        headlineContent = { Text("Gemini API key") },
        supportingContent = { Text(if (hasKey == true) "Saved" else "Not set") },
        leadingContent = { Icon(Icons.Outlined.Key, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable { editKey = true },
    )
    ListItem(
        headlineContent = { Text("Model") },
        supportingContent = { Text(settings.coachModel) },
        leadingContent = { Icon(Icons.Outlined.Memory, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable { pickModel = true },
    )
    ListItem(
        headlineContent = { Text("This month") },
        supportingContent = { Text(usage?.let(::usageText).orEmpty()) },
        leadingContent = { Icon(Icons.Outlined.DataUsage, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    )
    Text(
        "$COACH_DISCLOSURE Nothing is sent until you ask a question.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = inset,
    )

    if (editKey) {
        ApiKeyDialog(hasKey = hasKey == true, onSave = vm::saveKey, onRemove = vm::removeKey, onDismiss = { editKey = false })
    }
    keyError?.let { KeyNotSavedDialog(it, onRetry = { editKey = true }, onDismiss = vm::clearKeyError) }
    if (pickModel) {
        ModelPickerDialog(current = settings.coachModel, load = vm::listModels, onPick = vm::setModel, onDismiss = { pickModel = false })
    }
}

/** The key could not be stored; "Try again" opens the key dialog again. */
@Composable
fun KeyNotSavedDialog(error: CoachError, onRetry: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        title = "Key not saved",
        text = coachErrorText(error),
        confirmLabel = "Try again",
        onConfirm = onRetry,
        onDismiss = onDismiss,
        destructive = false,
        dismissLabel = "Close",
    )
}

/** "3 questions, 41,200 tokens". No money: the price depends on the model and the tier. */
fun usageText(usage: CoachUsage): String {
    val questions = if (usage.questions == 1) "1 question" else "${usage.questions} questions"
    return "$questions, ${NumberFormat.getIntegerInstance().format(usage.tokens)} tokens"
}

@Composable
fun ApiKeyDialog(hasKey: Boolean, onSave: (String) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gemini API key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                Text(
                    "Create a key at aistudio.google.com. It is stored encrypted on this phone only." +
                        if (hasKey) " A key is saved; enter a new one to replace it." else "",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onSave(text); onDismiss() }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (hasKey) {
                    TextButton(onClick = { onRemove(); onDismiss() }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** Lists the Gemini models the key can use, on request, and picks one. */
@Composable
fun ModelPickerDialog(current: String, load: suspend () -> List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var models by remember { mutableStateOf<List<String>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<CoachError?>(null) }
    val scope = rememberCoroutineScope()
    fun check() {
        loading = true
        error = null
        scope.launchUi {
            try {
                models = load().sorted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: CoachError) {
                error = e
            } catch (e: Exception) {
                error = CoachError.Server(0, e.message ?: e.javaClass.simpleName)
            } finally {
                loading = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Model") },
        text = {
            Column {
                Text(
                    "The coach uses $current. Check your key to see every Gemini model it can use.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                val list = models
                val failure = error
                when {
                    loading -> CircularProgressIndicator(Modifier.padding(top = Dimens.m))
                    failure != null -> Text(
                        coachErrorText(failure),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = Dimens.m),
                    )
                    list != null && list.isEmpty() -> Text(
                        "No Gemini models found for this key.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = Dimens.m),
                    )
                    list != null -> LazyColumn(Modifier.heightIn(max = ModelListHeight).padding(top = Dimens.s)) {
                        items(list) { model ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable { onPick(model); onDismiss() },
                            ) {
                                RadioButton(selected = model == current, onClick = { onPick(model); onDismiss() })
                                Text(model, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = !loading, onClick = ::check) { Text("Check key") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
