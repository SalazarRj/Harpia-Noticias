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
import java.util.Locale

/**
 * v0.51 — Widget moderno Conversor Rápido com tema/fonte do Estúdio e layout sem espaço morto.
 */
class ConverterWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        render(context, appWidgetManager, appWidgetIds, readCache(context))
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val sym = Store.widgetConverterSymbol.value.ifBlank { "USD" }
                val amount = Store.widgetConverterAmount.value.coerceAtLeast(1)
                val hist = withTimeoutOrNull(8_000L) { runCatching { Api.currencyHistory(sym, "today") }.getOrNull() }
                if (hist != null && hist.value > 0) {
                    val total = hist.value * amount
                    val brl = "R$ " + String.format(Locale("pt", "BR"), "%,.2f", total)
                    val unit = "1 $sym = ${hist.display}"
                    val d = ConvWData(
                        header = "$amount $sym em Reais",
                        result = brl,
                        sub = unit,
                    )
                    saveCache(context, d)
                    render(context, appWidgetManager, appWidgetIds, d)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private data class ConvWData(val header: String, val result: String, val sub: String)

    private fun render(context: Context, mgr: AppWidgetManager, ids: IntArray, data: ConvWData?) {
        val open = PendingIntent.getActivity(
            context,
            205,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("deep_tab", "finance")
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        ids.forEach { id ->
            val v = RemoteViews(context.packageName, R.layout.widget_converter).apply {
                WidgetStyleHelper.applyRoot(context, this, R.id.wc_root, R.id.wc_card)
                setTextColor(R.id.wc_header, WidgetStyleHelper.accentColor(context))
                WidgetStyleHelper.applyText(context, this, R.id.wc_result, 22f, primary = true)
                WidgetStyleHelper.applyText(context, this, R.id.wc_sub, 10f, primary = false)
                if (data != null) {
                    setTextViewText(R.id.wc_header, data.header)
                    setTextViewText(R.id.wc_result, data.result)
                    setTextViewText(R.id.wc_sub, data.sub)
                }
                setOnClickPendingIntent(R.id.wc_root, open)
                setOnClickPendingIntent(R.id.wc_cta, open)
            }
            runCatching { mgr.updateAppWidget(id, v) }
        }
    }

    private fun readCache(context: Context): ConvWData? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("data", null) ?: return null
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return ConvWData(o.optString("header"), o.optString("result"), o.optString("sub"))
    }

    private fun saveCache(context: Context, d: ConvWData) {
        val o = JSONObject().put("header", d.header).put("result", d.result).put("sub", d.sub)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("data", o.toString()).apply()
    }

    companion object {
        private const val PREFS = "converter_widget"

        fun refresh(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, ConverterWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, ConverterWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
