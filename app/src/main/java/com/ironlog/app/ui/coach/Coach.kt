package com.ironlog.app.ui.coach

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.coach.CoachError
import com.ironlog.app.data.db.CoachMessageEntity
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.PlannedRoutine
import com.ironlog.app.domain.decodeRoutines
import com.ironlog.app.domain.routineLine
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.components.TextInputDialog
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A line of a coach answer: plain text or a list item. */
sealed interface CoachLine {
    data class Text(val text: String) : CoachLine
    data class Bullet(val text: String) : CoachLine
}

private val BulletMarks = listOf("- ", "* ", "• ")

/**
 * Splits an answer into lines for display. The model is asked for plain text with "- " lists; stray
 * markdown (bold markers, heading marks) is removed rather than shown, and blank lines are dropped.
 */
fun coachLines(text: String): List<CoachLine> = text.lines().mapNotNull { raw ->
    val line = raw.replace("**", "").replace("__", "").trim()
    when {
        line.isEmpty() -> null
        line.startsWith("#") -> line.trimStart('#').trim().takeIf { it.isNotEmpty() }?.let { CoachLine.Text(it) }
        else -> BulletMarks.firstOrNull { line.startsWith(it) }
            ?.let { CoachLine.Bullet(line.removePrefix(it).trim()) }
            ?: CoachLine.Text(line)
    }
}

fun coachErrorText(e: CoachError): String = when (e) {
    CoachError.Offline -> "No connection. Check your internet and try again."
    CoachError.Timeout -> "The answer took too long. Try again."
    CoachError.KeyNotSaved -> "This phone couldn't store the key securely. Try again."
    CoachError.InvalidKey -> "Google rejected the API key. Check it and try again."
    CoachError.MissingKey -> "Add your Gemini API key first."
    CoachError.RateLimited -> "Rate limit reached. Wait a minute and try again."
    CoachError.EmptyAnswer -> "No answer came back. Try again."
    is CoachError.Blocked -> "Google blocked this answer. Try asking differently."
    is CoachError.UnknownModel -> "The model \"${e.model}\" isn't available for your key. Pick another one."
    is CoachError.Server -> if (e.code > 0) "Gemini returned an error (${e.code}). ${e.detail}".trim() else "Something went wrong. ${e.detail}".trim()
}

private val Suggestions = listOf(
    "How much progress did I make?",
    "Review my last week",
    "What should I train next?",
    "Which lift is stuck?",
)

private const val BubbleWidth = 0.85f

private const val BuildChip = "Build me a routine"
private const val BuildPlaceholder = "4 days, upper/lower, 60 minutes, dumbbells only"

/** Something typed that waits for the one-time consent: a question, or a routine request. */
private data class Pending(val text: String, val routine: Boolean)

class CoachViewModel(private val c: AppContainer) : ViewModel() {
    /** Null until loaded. */
    val messages: StateFlow<List<CoachMessageEntity>?> =
        c.coach.observeMessages().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()
    private val _error = MutableStateFlow<CoachError?>(null)
    val error: StateFlow<CoachError?> = _error.asStateFlow()

    /**
     * The conversation ended with a question when the screen opened: its request was cancelled by
     * leaving the screen or by the app closing, so it needs a Retry.
     */
    private val _unanswered = MutableStateFlow(false)
    val unanswered: StateFlow<Boolean> = _unanswered.asStateFlow()

    init {
        viewModelScope.launch {
            val first = c.coach.observeMessages().first()
            if (!_sending.value) _unanswered.value = first.lastOrNull()?.role == CoachMessageEntity.USER
        }
    }

