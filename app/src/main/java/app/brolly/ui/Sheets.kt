package app.brolly.ui

import app.brolly.data.SearchPhase
import app.brolly.data.SearchState

import app.brolly.data.active
import app.brolly.data.futureHours

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.brolly.R
import app.brolly.data.AirQuality
import app.brolly.data.DayPoint
import app.brolly.data.Sky
import app.brolly.data.Freshness
import app.brolly.data.band
import app.brolly.data.HourPoint
import app.brolly.data.Place
import app.brolly.data.PlaceWeather
import app.brolly.data.Reading
import app.brolly.data.uvBand
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

internal val Soft = Color(0xFFC3CBE0)
private val Faint = Color(0xFF8F9ABF)
internal val Hair = Color.White.copy(alpha = 0.14f)
internal val RainBlue = Color(0xFF9CC7FF)

/** A clock that ticks every 30 s, so "8 min ago" stays true while a screen stays open. */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); now = System.currentTimeMillis() } }
    return now
}

private val HERO_KINDS = setOf("temp", "rain", "air", "uv")

/**
 * The second half of a place's page. No card and no sheet: the sky carries on behind it, dimmed,
 * and the content is set straight onto it like the hero above. Each reading is one summary line;
 * tap it to compare the stations behind it.
 */
fun LazyListScope.details(place: Place, weather: PlaceWeather, onShare: () -> Unit, onPin: (String, String) -> Unit, highlight: String?) {
    val groups = weather.readings
        .sortedWith(compareBy({ order(it.kind) }, { it.modelled }))
        .groupBy { it.kind }

    item(key = "d-head") {
        val ctx = LocalContext.current
        val time = rememberNow()
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 12.dp, top = 48.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(place.name, style = MaterialTheme.typography.headlineMedium, color = OnScene, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Spacer(Modifier.size(4.dp))
                Text(
                    headline(ctx, weather, time),
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSceneSoft,
                )
                weather.air?.takeIf { it.value > 100 && weather.active("air", time) }?.let {
                    val age = ageText(ctx, ((time - it.observedAtMs) / 60000).toInt())
                    Text(it.scale + " " + it.value + " · " + age, Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.labelLarge, color = Color(0xFFFF997C))
                }
            }
            // Share is occasional, so it lives here with the place's own detail, not on the hero.
            val shareLabel = stringResource(R.string.action_share)
            Box(
                Modifier.padding(top = 2.dp).size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(onClick = onShare)
                    .semantics { contentDescription = shareLabel },
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.Share, OnScene, size = 24.dp) }
        }
    }
    if (weather.hours.isNotEmpty()) item(key = "d-hours") {
        Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
            SectionTitle(stringResource(R.string.sheet_next_24),
                if (weather.zone == null) "UTC · Open-Meteo" else stringResource(R.string.local_hours))
            Spacer(Modifier.size(14.dp))
            HourStrip(weather)
        }
    }
    val outlook = weather.outlook.filter { it.endMs > System.currentTimeMillis() }
    if (outlook.isNotEmpty()) item(key = "d-outlook") {
        Column(Modifier.fillMaxWidth().padding(top = 32.dp)) {
            SectionTitle(stringResource(R.string.regional_outlook), "NEA")
            Spacer(Modifier.size(8.dp))
            val zone = java.time.ZoneId.of("Asia/Singapore")
            outlook.take(4).forEach { p ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val hour = java.time.Instant.ofEpochMilli(p.startMs).atZone(zone).hour
                    // a stretch that began earlier today is named for today, one that starts tomorrow says so
                    val tomorrow = java.time.Instant.ofEpochMilli(p.startMs).atZone(zone).toLocalDate() > java.time.Instant.now().atZone(zone).toLocalDate()
                    // midnight to 6 am is the small hours, not "night": NEA's own periods start at 0:00
                    val part = if (hour in 5..11) 0 else if (hour in 12..17) 1 else if (hour in 0..4) 3 else 2
                    Text(
                        stringResource(
                            if (part == 3) R.string.outlook_overnight
                            else if (tomorrow) intArrayOf(R.string.outlook_tomorrow_morning, R.string.outlook_tomorrow_afternoon, R.string.outlook_tomorrow_night)[part]
                            else intArrayOf(R.string.outlook_morning, R.string.outlook_afternoon, R.string.outlook_night)[part],
                        ),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Soft,
                    )
                    Text(
                        p.text.replace(" (Day)", "").replace(" (Night)", ""),
                        Modifier.weight(1.1f), textAlign = androidx.compose.ui.text.style.TextAlign.End, style = MaterialTheme.typography.labelLarge,
                        color = if (p.wet) RainBlue else OnScene,
                    )
                }
            }
        }
    }
    // Daily forecast: tomorrow onwards. NEA's own outlook in Singapore, a forecast model elsewhere.
    val upcoming = weather.days.filter { d ->
        val off = java.time.ZoneOffset.ofTotalSeconds(d.offsetS)
        java.time.Instant.ofEpochMilli(d.dayStartMs).atOffset(off).toLocalDate() > java.time.Instant.now().atOffset(off).toLocalDate()
    }.take(6)
    if (upcoming.isNotEmpty()) item(key = "d-days") {
        Column(Modifier.fillMaxWidth().padding(top = 36.dp)) {
            SectionTitle(stringResource(R.string.daily_forecast), if (weather.neaDays) "NEA" else "Open-Meteo")
            Spacer(Modifier.height(10.dp))
            upcoming.forEach { d -> DayRow(d) }
        }
    }
    item(key = "d-readings") {
        Column(Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 6.dp)) {
            SectionTitle(stringResource(R.string.action_stations))
        }
    }
    groups.forEach { (kind, rows) ->
        item(key = "g-$kind") { ReadingGroup(place.id, kind, rows, place.pinned[kind], onPin, highlight) }
    }
    item(key = "d-legend") {
        // The key is for reference once you have seen a row, so it sits after the data, not before it.
        Column(Modifier.fillMaxWidth().padding(top = 28.dp)) { Legend() }
    }
    item(key = "d-sources") {
        Text(
            stringResource(
                R.string.sheet_sources,
                // only the sources behind the readings above, e.g. "NEA via data.gov.sg and Open-Meteo"
                weather.readings.map { it.source }.distinct().filter { it.isNotBlank() }.let { s ->
                    if (s.size <= 1) s.joinToString() else s.dropLast(1).joinToString(", ") + " and " + s.last()
                },
            ),
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 40.dp).navigationBarsPadding(),
            style = MaterialTheme.typography.labelMedium, color = Faint,
        )
    }
}

