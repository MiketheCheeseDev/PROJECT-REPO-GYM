package com.ironlog.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.repo.WorkoutRepository
import com.ironlog.app.domain.formatClock
import com.ironlog.app.ui.body.AddMeasurementTypesScreen
import com.ironlog.app.ui.body.BodyScreen
import com.ironlog.app.ui.body.LogMeasurementsScreen
import com.ironlog.app.ui.body.MeasurementDetailScreen
import com.ironlog.app.ui.body.PhotoCompareScreen
import com.ironlog.app.ui.body.PhotoDetailScreen
import com.ironlog.app.ui.coach.CoachScreen
import com.ironlog.app.ui.exercises.ExerciseDetailScreen
import com.ironlog.app.ui.exercises.ExerciseEditorScreen
import com.ironlog.app.ui.exercises.ExerciseLibraryScreen
import com.ironlog.app.ui.exercises.ExercisePickerScreen
import com.ironlog.app.ui.goals.GoalEditorScreen
import com.ironlog.app.ui.goals.GoalsScreen
import com.ironlog.app.ui.goals.RanksScreen
import com.ironlog.app.ui.history.HistoryScreen
import com.ironlog.app.ui.history.WorkoutDetailScreen
import com.ironlog.app.ui.profile.ProfileScreen
import com.ironlog.app.ui.profile.SettingsScreen
import com.ironlog.app.ui.routine.RoutineEditorScreen
import com.ironlog.app.ui.stats.CalendarScreen
import com.ironlog.app.ui.stats.StatisticsScreen
import com.ironlog.app.ui.theme.Dimens
import com.ironlog.app.ui.theme.Motion
import com.ironlog.app.ui.workout.ActiveWorkoutScreen
import com.ironlog.app.ui.workout.WorkoutHomeScreen
import com.ironlog.app.widget.LaunchRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable

// ---- Routes ----

@Serializable object WorkoutTab
@Serializable object HistoryTab
@Serializable object ExercisesTab
@Serializable object BodyTab
@Serializable object ProfileTab

@Serializable data class ActiveWorkoutRoute(val workoutId: Long)
@Serializable data class WorkoutDetailRoute(val workoutId: Long, val justFinished: Boolean = false)
@Serializable data class RoutineEditorRoute(val routineId: Long = -1)
@Serializable data class ExercisePickerRoute(val single: Boolean = false, val title: String = "Add exercises")
@Serializable data class ExerciseDetailRoute(val exerciseId: Long)
@Serializable data class ExerciseEditorRoute(val exerciseId: Long = -1)
@Serializable object SettingsRoute
@Serializable data class MeasurementDetailRoute(val typeId: Long)
@Serializable object LogMeasurementsRoute
@Serializable object AddMeasurementTypesRoute
@Serializable data class PhotoDetailRoute(val photoId: Long)
@Serializable data class PhotoCompareRoute(val firstId: Long, val secondId: Long)
@Serializable object StatisticsRoute
@Serializable object CalendarRoute
@Serializable object CoachRoute
@Serializable object GoalsRoute
@Serializable object RanksRoute
@Serializable data class GoalEditorRoute(val goalId: Long = -1)

/** Key under which the exercise picker hands back the chosen ids (LongArray). */
const val PICKED_EXERCISES = "picked_exercises"

/** Key under which the exercise editor hands back a newly created exercise id (Long). */
const val CREATED_EXERCISE = "created_exercise"

private data class Tab(val route: Any, val label: String, val icon: ImageVector, val selectedIcon: ImageVector = icon)

private val tabs = listOf(
    Tab(WorkoutTab, "Workout", Icons.Outlined.FitnessCenter, Icons.Filled.FitnessCenter),
    Tab(HistoryTab, "History", Icons.Outlined.History),
    Tab(ExercisesTab, "Exercises", Icons.AutoMirrored.Outlined.List),
    Tab(BodyTab, "Body", Icons.Outlined.Accessibility, Icons.Filled.Accessibility),
    Tab(ProfileTab, "Profile", Icons.Outlined.Person),
)

class MainViewModel(private val workouts: WorkoutRepository) : ViewModel() {
    val active: StateFlow<WorkoutEntity?> =
        workouts.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun workoutFor(request: LaunchRequest): Long? = workouts.workoutFor(request)
}

private fun NavBackStackEntry?.isTab(): Boolean {
    val dest = this?.destination ?: return false
    return dest.hasRoute(WorkoutTab::class) || dest.hasRoute(HistoryTab::class) ||
        dest.hasRoute(ExercisesTab::class) || dest.hasRoute(BodyTab::class) || dest.hasRoute(ProfileTab::class)
}

fun NavHostController.openWorkout(id: Long) = navigate(ActiveWorkoutRoute(id)) { launchSingleTop = true }

/** Hands a result to the previous screen and closes this one. */
fun NavHostController.popWithResult(key: String, value: Any) {
    previousBackStackEntry?.savedStateHandle?.set(key, value)
    popBackStack()
}