    /** Ids of the routines that exist now, so a card whose routine was deleted can save it again. */
    val routineIds: StateFlow<Set<Long>> =
        c.routines.observeAll().map { list -> list.map { it.routine.id }.toSet() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Exercise type by lower-case name, for the lines of a routine card. */
    val exerciseTypes: StateFlow<Map<String, ExerciseType>> =
        c.exercises.observeAll().map { list -> list.associate { it.name.lowercase() to it.type } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun send(question: String) = request { c.coach.ask(question) }
    fun build(request: String) = request { c.coach.buildRoutines(request) }
    fun retry() = request { c.coach.retry() }

    /** Saves a routine from an answer. False when none of its exercises is in the library now. */
    suspend fun saveRoutine(messageId: Long, index: Int): Boolean = c.coach.saveRoutine(messageId, index) != null

    private fun request(block: suspend () -> Unit) {
        if (_sending.value) return
        _sending.value = true
        _error.value = null
        _unanswered.value = false
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: CoachError) {
                _error.value = e
            } catch (e: Exception) {
                _error.value = CoachError.Server(0, e.message.orEmpty())
            } finally {
                _sending.value = false
            }
        }
    }

    fun consent() {
        viewModelScope.launch { c.settings.setCoachConsent(true) }
    }

    fun clear() {
        viewModelScope.launch {
            c.coach.clear()
            _error.value = null
            _unanswered.value = false
        }
    }

