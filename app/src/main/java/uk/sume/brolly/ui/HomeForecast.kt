package uk.sume.brolly.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import uk.sume.brolly.R
import uk.sume.brolly.data.*
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.TimeZone

internal class ForecastRequest(val hourly: Boolean)

private val singaporeZone = ZoneId.of("Asia/Singapore")

private fun OutlookPeriod.startsTomorrow(now: Long) =
    Instant.ofEpochMilli(startMs).atZone(singaporeZone).toLocalDate() >
        Instant.ofEpochMilli(now).atZone(singaporeZone).toLocalDate()

internal fun OutlookPeriod.label(now: Long): Int {
    val tomorrow = startsTomorrow(now)
    return when (Instant.ofEpochMilli(startMs).atZone(singaporeZone).hour) {
        in 0..4 -> R.string.outlook_overnight
        in 5..11 -> if (tomorrow) R.string.outlook_tomorrow_morning else R.string.outlook_morning
        in 12..17 -> if (tomorrow) R.string.outlook_tomorrow_afternoon else R.string.outlook_afternoon
        else -> if (tomorrow) R.string.outlook_tomorrow_night else R.string.outlook_night
    }
}

internal fun OutlookPeriod.daylight(now: Long): Boolean = when {
    text.contains("(Night)", ignoreCase = true) -> false
    text.contains("(Day)", ignoreCase = true) -> true
    else -> when (label(now)) {
        R.string.outlook_morning, R.string.outlook_afternoon,
        R.string.outlook_tomorrow_morning, R.string.outlook_tomorrow_afternoon -> true
        else -> false
    }
}

@Composable
private fun RegionalStrip(periods: List<OutlookPeriod>, now: Long) {
    Row(Modifier.fillMaxWidth().heightIn(min = 104.dp).height(IntrinsicSize.Max)) {
        periods.forEach { period ->
            val label = period.label(now)
            val day = period.daylight(now)
            val active = now in period.startMs until period.endMs
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                    .background(if (active) OnScene.copy(alpha = .08f) else Color.Transparent)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val name = stringResource(label).removePrefix("This ").replaceFirstChar { it.uppercase() }
                Text(name, style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                    color = if (active) OnScene else Soft, textAlign = TextAlign.Center)
                Box(Modifier.padding(vertical = 8.dp).size(32.dp)) {
                    Singapore.skyFromForecast(period.text)?.let { SkyGlyph(it, day, size = 32.dp) }
                }
                val condition = period.text.substringBefore(" (").lowercase().replaceFirstChar { it.uppercase() }
                Text(condition, Modifier.padding(horizontal = 8.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, color = if (period.wet) RainBlue else OnScene)
            }
        }
    }
}

@Composable
private fun ForecastToggle(hourly: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.selectableGroup().clip(CircleShape).background(OnScene.copy(alpha = .07f)).padding(3.dp)) {
        for (isHour in listOf(false, true)) {
            val selected = hourly == isHour
            Text(if (isHour) "Hourly" else "Regional",
                Modifier.clip(CircleShape).background(OnScene.copy(alpha = if (selected) .24f else 0f))
                    .selectable(selected, role = Role.Tab) { onChange(isHour) }
                    .padding(horizontal = 13.dp, vertical = 13.dp),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                color = if (selected) OnScene else Soft)
        }
    }
}

@Composable
private fun HourlyStrip(hours: List<HourPoint>, zone: String?, saved: Boolean) {
    val ctx = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 104.dp)) {
        val state = rememberLazyListState()
        // Leave a partial column visible even when larger text needs wider slots.
        val fullColumns = ((maxWidth / (52.dp * LocalDensity.current.fontScale)) - .5f).toInt().coerceIn(1, 5)
        val width = maxWidth / (fullColumns + .5f)
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxWidth()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    val fade = 20.dp.toPx()
                    if (if (rtl) state.canScrollForward else state.canScrollBackward) {
                        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = fade),
                            blendMode = BlendMode.DstIn)
                    }
                    if (if (rtl) state.canScrollBackward else state.canScrollForward) {
                        drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - fade),
                            blendMode = BlendMode.DstIn)
                    }
                },
        ) {
            itemsIndexed(hours, key = { index, h -> if (!saved && index == 0) -1L else h.timeMs }) { index, hour ->
                Column(
                    Modifier.width(width).clip(RoundedCornerShape(16.dp))
                        .background(if (!saved && index == 0) OnScene.copy(alpha = .08f) else Color.Transparent)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(if (!saved && index == 0) stringResource(R.string.sheet_now) else clock(ctx, zone, hour.timeMs),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (!saved && index == 0) FontWeight.Bold else FontWeight.Medium),
                        color = if (!saved && index == 0) OnScene else Soft)
                    SkyGlyph(hour.sky, hour.isDay, Modifier.padding(vertical = 8.dp), 32.dp)
                    Text(Fmt.tempInt(hour.tempC), style = MaterialTheme.typography.labelLarge, color = OnScene)
                    Text(hour.rainChance?.let { "$it%" } ?: "–", style = MaterialTheme.typography.labelMedium, color = RainBlue)
                }
            }
        }
    }
}

private fun clock(c: Context, zone: String?, time: Long) =
    android.text.format.DateFormat.getTimeFormat(c).apply {
        timeZone = TimeZone.getTimeZone(zone ?: "UTC")
    }.format(Date(time))

