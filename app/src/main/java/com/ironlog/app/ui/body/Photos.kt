package com.ironlog.app.ui.body

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.ProgressPhotoEntity
import com.ironlog.app.ui.appContainer
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.DatePickerDialogFor
import com.ironlog.app.ui.components.NoteField
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.exercises.formatDate
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Poses offered for progress photos. Matching poses make comparisons fair. */
val PhotoPoses = listOf("Front", "Side", "Back")

/** Photo frames are portrait 3:4, like a phone camera held upright. */
const val PhotoAspect = 3f / 4f

private val photoDate = DateTimeFormatter.ofPattern("d MMM yyyy")

fun formatPhotoDate(millis: Long): String = formatDate(millis, photoDate)

/**
 * A stored progress photo, decoded off the main thread at a size that fits [minSide] pixels.
 * Shows the empty surface while loading or when the file is missing.
 */
@Composable
fun PhotoImage(
    fileName: String,
    minSide: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null,
) {
    val store = appContainer().body.photos
    val bitmap by produceState<ImageBitmap?>(null, fileName, minSide) {
        value = withContext(Dispatchers.IO) { store.load(fileName, minSide)?.asImageBitmap() }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        bitmap?.let { Image(it, contentDescription, Modifier.matchParentSize(), contentScale = contentScale) }
    }
}

// ---- Detail ----

