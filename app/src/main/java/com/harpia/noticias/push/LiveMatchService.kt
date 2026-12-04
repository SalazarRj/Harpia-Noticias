package com.harpia.noticias.push

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.media.AudioAttributes
import android.net.Uri
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.harpia.noticias.MainActivity
import com.harpia.noticias.R
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.SportMatch
import com.harpia.noticias.data.Store
import com.harpia.noticias.widget.ScoreWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * v0.15 — "Acompanhar ao vivo".
 * Serviço em primeiro plano que consulta o placar a cada ~20 s enquanto o jogo rola:
 *  - notificação fixa com o placar atualizado (como um cronômetro na tela bloqueada);
 *  - alerta de GOL na hora (com o autor, quando o ESPN informa);
 *  - aviso de fim de jogo e encerra sozinho quando não sobra jogo para acompanhar.
 * Não depende de Firebase.
 */
class LiveMatchService : Service() {

    private data class Followed(
        val id: String,
        val slug: String,
        val league: String,
        val home: String,
        val away: String,
        var homeScore: String = "",
        var awayScore: String = "",
        var state: String = "",
        var status: String = "",
        var initialized: Boolean = false,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val followed = LinkedHashMap<String, Followed>()
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(applicationContext)
        createChannels(this)
        // Precisa entrar em primeiro plano logo no início (regra do Android)
        goForeground()

        synchronized(followed) {
            when (intent?.action) {
                ACTION_FOLLOW -> {
                    val id = intent.getStringExtra(EXTRA_ID).orEmpty()
                    if (id.isNotBlank() && !followed.containsKey(id)) {
                        followed[id] = Followed(
                            id = id,
                            slug = intent.getStringExtra(EXTRA_SLUG).orEmpty().ifBlank { "bra.1" },
                            league = intent.getStringExtra(EXTRA_LEAGUE).orEmpty(),
                            home = intent.getStringExtra(EXTRA_HOME).orEmpty(),
                            away = intent.getStringExtra(EXTRA_AWAY).orEmpty(),
                        )
                    }
                }
                ACTION_STOP -> followed.remove(intent.getStringExtra(EXTRA_ID).orEmpty())
                ACTION_STOP_ALL -> followed.clear()
                null -> restore() // reinício automático pelo sistema
            }
            persist()
        }

        if (isEmpty()) {
            shutdown()
            return START_NOT_STICKY
        }
        updateOngoing()
        if (loop?.isActive != true) {
            loop = scope.launch { runLoop() }
        }
        return START_STICKY
    }

    private fun isEmpty(): Boolean = synchronized(followed) { followed.isEmpty() }

    private suspend fun runLoop() {
        while (scope.isActive && !isEmpty()) {
            val snapshot = synchronized(followed) { followed.values.toList() }
            for (f in snapshot) {
                val d = runCatching { Api.matchDetail(f.slug, f.id, fast = true) }.getOrNull() ?: continue
                val newHome = d.homeScore.ifBlank { f.homeScore }
                val newAway = d.awayScore.ifBlank { f.awayScore }
                if (f.initialized) {
                    val oh = f.homeScore.toIntOrNull()
                    val oa = f.awayScore.toIntOrNull()
                    val nh = newHome.toIntOrNull()
                    val na = newAway.toIntOrNull()
                    if (oh != null && nh != null && nh > oh) goal(f, "home", nh, na ?: 0, d.events.lastOrNull { it.kind == "goal" && it.side == "home" })
                    if (oa != null && na != null && na > oa) goal(f, "away", nh ?: 0, na, d.events.lastOrNull { it.kind == "goal" && it.side == "away" })
                    if (d.state == "post" && f.state != "post") finalWhistle(f, newHome, newAway)
                    if (d.state == "in" && f.state == "pre") kickOff(f)
                }
                f.homeScore = newHome
                f.awayScore = newAway
                f.state = d.state.ifBlank { f.state }
                f.status = d.statusText.ifBlank { f.status }
                f.initialized = true
                if (f.state == "post") synchronized(followed) { followed.remove(f.id); persist() }
            }
            updateOngoing()
            ScoreWidgetProvider.refresh(applicationContext)
            val anyLive = synchronized(followed) { followed.values.any { it.state == "in" } }
            delay(if (anyLive) 2_500L else 10_000L)
        }
        shutdown()
    }

    // ------------------------------------------------------------ notificações

