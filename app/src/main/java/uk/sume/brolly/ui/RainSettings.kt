package uk.sume.brolly.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import uk.sume.brolly.R
import uk.sume.brolly.RainAlerts
import uk.sume.brolly.data.Locator
import uk.sume.brolly.data.Place
import uk.sume.brolly.data.Singapore
import java.util.UUID

@Composable
internal fun RainSettings(places: List<Place>, hereReady: Boolean, onSave: (Place) -> Unit, onAlerts: (String, Boolean, Boolean) -> Unit) {
    val ctx = LocalContext.current
    val here = places.firstOrNull { it.id == Locator.HERE_ID }
    val saved = places.filterNot { it.id == Locator.HERE_ID }
    val fixed = saved.firstOrNull { it.lat == here?.lat && it.lon == here.lon }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(false) }
    var endsBlocked by remember { mutableStateOf(false) }
    fun checkChannels() {
        blocked = !RainAlerts.available(ctx)
        endsBlocked = !RainAlerts.available(ctx, true)
    }
    LifecycleResumeEffect(Unit) {
        RainAlerts.channels(ctx)
        checkChannels()
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        checkChannels()
        if (granted) pending?.let { id -> if (saved.any { it.id == id }) onAlerts(id, true, false) }
        pending = null
    }
    fun openSettings() {
        ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
    }
    val requiresPermission = Build.VERSION.SDK_INT >= 33 &&
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    val showBlocked = (blocked && (denied || !requiresPermission || saved.any { it.rainAlerts })) ||
        (endsBlocked && saved.any { it.rainAlerts })
    LazyColumn(contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.Umbrella, RainBlue, Modifier.padding(end = 12.dp), 34.dp)
                Text(stringResource(R.string.alerts_lead), style = MaterialTheme.typography.titleMedium, color = OnScene)
            }
            Text(stringResource(R.string.alerts_timing), Modifier.padding(top = 12.dp, bottom = 24.dp),
                style = MaterialTheme.typography.bodyMedium, color = Soft)
        }
        if (showBlocked) item {
            Text(stringResource(if (blocked) R.string.alerts_blocked else R.string.alerts_ends_blocked),
                style = MaterialTheme.typography.bodyMedium, color = OnScene)
            TextButton(onClick = ::openSettings) { Text(stringResource(R.string.alerts_android), color = RainBlue) }
        }
        item {
            Text(stringResource(R.string.alerts_saved), Modifier.semantics { heading() }.padding(bottom = 10.dp),
                style = MaterialTheme.typography.titleLarge, color = OnScene)
            HorizontalDivider(color = Hair)
            if (saved.isEmpty()) Text(stringResource(if (here == null) R.string.alerts_no_location else R.string.alerts_empty), Modifier.padding(vertical = 16.dp),
                style = MaterialTheme.typography.bodyMedium, color = Soft)
        }
        items(saved, key = { it.id }) { p ->
            val local = Singapore.covers(p)
            val title = listOf(p.name, p.region, p.country).filter { it.isNotBlank() }.distinct().joinToString(", ")
            AlertToggle(title, stringResource(if (local) R.string.alert_sg_rule else R.string.alert_model_rule),
                p.rainAlerts) { enabled ->
                when {
                    !enabled -> onAlerts(p.id, false, false)
                    requiresPermission && !denied -> {
                        pending = p.id
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    blocked -> openSettings()
                    else -> onAlerts(p.id, true, false)
                }
            }
            if (p.rainAlerts) {
                AlertToggle(stringResource(R.string.alerts_end_toggle), stringResource(if (local) R.string.alert_sg_ends else R.string.alerts_end_hint), p.rainEnds) {
                    if (it && endsBlocked) openSettings() else onAlerts(p.id, true, it)
                }
            }
            HorizontalDivider(color = Hair)
        }
        if (here != null) item {
            Text(stringResource(R.string.here_label), Modifier.padding(top = 28.dp, bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium, color = OnScene)
            val explanation = when {
                fixed != null -> stringResource(R.string.alerts_already_saved, fixed.name)
                !hereReady -> stringResource(R.string.alerts_wait)
                else -> stringResource(R.string.alerts_location)
            }
            Text(explanation, style = MaterialTheme.typography.bodyMedium, color = Soft)
            val name = here.name.takeUnless { it == stringResource(R.string.here_name) }
                ?: stringResource(R.string.fixed_place)
            if (fixed == null && hereReady) {
                Button(onClick = { onSave(here.copy(id = UUID.randomUUID().toString(), name = name, pinned = emptyMap())) },
                    modifier = Modifier.padding(top = 14.dp).heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Coral, contentColor = Ink)) {
                    Text(stringResource(R.string.alerts_save, name))
                }
            }
        }
        if (saved.any { it.rainAlerts } && !showBlocked) item {
            TextButton(onClick = ::openSettings, modifier = Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.alerts_android), color = RainBlue)
            }
        }
    }
}

@Composable
private fun AlertToggle(title: String, detail: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = change)
        .heightIn(min = 68.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = OnScene)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = Soft)
        }
        Switch(checked = checked, onCheckedChange = null, colors = SwitchDefaults.colors(
            checkedTrackColor = Coral, checkedThumbColor = Ink, uncheckedTrackColor = Sheet, uncheckedThumbColor = Soft))
    }
}
