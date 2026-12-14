package com.ironlog.app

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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                    IronlogNavHost()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.startedActivities++
    }

    override fun onStop() {
        super.onStop()
        AppVisibility.startedActivities--
    }
}
