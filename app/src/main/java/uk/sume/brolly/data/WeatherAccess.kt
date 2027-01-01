package uk.sume.brolly.data

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One writer for foreground and launcher refreshes, including the version check before storage. */
class WeatherAccess internal constructor(val repository: Repository) {
    // Keep unrelated places parallel. Only retain a result while overlapping callers exist.
    private class Flight {
        val lock = Mutex()
        var users = 0
        var published: Pair<Place, PlaceWeather>? = null
    }
    private val flights = mutableMapOf<String, Flight>()
    private val writes = MutableSharedFlow<Pair<Place, PlaceWeather>>()
    internal val updates = writes.asSharedFlow()

    private suspend fun <T> serialized(place: Place, block: suspend (Flight) -> T): T {
        val flight = synchronized(flights) {
            flights.getOrPut(place.id) { Flight() }.also { it.users++ }
        }
        try {
            return flight.lock.withLock { block(flight) }
        } finally {
            synchronized(flights) {
                if (--flight.users == 0) flights.remove(place.id)
            }
        }
    }

    suspend fun refresh(place: Place, valid: suspend () -> Boolean): PlaceWeather? =
        serialized(place) { flight ->
            if (!valid()) return@serialized null
            flight.published?.takeIf { it.first == place }?.let { return@serialized it.second }
            val weather = repository.refresh(place)
            if (!valid()) return@serialized null
            try {
                repository.store(weather)
                flight.published = place to weather
                writes.emit(place to weather)
            } catch (_: java.io.IOException) {
                // A full disk must not hide a usable result from the foreground screen.
            }
            weather
        }

    internal suspend fun mergeRain(place: Place, area: Singapore.AreaForecast?, gauges: List<Reading>,
                                   window: RainWindow?, started: Long) {
        serialized(place) { flight ->
            val old = repository.cached(place) ?: return@serialized
            if (old.latitude != place.lat || old.longitude != place.lon) return@serialized
            val next = old.withRainUpdate(area, gauges, window, started, System.currentTimeMillis())
            if (next == old || place !in repository.loadPlaces()) return@serialized
            repository.store(next)
            // Only a full fetch can satisfy another caller waiting for a full refresh.
            if (flight.published?.first == place) flight.published = place to next
            writes.emit(place to next)
        }
    }

    companion object {
        private var instance: WeatherAccess? = null
        @Synchronized fun get(context: Context): WeatherAccess =
            instance ?: WeatherAccess(Repository(context.applicationContext)).also { instance = it }
    }
}
