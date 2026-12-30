package uk.sume.brolly

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.work.Configuration
import androidx.work.WorkManager
import kotlinx.coroutines.CancellationException

class BrollyApplication : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration by lazy {
        Configuration.Builder()
            .setInitializationExceptionHandler { Log.e("Brolly", "Background work initialization failed", it) }
            .setSchedulingExceptionHandler { Log.e("Brolly", "Background scheduling failed", it) }
            .build()
    }
}

// A scheduler failure must not prevent foreground forecasts or cached widget redraws.
internal inline fun scheduleWork(context: Context, action: (WorkManager) -> Unit) {
    try {
        action(WorkManager.getInstance(context))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("Brolly", "Cannot schedule background work", e)
    }
}
