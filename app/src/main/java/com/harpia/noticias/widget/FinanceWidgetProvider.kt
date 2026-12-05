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
 * v0.47 — Widget dedicado de Finanças (Dólar, Euro, Bitcoin e Ibovespa ao vivo).
 */
class FinanceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        render(context, appWidgetManager, appWidgetIds, readCache(context))
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val fin = withTimeoutOrNull(8_000L) { runCatching { Api.finance() }.getOrNull() }
                if (fin != null && fin.quotes.isNotEmpty()) {
                    val map = fin.quotes.associateBy { it.symbol.uppercase() }
                    val d = FinanceWidgetData(
                        usdVal = map["USD"]?.display ?: "—",
                        usdPct = map["USD"]?.change ?: 0.0,
                        eurVal = map["EUR"]?.display ?: "—",
                        eurPct = map["EUR"]?.change ?: 0.0,
                        btcVal = map["BTC"]?.display ?: "—",
                        btcPct = map["BTC"]?.change ?: 0.0,
                        ibovVal = map["IBOV"]?.display ?: "—",
                        ibovPct = map["IBOV"]?.change ?: 0.0,
                    )
                    saveCache(context, d)
                    render(context, appWidgetManager, appWidgetIds, d)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private data class FinanceWidgetData(
        val usdVal: String, val usdPct: Double,
        val eurVal: String, val eurPct: Double,
        val btcVal: String, val btcPct: Double,
        val ibovVal: String, val ibovPct: Double,
    )

    private fun fmtPct(v: Double): String =
        (if (v >= 0) "+" else "") + String.format(Locale("pt", "BR"), "%.1f%%", v)

    private fun render(context: Context, mgr: AppWidgetManager, ids: IntArray, data: FinanceWidgetData?) {
        val open = PendingIntent.getActivity(
            context,
            202,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("deep_tab", "finance")
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        ids.forEach { id ->
            val v = RemoteViews(context.packageName, R.layout.widget_finance).apply {
                if (data != null) {
                    setTextViewText(R.id.wf_usd_val, data.usdVal)
                    setTextViewText(R.id.wf_usd_pct, fmtPct(data.usdPct))
                    setInt(R.id.wf_usd_pct, "setBackgroundResource", if (data.usdPct >= 0) R.drawable.widget_badge_up else R.drawable.widget_badge_down)

                    setTextViewText(R.id.wf_eur_val, data.eurVal)
                    setTextViewText(R.id.wf_eur_pct, fmtPct(data.eurPct))
                    setInt(R.id.wf_eur_pct, "setBackgroundResource", if (data.eurPct >= 0) R.drawable.widget_badge_up else R.drawable.widget_badge_down)

                    setTextViewText(R.id.wf_btc_val, data.btcVal)
                    setTextViewText(R.id.wf_btc_pct, fmtPct(data.btcPct))
                    setInt(R.id.wf_btc_pct, "setBackgroundResource", if (data.btcPct >= 0) R.drawable.widget_badge_up else R.drawable.widget_badge_down)

                    setTextViewText(R.id.wf_ibov_val, data.ibovVal)
                    setTextViewText(R.id.wf_ibov_pct, fmtPct(data.ibovPct))
                    setInt(R.id.wf_ibov_pct, "setBackgroundResource", if (data.ibovPct >= 0) R.drawable.widget_badge_up else R.drawable.widget_badge_down)
                }
                WidgetStyleHelper.applyRoot(context, this, R.id.wf_root)
                val pillRes = WidgetStyleHelper.pillDrawable(context)
                setInt(R.id.wf_card_usd, "setBackgroundResource", pillRes)
                setInt(R.id.wf_card_eur, "setBackgroundResource", pillRes)
                setInt(R.id.wf_card_btc, "setBackgroundResource", pillRes)
                setInt(R.id.wf_card_ibov, "setBackgroundResource", pillRes)
                WidgetStyleHelper.applyText(context, this, R.id.wf_title, 13f, primary = true)
                WidgetStyleHelper.applyText(context, this, R.id.wf_lbl_usd, 10f, primary = false)
                WidgetStyleHelper.applyText(context, this, R.id.wf_lbl_eur, 10f, primary = false)
                WidgetStyleHelper.applyText(context, this, R.id.wf_lbl_btc, 10f, primary = false)
                WidgetStyleHelper.applyText(context, this, R.id.wf_lbl_ibov, 10f, primary = false)
                WidgetStyleHelper.applyText(context, this, R.id.wf_usd_val, 13f, primary = true)
                WidgetStyleHelper.applyText(context, this, R.id.wf_eur_val, 13f, primary = true)
                WidgetStyleHelper.applyText(context, this, R.id.wf_btc_val, 12f, primary = true)
                WidgetStyleHelper.applyText(context, this, R.id.wf_ibov_val, 12f, primary = true)
                setOnClickPendingIntent(R.id.wf_root, open)
            }
            runCatching { mgr.updateAppWidget(id, v) }
        }
    }

    private fun readCache(context: Context): FinanceWidgetData? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("data", null) ?: return null
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return FinanceWidgetData(
            o.optString("usdVal", "—"), o.optDouble("usdPct", 0.0),
            o.optString("eurVal", "—"), o.optDouble("eurPct", 0.0),
            o.optString("btcVal", "—"), o.optDouble("btcPct", 0.0),
            o.optString("ibovVal", "—"), o.optDouble("ibovPct", 0.0),
        )
    }

    private fun saveCache(context: Context, d: FinanceWidgetData) {
        val o = JSONObject()
            .put("usdVal", d.usdVal).put("usdPct", d.usdPct)
            .put("eurVal", d.eurVal).put("eurPct", d.eurPct)
            .put("btcVal", d.btcVal).put("btcPct", d.btcPct)
            .put("ibovVal", d.ibovVal).put("ibovPct", d.ibovPct)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("data", o.toString()).apply()
    }

    companion object {
        private const val PREFS = "finance_widget"

        fun refresh(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, FinanceWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, FinanceWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