internal fun PlaceWeather.homeHours(now: Long): List<HourPoint> {
    val future = futureHours(now)
    if (future.isEmpty() || future.first().timeMs - now > 3_600_000L) return emptyList()
    val current = hours.lastOrNull { it.timeMs <= now }
    val chance = if (current == null) currentChance else current.rainChance
    return listOf(HourPoint(now, tempC, rainMmH, sky, isDay, rainChance = chance)) + future.take(23)
}

internal fun advice(c: Context, w: PlaceWeather, now: Long, periods: List<OutlookPeriod>, hours: List<HourPoint>): Pair<String, String>? {
    if (now - w.fetchedAtMs >= 3_600_000L) return null
    val rain = w.readings.firstOrNull { it.kind == "rain" }
    if (w.active("rain", now) && w.rainMmH >= .1 && w.sky == Sky.Snow) {
        return "Snowing now" to if (rain?.modelled == true) "Snow forecast now." else "Snow is falling now."
    }
    if (w.active("rain", now) && w.rainMmH >= .1) {
        val detail = if (rain?.freshness(now) == Freshness.Delayed)
            c.getString(R.string.rain_observed, ageText(c, rain.ageMinutes(now)))
        else if (rain?.modelled == true) "Rain forecast now." else "Raining now."
        return "Take a brolly" to detail
    }
    if (periods.isNotEmpty() && w.hasFreshNowcast(now)) {
        val local = w.nowcastText
        if (local != null && Singapore.isWet(local)) return "Take a brolly" to
            local.substringBefore(" (") + " possible until " + clock(c, "Asia/Singapore", w.nowcastEnd) + "."
        val wet = periods.firstOrNull { it.wet }
        if (wet != null) return (if (wet.startMs > now) "Pack a brolly for later" else "Take a brolly") to
            wet.text.substringBefore(" (").lowercase().replaceFirstChar { it.uppercase() } + " " + c.getString(wet.label(now)).lowercase() + "."
        return "No brolly needed for now" to "No rain in the regional outlook."
    }
    if (hours.isEmpty())
        return "Forecast unavailable" to "Last update " + ageText(c, ((now - w.fetchedAtMs) / 60000).toInt()) + "."
    // Prefer the first likely shower over a lower-risk hour earlier in the day.
    val likely = hours.firstOrNull { (it.rainChance ?: 0) >= 60 || (it.rainChance == null && it.rainMm >= .2) }
    val wet = likely ?: hours.firstOrNull { (it.rainChance ?: 0) >= 30 }
    if (wet != null) {
        val whenText = if (wet.timeMs == now) "this hour" else "around " + clock(c, w.zone, wet.timeMs)
        val kind = if (wet.sky == Sky.Snow) "Snow" else "Rain"
        val title = when {
            wet.sky == Sky.Snow && likely != null -> "Snow on the way"
            wet.sky == Sky.Snow -> "Snow possible"
            likely != null -> "Take a brolly"
            else -> "Consider a brolly"
        }
        return title to
            kind + (if (likely != null) " likely " else " possible ") + whenText + "."
    }
    if (hours.size < 6 || hours.any { it.rainChance == null })
        return "Rain chances unavailable" to "Check the latest forecast."
    return "No brolly needed for now" to "Low chance of rain over the next 6 hours."
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeForecast(w: PlaceWeather, now: Long, forecastRequest: ForecastRequest? = null) {
    val ctx = LocalContext.current
    val periods = w.regionalPeriods(now)
    val saved = now - w.fetchedAtMs >= 3_600_000L
    val hours = if (saved) w.futureHours(now) else w.homeHours(now)
    var preferHourly by rememberSaveable(w.placeId) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(forecastRequest) {
        if (forecastRequest != null) preferHourly = forecastRequest.hourly
    }
    val hourly = periods.isEmpty() || (preferHourly && hours.isNotEmpty())
    // Viewing model hours leaves the local NEA recommendation in place.
    val recommendation = advice(ctx, w, now, periods, hours.take(6))
    Column(Modifier.padding(end = 24.dp)) {
        if (recommendation != null) Row(Modifier.padding(top = 16.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            val (title, detail) = recommendation
            GlyphIcon(Glyph.Umbrella, RainBlue, Modifier.padding(end = 12.dp), 36.dp)
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, color = OnScene)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = RainBlue)
            }
        }
        if (periods.isEmpty() && hours.isEmpty()) return@Column
        Row(Modifier.padding(top = if (saved) 16.dp else 0.dp, bottom = 12.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f).padding(end = 6.dp), verticalArrangement = Arrangement.Center) {
                val heading = when {
                    !hourly -> if (periods.any { it.startsTomorrow(now) }) "Outlook" else "Today"
                    saved -> "Upcoming hours"
                    hours.size == 24 && periods.isNotEmpty() -> "24 hours"
                    hours.size == 24 -> stringResource(R.string.sheet_next_24)
                    hours.size == 1 -> "This hour"
                    else -> "Next ${hours.size} hours"
                }
                Text(heading, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold, fontSize = 18.sp), color = OnScene)
                Text(if (hourly) "· Open-Meteo" else "· NEA", Modifier.padding(start = 6.dp).alignByBaseline(),
                    style = MaterialTheme.typography.labelMedium, color = Soft)
            }
            if (periods.isNotEmpty() && hours.isNotEmpty()) {
                ForecastToggle(hourly) { preferHourly = it }
            }
        }
        if (hourly) HourlyStrip(hours, w.zone, saved) else RegionalStrip(periods, now)
    }
}
