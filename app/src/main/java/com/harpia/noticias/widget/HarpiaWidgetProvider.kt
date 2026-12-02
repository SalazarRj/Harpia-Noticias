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
import java.util.Locale
import kotlin.math.abs

class HarpiaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        val home = Api.cachedHome()
        val weatherText = home?.weather?.let { w ->
            val city = Store.manualCity.value.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
            "${w.temp}°C · ${w.description}$city"
        } ?: "--°C · Abra o app para atualizar"

        val tickerText = home?.ticker?.take(3)?.joinToString("  |  ") { t ->
            val sign = if (t.change >= 0) "+" else "-"
            val pct = String.format(Locale("pt", "BR"), "%.1f%%", abs(t.change))
            if (t.value.isNotBlank()) "${t.label} ${t.value} ($sign$pct)" else "${t.label} $sign$pct"
        }?.takeIf { it.isNotBlank() } ?: "Toque para ver cotações e notícias"

        val launch = Intent(context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        appWidgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_harpia).apply {
                setTextViewText(R.id.widget_weather, weatherText)
                setTextViewText(R.id.widget_finance, tickerText)
                setOnClickPendingIntent(R.id.widget_root, pi)
            }
            appWidgetManager.updateAppWidget(id, views)
        }
    }

    companion object {
        fun refresh(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, HarpiaWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, HarpiaWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
