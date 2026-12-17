package com.ironlog.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.ironlog.app.AppContainer
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Redraws the placed widgets of one kind; tests replace it. */
internal var widgetRedraw: suspend (Context, WidgetKind) -> Unit = { context, kind -> kind.widget().updateAll(context) }

/** Redraws every placed widget of every kind. */
suspend fun updateAllWidgets(context: Context) {
    WidgetKind.entries.forEach { kind -> runCatching { widgetRedraw(context, kind) } }
}

/**
 * Redraws placed widgets whenever what they show changes: a workout starts, finishes or is
 * discarded, a finished workout is edited or deleted, routines, the weekly goal or measurements
 * change, or the theme, accent or weight unit does. The provider's hourly update and opening the
 * app cover the day turning over.
 */
fun startWidgetUpdates(context: Context, c: AppContainer) {
    // The look, and the unit the numbers are shown in.
    val look = c.settings.settings.map { listOf(it.themeMode, it.accent, it.dynamicColor, it.unit) }
    c.appScope.launch {
        // Finished workouts feed Last workout and Muscles; the running one changes them only when it ends.
        combine(widgetSnapshots(c), look, c.body.observeTypes(), c.body.observeMeasurements(), c.workouts.observeFinished()) {
                snapshot, theme, types, values, finished ->
            listOf(snapshot, theme, types, values, finished)
        }
            .distinctUntilChanged()
            .collect { updateAllWidgets(context) }
    }
}
