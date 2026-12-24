package app.brolly

import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import app.brolly.data.HereStatus
import app.brolly.data.Locator
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brolly.ui.BrollyTheme
import app.brolly.ui.HomeFeed
import app.brolly.ui.PlacesScreen

class MainActivity : ComponentActivity() {
    private val vm: HomeViewModel by viewModels()

    // Approximate is enough for weather; the system lets the person grant just that.
    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) vm.enableHere() else vm.hereDenied()
    }

    /** Tap on "Use my location": ask, or send the person to settings if Android will no longer show the prompt. */
    private fun useHere() {
        if (Locator.hasPermission(this)) { vm.enableHere(); return }
        val blocked = vm.here.value == HereStatus.Denied && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (blocked) startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        else askLocation.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }

    override fun onResume() {
        super.onResume()
        // allowed in system settings while we were away
        if (vm.here.value == HereStatus.Denied && Locator.hasPermission(this)) vm.enableHere()
        vm.refreshAll()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                while (true) {
                    kotlinx.coroutines.delay(60_000)
                    vm.refreshAll()
                }
            }
        }
        app.brolly.data.UserSettings.init(this)
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            app.brolly.ui.scene.DebugSky.sky = intent.getStringExtra("sky")?.let { s -> app.brolly.data.Sky.entries.firstOrNull { it.name == s } }
            app.brolly.ui.scene.DebugSky.night = if (intent.hasExtra("night")) intent.getBooleanExtra("night", false) else null
            app.brolly.ui.scene.DebugSky.rain = intent.getStringExtra("rain")?.toDoubleOrNull()
            app.brolly.ui.scene.DebugSky.skyline = intent.getStringExtra("skyline")
        }
        setContent {
            BrollyTheme {
                val saved by vm.places.collectAsStateWithLifecycle()
                val states by vm.states.collectAsStateWithLifecycle()
                val results by vm.results.collectAsStateWithLifecycle()
                val searching by vm.searching.collectAsStateWithLifecycle()
                val searchFailed by vm.searchFailed.collectAsStateWithLifecycle()
                var currentId by remember { mutableStateOf<String?>(null) }
                var focusId by remember { mutableStateOf<String?>(null) }
                var showSettings by remember { mutableStateOf(false) }
                val here by vm.here.collectAsStateWithLifecycle()
                val places = saved.map { p ->
                    if (p.id == Locator.HERE_ID && here in listOf(HereStatus.Unavailable, HereStatus.Locating))
                        p.copy(region = "Last known location") else p
                }
                // After a tap on "Use my location", land on it once it has arrived; give up if it never will.
                var awaitingHere by remember { mutableStateOf(false) }
                LaunchedEffect(here, places) {
                    if (awaitingHere && places.any { it.id == Locator.HERE_ID }) { focusId = Locator.HERE_ID; awaitingHere = false }
                    else if (here == HereStatus.Denied || here == HereStatus.Unavailable || here == HereStatus.Off) awaitingHere = false
                }
                val shownId = currentId ?: places.firstOrNull()?.id
                val loaded by vm.loaded.collectAsStateWithLifecycle()

                // No places yet (first launch, or the last one went away): ask, never assume.
                if (places.isEmpty()) {
                    if (loaded) app.brolly.ui.WelcomeScreen(
                        here = here,
                        onUseHere = { awaitingHere = true; useHere() },
                        results = results,
                        searching = searching,
                        searchFailed = searchFailed,
                        onSearch = vm::search,
                        onPick = { p -> vm.add(p); vm.clearSearch() },
                    ) else androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().background(app.brolly.ui.Ink),
                    )
                }

                HomeFeed(
                    places = places,
                    states = states,
                    onPageSettled = { currentId = it.id; vm.show(it.id) },
                    onRetry = { vm.refresh(it.id, force = true) },
                    onTryAgain = { vm.retry(it.id) },
                    onPinStation = { place, kind, station -> vm.pinStation(place.id, kind, station) },
                    placesPage = { active ->
                        PlacesScreen(
                            existing = places,
                            weatherOf = { states[it.id]?.weather },
                            backdrop = states[currentId ?: places.firstOrNull()?.id]?.weather,
                            backdropSkyline = places.firstOrNull { it.id == (currentId ?: places.firstOrNull()?.id) }
                                ?.let { app.brolly.ui.scene.Skylines.forPlace(it) } ?: app.brolly.ui.scene.Skylines.Generic,
                            results = results,
                            searching = searching,
                            searchFailed = searchFailed,
                            onSearch = vm::search,
                            // Add (or just open it if it's already yours) and land on it.
                            onPick = { p ->
                                if (places.none { it.id == p.id }) vm.add(p)
                                vm.clearSearch()
                                focusId = p.id
                            },
                            onOpen = { p -> vm.clearSearch(); focusId = p.id },
                            onMove = { p, by -> vm.move(p.id, by) },
                            onRemove = { vm.remove(it.id) },
                            onRestore = vm::restore,
                            onDismiss = {},
                            embedded = true,
                            active = active,
                            onOpenSettings = { showSettings = true },
                            refreshing = states.values.any { it.loading },
                            onRefresh = vm::pullAll,
                            here = here,
                            onUseHere = { awaitingHere = true; useHere() },
                        )
                    },
                    focusPlaceId = focusId,
                    onFocused = { focusId = null },
                )

                if (showSettings) {
                    app.brolly.ui.SettingsScreen(
                        backdrop = states[shownId]?.weather,
                        backdropSkyline = places.firstOrNull { it.id == shownId }
                            ?.let { app.brolly.ui.scene.Skylines.forPlace(it) } ?: app.brolly.ui.scene.Skylines.Generic,
                        onDismiss = { showSettings = false },
                    )
                }
            }
        }
    }
}