// What a commuter asks first goes first: rain, then air, then UV.
internal fun order(kind: String) = when (kind) { "rain" -> 0; "air" -> 1; "uv" -> 2; "temp" -> 3; "humidity" -> 4; else -> 5 }

private fun kindRes(kind: String) = when (kind) {
    "temp" -> R.string.kind_temp
    "rain" -> R.string.kind_rain
    "humidity" -> R.string.kind_humidity
    "wind" -> R.string.kind_wind
    "uv" -> R.string.kind_uv
    else -> R.string.kind_air
}

@Composable
private fun DayRow(d: DayPoint) {
    val off = java.time.ZoneOffset.ofTotalSeconds(d.offsetS)
    val date = java.time.Instant.ofEpochMilli(d.dayStartMs).atOffset(off).toLocalDate()
    val isTomorrow = date == java.time.Instant.now().atOffset(off).toLocalDate().plusDays(1)
    val name = if (isTomorrow) stringResource(R.string.day_tomorrow)
        else date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
    val word = d.summary ?: stringResource(
        when (d.sky) {
            Sky.Clear -> R.string.sky_word_clear
            Sky.PartlyCloudy -> R.string.sky_word_partly
            Sky.Overcast -> R.string.sky_word_overcast
            Sky.Haze -> R.string.sky_word_haze
            Sky.Drizzle -> R.string.sky_word_drizzle
            Sky.Rain -> R.string.sky_word_rain
            Sky.Thunder -> R.string.sky_word_thunder
            Sky.Snow -> R.string.sky_word_snow
        },
    )
    val chance = d.rainChance?.takeIf { it >= 30 }
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = Hair)
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SkyGlyph(d.sky, true, Modifier, 32.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = OnScene)
                Text(
                    if (chance != null) "$word · ${stringResource(R.string.day_rain_chance, chance)}" else word,
                    style = MaterialTheme.typography.labelMedium, color = if (d.sky == Sky.Rain || d.sky == Sky.Thunder || d.sky == Sky.Drizzle) RainBlue else Soft,
                )
            }
            Text(Fmt.tempInt(d.highC), style = MaterialTheme.typography.titleMedium, color = OnScene)
            Text(Fmt.tempInt(d.lowC), Modifier.padding(start = 12.dp).widthIn(min = 36.dp), style = MaterialTheme.typography.titleMedium, color = Soft)
        }
    }
}

