package uk.sume.brolly

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.work.*
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import androidx.core.content.edit
import uk.sume.brolly.data.*
import uk.sume.brolly.ui.clock
import java.util.concurrent.TimeUnit

internal object RainAlerts {
    private const val WORK = "saved-place-rain"
    private const val START = "rain-start"
    private const val END = "rain-end"
    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)!!
    private fun history(c: Context) = c.getSharedPreferences(WORK, Context.MODE_PRIVATE)

    fun channels(c: Context) {
        manager(c).createNotificationChannels(listOf(
            NotificationChannel(START, c.getString(R.string.rain_start), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(END, c.getString(R.string.rain_end), NotificationManager.IMPORTANCE_LOW),
        ))
    }

    fun available(c: Context, end: Boolean = false): Boolean =
        manager(c).areNotificationsEnabled() &&
            manager(c).getNotificationChannel(if (end) END else START)?.importance != NotificationManager.IMPORTANCE_NONE

    fun sync(c: Context, places: List<Place>) = scheduleWork(c) { work ->
        if (places.none { it.id != Locator.HERE_ID && it.rainAlerts }) {
            work.cancelUniqueWork(WORK)
            return@scheduleWork
        }
        channels(c)
        val request = PeriodicWorkRequestBuilder<RainWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun clear(c: Context, id: String) {
        manager(c).cancel(id, 1)
        history(c).edit { remove(id); remove("area:$id") }
    }

    fun deliverArea(c: Context, p: Place, area: Singapore.AreaForecast?, gauge: Reading?) {
        val key = "area:${p.id}"
        val prefs = history(c)
        val previous = prefs.getString(key, null)?.let {
            runCatching { Json.decodeFromString(AreaRainState.serializer(), it) }.getOrNull()
        } ?: AreaRainState()
        val now = System.currentTimeMillis()
        val (next, change) = previous.check(area, gauge, now)
        if (next != previous) prefs.edit { putString(key, Json.encodeToString(AreaRainState.serializer(), next)) }
        val zone = "Asia/Singapore"
        when (change) {
            RainChange.Start -> if (area != null) {
                post(c, p, false, areaMessage(c, area, now), area.end - now)
            }
            RainChange.End -> if (p.rainEnds && gauge != null) {
                val text = c.getString(R.string.alert_gauge, gauge.station, clock(c, zone, gauge.observedAtMs))
                post(c, p, true, text, QUARTER)
            }
            null -> Unit
        }
    }

    fun deliver(c: Context, p: Place, window: RainWindow) {
        val now = System.currentTimeMillis()
        val event = window.transition(now) ?: return
        val end = event.change == RainChange.End
        if (!p.rainAlerts || (end && !p.rainEnds) || !available(c, end)) return

        // Suppress drift in consecutive forecasts of the same transition.
        val last = history(c).getLong(p.id, 0)
        val signedTime = if (end) -event.time else event.time
        if ((last < 0) == end && kotlin.math.abs(signedTime - last) <= 2 * QUARTER) return

        val message = if (event.time <= now) {
            c.getString(if (end) R.string.rain_end_now else R.string.rain_start_now)
        } else {
            c.getString(if (end) R.string.rain_end_at else R.string.rain_start_at, clock(c, window.zone, event.time))
        }
        post(c, p, end, message, event.time + QUARTER - now)
        history(c).edit { putLong(p.id, signedTime) }
    }

    internal fun areaMessage(c: Context, area: Singapore.AreaForecast, now: Long): String {
        val window = when {
            area.end - now <= 2 * QUARTER -> R.string.alert_next_half_hour
            area.end - now <= 4 * QUARTER -> R.string.alert_next_hour
            area.end - now <= 6 * QUARTER -> R.string.alert_next_90
            else -> R.string.alert_next_two_hours
        }
        return c.getString(window, area.text.substringBefore(" ("))
    }

    internal fun post(c: Context, p: Place, end: Boolean, message: String, timeout: Long,
                      tag: String = p.id) {
        if (!available(c, end) || timeout <= 0) return
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val intent = Intent(c, MainActivity::class.java)
            .setData(Uri.Builder().scheme("brolly").authority("rain").appendPath(p.id).build())
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("widgetPlace", p.id)
            .putExtra("widgetSection", if (Singapore.covers(p)) "Regional" else "Hourly")
        val tap = PendingIntent.getActivity(c, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(c, if (end) END else START)
            .setSmallIcon(R.drawable.ic_rain_alert)
            .setContentTitle(p.name).setContentText(message)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STATUS)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setTimeoutAfter(timeout)
            .setAutoCancel(true).setContentIntent(tap).build()
        manager(c).notify(tag, 1, notification)
    }
}

class RainWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        val access = WeatherAccess.get(c)
        val repo = access.repository
        for (p in repo.loadPlaces()) {
            if (!p.rainAlerts || p.id == Locator.HERE_ID) continue
            if (!RainAlerts.available(c) && !(p.rainEnds && RainAlerts.available(c, true))) continue
            try {
                val started = System.currentTimeMillis()
                val local = Singapore.covers(p)
                val area = if (local) Singapore.areaForecast(p) else null
                val gauges = if (local && p.rainEnds) runCatching { Singapore.alertGauges(p) }.getOrNull().orEmpty() else emptyList()
                val window = if (local) null else RainWindow.fetch(p)
                // Removal and opt-out while the network request was running take precedence.
                val current = repo.loadPlaces().firstOrNull { it.id == p.id && it.lat == p.lat && it.lon == p.lon }
                if (current == null || !current.rainAlerts || isStopped) continue
                if (window == null) RainAlerts.deliverArea(c, current, area, gauges.firstOrNull())
                else RainAlerts.deliver(c, current, window)
                if (current == p) access.mergeRain(p, area, gauges, window, started)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Skip this place until the next check. Never replay an old forecast.
            }
        }
        return Result.success()
    }
}
