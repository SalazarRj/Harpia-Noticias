package com.harpia.noticias.ui

import android.content.Context
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.harpia.noticias.data.Api
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.resume

/**
 * v0.17 — Narração com voz natural (neural) gerada no Worker.
 *  - toca trecho por trecho (sem o limite de 2.400 caracteres de antes) e já baixa o próximo enquanto fala;
 *  - guarda cada trecho em cache no aparelho: ouvir de novo (ou offline) não gasta internet nem cota;
 *  - velocidade ajustada no próprio player (o servidor gera sempre em 1x, então o cache serve para todas);
 *  - se a voz natural não estiver disponível, avisa via onFallback para usar a voz do aparelho.
 */
class NarrationPlayer(private val context: Context, private val scope: CoroutineScope) {
    var index by mutableIntStateOf(-1)
        private set
    var playing by mutableStateOf(false)
        private set
    var speed: Float = 1.0f
        set(v) {
            val clamped = v.coerceIn(0.5f, 2.5f)
            field = clamped
            player?.let { mp -> runCatching { if (mp.isPlaying) mp.playbackParams = mp.playbackParams.setSpeed(clamped) } }
        }

    private var job: Job? = null
    private var player: MediaPlayer? = null

    fun play(
        texts: List<String>,
        start: Int,
        voice: String,
        onIndex: (Int) -> Unit = {},
        onFallback: (Int) -> Unit = {},
        onFinished: () -> Unit = {},
    ) {
        stop()
        if (texts.isEmpty()) return
        playing = true
        job = scope.launch {
            var i = start.coerceIn(0, texts.lastIndex)
            var next: Deferred<File?>? = null
            while (i < texts.size) {
                index = i
                onIndex(i)
                val file = next?.await() ?: fetch(context, texts[i], voice)
                if (file == null) {
                    playing = false
                    index = -1
                    onFallback(i)
                    return@launch
                }
                next = if (i + 1 < texts.size) {
                    val t = texts[i + 1]
                    async(Dispatchers.IO) { fetch(context, t, voice) }
                } else null
                if (!playFile(file)) {
                    playing = false
                    index = -1
                    onFallback(i)
                    return@launch
                }
                i++
            }
            playing = false
            index = -1
            onFinished()
        }
    }

    private suspend fun playFile(f: File): Boolean = suspendCancellableCoroutine { cont ->
        val mp = MediaPlayer()
        player = mp
        runCatching {
            mp.setDataSource(f.absolutePath)
            mp.setOnCompletionListener { p -> runCatching { p.release() }; if (player === p) player = null; if (cont.isActive) cont.resume(true) }
            mp.setOnErrorListener { p, _, _ -> runCatching { p.release() }; if (player === p) player = null; if (cont.isActive) cont.resume(false); true }
            mp.prepare()
            if (speed != 1.0f) {
                runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speed) }
            }
            if (!mp.isPlaying) mp.start()
        }.onFailure {
            runCatching { mp.release() }
            player = null
            runCatching { f.delete() }
            if (cont.isActive) cont.resume(false)
        }
        cont.invokeOnCancellation { runCatching { mp.stop(); mp.release() } }
    }

    fun stop() {
        job?.cancel()
        job = null
        runCatching { player?.stop(); player?.release() }
        player = null
        playing = false
        index = -1
    }

    companion object {
        private fun dir(ctx: Context) = File(ctx.cacheDir, "narration").apply { mkdirs() }

        private fun keyFor(text: String, voice: String): String {
            val md = MessageDigest.getInstance("SHA-1").digest("$voice|${text.trim()}".toByteArray(Charsets.UTF_8))
            return md.joinToString("") { "%02x".format(it) }
        }

        fun cached(ctx: Context, text: String, voice: String): File? =
            File(dir(ctx), keyFor(text, voice) + ".mp3").takeIf { it.exists() && it.length() > 1000 }

        /** Baixa (ou pega do cache) o áudio de um trecho. Null = voz natural indisponível. */
        suspend fun fetch(ctx: Context, text: String, voice: String): File? = withContext(Dispatchers.IO) {
            if (text.isBlank()) return@withContext null
            cached(ctx, text, voice)?.let { it.setLastModified(System.currentTimeMillis()); return@withContext it }
            val bytes = Api.neuralTts(text, voice, 1.0f) ?: return@withContext null
            if (bytes.size < 1000) return@withContext null
            val f = File(dir(ctx), keyFor(text, voice) + ".mp3")
            runCatching { f.writeBytes(bytes) }.getOrNull() ?: return@withContext null
            trim(ctx)
            f
        }

        /** Mantém o cache em até ~60 MB, apagando os mais antigos. */
        private fun trim(ctx: Context) {
            val files = dir(ctx).listFiles()?.sortedByDescending { it.lastModified() } ?: return
            var total = 0L
            files.forEach { f ->
                total += f.length()
                if (total > 60L * 1024 * 1024) runCatching { f.delete() }
            }
        }
    }
}
