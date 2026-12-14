package com.ironlog.app.timer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ironlog.app.IronlogApp
import com.ironlog.app.MainActivity
import com.ironlog.app.R

/** Tracks whether an Ironlog screen is visible, so alerts can vibrate instead of notifying. */
object AppVisibility {
    @Volatile
    var startedActivities: Int = 0
    val isForeground: Boolean get() = startedActivities > 0
}

object RestNotifications {
    private const val CHANNEL_COUNTDOWN = "rest_countdown"
    private const val CHANNEL_DONE = "rest_done"
    private const val ID_COUNTDOWN = 1001
    private const val ID_DONE = 1002
    private val VIBRATION = longArrayOf(0, 350, 150, 350)

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_COUNTDOWN, "Rest timer", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows the running rest timer"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, "Rest over", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts you when the rest time is over"
                enableVibration(true)
                vibrationPattern = VIBRATION
            }
        )
    }

    private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun showCountdown(context: Context, state: RestState) {
        val notification = NotificationCompat.Builder(context, CHANNEL_COUNTDOWN)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("Resting")
            .setContentText(state.label)
            .setWhen(state.endsAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setTimeoutAfter(state.remainingMillis() + 1000)
            .setContentIntent(openAppIntent(context))
            .build()
        notify(context, ID_COUNTDOWN, notification)
    }

    fun cancelCountdown(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_COUNTDOWN)
    }

    /** Vibrates when the app is open, otherwise posts a heads-up notification. */
    fun alertDone(context: Context) {
        cancelCountdown(context)
        if (AppVisibility.isForeground) {
            vibrate(context)
            return
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("Rest over")
            .setContentText("Time for your next set")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(VIBRATION)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .setContentIntent(openAppIntent(context))
            .build()
        notify(context, ID_DONE, notification)
    }

    private fun notify(context: Context, id: Int, notification: android.app.Notification) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        try {
            nm.notify(id, notification)
        } catch (_: SecurityException) {
            // Notification permission was revoked; the in-app timer still works.
        }
    }

    private fun vibrate(context: Context) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(VIBRATION, -1))
    }
}

class RestTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REST_DONE) return
        val endsAt = intent.getLongExtra(EXTRA_ENDS_AT, 0L).takeIf { it > 0 }
        val app = context.applicationContext as? IronlogApp
        if (app == null) {
            RestNotifications.alertDone(context)
        } else {
            app.container.restTimer.finish(endsAt)
        }
    }

    companion object {
        const val ACTION_REST_DONE = "com.ironlog.app.REST_DONE"
        const val EXTRA_ENDS_AT = "ends_at"
    }
}
