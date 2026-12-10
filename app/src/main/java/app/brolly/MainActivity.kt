package app.brolly

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brolly.ui.BrollyTheme
import app.brolly.ui.HomeFeed
import app.brolly.ui.PlacesScreen

class MainActivity : ComponentActivity() {
    private val vm: HomeViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        vm.refreshAll()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        app.brolly.data.UserSettings.init(this)
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            app.brolly.ui.scene.DebugSky.sky = intent.getStringExtra("sky")?.let { s -> app.brolly.data.Sky.entries.firstOrNull { it.name == s } }
            app.brolly.ui.scene.DebugSky.night = if (intent.hasExtra("night")) intent.getBooleanExtra("night", false) else null
            app.brolly.ui.scene.DebugSky.rain = intent.getStringExtra("rain")?.toDoubleOrNull()
            app.brolly.ui.scene.DebugSky.skyline = intent.getStringExtra("skyline")
        }
        setContent {
            BrollyTheme {
                val places by vm.places.collectAsStateWithLifecycle()
                val states by vm.states.collectAsStateWithLifecycle()
                val results by vm.results.collectAsStateWithLifecycle()
                val searching by vm.searching.collectAsStateWithLifecycle()
                val searchFailed by vm.searchFailed.collectAsStateWithLifecycle()
                var currentId by remember { mutableStateOf<String?>(null) }
                var focusId by remember { mutableStateOf<String?>(null) }
                var showSettings by remember { mutableStateOf(false) }
                val shownId = currentId ?: places.firstOrNull()?.id

                HomeFeed(
                    places = places,
                    states = states,
                    onPageSettled = { currentId = it.id; vm.refresh(it.id) },
                    onRetry = { vm.refresh(it.id, force = true) },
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
