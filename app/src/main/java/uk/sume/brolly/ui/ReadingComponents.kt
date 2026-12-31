package uk.sume.brolly.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import uk.sume.brolly.data.*
import uk.sume.brolly.R
import androidx.compose.ui.res.stringResource
import kotlin.math.roundToInt

@Composable
internal fun InfoButton(label: String, click: () -> Unit) {
    IconButton(onClick = click, modifier = Modifier.semantics { contentDescription = label }) {
        InfoMark()
    }
}

@Composable
private fun InfoMark() {
    Canvas(Modifier.size(18.dp)) {
        val stroke = size.minDimension * 0.085f
        drawCircle(Soft, size.width * .44f, style = Stroke(stroke))
        drawCircle(Soft, stroke * 0.58f, Offset(center.x, size.height * .30f))
        drawLine(Soft, Offset(center.x, size.height * .46f), Offset(center.x, size.height * .70f), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun RangeHelp(days: List<DayPoint>, low: Double, high: Double, close: () -> Unit) {
    InfoSheet(stringResource(R.string.temperature_range), close) {
        val progress = remember { androidx.compose.animation.core.Animatable(0f) }
        val calm = uk.sume.brolly.ui.scene.rememberReducedMotion()
        LaunchedEffect(calm) {
            if (!calm) progress.animateTo(1f, tween(480))
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            days.take(3).forEach { day ->
                val date = java.time.Instant.ofEpochMilli(day.dayStartMs)
                    .atOffset(java.time.ZoneOffset.ofTotalSeconds(day.offsetS))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, androidx.compose.ui.platform.LocalConfiguration.current.locales[0]),
                        Modifier.widthIn(min = 52.dp), style = MaterialTheme.typography.titleSmall, color = OnScene)
                    Text(Fmt.tempInt(day.lowC), Modifier.width(52.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End, style = MaterialTheme.typography.titleMedium, color = Soft)
                    TemperatureTrack(day, low, high, Modifier.weight(1f).padding(horizontal = 12.dp).height(6.dp),
                        if (calm) 1f else progress.value)
                    Text(Fmt.tempInt(day.highC), Modifier.width(52.dp), style = MaterialTheme.typography.titleMedium, color = OnScene)
                }
            }
        }
        HorizontalDivider(color = Hair)
        Explanation(stringResource(R.string.range_all), stringResource(R.string.range_all_note, Fmt.tempInt(low), Fmt.tempInt(high))) {
            RangeKey(Soft.copy(alpha = .55f))
        }
        Explanation(stringResource(R.string.one_day), stringResource(R.string.one_day_note)) {
            RangeKey(Coral)
        }
    }
}

@Composable
internal fun TemperatureTrack(day: DayPoint, low: Double, high: Double, modifier: Modifier, progress: Float = 1f) {
    Canvas(modifier) {
        drawTemperatureTrack(day, low, high, progress)
    }
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTemperatureTrack(
    day: DayPoint, low: Double, high: Double, progress: Float = 1f,
) {
    val span = high - low
    val radius = size.height / 2
    fun x(temp: Double) = if (span <= 0) center.x else
        radius + (size.width - size.height) * ((temp - low) / span).toFloat().coerceIn(0f, 1f)
    val start = x(day.lowC)
    drawLine(Soft.copy(alpha = .24f), Offset(radius, center.y), Offset(size.width - radius, center.y),
        size.height, StrokeCap.Round)
    drawLine(Coral, Offset(start, center.y), Offset(start + (x(day.highC) - start) * progress, center.y),
        size.height, StrokeCap.Round)
}

@Composable
private fun RangeKey(color: Color) {
    Box(Modifier.size(24.dp, 5.dp).background(color, RoundedCornerShape(3.dp)))
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InfoSheet(title: String, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = close, containerColor = Sheet,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Soft.copy(alpha = .45f)) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text(title, Modifier.semantics { heading() }, color = OnScene, style = MaterialTheme.typography.titleLarge)
            body()
        }
    }
}

