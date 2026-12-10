package app.brolly

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.brolly.data.OpenMeteo
import app.brolly.data.Place
import app.brolly.data.Repository
import app.brolly.data.WeatherState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)
    private val gate = Mutex() // one network refresh at a time keeps the open APIs happy

    private val _places = MutableStateFlow<List<Place>>(emptyList())
    val places: StateFlow<List<Place>> = _places.asStateFlow()

    private val _states = MutableStateFlow<Map<String, WeatherState>>(emptyMap())
    val states: StateFlow<Map<String, WeatherState>> = _states.asStateFlow()

    private val _results = MutableStateFlow<List<Place>>(emptyList())
    val results: StateFlow<List<Place>> = _results.asStateFlow()
    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val _searchFailed = MutableStateFlow(false)
    val searchFailed: StateFlow<Boolean> = _searchFailed.asStateFlow()

    private val lastTry = HashMap<String, Long>()

    /** Called when the app comes back to the foreground: stale places refresh, fresh ones are left alone. */
    fun refreshAll() = _places.value.forEach { refresh(it.id) }

    /** Pull-to-refresh on the Places page: every place, past the 5-minute freshness rule but never past the 20 s per-place limit. */
    fun pullAll() = _places.value.forEach { refresh(it.id, force = true) }

    init {
        viewModelScope.launch {
            val list = repo.loadPlaces()
            _places.value = list
            // Cache first: the app is usable before any request returns.
            list.forEach { p -> repo.cached(p.id)?.let { cached -> put(p.id) { WeatherState(weather = cached) } } }
            list.forEach { refresh(it.id, force = true) }
        }
    }

    private fun put(id: String, change: (WeatherState) -> WeatherState) =
        _states.update { it + (id to change(it[id] ?: WeatherState())) }

    fun refresh(placeId: String, force: Boolean = false) {
        val place = _places.value.firstOrNull { it.id == placeId } ?: return
        val now = System.currentTimeMillis()
        val ageMs = _states.value[placeId]?.weather?.let { now - it.fetchedAtMs } ?: Long.MAX_VALUE
        if (!force && ageMs < 5 * 60_000L) return
        if (now - (lastTry[placeId] ?: 0L) < 20_000L) return
        lastTry[placeId] = now
        put(placeId) { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            gate.withLock {
                val result = runCatching { repo.refresh(place) }
                put(placeId) { s ->
                    result.getOrNull()?.let { WeatherState(weather = it) } ?: s.copy(loading = false, failed = true)
                }
                delay(300)
            }
        }
    }

    fun search(query: String) {
        viewModelScope.launch {
            _searching.value = true
            _searchFailed.value = false
            val found = runCatching { OpenMeteo.search(query) }
            _searchFailed.value = found.isFailure
            // The geocoder lists one town several times (e.g. a city and its country). Keep the first of each name per ~50 km.
            _results.value = found.getOrDefault(emptyList()).distinctBy {
                Triple(it.name.lowercase(), Math.round(it.lat * 2), Math.round(it.lon * 2))
            }
            _searching.value = false
        }
    }

    fun clearSearch() { _results.value = emptyList() }

    fun add(place: Place) {
        if (_places.value.any { it.id == place.id }) return
        val next = _places.value + place
        _places.value = next
        viewModelScope.launch { repo.savePlaces(next) }
        refresh(place.id, force = true)
    }

    fun remove(id: String) {
        val next = _places.value.filterNot { it.id == id }
        if (next.isEmpty()) return
        _places.value = next
        viewModelScope.launch { repo.savePlaces(next) }
    }

    /** Undo for remove: put the place back where it was. */
    fun restore(place: Place, index: Int) {
        if (_places.value.any { it.id == place.id }) return
        val next = _places.value.toMutableList().apply { add(index.coerceIn(0, size), place) }
        _places.value = next
        viewModelScope.launch { repo.savePlaces(next) }
    }

    /** Make one station drive the hero for a reading kind, remembered for this place. */
    fun pinStation(placeId: String, kind: String, station: String) {
        val next = _places.value.map { if (it.id == placeId) it.copy(pinned = if (station.isEmpty()) it.pinned - kind else it.pinned + (kind to station)) else it }
        _places.value = next
        viewModelScope.launch { repo.savePlaces(next) }
        lastTry.remove(placeId)
        refresh(placeId, force = true)
    }

    /** Reorder: move a place one step earlier (-1) or later (+1) in the feed. */
    fun move(id: String, by: Int) {
        val list = _places.value.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + by
        if (from < 0 || to !in list.indices) return
        list.add(to, list.removeAt(from))
        _places.value = list
        viewModelScope.launch { repo.savePlaces(list) }
    }
}