@Composable
private fun SectionTitle(text: String, source: String? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = OnScene)
        if (source != null) Text(source, Modifier.widthIn(max = 158.dp),
            style = MaterialTheme.typography.labelMedium, color = Soft, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

/** One line of key: three labelled bars and a single sentence, instead of three paragraphs. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    Column(Modifier.padding(horizontal = 24.dp)) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LegendItem(Freshness.Live, stringResource(R.string.legend_measured))
            LegendItem(Freshness.Model, stringResource(R.string.legend_estimated))
            LegendItem(Freshness.Stale, stringResource(R.string.legend_stale))
        }
        Text(stringResource(R.string.sheet_legend_note), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, color = Faint)
    }
}

@Composable
private fun LegendItem(f: Freshness, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FreshnessLine(f, Soft, height = 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Soft)
    }
}

private fun distText(km: Double) = when {
    km < 1 -> "${(km * 1000 / 50).roundToInt() * 50} m"
    km < 10 -> "%.1f km".format(km)
    else -> "%.0f km".format(km)
}

private fun readingValue(ctx: android.content.Context, r: Reading): String = when (r.kind) {
    "temp" -> Fmt.tempOne(r.value)
    "uv" -> "%.1f · %s".format(r.value, uvLabel(ctx, uvBand(r.value)))
    "air" -> "${r.value.roundToInt()} · ${airLabel(ctx, AirQuality(r.value.roundToInt(), r.unit, r.source, r.observedAtMs).band())}"
    "rain" -> Fmt.rain(r.value)
    "wind" -> Fmt.wind(r.value)
    else -> "${r.value.roundToInt()} ${r.unit}"
}

/**
 * One reading kind: a summary line (the nearest station's value), and when several stations report,
 * a tap opens them with distance and age. The station behind the hero's number is tagged "Shown above".
 */
@Composable
private fun ReadingGroup(placeId: String, kind: String, rows: List<Reading>, pinned: String?, onPin: (String, String) -> Unit, highlight: String?) {
    val ctx = LocalContext.current
    val now = rememberNow()
    var open by androidx.compose.runtime.saveable.rememberSaveable(placeId, kind) { mutableStateOf(false) }
    val primary = rows.first()
    val multi = rows.size > 1
    val heroKind = kind in HERO_KINDS
    val label = when {
        primary.unit == "PSI" -> "24-hour PSI"
        kind == "air" -> "US AQI · model"
        else -> stringResource(kindRes(kind))
    }
    val value = readingValue(ctx, primary)
    val f = primary.freshness(now)
    val shown = stringResource(R.string.shown_above)
    val hourly = stringResource(R.string.updates_hourly)
    val sub = buildString {
        append(primary.station)
        if (primary.cadenceMin >= 60 && !primary.modelled) { append(" · "); append(hourly) }
        append(" · "); append(ageText(ctx, primary.ageMinutes(now)).replace(' ', '\u00a0'))
    }
    // A tag only where a choice of station exists: "Your pick" once you have chosen one.
    val picked = multi && pinned != null && primary.station == pinned
    val pinLost = pinned != null && rows.none { it.station == pinned }
    val nearest = rows.filter { it.distanceKm != null }.minByOrNull { it.distanceKm!! }
    val yourPick = stringResource(R.string.your_pick)
    val nearestTag = stringResource(R.string.nearest)
    val toggleLabel = if (open) stringResource(R.string.hide_stations) else stringResource(R.string.show_stations, rows.size)
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 0f else 180f, androidx.compose.animation.core.tween(220), label = "chev")

    val requester = remember { BringIntoViewRequester() }
    val calm = app.brolly.ui.scene.rememberReducedMotion()
    val expanded = remember { androidx.compose.animation.core.MutableTransitionState(open && multi) }
    expanded.targetState = open && multi
    var requested by remember { mutableStateOf(false) }
    LaunchedEffect(expanded.isIdle, expanded.currentState, requested) {
        if (requested && expanded.isIdle && expanded.currentState) {
            androidx.compose.runtime.withFrameNanos { }
            requester.bringIntoView()
            requested = false
        }
    }
    val stacked = LocalDensity.current.fontScale > 1.25f
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester).background(if (highlight == kind) Coral.copy(alpha = 0.16f) else Color.Transparent)) {
        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = Hair)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 76.dp)
                .then(if (multi) Modifier.clickable(onClickLabel = toggleLabel) { open = !open; requested = open } else Modifier)
                .semantics(mergeDescendants = true) { contentDescription = "$label $value, $sub, ${f.name}" }
                .padding(start = 24.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FreshnessLine(f, OnScene, height = 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleLarge, color = OnScene)
                if (stacked) Text(value, style = MaterialTheme.typography.titleMedium, color = OnScene)
                if (pinLost) Text("Preferred station unavailable", style = MaterialTheme.typography.labelMedium, color = Soft)
                Text(sub.replace(" · ", " ·\u00a0"), style = MaterialTheme.typography.labelMedium, color = Soft)
                if (picked) ShownTag(yourPick, Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.width(12.dp))
            if (!stacked) Text(value, style = MaterialTheme.typography.titleMedium, color = OnScene)
            if (multi) GlyphIcon(Glyph.ChevronUp, Soft, Modifier.padding(start = 6.dp).graphicsLayer { rotationZ = turn }, 20.dp) else Spacer(Modifier.width(4.dp))
        }
        androidx.compose.animation.AnimatedVisibility(
            visibleState = expanded,
            enter = if (calm) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(260)) + androidx.compose.animation.fadeIn(),
            exit = if (calm) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(200)) + androidx.compose.animation.fadeOut(),
        ) {
            val canPin = kind in setOf("temp", "rain", "humidity", "wind")
            // reordering after a pick cross-fades instead of jumping
            androidx.compose.animation.Crossfade(targetState = rows.map { it.station }, animationSpec = androidx.compose.animation.core.tween(220), label = "stations") { order ->
                val ordered = order.mapNotNull { n -> rows.firstOrNull { it.station == n } }
                Column(Modifier.padding(bottom = 8.dp)) {
                    if (canPin) Text(
                        stringResource(if (pinLost) R.string.pin_lost else R.string.pin_hint),
                        Modifier.padding(start = 44.dp, end = 24.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = Faint,
                    )
                    ordered.forEachIndexed { i, r ->
                        val tag = when {
                            i == 0 && picked -> yourPick
                            i == 0 && heroKind -> shown
                            r === nearest && picked -> nearestTag
                            else -> null
                        }
                        // the first row drives the hero; tapping it again does nothing, tapping another picks it
                        StationRow(ctx, r, now, tag = tag, onPick = if (canPin && i > 0) ({ onPin(kind, r.station) }) else null)
                    }
                    if (canPin && pinned != null) Text(
                        stringResource(R.string.use_nearest),
                        Modifier.padding(start = 44.dp, top = 4.dp).clip(RoundedCornerShape(12.dp))
                            .clickable { onPin(kind, "") }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.labelLarge, color = OnScene,
                    )
                }
            }
        }
        if (open && multi) Spacer(Modifier.navigationBarsPadding().height(12.dp))
    }
}