@Composable
private fun Explanation(title: String, detail: String, icon: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { icon() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = OnScene)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = Soft)
        }
    }
}

@Composable
internal fun ReadingsInfo(readings: List<Reading>, showSources: Boolean, onChange: (Boolean) -> Unit) {
    var show by remember { mutableStateOf(false) }
    InfoButton(stringResource(R.string.about_readings)) { show = true }
    if (show) InfoSheet(stringResource(R.string.about_readings), { show = false }) {
        Row(Modifier.fillMaxWidth().toggleable(showSources, role = Role.Switch, onValueChange = onChange),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.show_sources), Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium, color = OnScene)
            Switch(checked = showSources, onCheckedChange = null, colors = SwitchDefaults.colors(
                checkedTrackColor = Coral, checkedThumbColor = Ink, uncheckedTrackColor = Sheet, uncheckedThumbColor = Soft))
        }
        HorizontalDivider(color = Hair)
        Explanation(stringResource(R.string.legend_measured), stringResource(R.string.measured_note)) { StatusIcon(Freshness.Live) }
        Explanation(stringResource(R.string.legend_estimated), stringResource(R.string.estimated_note)) { StatusIcon(Freshness.Model) }
        Explanation(stringResource(R.string.legend_delayed), stringResource(R.string.delayed_note)) { StatusIcon(Freshness.Delayed) }
        Explanation(stringResource(R.string.legend_stale), stringResource(R.string.stale_note)) { StatusIcon(Freshness.Stale) }
        val sources = readings.map { it.source }.filter { it.isNotBlank() }.distinct()
        if (sources.isNotEmpty()) {
            HorizontalDivider(color = Hair)
            Text(androidx.compose.ui.res.stringResource(uk.sume.brolly.R.string.sheet_sources, sources.joinToString(stringResource(R.string.source_separator))),
                style = MaterialTheme.typography.labelLarge, color = Soft)
        }
    }
}

