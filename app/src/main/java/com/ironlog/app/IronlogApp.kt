package com.ironlog.app

import android.app.Application
import android.content.Context
import com.ironlog.app.data.backup.BackupManager
import com.ironlog.app.data.coach.ApiKeyStore
import com.ironlog.app.data.coach.CoachRepository
import com.ironlog.app.data.coach.EncryptedApiKeyStore
import com.ironlog.app.data.coach.GeminiClient
import com.ironlog.app.data.coach.HttpTransport
import com.ironlog.app.data.coach.UrlConnectionTransport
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
import com.ironlog.app.widget.startWidgetUpdates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Everything the screens need, created once per app process. The key store and the network
 * transport can be swapped, so tests never touch the Keystore or the internet.
 */
class AppContainer(
    context: Context,
    val database: IronlogDatabase = IronlogDatabase.create(context),
    apiKeys: ApiKeyStore = EncryptedApiKeyStore.create(context),
    transport: HttpTransport = UrlConnectionTransport(),
) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val exercises = ExerciseRepository(database)
    val routines = RoutineRepository(database)
    val workouts = WorkoutRepository(database)
    val settings = SettingsRepository(context)
    val body = BodyRepository(database, PhotoStore(context))
    val goals = GoalRepository(database)
    val backup = BackupManager(database, body.photos, context.cacheDir)
    val restTimer = RestTimer(context, appScope)
    val coach = CoachRepository(database, GeminiClient(transport), apiKeys, settings)
}

open class IronlogApp : Application() {
    lateinit var container: AppContainer
        private set

    protected open fun createContainer(): AppContainer = AppContainer(this)

    override fun onCreate() {
        super.onCreate()
        container = createContainer()
        RestNotifications.createChannels(this)
        startWidgetUpdates(this, container)
        container.appScope.launch {
            container.exercises.ensureSeeded()
            container.exercises.applySeedUpdates(container.settings)
        }
    }
}