@Composable
private fun StationRow(ctx: android.content.Context, r: Reading, now: Long, tag: String?, onPick: (() -> Unit)?) {
    val useLabel = stringResource(R.string.pin_action)
    val tagged = tag != null
    val f = r.freshness(now)
    val where = r.distanceKm?.let { distText(it) } ?: r.source
    val sub = "$where · ${ageText(ctx, r.ageMinutes(now))}"
    val value = readingValue(ctx, r)
    Row(
        Modifier.fillMaxWidth()
            .then(if (onPick != null) Modifier.clickable(onClickLabel = useLabel, onClick = onPick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = "${r.station}, $value, $sub${if (tag != null) ", $tag" else ""}, ${f.name}" }
            .padding(start = 44.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FreshnessLine(f, OnScene, height = 30.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(r.station, style = MaterialTheme.typography.titleSmall, color = OnScene, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sub, style = MaterialTheme.typography.labelMedium, color = Soft)
                if (tag != null) ShownTag(tag, Modifier.padding(start = 8.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, color = OnScene)
    }
}

@Composable
private fun ShownTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 1.dp),
        style = MaterialTheme.typography.labelSmall, color = OnScene, maxLines = 1,
    )
}

private class Slot(val label: String?, val h: HourPoint)

/** Hours as columns on the sky: "Now" is the same measured value as the hero, then the model's forecast. */
@Composable
private fun HourStrip(weather: PlaceWeather) {
    val now = rememberNow()
    val ctx = LocalContext.current
    val fmt = android.text.format.DateFormat.getTimeFormat(ctx).apply {
        timeZone = TimeZone.getTimeZone(java.time.ZoneId.of(weather.zone ?: "UTC"))
    }
    val nowLabel = if (now - weather.fetchedAtMs >= 3600000L) "Saved" else stringResource(R.string.sheet_now)
    val slots = listOf(Slot(nowLabel, HourPoint(weather.fetchedAtMs, weather.tempC, weather.rainMmH, weather.sky, weather.isDay))) +
        weather.futureHours(now).map { Slot(null, it) }
    val complete = slots.size == 25 && slots.drop(1).all { it.h.rainKnown }
    val plot = slots.any { it.h.rainMm > 0.0 && (it.label == null || weather.active("rain", now)) }
    LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        items(slots, key = { if (it.label != null) -1L else it.h.timeMs }) { s ->
            val h = s.h
            val isNow = s.label != null
            val rainy = h.rainMm > 0.0 && (!isNow || weather.active("rain", now))
            Row {
                Column(Modifier.width((58 * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        s.label ?: fmt.format(Date(h.timeMs)).lowercase(),
                        style = if (isNow) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                        color = if (isNow) OnScene else Soft,
                    )
                    SkyGlyph(h.sky, h.isDay, Modifier.padding(vertical = 6.dp), 34.dp)
                    Text(Fmt.tempInt(h.tempC), style = MaterialTheme.typography.titleMedium, color = OnScene)
                    if (plot) Box(Modifier.padding(top = 10.dp).height(22.dp), contentAlignment = Alignment.BottomCenter) {
                        val bar = if (rainy) (4f + 18f * (h.rainMm.toFloat() / 4f).coerceAtMost(1f)).dp else 2.dp
                        Box(Modifier.width(8.dp).height(bar).clip(RoundedCornerShape(4.dp)).background(if (rainy) RainBlue else Hair))
                    }
                    if (plot) Text(if (rainy) Fmt.rain(h.rainMm) else if (!isNow && !h.rainKnown) "N/A" else " ", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = RainBlue)
                }
                if (isNow) Box(Modifier.padding(horizontal = 4.dp, vertical = 10.dp).width(1.dp).height(if (plot) 106.dp else 78.dp).background(Hair))
            }
        }
    }
    if (!plot || !complete) Text(
        stringResource(if (complete) R.string.dry_hours else R.string.missing_hours),
        Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
        style = MaterialTheme.typography.bodyMedium, color = Soft)
}
// ---------------------------------------------------------------------------------------

/**
 * Places: everything about your list on one page. It rises over the feed with the current place's sky
 * dimmed behind it (the same layering as the readings), shows each saved place's weather, and lets you open,
 * reorder and remove them, or search to add. Every exit plays the entrance backwards.
 */
@Composable
fun PlacesScreen(
    existing: List<Place>,
    weatherOf: (Place) -> PlaceWeather?,
    backdrop: PlaceWeather?,
    backdropSkyline: app.brolly.ui.scene.Skyline = app.brolly.ui.scene.Skylines.Generic,
    search: SearchState,
    onSubmit: () -> Unit,
    onSearch: (String) -> Unit,
    onPick: (Place) -> Unit,
    onOpen: (Place) -> Unit,
    onMove: (Place, Int) -> Unit,
    onRemove: (Place) -> Unit,
    onRestore: (Place, Int) -> Unit,
    onDismiss: () -> Unit,
    /** Living as the leftmost page of the feed: no entrance, no Done or X, and the sky behind only moves while it is on screen. */
    embedded: Boolean = false,
    active: Boolean = true,
    onOpenSettings: () -> Unit = {},
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    here: app.brolly.data.HereStatus = app.brolly.data.HereStatus.Off,
    onUseHere: () -> Unit = {},
) {
    val query = search.query
    val results = search.results
    val searching = search.searching
    val searchFailed = search.phase == SearchPhase.Failed
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val enter = remember { androidx.compose.animation.core.MutableTransitionState(embedded).apply { targetState = true } }
    var removed by remember { mutableStateOf<Pair<Place, Int>?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val focus = remember { FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val pullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    val closeLabel = stringResource(R.string.action_close)
    val clearSearchLabel = stringResource(R.string.clear_search)

    fun resetSearch() {
        focusManager.clearFocus()
        keyboard?.hide()
        onSearch("")
    }
    androidx.activity.compose.BackHandler(enabled = active && query.isNotEmpty()) { resetSearch() }
    LaunchedEffect(active) {
        if (!active && query.isNotEmpty()) resetSearch()
    }

    fun leave(then: () -> Unit) {
        if (embedded) then()
        else scope.launch { enter.targetState = false; kotlinx.coroutines.delay(240); then() }
    }

    androidx.activity.compose.BackHandler(enabled = enter.targetState && !embedded) { leave(onDismiss) }
    // With a list to manage, the keyboard waits for a tap; a new user with no places gets it straight away.
    LaunchedEffect(Unit) { if (!embedded && existing.size <= 1) { kotlinx.coroutines.delay(280); runCatching { focus.requestFocus() } } }
    LaunchedEffect(removed) { if (removed != null) { kotlinx.coroutines.delay(5000); removed = null } }

    androidx.compose.animation.AnimatedVisibility(
        enter,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
            androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it / 6 },
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)) +
            androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(240)) { it / 6 },
    ) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            if (backdrop != null) {
                app.brolly.ui.scene.SkyScene(
                    sky = backdrop.sky,
                    isDay = backdrop.isDay,
                    rainMmH = backdrop.rainMmH,
                    windKmh = backdrop.windKmh ?: 8.0,
                    hazeLevel = app.brolly.ui.scene.hazeFromAir(backdrop.air?.value),
                    shift = 0f,
                    active = active && query.isBlank(),
                    modifier = Modifier.fillMaxSize(),
                    skyline = backdropSkyline,
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF05060F).copy(alpha = 0.74f), Color(0xFF05060F).copy(alpha = 0.88f))),
                ),
            )
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
                if (embedded) {
                    // the page-dots pill floats at the top; the search field starts below it
                    Spacer(Modifier.size(76.dp))
                } else {
                    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.add_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = OnScene)
                        Box(
                            Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { leave(onDismiss) }
                                .semantics { contentDescription = closeLabel },
                            contentAlignment = Alignment.Center,
                        ) { GlyphIcon(Glyph.Close, OnScene, size = 24.dp) }
                    }
                    Spacer(Modifier.size(14.dp))
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = onSearch,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).focusRequester(focus),
                    placeholder = { Text(stringResource(R.string.add_hint), color = Soft) },
                    leadingIcon = { GlyphIcon(Glyph.Search, Soft) },
                    trailingIcon = {
                        if (query.isNotEmpty()) Box(
                            Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { onSearch("") }
                                .semantics { contentDescription = clearSearchLabel },
                            contentAlignment = Alignment.Center,
                        ) { GlyphIcon(Glyph.Close, Soft, size = 20.dp) }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); onSubmit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedContainerColor = Color.White.copy(alpha = 0.08f), unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                        focusedBorderColor = Coral, unfocusedBorderColor = Hair, cursorColor = Coral,
                    ),
                )
                Spacer(Modifier.size(8.dp))
                androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                    isRefreshing = refreshing && query.isBlank(),
                    onRefresh = { if (query.isBlank()) onRefresh() },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    state = pullState,
                    indicator = {},
                ) {
                    when {
                        query.isBlank() -> LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
                            // Until it is on, "My location" is an offer; once on, it is simply the first of your places.
                            if (here != app.brolly.data.HereStatus.On) item(key = "use-here") { UseHereRow(here, onUseHere) }
                            item {
                                Text(stringResource(R.string.add_yours), Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium, color = OnSceneSoft)
                                if (existing.size > 1) Text(stringResource(if (existing.count { it.id != app.brolly.data.Locator.HERE_ID } > 1) R.string.places_hint else R.string.remove_saved), Modifier.padding(start = 24.dp, bottom = 10.dp), style = MaterialTheme.typography.labelMedium, color = Soft)
                            }
                            items(existing, key = { it.id }) { p ->
                                val i = existing.indexOf(p)
                                SavedRow(
                                    p, weatherOf(p), index = i, count = existing.size,
                                    dragging = draggingId == p.id, dragOffset = dragOffset,
                                    onDragStart = { draggingId = p.id; dragOffset = 0f },
                                    onDrag = { dragOffset = it },
                                    onDragEnd = { draggingId = null; dragOffset = 0f },
                                    onOpen = { leave { onOpen(p) } },
                                    onMove = { by -> onMove(p, by) },
                                    // turning "My location" off is not a removal to undo: the offer row is right there
                                    onRemove = { if (p.id != app.brolly.data.Locator.HERE_ID) removed = p to i; onRemove(p) },
                                    firstMovable = if (existing.firstOrNull()?.id == app.brolly.data.Locator.HERE_ID) 1 else 0,
                                    modifier = if (draggingId == p.id) Modifier else Modifier.animateItem(),
                                )
                            }
                            if (existing.size <= 1) item {
                                Text(stringResource(R.string.add_last), Modifier.padding(start = 24.dp, top = 12.dp), style = MaterialTheme.typography.labelMedium, color = Soft)
                            }
                        }
                        else -> {
                            val local = search.savedMatches(existing)
                            val remote = results.filterNot { result -> existing.any { it.id == result.id } }
                            LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 12.dp)) {
                                if (local.isNotEmpty()) item { SearchHeading(R.string.add_yours) }
                                items(local, key = { it.id }) { p ->
                                    ResultRow(p, saved = true) { resetSearch(); leave { onOpen(p) } }
                                }
                                if (remote.isNotEmpty() && local.isNotEmpty()) item { SearchHeading(R.string.search_other) }
                                items(remote, key = { it.id }) { p ->
                                    ResultRow(p, saved = false) { resetSearch(); leave { onPick(p) } }
                                }
                                when {
                                    query.trim().length < 2 -> item { SearchHint(R.string.search_minimum) }
                                    searching -> item {
                                        Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                                            LoadingIndicator(Modifier.size(32.dp), color = OnScene)
                                        }
                                    }
                                    searchFailed -> item {
                                        SearchHint(R.string.add_offline)
                                        androidx.compose.material3.TextButton(onClick = onSubmit, modifier = Modifier.padding(start = 14.dp)) {
                                            Text(stringResource(R.string.action_retry), color = Coral)
                                        }
                                    }
                                    local.isEmpty() && remote.isEmpty() -> item { SearchHint(R.string.add_empty) }
                                }
                            }
                        }
                    }
                }
                // Settings are rare, so one quiet row, pinned: a long list of places never buries it.
                if (embedded) {
                    HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = Hair)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { resetSearch(); onOpenSettings() }.padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.settings_row), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = OnSceneSoft)
                        GlyphIcon(Glyph.ChevronRight, Soft, size = 20.dp)
                    }
                }
            }
            // Same loader and corner as on a place page: fades in with the pull, stays while refreshing.
            if (embedded && (refreshing || pullState.distanceFraction > 0f)) Box(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 8.dp, end = 16.dp)
                    .graphicsLayer { alpha = if (refreshing) 1f else pullState.distanceFraction.coerceIn(0f, 1f) },
            ) { LoadingIndicator(Modifier.size(44.dp), color = Color.White) }
            // Done sits at the bottom, in thumb reach; the X at the top stays for habit.
            if (!embedded) Box(
                Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(bottom = 16.dp)
                    .heightIn(min = 52.dp).widthIn(min = 140.dp).clip(RoundedCornerShape(26.dp))
                    .background(Color.White.copy(alpha = 0.14f)).clickable { leave(onDismiss) }.padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.action_done), style = MaterialTheme.typography.titleMedium, color = OnScene) }
            // Undo for a removal: five seconds, above Done.
            androidx.compose.animation.AnimatedVisibility(
                removed != null,
                Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = if (embedded) 80.dp else 84.dp),
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 2 },
                exit = androidx.compose.animation.fadeOut(),
            ) {
                val last = removed
                androidx.compose.material3.Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF1A2142), shadowElevation = 6.dp) {
                    Row(Modifier.padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.removed_msg, last?.first?.name ?: ""),
                            Modifier.weight(1f, fill = false).padding(vertical = 14.dp),
                            style = MaterialTheme.typography.bodyMedium, color = OnScene, maxLines = 1,
                        )
                        Box(
                            Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                                .clickable { last?.let { (p, i) -> onRestore(p, i) }; removed = null }.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(stringResource(R.string.action_undo), style = MaterialTheme.typography.labelLarge, color = Coral) }
                    }
                }
            }
        }
    }
}

