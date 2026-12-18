package com.ironlog.app.ui.health

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.AppContainer
import com.ironlog.app.health.HealthAccess
import com.ironlog.app.health.HealthState
import com.ironlog.app.health.HealthStatus
import com.ironlog.app.health.SyncOutcome
import com.ironlog.app.health.accessText
import com.ironlog.app.ui.appViewModel
import com.ironlog.app.ui.components.SectionHeader
import com.ironlog.app.ui.launchUi
import com.ironlog.app.ui.profile.SwitchRow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.ironlog.app.ui.components.formatClock
import com.ironlog.app.ui.components.rememberIs24Hour

class HealthSettingsViewModel(private val c: AppContainer) : ViewModel() {
    private val gateway = c.health.gateway

    val state: StateFlow<HealthState?> = c.health.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var status by mutableStateOf(gateway.status())
        private set

    /** What Health Connect allows; null until asked (or when it is not there). */
    var granted by mutableStateOf<Set<HealthAccess>?>(null)
        private set

    val permissionContract = gateway.permissionContract()

    fun refresh() = viewModelScope.launch { refreshNow() }

    private suspend fun refreshNow() {
        status = gateway.status()
        granted = if (status == HealthStatus.AVAILABLE) runCatching { gateway.granted() }.getOrNull() else null
    }

    suspend fun turnOff() = c.health.setEnabled(false)

    /** After Health Connect's permission screen. Switches on when [turningOn] and anything was allowed. */
    suspend fun allowed(access: Set<HealthAccess>, turningOn: Boolean): String? {
        granted = access
        if (turningOn) {
            if (access.isEmpty()) return "Nothing was allowed, so sync stays off."
            c.health.setEnabled(true)
        }
        return if (c.health.state.first().enabled) syncNow() else null
    }

    suspend fun syncNow(): String = outcomeText(c.health.sync()).also { refreshNow() }
}

@Composable
fun HealthSettingsSection(inset: Modifier, snackbar: SnackbarHostState) {
    val vm = appViewModel { HealthSettingsViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val is24Hour = rememberIs24Hour()
    val scope = rememberCoroutineScope()
    var triedToSwitchOn by remember { mutableStateOf(false) }
    var turningOn by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(vm.permissionContract) { access ->
        val switching = turningOn
        turningOn = false
        scope.launchUi { vm.allowed(access, switching)?.let { snackbar.showSnackbar(it) } }
    }
    val enabled = state?.enabled == true
    val missing = vm.status == HealthStatus.NOT_INSTALLED || vm.status == HealthStatus.NEEDS_UPDATE

    SectionHeader("Health Connect", inset)
    SwitchRow(
        title = "Sync with Health Connect",
        subtitle = "Workouts and weight go to Health Connect; weight and body fat come back",
        checked = enabled,
    ) { on ->
        when {
            !on -> scope.launchUi { vm.turnOff() }
            vm.status == HealthStatus.AVAILABLE -> {
                turningOn = true
                ask.launch(Unit)
            }
            vm.status == HealthStatus.NOT_SUPPORTED -> scope.launchUi { snackbar.showSnackbar("Health Connect needs Android 9 or newer.") }
            else -> triedToSwitchOn = true
        }
    }
    if (missing && (enabled || triedToSwitchOn)) {
        val update = vm.status == HealthStatus.NEEDS_UPDATE
        SettingsRow(
            icon = Icons.Outlined.GetApp,
            title = if (update) "Update Health Connect" else "Get Health Connect",
            subtitle = if (update) "Health Connect needs an update first" else "Health Connect is not on this phone yet",
            onClick = { openHealthConnectInStore(context) },
        )
    }
    if (enabled && vm.status == HealthStatus.AVAILABLE) {
        SettingsRow(
            icon = Icons.Outlined.Sync,
            title = "Sync now",
            subtitle = state?.let { lastSyncText(it, System.currentTimeMillis(), is24Hour = is24Hour) }.orEmpty(),
            onClick = { scope.launchUi { snackbar.showSnackbar(vm.syncNow()) } },
        )
        vm.granted?.let { granted ->
            SettingsRow(icon = Icons.Outlined.VerifiedUser, title = "Allowed", subtitle = accessText(granted))
            if (granted.size < HealthAccess.entries.size) {
                SettingsRow(
                    icon = Icons.Outlined.LockOpen,
                    title = "Allow more",
                    subtitle = "Opens Health Connect's permission screen",
                    onClick = { ask.launch(Unit) },
                )
            }
        }
    }
    Text(
        "Health Connect keeps this data on your phone. Turning sync off keeps what is already there.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = inset,
    )
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, subtitle: String, onClick: (() -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}

private const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"

private fun openHealthConnectInStore(context: Context) {
    val details = "details?id=$HEALTH_CONNECT_PACKAGE&url=healthconnect%3A%2F%2Fonboarding"
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://$details")).setPackage("com.android.vending"))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/$details")))
    }
}

/** "Last synced today at 18:05", "Not synced yet" or the last error. */
fun lastSyncText(
    state: HealthState,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    is24Hour: Boolean = true,
    locale: Locale = Locale.getDefault(),
): String {
    state.lastError?.let { return "Last sync failed: $it" }
    val at = state.lastSyncAt ?: return "Not synced yet"
    val time = Instant.ofEpochMilli(at).atZone(zone)
    val clock = formatClock(at, is24Hour, zone, locale)
    return if (time.toLocalDate() == LocalDate.ofInstant(Instant.ofEpochMilli(now), zone)) {
        "Last synced today at $clock"
    } else {
        "Last synced on ${time.format(DateTimeFormatter.ofPattern("d MMM", locale))} at $clock"
    }
}

/** "Sent 2 workouts and 1 weight. Read 3 readings." */
fun outcomeText(o: SyncOutcome): String {
    o.error?.let { return "Sync failed: $it" }
    val sent = listOfNotNull(count(o.sentWorkouts, "workout"), count(o.sentWeights, "weight"))
    val parts = buildList {
        if (sent.isNotEmpty()) add("Sent " + sent.joinToString(" and "))
        count(o.imported, "reading")?.let { add("Read $it") }
        count(o.removed, "record")?.let { add("Removed $it") }
    }
    return if (parts.isEmpty()) "Nothing new to sync." else parts.joinToString(". ") + "."
}

private fun count(n: Int, word: String): String? = when (n) {
    0 -> null
    1 -> "1 $word"
    else -> "$n ${word}s"
}
