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
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Busca no Worker as notificações enviadas pelo app admin (a cada ~15 min)
 * e mostra as que batem com os tópicos escolhidos pelo usuário.
 */
class PushWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        Store.init(applicationContext)
        return try {
            val last = Store.lastPushId()
            val res = Api.push(if (last < 0) 0 else last)
            if (last < 0) {
                // primeira execução: não despeja notificações antigas de notícias, mas checa alertas de preço
                Store.setLastPushId(res.latestId)
                checkPriceAlerts()
                return Result.success()
            }
            val topics = Store.topics.value
            if (Store.notificationsOn.value) {
                res.items.filter { it.topic == "Geral" || it.topic in topics }.forEach { notify(it.id, it.title, it.body, it.link) }
            }
            val maxId = res.items.maxOfOrNull { it.id } ?: last
            Store.setLastPushId(maxOf(maxId, last))
            checkPriceAlerts()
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
                notify(
                    alert.id.hashCode().toLong(),
                    "Alerta de preço: ${alert.name}",
                    "${alert.symbol} atingiu $valStr (sua meta de $kind).",
                    "",
                )
                Store.disablePriceAlert(alert.id)
            }
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notify(id: Long, title: String, body: String, link: String) {
        val ctx = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val intent = if (link.isNotBlank()) {
            Intent(Intent.ACTION_VIEW, Uri.parse(link))
        } else {
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(ctx, id.toInt(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        createChannel(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id.toInt(), n)
        } catch (_: SecurityException) {
        }
    }

    companion object {
        const val CHANNEL = "noticias"
        private const val PERIODIC = "push-poll"

        fun createChannel(ctx: Context) {
            val ch = NotificationChannel(CHANNEL, "Notícias em destaque", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Alertas enviados pela redação"
            ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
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