@Composable
internal fun StatusIcon(status: Freshness, diameter: Dp = 22.dp) {
    val color = when (status) {
        Freshness.Live -> OnScene
        Freshness.Model, Freshness.Delayed -> Soft
        Freshness.Stale -> Faint
    }
    Canvas(Modifier.size(diameter)) {
        val unit = size.width / 22f
        val stroke = 1.7f * unit
        val dash = if (status == Freshness.Model) PathEffect.dashPathEffect(floatArrayOf(4f * unit, 3f * unit)) else null
        drawCircle(color, size.width * .43f, style = Stroke(stroke, pathEffect = dash))
        when (status) {
            Freshness.Live -> drawCircle(color, 3f * unit)
            Freshness.Model -> Unit
            Freshness.Delayed -> {
                drawLine(color, center, center - Offset(0f, 5f * unit), stroke, StrokeCap.Round)
                drawLine(color, center, center + Offset(3f * unit, 2f * unit), stroke, StrokeCap.Round)
            }
            Freshness.Stale -> drawLine(color, center - Offset(4f * unit, 0f), center + Offset(4f * unit, 0f), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun MetricIcon(kind: String, modifier: Modifier = Modifier, tint: Color = Soft) {
    Canvas(modifier.size(20.dp)) {
        val u = size.width / 24
        val pen = Stroke(1.8f*u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x: Int, y: Int, a: Int, b: Int) =
            drawLine(tint, Offset(x*u,y*u), Offset(a*u,b*u), pen.width, StrokeCap.Round)
        fun path(block: Path.() -> Unit) = drawPath(Path().apply(block), tint, style = pen)
        when (kind) {
            "uv" -> {
                drawCircle(tint, 4.5f*u, style = pen)
                repeat(8) { rotate(it*45f) { line(12,2,12,4) } }
            }
            "humidity" -> path {
                moveTo(12*u,2*u)
                cubicTo(9*u,6*u,5*u,10*u,5*u,15*u)
                cubicTo(5*u,24*u,19*u,24*u,19*u,15*u)
                cubicTo(19*u,10*u,15*u,6*u,12*u,2*u)
                moveTo(8*u,15*u); quadraticTo(8*u,17*u,10*u,18*u)
            }
            "temp" -> {
                path {
                    moveTo(9*u,13*u); lineTo(9*u,5*u)
                    cubicTo(9*u,u,15*u,u,15*u,5*u); lineTo(15*u,13*u)
                    cubicTo(21*u,19*u,12*u,25*u,8*u,20*u)
                    quadraticTo(5*u,16*u,9*u,13*u)
                }
                line(12,9,12,17); drawCircle(tint,2*u,Offset(12*u,17*u))
            }
            "rain" -> {
                path {
                    moveTo(6*u,14*u); cubicTo(u,14*u,u,7*u,6*u,7*u)
                    cubicTo(8*u,u,16*u,u,18*u,7*u)
                    cubicTo(23*u,7*u,23*u,14*u,18*u,14*u)
                }
                line(9,13,7,18); line(14,13,11,21); line(17,17,16,20)
            }
            "air" -> repeat(3) {
                val y = (7+5*it)*u
                path { moveTo(3*u,y); cubicTo(9*u,y-6*u,14*u,y+6*u,21*u,y) }
            }
            else -> {
                path { moveTo(3*u,8*u); lineTo(11*u,8*u); cubicTo(16*u,8*u,13*u,u,10*u,4*u) }
                path { moveTo(2*u,12*u); lineTo(19*u,12*u); cubicTo(24*u,12*u,21*u,5*u,18*u,8*u) }
                path { moveTo(5*u,16*u); lineTo(14*u,16*u); cubicTo(19*u,16*u,16*u,23*u,13*u,20*u) }
            }
        }
    }
}

private val uvTones = listOf(0xFF79BE96, 0xFFD9BE7D, 0xFFD6966C, 0xFFCE7C82, 0xFFA792C9).map { Color(it) }

// Preserve PSI's existing five tones and use the six US AQI hues, toned to sit calmly on the dark surface.
internal fun airBandTone(scale: String, band: AirBand): Color = when (band) {
    AirBand.Good -> uvTones[0]
    AirBand.Moderate -> uvTones[1]
    AirBand.UnhealthyForSensitiveGroups -> uvTones[2]
    AirBand.Unhealthy -> uvTones[if (scale == "PSI") 2 else 3]
    AirBand.VeryUnhealthy -> uvTones[if (scale == "PSI") 3 else 4]
    AirBand.Hazardous -> if (scale == "PSI") uvTones[4] else Color(0xFFBC859C)
}

internal fun airAdviceRes(scale: String, band: AirBand, stale: Boolean): Int = when {
    stale -> R.string.air_advice_stale
    band == AirBand.Good -> if (scale == "PSI") R.string.air_advice_psi else R.string.air_advice_good
    band == AirBand.Moderate -> if (scale == "PSI") R.string.air_advice_psi_moderate else R.string.air_advice_moderate
    band == AirBand.UnhealthyForSensitiveGroups -> R.string.air_advice_sensitive
    band == AirBand.Unhealthy -> R.string.air_advice_unhealthy
    band == AirBand.VeryUnhealthy -> R.string.air_advice_very_unhealthy
    else -> R.string.air_advice_hazardous
}

internal fun pm25BandLabelRes(band: Pm25Band): Int = when (band) {
    Pm25Band.Normal -> R.string.pm25_band_normal
    Pm25Band.Elevated -> R.string.pm25_band_elevated
    Pm25Band.High -> R.string.pm25_band_high
    Pm25Band.VeryHigh -> R.string.pm25_band_very_high
}

internal fun pm25AdviceRes(band: Pm25Band): Int = when (band) {
    Pm25Band.Normal -> R.string.pm25_advice_normal
    Pm25Band.Elevated -> R.string.pm25_advice_elevated
    Pm25Band.High -> R.string.pm25_advice_high
    Pm25Band.VeryHigh -> R.string.pm25_advice_very_high
}

private fun pollutantSymbolRes(p: Pollutant): Int = when (p) {
    Pollutant.PM25 -> R.string.pollutant_pm25_symbol
    Pollutant.PM10 -> R.string.pollutant_pm10_symbol
    Pollutant.NO2 -> R.string.pollutant_no2_symbol
    Pollutant.O3 -> R.string.pollutant_o3_symbol
    Pollutant.SO2 -> R.string.pollutant_so2_symbol
    Pollutant.CO -> R.string.pollutant_co_symbol
}

private fun pollutantNameRes(p: Pollutant): Int = when (p) {
    Pollutant.PM25 -> R.string.pollutant_pm25_name
    Pollutant.PM10 -> R.string.pollutant_pm10_name
    Pollutant.NO2 -> R.string.pollutant_no2_name
    Pollutant.O3 -> R.string.pollutant_o3_name
    Pollutant.SO2 -> R.string.pollutant_so2_name
    Pollutant.CO -> R.string.pollutant_co_name
}

private fun pollutantNoteRes(p: Pollutant): Int = when (p) {
    Pollutant.PM25 -> R.string.pollutant_pm25_note
    Pollutant.PM10 -> R.string.pollutant_pm10_note
    Pollutant.NO2 -> R.string.pollutant_no2_note
    Pollutant.O3 -> R.string.pollutant_o3_note
    Pollutant.SO2 -> R.string.pollutant_so2_note
    Pollutant.CO -> R.string.pollutant_co_note
}

private fun pollutantWindowRes(w: PollutantWindow): Int = when (w) {
    PollutantWindow.Current -> R.string.pollutant_window_current
    PollutantWindow.Hour1 -> R.string.pollutant_window_1h_avg
    PollutantWindow.Hour1Max -> R.string.pollutant_window_1h
    PollutantWindow.Hour8Max -> R.string.pollutant_window_8h
    PollutantWindow.Hour24 -> R.string.pollutant_window_24h
}

@Composable
internal fun HourlyPm25Tile(source: Reading, showSources: Boolean) {
    val now = rememberNow()
    val valueText = Fmt.hourlyPm25(LocalContext.current, source)
    val band = pm25Band(source.value)
    val bandIndex = band.ordinal
    val tones = uvTones.take(4)
    val limits = pm25Bands.map { it.low }
    val next = limits.getOrNull(bandIndex + 1)
    val fraction = if (next == null) .5f else
        ((source.value - limits[bandIndex]) / (next - limits[bandIndex])).toFloat().coerceIn(0f, 1f)
    val bandLabel = stringResource(pm25BandLabelRes(band)).replaceFirstChar { it.uppercase() }
    val title = stringResource(R.string.pm25_hourly)
    val sheetTitle = stringResource(R.string.pm25_hourly_title)
    var show by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().fillMaxHeight()
        .clickable(onClickLabel = stringResource(R.string.explain_scale, sheetTitle)) { show = true }
        .padding(vertical = 14.dp)) {
        MetricHeader("air", title, null) { InfoMark() }
        ReadingNumber(valueText, stale = false)
        Text(bandLabel, style = MaterialTheme.typography.titleSmall, color = tones[bandIndex])
        ReadingSource(source, now, showSources)
        Spacer(Modifier.weight(1f))
        BandTrack(tones, bandIndex, fraction, stale = false, Modifier.padding(top = 8.dp))
    }

    if (show) InfoSheet(sheetTitle, { show = false }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MetricIcon("air")
                Spacer(Modifier.width(12.dp))
                ReadingNumber(valueText, stale = false)
                Spacer(Modifier.width(12.dp))
                Text(bandLabel, color = tones[bandIndex], style = MaterialTheme.typography.titleMedium)
            }
            ReadingSource(source, now, showSources = true)
            BandTrack(tones, bandIndex, fraction, stale = false, cutout = Sheet, showAllTones = true)
            Text(stringResource(pm25AdviceRes(band)), style = MaterialTheme.typography.bodyMedium, color = OnSceneSoft)
        }
        HorizontalDivider(color = Hair)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.air_scale_title, sheetTitle),
                    Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = OnScene)
                Text(stringResource(R.string.pm25_scale_note), style = MaterialTheme.typography.bodyMedium, color = Soft)
            }
            limits.forEachIndexed { i, low ->
                val high = limits.getOrNull(i + 1)
                val range = if (high == null) "$low+" else "$low–${high - 1}"
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RangeKey(tones[i])
                    Spacer(Modifier.width(14.dp))
                    Text(stringResource(pm25BandLabelRes(pm25Bands[i].band)).replaceFirstChar { it.uppercase() },
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                        color = if (i == bandIndex) OnScene else Soft,
                        fontWeight = if (i == bandIndex) FontWeight.Bold else FontWeight.Normal)
                    Text("$range µg/m³", style = MaterialTheme.typography.titleSmall, color = OnScene)
                }
            }
        }
    }
}

