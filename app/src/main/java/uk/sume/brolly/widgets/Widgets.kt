package uk.sume.brolly.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uk.sume.brolly.data.*
import uk.sume.brolly.scheduleWork
import java.util.concurrent.TimeUnit

enum class Kind(val provider: Class<out WeatherProvider>) {
    Now(NowWidget::class.java),
    Brolly(BrollyWidget::class.java),
    Regional(RegionalWidget::class.java),
    Hourly(HourlyWidget::class.java),
    Daily(DailyWidget::class.java),
    Air(AirWidget::class.java),
    Outlook(OutlookWidget::class.java),
}

class NowWidget : WeatherProvider()
class BrollyWidget : WeatherProvider()
class RegionalWidget : WeatherProvider()
class HourlyWidget : WeatherProvider()
class DailyWidget : WeatherProvider()
class AirWidget : WeatherProvider()
class OutlookWidget : WeatherProvider()

abstract class WeatherProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val pending = goAsync()
        Widgets.scope.launch {
            try {
                Widgets.sync(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val editor = Widgets.prefs(context).edit()
        ids.forEach { editor.remove(it.toString()) }
        editor.apply()
    }
}

object Widgets {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rendering = Mutex()
    private const val WORK = "widget-weather"
    fun prefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    suspend fun places(c: Context): List<Place> {
        val repo = WeatherAccess.get(c).repository
        val here = if (repo.hereEnabled && Locator.hasPermission(c)) repo.loadHere() else null
        return listOfNotNull(here) + repo.loadPlaces()
    }

    private fun instances(c: Context): Map<Int, Kind> = buildMap {
        val manager = AppWidgetManager.getInstance(c)
        Kind.entries.forEach { kind ->
            manager.getAppWidgetIds(ComponentName(c, kind.provider)).forEach { put(it, kind) }
        }
    }

    fun changed(c: Context, reschedule: Boolean = false) {
        val app = c.applicationContext
        if (prefs(app).all.isNotEmpty()) scope.launch { sync(app, reschedule) }
    }

    suspend fun displayed(c: Context): List<Place> {
        val places = places(c).associateBy { it.id }
        return instances(c).mapNotNull { (id, kind) ->
            places[prefs(c).getString(id.toString(), null)]?.takeIf { kind != Kind.Regional || Singapore.covers(it) }
        }.distinctBy { it.id }
    }

    private fun schedule(c: Context, widgets: Map<Int, Kind>) = scheduleWork(c) { manager ->
        val settings = prefs(c)
        val minutes = UserSettings.prefs.widgetMinutes
        val enabled = widgets.keys.any { settings.contains(it.toString()) } && minutes > 0
        if (enabled) {
            val work = PeriodicWorkRequestBuilder<WidgetWorker>(minutes.toLong(), TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            manager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, work)
        } else manager.cancelUniqueWork(WORK)
    }

    suspend fun sync(c: Context, reschedule: Boolean = true) = rendering.withLock {
        UserSettings.init(c)
        val widgets = instances(c)
        if (reschedule) schedule(c, widgets)
        if (widgets.isEmpty()) return@withLock
        val settings = prefs(c)
        val places = places(c).associateBy { it.id }
        val repo = WeatherAccess.get(c).repository
        val host = AppWidgetManager.getInstance(c)
        val now = System.currentTimeMillis()
        var boundary = Long.MAX_VALUE
        for ((id, kind) in widgets) {
            val place = places[settings.getString(id.toString(), null)]
                ?.takeIf { kind != Kind.Regional || Singapore.covers(it) }
            val weather = place?.let { repo.cached(it) }
            if (kind == Kind.Regional && weather != null) {
                val zone = java.time.ZoneId.of("Asia/Singapore")
                val midnight = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                    .plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                for (period in weather.regionalPeriods(now)) {
                    boundary = minOf(boundary, midnight, if (period.startMs > now) period.startMs else period.endMs)
                }
            }
            val options = host.getAppWidgetOptions(id)
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 120)
            val portrait = WidgetView(c, id, kind, width, height).render(place, weather)
            val wide = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
            val short = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
            val view = if (width == wide && height == short) portrait else android.widget.RemoteViews(
                WidgetView(c, id, kind, wide, short).render(place, weather), portrait)
            try {
                host.updateAppWidget(id, view)
            } catch (error: IllegalArgumentException) {
                android.util.Log.w("Brolly", "Launcher rejected widget $id", error)
            }
        }
        // Redraw cached periods even offline. Multiple widgets at one boundary share this wake-up.
        if (boundary != Long.MAX_VALUE) {
            val redraw = OneTimeWorkRequestBuilder<RegionalRedraw>()
                .setInitialDelay((boundary - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .build()
            scheduleWork(c) { it.enqueueUniqueWork("regional-$boundary", ExistingWorkPolicy.KEEP, redraw) }
        }
    }
}

class RegionalRedraw(c: Context, params: WorkerParameters) : CoroutineWorker(c, params) {
    override suspend fun doWork(): Result {
        Widgets.sync(applicationContext, reschedule = false)
        return Result.success()
    }
}

class WidgetWorker(c: Context, params: WorkerParameters) : CoroutineWorker(c, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        UserSettings.init(c)
        if (UserSettings.prefs.widgetMinutes == 0) return Result.success()
        val access = WeatherAccess.get(c)
        var failed = false
        for (place in Widgets.displayed(c)) {
            try {
                access.refresh(place) { place in Widgets.displayed(c) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
        Widgets.sync(c, reschedule = false)
        return if (failed) Result.retry() else Result.success()
    }
}
