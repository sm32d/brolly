package uk.sume.brolly.ui

import uk.sume.brolly.data.active
import uk.sume.brolly.data.hourlyPm25
import uk.sume.brolly.data.pm25Log
import uk.sume.brolly.data.pm25Status
import uk.sume.brolly.data.Singapore
import uk.sume.brolly.BuildConfig
import uk.sume.brolly.data.pm25Band
import uk.sume.brolly.data.Pm25Band
import uk.sume.brolly.data.isToday

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material3.Text
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.sume.brolly.R
import uk.sume.brolly.data.Freshness
import uk.sume.brolly.data.Reading
import uk.sume.brolly.data.Place
import uk.sume.brolly.data.PlaceWeather
import uk.sume.brolly.data.Sky
import uk.sume.brolly.data.WeatherState
import uk.sume.brolly.data.uvBand
import uk.sume.brolly.ui.scene.SkyScene
import uk.sume.brolly.ui.scene.rememberReducedMotion
import uk.sume.brolly.ui.scene.hazeFromAir
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Places are a horizontal row (swipe sideways, the dots say so).
 * Detail is vertical (scroll down inside a place and the readings panel slides up over the sky).
 */
@Composable
fun HomeFeed(
    places: List<Place>,
    states: Map<String, WeatherState>,
    onPageSettled: (Place) -> Unit,
    onRetry: (Place) -> Unit,
    onReconnect: () -> Unit,
    /** The Try again button on a page that has nothing to show: the person asked, so it is never swallowed by the refresh limit. */
    onTryAgain: (Place) -> Unit = onRetry,
    onPinStation: (Place, String, String) -> Unit = { _, _, _ -> },
    /** The leftmost page, like Discover beside a home screen. Receives whether it is the page on screen. */
    placesPage: @Composable (active: Boolean) -> Unit,
    focusPlaceId: String? = null,
    destination: android.content.Intent? = null,
    onArrived: () -> Unit = {},
    onFocused: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (places.isEmpty()) return
    val offline = rememberOffline()
    var wasOffline by remember { androidx.compose.runtime.mutableStateOf(offline) }
    LaunchedEffect(offline) {
        if (wasOffline && !offline) onReconnect()
        wasOffline = offline
    }
    // Page 0 is Places; the places themselves are pages 1..n, and the feed opens on the first of them.
    val pager = rememberPagerState(initialPage = 1, pageCount = { places.size + 1 })
    val calm = rememberReducedMotion()
    suspend fun goToPage(page: Int) {
        if (calm) pager.scrollToPage(page) else pager.animateScrollToPage(page)
    }
    val placesLabel = stringResource(R.string.action_add)
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    // Places screen asked to show one place (opened, added or restored): glide the feed to it.
    LaunchedEffect(focusPlaceId, places) {
        val id = focusPlaceId ?: return@LaunchedEffect
        val index = places.indexOfFirst { it.id == id }
        if (index >= 0) {
            goToPage(index + 1)
            onFocused()
        }
    }

    LaunchedEffect(pager.settledPage, places.size) {
        places.getOrNull(pager.settledPage - 1)?.let(onPageSettled)
    }

    // Back from Places returns to the place you came from before it leaves the app
    androidx.activity.compose.BackHandler(enabled = pager.currentPage == 0) { scope.launch { goToPage(1) } }

    var showSources by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    // How far the current place has scrolled into its readings: fades the dots out and the place name in.
    var readingsDepth by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

    Box(modifier.fillMaxSize().background(Ink)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { if (it == 0) "places" else places[it - 1].id }) { page ->
            if (page == 0) {
                placesPage(pager.currentPage == 0)
                return@HorizontalPager
            }
            val i = page - 1
            val place = places[i]
            val state = states[place.id] ?: WeatherState(loading = true)
            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
            PlacePage(
                destination = destination?.takeIf { it.getStringExtra("widgetPlace") == place.id },
                onArrived = onArrived,
                place = place,
                state = state,
                offline = offline,
                shift = offset.coerceIn(-1f, 1f),
                visible = abs(offset) < 1f,
                settled = page == pager.settledPage && abs(pager.currentPageOffsetFraction) < 0.01f,
                nextName = places.getOrNull(i + 1)?.name,
                // the first place's neighbour on the left is the Places page
                prevName = if (i > 0) places[i - 1].name else placesLabel,
                onDepth = { if (page == pager.settledPage) readingsDepth = it },
                onPrev = { scope.launch { goToPage(page - 1) } },
                onRetry = { onRetry(place) },
                onTryAgain = { onTryAgain(place) },
                onShare = { state.weather?.let { shareWeather(ctx, place, it) } },
                showSources = showSources,
                onSourcesChange = { showSources = it },
                onPin = { kind, station -> onPinStation(place, kind, station) },
                onNext = { if (page < places.size) scope.launch { goToPage(page + 1) } },
            )
        }
        PageDots(
            pager, places.size, onOpen = { scope.launch { goToPage(if (pager.currentPage == 0) 1 else 0) } },
            enabled = readingsDepth < 0.2f,
            modifier = Modifier.align(Alignment.TopCenter).graphicsLayer { alpha = (1f - readingsDepth * 4f).coerceIn(0f, 1f) },
        )
        // Deep in the readings the dots give way to a solid header bar with the place name, so scrolling text never bleeds behind it.
        val cur = places.getOrNull(pager.settledPage - 1)
        val curTemp = cur?.let { states[it.id]?.weather?.tempC }
        // Composed only once it starts to appear: an invisible Surface would still swallow taps meant for the dots.
        if (cur != null && curTemp != null && readingsDepth > 0.25f) {
            val headerAlpha = ((readingsDepth - 0.3f) / 0.4f).coerceIn(0f, 1f)
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .graphicsLayer { alpha = headerAlpha }
                    .background(Color(0xFF05060F).copy(alpha = 0.96f))
                    .windowInsetsPadding(WindowInsets.statusBars),
            ) {
                Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "${cur.name} · ${Fmt.tempInt(curTemp)}",
                        Modifier.padding(horizontal = 64.dp).widthIn(max = 240.dp),
                        style = MaterialTheme.typography.labelLarge, color = OnScene, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
            }
        }
    }
}

