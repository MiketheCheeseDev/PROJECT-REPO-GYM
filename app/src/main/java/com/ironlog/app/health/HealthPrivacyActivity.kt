package com.ironlog.app.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ironlog.app.IronlogApp
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.theme.Dimens
import com.ironlog.app.ui.theme.IronlogTheme

/** What Ironlog shares with Health Connect. The system opens it from Health Connect's permission screens. */
val HealthPrivacyText = listOf(
    "Ironlog only talks to Health Connect when you switch sync on in Settings, and only while the app is open.",
    "It writes each finished workout as a strength training session (name, start and end time, and the exercises with your best set) and each body weight you log in Ironlog.",
    "It reads weight and body fat that other apps put into Health Connect, such as a smart scale, and adds them to your measurements.",
    "Everything stays on this phone. Ironlog sends none of it to a server. Deleting a workout or a weight in Ironlog removes it from Health Connect at the next sync.",
)

class HealthPrivacyActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as IronlogApp).container
        setContent {
            val settings: Settings? by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val current = settings ?: return@setContent
            IronlogTheme(current) {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            navigationIcon = {
                                IconButton(onClick = ::finish) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                            },
                            title = { Text("Ironlog and Health Connect") },
                        )
                    },
                ) { padding ->
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(Dimens.screen),
                        verticalArrangement = Arrangement.spacedBy(Dimens.m),
                    ) {
                        HealthPrivacyText.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    }
                }
            }
        }
    }
}