@Composable
private fun IndexScale(
    r: Reading, now: Long, title: String, showSources: Boolean,
    air: AirQuality? = null, sheetTitle: String = title, hasHourlyTile: Boolean = false,
) {
    val stale = r.freshness(now) == Freshness.Stale
    val uv = r.kind == "uv"
    val ctx = LocalContext.current
    val ranges = if (uv) emptyList() else airBands(r.unit)
    val limits = if (uv) listOf(0,3,6,8,11) else ranges.map { it.low }
    val labels = if (uv) UvBand.entries.map { uvLabel(ctx,it) } else ranges.map { airLabel(ctx,it.band) }
    val tones = if (uv) uvTones else ranges.map { airBandTone(r.unit, it.band) }
    val value = if (uv) r.value else r.value.roundToInt().toDouble()
    val airBand = if (uv) null else AirQuality(value.toInt(), r.unit, r.source, r.observedAtMs).band()
    val band = if (uv) uvBand(value).ordinal else ranges.indexOfFirst { it.band == airBand }
    val next = limits.getOrNull(band+1)
    val fraction = if (next == null) .5f else ((value-limits[band])/(next-limits[band])).toFloat().coerceIn(0f,1f)
    val pollutants = if (uv) emptyList() else air?.takeIf { it.scale == r.unit }
        ?.pollutants?.filterNot { it.window == PollutantWindow.Hour1 }.orEmpty()
    val pm25 = if (hasHourlyTile) null else pollutants.firstOrNull { it.pollutant == Pollutant.PM25 }
    val bandLabel = labels[band].replaceFirstChar { it.uppercase() }
    val clickLabel = if (pollutants.isNotEmpty()) {
        stringResource(R.string.explain_breakdown, sheetTitle)
    } else {
        stringResource(R.string.explain_scale, sheetTitle)
    }
    var show by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().fillMaxHeight()
        .clickable(onClickLabel = clickLabel) { show = true }
        .padding(vertical = 14.dp)) {
        MetricHeader(r.kind, title, null) { InfoMark() }
        ReadingNumber(if (uv) "%.1f".format(value) else value.toInt().toString(), stale)
        Text(bandLabel, style = MaterialTheme.typography.titleSmall,
            color = if (stale) Soft else tones[band])
        ReadingSource(r, now, showSources, compactEstimate = uv)
        if (pm25 != null) {
            val symbol = stringResource(R.string.pollutant_pm25_symbol)
            val label = if (pm25.window == PollutantWindow.Current) symbol
                else "$symbol · " + stringResource(pollutantWindowRes(pm25.window))
            Text(
                stringResource(R.string.pollutant_pm25_summary, label, Fmt.pollutant(ctx, pm25)),
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                color = if (stale) Faint else Soft,
            )
        }
        Spacer(Modifier.weight(1f))
        BandTrack(tones, band, fraction, stale, Modifier.padding(top = 8.dp))
    }
    if (show) InfoSheet(sheetTitle, { show = false }) {
        val number = if (uv) "%.1f".format(value) else value.toInt().toString()
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MetricIcon(r.kind)
                Spacer(Modifier.width(12.dp))
                ReadingNumber(number, stale)
                Spacer(Modifier.width(12.dp))
                Text(bandLabel,
                    modifier = if (airBand == AirBand.UnhealthyForSensitiveGroups) Modifier.weight(1f) else Modifier,
                    color = if (stale) Soft else tones[band],
                    style = MaterialTheme.typography.titleMedium)
            }
            ReadingSource(r, now, true)
            BandTrack(tones, band, fraction, stale, cutout = Sheet, showAllTones = true)
            Text(
                if (uv) stringResource(R.string.uv_higher)
                else stringResource(airAdviceRes(r.unit, airBand ?: AirBand.Good, stale)),
                style = MaterialTheme.typography.bodyMedium,
                color = if (!uv && stale) Soft else OnSceneSoft,
            )
        }
        if (pollutants.isNotEmpty()) {
            HorizontalDivider(color = Hair)
            Column {
                Text(
                    stringResource(R.string.air_breakdown_title),
                    Modifier.padding(bottom = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    color = OnScene,
                )
                pollutants.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(color = Hair)
                    val isDriver = !stale && p.subIndex != null && value.toInt() > 0 && p.subIndex == value.toInt()
                    PollutantRow(p, r.unit, stale, isDriver, tones[band])
                }
            }
        }
        HorizontalDivider(color = Hair)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!uv) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.air_scale_title, sheetTitle),
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        color = OnScene,
                    )
                    Text(stringResource(R.string.air_higher), style = MaterialTheme.typography.bodyMedium, color = Soft)
                }
            }
            limits.forEachIndexed { i, low ->
                val high = limits.getOrNull(i+1)
                val range = when {
                    high == null -> "$low+"
                    uv -> stringResource(R.string.uv_range, low, high)
                    else -> "$low–${high-1}"
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RangeKey(tones[i])
                    Spacer(Modifier.width(14.dp))
                    Text(labels[i].replaceFirstChar { it.uppercase() }, Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium, color = if (i == band) OnScene else Soft,
                        fontWeight = if (i == band) FontWeight.Bold else FontWeight.Normal)
                    Text(range, style = MaterialTheme.typography.titleSmall, color = OnScene)
                }
            }
        }
    }
}

