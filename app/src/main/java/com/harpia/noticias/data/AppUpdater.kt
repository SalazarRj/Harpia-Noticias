package com.harpia.noticias.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.material3.Surface
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.harpia.noticias.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object AppUpdater {
    /** v0.38 — Remove APKs antigos baixados pelo atualizador interno para não acumular arquivos. */
    fun cleanupOldApks(context: Context) {
        listOfNotNull(
            File(context.cacheDir, "updates"),
            context.externalCacheDir?.let { File(it, "updates") },
        ).forEach { dir ->
            runCatching {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && f.name.endsWith(".apk", ignoreCase = true)) {
                        f.delete()
                    }
                }
            }
        }
    }

    private fun cachedApk(context: Context, versionCode: Int): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        return File(dir, "harpia-v$versionCode.apk")
    }

    /** v0.53 — Pré-download silencioso do APK em segundo plano quando o aparelho está no Wi-Fi. */
    suspend fun preDownloadInBackground(context: Context, versionCode: Int, url: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (versionCode <= 0 || url.isBlank()) return@runCatching false
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return@runCatching false
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return@runCatching false
            val dest = cachedApk(context, versionCode)
            if (dest.exists() && dest.length() > 1_000_000L) return@runCatching true
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 45_000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) return@runCatching false
            val tmp = File(dest.parentFile, "tmp-$versionCode.apk")
            conn.inputStream.use { inp ->
                tmp.outputStream().use { out -> inp.copyTo(out) }
            }
            if (tmp.length() > 1_000_000L) {
                tmp.renameTo(dest)
                true
            } else {
                tmp.delete()
                false
            }
        }.getOrDefault(false)
    }

    fun installCachedIfReady(context: Context, versionCode: Int): Boolean = runCatching {
        val dest = cachedApk(context, versionCode)
        if (!dest.exists() || dest.length() < 1_000_000L) return@runCatching false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
        val install = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(install)
        true
    }.getOrDefault(false)

    suspend fun downloadAndInstall(
        context: Context,
        downloadUrl: String,
        onProgress: (Float) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            cleanupOldApks(context)
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val file = File(dir, "harpia-noticias-update.apk")
            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw Exception("Falha ao baixar (HTTP $code)")
                val total = conn.contentLengthLong
                var downloaded = 0L
                conn.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            downloaded += n
                            if (total > 0) withContext(Dispatchers.Main) {
                                onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            } catch (e: Throwable) {
                runCatching { file.delete() }
                throw e
            } finally {
                conn.disconnect()
            }

            withContext(Dispatchers.Main) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                    val permIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(permIntent)
                    throw Exception("Permita instalar apps desta fonte e toque em Atualizar novamente.")
                }
                val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
                val install = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(install)
            }
        }
    }
}

@Composable
fun UpdateDialog(info: UpdateInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf("") }

    val rawNotes = info.notes.ifBlank { "Melhorias de estabilidade e novidades no Harpia Notícias." }
    val lines = remember(rawNotes) {
        rawNotes.lines().map { it.trim() }.filter { it.isNotBlank() }
    }
    val scrollState = rememberScrollState()

    val isForced = info.forceUpdate
    Dialog(
        onDismissRequest = { if (!downloading && !isForced) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isForced,
            dismissOnClickOutside = !isForced,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF38BDF8).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.5f)),
                    ) {
                        Text(
                            if (isForced) "ATUALIZAÇÃO OBRIGATÓRIA · v${info.versionName}" else "NOVIDADE · v${info.versionName}",
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Text(
                    "Nova versão disponível",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                ) {
                    Column(
                        Modifier
                            .verticalScroll(scrollState)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        lines.forEach { ln ->
                            val clean = ln.removePrefix("•").removePrefix("-").trim()
                            val isHeader = ln.endsWith(":") && !ln.startsWith("•") && !ln.startsWith("-")
                            if (isHeader) {
                                Text(
                                    clean,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8),
                                )
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Box(
                                        Modifier
                                            .padding(top = 6.dp)
                                            .size(6.dp)
                                            .background(Color(0xFF38BDF8), CircleShape),
                                    )
                                    Text(
                                        clean,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                if (downloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (progress > 0f) {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            if (progress > 0f) "Baixando atualização (${(progress * 100).toInt()}%)..." else "Baixando atualização...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!downloading && !isForced) {
                        TextButton(onClick = onDismiss, modifier = Modifier.weight(0.4f)) {
                            Text("Depois", fontWeight = FontWeight.Medium)
                        }
                    }
                    Button(
                        enabled = !downloading,
                        shape = RoundedCornerShape(50),
                        onClick = {
                            downloading = true
                            error = ""
                            scope.launch {
                                val res = if (AppUpdater.installCachedIfReady(context, info.versionCode)) Result.success(Unit) else AppUpdater.downloadAndInstall(context, info.downloadUrl) { progress = it }
                                downloading = false
                                res.onSuccess { onDismiss() }
                                    .onFailure { error = it.message ?: "Erro ao atualizar" }
                            }
                        },
                        modifier = Modifier.weight(if (downloading || isForced) 1f else 0.6f),
                    ) {
                        Text("Atualizar agora", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
