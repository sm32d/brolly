package app.brolly.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Where "My location" stands. Off until the person turns it on from the Places page. */
enum class HereStatus { Off, Locating, On, Denied, Unavailable }

/**
 * Where the phone is, without Google Play services: the platform LocationManager and Geocoder only.
 * Approximate location is enough for weather, so the app asks for it and never needs a precise fix.
 */
object Locator {
    const val HERE_ID = "here"
    private const val FRESH_MS = 10 * 60_000L

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** A recent fix if the system has one, otherwise a fresh one (up to 15 s), otherwise whatever stale fix exists. Null if none. */
    @Suppress("MissingPermission")
    suspend fun current(ctx: Context): Location? {
        if (!hasPermission(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = buildList {
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            // GPS needs the precise permission; a coarse-only grant would throw
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) add(LocationManager.GPS_PROVIDER)
        }.filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

        val known = (providers + LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (known != null && System.currentTimeMillis() - known.time < FRESH_MS) return known

        for (provider in providers) {
            val fix = withTimeoutOrNull(15_000) { single(ctx, lm, provider) }
            if (fix != null) return fix
        }
        return known
    }

    /** One fresh fix from one provider. getCurrentLocation on API 30+, a single update before that. */
    @Suppress("MissingPermission", "DEPRECATION")
    private suspend fun single(ctx: Context, lm: LocationManager, provider: String): Location? = suspendCancellableCoroutine { cont ->
        val failed = { if (cont.isActive) cont.resume(null) }
        if (Build.VERSION.SDK_INT >= 30) {
            val cancel = CancellationSignal()
            cont.invokeOnCancellation { cancel.cancel() }
            runCatching {
                lm.getCurrentLocation(provider, cancel, ContextCompat.getMainExecutor(ctx)) { if (cont.isActive) cont.resume(it) }
            }.onFailure { failed() }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) { if (cont.isActive) cont.resume(location) }
                @Deprecated("Required before API 29") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) { failed() }
            }
            cont.invokeOnCancellation { runCatching { lm.removeUpdates(listener) } }
            runCatching { lm.requestSingleUpdate(provider, listener, Looper.getMainLooper()) }.onFailure { failed() }
        }
    }

    /** "Bishan" for a spot in Bishan. Falls back to a plain label when the device has no geocoder or no network. */
    @Suppress("DEPRECATION")
    suspend fun name(ctx: Context, lat: Double, lon: Double, fallback: String): Place = withContext(Dispatchers.IO) {
        val a = runCatching {
            if (Geocoder.isPresent()) Geocoder(ctx, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull() else null
        }.getOrNull()
        // A city-state geocodes to just its own name ("Singapore"): that is not where you are, so look for the district.
        var name = (a?.subLocality ?: a?.locality ?: a?.subAdminArea)?.takeIf { it != a?.countryName }
        if (name == null && Singapore.covers(lat, lon)) name = Singapore.areaName(lat, lon)
        val country = a?.countryName ?: if (name != null && Singapore.covers(lat, lon)) "Singapore" else ""
        Place(
            id = HERE_ID,
            name = name ?: fallback,
            // never "Singapore, Singapore": a line that repeats the name or the country is dropped
            region = listOfNotNull(a?.locality, a?.adminArea).firstOrNull { it != name && it != country }.orEmpty(),
            country = country,
            countryCode = a?.countryCode ?: if (name != null && Singapore.covers(lat, lon)) "SG" else "",
            lat = lat,
            lon = lon,
        )
    }
}