@Composable
private fun PlacePage(
    destination: android.content.Intent?,
    onArrived: () -> Unit,
    place: Place,
    state: WeatherState,
    offline: Boolean,
    shift: Float,
    visible: Boolean,
    settled: Boolean,
    nextName: String?,
    prevName: String?,
    onDepth: (Float) -> Unit,
    onPrev: () -> Unit,
    onRetry: () -> Unit,
    onTryAgain: () -> Unit,
    onShare: () -> Unit,
    showSources: Boolean,
    onSourcesChange: (Boolean) -> Unit,
    onPin: (String, String) -> Unit,
    onNext: () -> Unit,
) {
    val w = state.weather
    val list = rememberLazyListState()
    val calm = rememberReducedMotion()
    var highlight by remember(place.id) { androidx.compose.runtime.mutableStateOf<String?>(null) }
    suspend fun moveTo(index: Int, offset: Int = 0) {
        if (calm) list.scrollToItem(index, offset) else list.animateScrollToItem(index, offset)
    }
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        LaunchedEffect(highlight) {
            if (highlight != null) {
                kotlinx.coroutines.delay(800)
                highlight = null
            }
        }
        val columns = if (maxWidth >= 48.dp + 304.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) 2 else 1
        val now = rememberNow()
        val hourlyPm25 = w?.readings?.hourlyPm25(now)
        val hasHourlyPm25 = hourlyPm25 != null
        if (BuildConfig.DEBUG && settled && w != null && Singapore.covers(place)) {
            LaunchedEffect(w.fetchedAtMs, hasHourlyPm25, state.failed) {
                pm25Log {
                    "tile visible=$hasHourlyPm25 ${w.readings.pm25Status(now)} " +
                        "weatherCacheAgeSec=${(now - w.fetchedAtMs) / 1000} refreshFailed=${state.failed}"
                }
            }
        }
        val rows = remember(w?.readings, columns, hasHourlyPm25) {
            readingRows(w?.readings.orEmpty().map { it.kind }, columns, hasHourlyPm25)
        }
        val viewportHeight = maxHeight
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        var forecastRequest by remember(place.id) { androidx.compose.runtime.mutableStateOf<ForecastRequest?>(null) }
        LaunchedEffect(destination, settled, w != null) {
            if (!settled || destination == null || w == null) return@LaunchedEffect
            val section = destination.getStringExtra("widgetSection")
            if (section == "Hourly" || section == "Regional") {
                forecastRequest = ForecastRequest(hourly = section == "Hourly")
            }
            androidx.compose.runtime.withFrameNanos { }
            val air = rows.indexOfFirst { "air" in it }
            val index = when {
                section == "Daily" && list.layoutInfo.totalItemsCount > rows.size + 4 -> 2
                section == "Air" && air >= 0 -> list.layoutInfo.totalItemsCount - rows.size - 1 + air
                else -> 0
            }
            list.scrollToItem(index.coerceAtLeast(0))
            onArrived()
        }
        val infoHeight = remember(place.id) { androidx.compose.runtime.mutableIntStateOf(0) }
        val gap = with(LocalDensity.current) { 8.dp.toPx() }
        val skySpace = (viewportHeight * 0.26f).coerceAtMost(250.dp)
        val skySpacePx = with(LocalDensity.current) { skySpace.toPx() }
        // 0 at rest, 1 once the panel has fully covered the hero
        val depth by remember(heightPx) {
            derivedStateOf { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / heightPx).coerceIn(0f, 1f) }
        }

        // tell the pager how deep we are, but only while this is the page on screen
        val titleHeight = with(LocalDensity.current) { 96.dp.toPx() }
        LaunchedEffect(settled, titleHeight) {
            if (settled) androidx.compose.runtime.snapshotFlow {
                when (list.firstVisibleItemIndex) {
                    0 -> depth.coerceAtMost(0.25f)
                    1 -> (list.firstVisibleItemScrollOffset / titleHeight).coerceIn(0.25f, 1f)
                    else -> 1f
                }
            }.collect { onDepth(it) }
        }

        SkyScene(
            sky = uk.sume.brolly.ui.scene.DebugSky.sky ?: w?.sky ?: Sky.Overcast,
            isDay = uk.sume.brolly.ui.scene.DebugSky.night?.not() ?: w?.isDay ?: true,
            rainMmH = uk.sume.brolly.ui.scene.DebugSky.rain ?: w?.rainMmH ?: 0.0,
            windKmh = w?.windKmh ?: 8.0,
            hazeLevel = hazeFromAir(w?.air?.value),
            shift = shift,
            active = visible && list.firstVisibleItemIndex == 0,
            // Read layout and scroll state at draw time so the art tracks the text on the same frame.
            horizonLimit = if (w == null) null else {
                {
                    val top = (heightPx - infoHeight.intValue).coerceAtLeast(skySpacePx)
                    if (list.firstVisibleItemIndex == 0) top - gap - list.firstVisibleItemScrollOffset else 0f
                }
            },
            modifier = Modifier.fillMaxSize(),
            skyline = uk.sume.brolly.ui.scene.Skylines.byId(uk.sume.brolly.ui.scene.DebugSky.skyline) ?: uk.sume.brolly.ui.scene.Skylines.forPlace(place),
        )
        // the sky quietens as the readings come up, so the panel reads as the next layer
        Box(Modifier.fillMaxSize().drawBehind { drawRect(Color(0xFF05060F).copy(alpha = 0.86f * depth)) })

        // Back from the readings returns to the sky first, then leaves the app
        androidx.activity.compose.BackHandler(enabled = list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0) {
            scope.launch { moveTo(0) }
        }
        // Pull down at the top to refresh. The view model refuses a place it tried in the last 20 s, so
        // repeated pulls never become repeated requests; the spinner simply settles back.
        val pull = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = onRetry,
            state = pull,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                // Same spot as the corner spinner (TopStatus), which takes over once the refresh runs, so the
                // spinner never jumps from one place to another. This part only fades in as the finger pulls.
                if (!offline && !state.loading && pull.distanceFraction > 0f) Box(
                    Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 12.dp, end = 16.dp)
                        .graphicsLayer { alpha = pull.distanceFraction.coerceIn(0f, 1f) },
                ) { LoadingIndicator(Modifier.size(32.dp), color = Color.White) }
            },
        ) {
        LazyColumn(Modifier.fillMaxSize(), state = list, userScrollEnabled = w != null) {
            item(key = "hero") {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = viewportHeight),
                ) {
                    if (w == null) {
                        Empty(state, onTryAgain)
                    } else {
                        Info(
                            forecastRequest, place, w, nextName, onNext, prevName, onPrev,

                            showAge = state.failed || offline,
                            hourlyPm25 = hourlyPm25,
                            onReadings = { kind ->
                                // The heading and bottom spacer surround the reading rows.
                                val heading = list.layoutInfo.totalItemsCount - rows.size - 2
                                val target = heading + rows.indexOfFirst { kind.orEmpty() in it } + 1
                                scope.launch {
                                    moveTo(target.coerceAtLeast(1), -heightPx.toInt() / 8)
                                    highlight = kind
                                }
                            },
                            onDetails = { scope.launch { moveTo(1) } },
                            modifier = Modifier.align(Alignment.BottomStart)
                                .padding(top = skySpace)
                                .onSizeChanged { infoHeight.intValue = it.height },
                        )
                    }
                }
            }
            if (w != null) details(place, w, onShare, onPin, highlight, rows, showSources, onSourcesChange)
        }
        }

        // content slides under the clock and the place name: a near-solid top fade keeps both legible
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 62.dp)
                .drawBehind {
                    drawRect(Brush.verticalGradient(0f to Color(0xFF05060F).copy(alpha = maxOf(0.34f, 0.97f * depth)), 0.4f to Color(0xFF05060F).copy(alpha = 0.92f * depth), 1f to Color.Transparent))
                },
        )
        TopStatus(state, offline, Modifier.align(Alignment.TopEnd))
    }
}