@Composable
private fun PollutantRow(
    p: PollutantReading,
    scale: String,
    stale: Boolean,
    isDriver: Boolean,
    driverTone: Color,
) {
    val ctx = LocalContext.current
    val calm = uk.sume.brolly.ui.scene.rememberReducedMotion()
    val stack = LocalDensity.current.fontScale > 1.25f
    var expanded by remember(p.pollutant, p.window) { mutableStateOf(false) }
    val stateText = stringResource(if (expanded) R.string.expanded else R.string.collapsed)
    val dailyPm25 = p.pollutant == Pollutant.PM25 && p.window == PollutantWindow.Hour24
    val symbol = stringResource(if (dailyPm25) R.string.pm25_daily_title else pollutantSymbolRes(p.pollutant))
    val name = stringResource(pollutantNameRes(p.pollutant))
    val window = stringResource(pollutantWindowRes(p.window))
    val number = Fmt.pollutantNumber(p)
    val unit = Fmt.pollutantUnit(p)
    val subBand = p.subIndex?.let { AirQuality(it, scale, "", 0L).band() }
    val meta = buildAnnotatedString {
        if (!dailyPm25 || p.subIndex == null) append(window)
        if (p.subIndex != null) {
            if (length > 0) append(" · ")
            append(stringResource(R.string.pollutant_sub_index, p.subIndex))
            if (subBand != null) {
                append(" · ")
                append(airLabel(ctx, subBand).replaceFirstChar { it.uppercase() })
            }
        }
        if (isDriver) {
            append(" · ")
            withStyle(SpanStyle(color = driverTone, fontWeight = FontWeight.SemiBold)) {
                append(stringResource(R.string.pollutant_driver))
            }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics { stateDescription = stateText }
                .heightIn(min = 56.dp)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(
                            color = if (stale) Faint else OnScene,
                            fontWeight = FontWeight.SemiBold,
                        )) { append(symbol) }
                        withStyle(SpanStyle(color = Soft)) {
                            append(" · ")
                            append(name)
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(meta, style = MaterialTheme.typography.labelMedium, color = if (stale) Faint else Soft)
                if (stack) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = if (stale) Faint else OnScene, fontWeight = FontWeight.SemiBold)) {
                                append(number)
                            }
                            append(" ")
                            withStyle(SpanStyle(color = Soft)) { append(unit) }
                        },
                        Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
            if (!stack) {
                Column(
                    Modifier.padding(start = 12.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        number,
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (stale) Faint else OnScene,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (stale) Faint else Soft,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            GlyphIcon(
                Glyph.ChevronUp,
                Soft,
                Modifier.graphicsLayer { rotationZ = if (expanded) 0f else 180f },
                16.dp,
            )
        }
        val detail: @Composable () -> Unit = {
            Column(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(if (dailyPm25) R.string.pollutant_pm25_daily_note else pollutantNoteRes(p.pollutant)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Soft,
                )
                if (p.subIndex != null && subBand != null) {
                    val bandWord = airLabel(ctx, subBand).replaceFirstChar { it.uppercase() }
                    val tone = if (stale) Soft else airBandTone(scale, subBand)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(8.dp).background(tone, RoundedCornerShape(4.dp)))
                        Text(
                            stringResource(R.string.pollutant_sub_index_band, p.subIndex, bandWord, scale),
                            style = MaterialTheme.typography.labelMedium,
                            color = Soft,
                        )
                    }
                }
            }
        }
        if (calm) {
            if (expanded) detail()
        } else {
            AnimatedVisibility(
                expanded,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
            ) { detail() }
        }
    }
}

