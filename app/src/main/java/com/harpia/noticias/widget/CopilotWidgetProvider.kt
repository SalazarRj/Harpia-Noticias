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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v0.51 — Widget moderno Radar Harpia Copiloto com tema/fonte do Estúdio e botão Perguntar IA.
 */
class CopilotWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        val open = PendingIntent.getActivity(
            context,
            207,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("open_copilot", true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val winDays = Store.copilotWindowDays.value
                val apiRange = when (winDays) { 7 -> "7d"; 90 -> "90d"; else -> "30d" }
                val usd = withTimeoutOrNull(7_000L) { runCatching { Api.currencyHistory("USD", apiRange) }.getOrNull() }
                val name = Store.userName.value.trim().ifBlank { "Harpia" }
                val hhmm = SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date())
                val mainText: String
                val subText: String
                if (usd != null && usd.value > 0) {
                    val fmt = "R$ " + String.format(Locale("pt", "BR"), "%,.2f", usd.value)
                    val nearLow = usd.min > 0 && usd.value <= usd.min * 1.015
                    mainText = if (nearLow) "Dólar perto da mínima ${winDays}d: $fmt" else "Dólar agora: $fmt"
                    subText = "Oi, $name · Mín ${winDays}d: R$ ${String.format(Locale("pt", "BR"), "%,.2f", usd.min)}"
                } else {
                    mainText = "Oi, $name! Seu Copiloto está pronto."
                    subText = "Economia, cotações e resumo em tempo real"
                }
                val badgeLbl = when {
                    Store.isVip() -> "VIP ★"
                    Store.isPro.value -> "PRO ★"
                    else -> "GRÁTIS"
                }
                appWidgetIds.forEach { id ->
                    val v = RemoteViews(context.packageName, R.layout.widget_copilot).apply {
                        WidgetStyleHelper.applyRoot(context, this, R.id.wcop_root, R.id.wcop_card)
                        WidgetStyleHelper.applyText(context, this, R.id.wcop_title, 13f, primary = true)
                        WidgetStyleHelper.applyText(context, this, R.id.wcop_main, 15f, primary = true)
                        WidgetStyleHelper.applyText(context, this, R.id.wcop_sub, 11f, primary = false)
                        WidgetStyleHelper.applyText(context, this, R.id.wcop_time, 10f, primary = false)
                        setTextColor(R.id.wcop_badge, WidgetStyleHelper.accentColor(context))
                        setTextViewText(R.id.wcop_badge, badgeLbl)
                        setTextViewText(R.id.wcop_main, mainText)
                        setTextViewText(R.id.wcop_sub, subText)
                        setTextViewText(R.id.wcop_time, "Atualizado às $hhmm")
                        setOnClickPendingIntent(R.id.wcop_root, open)
                        setOnClickPendingIntent(R.id.wcop_cta, open)
                    }
                    runCatching { appWidgetManager.updateAppWidget(id, v) }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun refresh(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, CopilotWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, CopilotWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
