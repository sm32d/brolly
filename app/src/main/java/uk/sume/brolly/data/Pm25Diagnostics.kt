package uk.sume.brolly.data

import android.util.Log
import uk.sume.brolly.BuildConfig

// Only log decisions, ages and error types. Exception messages may contain URLs or payloads.
internal inline fun pm25Log(message: () -> String) {
    if (BuildConfig.DEBUG) Log.d("BrollyPM25", message())
}

internal fun Throwable.pm25Failure(): String =
    if (this is HttpException) "HTTP $code" else javaClass.simpleName

internal fun List<Reading>.pm25Status(now: Long): String {
    val reading = hourlyPm25(now) ?: firstOrNull { it.kind == "pm25" } ?: return "missing"
    val status = when {
        reading.modelled -> "modelled"
        reading.observedAtMs > now -> "future"
        reading.freshness(now) == Freshness.Stale -> "stale"
        else -> "fresh"
    }
    return "$status ageMin=${(now - reading.observedAtMs) / 60_000L}"
}