@Composable
private fun BandTrack(
    tones: List<Color>, band: Int, fraction: Float, stale: Boolean,
    modifier: Modifier = Modifier, cutout: Color = Color(0xFF090D1A), showAllTones: Boolean = false,
) {
    Canvas(modifier.fillMaxWidth().height(12.dp)) {
        val gap = 4.dp.toPx()
        val width = (size.width - gap * (tones.size - 1)) / tones.size
        val radius = 2.dp.toPx()
        tones.forEachIndexed { i, tone ->
            val left = (width + gap) * i
            val active = i == band
            val segmentColor = when {
                stale -> Soft.copy(alpha = if (active) .9f else .18f)
                active -> tone
                showAllTones -> tone.copy(alpha = .32f)
                else -> Soft.copy(alpha = .18f)
            }
            drawLine(segmentColor,
                Offset(left + radius, center.y), Offset(left + width - radius, center.y), radius * 2, StrokeCap.Round)
            if (active) {
                val point = Offset(left + radius + (width - 2 * radius) * fraction, center.y)
                drawCircle(cutout, 6.dp.toPx(), point)
                drawCircle(if (stale) Soft else tone, 4.dp.toPx(), point)
            }
        }
    }
}

@Composable
private fun ReadingSource(
    r: Reading, now: Long, showSources: Boolean, note: String? = null, compactEstimate: Boolean = false,
) {
    val status = r.freshness(now)
    val name = if (r.modelled) r.source else r.station.removeSuffix(" Meteorological Station")
    val statusLabel = stringResource(status.labelRes())
    val age = r.ageLabel(LocalContext.current, now)
    val color = if (status == Freshness.Stale) Faint else Soft
    Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.padding(top = 1.dp).semantics { stateDescription = statusLabel }) { StatusIcon(status, 14.dp) }
        val caption = when (status) {
            Freshness.Live -> age
            Freshness.Model -> if (compactEstimate) age else "$statusLabel · $age"
            Freshness.Delayed, Freshness.Stale -> "$statusLabel · $age"
        }
        Text(caption, style = MaterialTheme.typography.labelMedium, color = color)
    }
    if (note != null) Text(note, style = MaterialTheme.typography.labelMedium, color = Soft)
    if (showSources) Text(name, style = MaterialTheme.typography.labelMedium, color = Soft)
}

