package app.brolly.ui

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
import app.brolly.data.Freshness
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

private val Soft = Color(0xFFC3CBE0)
private val Faint = Color(0xFF8F9ABF)
private val Hair = Color.White.copy(alpha = 0.14f)
private val RainBlue = Color(0xFF9CC7FF)

/**
 * The second half of a place's page. No card and no sheet: the sky carries on behind it, dimmed,
 * and the content is set straight onto it like the hero above.
 */
fun LazyListScope.details(place: Place, weather: PlaceWeather) {
    val now = System.currentTimeMillis()
    val groups = weather.readings
        .sortedWith(compareBy({ order(it.kind) }, { it.modelled }))
        .groupBy { it.kind }

    item(key = "d-head") {
        val ctx = LocalContext.current
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 64.dp)) {
            Text(place.name, style = MaterialTheme.typography.headlineMedium, color = OnScene, maxLines = 1)
            Spacer(Modifier.size(4.dp))
            Text(headline(ctx, weather), style = MaterialTheme.typography.bodyLarge, color = OnSceneSoft)
        }
    }
    item(key = "d-hours") {
        Column(Modifier.fillMaxWidth().padding(top = 32.dp)) {
            SectionTitle(stringResource(R.string.sheet_next_24))
            Spacer(Modifier.size(14.dp))
            HourStrip(weather.hours)
        }
    }
    item(key = "d-readings") {
        Column(Modifier.fillMaxWidth().padding(top = 36.dp)) {
            SectionTitle(stringResource(R.string.sheet_readings, place.name))
            Spacer(Modifier.size(10.dp))
            Legend()
        }
    }
    groups.forEach { (kind, rows) ->
        item(key = "g-$kind") {
            Text(
                stringResource(kindRes(kind)),
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 26.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleMedium, color = OnSceneSoft,
            )
        }
        items(rows, key = { "r-" + it.kind + it.station + it.observedAtMs }) { r -> ReadingRow(r, now) }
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
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 40.dp).navigationBarsPadding(),
            style = MaterialTheme.typography.labelMedium, color = Faint,
        )
    }
}

private fun order(kind: String) = when (kind) { "temp" -> 0; "rain" -> 1; "air" -> 2; "uv" -> 3; "humidity" -> 4; else -> 5 }

private fun kindRes(kind: String) = when (kind) {
    "temp" -> R.string.kind_temp
    "rain" -> R.string.kind_rain
    "humidity" -> R.string.kind_humidity
    "wind" -> R.string.kind_wind
    "uv" -> R.string.kind_uv
    else -> R.string.kind_air
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLarge, color = OnScene)
}

@Composable
private fun Legend() {
    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LegendItem(Freshness.Live, stringResource(R.string.sheet_legend_live))
        LegendItem(Freshness.Model, stringResource(R.string.sheet_legend_model))
        LegendItem(Freshness.Stale, stringResource(R.string.sheet_legend_stale))
    }
}

@Composable
private fun LegendItem(f: Freshness, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FreshnessLine(f, Soft, height = 22.dp)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Soft)
    }
}

@Composable
private fun ReadingRow(r: Reading, now: Long) {
    val ctx = LocalContext.current
    val f = r.freshness(now)
    val value = when {
        r.kind == "temp" -> "%.1f°".format(r.value)
        r.kind == "uv" -> "${r.value.roundToInt()} · ${uvLabel(ctx, uvBand(r.value))}"
        r.kind == "air" -> r.value.roundToInt().toString()
        r.kind == "rain" -> "%.1f mm".format(r.value)
        else -> "${r.value.roundToInt()} ${r.unit}"
    }
    val label = stringResource(kindRes(r.kind))
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$label $value, ${r.station}, ${f.name}" }) {
        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = Hair)
        Row(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FreshnessLine(f, OnScene, height = 34.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(r.station, style = MaterialTheme.typography.bodyLarge, color = OnScene, maxLines = 1)
                Text("${r.source} · ${ageText(ctx, r.ageMinutes(now))}", style = MaterialTheme.typography.labelMedium, color = Soft, maxLines = 1)
            }
            Text(value, style = MaterialTheme.typography.titleLarge, color = OnScene)
        }
    }
}

