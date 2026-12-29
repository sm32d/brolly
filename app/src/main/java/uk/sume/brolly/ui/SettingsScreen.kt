package uk.sume.brolly.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import uk.sume.brolly.data.Freshness
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import uk.sume.brolly.data.Place
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import uk.sume.brolly.R
import uk.sume.brolly.data.MotionMode
import uk.sume.brolly.data.PlaceWeather
import uk.sume.brolly.data.RainUnit
import uk.sume.brolly.data.TempUnit
import uk.sume.brolly.data.UserSettings
import uk.sume.brolly.data.WindUnit
import uk.sume.brolly.ui.scene.Skyline
import uk.sume.brolly.ui.scene.Skylines
import uk.sume.brolly.ui.scene.SkyScene
import uk.sume.brolly.ui.scene.hazeFromAir

internal fun PlaceWeather.freshSample(kind: String, now: Long) =
    readings.firstOrNull { it.kind == kind }?.takeIf {
        it.observedAtMs in 1..now && it.freshness(now) != Freshness.Stale
    }

@Composable
fun SettingsScreen(
    places: List<Place>,
    hereReady: Boolean,
    onSave: (Place) -> Unit,
    onAlerts: (String, Boolean, Boolean) -> Unit,
    backdrop: PlaceWeather?,
    placeName: String?,
    backdropSkyline: Skyline = Skylines.Generic,
    onDismiss: () -> Unit,
) {
    val calm = uk.sume.brolly.ui.scene.rememberReducedMotion()
    val enter = remember { MutableTransitionState(false).apply { targetState = true } }
    var alerts by rememberSaveable { mutableStateOf(false) }
    val closeLabel = stringResource(if (alerts) R.string.back_settings else R.string.action_close)
    fun leave() { if (alerts) alerts = false else enter.targetState = false }
    LaunchedEffect(enter.isIdle, enter.targetState) {
        if (enter.isIdle && !enter.targetState) onDismiss()
    }
    androidx.activity.compose.BackHandler(enabled = true) { leave() }

    val now = rememberNow()
    val prefs = UserSettings.prefs
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }

    AnimatedVisibility(
        enter,
        enter = if (calm) androidx.compose.animation.EnterTransition.None else fadeIn(tween(220)) + slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it / 6 },
        exit = if (calm) androidx.compose.animation.ExitTransition.None else fadeOut(tween(200)) + slideOutVertically(tween(240)) { it / 6 },
    ) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            if (backdrop != null) {
                SkyScene(
                    sky = backdrop.sky, isDay = backdrop.isDay, rainMmH = backdrop.rainMmH,
                    windKmh = backdrop.windKmh ?: 8.0, hazeLevel = hazeFromAir(backdrop.air?.value),
                    shift = 0f, active = false, modifier = Modifier.fillMaxSize(), skyline = backdropSkyline,
                )
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Color(0xFF05060F).copy(alpha = 0.66f),
                0.3f to Color(0xFF090D19),
            )))
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = if (alerts) 8.dp else 24.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (alerts) Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable { leave() }.semantics { contentDescription = closeLabel },
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(Glyph.ChevronRight, OnScene, Modifier.graphicsLayer { rotationZ = 180f }, 24.dp) }
                    Text(
                        stringResource(if (alerts) R.string.alerts_title else R.string.settings_title), Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium, color = OnScene,
                    )
                    if (!alerts) Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable { leave() }.semantics { contentDescription = closeLabel },
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(Glyph.Close, OnScene, size = 24.dp) }
                }
                if (alerts) RainSettings(places, hereReady, onSave, onAlerts)
                else LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                    item {
                        Section(stringResource(R.string.settings_notifications), first = true)
                        PreferenceRow(stringResource(R.string.alerts_title), rainSummary(places)) { alerts = true }
                    }
                    item { Section(stringResource(R.string.settings_units)) }
                    item {
                        val temp = backdrop?.freshSample("temp", now)?.takeIf { placeName != null }
                        val c = temp?.value
                        val tempBoth = if (c == null) null else {
                            val cs = "${c.roundToInt()}" + stringResource(R.string.unit_c)
                            val fs = "${Fmt.temp(c, TempUnit.F).roundToInt()}" + stringResource(R.string.unit_f)
                            if (prefs.temp == TempUnit.F) "$fs · $cs" else "$cs · $fs"
                        }
                        Setting(
                            stringResource(R.string.settings_temperature),
                            listOf(TempUnit.C to stringResource(R.string.unit_c), TempUnit.F to stringResource(R.string.unit_f)), prefs.temp,
                            sample = if (temp != null && tempBoth != null) stringResource(R.string.settings_sample_live, placeName.orEmpty(), ageText(ctx, temp.ageMinutes(now)), tempBoth)
                            else stringResource(R.string.settings_sample_example, stringResource(R.string.settings_sample_temp_value)),
                        ) { v -> UserSettings.update { it.copy(temp = v) } }
                    }
                    item {
                        // Rain is usually 0 when you open settings, so a live reading would teach nothing: a steady shower instead.
                        Setting(
                            stringResource(R.string.settings_rain),
                            RainUnit.entries.map { it to stringResource(Fmt.rainUnit(it)) }, prefs.rain,
                            sample = stringResource(R.string.settings_sample_example, stringResource(R.string.settings_sample_rain_value)),
                        ) { v -> UserSettings.update { it.copy(rain = v) } }
                    }
                    item {
                        val wind = backdrop?.freshSample("wind", now)?.takeIf { placeName != null }
                        val kmh = wind?.value
                        val order = listOf(prefs.wind) + WindUnit.entries.filter { it != prefs.wind }
                        val windAll = if (kmh == null) null else order.joinToString(" · ") {
                            Fmt.wind(ctx, kmh, it)
                        }
                        Setting(
                            stringResource(R.string.settings_wind),
                            WindUnit.entries.map { it to stringResource(Fmt.windUnit(it)) }, prefs.wind,
                            sample = if (wind != null && windAll != null) stringResource(R.string.settings_sample_live, placeName.orEmpty(), ageText(ctx, wind.ageMinutes(now)), windAll)
                            else stringResource(R.string.settings_sample_example, stringResource(R.string.settings_sample_wind_value)),
                        ) { v -> UserSettings.update { it.copy(wind = v) } }
                    }

                    item { Section(stringResource(R.string.settings_app)) }
                    item {
                        Setting(
                            stringResource(R.string.settings_motion),
                            listOf(MotionMode.System to stringResource(R.string.settings_motion_system), MotionMode.Calm to stringResource(R.string.settings_motion_calm)),
                            prefs.motion,
                            sample = stringResource(R.string.settings_motion_note),
                        ) { v -> UserSettings.update { it.copy(motion = v) } }
                    }

                    item {
                        Setting(
                            stringResource(R.string.widget_refresh),
                            listOf(15 to stringResource(R.string.interval_min, 15), 30 to stringResource(R.string.interval_min, 30), 60 to stringResource(R.string.interval_hr, 1), 180 to stringResource(R.string.interval_hr, 3), 0 to stringResource(R.string.widget_manual)),
                            prefs.widgetMinutes,
                            sample = if (prefs.widgetMinutes == 0) stringResource(R.string.widget_manual_note)
                                else stringResource(R.string.widget_auto_note),
                        ) { v -> UserSettings.update { it.copy(widgetMinutes = v) } }
                    }

                    item { Section(stringResource(R.string.settings_help)) }
                    item {
                        Disclosure(stringResource(R.string.settings_about)) {
                            WebLink(
                                stringResource(R.string.about_openmeteo_name), stringResource(R.string.about_openmeteo_body),
                                stringResource(R.string.about_openmeteo_link),
                            ) { uri.openUri("https://open-meteo.com") }
                            WebLink(
                                stringResource(R.string.about_nea_name), stringResource(R.string.about_nea_body),
                                stringResource(R.string.about_nea_link),
                            ) { uri.openUri("https://data.gov.sg/open-data-licence") }
                            Note(stringResource(R.string.about_licence_title), stringResource(R.string.about_licence_body, version))
                        }
                    }
                    item {
                        WebLink(stringResource(R.string.settings_privacy), link = "brolly.sume.uk/privacy/") {
                            uri.openUri("https://brolly.sume.uk/privacy/")
                        }
                    }
                    item {
                        WebLink(stringResource(R.string.settings_terms), link = "brolly.sume.uk/terms/") {
                            uri.openUri("https://brolly.sume.uk/terms/")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Disclosure(title: String, content: @Composable () -> Unit) {
    val expanded = rememberSaveable { mutableStateOf(false) }
    val description = stringResource(if (expanded.value) R.string.expanded else R.string.collapsed)
    val requester = remember { BringIntoViewRequester() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded.value = !expanded.value }
            .semantics { stateDescription = description }.heightIn(min = 54.dp).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = OnScene)
            GlyphIcon(Glyph.ChevronUp, Soft, Modifier.graphicsLayer { rotationZ = if (expanded.value) 0f else 180f }, 20.dp)
        }
        if (expanded.value) {
            content()
            androidx.compose.runtime.LaunchedEffect(Unit) {
                androidx.compose.runtime.withFrameNanos { }
                requester.bringIntoView()
            }
        }
    }
}