@Composable
private fun ReadingNumber(value: String, stale: Boolean) {
    val calm = uk.sume.brolly.ui.scene.rememberReducedMotion()
    Crossfade(value, animationSpec = tween(if (calm) 0 else 180), label = "reading") { text ->
        val cut = text.indexOfFirst { it == ' ' || it == '%' }.let { if (it < 0) text.length else it }
        val isMass = text.contains("µg/m³") || text.contains("mg/m³")
        Text(buildAnnotatedString {
            append(text.take(cut))
            withStyle(SpanStyle(
                fontSize = when {
                    text.endsWith('%') -> 21.sp
                    isMass -> 13.sp
                    else -> 16.sp
                },
                fontWeight = FontWeight.Medium,
                color = Soft,
            )) {
                append(text.drop(cut))
            }
        }, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum", fontSize = 32.sp,
            lineHeight = 38.sp, fontWeight = FontWeight.Medium), color = if (stale) Faint else OnScene,
            maxLines = 1, softWrap = false)
    }
}

// Scope the shortcut cue to its cell. PM2.5 and PSI share an icon but have distinct targets.
internal val LocalReadingHighlight = compositionLocalOf { false }

@Composable
private fun MetricHeader(kind: String, title: String, bearing: Int?, trailing: @Composable () -> Unit) {
    val highlighted = LocalReadingHighlight.current
    val calm = uk.sume.brolly.ui.scene.rememberReducedMotion()
    val target = if (highlighted) 1f else 0f
    val pulse = if (calm) target else animateFloatAsState(
        target, tween(if (highlighted) 140 else 320), label = "Reading shortcut",
    ).value
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (bearing != null) WindCompass(bearing) else MetricIcon(
            kind, tint = androidx.compose.ui.graphics.lerp(Soft, Coral, pulse),
            modifier = Modifier.graphicsLayer {
                val scale = if (calm) 1f else 1f + .10f * pulse
                scaleX = scale
                scaleY = scale
            },
        )
        Spacer(Modifier.width(8.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            color = androidx.compose.ui.graphics.lerp(OnScene, Coral, pulse))
        trailing()
    }
}

