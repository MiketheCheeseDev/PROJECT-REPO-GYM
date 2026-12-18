package com.ironlog.app.timer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ironlog.app.AppContainer
import com.ironlog.app.MainActivity
import com.ironlog.app.R
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.widget.LAUNCH_EXTRA
import com.ironlog.app.widget.LaunchRequest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** A quiet notification while a workout runs: its name, the time so far, and a tap back into it. */
object WorkoutNotification {
    const val CHANNEL = "workout_running"
    private const val ID = 1003

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Workout running", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows the workout in progress, so it is one tap away"
                setShowBadge(false)
            },
        )
    }

    fun show(context: Context, workout: WorkoutEntity) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(
            context,
            ID,
            Intent(context, MainActivity::class.java)
                .putExtra(LAUNCH_EXTRA, LaunchRequest.OpenRunning.encode())
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(workout.name)
            .setContentText("Workout running")
            .setWhen(workout.startedAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(open)
            .build()
        try {
            nm.notify(ID, notification)
        } catch (_: SecurityException) {
            // Notifications were turned off; the workout itself is unaffected.
        }
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(ID)

    /** Notifications were just allowed: show the workout on screen at once if it is running. */
    fun onAllowed(context: Context, workout: WorkoutEntity?) {
        if (workout != null && workout.endedAt == null) show(context, workout)
    }
}

/** Keeps the notification in step with the running workout: started, renamed, finished or discarded. */
fun startWorkoutNotification(context: Context, c: AppContainer) {
    WorkoutNotification.createChannel(context)
    c.appScope.launch {
        c.workouts.observeActive()
            .map { w -> w?.let { Triple(it.id, it.name, it.startedAt) } to w }
            .distinctUntilChanged { a, b -> a.first == b.first }
            .collect { (_, workout) ->
                if (workout == null) WorkoutNotification.cancel(context) else WorkoutNotification.show(context, workout)
            }
    }
}