// ---------------------------------------------------------------------------------------

@Composable
private fun Info(
    forecastRequest: ForecastRequest?,
    place: Place,
    w: PlaceWeather,
    nextName: String?,
    onNext: () -> Unit,
    prevName: String?,
    onPrev: () -> Unit,
    showAge: Boolean,
    onDetails: () -> Unit,
    hourlyPm25: Reading?,
    onReadings: (String?) -> Unit,
    modifier: Modifier,
) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val tempShown = Fmt.temp(w.tempC).roundToInt()
    val tempDesc = stringResource(if (uk.sume.brolly.data.UserSettings.prefs.temp == uk.sume.brolly.data.TempUnit.F) R.string.temp_desc_f else R.string.temp_desc, tempShown)
    val air = w.air?.takeIf { w.active("air", now) }

    Column(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 24.dp, bottom = 12.dp),
    ) {
        Column(Modifier) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (place.id == uk.sume.brolly.data.Locator.HERE_ID) {
                    val hereDesc = stringResource(R.string.here_icon_desc)
                    GlyphIcon(Glyph.Pin, OnScene, Modifier.padding(end = 6.dp).semantics { contentDescription = hereDesc }, 24.dp)
                }
                Text(place.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.headlineMedium, color = OnScene, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val sub = listOf(place.region, place.country).filter { it.isNotBlank() }.joinToString(", ")
                .ifEmpty { if (place.id == uk.sume.brolly.data.Locator.HERE_ID) stringResource(R.string.here_label) else "" }
            val showUpdated = showAge || now - w.fetchedAtMs >= 3_600_000L
            if (sub.isNotEmpty() || showUpdated) {
                Row(Modifier.padding(end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (sub.isNotEmpty()) Text(sub, Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.labelMedium, color = OnSceneSoft,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (showUpdated) {
                        val minutes = ((now - w.fetchedAtMs) / 60_000L).toInt()
                        val updated = stringResource(R.string.weather_updated, ageText(ctx, minutes))
                        Text(if (sub.isEmpty()) updated else "  ·  $updated",
                            style = MaterialTheme.typography.labelMedium, color = Soft)
                    }
                }
            }
        }
        Row(Modifier.padding(end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$tempShown°",
                // Cap the hero numeral at 1.3x font scale so the stack beside it stays on screen,
                // and hold a minimum width so the divider does not jump between 8° and 28°.
                style = MaterialTheme.typography.displayLarge.let { s ->
                    val fs = LocalDensity.current.fontScale
                    val k = if (fs > 1.3f) 1.3f / fs else 1f
                    s.copy(fontSize = 80.sp * k, lineHeight = 86.sp * k)
                },
                color = OnScene,
                modifier = Modifier.widthIn(min = 112.dp).semantics { contentDescription = tempDesc },
            )
            val today = w.todayRange?.takeIf { it.isToday(now, w.zone) }
                ?: w.days.firstOrNull { it.isToday(now, w.zone) }
            Spacer(Modifier.padding(horizontal = 16.dp).width(1.dp).height(56.dp).drawBehind {
                drawRect(OnSceneSoft.copy(alpha = .28f))
            })
            Column {
                Text(stringResource(skyWordRes(w.sky)), style = MaterialTheme.typography.bodyMedium, color = OnScene)
                w.feelsLikeC?.let {
                    Text(stringResource(R.string.feels_temperature, Fmt.tempInt(it)), style = MaterialTheme.typography.bodyMedium, color = OnSceneSoft)
                }
                if (today != null) Text(
                    stringResource(R.string.temperature_extremes, Fmt.tempInt(today.highC), Fmt.tempInt(today.lowC)),
                    style = MaterialTheme.typography.bodyMedium, color = OnSceneSoft,
                )
            }
        }
        HomeForecast(w, now, forecastRequest)
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 4.dp, end = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hourlyPm25 != null) {
                val band = pm25Band(hourlyPm25.value)
                Chip(
                    label = stringResource(R.string.pollutant_pm25_symbol),
                    value = Fmt.hourlyPm25Number(hourlyPm25),
                    urgent = band == Pm25Band.High || band == Pm25Band.VeryHigh,
                    description = stringResource(R.string.chip_pm25_description,
                        Fmt.hourlyPm25(ctx, hourlyPm25), stringResource(pm25BandLabelRes(band))),
                ) { onReadings("pm25") }
            }
            if (air != null) {
                Chip(air.scale, air.value.toString(), urgent = air.value > 100) { onReadings("air") }
            }
            w.uv?.takeIf { w.active("uv", now) }?.let {
                Chip(stringResource(R.string.chip_uv), uvLabel(ctx, uvBand(it))) { onReadings("uv") }
            }
            if (w.rainMmH >= 0.1 && w.active("rain", now) && w.sky != Sky.Snow) {
                Chip(stringResource(R.string.chip_rain), Fmt.rain(ctx, w.rainMmH)) { onReadings("rain") }
            }
        }
        SourceSummary(w, now) { onReadings(null) }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (prevName != null) Hint(prevName, Glyph.ChevronRight, onPrev, leading = true, flip = true, flushStart = true)
            }
            Hint(stringResource(R.string.forecast_hint), Glyph.ChevronUp, onDetails, leading = true)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (nextName != null) Hint(nextName, Glyph.ChevronRight, onNext, leading = false)
            }
        }
    }
}

