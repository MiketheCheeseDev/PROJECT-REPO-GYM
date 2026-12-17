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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.coach.CoachError
import com.ironlog.app.data.db.CoachMessageEntity
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

    fun send(question: String) = request { c.coach.ask(question) }
    fun retry() = request { c.coach.retry() }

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

    var input by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var pendingConsent by remember { mutableStateOf<String?>(null) }
    var showSent by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var editKey by remember { mutableStateOf(false) }
    var pickModel by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    fun submit(question: String) {
        val q = question.trim()
        if (q.isEmpty() || sending) return
        if (!settings.coachConsent) {
            pendingConsent = q
            return
        }
        input = ""
        vm.send(q)
    }

    val list = messages.orEmpty()
    val intro = list.isEmpty() && hasKey == true
    val retryCard = unanswered && !sending && error == null && hasKey == true
    val itemCount = list.size + listOf(intro, sending, error != null, retryCard, hasKey == false).count { it }
    LaunchedEffect(itemCount) {
        if (itemCount > 0) listState.animateScrollToItem(itemCount - 1)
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
                items(list, key = { it.id }) { message ->
                    if (message.role == CoachMessageEntity.USER) {
                        Bubble(fromUser = true) { Text(message.text, style = MaterialTheme.typography.bodyMedium) }
                    } else {
                        Bubble(fromUser = false) { CoachText(message.text) }
                    }
                }
                if (sending) {
                    item {
                        Bubble(fromUser = false) {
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

    pendingConsent?.let { question ->
        ConfirmDialog(
            title = "Send to Google?",
            text = COACH_DISCLOSURE,
            confirmLabel = "Send",
            onConfirm = {
                pendingConsent = null
                vm.consent()
                input = ""
                vm.send(question)
            },
            onDismiss = { pendingConsent = null },
            destructive = false,
        )
    }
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
    if (pickModel) {
        ModelPickerDialog(current = settings.coachModel, load = keys::listModels, onPick = keys::setModel, onDismiss = { pickModel = false })
    }
}

@Composable
private fun Bubble(fromUser: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start) {
        Column(Modifier.fillMaxWidth(BubbleWidth), horizontalAlignment = if (fromUser) Alignment.End else Alignment.Start) {
            Surface(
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
        Text("No answer yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        "Gemini API. Progress photos are never sent.",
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
