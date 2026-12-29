package uk.sume.brolly.widgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.sume.brolly.MainActivity
import uk.sume.brolly.data.Locator
import uk.sume.brolly.data.Place
import uk.sume.brolly.data.Singapore
import uk.sume.brolly.R
import androidx.compose.ui.res.stringResource
import uk.sume.brolly.ui.BrollyTheme

class WidgetSetup : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider
        val kind = Kind.entries.find { it.provider.name == provider?.className }
        if (kind == null || provider?.packageName != packageName) {
            finish()
            return
        }
        setContent {
            BrollyTheme {
                Surface(Modifier.fillMaxSize(), color = uk.sume.brolly.ui.Ink) {
                    val regional = kind == Kind.Regional
                    val places by produceState<List<Place>?>(null) {
                        val all = Widgets.places(this@WidgetSetup)
                        value = if (regional) all.filter { Singapore.covers(it) } else all
                    }
                    LazyColumn(Modifier.systemBarsPadding(), contentPadding = PaddingValues(vertical = 24.dp)) {
                        item {
                            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                                Text(kind.name, style = MaterialTheme.typography.headlineMedium, color = uk.sume.brolly.ui.OnScene)
                                Text(if (regional) stringResource(R.string.regional_choose) else stringResource(R.string.choose_place),
                                    Modifier.padding(top = 8.dp, bottom = 16.dp),
                                    style = MaterialTheme.typography.bodyMedium, color = uk.sume.brolly.ui.Soft)
                            }
                        }
                        if (places?.isEmpty() == true) item {
                            Button(
                                onClick = {
                                    startActivity(Intent(this@WidgetSetup, MainActivity::class.java))
                                    finish()
                                },
                                modifier = Modifier.padding(horizontal = 24.dp).heightIn(min = 48.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = uk.sume.brolly.ui.Coral,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) { Text(if (regional) stringResource(R.string.regional_add) else stringResource(R.string.add_place_widget)) }
                        }
                        items(places.orEmpty()) { place ->
                            Column {
                                HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = uk.sume.brolly.ui.Hair)
                                val sub = if (place.id == Locator.HERE_ID) stringResource(R.string.last_location)
                                    else listOf(place.region, place.country).filter { it.isNotBlank() }.joinToString(", ")
                                Column(
                                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable {
                                        lifecycleScope.launch {
                                            Widgets.prefs(applicationContext).edit().putString(id.toString(), place.id).apply()
                                            withContext(Dispatchers.IO) { Widgets.sync(applicationContext) }
                                            setResult(RESULT_OK, result)
                                            finish()
                                        }
                                    }.padding(horizontal = 24.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(place.name, style = MaterialTheme.typography.titleMedium, color = uk.sume.brolly.ui.OnScene)
                                    if (sub.isNotEmpty()) Text(sub, Modifier.padding(top = 4.dp),
                                        style = MaterialTheme.typography.bodyMedium, color = uk.sume.brolly.ui.Soft)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