@Composable
private fun SourceSummary(w: PlaceWeather, now: Long, onClick: () -> Unit) {
    val temp = w.readings.firstOrNull { it.kind == "temp" }
    val rain = w.readings.firstOrNull { it.kind == "rain" }
    Row(
        Modifier.fillMaxWidth().padding(end = 24.dp).clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = stringResource(R.string.action_open_readings), onClick = onClick)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val stale = listOfNotNull(temp, rain).any { it.freshness(now) in listOf(Freshness.Delayed, Freshness.Stale) }
            // Share a line only when neither reading loses a distinct status or visible age.
            val sameSource = temp != null && rain != null &&
                temp.modelled == rain.modelled && temp.source == rain.source &&
                (temp.modelled || temp.station == rain.station) &&
                temp.freshness(now) == rain.freshness(now) &&
                (!stale || temp.ageLabel(LocalContext.current, now) == rain.ageLabel(LocalContext.current, now))
            val stack = maxWidth < 300.dp * LocalDensity.current.fontScale || stale
            when {
                sameSource -> CompactSource(
                    stringResource(R.string.label_temp) + " & " + stringResource(R.string.label_rain),
                    temp, now, Modifier.fillMaxWidth(),
                )
                stack -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactSource(stringResource(R.string.label_temp), temp, now, Modifier.fillMaxWidth())
                    CompactSource(stringResource(R.string.label_rain), rain, now, Modifier.fillMaxWidth())
                }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CompactSource(stringResource(R.string.label_temp), temp, now, Modifier.weight(1f))
                    CompactSource(stringResource(R.string.label_rain), rain, now, Modifier.weight(1f))
                }
            }
        }
        GlyphIcon(Glyph.ChevronRight, OnSceneSoft, Modifier.padding(start = 4.dp), 16.dp)
    }
}