/** Hours as columns on the sky: temperature on top, rain as a bar that grows with the amount. */
@Composable
private fun HourStrip(hours: List<HourPoint>) {
    val fmt = remember { SimpleDateFormat("ha", Locale.getDefault()) }
    LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        items(hours, key = { it.timeMs }) { h ->
            val rainy = h.rainMm >= 0.2
            Column(Modifier.width(58.dp).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(fmt.format(Date(h.timeMs)).lowercase(), style = MaterialTheme.typography.labelMedium, color = Soft)
                SkyGlyph(h.sky, h.isDay, Modifier.padding(vertical = 6.dp), 34.dp)
                Text("${h.tempC.roundToInt()}°", style = MaterialTheme.typography.titleMedium, color = OnScene)
                Box(Modifier.padding(top = 10.dp).height(56.dp), contentAlignment = Alignment.BottomCenter) {
                    val bar = if (rainy) (6f + 50f * (h.rainMm.toFloat() / 4f).coerceAtMost(1f)).dp else 2.dp
                    Box(Modifier.width(8.dp).height(bar).clip(RoundedCornerShape(4.dp)).background(if (rainy) RainBlue else Hair))
                }
                Text(if (rainy) "%.1f mm".format(h.rainMm) else " ", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = RainBlue)
            }
        }
    }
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
    results: List<Place>,
    searching: Boolean,
    searchFailed: Boolean,
    onSearch: (String) -> Unit,
    onPick: (Place) -> Unit,
    onOpen: (Place) -> Unit,
    onMove: (Place, Int) -> Unit,
    onRemove: (Place) -> Unit,
    onRestore: (Place, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val enter = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    var removed by remember { mutableStateOf<Pair<Place, Int>?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val focus = remember { FocusRequester() }
    val closeLabel = stringResource(R.string.action_close)

    fun leave(then: () -> Unit) {
        scope.launch { enter.targetState = false; kotlinx.coroutines.delay(240); then() }
    }

    androidx.activity.compose.BackHandler(enabled = enter.targetState) { leave(onDismiss) }
    LaunchedEffect(query) {
        if (query.trim().length >= 2) {
            kotlinx.coroutines.delay(350)
            onSearch(query)
        }
    }
    // With a list to manage, the keyboard waits for a tap; a new user with no places gets it straight away.
    LaunchedEffect(Unit) { if (existing.size <= 1) { kotlinx.coroutines.delay(280); runCatching { focus.requestFocus() } } }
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
                    active = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF05060F).copy(alpha = 0.74f), Color(0xFF05060F).copy(alpha = 0.88f))),
                ),
            )
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.add_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = OnScene)
                    Box(
                        Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { leave(onDismiss) }
                            .semantics { contentDescription = closeLabel },
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(Glyph.Close, OnScene, size = 24.dp) }
                }
                Spacer(Modifier.size(14.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).focusRequester(focus),
                    placeholder = { Text(stringResource(R.string.add_hint), color = Soft) },
                    leadingIcon = { GlyphIcon(Glyph.Search, Soft) },
                    trailingIcon = {
                        if (query.isNotEmpty()) Box(
                            Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { query = "" }
                                .semantics { contentDescription = closeLabel },
                            contentAlignment = Alignment.Center,
                        ) { GlyphIcon(Glyph.Close, Soft, size = 20.dp) }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedContainerColor = Color.White.copy(alpha = 0.08f), unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                        focusedBorderColor = Coral, unfocusedBorderColor = Hair, cursorColor = Coral,
                    ),
                )
                Spacer(Modifier.size(8.dp))
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when {
                        searching -> LoadingIndicator(Modifier.align(Alignment.TopCenter).padding(top = 48.dp).size(56.dp), color = Color.White)
                        query.trim().length < 2 -> LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
                            item {
                                Text(stringResource(R.string.add_yours), Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium, color = OnSceneSoft)
                                if (existing.size > 1) Text(stringResource(R.string.places_hint), Modifier.padding(start = 24.dp, bottom = 10.dp), style = MaterialTheme.typography.labelMedium, color = Soft)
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
                                    onRemove = { removed = p to i; onRemove(p) },
                                    modifier = if (draggingId == p.id) Modifier else Modifier.animateItem(),
                                )
                            }
                            if (existing.size <= 1) item {
                                Text(stringResource(R.string.add_last), Modifier.padding(start = 24.dp, top = 12.dp), style = MaterialTheme.typography.labelMedium, color = Soft)
                            }
                        }
                        results.isEmpty() -> Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp)) {
                            Text(stringResource(if (searchFailed) R.string.add_offline else R.string.add_empty), style = MaterialTheme.typography.bodyLarge, color = Soft)
                            if (searchFailed) {
                                Spacer(Modifier.size(12.dp))
                                Box(
                                    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).clickable { onSearch(query) }.padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) { Text(stringResource(R.string.action_retry), style = MaterialTheme.typography.labelLarge, color = Coral) }
                            }
                        }
                        else -> LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
                            items(results, key = { it.id }) { p ->
                                ResultRow(p, saved = existing.any { it.id == p.id }) { leave { onPick(p) } }
                            }
                        }
                    }
                }
            }
            // Done sits at the bottom, in thumb reach; the X at the top stays for habit.
            Box(
                Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(bottom = 16.dp)
                    .heightIn(min = 52.dp).widthIn(min = 140.dp).clip(RoundedCornerShape(26.dp))
                    .background(Color.White.copy(alpha = 0.14f)).clickable { leave(onDismiss) }.padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.action_done), style = MaterialTheme.typography.titleMedium, color = OnScene) }
            // Undo for a removal: five seconds, above Done.
            androidx.compose.animation.AnimatedVisibility(
                removed != null,
                Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 84.dp),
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
    modifier: Modifier = Modifier,
) {
    val openLabel = stringResource(R.string.open_place, p.name)
    val upLabel = stringResource(R.string.move_up, p.name)
    val downLabel = stringResource(R.string.move_down, p.name)
    val removeLabel = stringResource(R.string.remove_place, p.name)
    val gripLabel = stringResource(R.string.reorder_handle, p.name)
    val canRemove = count > 1
    val currentIndex by androidx.compose.runtime.rememberUpdatedState(index)
    val currentCount by androidx.compose.runtime.rememberUpdatedState(count)
    val move by androidx.compose.runtime.rememberUpdatedState(onMove)
    val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { RowHeight.toPx() }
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
                    if (index > 0) add(CustomAccessibilityAction(upLabel) { onMove(-1); true })
                    if (index < count - 1) add(CustomAccessibilityAction(downLabel) { onMove(1); true })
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
                Modifier.fillMaxWidth().height(RowHeight)
                    .background(if (dragging) Color(0xFF1C2344) else Color.Transparent)
                    .clickable(onClickLabel = openLabel, onClick = onOpen)
                    .padding(start = 8.dp, end = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (count > 1) Box(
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
                                else if (offset < -rowPx / 2 && currentIndex > 0) { move(-1); offset += rowPx }
                                onDrag(offset)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { GlyphIcon(Glyph.Grip, Soft, size = 24.dp) } else Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleLarge, color = OnScene, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    val sub = listOf(p.region, p.country).filter { it.isNotBlank() }.joinToString(", ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = Soft, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                if (w != null) Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    SkyGlyph(w.sky, w.isDay, Modifier, 28.dp)
                    Text("${w.tempC.roundToInt()}°", style = MaterialTheme.typography.labelLarge, color = OnScene)
                }
            }
        }
    }
}

private val RowHeight = 84.dp
/** A search result: tap to add it, or to open it if it's already yours (marked "Added"). */
@Composable
private fun ResultRow(p: Place, saved: Boolean, onClick: () -> Unit) {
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