@Composable
fun IronlogNavHost(
    navController: NavHostController = rememberNavController(),
    launch: LaunchRequest? = null,
    onLaunchHandled: () -> Unit = {},
) {
    val main = appViewModel { MainViewModel(it.workouts) }
    val active by main.active.collectAsStateWithLifecycle()
    // A widget tap: show the running workout, the one it starts, a finished one, statistics or a measurement.
    LaunchedEffect(launch) {
        val request = launch ?: return@LaunchedEffect
        // Clearing the request changes this effect's key, so it comes after the work.
        when (request) {
            is LaunchRequest.OpenWorkout -> navController.navigate(WorkoutDetailRoute(request.id)) { launchSingleTop = true }
            LaunchRequest.OpenStatistics -> navController.navigate(StatisticsRoute) { launchSingleTop = true }
            is LaunchRequest.OpenMeasurement -> navController.navigate(MeasurementDetailRoute(request.typeId)) { launchSingleTop = true }
            else -> main.workoutFor(request)?.let { navController.openWorkout(it) }
        }
        onLaunchHandled()
    }
    val entry by navController.currentBackStackEntryAsState()
    val showBars = entry.isTab()

    Scaffold(
        bottomBar = {
            if (showBars) {
                Column {
                    active?.let { workout -> ResumeWorkoutBar(workout) { navController.openWorkout(workout.id) } }
                    NavigationBar {
                        tabs.forEach { tab ->
                            val selected = entry?.destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = WorkoutTab,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            // Tabs cross-fade; other screens slide in from the right and back out to it.
            enterTransition = {
                if (initialState.isTab() && targetState.isTab()) fadeIn(tween(Motion.TAB))
                else slideInHorizontally(tween(Motion.NAV)) { it / 4 } + fadeIn(tween(Motion.NAV))
            },
            exitTransition = {
                if (initialState.isTab() && targetState.isTab()) fadeOut(tween(Motion.TAB))
                else slideOutHorizontally(tween(Motion.NAV)) { -it / 8 } + fadeOut(tween(Motion.NAV))
            },
            popEnterTransition = {
                if (initialState.isTab() && targetState.isTab()) fadeIn(tween(Motion.TAB))
                else slideInHorizontally(tween(Motion.NAV)) { -it / 8 } + fadeIn(tween(Motion.NAV))
            },
            popExitTransition = {
                if (initialState.isTab() && targetState.isTab()) fadeOut(tween(Motion.TAB))
                else slideOutHorizontally(tween(Motion.NAV)) { it / 4 } + fadeOut(tween(Motion.NAV))
            },
        ) {
            composable<WorkoutTab> {
                WorkoutHomeScreen(
                    onOpenWorkout = navController::openWorkout,
                    onEditRoutine = { navController.navigate(RoutineEditorRoute(it ?: -1)) },
                )
            }
            composable<HistoryTab> {
                HistoryScreen(onOpenWorkout = { navController.navigate(WorkoutDetailRoute(it)) })
            }
            composable<ExercisesTab> {
                ExerciseLibraryScreen(
                    onOpen = { navController.navigate(ExerciseDetailRoute(it)) },
                    onCreate = { navController.navigate(ExerciseEditorRoute()) },
                )
            }
            composable<BodyTab> {
                BodyScreen(
                    onOpenMeasurement = { navController.navigate(MeasurementDetailRoute(it)) },
                    onLogMeasurements = { navController.navigate(LogMeasurementsRoute) },
                    onAddMeasurementTypes = { navController.navigate(AddMeasurementTypesRoute) },
                    onOpenPhoto = { navController.navigate(PhotoDetailRoute(it)) },
                    onCompare = { a, b -> navController.navigate(PhotoCompareRoute(a, b)) },
                )
            }
            composable<ProfileTab> {
                ProfileScreen(
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenStatistics = { navController.navigate(StatisticsRoute) },
                    onOpenCalendar = { navController.navigate(CalendarRoute) },
                    onOpenCoach = { navController.navigate(CoachRoute) },
                    onOpenGoals = { navController.navigate(GoalsRoute) },
                    onAddGoal = { navController.navigate(GoalEditorRoute()) },
                    onOpenGoal = { navController.navigate(GoalEditorRoute(it)) },
                    onOpenRanks = { navController.navigate(RanksRoute) },
                )
            }
            composable<ActiveWorkoutRoute> { backStack ->
                val route = backStack.toRoute<ActiveWorkoutRoute>()
                ActiveWorkoutScreen(
                    workoutId = route.workoutId,
                    backStackEntry = backStack,
                    onBack = { navController.popBackStack() },
                    onPickExercises = { single, title -> navController.navigate(ExercisePickerRoute(single, title)) },
                    onFinished = { id ->
                        navController.navigate(WorkoutDetailRoute(id, justFinished = true)) {
                            popUpTo<ActiveWorkoutRoute> { inclusive = true }
                        }
                    },
                    onSaved = { navController.popBackStack() },
                    onDiscarded = { navController.popBackStack() },
                    onOpenExercise = { navController.navigate(ExerciseDetailRoute(it)) },
                )
            }
            composable<WorkoutDetailRoute> { backStack ->
                val route = backStack.toRoute<WorkoutDetailRoute>()
                WorkoutDetailScreen(
                    workoutId = route.workoutId,
                    justFinished = route.justFinished,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.openWorkout(route.workoutId) },
                    onOpenExercise = { navController.navigate(ExerciseDetailRoute(it)) },
                )
            }
            composable<RoutineEditorRoute> { backStack ->
                val route = backStack.toRoute<RoutineEditorRoute>()
                RoutineEditorScreen(
                    routineId = route.routineId.takeIf { it > 0 },
                    backStackEntry = backStack,
                    onClose = { navController.popBackStack() },
                    onPickExercises = { single, title -> navController.navigate(ExercisePickerRoute(single, title)) },
                )
            }
            composable<ExercisePickerRoute> { backStack ->
                val route = backStack.toRoute<ExercisePickerRoute>()
                ExercisePickerScreen(
                    single = route.single,
                    title = route.title,
                    backStackEntry = backStack,
                    onBack = { navController.popBackStack() },
                    onPicked = { ids -> navController.popWithResult(PICKED_EXERCISES, ids.toLongArray()) },
                    onCreate = { navController.navigate(ExerciseEditorRoute()) },
                )
            }
            composable<ExerciseDetailRoute> { backStack ->
                val route = backStack.toRoute<ExerciseDetailRoute>()
                ExerciseDetailScreen(
                    exerciseId = route.exerciseId,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(ExerciseEditorRoute(route.exerciseId)) },
                    onOpenWorkout = { navController.navigate(WorkoutDetailRoute(it)) },
                )
            }
            composable<ExerciseEditorRoute> { backStack ->
                val route = backStack.toRoute<ExerciseEditorRoute>()
                ExerciseEditorScreen(
                    exerciseId = route.exerciseId.takeIf { it > 0 },
                    onClose = { navController.popBackStack() },
                    onCreated = { id -> navController.popWithResult(CREATED_EXERCISE, id) },
                    onDeleted = {
                        // The detail screen of a deleted exercise has nothing left to show.
                        navController.popBackStack<ExercisesTab>(inclusive = false)
                    },
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(onBack = { navController.popBackStack() })
            }
            composable<StatisticsRoute> {
                StatisticsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExercise = { navController.navigate(ExerciseDetailRoute(it)) },
                    onOpenWorkout = { navController.navigate(WorkoutDetailRoute(it)) },
                )
            }
            composable<CoachRoute> {
                CoachScreen(onBack = { navController.popBackStack() })
            }
            composable<CalendarRoute> {
                CalendarScreen(
                    onBack = { navController.popBackStack() },
                    onOpenWorkout = { navController.navigate(WorkoutDetailRoute(it)) },
                )
            }
            composable<GoalsRoute> {
                GoalsScreen(
                    onBack = { navController.popBackStack() },
                    onAdd = { navController.navigate(GoalEditorRoute()) },
                    onOpen = { navController.navigate(GoalEditorRoute(it)) },
                )
            }
            composable<RanksRoute> {
                RanksScreen(onBack = { navController.popBackStack() })
            }
            composable<GoalEditorRoute> { backStack ->
                GoalEditorScreen(
                    goalId = backStack.toRoute<GoalEditorRoute>().goalId.takeIf { it > 0 },
                    backStackEntry = backStack,
                    onClose = { navController.popBackStack() },
                    onPickExercise = { navController.navigate(ExercisePickerRoute(single = true, title = "Choose exercise")) },
                )
            }
            composable<MeasurementDetailRoute> { backStack ->
                MeasurementDetailScreen(backStack.toRoute<MeasurementDetailRoute>().typeId, onBack = { navController.popBackStack() })
            }
            composable<LogMeasurementsRoute> {
                LogMeasurementsScreen(onClose = { navController.popBackStack() })
            }
            composable<AddMeasurementTypesRoute> {
                AddMeasurementTypesScreen(onClose = { navController.popBackStack() })
            }
            composable<PhotoDetailRoute> { backStack ->
                PhotoDetailScreen(backStack.toRoute<PhotoDetailRoute>().photoId, onBack = { navController.popBackStack() })
            }
            composable<PhotoCompareRoute> { backStack ->
                val route = backStack.toRoute<PhotoCompareRoute>()
                PhotoCompareScreen(route.firstId, route.secondId, onBack = { navController.popBackStack() })
            }
        }
    }
}

@Composable
private fun ResumeWorkoutBar(workout: WorkoutEntity, onClick: () -> Unit) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1000)
            value = System.currentTimeMillis()
        }
    }
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Workout in progress",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    workout.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                formatClock((now - workout.startedAt) / 1000),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text("Resume", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}