    private fun openAppIntent(): PendingIntent {
        val i = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("deep_tab", "sports")
        }
        return PendingIntent.getActivity(this, 7001, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun stopAllIntent(): PendingIntent {
        val i = Intent(this, LiveMatchService::class.java).setAction(ACTION_STOP_ALL)
        return PendingIntent.getService(this, 7002, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun roundPanelIntent(slug: String): PendingIntent {
        val i = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("open_round_panel", true)
            putExtra("round_league", slug)
        }
        return PendingIntent.getActivity(this, 7003, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun line(f: Followed): String {
        val score = if (f.homeScore.isNotBlank() && f.state != "pre") "${f.home} ${f.homeScore} x ${f.awayScore} ${f.away}" else "${f.home} x ${f.away}"
        return score
    }

    private fun statusOf(f: Followed): String = when (f.state) {
        "in" -> "AO VIVO · ${f.status}"
        "post" -> "Encerrado"
        else -> f.status.ifBlank { "Aguardando o início" }
    }

    private fun buildOngoing(): Notification {
        val list = synchronized(followed) { followed.values.toList() }
        val b = NotificationCompat.Builder(this, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent())
            .setDeleteIntent(stopAllIntent())
            .addAction(0, "Painel da Rodada", roundPanelIntent(list.firstOrNull()?.slug.orEmpty().ifBlank { "bra.1" }))
            .addAction(0, "Parar", stopAllIntent())
        if (list.isEmpty()) {
            b.setContentTitle("Placar ao vivo").setContentText("Preparando…")
        } else if (list.size == 1) {
            val f = list.first()
            b.setContentTitle(line(f)).setContentText(listOf(statusOf(f), f.league).filter { it.isNotBlank() }.joinToString(" · "))
        } else {
            val style = NotificationCompat.InboxStyle()
            list.forEach { style.addLine("${line(it)} — ${statusOf(it)}") }
            b.setContentTitle("${list.size} jogos ao vivo").setContentText(line(list.first())).setStyle(style)
        }
        return b.build().apply {
            flags = flags or Notification.FLAG_NO_CLEAR or Notification.FLAG_ONGOING_EVENT
        }
    }

    private fun goForeground() {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        runCatching { ServiceCompat.startForeground(this, ONGOING_ID, buildOngoing(), type) }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun updateOngoing() {
        if (!canNotify()) return
        runCatching { NotificationManagerCompat.from(this).notify(ONGOING_ID, buildOngoing()) }
    }

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @android.annotation.SuppressLint("MissingPermission")
    private fun alert(id: Int, title: String, body: String, channelId: String = PushWorker.CHANNEL) {
        runCatching { Store.addAlertHistory("match", title, body, "", "sports", false) }
        if (!canNotify()) return
        val b = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
        if (channelId == PushWorker.CHANNEL) {
            b.setDefaults(NotificationCompat.DEFAULT_ALL)
        }
        runCatching { NotificationManagerCompat.from(this).notify(id, b.build()) }
    }

    private fun goal(f: Followed, side: String, h: Int, a: Int, ev: com.harpia.noticias.data.MatchEvent?) {
        val scoringTeam = if (side == "home") f.home else f.away
        val concedingTeam = if (side == "home") f.away else f.home
        val who = ev?.let { e -> listOf(e.player, e.clock).filter { it.isNotBlank() }.joinToString(" · ") }.orEmpty()
        val body = "${f.home} $h x $a ${f.away}" + if (who.isNotBlank()) " — $who" else ""
        val mode = Store.goalSoundMode.value
        val jinxSuccess = Store.isJinxing(concedingTeam)
        val jinxFail = Store.isJinxing(scoringTeam)
        val favScored = Store.isFavoriteTeam(scoringTeam)

        val (title, ch) = when {
            jinxSuccess -> "🧂🎉 A secada deu certo! $concedingTeam levou gol!" to when (mode) {
                "default" -> PushWorker.CHANNEL
                "whistle" -> CHANNEL_GOAL_WHISTLE
                else -> CHANNEL_GOAL_CHEER
            }
            jinxFail -> "😢 Deu ruim na secada... Gol do $scoringTeam" to when (mode) {
                "default" -> PushWorker.CHANNEL
                else -> CHANNEL_GOAL_SAD
            }
            favScored -> "⚽🎉 GOOOL do $scoringTeam!" to when (mode) {
                "default" -> PushWorker.CHANNEL
                "whistle" -> CHANNEL_GOAL_WHISTLE
                else -> CHANNEL_GOAL_CHEER
            }
            else -> "⚽ GOL do $scoringTeam!" to when (mode) {
                "default" -> PushWorker.CHANNEL
                "whistle" -> CHANNEL_GOAL_WHISTLE
                else -> CHANNEL_GOAL_CHEER
            }
        }
        alert(("goal_${f.id}_${h}_$a").hashCode(), title, body, ch)
    }

    private fun finalWhistle(f: Followed, h: String, a: String) {
        alert(("end_${f.id}").hashCode(), "Fim de jogo", "${f.home} $h x $a ${f.away}" + if (f.league.isNotBlank()) " · ${f.league}" else "")
    }

    private fun kickOff(f: Followed) {
        alert(("start_${f.id}").hashCode(), "Bola rolando!", "${f.home} x ${f.away}" + if (f.league.isNotBlank()) " · ${f.league}" else "")
    }

    // ------------------------------------------------------------ estado

    private fun persist() {
        val arr = JSONArray()
        followed.values.forEach {
            arr.put(JSONObject().put("id", it.id).put("slug", it.slug).put("league", it.league).put("home", it.home).put("away", it.away))
        }
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("list", arr.toString()).apply()
        following.value = followed.keys.toSet()
    }

    private fun restore() {
        val raw = getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("list", null) ?: return
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isNotBlank()) {
                followed[id] = Followed(id, o.optString("slug"), o.optString("league"), o.optString("home"), o.optString("away"))
            }
        }
    }

    private fun shutdown() {
        synchronized(followed) { followed.clear(); persist() }
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_LIVE = "placar_ao_vivo_v2"
        const val CHANNEL_GOAL_CHEER = "gols_torcida_v1"
        const val CHANNEL_GOAL_WHISTLE = "gols_apito_v1"
        const val CHANNEL_GOAL_SAD = "gols_secada_ruim_v1"
        private const val ONGOING_ID = 7000
        private const val PREFS = "live_follow"
        private const val ACTION_FOLLOW = "com.harpia.noticias.live.FOLLOW"
        private const val ACTION_STOP = "com.harpia.noticias.live.STOP"
        private const val ACTION_STOP_ALL = "com.harpia.noticias.live.STOP_ALL"
        private const val EXTRA_ID = "id"
        private const val EXTRA_SLUG = "slug"
        private const val EXTRA_LEAGUE = "league"
        private const val EXTRA_HOME = "home"
        private const val EXTRA_AWAY = "away"

        /** Ids dos jogos acompanhados (a tela do jogo usa para mostrar "Acompanhando"). */
        val following = mutableStateOf<Set<String>>(emptySet())

        fun createChannels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_LIVE, "Placar ao vivo", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Placar fixo dos jogos que você está acompanhando"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
            )
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            fun rawUri(resId: Int) = Uri.parse("android.resource://${ctx.packageName}/$resId")

            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_GOAL_CHEER, "Gols — Torcida comemorando", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Som de torcida no estádio para gols do seu time e secadas que deram certo"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(rawUri(R.raw.goal_cheer), audioAttrs)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 120, 80, 120, 80, 380)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_GOAL_WHISTLE, "Gols — Apito clássico", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Som de apito para gols dos jogos acompanhados"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(rawUri(R.raw.goal_whistle), audioAttrs)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 180, 90, 180)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_GOAL_SAD, "Secada deu ruim — Corneta triste", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Som triste quando o time que você está secando faz gol"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(rawUri(R.raw.goal_sad), audioAttrs)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 350, 180, 450)
                }
            )
            PushWorker.createChannel(ctx)
        }

        fun loadFollowing(ctx: Context) {
            val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("list", null) ?: return
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return
            following.value = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("id") }.filter { it.isNotBlank() }.toSet()
        }

        fun maxFollow(): Int = if (Store.isPro.value) 5 else Store.proConfig.value.freeMaxLiveFollow.coerceAtLeast(1)

        /** Começa a acompanhar. Retorna false se atingiu o limite do plano. */
        fun follow(ctx: Context, m: SportMatch): Boolean {
            if (m.id !in following.value && following.value.size >= maxFollow()) return false
            ContextCompat.startForegroundService(ctx, followIntent(ctx, m))
            following.value = following.value + m.id
            return true
        }

        fun unfollow(ctx: Context, id: String) {
            following.value = following.value - id
            val i = Intent(ctx, LiveMatchService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_ID, id)
            runCatching { ContextCompat.startForegroundService(ctx, i) }
        }

        /** Para de acompanhar todos os jogos e remove a notificação fixa. */
        fun stopAll(ctx: Context) {
            if (following.value.isEmpty()) return
            following.value = emptySet()
            val i = Intent(ctx, LiveMatchService::class.java).setAction(ACTION_STOP_ALL)
            runCatching { ContextCompat.startForegroundService(ctx, i) }
        }

        fun followIntent(ctx: Context, m: SportMatch): Intent =
            Intent(ctx, LiveMatchService::class.java)
                .setAction(ACTION_FOLLOW)
                .putExtra(EXTRA_ID, m.id)
                .putExtra(EXTRA_SLUG, m.leagueSlug)
                .putExtra(EXTRA_LEAGUE, m.league)
                .putExtra(EXTRA_HOME, m.home)
                .putExtra(EXTRA_AWAY, m.away)

        /** Para o botão "Acompanhar ao vivo" dentro da notificação "Bola rolando". */
        fun followPendingIntent(ctx: Context, m: SportMatch): PendingIntent =
            PendingIntent.getForegroundService(
                ctx,
                ("follow_" + m.id).hashCode(),
                followIntent(ctx, m),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}
