package com.harpia.noticias.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.harpia.noticias.BuildConfig
import org.json.JSONArray

/** Preferências locais: servidor, salvos, tópicos de notificação e cache offline. */
object Store {
    private lateinit var prefs: SharedPreferences

    val ALL_TOPICS = listOf("Geral", "Brasil", "Economia", "Mercados", "Finanças", "Futebol", "F1", "Esportes", "Mundo", "Tecnologia")
    val DEFAULT_QUOTES = setOf("IBOV", "USD", "BTC", "EUR")
    val POPULAR_TEAMS = listOf(
        "Flamengo", "Palmeiras", "Corinthians", "São Paulo", "Botafogo",
        "Atlético-MG", "Cruzeiro", "Grêmio", "Internacional", "Vasco",
        "Fluminense", "Bahia", "Fortaleza", "Santos", "Athletico-PR"
    )

    val saved = mutableStateListOf<Article>()
    val topics = mutableStateOf<Set<String>>(emptySet())
    val notificationsOn = mutableStateOf(true)
    val selectedQuotes = mutableStateOf<Set<String>>(DEFAULT_QUOTES)
    val favoriteTeam = mutableStateOf("")
    val manualCity = mutableStateOf("")

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("harpia_noticias", Context.MODE_PRIVATE)
        saved.clear()
        runCatching {
            val arr = JSONArray(prefs.getString("saved", "[]"))
            for (i in 0 until arr.length()) saved.add(Api.articleFrom(arr.getJSONObject(i)))
        }
        topics.value = prefs.getStringSet("topics", null)?.toSet() ?: ALL_TOPICS.toSet()
        notificationsOn.value = prefs.getBoolean("notifications_on", true)
        selectedQuotes.value = prefs.getStringSet("selected_quotes", null)?.toSet() ?: DEFAULT_QUOTES
        favoriteTeam.value = prefs.getString("favorite_team", "").orEmpty()
        manualCity.value = prefs.getString("manual_city", "").orEmpty()
    }

    fun workerUrl(): String {
        val custom = prefs.getString("worker_url", "")?.trim().orEmpty()
        return custom.ifBlank { BuildConfig.WORKER_URL }
    }

    fun customWorkerUrl(): String = prefs.getString("worker_url", "").orEmpty()

    fun setWorkerUrl(url: String) {
        prefs.edit().putString("worker_url", url.trim()).apply()
    }

    // ---------------------------------------------------------------- salvos

    fun isSaved(a: Article) = saved.any { it.link == a.link }

    fun toggleSaved(a: Article) {
        val idx = saved.indexOfFirst { it.link == a.link }
        if (idx >= 0) saved.removeAt(idx) else saved.add(0, a)
        val arr = JSONArray()
        saved.take(200).forEach { arr.put(Api.articleToJson(it)) }
        prefs.edit().putString("saved", arr.toString()).apply()
    }

    // ---------------------------------------------------------------- notificações

    fun toggleTopic(t: String) {
        val cur = topics.value.toMutableSet()
        if (!cur.add(t)) cur.remove(t)
        topics.value = cur
        prefs.edit().putStringSet("topics", cur).apply()
    }

    fun toggleQuoteSymbol(symbol: String) {
        val cur = selectedQuotes.value.toMutableSet()
        if (symbol in cur && cur.size > 1) cur.remove(symbol) else cur.add(symbol)
        selectedQuotes.value = cur
        prefs.edit().putStringSet("selected_quotes", cur).apply()
    }

    fun setFavoriteTeam(team: String) {
        val clean = team.trim()
        favoriteTeam.value = clean
        prefs.edit().putString("favorite_team", clean).apply()
    }

    fun setNotificationsOn(on: Boolean) {
        notificationsOn.value = on
        prefs.edit().putBoolean("notifications_on", on).apply()
    }

    fun lastPushId(): Long = prefs.getLong("last_push_id", -1L)
    fun setLastPushId(id: Long) = prefs.edit().putLong("last_push_id", id).apply()

    fun askedNotificationPermission(): Boolean = prefs.getBoolean("asked_notif", false)
    fun setAskedNotificationPermission() = prefs.edit().putBoolean("asked_notif", true).apply()

    fun askedInitialPermissions(): Boolean = prefs.getBoolean("asked_initial_perms", false)
    fun setAskedInitialPermissions() = prefs.edit().putBoolean("asked_initial_perms", true).apply()

    fun setManualCity(name: String, lat: Double, lon: Double) {
        manualCity.value = name
        prefs.edit()
            .putString("manual_city", name)
            .putString("manual_lat", lat.toString())
            .putString("manual_lon", lon.toString())
            .apply()
    }

    fun clearManualCity() {
        manualCity.value = ""
        prefs.edit().remove("manual_city").remove("manual_lat").remove("manual_lon").apply()
    }

    fun manualLatLon(): Pair<Double, Double>? {
        if (manualCity.value.isBlank()) return null
        val la = prefs.getString("manual_lat", null)?.toDoubleOrNull() ?: return null
        val lo = prefs.getString("manual_lon", null)?.toDoubleOrNull() ?: return null
        return la to lo
    }

    // ---------------------------------------------------------------- cache offline

    fun cacheHome(json: String) = prefs.edit().putString("cache_home", json).apply()
    fun cachedHome(): String? = prefs.getString("cache_home", null)
    fun cacheFinance(json: String) = prefs.edit().putString("cache_finance", json).apply()
    fun cachedFinance(): String? = prefs.getString("cache_finance", null)
}
