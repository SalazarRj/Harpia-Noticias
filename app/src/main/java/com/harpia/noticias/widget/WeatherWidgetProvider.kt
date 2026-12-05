package com.harpia.noticias.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.harpia.noticias.MainActivity
import com.harpia.noticias.R
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * v0.49 — Widget compacto 2x2 de Clima & Radar de chuva.
 */
class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        render(context, appWidgetManager, appWidgetIds, readCache(context))
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val latLon = Store.manualLatLon() ?: Store.lastGpsLatLon()
                val w = withTimeoutOrNull(8_000L) { runCatching { Api.weather(latLon?.first, latLon?.second) }.getOrNull() }
                if (w != null) {
                    val maxRain = w.hourly.take(6).maxOfOrNull { it.rain } ?: 0
                    val rainLabel = if (maxRain >= 40) "Chuva ${maxRain}% nas próx. horas" else w.description
                    val d = WeatherWData(
                        city = w.city.ifBlank { Store.manualCity.value.ifBlank { "Sua cidade" } },
                        temp = "${w.temp}°C",
                        detail = rainLabel,
                    )
                    saveCache(context, d)
                    render(context, appWidgetManager, appWidgetIds, d)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private data class WeatherWData(val city: String, val temp: String, val detail: String)

    private fun render(context: Context, mgr: AppWidgetManager, ids: IntArray, data: WeatherWData?) {
        val open = PendingIntent.getActivity(
            context,
            204,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("deep_tab", "home")
                putExtra("expand_weather", true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        ids.forEach { id ->
            val v = RemoteViews(context.packageName, R.layout.widget_weather).apply {
                if (data != null) {
                    setTextViewText(R.id.ww_city, data.city)
                    setTextViewText(R.id.ww_temp, data.temp)
                    setTextViewText(R.id.ww_detail, data.detail)
                }
                WidgetStyleHelper.applyRoot(context, this, R.id.ww_root)
                setOnClickPendingIntent(R.id.ww_root, open)
            }
            runCatching { mgr.updateAppWidget(id, v) }
        }
    }

    private fun readCache(context: Context): WeatherWData? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("data", null) ?: return null
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return WeatherWData(o.optString("city"), o.optString("temp"), o.optString("detail"))
    }

    private fun saveCache(context: Context, d: WeatherWData) {
        val o = JSONObject().put("city", d.city).put("temp", d.temp).put("detail", d.detail)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("data", o.toString()).apply()
    }

    companion object {
        private const val PREFS = "weather_widget"

        fun refresh(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, WeatherWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, WeatherWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