    suspend fun summary(): String = c.coach.summary()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachScreen(onBack: () -> Unit) {
    val vm = appViewModel { CoachViewModel(it) }
    val keys = appViewModel { CoachSettingsViewModel(it) }
    val messages by vm.messages.collectAsStateWithLifecycle()
    val sending by vm.sending.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val unanswered by vm.unanswered.collectAsStateWithLifecycle()
    val hasKey by keys.hasKey.collectAsStateWithLifecycle()
    val settings = LocalSettings.current

    val routineIds by vm.routineIds.collectAsStateWithLifecycle()
    val exerciseTypes by vm.exerciseTypes.collectAsStateWithLifecycle()
    val keyError by keys.keyError.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var input by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var showBuild by remember { mutableStateOf(false) }
    var pendingConsent by remember { mutableStateOf<Pending?>(null) }
    var showSent by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var editKey by remember { mutableStateOf(false) }
    var pickModel by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    fun submit(question: String) {
        val q = question.trim()
        if (q.isEmpty() || sending) return
        if (!settings.coachConsent) {
            pendingConsent = Pending(q, routine = false)
            return
        }
        input = ""
        vm.send(q)
    }

    fun submitBuild(request: String) {
        if (sending) return
        if (!settings.coachConsent) {
            pendingConsent = Pending(request, routine = true)
            return
        }
        vm.build(request)
    }

    fun saveRoutine(messageId: Long, index: Int) {
        scope.launch {
            if (!vm.saveRoutine(messageId, index)) snackbar.showSnackbar("None of its exercises are in your library now.")
        }
    }

    val list = messages.orEmpty()
    val intro = list.isEmpty() && hasKey == true
    val retryCard = unanswered && !sending && error == null && hasKey == true
    val routinesById = list.associate { it.id to decodeRoutines(it.routines) }
    val itemCount = list.size + routinesById.values.sumOf { it.size } +
        listOf(intro, sending, error != null, retryCard, hasKey == false).count { it }
    // A new answer opens at the start of its text, with its routine cards below it. Status items
    // at the end (thinking, an error, retry, no key) are what to see, so they win.
    val trailing = listOf(sending, error != null, retryCard, hasKey == false).any { it }
    val lastMessageItem = list.dropLast(1).sumOf { 1 + routinesById[it.id].orEmpty().size }
    LaunchedEffect(itemCount) {
        if (itemCount > 0) listState.animateScrollToItem(if (list.isEmpty() || trailing) itemCount - 1 else lastMessageItem)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text("Coach") },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Coach options") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Build a routine") },
                                enabled = hasKey == true && !sending,
                                onClick = { menu = false; showBuild = true },
                            )
                            DropdownMenuItem(text = { Text("What gets sent") }, onClick = { menu = false; showSent = true })
                            DropdownMenuItem(
                                text = { Text("Start over") },
                                enabled = list.isNotEmpty(),
                                onClick = { menu = false; confirmClear = true },
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = Dimens.screen, vertical = Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                if (intro) {
                    item {
                        Text(
                            "Ask anything about your training. The coach sees a summary of your workouts, records, " +
                                "measurements and goals, mostly from the last 12 weeks.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                list.forEach { message ->
                    item(key = message.id) {
                        if (message.role == CoachMessageEntity.USER) {
                            Bubble(fromUser = true, text = message.text) { Text(message.text, style = MaterialTheme.typography.bodyMedium) }
                        } else {
                            Bubble(fromUser = false, text = message.text) { CoachText(message.text) }
                        }
                    }
                    routinesById[message.id].orEmpty().forEachIndexed { index, routine ->
                        item(key = "${message.id}:$index") {
                            RoutineProposalCard(
                                routine = routine,
                                types = exerciseTypes,
                                unit = settings.unit,
                                saved = routine.savedAs != null && routine.savedAs in routineIds,
                                onSave = { saveRoutine(message.id, index) },
                            )
                        }
                    }
                }
                if (sending) {
                    item {
                        Bubble(fromUser = false, text = "Thinking...") {
                            Text("Thinking...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                error?.let { e ->
                    item {
                        ErrorCard(e, onRetry = vm::retry, onKey = { editKey = true }, onModel = { pickModel = true })
                    }
                }
                if (retryCard) {
                    item { UnansweredCard(onRetry = vm::retry) }
                }
                if (hasKey == false) {
                    item { SetupCard(onAddKey = { editKey = true }) }
                }
            }
            if (hasKey == true) {
                if (input.isBlank() && !sending) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.screen),
                    ) {
                        SuggestionChip(onClick = { showBuild = true }, label = { Text(BuildChip) })
                        Suggestions.forEach { s -> SuggestionChip(onClick = { submit(s) }, label = { Text(s) }) }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = Dimens.screen, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.s),
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Ask about your training") },
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(enabled = input.isNotBlank() && !sending, onClick = { submit(input) }) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send question")
                    }
                }
            }
        }
    }

    pendingConsent?.let { pending ->
        ConfirmDialog(
            title = "Send to Google?",
            text = COACH_DISCLOSURE,
            confirmLabel = "Send",
            onConfirm = {
                pendingConsent = null
                vm.consent()
                if (pending.routine) {
                    vm.build(pending.text)
                } else {
                    input = ""
                    vm.send(pending.text)
                }
            },
            onDismiss = { pendingConsent = null },
            destructive = false,
        )
    }
    if (showBuild) BuildRoutineDialog(onBuild = ::submitBuild, onDismiss = { showBuild = false })
    if (showSent) SentDialog(load = vm::summary, onDismiss = { showSent = false })
    if (confirmClear) {
        ConfirmDialog(
            title = "Start over?",
            text = "This deletes the conversation on this phone.",
            confirmLabel = "Delete",
            onConfirm = { confirmClear = false; vm.clear() },
            onDismiss = { confirmClear = false },
        )
    }
    if (editKey) {
        ApiKeyDialog(hasKey = hasKey == true, onSave = keys::saveKey, onRemove = keys::removeKey, onDismiss = { editKey = false })
    }
    keyError?.let { KeyNotSavedDialog(it, onRetry = { editKey = true }, onDismiss = keys::clearKeyError) }
    if (pickModel) {
        ModelPickerDialog(current = settings.coachModel, load = keys::listModels, onPick = keys::setModel, onDismiss = { pickModel = false })
    }
}

