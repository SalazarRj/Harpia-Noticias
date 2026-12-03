package com.harpia.noticias.data

import android.app.Activity
import android.content.Context
import com.google.android.play.core.review.ReviewManagerFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v0.25 — Avaliação nativa 5★ da Google Play (In-App Review).
 * Pede avaliação apenas após 3 dias distintos de uso e no máximo uma vez a cada 90 dias.
 */
object ReviewHelper {
    private const val PREFS = "harpia_review"

    fun recordUsageAndMaybePrompt(activity: Activity) {
        runCatching {
            val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val days = prefs.getStringSet("days", emptySet())?.toMutableSet() ?: mutableSetOf()
            if (days.add(today)) {
                prefs.edit().putStringSet("days", days).apply()
            }
            val lastAsked = prefs.getLong("last_asked", 0L)
            val nowMs = System.currentTimeMillis()
            val ninetyDaysMs = 90L * 24L * 3600_000L
            if (days.size >= 3 && (lastAsked == 0L || nowMs - lastAsked > ninetyDaysMs)) {
                prefs.edit().putLong("last_asked", nowMs).apply()
                val manager = ReviewManagerFactory.create(activity)
                manager.requestReviewFlow().addOnCompleteListener { req ->
                    if (req.isSuccessful) {
                        manager.launchReviewFlow(activity, req.result)
                    }
                }
            }
        }
    }
}
