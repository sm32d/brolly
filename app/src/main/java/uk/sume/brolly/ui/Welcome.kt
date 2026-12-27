package uk.sume.brolly.ui

import uk.sume.brolly.data.SearchPhase
import uk.sume.brolly.data.SearchState

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import uk.sume.brolly.R
import uk.sume.brolly.data.HereStatus
import uk.sume.brolly.data.Place
import uk.sume.brolly.data.Sky
import uk.sume.brolly.ui.scene.SkyScene
import uk.sume.brolly.ui.scene.Skylines

private val Scrim = Color(0xFF05060F)
private val OnCoral = Color(0xFF2B0A02)

/**
 * First launch, or no places left. The app never picks a place for anyone, so the question is asked on the
 * same live sky as every place page, set bottom-left on a dark ground like the hero. Two honest ways in: use where
 * the phone is, or search for a place. Nothing is requested until a tap. Searching dims the sky (it does not
 * cover it) and lifts the results above the field, which stays in thumb reach over the keyboard.
 *
 * The sky here is ambient, not data: partly cloudy, day or night by the phone's clock, until a place gives it a real one.
 */
@Composable
fun WelcomeScreen(
    here: HereStatus,
    onUseHere: () -> Unit,
    search: SearchState,
    onSubmit: () -> Unit,
    onSearch: (String) -> Unit,
    onPick: (Place) -> Unit,
) {
    val query = search.query
    val results = search.results
    val searching = search.searching
    val searchFailed = search.phase == SearchPhase.Failed
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val searchActive = query.trim().length >= 2
    // Same authored entrance as the hero: fade and rise, staggered.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    val hour = remember { java.time.LocalTime.now().hour }
    val busy = here == HereStatus.Locating
    val title = stringResource(if (here == HereStatus.LocationOff) R.string.location_settings else R.string.here_use)
    val note = when (here) {
        HereStatus.Locating -> stringResource(R.string.here_locating)
        HereStatus.Denied -> stringResource(R.string.here_denied)
        HereStatus.LocationOff -> stringResource(R.string.location_off)
        HereStatus.Unavailable -> stringResource(R.string.here_unavailable)
        else -> stringResource(R.string.welcome_privacy)
    }
    val clearLabel = stringResource(R.string.action_close)
    // dim, don't cover: the sky quietens while results are on it
    val dim by animateColorAsState(if (searchActive) Scrim.copy(alpha = 0.86f) else Color.Transparent, tween(320), label = "dim")

    Box(Modifier.fillMaxSize().background(Ink)) {
        SkyScene(
            sky = Sky.PartlyCloudy,
            isDay = hour in 6..18,
            rainMmH = 0.0,
            windKmh = 10.0,
            hazeLevel = 0f,
            shift = 0f,
            active = !searchActive,
            modifier = Modifier.fillMaxSize(),
            skyline = Skylines.Generic,
        )
        // the dark ground under the type: rises from the horizon to the bottom, as on a place page
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(Brush.verticalGradient(0.38f to Color.Transparent, 0.62f to Scrim.copy(alpha = 0.5f), 1f to Scrim.copy(alpha = 0.88f)))
                drawRect(dim)
            },
        )
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
            // Results take the room above the field while searching; otherwise the sky does.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    !searchActive -> Unit
                    searching -> LoadingIndicator(Modifier.align(Alignment.Center).size(56.dp), color = Color.White)
                    results.isEmpty() -> Text(
                        stringResource(if (searchFailed) R.string.add_offline else R.string.add_empty),
                        Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp, vertical = 16.dp),
                        style = MaterialTheme.typography.bodyLarge, color = OnSceneSoft,
                    )
                    else -> LazyColumn(Modifier.fillMaxSize(), reverseLayout = true) {
                        // reverseLayout starts at the bottom, so the best match sits next to the field
                        items(results, key = { it.id }) { p ->
                            // the field leaves the screen with the welcome page; the keyboard must not outlive it
                            ResultRow(p, saved = false) { focus.clearFocus(); keyboard?.hide(); onPick(p) }
                        }
                    }
                }
            }
            Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
                AnimatedVisibility(
                    !searchActive,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(200)),
                ) {
                    Column {
                        Text(
                            stringResource(R.string.welcome_title), Modifier.reveal(shown, 0),
                            style = MaterialTheme.typography.headlineMedium, color = OnScene,
                        )
                        Text(
                            stringResource(R.string.welcome_body), Modifier.padding(top = 6.dp).reveal(shown, 70),
                            style = MaterialTheme.typography.bodyLarge, color = OnSceneSoft,
                        )
                        Spacer(Modifier.height(22.dp))
                        // The one pressable colour on the screen: it is the one thing to do.
                        Row(
                            Modifier.reveal(shown, 140).fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(Coral)
                                .clickable(enabled = !busy) { focus.clearFocus(); keyboard?.hide(); onUseHere() }
                                .semantics(mergeDescendants = true) { contentDescription = title }
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            if (busy) LoadingIndicator(Modifier.size(28.dp), color = OnCoral) else GlyphIcon(Glyph.Pin, OnCoral, size = 24.dp)
                            Spacer(Modifier.size(10.dp))
                            Text(if (busy) stringResource(R.string.here_locating) else title, style = MaterialTheme.typography.titleMedium, color = OnCoral)
                        }
                        Text(
                            note, Modifier.padding(top = 10.dp, start = 4.dp).reveal(shown, 210),
                            style = MaterialTheme.typography.labelMedium, color = OnSceneSoft,
                        )
                        Spacer(Modifier.height(18.dp))
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = onSearch,
                    modifier = Modifier.fillMaxWidth().reveal(shown, 280),
                    placeholder = { Text(stringResource(R.string.welcome_search_hint), color = OnSceneSoft) },
                    leadingIcon = { GlyphIcon(Glyph.Search, OnSceneSoft) },
                    trailingIcon = {
                        if (query.isNotEmpty()) Box(
                            Modifier.size(48.dp).clip(CircleShape).clickable { onSearch("") }.semantics { contentDescription = clearLabel },
                            contentAlignment = Alignment.Center,
                        ) { GlyphIcon(Glyph.Close, OnSceneSoft, size = 20.dp) }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        // the scrim-black pill from the chips: text on the sky always has a dark ground
                        focusedContainerColor = Scrim.copy(alpha = 0.5f), unfocusedContainerColor = Scrim.copy(alpha = 0.34f),
                        focusedBorderColor = Coral, unfocusedBorderColor = Color.White.copy(alpha = 0.22f), cursorColor = Coral,
                    ),
                )
            }
        }
    }
}
