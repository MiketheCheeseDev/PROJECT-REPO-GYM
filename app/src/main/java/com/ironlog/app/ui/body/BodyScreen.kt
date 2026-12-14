package com.ironlog.app.ui.body

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.db.ProgressPhotoEntity
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.components.Sparkline
import com.ironlog.app.ui.components.SurfaceCard
import com.ironlog.app.ui.exercises.formatDate
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.theme.Dimens
import com.ironlog.app.ui.theme.Motion
import java.io.File
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MeasurementSummary(val type: MeasurementTypeEntity, val values: List<MeasurementEntity>)

class BodyViewModel(private val c: AppContainer) : ViewModel() {
    val measurements: StateFlow<List<MeasurementSummary>?> =
        combine(c.body.observeTypes(), c.body.observeMeasurements()) { types, values ->
            val byType = values.groupBy { it.typeId }
            types.map { MeasurementSummary(it, byType[it.id].orEmpty()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val photos: StateFlow<List<ProgressPhotoEntity>?> =
        c.body.observePhotos().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun move(id: Long, delta: Int) = viewModelScope.launch { c.body.moveType(id, delta) }

    fun newCaptureTarget(): Pair<File, Uri> = c.body.photos.newCaptureTarget()

    /** Stores a photo; null when the file could not be read as an image. */
    suspend fun addPhoto(open: () -> java.io.InputStream?): Long? =
        runCatching { c.body.addPhoto(open) }.getOrNull()
}

private enum class BodySection(val label: String) { MEASUREMENTS("Measurements"), PHOTOS("Photos") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyScreen(
    onOpenMeasurement: (Long) -> Unit,
    onLogMeasurements: () -> Unit,
    onAddMeasurementTypes: () -> Unit,
    onOpenPhoto: (Long) -> Unit,
    onCompare: (Long, Long) -> Unit,
) {
    val vm = appViewModel { BodyViewModel(it) }
    val measurements by vm.measurements.collectAsStateWithLifecycle()
    val photos by vm.photos.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableStateOf(BodySection.MEASUREMENTS) }
    var reorder by rememberSaveable { mutableStateOf(false) }
    var comparing by rememberSaveable { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Long>() }
    var addMenu by remember { mutableStateOf(false) }
    // A path, not the File, so it survives the activity being recreated while the camera is open.
    var capturePath by rememberSaveable { mutableStateOf<String?>(null) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = capturePath ?: return@rememberLauncherForActivityResult
        capturePath = null
        val file = File(path)
        scope.launchUi {
            val id = if (ok && file.length() > 0) vm.addPhoto { file.inputStream() } else null
            file.delete()
            when {
                id != null -> onOpenPhoto(id)
                ok -> snackbar.showSnackbar("The photo could not be saved")
            }
        }
    }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MaxPick)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launchUi {
            val added = uris.count { uri -> vm.addPhoto { context.contentResolver.openInputStream(uri) } != null }
            val failed = uris.size - added
            val message = buildString {
                append(if (added == 1) "1 photo added" else "$added photos added")
                if (failed > 0) append(", $failed could not be read")
            }
            snackbar.showSnackbar(message)
        }
    }

    fun startCapture() {
        val (file, uri) = vm.newCaptureTarget()
        capturePath = file.path
        try {
            takePicture.launch(uri)
        } catch (_: ActivityNotFoundException) {
            capturePath = null
            file.delete()
            scope.launch { snackbar.showSnackbar("No camera app found") }
        }
    }

    fun endCompare() {
        comparing = false
        selected.clear()
    }

    Scaffold(
        topBar = {
            if (comparing) {
                TopAppBar(
                    navigationIcon = { IconButton(onClick = ::endCompare) { Icon(Icons.Filled.Close, contentDescription = "Cancel") } },
                    title = { Text(if (selected.size < 2) "Pick ${2 - selected.size} more" else "2 photos picked") },
                    actions = {
                        TextButton(
                            enabled = selected.size == 2,
                            onClick = {
                                val (a, b) = selected.toList()
                                endCompare()
                                onCompare(a, b)
                            },
                        ) { Text("Compare") }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text("Body") },
                    actions = {
                        if (tab == BodySection.PHOTOS && (photos?.size ?: 0) >= 2) {
                            IconButton(onClick = { comparing = true }) { Icon(Icons.Outlined.Compare, contentDescription = "Compare photos") }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            val fab = when {
                comparing -> null
                tab == BodySection.MEASUREMENTS && !measurements.isNullOrEmpty() && !reorder -> BodySection.MEASUREMENTS
                tab == BodySection.PHOTOS -> BodySection.PHOTOS
                else -> null
            }
            // The button swaps with a scale when the tab changes, instead of jumping.
            AnimatedContent(
                targetState = fab,
                transitionSpec = {
                    (scaleIn(tween(Motion.SHORT), initialScale = 0.6f) + fadeIn(tween(Motion.SHORT))) togetherWith
                        (scaleOut(tween(Motion.SHORT), targetScale = 0.6f) + fadeOut(tween(Motion.SHORT)))
                },
                label = "bodyFab",
            ) { which ->
                when (which) {
                    null -> Unit
                    BodySection.MEASUREMENTS ->
                        FloatingActionButton(onClick = onLogMeasurements) { Icon(Icons.Filled.Add, contentDescription = "Log measurements") }
                    BodySection.PHOTOS -> Box {
                        FloatingActionButton(onClick = { addMenu = true }) { Icon(Icons.Outlined.AddAPhoto, contentDescription = "Add photo") }
                        DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Take photo") },
                                leadingIcon = { Icon(Icons.Outlined.CameraAlt, contentDescription = null) },
                                onClick = { addMenu = false; startCapture() },
                            )
                            DropdownMenuItem(
                                text = { Text("Choose from gallery") },
                                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                                onClick = {
                                    addMenu = false
                                    pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            )
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!comparing) {
                PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                    BodySection.entries.forEach { t ->
                        Tab(
                            selected = tab == t,
                            onClick = { tab = t; reorder = false },
                            text = { Text(t.label) },
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            when (tab) {
                BodySection.MEASUREMENTS -> MeasurementsTab(
                    list = measurements ?: return@Column,
                    reorder = reorder,
                    onReorder = { reorder = it },
                    onOpen = onOpenMeasurement,
                    onMove = vm::move,
                    onAddTypes = onAddMeasurementTypes,
                )
                BodySection.PHOTOS -> PhotosTab(
                    photos = photos ?: return@Column,
                    comparing = comparing,
                    selected = selected,
                    onOpen = onOpenPhoto,
                    onStartCompare = { id -> comparing = true; selected.clear(); selected.add(id) },
                    onToggle = { id ->
                        when {
                            id in selected -> selected.remove(id)
                            selected.size < 2 -> selected.add(id)
                            else -> { selected.removeAt(0); selected.add(id) }
                        }
                    },
                    onTakePhoto = ::startCapture,
                )
            }
        }
    }
}

private const val MaxPick = 20

// ---- Measurements ----

@Composable
private fun MeasurementsTab(
    list: List<MeasurementSummary>,
    reorder: Boolean,
    onReorder: (Boolean) -> Unit,
    onOpen: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
    onAddTypes: () -> Unit,
) {
    if (list.isEmpty()) {
        EmptyState(
            icon = Icons.Outlined.Straighten,
            title = "Track any measurement",
            text = "Arms, waist, body weight or anything else you want to follow. You choose the names and units.",
            action = { Button(onClick = onAddTypes) { Text("Add measurements") } },
        )
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.fabClearance),
        verticalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        item {
            SectionHeader("Your measurements") {
                if (list.size > 1) TextButton(onClick = { onReorder(!reorder) }) { Text(if (reorder) "Done" else "Reorder") }
            }
        }
        itemsIndexed(list, key = { _, it -> it.type.id }) { index, summary ->
            MeasurementCard(
                modifier = Modifier.animateItem(),
                summary = summary,
                reorder = reorder,
                canMoveUp = index > 0,
                canMoveDown = index < list.lastIndex,
                onOpen = { onOpen(summary.type.id) },
                onMove = { onMove(summary.type.id, it) },
            )
        }
        if (!reorder) {
            item {
                OutlinedButton(onClick = onAddTypes, modifier = Modifier.fillMaxWidth().padding(top = Dimens.s)) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = Dimens.s))
                    Text("Add measurements")
                }
            }
        }
    }
}

@Composable
private fun MeasurementCard(
    summary: MeasurementSummary,
    reorder: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpen: () -> Unit,
    onMove: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (type, values) = summary
    val last = values.lastOrNull()
    SurfaceCard(modifier = modifier, onClick = if (reorder) null else onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(type.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    last?.let { formatMeasurement(it.value, type.unit) } ?: "No values yet",
                    style = if (last != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyMedium,
                    color = if (last != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (last != null) {
                    val first = values.first()
                    Text(
                        if (values.size >= 2) "${formatChange(last.value - first.value, type.unit)} since ${formatShortDay(first.takenAt)}"
                        else "Logged ${formatShortDay(last.takenAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (reorder) {
                IconButton(enabled = canMoveUp, onClick = { onMove(-1) }) { Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up") }
                IconButton(enabled = canMoveDown, onClick = { onMove(1) }) { Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down") }
            } else if (values.size >= 2) {
                Sparkline(values.takeLast(SparkPoints).map { it.value }, Modifier.width(SparkWidth).height(SparkHeight))
            }
        }
    }
}

private const val SparkPoints = 12
private val SparkWidth = 96.dp
private val SparkHeight = 40.dp

// ---- Photos ----

// Grouped by year, not month: photos are usually weeks apart, and each thumbnail shows its day.
private val yearFormat = DateTimeFormatter.ofPattern("yyyy")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotosTab(
    photos: List<ProgressPhotoEntity>,
    comparing: Boolean,
    selected: List<Long>,
    onOpen: (Long) -> Unit,
    onStartCompare: (Long) -> Unit,
    onToggle: (Long) -> Unit,
    onTakePhoto: () -> Unit,
) {
    var pose by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = photos.filter { pose == null || it.pose == pose }
    val years = shown.groupBy { formatDate(it.takenAt, yearFormat) }

    if (photos.isEmpty()) {
        Column {
            PrivacyNote()
            EmptyState(
                icon = Icons.Outlined.AddAPhoto,
                title = "See your progress",
                text = "Take photos in the same spot and light every few weeks, then compare any two side by side.",
                action = { Button(onClick = onTakePhoto) { Text("Take first photo") } },
            )
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(GridColumns),
        contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.fabClearance),
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { PrivacyNote(inset = false) }
        if (photos.any { it.pose.isNotEmpty() }) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    item { FilterChip(selected = pose == null, onClick = { pose = null }, label = { Text("All") }) }
                    items(PhotoPoses) { p ->
                        FilterChip(selected = pose == p, onClick = { pose = if (pose == p) null else p }, label = { Text(p) })
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "No ${pose?.lowercase()} photos yet. Set the pose when you open a photo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.xl),
                )
            }
        }
        years.forEach { (year, list) ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "y-$year") { SectionHeader(year) }
            items(list, key = { it.id }) { photo ->
                val order = selected.indexOf(photo.id)
                Box(
                    Modifier
                        .animateItem()
                        .aspectRatio(PhotoAspect)
                        .clip(MaterialTheme.shapes.small)
                        .combinedClickable(
                            onClick = { if (comparing) onToggle(photo.id) else onOpen(photo.id) },
                            onLongClick = { if (!comparing) onStartCompare(photo.id) },
                            onClickLabel = if (comparing) "Pick for comparison" else "Open photo",
                            onLongClickLabel = "Compare",
                        ),
                ) {
                    PhotoImage(photo.fileName, ThumbSide, Modifier.fillMaxSize(), contentDescription = formatPhotoDate(photo.takenAt))
                    if (order >= 0) {
                        Box(Modifier.fillMaxSize().border(SelectedBorder, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small))
                    }
                    if (comparing) {
                        Surface(
                            shape = CircleShape,
                            color = if (order >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            contentColor = if (order >= 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.align(Alignment.TopEnd).padding(Dimens.xs).size(BadgeSize),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (order >= 0) Text("${order + 1}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    } else {
                        Text(
                            formatShortDay(photo.takenAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(Dimens.xs)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), MaterialTheme.shapes.extraSmall)
                                .padding(horizontal = Dimens.xs),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyNote(inset: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        modifier = Modifier.fillMaxWidth().padding(horizontal = if (inset) Dimens.screen else 0.dp, vertical = Dimens.m),
    ) {
        Icon(
            Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimens.iconSmall),
        )
        Text(
            "Stored only on this phone. Never uploaded, not in Google backups.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val GridColumns = 3
/** Decode size for grid thumbnails: about a third of a phone screen at 3x density. */
private const val ThumbSide = 360
private val SelectedBorder = 3.dp
private val BadgeSize = 24.dp
