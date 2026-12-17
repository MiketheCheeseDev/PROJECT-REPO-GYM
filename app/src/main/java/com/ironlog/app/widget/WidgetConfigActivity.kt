package com.ironlog.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.ironlog.app.IronlogApp
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.theme.IronlogTheme
import com.ironlog.app.ui.widgets.WidgetOptionsScreen
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The kind of widget a provider class (a receiver) draws, or null for anything else. */
fun kindOfProvider(className: String?): WidgetKind? = WidgetKind.entries.firstOrNull { it.receiver().name == className }

/**
 * A placed widget's options. The launcher opens it when a widget is placed (before Android 12) or
 * reconfigured; Settings opens it with "Edit". Leaving without saving keeps the old options, and
 * before Android 12 leaves the widget unplaced, as launchers expect.
 */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        // Only this app's own widgets: another app's widget id has another provider.
        val kind = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider
            ?.takeIf { it.packageName == packageName }
            ?.let { kindOfProvider(it.className) }
        if (kind == null) {
            finish()
            return
        }
        enableEdgeToEdge()
        val c = (application as IronlogApp).container
        val glanceId = GlanceAppWidgetManager(this).getGlanceIdBy(id)
        setContent {
            val settings: Settings? by c.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val routines by remember { c.routines.observeAll().map { list -> list.map { NextRoutine(it.routine.id, it.routine.name) } } }
                .collectAsStateWithLifecycle(initialValue = null)
            val types by remember { c.body.observeTypes() }.collectAsStateWithLifecycle(initialValue = null)
            val options by produceState<WidgetOptions?>(null) {
                value = runCatching { readOptions(this@WidgetConfigActivity, glanceId, kind) }.getOrElse { kind.defaults() }
            }
            val s = settings ?: return@setContent
            IronlogTheme(s) {
                val o = options ?: return@IronlogTheme
                WidgetOptionsScreen(
                    title = kind.title,
                    options = o,
                    routines = routines ?: return@IronlogTheme,
                    measurements = types ?: return@IronlogTheme,
                    onSave = { saved ->
                        lifecycleScope.launch {
                            writeOptions(this@WidgetConfigActivity, glanceId, saved)
                            runCatching { kind.widget().update(this@WidgetConfigActivity, glanceId) }
                            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                            finish()
                        }
                    },
                    onCancel = ::finish,
                )
            }
        }
    }
}
