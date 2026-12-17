package com.ironlog.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.timer.AppVisibility
import com.ironlog.app.ui.IronlogNavHost
import com.ironlog.app.ui.LocalSettings
import com.ironlog.app.ui.theme.IronlogTheme
import com.ironlog.app.ui.theme.isDark
import com.ironlog.app.widget.LAUNCH_EXTRA
import com.ironlog.app.widget.LaunchRequest
import com.ironlog.app.widget.updateAllWidgets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** What a widget tap asked for, until the nav host has handled it. */
    private val launch = MutableStateFlow<LaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After rotation or process death the same intent comes back: it was handled already.
        if (savedInstanceState == null) takeLaunch(intent)
        enableEdgeToEdge()
        val container = (application as IronlogApp).container
        setContent {
            val settings: Settings? by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val current = settings ?: return@setContent
            val dark = isDark(current)
            LaunchedEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent),
                    navigationBarStyle = if (dark) {
                        SystemBarStyle.dark(transparent)
                    } else {
                        SystemBarStyle.light(transparent, androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.1f).toArgb())
                    },
                )
            }
            IronlogTheme(current) {
                CompositionLocalProvider(LocalSettings provides current) {
                    val request by launch.collectAsStateWithLifecycle()
                    IronlogNavHost(launch = request, onLaunchHandled = { launch.value = null })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeLaunch(intent)
    }

    private fun takeLaunch(intent: Intent?) {
        val request = LaunchRequest.parse(intent?.getStringExtra(LAUNCH_EXTRA)) ?: return
        intent?.removeExtra(LAUNCH_EXTRA)
        launch.value = request
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.startedActivities++
        val c = (application as IronlogApp).container
        c.appScope.launch { c.health.syncIfDue() }
        // Phones that stop apps in the background (HyperOS) can skip the hourly update: redraw now.
        c.appScope.launch { updateAllWidgets(applicationContext) }
    }

    override fun onStop() {
        super.onStop()
        AppVisibility.startedActivities--
    }
}
