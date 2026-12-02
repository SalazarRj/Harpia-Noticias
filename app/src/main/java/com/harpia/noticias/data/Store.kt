package com.harpia.noticias.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.harpia.noticias.BuildConfig
import org.json.JSONArray

/** Preferências locais: servidor, salvos, tópicos de notificação e cache offline. */
data class TeamInfo(val name: String, val abbr: String, val league: String, val primaryHex: Long, val secondaryHex: Long)

object Store {
    private lateinit var prefs: SharedPreferences

    val ALL_TOPICS = listOf("Geral", "Brasil", "Economia", "Mercados", "Finanças", "Futebol", "F1", "Esportes", "Mundo", "Tecnologia")
    val DEFAULT_QUOTES = setOf("IBOV", "USD", "BTC", "EUR")
    val TEAM_LEAGUES = listOf("Todos", "Série A", "Série B", "Europa")
    val TEAM_CATALOG = listOf(
        TeamInfo("Flamengo", "FLA", "Série A", 0xFFC52613, 0xFF111111),
        TeamInfo("Palmeiras", "PAL", "Série A", 0xFF006437, 0xFFFFFFFF),
        TeamInfo("Botafogo", "BOT", "Série A", 0xFF1A1A1A, 0xFFFFFFFF),
        TeamInfo("Corinthians", "COR", "Série A", 0xFF111111, 0xFFFFFFFF),
        TeamInfo("São Paulo", "SAO", "Série A", 0xFFC52613, 0xFF111111),
        TeamInfo("Atlético-MG", "CAM", "Série A", 0xFF1A1A1A, 0xFFFFFFFF),
        TeamInfo("Cruzeiro", "CRU", "Série A", 0xFF003DA5, 0xFFFFFFFF),
        TeamInfo("Grêmio", "GRE", "Série A", 0xFF0D80BF, 0xFF111111),
        TeamInfo("Internacional", "INT", "Série A", 0xFFE5050F, 0xFFFFFFFF),
        TeamInfo("Vasco", "VAS", "Série A", 0xFF111111, 0xFFFFFFFF),
        TeamInfo("Fluminense", "FLU", "Série A", 0xFF8A0538, 0xFF00613C),
        TeamInfo("Bahia", "BAH", "Série A", 0xFF005CA9, 0xFFE30613),
        TeamInfo("Fortaleza", "FOR", "Série A", 0xFF004B9B, 0xFFE30613),
        TeamInfo("Santos", "SAN", "Série A", 0xFF222222, 0xFFFFFFFF),
        TeamInfo("Bragantino", "RBB", "Série A", 0xFFD2003C, 0xFFFFFFFF),
        TeamInfo("Vitória", "VIT", "Série A", 0xFFC52613, 0xFF111111),
        TeamInfo("Athletico-PR", "CAP", "Série B", 0xFFC8102E, 0xFF111111),
        TeamInfo("Coritiba", "CFC", "Série B", 0xFF005B36, 0xFFFFFFFF),
        TeamInfo("Goiás", "GOI", "Série B", 0xFF006A4E, 0xFFFFFFFF),
        TeamInfo("Ceará", "CEA", "Série B", 0xFF111111, 0xFFFFFFFF),
        TeamInfo("Sport", "SPT", "Série B", 0xFFC8102E, 0xFF111111),
        TeamInfo("Real Madrid", "RMA", "Europa", 0xFFFEBE10, 0xFF00529F),
        TeamInfo("Barcelona", "BAR", "Europa", 0xFF004D98, 0xFFA50044),
        TeamInfo("Manchester City", "MCI", "Europa", 0xFF6CABDD, 0xFF1C2C5B),
        TeamInfo("Arsenal", "ARS", "Europa", 0xFFEF0107, 0xFFFFFFFF),
        TeamInfo("Liverpool", "LIV", "Europa", 0xFFC8102E, 0xFF00B2A9),
        TeamInfo("PSG", "PSG", "Europa", 0xFF004170, 0xFFDA291C)
    )

    val saved = mutableStateListOf<Article>()
    val topics = mutableStateOf<Set<String>>(emptySet())
    val notificationsOn = mutableStateOf(true)
    val selectedQuotes = mutableStateOf<Set<String>>(DEFAULT_QUOTES)
    val customQuoteSymbols = mutableStateOf<Set<String>>(emptySet())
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
        customQuoteSymbols.value = prefs.getStringSet("custom_quotes", null)?.toSet() ?: emptySet()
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

    fun addCustomQuoteSymbol(symbol: String) {
        val sym = symbol.trim().uppercase()
        if (sym.isBlank()) return
        val curCustom = customQuoteSymbols.value.toMutableSet().apply { add(sym) }
        customQuoteSymbols.value = curCustom
        val curSel = selectedQuotes.value.toMutableSet().apply { add(sym) }
        selectedQuotes.value = curSel
        prefs.edit().putStringSet("custom_quotes", curCustom).putStringSet("selected_quotes", curSel).apply()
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
