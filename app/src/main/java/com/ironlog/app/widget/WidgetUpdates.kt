package com.ironlog.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.ironlog.app.AppContainer
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Redraws placed widgets whenever what they show changes: a workout starts, finishes or is
 * discarded, routines or the weekly goal change, or the theme or accent does. The provider's hourly
 * update covers the day turning over.
 */
fun startWidgetUpdates(context: Context, c: AppContainer) {
    val look = c.settings.settings.map { Triple(it.themeMode, it.accent, it.dynamicColor) }
    c.appScope.launch {
        combine(widgetSnapshots(c), look) { snapshot, theme -> snapshot to theme }
            .distinctUntilChanged()
            .collect { runCatching { IronlogWidget().updateAll(context) } }
    }
}