@Composable
private fun CompactSource(label: String, reading: Reading?, now: Long, modifier: Modifier) {
    val freshness = reading?.freshness(now)
    val name = when {
        reading == null -> stringResource(R.string.reading_missing)
        reading.modelled -> reading.source
        else -> reading.station.removeSuffix(" Meteorological Station")
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (freshness != null) {
            val status = stringResource(freshness.labelRes())
            Box(Modifier.semantics { stateDescription = status }) { StatusIcon(freshness, 14.dp) }
            Spacer(Modifier.width(5.dp))
        }
        val style = MaterialTheme.typography.labelMedium
        Text("$label · ", style = style.copy(fontWeight = FontWeight.SemiBold), color = OnScene)
        Text(name, Modifier.weight(1f, fill = false), style = style, color = OnSceneSoft,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (reading != null && (freshness == Freshness.Delayed || freshness == Freshness.Stale)) {
            Text(" · " + reading.ageLabel(LocalContext.current, now), style = style, color = OnSceneSoft)
        }
    }
}

@Composable
private fun Hint(text: String, glyph: Glyph, onClick: () -> Unit, leading: Boolean, flip: Boolean = false, flushStart: Boolean = false, modifier: Modifier = Modifier) {
    val g = if (flip) Modifier.graphicsLayer { rotationZ = 180f } else Modifier
    Row(
        modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick).heightIn(min = 48.dp)
            .padding(start = if (flushStart) 0.dp else 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading) GlyphIcon(glyph, OnScene, g, 20.dp)
        // names may take two lines instead of being cut to "Yishun New ..."
        Text(text, style = MaterialTheme.typography.labelLarge, color = OnScene, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).padding(horizontal = 4.dp))
        if (!leading) GlyphIcon(glyph, OnScene, g, 20.dp)
    }
}

