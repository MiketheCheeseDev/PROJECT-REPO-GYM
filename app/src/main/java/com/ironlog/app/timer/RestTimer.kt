package com.ironlog.app.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RestState(val endsAt: Long, val totalSeconds: Int, val label: String) {
    fun remainingMillis(now: Long = System.currentTimeMillis()): Long = (endsAt - now).coerceAtLeast(0)
}

/**
 * Rest countdown between sets. While the app process is alive a coroutine ends the timer on time.
 * An alarm is scheduled as well, so the "rest over" alert still arrives when the phone sleeps
 * or Android has stopped the app.
 */
class RestTimer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow<RestState?>(null)
    val state: StateFlow<RestState?> = _state.asStateFlow()

    private var job: Job? = null

    fun start(seconds: Int, label: String) {
        if (seconds <= 0) return
        set(RestState(clock() + seconds * 1000L, seconds, label))
    }

    /** Adds or removes time; removing past zero ends the timer. */
    fun adjust(deltaSeconds: Int) {
        val current = _state.value ?: return
        val endsAt = current.endsAt + deltaSeconds * 1000L
        if (endsAt <= clock()) {
            skip()
        } else {
            set(current.copy(endsAt = endsAt, totalSeconds = (current.totalSeconds + deltaSeconds).coerceAtLeast(1)))
        }
    }

    fun skip() {
        job?.cancel()
        cancelAlarm()
        RestNotifications.cancelCountdown(context)
        _state.value = null
    }

    /** Called when the time is up, by the coroutine or by the alarm. Safe to call twice. */
    fun finish(expectedEndsAt: Long? = null) {
        val current = _state.value
        if (current == null) {
            // Process was restarted by the alarm: nothing in memory, just alert.
            RestNotifications.alertDone(context)
            return
        }
        if (expectedEndsAt != null && current.endsAt != expectedEndsAt) return
        job?.cancel()
        cancelAlarm()
        RestNotifications.cancelCountdown(context)
        _state.value = null
        RestNotifications.alertDone(context)
    }

    private fun set(state: RestState) {
        _state.value = state
        job?.cancel()
        job = scope.launch {
            delay((state.endsAt - clock()).coerceAtLeast(0))
            finish(state.endsAt)
        }
        scheduleAlarm(state.endsAt)
        RestNotifications.showCountdown(context, state)
    }

    private fun alarmIntent(endsAt: Long?): PendingIntent {
        val intent = Intent(context, RestTimerReceiver::class.java).apply {
            action = RestTimerReceiver.ACTION_REST_DONE
            if (endsAt != null) putExtra(RestTimerReceiver.EXTRA_ENDS_AT, endsAt)
        }
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleAlarm(endsAt: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(endsAt)
        try {
            if (canScheduleExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pi)
        }
    }

    private fun cancelAlarm() {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(null))
    }

    companion object {
        fun canScheduleExact(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            return context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
        }
    }
}
