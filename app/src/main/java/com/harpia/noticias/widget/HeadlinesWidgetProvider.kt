package com.harpia.noticias.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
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
import org.json.JSONArray

/**
 * v0.47 — Widget de Manchetes filtradas pelos interesses escolhidos pelo usuário.
 */
class HeadlinesWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        render(context, appWidgetManager, appWidgetIds, readCache(context))
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val topics = Store.userInterestsOrder.value.take(4).joinToString(",")
                val articles = withTimeoutOrNull(8_000L) {
                    runCatching { Api.news(category = topics.ifBlank { null }, group = null, query = null, before = null) }.getOrNull()
                }
                val titles = articles.orEmpty().map { it.title }.filter { it.isNotBlank() }.take(3)
                if (titles.isNotEmpty()) {
                    saveCache(context, titles)
                    render(context, appWidgetManager, appWidgetIds, titles)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun render(context: Context, mgr: AppWidgetManager, ids: IntArray, titles: List<String>) {
        val open = PendingIntent.getActivity(
            context,
            203,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("deep_tab", "news")
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val sub = Store.userInterestsOrder.value.take(3).joinToString(" · ").ifBlank { "Seus interesses" }
        ids.forEach { id ->
            val v = RemoteViews(context.packageName, R.layout.widget_headlines).apply {
                setTextViewText(R.id.wh_subtitle, sub)
                setTextViewText(R.id.wh_item1, titles.getOrElse(0) { "Abra o Harpia para ver as manchetes de hoje" })
                val t2 = titles.getOrNull(1)
                if (!t2.isNullOrBlank()) {
                    setTextViewText(R.id.wh_item2, t2)
                    setViewVisibility(R.id.wh_item2, View.VISIBLE)
                } else {
                    setViewVisibility(R.id.wh_item2, View.GONE)
                }
                val t3 = titles.getOrNull(2)
                if (!t3.isNullOrBlank()) {
                    setTextViewText(R.id.wh_item3, t3)
                    setViewVisibility(R.id.wh_item3, View.VISIBLE)
                } else {
                    setViewVisibility(R.id.wh_item3, View.GONE)
                }
                WidgetStyleHelper.applyRoot(context, this, R.id.wh_root)
                setOnClickPendingIntent(R.id.wh_root, open)
            }
            runCatching { mgr.updateAppWidget(id, v) }
        }
    }

    private fun readCache(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("items", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    private fun saveCache(context: Context, items: List<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("items", JSONArray(items).toString()).apply()
    }

    companion object {
        private const val PREFS = "headlines_widget"

        fun refresh(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, HeadlinesWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, HeadlinesWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
