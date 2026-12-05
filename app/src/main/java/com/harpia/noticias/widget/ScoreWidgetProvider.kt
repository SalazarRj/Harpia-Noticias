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
import com.harpia.noticias.data.ApiX
import com.harpia.noticias.data.MatchTime
import com.harpia.noticias.data.Store
import com.harpia.noticias.data.TeamOverview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * v0.15 — Widget "Meu time": jogo ao vivo (placar), senão o próximo jogo com dia/hora/TV,
 * senão o último resultado. Atualiza quando o app abre, a cada ~15 min (PushWorker)
 * e a cada ~20 s enquanto você acompanha um jogo ao vivo.
 */
class ScoreWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        render(context, appWidgetManager, appWidgetIds, readCache(context))
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val team = Store.favoriteTeams.value.firstOrNull()
                if (team != null) {
                    val ov = withTimeoutOrNull(8_000L) { runCatching { ApiX.teamOverview(team) }.getOrNull() }
                    val latestHeadline = withTimeoutOrNull(6_000L) {
                        val a = runCatching { Api.teamNews(team).firstOrNull()?.title.orEmpty() }.getOrDefault("")
                        if (a.isNotBlank()) a
                        else runCatching { Api.news(category = null, group = "sports", query = team, before = null).firstOrNull()?.title.orEmpty() }.getOrDefault("")
                    }.orEmpty()
                    if (ov != null && ov.found) {
                        val data = fromOverview(ov, latestHeadline)
                        saveCache(context, data)
                        render(context, appWidgetManager, appWidgetIds, data)
                    }
                } else {
                    render(context, appWidgetManager, appWidgetIds, null)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private data class WidgetData(val league: String, val main: String, val sub: String, val live: Boolean, val news: String = "")

    private fun fromOverview(ov: TeamOverview, newsHeadline: String = ""): WidgetData {
        val t = ov.team
        val live = ov.live
        if (live != null) {
            return WidgetData(
                league = "${t?.name.orEmpty()} · ${live.league}",
                main = "${live.home} ${live.homeScore} x ${live.awayScore} ${live.away}",
                sub = live.statusText.ifBlank { "Ao vivo" } + if (live.broadcast.isNotBlank()) " · ${live.broadcast}" else "",
                live = true,
                news = newsHeadline,
            )
        }
        val next = ov.next.firstOrNull()
        if (next != null) {
            val tv = if (next.broadcast.isNotBlank()) " · ${next.broadcast}" else ""
            return WidgetData(
                league = "Próximo jogo · ${next.league.ifBlank { t?.league.orEmpty() }}",
                main = "${next.home} x ${next.away}",
                sub = MatchTime.kickoffLabel(next.dateIso) + tv,
                live = false,
                news = newsHeadline,
            )
        }
        val last = ov.last.firstOrNull()
        if (last != null) {
            val lastMs = runCatching { java.time.Instant.parse(last.dateIso).toEpochMilli() }.getOrDefault(0L)
            val isStaleMatch = lastMs > 0L && (System.currentTimeMillis() - lastMs) > 24 * 3600_000L
            val resLabel = when (last.result) { "V" -> "Vitória"; "D" -> "Derrota"; "E" -> "Empate"; else -> "Encerrado" }
            val scoreSummary = "${last.home} ${last.homeScore} x ${last.awayScore} ${last.away} ($resLabel)"
            if (isStaleMatch && newsHeadline.isNotBlank()) {
                return WidgetData(
                    league = "Notícias · ${t?.name.orEmpty().ifBlank { "Meu time" }}",
                    main = newsHeadline,
                    sub = "Último jogo: $scoreSummary",
                    live = false,
                    news = "",
                )
            }
            return WidgetData(
                league = "Último jogo · ${last.league}",
                main = "${last.home} ${last.homeScore} x ${last.awayScore} ${last.away}",
                sub = resLabel,
                live = false,
                news = newsHeadline,
            )
        }
        return WidgetData(t?.name.orEmpty(), "Sem jogos agendados", "Toque para ver as notícias do time", false, newsHeadline)
    }

    private fun render(context: Context, mgr: AppWidgetManager, ids: IntArray, data: WidgetData?) {
        val open = PendingIntent.getActivity(
            context,
            201,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("deep_tab", "myteam")
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        ids.forEach { id ->
            val v = RemoteViews(context.packageName, R.layout.widget_score).apply {
                if (data == null) {
                    setTextViewText(R.id.score_league, "Meu time")
                    setTextViewText(R.id.score_main, "Escolha seu time no app")
                    setTextViewText(R.id.score_sub, "Toque para abrir")
                    setViewVisibility(R.id.score_badge, View.GONE)
                    setViewVisibility(R.id.score_news, View.GONE)
                } else {
                    setTextViewText(R.id.score_league, data.league)
                    setTextViewText(R.id.score_main, data.main)
                    setTextViewText(R.id.score_sub, data.sub)
                    setViewVisibility(R.id.score_badge, if (data.live) View.VISIBLE else View.GONE)
                    if (data.news.isNotBlank()) {
                        setTextViewText(R.id.score_news, "📰 ${data.news}")
                        setViewVisibility(R.id.score_news, View.VISIBLE)
                    } else {
                        setViewVisibility(R.id.score_news, View.GONE)
                    }
                }
                WidgetStyleHelper.applyRoot(context, this, R.id.score_root, R.id.score_card)
                WidgetStyleHelper.applyText(context, this, R.id.score_league, 12f, primary = false)
                WidgetStyleHelper.applyText(context, this, R.id.score_main, 15f, primary = true)
                WidgetStyleHelper.applyText(context, this, R.id.score_sub, 11f, primary = false)
                WidgetStyleHelper.applyText(context, this, R.id.score_news, 11f, primary = true)
                setOnClickPendingIntent(R.id.score_root, open)
            }
            runCatching { mgr.updateAppWidget(id, v) }
        }
    }

    private fun readCache(context: Context): WidgetData? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("data", null) ?: return null
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return WidgetData(o.optString("league"), o.optString("main"), o.optString("sub"), o.optBoolean("live"), o.optString("news"))
    }

    private fun saveCache(context: Context, d: WidgetData) {
        val o = JSONObject().put("league", d.league).put("main", d.main).put("sub", d.sub).put("live", d.live).put("news", d.news)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("data", o.toString()).apply()
    }

    companion object {
        private const val PREFS = "score_widget"

        fun refresh(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, ScoreWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, ScoreWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