/**
 * A saved place. Tap opens it. Drag the grip (left) to reorder. Swipe left to remove (Undo follows).
 * Screen readers get the same three things as actions on the row.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SavedRow(
    p: Place,
    w: PlaceWeather?,
    index: Int,
    count: Int,
    dragging: Boolean,
    dragOffset: Float,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onOpen: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    /** Lowest index a place may move to; "My location" holds slot 0, so it is 1 when it is on. */
    firstMovable: Int = 0,
    modifier: Modifier = Modifier,
) {
    val isHere = p.id == app.brolly.data.Locator.HERE_ID
    val openLabel = stringResource(R.string.open_place, p.name)
    val upLabel = stringResource(R.string.move_up, p.name)
    val downLabel = stringResource(R.string.move_down, p.name)
    val removeLabel = stringResource(R.string.remove_place, p.name)
    val gripLabel = stringResource(R.string.reorder_handle, p.name)
    val canRemove = count > 1
    val currentIndex by androidx.compose.runtime.rememberUpdatedState(index)
    val currentCount by androidx.compose.runtime.rememberUpdatedState(count)
    val currentFirst by androidx.compose.runtime.rememberUpdatedState(firstMovable)
    val move by androidx.compose.runtime.rememberUpdatedState(onMove)
    var rowPx by remember { mutableStateOf(0f) }
    var offset by remember { mutableStateOf(0f) }

    val swipe = androidx.compose.material3.rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            if (v == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart && canRemove) { onRemove(); true } else false
        },
    )

    Column(
        modifier.fillMaxWidth()
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer { translationY = if (dragging) dragOffset else 0f; if (dragging) { scaleX = 1.02f; scaleY = 1.02f } }
            .semantics {
                customActions = buildList {
                    if (!isHere && index > firstMovable) add(CustomAccessibilityAction(upLabel) { onMove(-1); true })
                    if (!isHere && index < count - 1) add(CustomAccessibilityAction(downLabel) { onMove(1); true })
                    if (canRemove) add(CustomAccessibilityAction(removeLabel) { onRemove(); true })
                }
            },
    ) {
        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = Hair)
        androidx.compose.material3.SwipeToDismissBox(
            state = swipe,
            enableDismissFromStartToEnd = false,
            enableDismissFromEndToStart = canRemove,
            backgroundContent = {
                if (swipe.dismissDirection == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart) {
                    Box(Modifier.fillMaxSize().background(Coral.copy(alpha = 0.22f)).padding(end = 28.dp), contentAlignment = Alignment.CenterEnd) {
                        Text(stringResource(R.string.action_remove), style = MaterialTheme.typography.labelLarge, color = Coral)
                    }
                }
            },
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = RowHeight).onSizeChanged { rowPx = it.height.toFloat() }
                    .background(if (dragging) Color(0xFF1C2344) else Color.Transparent)
                    .clickable(onClickLabel = openLabel, onClick = onOpen)
                    .padding(start = 8.dp, end = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isHere) Box(Modifier.size(width = 48.dp, height = RowHeight), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.Pin, Coral, size = 24.dp)
                } else if (count - firstMovable > 1) Box(
                    Modifier.size(width = 48.dp, height = RowHeight)
                        .semantics { contentDescription = gripLabel }
                        .pointerInput(p.id) {
                            detectVerticalDragGestures(
                                onDragStart = { offset = 0f; onDragStart() },
                                onDragEnd = { offset = 0f; onDragEnd() },
                                onDragCancel = { offset = 0f; onDragEnd() },
                            ) { change, amount ->
                                change.consume()
                                offset += amount
                                // Crossing half a row swaps with the neighbour; the finger stays on the row.
                                if (offset > rowPx / 2 && currentIndex < currentCount - 1) { move(1); offset -= rowPx }
                                else if (offset < -rowPx / 2 && currentIndex > currentFirst) { move(-1); offset += rowPx }
                                onDrag(offset)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { GlyphIcon(Glyph.Grip, Soft, size = 24.dp) } else Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleLarge, color = OnScene, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    val sub = listOfNotNull(stringResource(R.string.here_label).takeIf { isHere && p.region != "Last known location" }, p.region, p.country).filter { it.isNotBlank() }.joinToString(", ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = Soft, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    val rowNow = rememberNow()
                    w?.air?.takeIf { it.value > 100 && w.active("air", rowNow) }?.let {
                        Text(airLabel(LocalContext.current, it.band()).replaceFirstChar { c -> c.uppercase() } + " · " + it.scale + " " + it.value,
                            style = MaterialTheme.typography.labelMedium, color = Color(0xFFFF997C))
                    }
                }
                if (w != null) Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    SkyGlyph(w.sky, w.isDay, Modifier, 28.dp)
                    Text(Fmt.tempInt(w.tempC), style = MaterialTheme.typography.titleMedium, color = OnScene)
                }
            }
        }
    }
}

