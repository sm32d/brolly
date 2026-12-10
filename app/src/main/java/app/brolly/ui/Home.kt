package app.brolly.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.brolly.R
import app.brolly.data.Freshness
import app.brolly.data.Place
import app.brolly.data.PlaceWeather
import app.brolly.data.Sky
import app.brolly.data.WeatherState
import app.brolly.data.uvBand
import app.brolly.ui.scene.SkyScene
import app.brolly.ui.scene.hazeFromAir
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
    onAdd: () -> Unit,
    focusPlaceId: String? = null,
    onFocused: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (places.isEmpty()) return
    val pager = rememberPagerState(pageCount = { places.size })
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    // Places screen asked to show one place (opened, added or restored): glide the feed to it.
    LaunchedEffect(focusPlaceId, places) {
        val id = focusPlaceId ?: return@LaunchedEffect
        val index = places.indexOfFirst { it.id == id }
        if (index >= 0) {
            pager.animateScrollToPage(index)
            onFocused()
        }
    }

    LaunchedEffect(pager.settledPage, places.size) {
        places.getOrNull(pager.settledPage)?.let(onPageSettled)
    }

    Box(modifier.fillMaxSize().background(Ink)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { places[it].id }) { page ->
            val place = places[page]
            val state = states[place.id] ?: WeatherState(loading = true)
            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
            PlacePage(
                place = place,
                state = state,
                shift = offset.coerceIn(-1f, 1f),
                visible = abs(offset) < 1.01f,
                settled = page == pager.settledPage && abs(pager.currentPageOffsetFraction) < 0.01f,
                nextName = places.getOrNull(page + 1)?.name,
                onRetry = { onRetry(place) },
                onAdd = onAdd,
                onShare = { state.weather?.let { shareWeather(ctx, place, it) } },
                onNext = { if (page + 1 < places.size) scope.launch { pager.animateScrollToPage(page + 1) } },
            )
        }
        PageDots(pager, places.size, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun PlacePage(
    place: Place,
    state: WeatherState,
    shift: Float,
    visible: Boolean,
    settled: Boolean,
    nextName: String?,
    onRetry: () -> Unit,
    onAdd: () -> Unit,
    onShare: () -> Unit,
    onNext: () -> Unit,
) {
    val w = state.weather
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        // 0 at rest, 1 once the panel has fully covered the hero
        val depth by remember(heightPx) {
            derivedStateOf { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / heightPx).coerceIn(0f, 1f) }
        }

        SkyScene(
            sky = app.brolly.ui.scene.DebugSky.sky ?: w?.sky ?: Sky.Overcast,
            isDay = app.brolly.ui.scene.DebugSky.night?.not() ?: w?.isDay ?: true,
            rainMmH = app.brolly.ui.scene.DebugSky.rain ?: w?.rainMmH ?: 0.0,
            windKmh = w?.windKmh ?: 8.0,
            hazeLevel = hazeFromAir(w?.air?.value),
            shift = shift,
            active = visible,
            modifier = Modifier.fillMaxSize(),
        )
        // the sky quietens as the readings come up, so the panel reads as the next layer
        Box(Modifier.fillMaxSize().drawBehind { drawRect(Color(0xFF05060F).copy(alpha = 0.72f * depth)) })

        // Back from the readings returns to the sky first, then leaves the app
        androidx.activity.compose.BackHandler(enabled = list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0) {
            scope.launch { list.animateScrollToItem(0) }
        }
        LazyColumn(Modifier.fillMaxSize(), state = list, userScrollEnabled = w != null) {
            item(key = "hero") {
                Box(
                    Modifier.fillParentMaxSize()
                        .graphicsLayer {
                            val d = depth
                            alpha = (1f - d * 3.2f).coerceIn(0f, 1f)
                        },
                ) {
                    if (w == null) {
                        Empty(state, onRetry)
                    } else {
                        Info(
                            place, w, settled, nextName, onNext,
                            onDetails = { scope.launch { list.animateScrollToItem(1) } },
                            modifier = Modifier.align(Alignment.BottomStart),
                        )
                        Rail(onAdd, onShare, settled, Modifier.align(Alignment.CenterEnd))
                    }
                }
            }
            if (w != null) details(place, w)
        }

        // content slides under the clock and place dots: a soft top fade keeps both legible
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp)
                .drawBehind {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF05060F).copy(alpha = maxOf(0.34f, 0.85f * depth)), Color.Transparent)))
                },
        )
        TopStatus(state, w, Modifier.align(Alignment.TopEnd))
    }
}