@Composable
internal fun ReadingSummary(
    r: Reading, title: String, value: String, now: Long, showSources: Boolean, note: String?,
    bearing: Int?, direction: String?, directionSource: String?, chooseLabel: String?, onChoose: () -> Unit,
    air: AirQuality? = null, sheetTitle: String = title, hasHourlyTile: Boolean = false,
) {
    if (r.kind == "air" || r.kind == "uv") {
        IndexScale(r, now, title, showSources, air = air, sheetTitle = sheetTitle, hasHourlyTile = hasHourlyTile)
        return
    }
    val action = if (chooseLabel == null) Modifier else Modifier.clickable(
        onClickLabel = chooseLabel, role = Role.Button, onClick = onChoose)
    Column(Modifier.fillMaxWidth().fillMaxHeight().then(action).padding(vertical = 14.dp)) {
        MetricHeader(r.kind, title, bearing) {
            if (chooseLabel != null) GlyphIcon(Glyph.ChevronRight, Soft, size = 18.dp)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReadingNumber(value, r.freshness(now) == Freshness.Stale)
            if (direction != null && directionSource != null) {
                val estimated = stringResource(R.string.legend_estimated)
                Row(Modifier.align(Alignment.CenterVertically).semantics {
                    contentDescription = "$direction, $estimated, $directionSource"
                }, verticalAlignment = Alignment.CenterVertically) {
                    StatusIcon(Freshness.Model, 12.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(direction, style = MaterialTheme.typography.labelLarge, color = Soft)
                }
            }
        }
        ReadingSource(r, now, showSources, note)
        if (showSources && directionSource != null) Text(directionSource,
            style = MaterialTheme.typography.labelMedium, color = Soft)
    }
}