@Composable
private fun Chip(
    label: String, value: String, urgent: Boolean = false,
    description: String = "$label $value", onClick: () -> Unit,
) {
    val leading = RoundedCornerShape(100.dp, 5.dp, 5.dp, 100.dp)
    val trailing = RoundedCornerShape(5.dp, 100.dp, 100.dp, 5.dp)
    val edge = if (urgent) Coral.copy(alpha = .45f) else Color.White.copy(alpha = .18f)
    val ink = if (urgent) Color(0xFFFFB59D) else OnScene
    val style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")

    // Both segments share a ripple, a single accessibility label and one 48dp target.
    Box(
        Modifier.clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.action_open_readings), onClick = onClick)
            .heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(IntrinsicSize.Min).clearAndSetSemantics { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                Modifier.fillMaxHeight()
                    .background(if (urgent) Color(0xDF3A1E14) else Color(0x6605060F), leading)
                    .border(1.dp, edge, leading)
                    .padding(start = 11.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (urgent) Box(Modifier.padding(end = 6.dp).size(7.dp).background(Coral, CircleShape))
                Text(label, style = style, color = if (urgent) ink else OnSceneSoft)
            }
            Box(
                Modifier.fillMaxHeight().widthIn(min = 34.dp)
                    .background(if (urgent) Color(0xEA592C20) else Color(0xCC34394D), trailing)
                    .border(1.dp, edge, trailing)
                    .padding(start = 8.dp, end = 11.dp, top = 7.dp, bottom = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(value, style = style, fontWeight = FontWeight.SemiBold, color = ink)
            }
        }
    }
}

@Composable
private fun PageDots(pager: PagerState, count: Int, onOpen: () -> Unit, enabled: Boolean, modifier: Modifier) {
    val label = stringResource(R.string.action_add)
    val onPlaces = pager.currentPage == 0
    val pageDesc = if (onPlaces) label else stringResource(R.string.page_of, pager.currentPage, count) + ", " + label
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val calm = rememberReducedMotion()
    val scale by animateFloatAsState(if (pressed && !calm) 0.96f else 1f, tween(150, easing = FastOutSlowInEasing), label = "press")
    // The dots are the way into Places, so they are one pill: dots, then the mark that says it opens something.
    // The pill is 40dp; the clickable area around it brings the touch target to 48dp.
    Box(
        modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 6.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = pageDesc; role = Role.Button }
            .padding(vertical = 4.dp),
    ) {
        Row(
            Modifier.height(40.dp).clip(CircleShape)
                .background(Color(0xFF05060F).copy(alpha = 0.34f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The leftmost slot is the Places page: a search glyph, because that is what it is for.
            GlyphIcon(Glyph.Search, Color.White.copy(alpha = if (onPlaces) 0.95f else 0.65f), size = 16.dp)
            Spacer(Modifier.width(2.dp))
            if (count > 6) {
                Text(if (onPlaces) stringResource(R.string.action_add) else "${pager.currentPage} / $count",
                    style = MaterialTheme.typography.labelLarge, color = OnScene)
            } else repeat(count) { i ->
                val on = i + 1 == pager.currentPage
                val width = if (on) 22.dp else 7.dp
                Box(Modifier.size(width, 7.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 0.95f else 0.65f)))
            }
        }
    }
}

