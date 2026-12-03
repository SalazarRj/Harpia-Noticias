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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class HarpiaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        val home = Api.cachedHome()
        val timeNow = SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date())
        val city = Store.manualCity.value.takeIf { it.isNotBlank() } ?: home?.weather?.city?.substringBefore(",")?.takeIf { it.isNotBlank() } ?: "Ao vivo"
        val subtitle = "$city · $timeNow"

        val tempText = home?.weather?.let { "${it.temp}°" } ?: "--°"
        val condText = home?.weather?.description?.ifBlank { "Clima" } ?: "Clima"

        val usd = home?.ticker?.find { it.label.contains("Dólar", ignoreCase = true) || it.label.equals("USD", ignoreCase = true) }
        val ibov = home?.ticker?.find { it.label.contains("IBOV", ignoreCase = true) } ?: home?.ticker?.firstOrNull { it != usd }

        fun fmtPct(v: Double): String {
            val sign = if (v >= 0) "+" else "-"
            return sign + String.format(Locale("pt", "BR"), "%.1f%%", abs(v))
        }

        val usdLabel = if (usd != null && usd.value.isNotBlank()) "Dólar ${usd.value}" else "Dólar"
        val usdPct = usd?.let { fmtPct(it.change) } ?: "0,0%"
        val usdUp = (usd?.change ?: 0.0) >= 0.0

        val ibovLabel = ibov?.label?.ifBlank { "IBOV" } ?: "IBOV"
        val ibovPct = ibov?.let { fmtPct(it.change) } ?: "0,0%"
        val ibovUp = (ibov?.change ?: 0.0) >= 0.0

        val topArticle = home?.featured?.firstOrNull() ?: home?.latest?.firstOrNull()
        val headline = topArticle?.title?.ifBlank { "Toque para ver os destaques de hoje" } ?: "Toque para ver os destaques de hoje"

        val weatherPi = PendingIntent.getActivity(
            context,
            101,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("deep_tab", "home")
                putExtra("expand_weather", true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val financePi = PendingIntent.getActivity(
            context,
            102,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("deep_tab", "finance")
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val newsPi = PendingIntent.getActivity(
            context,
            103,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                if (topArticle != null && topArticle.link.isNotBlank()) {
                    putExtra("deep_tab", "reader")
                    putExtra("article_url", topArticle.link)
                    putExtra("article_title", topArticle.title)
                    putExtra("article_source", topArticle.brand.ifBlank { topArticle.source })
                } else {
                    putExtra("deep_tab", "home")
                }
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        appWidgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_harpia).apply {
                setTextViewText(R.id.widget_subtitle, subtitle)
                setTextViewText(R.id.widget_temp, tempText)
                setTextViewText(R.id.widget_cond, condText)
                setTextViewText(R.id.widget_usd_val, usdLabel)
                setTextViewText(R.id.widget_usd_pct, usdPct)
                setInt(R.id.widget_usd_pct, "setBackgroundResource", if (usdUp) R.drawable.widget_badge_up else R.drawable.widget_badge_down)
                setTextViewText(R.id.widget_ibov_val, ibovLabel)
                setTextViewText(R.id.widget_ibov_pct, ibovPct)
                setInt(R.id.widget_ibov_pct, "setBackgroundResource", if (ibovUp) R.drawable.widget_badge_up else R.drawable.widget_badge_down)
                setTextViewText(R.id.widget_headline, headline)
                setOnClickPendingIntent(R.id.widget_weather_box, weatherPi)
                setOnClickPendingIntent(R.id.widget_finance_box, financePi)
                setOnClickPendingIntent(R.id.widget_news_box, newsPi)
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
