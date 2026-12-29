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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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

internal fun shortPeriod(label: Int) = when (label) {
    R.string.outlook_morning, R.string.outlook_tomorrow_morning -> R.string.period_morning
    R.string.outlook_afternoon, R.string.outlook_tomorrow_afternoon -> R.string.period_afternoon
    R.string.outlook_tomorrow_night -> R.string.period_night
    else -> label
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

private class RegionalCard(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val sky: Sky?,
    val day: Boolean,
    val condition: String,
    val wet: Boolean,
    val active: Boolean,
)

@Composable
private fun RegionalStrip(w: PlaceWeather, periods: List<OutlookPeriod>, now: Long) {
    val ctx = LocalContext.current
    val hasNowcast = w.hasFreshNowcast(now) && !w.nowcastText.isNullOrBlank()
    val cards = buildList {
        if (hasNowcast) {
            val raw = requireNotNull(w.nowcastText)
            val condition = raw.substringBefore(" (").lowercase().replaceFirstChar { it.uppercase() }
            add(RegionalCard(
                key = "nowcast",
                title = stringResource(R.string.sheet_now),
                subtitle = stringResource(R.string.until_time, clock(ctx, "Asia/Singapore", w.nowcastEnd)),
                sky = Singapore.skyFromForecast(raw),
                day = w.isDay,
                condition = condition,
                wet = Singapore.isWet(raw),
                active = true,
            ))
        }
        periods.forEach { period ->
            val label = period.label(now)
            val name = stringResource(if (period.startsTomorrow(now)) label else shortPeriod(label))
            val condition = period.text.substringBefore(" (").lowercase().replaceFirstChar { it.uppercase() }
            add(RegionalCard(
                key = "${period.startMs}-${period.endMs}",
                title = name,
                sky = Singapore.skyFromForecast(period.text),
                day = period.daylight(now),
                condition = condition,
                wet = period.wet,
                active = !hasNowcast && now in period.startMs until period.endMs,
            ))
        }
    }
    if (cards.isEmpty()) return
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val state = rememberLazyListState()
        val width = if (cards.size <= 3 && fontScale <= 1.15f) {
            maxWidth / cards.size
        } else {
            val fullColumns = ((maxWidth / (96.dp * fontScale)) - .45f).toInt().coerceIn(2, 3)
            maxWidth / (fullColumns + .45f)
        }
        val labelMinHeight = 34.dp * fontScale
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
            itemsIndexed(cards, key = { _, card -> card.key }) { _, card ->
                Column(
                    Modifier.width(width).clip(RoundedCornerShape(16.dp))
                        .background(if (card.active) OnScene.copy(alpha = .08f) else Color.Transparent)
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top,
                ) {
                    Box(Modifier.fillMaxWidth().heightIn(min = labelMinHeight), contentAlignment = Alignment.BottomCenter) {
                        val headerText = if (card.subtitle != null) "${card.title}\n${card.subtitle}" else card.title
                        Text(
                            headerText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (card.active) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (card.active) OnScene else Soft,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                    Box(Modifier.padding(vertical = 8.dp).size(32.dp), contentAlignment = Alignment.Center) {
                        card.sky?.let { SkyGlyph(it, card.day, size = 32.dp) }
                    }
                    Text(
                        card.condition,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (card.active) OnScene else Soft,
                        minLines = 2,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
private fun ForecastToggle(hourly: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.selectableGroup().clip(CircleShape).background(OnScene.copy(alpha = .07f)).padding(4.dp)) {
        for (isHour in listOf(false, true)) {
            val selected = hourly == isHour
            Text(if (isHour) stringResource(R.string.forecast_hourly) else stringResource(R.string.forecast_regional),
                Modifier.clip(CircleShape).background(OnScene.copy(alpha = if (selected) .24f else 0f))
                    .selectable(selected, role = Role.Tab) { onChange(isHour) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                style = MaterialTheme.typography.labelLarge,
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
                val time = if (!saved && index == 0) stringResource(R.string.sheet_now) else clock(ctx, zone, hour.timeMs)
                val chance = hour.rainChance?.let { stringResource(R.string.precip_chance, it) }
                    ?: stringResource(R.string.chance_unknown)
                val description = stringResource(R.string.hour_description, time, stringResource(skyWordRes(hour.sky)),
                    Fmt.tempInt(hour.tempC), chance)
                Column(
                    Modifier.clearAndSetSemantics { contentDescription = description }.width(width).clip(RoundedCornerShape(16.dp))
                        .background(if (!saved && index == 0) OnScene.copy(alpha = .08f) else Color.Transparent)
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(time,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (!saved && index == 0) FontWeight.SemiBold else FontWeight.Normal),
                        color = if (!saved && index == 0) OnScene else Soft)
                    SkyGlyph(hour.sky, hour.isDay, Modifier.padding(vertical = 8.dp), 32.dp)
                    Text(Fmt.tempInt(hour.tempC), style = MaterialTheme.typography.labelLarge, color = OnScene)
                    Text(hour.rainChance?.let { "$it%" } ?: "–", style = MaterialTheme.typography.labelMedium, color = Coral)
                }
            }
        }
    }
}

internal fun clock(c: Context, zone: String?, time: Long) =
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
        return c.getString(R.string.snow_now) to if (rain?.modelled == true) c.getString(R.string.snow_model) else c.getString(R.string.snow_falling)
    }
    if (w.active("rain", now) && w.rainMmH >= .1) {
        val detail = if (rain?.freshness(now) == Freshness.Delayed)
            c.getString(R.string.rain_observed, ageText(c, rain.ageMinutes(now)))
        else if (rain?.modelled == true) c.getString(R.string.rain_model) else c.getString(R.string.rain_falling)
        return c.getString(R.string.take_brolly) to detail
    }
    if (periods.isNotEmpty() && w.hasFreshNowcast(now)) {
        val local = w.nowcastText
        if (local != null && Singapore.isWet(local)) return c.getString(R.string.take_brolly) to
            c.getString(R.string.nowcast_window, local.substringBefore(" ("), clock(c, "Asia/Singapore", w.nowcastEnd))
        val wet = periods.firstOrNull { it.wet }
        if (wet != null) return (if (wet.startMs > now) c.getString(R.string.pack_brolly) else c.getString(R.string.take_brolly)) to
            c.getString(R.string.regional_summary, wet.text.substringBefore(" (").lowercase().replaceFirstChar { it.uppercase() }, c.getString(wet.label(now)).lowercase())
        return c.getString(R.string.no_brolly) to c.getString(R.string.regional_dry)
    }
    if (hours.isEmpty())
        return c.getString(R.string.forecast_unavailable) to c.getString(R.string.last_update, ageText(c, ((now - w.fetchedAtMs) / 60000).toInt()))
    // Prefer the first likely shower over a lower-risk hour earlier in the day.
    val likely = hours.firstOrNull { (it.rainChance ?: 0) >= 60 || (it.rainChance == null && it.rainMm >= .2) }
    val wet = likely ?: hours.firstOrNull { (it.rainChance ?: 0) >= 30 }
    if (wet != null) {
        val snow = wet.sky == Sky.Snow
        val title = when {
            wet.sky == Sky.Snow && likely != null -> c.getString(R.string.snow_coming)
            wet.sky == Sky.Snow -> c.getString(R.string.snow_possible)
            likely != null -> c.getString(R.string.take_brolly)
            else -> c.getString(R.string.consider_brolly)
        }
        val current = wet.timeMs == now
        val detail = when {
            snow && likely != null -> if (current) R.string.snow_likely_hour else R.string.snow_likely_around
            snow -> if (current) R.string.snow_possible_hour else R.string.snow_possible_around
            likely != null -> if (current) R.string.rain_likely_hour else R.string.rain_likely_around
            else -> if (current) R.string.rain_possible_hour else R.string.rain_possible_around
        }
        return title to if (current) c.getString(detail) else c.getString(detail, clock(c, w.zone, wet.timeMs))
    }
    if (hours.size < 6 || hours.any { it.rainChance == null })
        return c.getString(R.string.chances_unavailable) to c.getString(R.string.check_latest)
    return c.getString(R.string.no_brolly) to c.getString(R.string.low_chance)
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
            val urgentNow = title == stringResource(R.string.take_brolly)
            GlyphIcon(Glyph.Umbrella, if (urgentNow) Coral else OnSceneSoft, Modifier.padding(end = 12.dp), 28.dp)
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, color = OnScene)
                Text(detail, style = MaterialTheme.typography.bodyMedium.copy(
                    lineBreak = androidx.compose.ui.text.style.LineBreak.Heading), color = if (urgentNow) Coral else Soft)
            }
        }
        if (periods.isEmpty() && hours.isEmpty()) return@Column
        Row(Modifier.padding(top = if (saved) 16.dp else 0.dp, bottom = 12.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.Center) {
                val heading = when {
                    !hourly -> if (periods.any { it.startsTomorrow(now) }) stringResource(R.string.forecast_outlook) else stringResource(R.string.forecast_today)
                    saved -> stringResource(R.string.upcoming_hours)
                    hours.size == 24 && periods.isNotEmpty() -> stringResource(R.string.hours_24)
                    hours.size == 24 -> stringResource(R.string.sheet_next_24)
                    hours.size == 1 -> stringResource(R.string.current_hour)
                    else -> stringResource(R.string.next_hours, hours.size)
                }
                Text(heading, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = OnScene)
                Text(if (hourly) "· Open-Meteo" else "· NEA", Modifier.padding(start = 8.dp).alignByBaseline(),
                    style = MaterialTheme.typography.labelMedium, color = Soft)
            }
            if (periods.isNotEmpty() && hours.isNotEmpty()) {
                ForecastToggle(hourly) { preferHourly = it }
            }
        }
        if (hourly) {
            HourlyStrip(hours, w.zone, saved)
            Text(stringResource(if (hours.any { it.sky == Sky.Snow }) R.string.hourly_precip else R.string.hourly_chance),
                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, color = Soft)
        } else RegionalStrip(w, periods, now)
    }
}
