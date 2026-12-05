package com.harpia.noticias.push

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import com.harpia.noticias.MainActivity
import com.harpia.noticias.R
import com.harpia.noticias.ui.applySavedOrBestVoice
import com.harpia.noticias.ui.formatTextForSpeech
import java.util.Locale

/**
 * v0.53 — Serviço de áudio em segundo plano (Harpia em 5 minutos):
 * continua narrando ao sair da tela ou bloquear o celular, com controles
 * Anterior / Pausar-Ouvir / Próximo / Fechar na barra de notificações e tela bloqueada.
 */
class AudioPlayerService : Service() {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var bgTitles: List<String> = emptyList()
    private var bgTexts: List<String> = emptyList()
    private var bgIndex: Int = 0
    private var bgSpeed: Float = 1.0f
    private var bgPlaying: Boolean = false
    private var bgActive: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        when (intent?.action) {
            ACTION_SYNC -> {
                bgActive = false
                stopBgTts()
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Harpia em 5 minutos" }
                val sub = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
                val playing = intent.getBooleanExtra(EXTRA_PLAYING, true)
                startFg(buildNotification(title, sub, playing))
            }
            ACTION_HANDOFF -> {
                val titles = intent.getStringArrayListExtra(EXTRA_TITLES).orEmpty()
                val texts = intent.getStringArrayListExtra(EXTRA_TEXTS).orEmpty()
                val startIdx = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, (texts.size - 1).coerceAtLeast(0))
                val spd = intent.getFloatExtra(EXTRA_SPEED, 1.0f)
                if (texts.isEmpty()) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                bgTitles = titles
                bgTexts = texts
                bgIndex = startIdx
                bgSpeed = spd
                bgPlaying = true
                bgActive = true
                startFg(buildNotification("Harpia em 5 minutos", currentBgSubtitle(), true))
                ensureTtsAndSpeak()
            }
            ACTION_TOGGLE -> {
                val cb = callbacks
                if (cb != null && !bgActive) {
                    cb.onToggle()
                } else if (bgActive) {
                    if (bgPlaying) {
                        bgPlaying = false
                        runCatching { tts?.stop() }
                        updateNotif("Harpia em 5 minutos", currentBgSubtitle(), false)
                    } else {
                        bgPlaying = true
                        updateNotif("Harpia em 5 minutos", currentBgSubtitle(), true)
                        ensureTtsAndSpeak()
                    }
                } else {
                    stopSelfSafely()
                }
            }
            ACTION_NEXT -> {
                val cb = callbacks
                if (cb != null && !bgActive) {
                    cb.onNext()
                } else if (bgActive && bgTexts.isNotEmpty()) {
                    if (bgIndex + 1 < bgTexts.size) {
                        bgIndex++
                        bgPlaying = true
                        updateNotif("Harpia em 5 minutos", currentBgSubtitle(), true)
                        ensureTtsAndSpeak()
                    } else {
                        stopSelfSafely()
                    }
                }
            }
            ACTION_PREV -> {
                val cb = callbacks
                if (cb != null && !bgActive) {
                    cb.onPrev()
                } else if (bgActive && bgTexts.isNotEmpty()) {
                    bgIndex = (bgIndex - 1).coerceAtLeast(0)
                    bgPlaying = true
                    updateNotif("Harpia em 5 minutos", currentBgSubtitle(), true)
                    ensureTtsAndSpeak()
                }
            }
            ACTION_CLOSE -> {
                callbacks?.onClose()
                stopSelfSafely()
            }
        }
        return START_NOT_STICKY
    }

    private fun currentBgSubtitle(): String {
        val t = bgTitles.getOrNull(bgIndex).orEmpty().ifBlank { "Resumo do dia" }
        return "$t · ${bgIndex + 1}/${bgTexts.size.coerceAtLeast(1)}"
    }

    private fun ensureTtsAndSpeak() {
        if (tts == null) {
            val listener = TextToSpeech.OnInitListener { st ->
                if (st == TextToSpeech.SUCCESS) {
                    tts?.let { eng ->
                        eng.language = Locale("pt", "BR")
                        applySavedOrBestVoice(eng)
                        eng.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}
                            override fun onDone(utteranceId: String?) {
                                if (!bgActive || !bgPlaying) return
                                if (bgIndex + 1 < bgTexts.size) {
                                    bgIndex++
                                    updateNotif("Harpia em 5 minutos", currentBgSubtitle(), true)
                                    speakCurrentBg()
                                } else {
                                    stopSelfSafely()
                                }
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                stopSelfSafely()
                            }
                        })
                    }
                    ttsReady = true
                    if (bgActive && bgPlaying) speakCurrentBg()
                }
            }
            tts = runCatching { TextToSpeech(applicationContext, listener, "com.google.android.tts") }
                .getOrElse { TextToSpeech(applicationContext, listener) }
        } else if (ttsReady) {
            speakCurrentBg()
        }
    }

    private fun speakCurrentBg() {
        val eng = tts ?: return
        val raw = bgTexts.getOrNull(bgIndex) ?: run { stopSelfSafely(); return }
        applySavedOrBestVoice(eng)
        eng.setSpeechRate(bgSpeed)
        val speech = formatTextForSpeech(raw)
        eng.speak(speech, TextToSpeech.QUEUE_FLUSH, null, "bg_$bgIndex")
    }

    private fun stopBgTts() {
        bgPlaying = false
        runCatching { tts?.stop() }
    }

    private fun stopSelfSafely() {
        bgActive = false
        bgPlaying = false
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        super.onDestroy()
    }

    private fun startFg(notif: Notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun updateNotif(title: String, subtitle: String, playing: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIF_ID, buildNotification(title, subtitle, playing))
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(CHANNEL_ID, "Player de Áudio Harpia", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Controles de áudio do Harpia em 5 minutos na tela bloqueada e barra de notificações"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun actionIntent(action: String, reqCode: Int): PendingIntent {
        val i = Intent(this, AudioPlayerService::class.java).apply { this.action = action }
        return PendingIntent.getService(this, reqCode, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun buildNotification(title: String, subtitle: String, playing: Boolean): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            900,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(subtitle.ifBlank { if (playing) "Reproduzindo resumo..." else "Pausado" })
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
            .addAction(android.R.drawable.ic_media_previous, "Anterior", actionIntent(ACTION_PREV, 901))
            .addAction(
                if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (playing) "Pausar" else "Ouvir",
                actionIntent(ACTION_TOGGLE, 902),
            )
            .addAction(android.R.drawable.ic_media_next, "Próximo", actionIntent(ACTION_NEXT, 903))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Fechar", actionIntent(ACTION_CLOSE, 904))
            .build()
    }

    interface Callbacks {
        fun onToggle()
        fun onNext()
        fun onPrev()
        fun onClose()
    }

    companion object {
        private const val CHANNEL_ID = "harpia_audio_player"
        private const val NOTIF_ID = 9401
        private const val ACTION_SYNC = "com.harpia.audio.SYNC"
        private const val ACTION_HANDOFF = "com.harpia.audio.HANDOFF"
        private const val ACTION_TOGGLE = "com.harpia.audio.TOGGLE"
        private const val ACTION_NEXT = "com.harpia.audio.NEXT"
        private const val ACTION_PREV = "com.harpia.audio.PREV"
        private const val ACTION_CLOSE = "com.harpia.audio.CLOSE"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_SUBTITLE = "subtitle"
        private const val EXTRA_PLAYING = "playing"
        private const val EXTRA_TITLES = "titles"
        private const val EXTRA_TEXTS = "texts"
        private const val EXTRA_INDEX = "index"
        private const val EXTRA_SPEED = "speed"

        @Volatile
        var callbacks: Callbacks? = null

        fun sync(context: Context, title: String, subtitle: String, playing: Boolean) {
            runCatching {
                val i = Intent(context.applicationContext, AudioPlayerService::class.java).apply {
                    action = ACTION_SYNC
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_SUBTITLE, subtitle)
                    putExtra(EXTRA_PLAYING, playing)
                }
                if (Build.VERSION.SDK_INT >= 26) context.applicationContext.startForegroundService(i)
                else context.applicationContext.startService(i)
            }
        }

        fun continueInBackground(
            context: Context,
            titles: List<String>,
            texts: List<String>,
            startIndex: Int,
            speed: Float,
        ) {
            if (texts.isEmpty()) return
            runCatching {
                val i = Intent(context.applicationContext, AudioPlayerService::class.java).apply {
                    action = ACTION_HANDOFF
                    putStringArrayListExtra(EXTRA_TITLES, ArrayList(titles))
                    putStringArrayListExtra(EXTRA_TEXTS, ArrayList(texts))
                    putExtra(EXTRA_INDEX, startIndex)
                    putExtra(EXTRA_SPEED, speed)
                }
                if (Build.VERSION.SDK_INT >= 26) context.applicationContext.startForegroundService(i)
                else context.applicationContext.startService(i)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val i = Intent(context.applicationContext, AudioPlayerService::class.java).apply {
                    action = ACTION_CLOSE
                }
                context.applicationContext.startService(i)
            }
        }
    }
}
