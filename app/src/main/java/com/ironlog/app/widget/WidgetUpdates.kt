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
 * discarded, routines, the weekly goal or measurements change, or the theme or accent does. The
 * provider's hourly update and opening the app cover the day turning over.
 */
fun startWidgetUpdates(context: Context, c: AppContainer) {
    val look = c.settings.settings.map { Triple(it.themeMode, it.accent, it.dynamicColor) }
    c.appScope.launch {
        combine(widgetSnapshots(c), look, c.body.observeTypes(), c.body.observeMeasurements()) { snapshot, theme, types, values ->
            listOf(snapshot, theme, types, values)
        }
            .distinctUntilChanged()
            .collect { updateAllWidgets(context) }
    }
}