class PhotoDetailViewModel(private val c: AppContainer, id: Long) : ViewModel() {
    val photo: StateFlow<ProgressPhotoEntity?> =
        c.body.observePhoto(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun update(change: (ProgressPhotoEntity) -> ProgressPhotoEntity) {
        val p = photo.value ?: return
        viewModelScope.launch { c.body.updatePhoto(change(p)) }
    }

    suspend fun delete() {
        photo.value?.let { c.body.deletePhoto(it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoDetailScreen(photoId: Long, onBack: () -> Unit) {
    val vm = appViewModel { PhotoDetailViewModel(it, photoId) }
    val photo by vm.photo.collectAsStateWithLifecycle()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text(photo?.let { formatPhotoDate(it.takenAt) } ?: "") },
                actions = {
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete photo") }
                },
            )
        },
    ) { padding ->
        val p = photo ?: return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Dimens.xl),
        ) {
            ZoomablePhoto(p.fileName)
            val inset = Modifier.padding(horizontal = Dimens.screen)
            SectionHeader("Pose", inset)
            Row(inset, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                PhotoPoses.forEach { pose ->
                    FilterChip(
                        selected = p.pose == pose,
                        onClick = { vm.update { it.copy(pose = if (it.pose == pose) "" else pose) } },
                        label = { Text(pose) },
                    )
                }
            }
            ListItem(
                headlineContent = { Text("Date") },
                supportingContent = { Text(formatDate(p.takenAt)) },
                leadingContent = { Icon(Icons.Outlined.CalendarToday, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.padding(top = Dimens.s).clickable { pickDate = true },
            )
            SurfaceCard(inset) {
                NoteField(p.note, { text -> vm.update { it.copy(note = text) } }, "Add a note, like body weight or how you felt")
            }
        }
    }

    if (pickDate) {
        photo?.let { p -> DatePickerDialogFor(p.takenAt, onPick = { t -> vm.update { it.copy(takenAt = t) } }, onDismiss = { pickDate = false }) }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete photo?",
            text = "The photo is removed from this phone. This cannot be undone.",
            confirmLabel = "Delete",
            onConfirm = { scope.launchUi { vm.delete(); onBack() } },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** The photo fitted to the width; pinch to zoom, pan while zoomed. */
@Composable
private fun ZoomablePhoto(fileName: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        if (scale == 1f) {
            offsetX = 0f
            offsetY = 0f
        } else {
            offsetX += pan.x
            offsetY += pan.y
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(PhotoAspect)
            .clip(androidx.compose.ui.graphics.RectangleShape)
            .transformable(state),
    ) {
        PhotoImage(
            fileName = fileName,
            minSide = 2048,
            contentScale = ContentScale.Fit,
            contentDescription = "Progress photo",
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY),
        )
    }
}

// ---- Compare ----

class PhotoCompareViewModel(c: AppContainer, firstId: Long, secondId: Long) : ViewModel() {
    /** Older photo first. */
    val pair: StateFlow<Pair<ProgressPhotoEntity, ProgressPhotoEntity>?> =
        combine(c.body.observePhoto(firstId), c.body.observePhoto(secondId)) { a, b ->
            if (a == null || b == null) null else if (a.takenAt <= b.takenAt) a to b else b to a
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

private enum class CompareMode(val label: String) { SIDE_BY_SIDE("Side by side"), SLIDER("Slider") }

fun daysApart(a: Long, b: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
    ChronoUnit.DAYS.between(Instant.ofEpochMilli(a).atZone(zone).toLocalDate(), Instant.ofEpochMilli(b).atZone(zone).toLocalDate())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoCompareScreen(firstId: Long, secondId: Long, onBack: () -> Unit) {
    val vm = appViewModel { PhotoCompareViewModel(it, firstId, secondId) }
    val pair by vm.pair.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf(CompareMode.SIDE_BY_SIDE) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text("Compare") },
            )
        },
    ) { padding ->
        val (before, after) = pair ?: return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.screen)
                .padding(bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                CompareMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = mode == m,
                        onClick = { mode = m },
                        shape = SegmentedButtonDefaults.itemShape(i, CompareMode.entries.size),
                    ) { Text(m.label) }
                }
            }
            val days = daysApart(before.takenAt, after.takenAt)
            Text(
                when (days) {
                    0L -> "Same day"
                    1L -> "1 day apart"
                    else -> "$days days apart" + weeksSuffix(days)
                },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            when (mode) {
                CompareMode.SIDE_BY_SIDE -> Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    listOf("Before" to before, "After" to after).forEach { (label, photo) ->
                        Column(Modifier.weight(1f)) {
                            PhotoImage(
                                photo.fileName,
                                minSide = 1024,
                                contentDescription = "$label photo",
                                modifier = Modifier.fillMaxWidth().aspectRatio(PhotoAspect).clip(MaterialTheme.shapes.medium),
                            )
                            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = Dimens.s))
                            Text(
                                formatPhotoDate(photo.takenAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                CompareMode.SLIDER -> {
                    CompareSlider(before, after)
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "Before · ${formatPhotoDate(before.takenAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "After · ${formatPhotoDate(after.takenAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (before.note.isNotBlank() || after.note.isNotBlank()) {
                SurfaceCard {
                    if (before.note.isNotBlank()) Text("Before: ${before.note}", style = MaterialTheme.typography.bodyMedium)
                    if (after.note.isNotBlank()) Text("After: ${after.note}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

private fun weeksSuffix(days: Long): String = if (days >= 14) " (${days / 7} weeks)" else ""

/** "After" fills the frame; "Before" covers it up to the handle. Drag sideways to move it. */
@Composable
private fun CompareSlider(before: ProgressPhotoEntity, after: ProgressPhotoEntity) {
    var fraction by remember { mutableFloatStateOf(0.5f) }
    val line = MaterialTheme.colorScheme.onPrimary
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .aspectRatio(PhotoAspect)
            .clip(MaterialTheme.shapes.medium),
    ) {
        val width = maxWidth
        val widthPx = with(LocalDensity.current) { width.toPx() }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(widthPx) {
                    detectHorizontalDragGestures { change, drag ->
                        change.consume()
                        fraction = (fraction + drag / widthPx).coerceIn(0f, 1f)
                    }
                },
        ) {
            PhotoImage(after.fileName, minSide = 1536, contentDescription = "After photo", modifier = Modifier.fillMaxSize())
            PhotoImage(
                before.fileName,
                minSide = 1536,
                contentDescription = "Before photo",
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent { clipRect(right = size.width * fraction) { this@drawWithContent.drawContent() } },
            )
            val handleX = width * fraction
            Box(
                Modifier
                    .offset(x = handleX - 1.dp)
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(line),
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = handleX - HandleSize / 2)
                    .size(HandleSize)
                    .border(2.dp, line, CircleShape),
            ) {
                Icon(
                    Icons.Outlined.UnfoldMore,
                    contentDescription = "Drag to compare",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(Dimens.s).graphicsLayer(rotationZ = 90f),
                )
            }
            CornerLabel("Before", Modifier.align(Alignment.TopStart))
            CornerLabel("After", Modifier.align(Alignment.TopEnd))
        }
    }
}

private val HandleSize = 40.dp

@Composable
private fun CornerLabel(text: String, modifier: Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.padding(Dimens.s),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = Dimens.s, vertical = Dimens.xs))
    }
}
