package uk.sume.brolly.data

import android.content.Context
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

    suspend fun refresh(place: Place, valid: suspend () -> Boolean): PlaceWeather? {
        val flight = synchronized(flights) {
            flights.getOrPut(place.id) { Flight() }.also { it.users++ }
        }
        try {
            return flight.lock.withLock {
                if (!valid()) return@withLock null
                flight.published?.takeIf { it.first == place }?.let { return@withLock it.second }
                val weather = repository.refresh(place)
                if (!valid()) return@withLock null
                try {
                    repository.store(weather)
                    flight.published = place to weather
                } catch (_: java.io.IOException) {
                    // A full disk must not hide a usable result from the foreground screen.
                }
                weather
            }
        } finally {
            synchronized(flights) {
                if (--flight.users == 0) flights.remove(place.id)
            }
        }
    }

    companion object {
        private var instance: WeatherAccess? = null
        @Synchronized fun get(context: Context): WeatherAccess =
            instance ?: WeatherAccess(Repository(context.applicationContext)).also { instance = it }
    }
}
