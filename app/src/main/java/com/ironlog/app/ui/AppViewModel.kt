package com.ironlog.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ironlog.app.AppContainer
import com.ironlog.app.IronlogApp
import com.ironlog.app.data.settings.Settings
import kotlinx.coroutines.launch

/** Current settings, available to every screen (units, rest defaults, ...). */
val LocalSettings = staticCompositionLocalOf { Settings() }

/** Creates a ViewModel with access to the app's repositories. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (AppContainer) -> VM): VM {
    val app = LocalContext.current.applicationContext as IronlogApp
    return viewModel(factory = viewModelFactory { initializer { create(app.container) } })
}

/**
 * Launches UI work (navigation, dialogs) that follows a database call. Pinned to the main thread,
 * because code after a suspend call must not touch navigation from a background thread.
 */
fun kotlinx.coroutines.CoroutineScope.launchUi(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) =
    launch(kotlinx.coroutines.Dispatchers.Main.immediate, block = block)

/** The app's repositories, for composables that read files directly (progress photos). */
@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as IronlogApp).container
