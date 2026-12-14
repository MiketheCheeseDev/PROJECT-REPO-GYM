package com.ironlog.app

import android.app.Application
import android.content.Context
import com.ironlog.app.data.backup.BackupManager
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.photos.PhotoStore
import com.ironlog.app.data.repo.BodyRepository
import com.ironlog.app.data.repo.ExerciseRepository
import com.ironlog.app.data.repo.GoalRepository
import com.ironlog.app.data.repo.RoutineRepository
import com.ironlog.app.data.repo.WorkoutRepository
import com.ironlog.app.data.settings.SettingsRepository
import com.ironlog.app.timer.RestNotifications
import com.ironlog.app.timer.RestTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Everything the screens need, created once per app process. */
class AppContainer(context: Context, val database: IronlogDatabase = IronlogDatabase.create(context)) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val exercises = ExerciseRepository(database)
    val routines = RoutineRepository(database)
    val workouts = WorkoutRepository(database)
    val settings = SettingsRepository(context)
    val body = BodyRepository(database, PhotoStore(context))
    val goals = GoalRepository(database)
    val backup = BackupManager(database, body.photos, context.cacheDir)
    val restTimer = RestTimer(context, appScope)
}

class IronlogApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        RestNotifications.createChannels(this)
        container.appScope.launch {
            container.exercises.ensureSeeded()
            container.exercises.applySeedUpdates(container.settings)
        }
    }
}
