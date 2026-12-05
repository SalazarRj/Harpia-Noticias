package com.harpia.noticias.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.harpia.noticias.MainActivity
import com.harpia.noticias.R
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Store
import com.harpia.noticias.data.toJsonString
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Busca no Worker as notificações enviadas pelo app admin (a cada ~15 min)
 * e mostra as que batem com os tópicos escolhidos pelo usuário.
 */
class PushWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        Store.init(applicationContext)
        if (Store.backgroundPaused()) return Result.success()
        return try {
            val last = Store.lastPushId()
            val res = Api.push(if (last < 0) 0 else last)
            if (last < 0) {
                // primeira execução: não despeja notificações antigas de notícias, mas checa alertas de preço
                Store.setLastPushId(res.latestId)
                checkPriceAlerts()
            checkMarketShocks()
            checkMatchAlerts()
            checkWeatherAlert()
                return Result.success()
            }
            val topics = Store.topics.value
            if (Store.notificationsOn.value) {
                res.items.filter { it.topic == "Geral" || it.topic in topics }.forEach { notify(it.id, it.title, it.body, it.link, deepTab = if (it.link.isNotBlank()) "reader" else "home", source = it.topic) }
            }
            val maxId = res.items.maxOfOrNull { it.id } ?: last
            Store.setLastPushId(maxOf(maxId, last))
            checkPriceAlerts()
            checkMatchAlerts()
            checkWeatherAlert()
            checkMorningSummary()
            checkEveningSummary()
            checkBackgroundUpdate()
            com.harpia.noticias.widget.ScoreWidgetProvider.refresh(applicationContext)
            com.harpia.noticias.widget.FinanceWidgetProvider.refresh(applicationContext)
            com.harpia.noticias.widget.HeadlinesWidgetProvider.refresh(applicationContext)
            com.harpia.noticias.widget.WeatherWidgetProvider.refresh(applicationContext)
            com.harpia.noticias.widget.ConverterWidgetProvider.refresh(applicationContext)
            com.harpia.noticias.widget.AudioWidgetProvider.refresh(applicationContext)
            com.harpia.noticias.widget.CopilotWidgetProvider.refresh(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private suspend fun checkPriceAlerts() {
        val active = Store.priceAlerts.filter { it.enabled }
        if (active.isEmpty()) return
        val fin = runCatching { Api.finance() }.getOrNull() ?: return
        val prices = mutableMapOf<String, Double>()
        fin.quotes.forEach { prices[it.symbol.uppercase()] = it.value }
        fin.movers.forEach { prices[it.symbol.uppercase()] = it.value }
        active.forEach { alert ->
            val cur = prices[alert.symbol.uppercase()] ?: return@forEach
            val hit = if (alert.isBuyBelow) cur <= alert.targetPrice else cur >= alert.targetPrice
            if (hit) {
                val valStr = "R$ " + String.format(Locale("pt", "BR"), "%,.2f", cur)
                val kind = if (alert.isBuyBelow) "compra" else "venda"
                if (Store.isVip()) {
                    val userName = Store.userName.value.trim()
                    val greet = if (userName.isNotBlank()) "Oi, $userName! " else "Oi! "
                    val msg = "${alert.name} (${alert.symbol}) atingiu $valStr (sua meta de $kind)."
                    notify(
                        alert.id.hashCode().toLong(),
                        "Harpia Copiloto · Meta atingida",
                        "${greet}$msg Toque para ver a análise.",
                        "",
                        deepTab = "finance",
                        openCopilot = true,
                        copilotAlertMsg = msg,
                    )
                } else {
                    notify(
                        alert.id.hashCode().toLong(),
                        "Alerta de preço: ${alert.name}",
                        "${alert.symbol} atingiu $valStr (sua meta de $kind).",
                        "",
                        deepTab = "finance",
                    )
                }
                Store.disablePriceAlert(alert.id)
            }
        }
    }

    private suspend fun checkMatchAlerts() {
        val favs = Store.favoriteTeams.value
        if (favs.isEmpty() || !Store.notificationsOn.value) return
        val matches = runCatching { Api.sportsMatches() }.getOrDefault(emptyList())
        matches.forEach { m ->
            val involved = favs.any { team ->
                m.home.contains(team, ignoreCase = true) || m.away.contains(team, ignoreCase = true)
            }
            if (!involved) return@forEach
            val key = "${m.id}_${m.state}"
            if (m.state == "in" && !Store.hasNotifiedMatch(key)) {
                val tv = if (m.broadcast.isNotBlank()) " · TV: ${m.broadcast}" else ""
                notify(
                    key.hashCode().toLong(),
                    "Bola rolando: ${m.home} x ${m.away}",
                    "${m.league} (${m.homeScore} x ${m.awayScore})$tv",
                    "",
                    deepTab = "sports",
                    followMatch = if (m.id in LiveMatchService.following.value) null else m,
                )
                Store.markMatchNotified(key)
            } else if (m.state == "pre" && m.statusText.startsWith("Hoje") && !Store.hasNotifiedMatch(key)) {
                val tv = if (m.broadcast.isNotBlank()) " · Onde assistir: ${m.broadcast}" else ""
                notify(
                    key.hashCode().toLong(),
                    "Jogo hoje: ${m.home} x ${m.away}",
                    "${m.league} · ${m.statusText}$tv",
                    "",
                    deepTab = "sports",
                )
                Store.markMatchNotified(key)
            }
        }
    }

    /**
     * v0.17 — "Resumo da noite": de manhã (7h às 13h, horário de Brasília), uma vez por dia,
     * avisa o placar dos jogos de ontem do(s) time(s) favorito(s). Tocar abre o jogo com os melhores momentos.
     */
    private suspend fun checkMorningSummary() {
        val favs = Store.favoriteTeams.value
        if (favs.isEmpty() || !Store.notificationsOn.value) return
        val hour = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("America/Sao_Paulo")).get(java.util.Calendar.HOUR_OF_DAY)
        if (hour < 7 || hour > 13) return
        val todayKey = com.harpia.noticias.data.MatchTime.dateKey(0)
        val prefs = applicationContext.getSharedPreferences("morning_summary", Context.MODE_PRIVATE)
        if (prefs.getString("day", "") == todayKey) return
        val yesterday = runCatching { Api.sportsFeed(date = com.harpia.noticias.data.MatchTime.dateKey(-1)).items }.getOrNull() ?: return
        prefs.edit().putString("day", todayKey).apply()
        yesterday
            .filter { m -> m.state == "post" && favs.any { f -> com.harpia.noticias.data.sameTeamName(f, m.home) || com.harpia.noticias.data.sameTeamName(f, m.away) } }
            .forEach { m ->
                notify(
                    ("summary_" + m.id).hashCode().toLong(),
                    com.harpia.noticias.ui.tl("Resumo da noite") + ": ${m.home} ${m.homeScore} x ${m.awayScore} ${m.away}",
                    m.league + " · " + com.harpia.noticias.ui.tl("veja os gols e os melhores momentos"),
                    "",
                    deepTab = "sports",
                    openMatch = m,
                )
            }
    }

    /**
     * v0.46 — Resumo automático de Fim do Dia na tela do usuário (ligado por padrão = true),
     * montado exclusivamente com os interesses e time favoritos do usuário.
     */

    /**
     * v0.51 — Radar Inteligente de Movimentos Bruscos do Copiloto (mesmo com o celular bloqueado).
     * Avisa com cooldown de 6h por ativo quando Bitcoin/Solana/Dólar/Ibovespa têm variação forte no dia.
     */
    private suspend fun checkMarketShocks() {
        if (!Store.notificationsOn.value) return
        val prefs = applicationContext.getSharedPreferences("harpia_shock_alerts", Context.MODE_PRIVATE)
        val nowMs = System.currentTimeMillis()
        val cooldownMs = 6L * 3600_000L
        val fin = runCatching { Api.finance() }.getOrNull() ?: return
        val rules = listOf(
            Triple("BTC", "Bitcoin", 5.0),
            Triple("USD", "Dólar", 1.5),
            Triple("IBOV", "Ibovespa", 2.0),
            Triple("SOL", "Solana", 6.0),
            Triple("ETH", "Ethereum", 5.5),
        )
        for ((sym, label, threshold) in rules) {
            val q = fin.quotes.firstOrNull { it.symbol.equals(sym, true) } ?: continue
            if (q.value <= 0.0 || kotlin.math.abs(q.change) < threshold) continue
            val lastTs = prefs.getLong("last_$sym", 0L)
            if (nowMs - lastTs < cooldownMs) continue
            val pctStr = String.format(java.util.Locale("pt", "BR"), "%+.1f%%", q.change)
            val isDrop = q.change < 0
            val title = when {
                sym == "BTC" && isDrop -> "📉 Bitcoin derretendo hoje ($pctStr)"
                sym == "BTC" && !isDrop -> "🚀 Bitcoin disparando hoje ($pctStr)"
                isDrop -> "📉 $label em queda forte ($pctStr)"
                else -> "📈 $label em alta forte ($pctStr)"
            }
            val body = "$label está em ${q.display} ($pctStr hoje). Toque para o Harpia Copiloto analisar o movimento."
            val msg = "$title · $label agora em ${q.display}. Pergunte ao Harpia o que está mexendo com o mercado hoje."
            prefs.edit().putLong("last_$sym", nowMs).apply()
            notify(
                id = 77000L + sym.hashCode().toLong(),
                title = title,
                body = body,
                link = "",
                deepTab = "finance",
                source = "Harpia Copiloto",
                openCopilot = true,
                copilotAlertMsg = msg,
            )
            break // no máximo 1 alerta de choque por ciclo para não incomodar
        }
    }


    /** v0.53 — Pré-download silencioso de nova versão no Wi-Fi + notificação pronta para instalar. */
    private suspend fun checkBackgroundUpdate() {
        if (!com.harpia.noticias.BuildConfig.ENABLE_SELF_UPDATE) return
        val info = runCatching { Api.checkUpdate("app") }.getOrNull() ?: return
        if (info.versionCode <= com.harpia.noticias.BuildConfig.VERSION_CODE) return
        val ready = com.harpia.noticias.data.AppUpdater.preDownloadInBackground(
            applicationContext,
            info.versionCode,
            info.downloadUrl,
        )
        val prefs = applicationContext.getSharedPreferences("harpia_upd_notif", Context.MODE_PRIVATE)
        if (prefs.getInt("notified_code", 0) == info.versionCode) return
        prefs.edit().putInt("notified_code", info.versionCode).apply()
        val title = if (info.forceUpdate) "Atualização importante disponível (v${info.versionName})" else "Nova versão pronta (v${info.versionName})"
        val body = if (ready) "Já baixada no Wi-Fi! Toque para instalar agora." else "Toque para abrir o app e atualizar."
        notify(
            id = 88000L + info.versionCode.toLong(),
            title = title,
            body = body,
            link = "",
            deepTab = "home",
            source = "Harpia Notícias",
        )
    }

    private suspend fun checkEveningSummary() {
        if (!Store.eveningSummaryOn.value || !Store.notificationsOn.value) return
        val hour = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("America/Sao_Paulo")).get(java.util.Calendar.HOUR_OF_DAY)
        val targetHour = Store.eveningSummaryHour.value.coerceIn(18, 21)
        if (hour < targetHour || hour > 22) return
        val todayKey = com.harpia.noticias.data.MatchTime.dateKey(0)
        val prefs = applicationContext.getSharedPreferences("evening_summary", Context.MODE_PRIVATE)
        if (prefs.getString("day", "") == todayKey) return

        val topics = Store.userInterestsOrder.value.take(3)
        val team = Store.favoriteTeams.value.firstOrNull()
        val labels = buildList {
            topics.forEach { add(it) }
            if (!team.isNullOrBlank() && team !in this) add(team)
        }.take(3)
        val temaTexto = if (labels.isNotEmpty()) labels.joinToString(", ") else "seus assuntos favoritos"
        val userName = Store.userName.value.trim()
        val greet = if (userName.isNotBlank()) "Oi, $userName! " else "Oi! "

        prefs.edit().putString("day", todayKey).apply()
        notify(
            ("evening_" + todayKey).hashCode().toLong(),
            "Harpia Notícias · Resumo do seu dia",
            "${greet}Seu resumo personalizado de $temaTexto está pronto. Toque para ouvir em 5 minutos.",
            "",
            deepTab = "audio",
        )
    }

    private suspend fun checkWeatherAlert() {
        val latLon = Store.manualLatLon() ?: Store.lastGpsLatLon()
        val w = runCatching { Api.weather(latLon?.first, latLon?.second) }.getOrNull() ?: return
        notifyWeatherIfNeeded(applicationContext, w)
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notify(
        id: Long,
        title: String,
        body: String,
        link: String,
        deepTab: String = "home",
        expandWeather: Boolean = false,
        source: String = "Harpia Notícias",
        followMatch: com.harpia.noticias.data.SportMatch? = null,
        openMatch: com.harpia.noticias.data.SportMatch? = null,
        openCopilot: Boolean = false,
        copilotAlertMsg: String = "",
    ) {
        val kind = when {
            expandWeather -> "weather"
            deepTab == "finance" -> "price"
            deepTab == "sports" -> "match"
            else -> "news"
        }
        runCatching { Store.addAlertHistory(kind, title, body, link, deepTab, expandWeather) }
        val ctx = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val intent = Intent(ctx, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("deep_tab", deepTab)
            putExtra("expand_weather", expandWeather)
            if (openCopilot) {
                putExtra("open_copilot", true)
                if (copilotAlertMsg.isNotBlank()) putExtra("copilot_alert_msg", copilotAlertMsg)
            }
            if (openMatch != null) putExtra("open_match_json", openMatch.toJsonString())
            if (link.isNotBlank()) {
                putExtra("article_url", link)
                putExtra("article_title", title)
                putExtra("article_source", source)
            }
        }
        val pi = PendingIntent.getActivity(ctx, id.toInt(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        createChannel(ctx)
        val targetCh = if (expandWeather || deepTab == "finance") CHANNEL_ALERTS else CHANNEL
        val builder = NotificationCompat.Builder(ctx, targetCh)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_MAX)
        if (followMatch != null) {
            LiveMatchService.createChannels(ctx)
            builder.addAction(0, "Acompanhar ao vivo", LiveMatchService.followPendingIntent(ctx, followMatch))
        }
        val n = builder.build()
        try {
            NotificationManagerCompat.from(ctx).notify(id.toInt(), n)
        } catch (_: SecurityException) {
        }
    }

    companion object {
        const val CHANNEL = "noticias"
        const val CHANNEL_ALERTS = "alertas_importantes"
        private const val PERIODIC = "push-poll"

        fun createChannel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            val ch = NotificationChannel(CHANNEL, "Alertas Harpia Notícias", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alertas de notícias e jogos na tela bloqueada"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                enableVibration(true)
            }
            val chImp = NotificationChannel(CHANNEL_ALERTS, "Alertas importantes (Clima e Preços)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alertas de tempestade, chuva forte, calor extremo e metas de cotação"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                enableVibration(true)
            }
            nm.createNotificationChannel(ch)
            nm.createNotificationChannel(chImp)
        }

        @android.annotation.SuppressLint("MissingPermission")
        fun notifyWeatherIfNeeded(ctx: Context, w: com.harpia.noticias.data.Weather) {
            if (!Store.notificationsOn.value) return
            val al = w.alert ?: return
            val lvl = al.level.trim().lowercase().ifBlank { "weather" }
            if (!Store.canNotifyWeatherAlert(lvl)) return
            val city = (w.city.ifBlank { Store.manualCity.value }).takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
            val title = "⛈️ ${al.title}$city"
            val body = "${w.temp}°C · ${al.message}"
            runCatching { Store.addAlertHistory("weather", title, body, "", "home", true) }
            Store.markWeatherAlertNotified(lvl)
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            createChannel(ctx)
            val intent = Intent(ctx, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("deep_tab", "home")
                putExtra("expand_weather", true)
            }
            val id = ("weather_$lvl").hashCode()
            val pi = PendingIntent.getActivity(ctx, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .build()
            try {
                NotificationManagerCompat.from(ctx).notify(id, n)
            } catch (_: SecurityException) {
            }
        }

        fun cancelAll(ctx: Context) {
            runCatching { WorkManager.getInstance(ctx).cancelAllWork() }
        }

        fun schedule(ctx: Context) {
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val periodic = PeriodicWorkRequestBuilder<PushWorker>(15, TimeUnit.MINUTES).setConstraints(constraints).build()
            val wm = WorkManager.getInstance(ctx)
            wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, periodic)
            wm.enqueueUniqueWork(
                "push-now",
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<PushWorker>().setConstraints(constraints).build(),
            )
        }
    }
}
