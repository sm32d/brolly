package uk.sume.brolly

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import uk.sume.brolly.data.HereStatus
import uk.sume.brolly.data.Locator
import uk.sume.brolly.data.PlaceSearch
import uk.sume.brolly.data.Place
import uk.sume.brolly.data.Repository
import uk.sume.brolly.data.Singapore
import uk.sume.brolly.data.pm25Failure
import uk.sume.brolly.data.pm25Log
import uk.sume.brolly.data.regionalPeriods
import uk.sume.brolly.data.hasFreshNowcast
import kotlinx.coroutines.flow.first
import uk.sume.brolly.data.WeatherState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineStart

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val access = uk.sume.brolly.data.WeatherAccess.get(app)
    private val repo = access.repository
    private fun redrawWidgets() = uk.sume.brolly.widgets.Widgets.changed(getApplication())
    // Main-thread queue. A swipe promotes the visible page without cancelling other downloads.
    private val pending = linkedMapOf<String, suspend () -> Unit>()
    private var running = 0
    private var visible: String? = null

    fun show(id: String) {
        visible = id
        if (ready) refresh(id)
    }

    private fun drain() {
        while (running < 3 && pending.isNotEmpty()) {
            val key = visible?.takeIf { it in pending } ?: pending.keys.first()
            val task = pending.remove(key) ?: continue
            running++
            viewModelScope.launch {
                try { task() } finally { running--; drain() }
            }
        }
    }

    private val versions = mutableMapOf<String, Long>()
    private var fixVersion = 0L
    private var pendingHere: Place? = null

    private fun invalidate(id: String, keepWeather: Boolean = false) {
        pendingHere = null
        versions[id] = (versions[id] ?: 0L) + 1
        pending.remove(id)
        if (keepWeather) put(id) { it.copy(loading = false) } else _states.update { it - id }
        lastTry.remove(id)
    }

    private val _places = MutableStateFlow<List<Place>>(emptyList())
    val places: StateFlow<List<Place>> = _places.asStateFlow()

    private val _states = MutableStateFlow<Map<String, WeatherState>>(emptyMap())
    val states: StateFlow<Map<String, WeatherState>> = _states.asStateFlow()

    val search = PlaceSearch(viewModelScope)

    private val lastTry = HashMap<String, Long>()

    private val _here = MutableStateFlow(HereStatus.Off)
    val here: StateFlow<HereStatus> = _here.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    /** Saved places have been read. Until then an empty list means "not yet", not "first launch". */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private var ready = false     // places are loaded; before that a location fix would be overwritten
    private var locating = false
    private var lastFixAt = 0L

    /** Called when the app comes back to the foreground: stale places refresh, fresh ones are left alone. */
    fun refreshAll() {
        if (!ready) return
        locate() // a moved phone changes the first page; refresh below then sees the new coordinates
        _places.value.sortedBy { it.id != visible }.forEach { refresh(it.id) }
    }

    /** A partial Open-Meteo response can count as fresh while both NEA forecasts are missing. */
    fun reconnect() {
        if (!ready) return
        _places.value.sortedBy { it.id != visible }.forEach { place ->
            viewModelScope.launch {
                val id = place.id
                val state = states.first { it[id]?.loading != true }[id]
                val weather = state?.weather
                val local = Singapore.covers(place)
                val now = System.currentTimeMillis()
                if (weather != null && !state.failed && now - weather.fetchedAtMs in 0L until 300_000L &&
                    (!local || (weather.neaDays && weather.hasFreshNowcast(now) &&
                        weather.regionalPeriods(now).isNotEmpty()))) return@launch

                // Wait out both limits instead of silently dropping the reconnect refresh.
                val version = versions[id]
                val remaining = lastTry[id]?.let { 20_000L - (SystemClock.elapsedRealtime() - it) } ?: 0L
                delay(maxOf(remaining, if (local) Singapore.remainingCooldownMs() else 0L))
                if (versions[id] == version) refresh(id, force = true, feedback = false)
            }
        }
    }

    /** Pull-to-refresh on the Places page: every place, past the 5-minute freshness rule but never past the 20 s per-place limit. */
    fun pullAll() {
        locate(force = true)
        val list = _places.value.sortedBy { it.id != visible }
        val now = SystemClock.elapsedRealtime()
        val allLimited = list.all { p -> lastTry[p.id]?.let { now - it < 20_000L } == true }
        list.forEachIndexed { i, p -> refresh(p.id, force = true, feedback = allLimited && i == 0) }
    }

    init {
        viewModelScope.launch {
            // If location was revoked in system settings while the app was closed, quietly go back to Off.
            if (repo.hereEnabled && !Locator.hasPermission(getApplication())) disableHere()
            val here = if (repo.hereEnabled) repo.loadHere() else null
            val list = listOfNotNull(here) + repo.loadPlaces()
            RainAlerts.sync(getApplication(), list)
            // The ViewModel survives backgrounding. Subscribe before reading disk so a worker
            // finishing during startup cannot be missed or overwritten by an older disk read.
            viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
                access.updates.collect { (place, weather) ->
                    if (place !in (if (ready) _places.value else list)) return@collect
                    put(place.id) { it.acceptCached(weather) }
                }
            }
            // Cache first: the app is usable before any request returns.
            list.forEach { p -> repo.cached(p)?.let { cached -> put(p.id) { it.copy(weather = it.weather ?: cached) } } }
            _places.value = list
            _loaded.value = true
            if (repo.hereEnabled) _here.value = HereStatus.Locating
            list.sortedBy { it.id != visible }.forEach { refresh(it.id) }
            ready = true
            locate(force = true)
        }
    }

    // ---- current location ---------------------------------------------------

    /** Permission was just granted: switch it on and go find the phone. */
    fun enableHere() {
        repo.hereEnabled = true
        _here.value = if (_places.value.any { it.id == Locator.HERE_ID }) HereStatus.On else HereStatus.Locating
        locate(force = true)
    }

    fun hereDenied() { _here.value = HereStatus.Denied }

    fun disableHere() {
        fixVersion++
        locating = false
        invalidate(Locator.HERE_ID)
        repo.hereEnabled = false
        _here.value = HereStatus.Off
        _places.update { list -> list.filterNot { it.id == Locator.HERE_ID } }
        viewModelScope.launch { repo.saveHere(null); redrawWidgets() }
    }

    /**
     * Find the phone. The first page follows it: a fix within a kilometre of the last one keeps the same place
     * (no new name lookup, no forced refresh); a bigger move renames it and refreshes its weather straight away.
     */
    fun locate(force: Boolean = false) {
        val ctx = getApplication<Application>()
        if (!ready || !repo.hereEnabled || locating) return
        if (!Locator.hasPermission(ctx)) { disableHere(); _here.value = HereStatus.Denied; return }
        if (!Locator.isEnabled(ctx)) {
            _here.value = HereStatus.LocationOff
            return
        }
        if (!force && _here.value != HereStatus.LocationOff && System.currentTimeMillis() - lastFixAt < 5 * 60_000L) return
        locating = true
        val version = ++fixVersion
        viewModelScope.launch {
            try {
                val old = _places.value.firstOrNull { it.id == Locator.HERE_ID }
                if (old == null) _here.value = HereStatus.Locating
                val fix = Locator.current(ctx)
                if (version != fixVersion) return@launch
                if (fix == null) {
                    _here.value = if (Locator.isEnabled(ctx)) HereStatus.Unavailable else HereStatus.LocationOff
                    return@launch
                }
                lastFixAt = System.currentTimeMillis()
                val apart = FloatArray(1)
                if (old != null) android.location.Location.distanceBetween(old.lat, old.lon, fix.latitude, fix.longitude, apart)
                // a spot that only got the plain label (offline, or a bare "Singapore") is named again on the next fix
                val unnamed = old != null && old.country.isBlank()
                val moved = old == null || apart[0] > 1_000f
                if (!moved && pendingHere != null) invalidate(Locator.HERE_ID, keepWeather = true)
                if (moved || unnamed) {
                    _here.value = HereStatus.Locating
                    val lat = if (moved) fix.latitude else requireNotNull(old).lat
                    val lon = if (moved) fix.longitude else requireNotNull(old).lon
                    val place = Locator.name(ctx, lat, lon, ctx.getString(R.string.here_name))
                    // the repository may have been switched off while the fix was coming
                    if (!repo.hereEnabled || version != fixVersion) return@launch
                    // Keep the last known place and its readings together until the new fix has weather.
                    if (moved && _states.value[Locator.HERE_ID]?.weather != null) {
                        invalidate(Locator.HERE_ID, keepWeather = true)
                        pendingHere = place
                        refresh(Locator.HERE_ID, force = true, feedback = false)
                        return@launch
                    }
                    if (moved) invalidate(Locator.HERE_ID)
                    _places.update { list ->
                        if (list.any { it.id == Locator.HERE_ID }) list.map { if (it.id == Locator.HERE_ID) place else it }
                        else listOf(place) + list
                    }
                    repo.saveHere(place)
                    redrawWidgets()
                    if (version != fixVersion) return@launch
                    if (moved) refresh(Locator.HERE_ID, force = true)
                }
                _here.value = HereStatus.On
            } finally {
                if (version == fixVersion) locating = false
            }
        }
    }

    private fun put(id: String, change: (WeatherState) -> WeatherState) =
        _states.update { it + (id to change(it[id] ?: WeatherState())) }

    /** The Try again button: a person asked, so the 20 s limit does not apply. One already running is left to finish. */
    fun retry(placeId: String) {
        if (_states.value[placeId]?.loading == true) return
        lastTry.remove(placeId)
        refresh(placeId, force = true)
    }

    fun refresh(placeId: String, force: Boolean = false, feedback: Boolean = true) {
        if (lastTry.containsKey(placeId) && _states.value[placeId]?.loading == true) return
        val replacement = pendingHere?.takeIf { placeId == Locator.HERE_ID }
        val place = replacement ?: _places.value.firstOrNull { it.id == placeId } ?: return
        val now = System.currentTimeMillis()
        val ageMs = _states.value[placeId]?.weather?.let { now - it.fetchedAtMs } ?: Long.MAX_VALUE
        if (!force && replacement == null && ageMs in 0L until 5 * 60_000L) {
            if (Singapore.covers(place)) pm25Log { "refresh skipped weatherCacheAgeSec=${ageMs / 1000}" }
            return
        }
        val attemptedAt = SystemClock.elapsedRealtime()
        val elapsed = lastTry[placeId]?.let { attemptedAt - it } ?: Long.MAX_VALUE
        if (elapsed in 0L until 20_000L) {
            if (Singapore.covers(place)) pm25Log { "refresh throttled remainingMs=${20_000L - elapsed}" }
            if (feedback && force)
                android.widget.Toast.makeText(getApplication(), getApplication<Application>().getString(R.string.checked_seconds, elapsed / 1000), android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val version = (versions[placeId] ?: 0L) + 1
        versions[placeId] = version
        lastTry[placeId] = attemptedAt
        put(placeId) { it.copy(loading = true, failed = false) }
        pending[placeId] = task@{
            if (versions[placeId] != version) return@task
            val began = SystemClock.elapsedRealtime()
            val result = runCatching { access.refresh(place) { versions[placeId] == version } }
            if (Singapore.covers(place)) result.onFailure { pm25Log { "refresh failure cause=${it.pm25Failure()}" } }
            if (result.isFailure) delay((700L - (SystemClock.elapsedRealtime() - began)).coerceAtLeast(0L))
            if (versions[placeId] != version) return@task
            val weather = result.getOrNull()
            if (replacement != null) {
                if (weather != null) {
                    pendingHere = null
                    _places.update { list -> list.map { if (it.id == placeId) replacement else it } }
                    _here.value = HereStatus.On
                } else {
                    _here.value = HereStatus.Unavailable
                }
            }
            put(placeId) { state ->
                weather?.let { WeatherState(weather = it) } ?: state.copy(loading = false, failed = true)
            }
            if (weather != null) {
                if (replacement != null) repo.saveHere(replacement)
                redrawWidgets()
            }
        }
        drain()
    }

    fun clearSearch() = search.edit("")

    fun setRainAlerts(id: String, enabled: Boolean, ends: Boolean) {
        if (id == Locator.HERE_ID) return
        val next = _places.value.map {
            if (it.id == id) it.copy(rainAlerts = enabled, rainEnds = ends) else it
        }
        _places.value = next
        if (!enabled) RainAlerts.clear(getApplication(), id)
        viewModelScope.launch {
            repo.savePlaces(next)
            RainAlerts.sync(getApplication(), next)
        }
    }

    fun add(place: Place) {
        if (_places.value.any { it.id == place.id }) return
        val next = _places.value + place
        _places.value = next
        viewModelScope.launch { repo.savePlaces(next); redrawWidgets() }
        refresh(place.id, force = true)
    }

    fun remove(id: String) {
        if (id == Locator.HERE_ID) { disableHere(); return }
        val next = _places.value.filterNot { it.id == id }
        if (next.isEmpty()) return
        _places.value = next
        RainAlerts.clear(getApplication(), id)
        viewModelScope.launch { repo.savePlaces(next); RainAlerts.sync(getApplication(), next); redrawWidgets() }
    }

    /** Undo for remove: put the place back where it was. */
    fun restore(place: Place, index: Int) {
        if (_places.value.any { it.id == place.id }) return
        val next = _places.value.toMutableList().apply { add(index.coerceIn(0, size), place) }
        _places.value = next
        viewModelScope.launch { repo.savePlaces(next); RainAlerts.sync(getApplication(), next); redrawWidgets() }
    }

    /** Make one station drive the hero for a reading kind, remembered for this place. */
    fun pinStation(placeId: String, kind: String, station: String) {
        val next = _places.value.map { if (it.id == placeId) it.copy(pinned = if (station.isEmpty()) it.pinned - kind else it.pinned + (kind to station)) else it }
        _places.value = next
        viewModelScope.launch { repo.savePlaces(next); redrawWidgets() }
        lastTry.remove(placeId)
        refresh(placeId, force = true)
    }

    /** Reorder: move a place one step earlier (-1) or later (+1) in the feed. */
    fun move(id: String, by: Int) {
        val list = _places.value.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + by
        if (from < 0 || to !in list.indices) return
        // "My location" always leads: it neither moves nor gets moved past
        if (list[from].id == Locator.HERE_ID || list[to].id == Locator.HERE_ID) return
        list.add(to, list.removeAt(from))
        _places.value = list
        viewModelScope.launch { repo.savePlaces(list) }
    }
}