@Composable
private fun Section(title: String, first: Boolean = false) {
    if (!first) HorizontalDivider(Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp), color = Hair)
    Text(title, Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge, color = RainBlue)
}

@Composable
private fun PreferenceRow(label: String, value: String, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open)
        .heightIn(min = 54.dp).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (LocalDensity.current.fontScale > 1.3f) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium, color = OnScene)
                Text(value, style = MaterialTheme.typography.bodyMedium, color = Soft)
            }
        } else {
            Text(label, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.titleMedium, color = OnScene)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = Soft)
        }
        GlyphIcon(Glyph.ChevronRight, Soft, Modifier.padding(start = 10.dp), 18.dp)
    }
}

@Composable
private fun <T> Setting(
    label: String, options: List<Pair<T, String>>, selected: T, sample: String,
    onSelect: (T) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    PreferenceRow(label, options.firstOrNull { it.first == selected }?.second ?: selected.toString()) { open = true }
    if (open) InfoSheet(label, close = { open = false }) {
        Column(Modifier.selectableGroup()) {
            options.forEach { (value, text) ->
                val checked = value == selected
                val unit = when (value) {
                    TempUnit.C -> R.string.settings_celsius
                    TempUnit.F -> R.string.settings_fahrenheit
                    WindUnit.Kmh -> R.string.settings_kmh
                    WindUnit.Mph -> R.string.settings_mph
                    WindUnit.Ms -> R.string.settings_ms
                    RainUnit.MmH -> R.string.settings_mmh
                    RainUnit.InH -> R.string.settings_inh
                    else -> null
                }
                Row(Modifier.fillMaxWidth().selectable(selected = checked, role = Role.RadioButton) {
                    if (!checked) onSelect(value)
                    open = false
                }.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (unit == null) text else stringResource(unit), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium, color = OnScene)
                    if (unit != null) Text(text, style = MaterialTheme.typography.bodyMedium, color = Soft)
                    RadioButton(checked, onClick = null, modifier = Modifier.padding(start = 16.dp),
                        colors = RadioButtonDefaults.colors(selectedColor = Coral, unselectedColor = Soft))
                }
            }
        }
        Text(sample, style = MaterialTheme.typography.bodyMedium, color = Soft)
    }
}

@Composable
private fun WebLink(name: String, body: String? = null, link: String, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = link, onClick = onOpen)
        .heightIn(min = 54.dp).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = OnScene)
            if (body != null) Text(body, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = OnSceneSoft)
        }
        Canvas(Modifier.size(18.dp)) {
            val a = size.width * .22f
            val b = size.width - a
            val tip = Offset(b, a)
            for (start in listOf(Offset(a, b), Offset(a, a), Offset(b, b))) {
                drawLine(Soft, start, tip, 1.6.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun Note(title: String, body: String) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = Hair)
        Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = OnScene)
            Text(body, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = OnSceneSoft)
        }
    }
}