private val RowHeight = 84.dp

/** The offer to follow the phone. Asks for permission only when tapped, and says why it may not have worked. */
@Composable
private fun UseHereRow(status: app.brolly.data.HereStatus, onClick: () -> Unit) {
    val busy = status == app.brolly.data.HereStatus.Locating
    val sub = stringResource(
        when (status) {
            app.brolly.data.HereStatus.Locating -> R.string.here_locating
            app.brolly.data.HereStatus.Denied -> R.string.here_denied
            app.brolly.data.HereStatus.Unavailable -> R.string.here_unavailable
            else -> R.string.here_use_sub
        },
    )
    val title = stringResource(R.string.here_use)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(enabled = !busy, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = "$title. $sub" }
                .padding(start = 8.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.Pin, Coral, size = 24.dp) }
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = OnScene)
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = Soft)
            }
            if (busy) LoadingIndicator(Modifier.size(32.dp), color = Color.White)
        }
    }
}
/** A search result: tap to add it, or to open it if it's already yours (marked "Added"). */
@Composable
private fun SearchHeading(label: Int) {
    Text(stringResource(label), Modifier.padding(horizontal = 24.dp, vertical = 12.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium, color = OnSceneSoft)
}

@Composable
private fun SearchHint(label: Int) {
    Text(stringResource(label), Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium, color = Soft)
}

@Composable
internal fun ResultRow(p: Place, saved: Boolean, onClick: () -> Unit) {
    val sub = listOf(p.region, p.country).filter { it.isNotBlank() }.joinToString(", ")
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = Hair)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleLarge, color = OnScene, maxLines = 1)
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = Soft, maxLines = 1)
            }
            Text(
                stringResource(if (saved) R.string.result_added else R.string.result_add),
                style = MaterialTheme.typography.labelLarge, color = if (saved) Soft else Coral,
            )
        }
    }
}