// ---------------------------------------------------------------------------------------

@Composable
private fun Info(
    place: Place,
    w: PlaceWeather,
    settled: Boolean,
    nextName: String?,
    onNext: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier,
) {
    val ctx = LocalContext.current
    val now = System.currentTimeMillis()
    val temp by animateFloatAsState(w.tempC.toFloat(), tween(1100, easing = FastOutSlowInEasing), label = "temp")
    val tempDesc = stringResource(R.string.temp_desc, temp.roundToInt())
    val air = w.air
    val ageMin = ((now - w.tempObservedAtMs) / 60_000L).toInt().coerceAtLeast(0)
    val fresh = if (w.tempModelled) Freshness.Model else if (ageMin > 10) Freshness.Stale else Freshness.Live

    Column(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 24.dp, end = 92.dp, bottom = 12.dp),
    ) {
        Column(Modifier.reveal(settled, 0)) {
            Text(place.name, style = MaterialTheme.typography.headlineMedium, color = OnScene, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOf(place.region, place.country).filter { it.isNotBlank() }.joinToString(", ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.labelMedium, color = OnSceneSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.reveal(settled, 70), verticalAlignment = Alignment.Top) {
            Text(
                "${temp.roundToInt()}",
                // large system font scales must not push the hints off-screen: cap the hero numeral at 1.3x
                style = MaterialTheme.typography.displayLarge.let { s ->
                    val fs = LocalDensity.current.fontScale
                    if (fs > 1.3f) s.copy(fontSize = s.fontSize * (1.3f / fs), lineHeight = s.lineHeight * (1.3f / fs)) else s
                },
                color = OnScene,
                modifier = Modifier.semantics { contentDescription = tempDesc },
            )
            Text("°", fontSize = 40.sp, fontWeight = FontWeight.Light, color = OnScene, modifier = Modifier.padding(top = 10.dp))
        }
        Text(headline(ctx, w), style = MaterialTheme.typography.bodyLarge, color = OnScene, modifier = Modifier.reveal(settled, 140))
        Spacer(Modifier.height(14.dp))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(Modifier.reveal(settled, 210), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (air != null) Chip(stringResource(R.string.chip_air, air.scale, air.value))
            w.uv?.let { Chip(stringResource(R.string.chip_uv, uvLabel(ctx, uvBand(it)))) }
            if (w.rainMmH >= 0.1) Chip(stringResource(R.string.chip_rain, "%.1f".format(w.rainMmH)))
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.reveal(settled, 280), verticalAlignment = Alignment.CenterVertically) {
            FreshnessLine(fresh, OnScene, height = 18.dp)
            Spacer(Modifier.size(8.dp))
            val source = if (w.tempModelled) stringResource(R.string.model_at, ageText(ctx, ageMin))
            else stringResource(R.string.measured_at, w.tempSource, ageText(ctx, ageMin))
            Text(source, style = MaterialTheme.typography.labelMedium, color = OnSceneSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.reveal(settled, 340), verticalAlignment = Alignment.CenterVertically) {
            Hint(stringResource(R.string.action_stations), Glyph.ChevronUp, onDetails, leading = true)
            Spacer(Modifier.weight(1f, fill = false).widthIn(min = 20.dp))
            if (nextName != null) Hint(nextName, Glyph.ChevronRight, onNext, leading = false)
        }
    }
}

@Composable
private fun Hint(text: String, glyph: Glyph, onClick: () -> Unit, leading: Boolean) {
    Row(
        Modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading) GlyphIcon(glyph, OnScene, size = 22.dp)
        Text(text, style = MaterialTheme.typography.labelLarge, color = OnScene, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.dp).padding(horizontal = 4.dp))
        if (!leading) GlyphIcon(glyph, OnScene, size = 22.dp)
    }
}

@Composable
private fun Chip(text: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF05060F).copy(alpha = 0.34f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
    ) {
        Text(text, Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelLarge, color = OnScene, maxLines = 1)
    }
}

