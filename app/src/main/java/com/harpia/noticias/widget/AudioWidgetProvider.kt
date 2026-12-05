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
import com.harpia.noticias.data.Store
import java.util.Locale

/**
 * v0.49 — Widget Pro ★: Player rápido "Harpia em 5 minutos" direto na tela inicial.
 */
class AudioWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        val open = PendingIntent.getActivity(
            context,
            206,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("deep_tab", "audio")
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val spd = String.format(Locale("pt", "BR"), "%.1fx", Store.audioSpeed.value)
        val topics = Store.userInterestsOrder.value.take(2).joinToString(" · ").ifBlank { "Resumo do dia" }
        appWidgetIds.forEach { id ->
            val v = RemoteViews(context.packageName, R.layout.widget_audio).apply {
                setTextViewText(R.id.wa_sub, "$topics · $spd")
                WidgetStyleHelper.applyRoot(context, this, R.id.wa_root)
                setOnClickPendingIntent(R.id.wa_root, open)
            }
            runCatching { appWidgetManager.updateAppWidget(id, v) }
        }
    }

    companion object {
        fun refresh(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, AudioWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, AudioWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