@Composable
private fun rememberOffline(): Boolean {
    val manager = LocalContext.current.getSystemService(ConnectivityManager::class.java) ?: return false
    fun offline() = manager.getNetworkCapabilities(manager.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true
    var disconnected by remember(manager) { androidx.compose.runtime.mutableStateOf(offline()) }
    androidx.compose.runtime.DisposableEffect(manager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                disconnected = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
            override fun onLost(network: Network) { disconnected = true }
        }
        manager.registerDefaultNetworkCallback(callback, android.os.Handler(android.os.Looper.getMainLooper()))
        disconnected = offline()
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    return disconnected
}

@Composable
private fun TopStatus(state: WeatherState, offline: Boolean, modifier: Modifier) {
    Column(
        modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 12.dp, end = 16.dp),
        horizontalAlignment = Alignment.End,
    ) {
        if (offline && !state.loading) {
            val label = stringResource(R.string.device_offline)
            Box(Modifier.size(32.dp).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                GlyphIcon(Glyph.Offline, OnScene, size = 20.dp)
            }
        } else {
            AnimatedVisibility(state.loading, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut() + slideOutVertically { -it / 2 }) {
                val label = stringResource(R.string.loading_sky)
                LoadingIndicator(Modifier.size(32.dp).semantics { contentDescription = label }, color = Color.White)
            }
        }
    }
}

/** Show recovery actions only when there is no cached weather. TopStatus owns loading. */
@Composable
private fun BoxScope.Empty(state: WeatherState, onTryAgain: () -> Unit) {
    var tried by remember { androidx.compose.runtime.mutableStateOf(false) }
    val coralInk = Color(0xFF2B0A02)
    if (!state.failed && !(tried && state.loading)) return
    Column(
        Modifier.align(Alignment.BottomStart).fillMaxWidth()
            .drawBehind {
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.4f to Color(0xFF05060F).copy(alpha = 0.6f), 1f to Color(0xFF05060F).copy(alpha = 0.9f)))
            }
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 24.dp, end = 24.dp, top = 120.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.error_title), style = MaterialTheme.typography.headlineMedium, color = OnScene)
        Text(
            stringResource(if (tried && !state.loading) R.string.error_still else R.string.error_body),
            style = MaterialTheme.typography.bodyLarge, color = OnSceneSoft,
        )
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = { tried = true; onTryAgain() },
            enabled = !state.loading,
            colors = ButtonDefaults.buttonColors(
                containerColor = Coral, contentColor = coralInk,
                // busy, not disabled: it stays coral so the tap visibly took
                disabledContainerColor = Coral, disabledContentColor = coralInk,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text(stringResource(if (state.loading) R.string.action_trying else R.string.action_retry), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** One authored entrance: fade and rise, staggered, from an already-visible final state. */
@Composable
internal fun Modifier.reveal(visible: Boolean, delayMs: Int): Modifier {
    if (rememberReducedMotion()) return this
    val p by animateFloatAsState(if (visible) 1f else 0f, tween(520, delayMillis = if (visible) delayMs else 0, easing = FastOutSlowInEasing), label = "reveal")
    return this.graphicsLayer {
        alpha = 0.25f + 0.75f * p
        translationY = (1f - p) * 22.dp.toPx()
    }
}

private fun shareWeather(ctx: Context, place: Place, w: PlaceWeather) {
    val now = System.currentTimeMillis()
    val text = if (w.active("temp", now)) {
        ctx.getString(R.string.share_text, place.name, Fmt.temp(w.tempC).roundToInt(), headline(ctx, w, now))
    } else place.name + " · " + headline(ctx, w, now)
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.share_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