/** A chat bubble. TalkBack reads it as one item that starts with who wrote it ("You: ...", "Coach: ..."). */
@Composable
private fun Bubble(fromUser: Boolean, text: String, content: @Composable ColumnScope.() -> Unit) {
    val description = (if (fromUser) "You: " else "Coach: ") + text
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start) {
        Column(Modifier.fillMaxWidth(BubbleWidth), horizontalAlignment = if (fromUser) Alignment.End else Alignment.Start) {
            Surface(
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
                shape = MaterialTheme.shapes.large,
                color = if (fromUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                contentColor = if (fromUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    modifier = Modifier.padding(horizontal = Dimens.m, vertical = Dimens.s),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun CoachText(text: String) {
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            coachLines(text).forEach { line ->
                when (line) {
                    is CoachLine.Text -> Text(line.text, style = MaterialTheme.typography.bodyMedium)
                    is CoachLine.Bullet -> Row(Modifier.padding(start = Dimens.xs)) {
                        Text("•", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = Dimens.s))
                        Text(line.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** "What should it be?": a wish for a routine, sent with [onBuild]. Build waits for a word. */
@Composable
fun BuildRoutineDialog(onBuild: (String) -> Unit, onDismiss: () -> Unit) {
    TextInputDialog(
        title = "What should it be?",
        initial = "",
        confirmLabel = "Build",
        placeholder = BuildPlaceholder,
        onConfirm = onBuild,
        onDismiss = onDismiss,
    )
}

/** A routine the coach built: its name, notes, one line per exercise and "Save routine". */
@Composable
private fun RoutineProposalCard(
    routine: PlannedRoutine,
    types: Map<String, ExerciseType>,
    unit: WeightUnit,
    saved: Boolean,
    onSave: () -> Unit,
) {
    val supersets = routine.exercises.any { it.superset != null }
    SurfaceCard {
        Text(routine.name, style = MaterialTheme.typography.titleMedium)
        if (routine.notes.isNotBlank()) {
            Text(routine.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Dimens.s))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            routine.exercises.forEach { e ->
                Row {
                    if (supersets) {
                        Text(
                            e.superset.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(Dimens.l).semantics { contentDescription = e.superset?.let { "Superset $it" }.orEmpty() },
                        )
                    }
                    Text(
                        routineLine(e, types[e.exercise.lowercase()] ?: ExerciseType.WEIGHT_REPS, unit),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        TextButton(onClick = onSave, enabled = !saved, modifier = Modifier.align(Alignment.End)) {
            if (saved) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Spacer(Modifier.width(Dimens.s))
            }
            Text(if (saved) "Saved" else "Save routine")
        }
    }
}

@Composable
private fun ErrorCard(error: CoachError, onRetry: () -> Unit, onKey: () -> Unit, onModel: () -> Unit) {
    SurfaceCard {
        Text(coachErrorText(error), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        Row(Modifier.align(Alignment.End)) {
            when (error) {
                CoachError.MissingKey -> TextButton(onClick = onKey) { Text("Add key") }
                CoachError.InvalidKey -> TextButton(onClick = onKey) { Text("Change key") }
                is CoachError.UnknownModel -> TextButton(onClick = onModel) { Text("Pick a model") }
                else -> Unit
            }
            if (error != CoachError.MissingKey) TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}

@Composable
private fun UnansweredCard(onRetry: () -> Unit) {
    SurfaceCard {
        Text(
            "No answer yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = onRetry, modifier = Modifier.align(Alignment.End)) { Text("Retry") }
    }
}

@Composable
private fun SetupCard(onAddKey: () -> Unit) {
    SurfaceCard {
        Text("Ask about your training", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(Dimens.s))
        Text(
            "The coach answers questions about your workouts using Google's Gemini. It needs your own Gemini API key, " +
                "which you can create for free in Google AI Studio.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Dimens.s))
        Text(COACH_DISCLOSURE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Dimens.l))
        Button(onClick = onAddKey) { Text("Add API key") }
    }
}

@Composable
private fun SentDialog(load: suspend () -> String, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { text = load() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What gets sent") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Each question sends the coach's instructions, this summary and your last 20 messages to Google's " +
                        "Gemini API. Building a routine also sends the names of the exercises in your library. " +
                        "Progress photos are never sent.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(Dimens.m))
                SelectionContainer {
                    Text(text ?: "Loading...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
