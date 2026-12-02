package com.harpia.noticias.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.harpia.noticias.BuildConfig
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.MatchEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * v0.15 — Compartilhar como imagem (1080x1350, formato de post).
 * Placar com escudos e gols, ou manchete com a fonte, sempre com a marca Harpia no rodapé.
 */
object ShareCards {
    private const val W = 1080
    private const val H = 1350

    private suspend fun loadBitmap(context: Context, url: String, size: Int): Bitmap? {
        if (url.isBlank()) return null
        val req = ImageRequest.Builder(context).data(url).allowHardware(false).size(size).build()
        val res = runCatching { context.imageLoader.execute(req) }.getOrNull()
        return (res as? SuccessResult)?.drawable?.let { d -> runCatching { d.toBitmap(size, size) }.getOrNull() }
    }

    private fun background(c: Canvas, top: Int, bottom: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
    }

    private fun text(size: Float, color: Int, bold: Boolean = false): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

    private fun drawWrapped(c: Canvas, s: String, x: Float, y: Float, width: Int, paint: TextPaint, maxLines: Int, center: Boolean = false): Float {
        val layout = StaticLayout.Builder.obtain(s, 0, s.length, paint, width)
            .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.12f)
            .setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        c.save()
        c.translate(x, y)
        layout.draw(c)
        c.restore()
        return y + layout.height
    }

    private fun footer(c: Canvas) {
        val p = text(34f, 0xCCFFFFFF.toInt(), bold = true)
        val label = "HARPIA NOTÍCIAS"
        c.drawText(label, (W - p.measureText(label)) / 2f, H - 120f, p)
        val p2 = text(28f, 0x99FFFFFF.toInt())
        val l2 = "Placar ao vivo, notícias e mercado no seu celular"
        c.drawText(l2, (W - p2.measureText(l2)) / 2f, H - 72f, p2)
    }

    private fun save(context: Context, bmp: Bitmap, name: String): File {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val f = File(dir, "$name.png")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    private fun shareFile(context: Context, f: File, text: String) {
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Compartilhar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    suspend fun shareMatch(
        context: Context,
        league: String,
        home: String,
        homeLogo: String,
        away: String,
        awayLogo: String,
        score: String,
        status: String,
        events: List<MatchEvent>,
    ) {
        val bmp = withContext(Dispatchers.IO) {
            val hl = loadBitmap(context, homeLogo, 260)
            val al = loadBitmap(context, awayLogo, 260)
            val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            background(c, 0xFF0F1B2D.toInt(), 0xFF1E3A5F.toInt())

            val lp = text(40f, 0xFFA8C7FA.toInt(), bold = true)
            c.drawText(league.uppercase(), (W - lp.measureText(league.uppercase())) / 2f, 150f, lp)

            val st = text(36f, 0xFFFFFFFF.toInt(), bold = true)
            val pill = RectF((W - st.measureText(status) - 60) / 2f, 190f, (W + st.measureText(status) + 60) / 2f, 250f)
            c.drawRoundRect(pill, 30f, 30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (status.startsWith("AO VIVO")) 0xFFE53935.toInt() else 0x33FFFFFF })
            c.drawText(status, (W - st.measureText(status)) / 2f, 233f, st)

            hl?.let { c.drawBitmap(it, 130f, 320f, null) }
            al?.let { c.drawBitmap(it, W - 130f - 260f, 320f, null) }
            val names = text(46f, 0xFFFFFFFF.toInt(), bold = true)
            drawWrapped(c, home, 60f, 610f, 400, names, 2, center = true)
            drawWrapped(c, away, W - 460f, 610f, 400, names, 2, center = true)

            val sc = text(150f, 0xFFFFFFFF.toInt(), bold = true)
            c.drawText(score, (W - sc.measureText(score)) / 2f, 510f, sc)

            var y = 800f
            val ev = text(38f, 0xFFE3E5EA.toInt())
            events.filter { it.kind == "goal" || it.kind == "red" }.take(7).forEach { e ->
                val icon = if (e.kind == "goal") "⚽" else "🟥"
                val team = if (e.side == "home") home else away
                val line = "${e.clock}  $icon  ${e.player}  ($team)"
                c.drawText(line, 120f, y, ev)
                y += 58f
            }
            footer(c)
            b
        }
        val f = withContext(Dispatchers.IO) { save(context, bmp, "placar") }
        shareFile(context, f, "$home $score $away · $league — via Harpia Notícias")
    }

    suspend fun shareArticle(context: Context, a: Article) {
        val bmp = withContext(Dispatchers.IO) {
            val img = if (a.image.isNotBlank()) {
                val req = ImageRequest.Builder(context).data(a.image).allowHardware(false).build()
                (runCatching { context.imageLoader.execute(req) }.getOrNull() as? SuccessResult)?.drawable?.let { d -> runCatching { d.toBitmap() }.getOrNull() }
            } else null
            val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            background(c, 0xFF101826.toInt(), 0xFF243B5A.toInt())
            var y = 90f
            if (img != null) {
                // recorte central da foto em 1080x620
                val targetH = 620
                val scale = maxOf(W.toFloat() / img.width, targetH.toFloat() / img.height)
                val sw = (W / scale).toInt().coerceAtMost(img.width)
                val sh = (targetH / scale).toInt().coerceAtMost(img.height)
                val sx = ((img.width - sw) / 2).coerceAtLeast(0)
                val sy = ((img.height - sh) / 2).coerceAtLeast(0)
                c.drawBitmap(img, android.graphics.Rect(sx, sy, sx + sw, sy + sh), android.graphics.Rect(0, 0, W, targetH), Paint(Paint.FILTER_BITMAP_FLAG))
                val fade = Paint().apply { shader = LinearGradient(0f, 380f, 0f, targetH.toFloat(), 0x00101826, 0xFF101826.toInt(), Shader.TileMode.CLAMP) }
                c.drawRect(0f, 380f, W.toFloat(), targetH.toFloat(), fade)
                y = targetH + 30f
            }
            val src = text(36f, 0xFFA8C7FA.toInt(), bold = true)
            c.drawText((a.brand.ifBlank { a.source }).uppercase() + "  ·  " + a.category.uppercase(), 70f, y + 20f, src)
            y += 60f
            val title = text(if (img != null) 62f else 78f, 0xFFFFFFFF.toInt(), bold = true)
            y = drawWrapped(c, a.title, 70f, y, W - 140, title, if (img != null) 5 else 8)
            if (a.summary.isNotBlank() && y < H - 360) {
                val sp = text(36f, 0xFFC7CDD6.toInt())
                val clean = android.text.Html.fromHtml(a.summary, android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim()
                drawWrapped(c, clean, 70f, y + 30f, W - 140, sp, 4)
            }
            footer(c)
            b
        }
        val f = withContext(Dispatchers.IO) { save(context, bmp, "noticia") }
        shareFile(context, f, "${a.title}\n${a.link}\n\nvia Harpia Notícias")
    }
}
