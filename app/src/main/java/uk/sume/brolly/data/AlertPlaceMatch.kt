package uk.sume.brolly.data

import uk.sume.brolly.data.Singapore.nearest
import kotlin.math.*

private fun Place.distanceKm(other: Place): Double {
    val latDelta = Math.toRadians(other.lat - lat)
    val lonDelta = Math.toRadians(other.lon - lon)
    val a = sin(latDelta / 2).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(other.lat)) *
        sin(lonDelta / 2).pow(2)
    return 12742.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
}

private fun Place.sameLocality(other: Place): Boolean {
    if (name.isBlank() || !name.trim().equals(other.name.trim(), ignoreCase = true)) return false
    return if (countryCode.isNotBlank() && other.countryCode.isNotBlank())
        countryCode.equals(other.countryCode, ignoreCase = true)
    else country.isNotBlank() && country.trim().equals(other.country.trim(), ignoreCase = true)
}

// Only for the quick-save prompt. Never merge fixed places or change a gauge selection.
internal fun Place.savedAlertMatch(saved: List<Place>, areas: List<Singapore.ForecastArea>): Place? {
    if (Singapore.covers(this)) {
        val area = areas.nearest(lat, lon)
        return saved.filter { place ->
            Singapore.covers(place) && (if (area == null) lat == place.lat && lon == place.lon
            else areas.nearest(place.lat, place.lon) == area)
        }.minWithOrNull(compareBy<Place> { !it.rainAlerts }.thenBy { distanceKm(it) })
    }
    return saved.filterNot { Singapore.covers(it) }.filter {
        val km = distanceKm(it)
        km <= 1.0 || (km <= 3.0 && sameLocality(it))
    }.minByOrNull { distanceKm(it) }
}
