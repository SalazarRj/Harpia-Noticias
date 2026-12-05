package com.harpia.noticias.widget

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.widget.RemoteViews
import com.harpia.noticias.R

/**
 * v0.51 — Aplica estilo visual (Escuro Fosco / Vidro / Claro) e escala de fonte (P / M / G)
 * configurados em Perfil > Galeria de Widgets a todos os widgets da tela inicial.
 */
object WidgetStyleHelper {
    fun style(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences("harpia_noticias", Context.MODE_PRIVATE)
        return prefs.getString("widget_style", "dark").orEmpty().takeIf { it in listOf("dark", "glass", "light") } ?: "dark"
    }

    fun fontScale(context: Context): Float {
        val prefs = context.applicationContext.getSharedPreferences("harpia_noticias", Context.MODE_PRIVATE)
        return when (prefs.getString("widget_font_size", "M")) {
            "S" -> 0.88f
            "L" -> 1.15f
            else -> 1.0f
        }
    }

    fun isLight(context: Context): Boolean = style(context) == "light"

    fun bgDrawable(context: Context): Int = when (style(context)) {
        "glass" -> R.drawable.widget_bg_glass
        "light" -> R.drawable.widget_bg_light
        else -> R.drawable.widget_bg_dark
    }

    fun pillDrawable(context: Context): Int = if (isLight(context)) R.drawable.widget_pill_light else R.drawable.widget_pill_dark

    fun textPrimary(context: Context): Int = if (isLight(context)) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC")

    fun textSecondary(context: Context): Int = if (isLight(context)) Color.parseColor("#475569") else Color.parseColor("#94A3B8")

    fun accentColor(context: Context): Int = if (isLight(context)) Color.parseColor("#1D5CD6") else Color.parseColor("#38BDF8")

    fun applyRoot(context: Context, views: RemoteViews, rootId: Int, innerCardId: Int = 0) {
        views.setInt(rootId, "setBackgroundResource", bgDrawable(context))
        if (innerCardId != 0) {
            views.setInt(innerCardId, "setBackgroundResource", pillDrawable(context))
        }
    }

    fun applyText(context: Context, views: RemoteViews, viewId: Int, baseSp: Float, primary: Boolean = true) {
        views.setTextColor(viewId, if (primary) textPrimary(context) else textSecondary(context))
        views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, baseSp * fontScale(context))
    }

    fun refreshAll(context: Context) {
        runCatching { HarpiaWidgetProvider.refresh(context) }
        runCatching { WeatherWidgetProvider.refresh(context) }
        runCatching { ScoreWidgetProvider.refresh(context) }
        runCatching { HeadlinesWidgetProvider.refresh(context) }
        runCatching { FinanceWidgetProvider.refresh(context) }
        runCatching { ConverterWidgetProvider.refresh(context) }
        runCatching { AudioWidgetProvider.refresh(context) }
        runCatching { CopilotWidgetProvider.refresh(context) }
    }
}
