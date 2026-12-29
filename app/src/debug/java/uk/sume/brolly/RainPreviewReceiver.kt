package uk.sume.brolly

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.sume.brolly.data.*

/** Explicit adb broadcast only. Never write to the real alert history. */
class RainPreviewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val c = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val place = WeatherAccess.get(c).repository.loadPlaces()
                    .firstOrNull { it.rainAlerts && it.id != Locator.HERE_ID } ?: return@launch
                val sg = Singapore.covers(place)
                val now = System.currentTimeMillis()
                val sample = Singapore.AreaForecast(c.getString(R.string.preview_showers),
                    now + 115 * 60_000L, now - 5 * 60_000L)
                val message = if (sg) RainAlerts.areaMessage(c, sample, now) else c.getString(R.string.rain_start_now)
                RainAlerts.channels(c)
                RainAlerts.post(c, place.copy(name = c.getString(R.string.preview_rain_title, place.name)),
                    false, message, timeout = 10 * 60_000L, tag = "rain-preview")
            } finally {
                pending.finish()
            }
        }
    }
}