@Composable
private fun Rail(onAdd: () -> Unit, onShare: () -> Unit, settled: Boolean, modifier: Modifier) {
    Column(
        modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(end = 14.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RailButton(Glyph.Places, stringResource(R.string.action_add), onAdd, Modifier.reveal(settled, 120))
        RailButton(Glyph.Share, stringResource(R.string.action_share), onShare, Modifier.reveal(settled, 180))
    }
}

@Composable
private fun RailButton(glyph: Glyph, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label; role = Role.Button }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF05060F).copy(alpha = 0.4f)),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(glyph, Color.White, size = 24.dp) }
        Text(
            label, Modifier.padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF05060F).copy(alpha = 0.4f)).padding(horizontal = 7.dp, vertical = 2.dp), color = OnScene,
            style = MaterialTheme.typography.labelSmall.copy(shadow = Shadow(Color(0xCC05060F), Offset(0f, 2f), 6f)),
        )
    }
}

@Composable
private fun PageDots(pager: PagerState, count: Int, modifier: Modifier) {
    if (count < 2) return
    val pageDesc = stringResource(R.string.page_of, pager.currentPage + 1, count)
    Row(
        modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 14.dp)
            .semantics { contentDescription = pageDesc },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            val on = i == pager.currentPage
            val width by animateDpAsState(if (on) 22.dp else 7.dp, spring(Spring.DampingRatioMediumBouncy), label = "dot")
            Box(Modifier.size(width, 7.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 0.95f else 0.65f)))
        }
    }
}

@Composable
private fun TopStatus(state: WeatherState, w: PlaceWeather?, modifier: Modifier) {
    Column(
        modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp, end = 16.dp),
        horizontalAlignment = Alignment.End,
    ) {
        AnimatedVisibility(state.loading, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut() + slideOutVertically { -it / 2 }) {
            LoadingIndicator(Modifier.size(44.dp), color = Color.White)
        }
        if (state.failed && w != null && !state.loading) {
            val ctx = LocalContext.current
            val ageMin = ((System.currentTimeMillis() - w.fetchedAtMs) / 60_000L).toInt()
            // below the place dots, never on top of them
            Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFF05060F).copy(alpha = 0.5f), modifier = Modifier.padding(top = 36.dp).widthIn(max = 220.dp)) {
                Text(stringResource(R.string.offline_notice, ageText(ctx, ageMin)), Modifier.padding(10.dp), style = MaterialTheme.typography.labelMedium, color = OnScene)
            }
        }
    }
}

@Composable
private fun BoxScope.Empty(state: WeatherState, onRetry: () -> Unit) {
    Column(
        Modifier.align(Alignment.Center).padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.failed && !state.loading) {
            Text(stringResource(R.string.error_title), style = MaterialTheme.typography.titleLarge, color = OnScene)
            Text(stringResource(R.string.error_body), style = MaterialTheme.typography.bodyMedium, color = OnSceneSoft)
            Button(onRetry, colors = ButtonDefaults.buttonColors(containerColor = Coral, contentColor = Color(0xFF2B0A02)), modifier = Modifier.height(52.dp)) {
                Text(stringResource(R.string.action_retry), style = MaterialTheme.typography.labelLarge)
            }
        } else {
            LoadingIndicator(Modifier.size(72.dp), color = Color.White)
            Text(stringResource(R.string.loading_sky), style = MaterialTheme.typography.titleMedium, color = OnScene)
        }
    }
}

/** One authored entrance: fade and rise, staggered, from an already-visible final state. */
@Composable
private fun Modifier.reveal(visible: Boolean, delayMs: Int): Modifier {
    val p by animateFloatAsState(if (visible) 1f else 0f, tween(520, delayMillis = if (visible) delayMs else 0, easing = FastOutSlowInEasing), label = "reveal")
    return this.graphicsLayer {
        alpha = 0.25f + 0.75f * p
        translationY = (1f - p) * 22.dp.toPx()
    }
}

private fun shareWeather(ctx: Context, place: Place, w: PlaceWeather) {
    val text = ctx.getString(R.string.share_text, place.name, w.tempC.roundToInt(), headline(ctx, w))
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.share_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
