package com.harpia.noticias.admin

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class JobStatus(val ok: Boolean, val message: String, val lastRun: Long, val lastOk: Long)

data class Status(
    val version: String,
    val serverTime: Long,
    val rss: JobStatus,
    val finance: JobStatus,
    val weather: JobStatus,
    val rssErrors: List<String>,
    val cacheItems: Int,
    val articles: Int,
    val pinned: Int,
    val sources: Int,
    val enabledSources: Int,
    val pushes: Int,
)

data class Source(
    val id: Long,
    val name: String,
    val url: String,
    val category: String,
    val enabled: Boolean,
    val lastFetch: Long,
    val lastStatus: String,
    val itemCount: Int,
    val lang: String = "pt",
)

data class AdminArticle(
    val id: Long,
    val title: String,
    val link: String,
    val category: String,
    val published: Long,
    val pinned: Boolean,
    val source: String,
)

data class SentPush(val id: Long, val title: String, val body: String, val topic: String, val createdAt: Long)

data class FeedTest(val ok: Boolean, val count: Int, val sample: List<String>, val message: String)

data class AdminUpdateInfo(val versionCode: Int, val versionName: String, val notes: String, val downloadUrl: String)

data class Subscriber(
    val id: Long,
    val email: String,
    val accessCode: String,
    val plan: String,
    val status: String,
    val effectiveStatus: String,
    val expiresAt: Long,
    val deviceLabel: String,
    val channel: String = "stable",
)

data class AdminProConfig(
    val freeMaxAlerts: Int = 2,
    val freeMaxTeams: Int = 1,
    val freeMaxOffline: Int = 5,
    val freeMaxLiveFollow: Int = 1,
    val freeMaxPools: Int = 2,
    val freeAudioParagraphs: Int = 4,
    val proLongPeriods: Boolean = false,
    val proExtraIndices: Boolean = false,
    val autoBriefingEnabled: Boolean = true,
    val storeMode: String = "invite_only",
    val monthlyProductId: String = "harpia_pro_mensal",
    val annualProductId: String = "harpia_pro_anual",
    val monthlyPriceLabel: String = "R$ 9,90",
    val annualPriceLabel: String = "R$ 89,90",
    val annualMonthlyEquiv: String = "R$ 7,49",
    val annualSavingsPct: Int = 24,
    val trialDays: Int = 7,
    val highlightAnnual: Boolean = true,
    val promoBanner: String = "",
    // v0.50 — Tabela dinâmica de planos (Gratuito / Pro / VIP), limites e flags
    val vipMonthlyProductId: String = "harpia_vip_mensal",
    val vipAnnualProductId: String = "harpia_vip_anual",
    val vipMonthlyPriceLabel: String = "R$ 19,90",
    val vipAnnualPriceLabel: String = "R$ 179,90",
    val vipAnnualMonthlyEquiv: String = "R$ 14,99",
    val freeMaxExchanges: Int = 2,
    val freeMaxWalletAssets: Int = 2,
    val freeCopilotDaily: Int = 3,
    val proCopilotDaily: Int = 15,
    val vipCopilotDaily: Int = 50,
    val proUsdtComparator: Boolean = true,
    val proWidgetThemes: Boolean = true,
    val vipNaturalVoice: Boolean = false,
    val proExtraBenefits: String = "",
    val vipExtraBenefits: String = "",
)

data class ChannelRelease(
    val versionCode: Int,
    val versionName: String,
    val channel: String,
    val updatedAt: Long,
)

data class ReleaseChannels(
    val appStable: ChannelRelease?,
    val appBeta: ChannelRelease?,
    val appAlpha: ChannelRelease?,
    val adminStable: ChannelRelease?,
    val adminBeta: ChannelRelease?,
    val adminAlpha: ChannelRelease?,
    val appHistory: List<ChannelRelease> = emptyList(),
    val adminHistory: List<ChannelRelease> = emptyList(),
    val forceUpdateApp: Boolean = false,
)

data class TtsStatus(
    val provider: String,
    val source: String,
    val googleKey: String,
    val azureKey: String,
    val azureRegion: String,
    val usedChars: Long,
    val limitChars: Long,
)

data class DeviceItem(
    val deviceId: String,
    val label: String,
    val appVersion: String,
    val channel: String,
    val lastSeen: Long,
    val email: String,
    // v0.16
    val name: String = "",
    val adminNote: String = "",
    val nickname: String = "",
    val model: String = "",
    // v0.46 — Dados unificados do cliente (plano + temas + times + cliques)
    val plan: String = "free",
    val subStatus: String = "",
    val expiresAt: Long = 0L,
    val accessCode: String = "",
    val interests: List<String> = emptyList(),
    val teams: List<String> = emptyList(),
    val featureClicks: Map<String, Int> = emptyMap(),
) {
    /** Apelido do admin > nome informado pelo cliente > e-mail Pro > apelido do bolão > modelo do celular. */
    val displayName: String
        get() = listOf(adminNote, name, email, nickname, model).firstOrNull { it.isNotBlank() } ?: "Aparelho sem nome"
    val isPaidActive: Boolean
        get() = subStatus == "active" && expiresAt > System.currentTimeMillis()
}

data class RankingTheme(val name: String, val count: Int, val pct: Int)
data class RankingFeature(val name: String, val clicks: Int, val users: Int)
data class RankingTeam(val name: String, val count: Int)
data class AdminRanking(
    val totalDevices: Int = 0,
    val onlineToday: Int = 0,
    val active7d: Int = 0,
    val vipPro: Int = 0,
    val themes: List<RankingTheme> = emptyList(),
    val features: List<RankingFeature> = emptyList(),
    val teams: List<RankingTeam> = emptyList(),
)

data class AdminProPost(
    val id: Long,
    val title: String,
    val body: String,
    val tag: String,
    val createdAt: Long,
)

data class ServerRouting(
    val redirectUrl: String = "",
    val bootstrapUrl: String = "",
    val updatedAt: Long = 0,
)

class AdminException(message: String) : Exception(message)

object AdminPrefs {
    private lateinit var p: SharedPreferences
    fun init(ctx: Context) {
        if (!::p.isInitialized) p = ctx.applicationContext.getSharedPreferences("admin", Context.MODE_PRIVATE)
    }
    var workerUrl: String
        get() = p.getString("url", "").orEmpty().ifBlank { BuildConfig.WORKER_URL }
        set(v) = p.edit().putString("url", v.trim()).apply()
    var adminKey: String
        get() = p.getString("key", "").orEmpty()
        set(v) = p.edit().putString("key", v.trim()).apply()
    var updateChannel: String
        get() = p.getString("update_channel", "stable").orEmpty().ifBlank { "stable" }
        set(v) = p.edit().putString("update_channel", if (v == "alpha" || v == "beta") v else "stable").apply()
    val configured: Boolean get() = adminKey.isNotBlank() && !workerUrl.contains("SEU-SUBDOMINIO")
}

object AdminApi {

    val CATEGORIES = listOf("Agro", "Astronomia", "Brasil", "Carreira", "Carros", "Ciência & Saúde", "Cinema", "Economia", "Entretenimento", "Esportes", "F1", "Futebol", "Games", "Gastronomia", "Geral", "Mercados", "Mundo", "Música", "Novelas & TV", "Tecnologia", "Viagens")
    val TOPICS = listOf("Agro", "Astronomia", "Brasil", "Carreira", "Carros", "Ciência & Saúde", "Cinema", "Economia", "Entretenimento", "Esportes", "F1", "Finanças", "Futebol", "Games", "Gastronomia", "Geral", "Mercados", "Mundo", "Música", "Novelas & TV", "Tecnologia", "Viagens")

    private suspend fun call(method: String, path: String, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        val conn = URL(AdminPrefs.workerUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("X-Admin-Key", AdminPrefs.adminKey)
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).optString("error") }.getOrNull()
                throw AdminException(msg?.takeIf { it.isNotBlank() } ?: "Erro HTTP $code")
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: java.net.UnknownHostException) {
            throw AdminException("Servidor não encontrado. Confira a URL do Worker.")
        } catch (e: java.net.SocketTimeoutException) {
            throw AdminException("O servidor demorou para responder.")
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    // ---------------------------------------------------------------- status

    suspend fun status() = parseStatus(call("GET", "/admin/status"))
    suspend fun refresh() = parseStatus(call("POST", "/admin/refresh"))
    suspend fun clearCache() = parseStatus(call("POST", "/admin/cache/clear"))

    // ---------------------------------------------------------------- server routing (v0.26)

    suspend fun getServerRouting(): ServerRouting {
        val j = call("GET", "/admin/endpoint")
        return ServerRouting(
            redirectUrl = j.optString("redirect_url"),
            bootstrapUrl = j.optString("bootstrap_url"),
            updatedAt = j.optLong("updated_at"),
        )
    }

    suspend fun saveServerRouting(redirectUrl: String, bootstrapUrl: String): ServerRouting {
        val j = call(
            "PUT",
            "/admin/endpoint",
            JSONObject().put("redirect_url", redirectUrl.trim()).put("bootstrap_url", bootstrapUrl.trim()),
        )
        return ServerRouting(
            redirectUrl = j.optString("redirect_url"),
            bootstrapUrl = j.optString("bootstrap_url"),
            updatedAt = j.optLong("updated_at"),
        )
    }

    suspend fun testBootstrapJson(url: String): String = withContext(Dispatchers.IO) {
        val conn = URL(url.trim()).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.useCaches = false
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code !in 200..299) throw AdminException("HTTP $code ao ler o JSON")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val j = JSONObject(text)
            val found = j.optString("worker_url").ifBlank { j.optString("redirect_url") }.trim()
            if (!found.startsWith("http")) throw AdminException("Campo worker_url não encontrado no JSON")
            found
        } finally {
            conn.disconnect()
        }
    }

    private fun job(o: JSONObject?) = JobStatus(
        ok = o?.optBoolean("ok") ?: false,
        message = o?.optString("message").orEmpty(),
        lastRun = o?.optLong("last_run") ?: 0,
        lastOk = o?.optLong("last_ok") ?: 0,
    )

    private fun parseStatus(j: JSONObject): Status {
        val jobs = j.optJSONObject("jobs")
        val c = j.optJSONObject("cache") ?: JSONObject()
        val errs = j.optJSONArray("rss_errors") ?: JSONArray()
        return Status(
            version = j.optString("version"),
            serverTime = j.optLong("server_time", System.currentTimeMillis()),
            rss = job(jobs?.optJSONObject("rss")),
            finance = job(jobs?.optJSONObject("finance")),
            weather = job(jobs?.optJSONObject("weather")),
            rssErrors = (0 until errs.length()).map { errs.optString(it) },
            cacheItems = c.optInt("items"),
            articles = c.optInt("articles"),
            pinned = c.optInt("pinned"),
            sources = c.optInt("sources"),
            enabledSources = c.optInt("enabled_sources"),
            pushes = c.optInt("pushes"),
        )
    }

    // ---------------------------------------------------------------- fontes

    suspend fun sources(): List<Source> {
        val arr = call("GET", "/admin/sources").optJSONArray("sources") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Source(
                id = o.optLong("id"),
                name = o.optString("name"),
                url = o.optString("url"),
                category = o.optString("category"),
                enabled = o.optBoolean("enabled"),
                lastFetch = o.optLong("last_fetch"),
                lastStatus = o.optString("last_status"),
                itemCount = o.optInt("item_count"),
                lang = o.optString("lang", "pt").ifBlank { "pt" },
            )
        }
    }

    suspend fun addSource(name: String, url: String, category: String, lang: String = "pt") {
        call("POST", "/admin/sources", JSONObject().put("name", name).put("url", url).put("category", category).put("lang", lang).put("enabled", true))
    }

    suspend fun updateSource(id: Long, name: String? = null, url: String? = null, category: String? = null, enabled: Boolean? = null, lang: String? = null) {
        val b = JSONObject()
        if (name != null) b.put("name", name)
        if (url != null) b.put("url", url)
        if (category != null) b.put("category", category)
        if (enabled != null) b.put("enabled", enabled)
        if (lang != null) b.put("lang", lang)
        call("PUT", "/admin/sources/$id", b)
    }

    suspend fun deleteSource(id: Long) {
        call("DELETE", "/admin/sources/$id")
    }

    suspend fun testFeed(url: String): FeedTest {
        val j = call("POST", "/admin/sources/test", JSONObject().put("url", url))
        val s = j.optJSONArray("sample") ?: JSONArray()
        return FeedTest(j.optBoolean("ok"), j.optInt("count"), (0 until s.length()).map { s.optString(it) }, j.optString("message"))
    }

    // ---------------------------------------------------------------- curadoria

    suspend fun articles(query: String = "", pinnedOnly: Boolean = false, limit: Int = 40): List<AdminArticle> {
        val params = mutableListOf("limit=$limit")
        if (query.isNotBlank()) params += "q=${enc(query)}"
        if (pinnedOnly) params += "pinned=1"
        val arr = call("GET", "/admin/articles?" + params.joinToString("&")).optJSONArray("items") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            AdminArticle(
                o.optLong("id"), o.optString("title"), o.optString("link"), o.optString("category"),
                o.optLong("published"), o.optBoolean("pinned"), o.optString("source"),
            )
        }
    }

    suspend fun setPinned(id: Long, pinned: Boolean) {
        call("POST", "/admin/articles/$id/pin", JSONObject().put("pinned", pinned))
    }

    suspend fun sendPush(title: String, body: String, topic: String, link: String) {
        call("POST", "/admin/push", JSONObject().put("title", title).put("body", body).put("topic", topic).put("link", link))
    }

    suspend fun pushes(): List<SentPush> {
        val arr = call("GET", "/admin/push").optJSONArray("items") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SentPush(o.optLong("id"), o.optString("title"), o.optString("body"), o.optString("topic"), o.optLong("created_at"))
        }
    }

    suspend fun subscribers(): List<Subscriber> {
        val arr = call("GET", "/admin/subscribers").optJSONArray("subscribers") ?: JSONArray()
        return (0 until arr.length()).map { i -> parseSubscriber(arr.getJSONObject(i)) }
    }

    suspend fun createOrRenewSubscriber(email: String, days: Int, plan: String = "vip", channel: String = "stable"): Subscriber {
        val j = call("POST", "/admin/subscribers", JSONObject().put("email", email).put("days", days).put("plan", plan).put("channel", channel))
        return parseSubscriber(j.getJSONObject("subscriber"))
    }

    suspend fun setSubscriberChannel(id: Long, channel: String): Subscriber {
        val j = call("PUT", "/admin/subscribers/$id", JSONObject().put("action", "set_channel").put("channel", channel))
        return parseSubscriber(j.getJSONObject("subscriber"))
    }

    suspend fun updateSubscriber(id: Long, action: String, days: Int = 30): Subscriber {
        val j = call("PUT", "/admin/subscribers/$id", JSONObject().put("action", action).put("days", days))
        return parseSubscriber(j.getJSONObject("subscriber"))
    }

    suspend fun deleteSubscriber(id: Long) {
        call("DELETE", "/admin/subscribers/$id")
    }

    suspend fun proPosts(): List<AdminProPost> {
        val arr = call("GET", "/admin/pro/posts").optJSONArray("posts") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            AdminProPost(o.optLong("id"), o.optString("title"), o.optString("body"), o.optString("tag"), o.optLong("created_at"))
        }
    }

    suspend fun createProPost(title: String, body: String, tag: String) {
        call("POST", "/admin/pro/posts", JSONObject().put("title", title).put("body", body).put("tag", tag))
    }

    suspend fun deleteProPost(id: Long) {
        call("DELETE", "/admin/pro/posts/$id")
    }

    suspend fun proConfig(): AdminProConfig {
        val j = call("GET", "/admin/pro/config")
        return AdminProConfig(
            freeMaxAlerts = j.optInt("free_max_alerts", 2),
            freeMaxTeams = j.optInt("free_max_teams", 1),
            freeMaxOffline = j.optInt("free_max_offline", 5),
            freeMaxLiveFollow = j.optInt("free_max_live_follow", 1),
            freeMaxPools = j.optInt("free_max_pools", 2),
            freeAudioParagraphs = j.optInt("free_audio_paragraphs", 4),
            proLongPeriods = j.optBoolean("pro_long_periods", false),
            proExtraIndices = j.optBoolean("pro_extra_indices", false),
            autoBriefingEnabled = j.optBoolean("auto_briefing_enabled", true),
            storeMode = j.optString("store_mode", "invite_only"),
            monthlyProductId = j.optString("monthly_product_id", "harpia_pro_mensal"),
            annualProductId = j.optString("annual_product_id", "harpia_pro_anual"),
            monthlyPriceLabel = j.optString("monthly_price_label", "R$ 9,90"),
            annualPriceLabel = j.optString("annual_price_label", "R$ 89,90"),
            annualMonthlyEquiv = j.optString("annual_monthly_equiv", "R$ 7,49"),
            annualSavingsPct = j.optInt("annual_savings_pct", 24),
            trialDays = j.optInt("trial_days", 7),
            highlightAnnual = j.optBoolean("highlight_annual", true),
            promoBanner = j.optString("promo_banner", ""),
            vipMonthlyProductId = j.optString("vip_monthly_product_id", "harpia_vip_mensal"),
            vipAnnualProductId = j.optString("vip_annual_product_id", "harpia_vip_anual"),
            vipMonthlyPriceLabel = j.optString("vip_monthly_price_label", "R$ 19,90"),
            vipAnnualPriceLabel = j.optString("vip_annual_price_label", "R$ 179,90"),
            vipAnnualMonthlyEquiv = j.optString("vip_annual_monthly_equiv", "R$ 14,99"),
            freeMaxExchanges = j.optInt("free_max_exchanges", 2),
            freeMaxWalletAssets = j.optInt("free_max_wallet_assets", 2),
            freeCopilotDaily = j.optInt("free_copilot_daily", 3),
            proCopilotDaily = j.optInt("pro_copilot_daily", 15),
            vipCopilotDaily = j.optInt("vip_copilot_daily", 50),
            proUsdtComparator = j.optBoolean("pro_usdt_comparator", true),
            proWidgetThemes = j.optBoolean("pro_widget_themes", true),
            vipNaturalVoice = j.optBoolean("vip_natural_voice", false),
            proExtraBenefits = j.optString("pro_extra_benefits", ""),
            vipExtraBenefits = j.optString("vip_extra_benefits", ""),
        )
    }

    suspend fun saveProConfig(c: AdminProConfig) {
        call(
            "POST",
            "/admin/pro/config",
            JSONObject()
                .put("free_max_alerts", c.freeMaxAlerts)
                .put("free_max_teams", c.freeMaxTeams)
                .put("free_max_offline", c.freeMaxOffline)
                .put("free_max_live_follow", c.freeMaxLiveFollow)
                .put("free_max_pools", c.freeMaxPools)
                .put("free_audio_paragraphs", c.freeAudioParagraphs)
                .put("pro_long_periods", c.proLongPeriods)
                .put("pro_extra_indices", c.proExtraIndices)
                .put("auto_briefing_enabled", c.autoBriefingEnabled)
                .put("store_mode", c.storeMode)
                .put("monthly_product_id", c.monthlyProductId)
                .put("annual_product_id", c.annualProductId)
                .put("monthly_price_label", c.monthlyPriceLabel)
                .put("annual_price_label", c.annualPriceLabel)
                .put("annual_monthly_equiv", c.annualMonthlyEquiv)
                .put("annual_savings_pct", c.annualSavingsPct)
                .put("trial_days", c.trialDays)
                .put("highlight_annual", c.highlightAnnual)
                .put("promo_banner", c.promoBanner)
                .put("vip_monthly_product_id", c.vipMonthlyProductId)
                .put("vip_annual_product_id", c.vipAnnualProductId)
                .put("vip_monthly_price_label", c.vipMonthlyPriceLabel)
                .put("vip_annual_price_label", c.vipAnnualPriceLabel)
                .put("vip_annual_monthly_equiv", c.vipAnnualMonthlyEquiv)
                .put("free_max_exchanges", c.freeMaxExchanges)
                .put("free_max_wallet_assets", c.freeMaxWalletAssets)
                .put("free_copilot_daily", c.freeCopilotDaily)
                .put("pro_copilot_daily", c.proCopilotDaily)
                .put("vip_copilot_daily", c.vipCopilotDaily)
                .put("pro_usdt_comparator", c.proUsdtComparator)
                .put("pro_widget_themes", c.proWidgetThemes)
                .put("vip_natural_voice", c.vipNaturalVoice)
                .put("pro_extra_benefits", c.proExtraBenefits)
                .put("vip_extra_benefits", c.vipExtraBenefits)
        )
    }

    private fun parseRel(o: JSONObject?): ChannelRelease? {
        if (o == null || o.optInt("version_code", 0) <= 0) return null
        return ChannelRelease(
            versionCode = o.optInt("version_code"),
            versionName = o.optString("version_name"),
            channel = o.optString("channel", "stable"),
            updatedAt = o.optLong("updated_at"),
        )
    }

    suspend fun releaseChannels(): ReleaseChannels {
        val j = call("GET", "/admin/release")
        val ch = j.optJSONObject("channels")
        val app = ch?.optJSONObject("app")
        val adm = ch?.optJSONObject("admin")
        val hist = j.optJSONObject("history")
        fun parseHist(arr: JSONArray?) = (0 until (arr?.length() ?: 0)).mapNotNull { parseRel(arr?.optJSONObject(it)) }
        return ReleaseChannels(
            appStable = parseRel(app?.optJSONObject("stable") ?: j.optJSONObject("app")),
            appBeta = parseRel(app?.optJSONObject("beta")),
            appAlpha = parseRel(app?.optJSONObject("alpha")),
            adminStable = parseRel(adm?.optJSONObject("stable") ?: j.optJSONObject("admin")),
            adminBeta = parseRel(adm?.optJSONObject("beta")),
            adminAlpha = parseRel(adm?.optJSONObject("alpha")),
            appHistory = parseHist(hist?.optJSONArray("app")),
            adminHistory = parseHist(hist?.optJSONArray("admin")),
            forceUpdateApp = j.optBoolean("force_update_app", false),
        )
    }

    suspend fun setForceUpdate(enabled: Boolean) {
        call("POST", "/admin/release/force-update", JSONObject().put("enabled", enabled))
    }

    suspend fun promoteRelease(target: String, from: String, to: String) {
        call("POST", "/admin/release/promote", JSONObject().put("target", target).put("from", from).put("to", to))
    }

    suspend fun serveRelease(target: String, channel: String, versionCode: Int) {
        call("POST", "/admin/release/serve", JSONObject().put("target", target).put("channel", channel).put("version_code", versionCode))
    }

    suspend fun devices(): List<DeviceItem> {
        val arr = call("GET", "/admin/devices").optJSONArray("devices") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val model = o.optString("label")
            DeviceItem(
                deviceId = o.optString("device_id"),
                label = model.ifBlank { "Celular Android" },
                appVersion = o.optString("app_version"),
                channel = o.optString("channel", "stable").ifBlank { "stable" },
                lastSeen = o.optLong("last_seen"),
                email = o.optString("email"),
                name = o.optString("name"),
                adminNote = o.optString("admin_note"),
                nickname = o.optString("nickname"),
                model = model,
                plan = o.optString("plan", "free"),
                subStatus = o.optString("sub_status"),
                expiresAt = o.optLong("expires_at", 0L),
                accessCode = o.optString("access_code"),
                interests = o.optString("interests").split(",").map { it.trim() }.filter { it.isNotBlank() },
                teams = o.optString("teams").split(",").map { it.trim() }.filter { it.isNotBlank() },
                featureClicks = runCatching {
                    val fc = JSONObject(o.optString("feature_clicks", "{}"))
                    buildMap { fc.keys().forEach { k -> put(k, fc.optInt(k, 0)) } }
                }.getOrDefault(emptyMap()),
            )
        }
    }

    suspend fun ranking(): AdminRanking {
        val j = call("GET", "/admin/ranking")
        val ta = j.optJSONArray("themes") ?: JSONArray()
        val fa = j.optJSONArray("features") ?: JSONArray()
        val tma = j.optJSONArray("teams") ?: JSONArray()
        return AdminRanking(
            totalDevices = j.optInt("total_devices", 0),
            onlineToday = j.optInt("online_today", 0),
            active7d = j.optInt("active_7d", 0),
            vipPro = j.optInt("vip_pro", 0),
            themes = (0 until ta.length()).map { i ->
                val o = ta.getJSONObject(i)
                RankingTheme(o.optString("name"), o.optInt("count"), o.optInt("pct"))
            },
            features = (0 until fa.length()).map { i ->
                val o = fa.getJSONObject(i)
                RankingFeature(o.optString("name"), o.optInt("clicks"), o.optInt("users"))
            },
            teams = (0 until tma.length()).map { i ->
                val o = tma.getJSONObject(i)
                RankingTeam(o.optString("name"), o.optInt("count"))
            },
        )
    }

    // ------------------------------------------------------------ v0.17 — voz natural
    suspend fun ttsStatus(): TtsStatus {
        val j = call("GET", "/admin/tts")
        return TtsStatus(
            provider = j.optString("provider"),
            source = j.optString("source"),
            googleKey = j.optString("google_key"),
            azureKey = j.optString("azure_key"),
            azureRegion = j.optString("azure_region", "brazilsouth"),
            usedChars = j.optLong("used_chars"),
            limitChars = j.optLong("limit_chars"),
        )
    }

    suspend fun saveTts(googleKey: String? = null, azureKey: String? = null, azureRegion: String? = null, clear: Boolean = false) {
        val b = JSONObject()
        if (clear) b.put("clear", true)
        if (googleKey != null) b.put("google_key", googleKey)
        if (azureKey != null) b.put("azure_key", azureKey)
        if (azureRegion != null) b.put("azure_region", azureRegion)
        call("POST", "/admin/tts", b)
    }

    /** Gera um áudio de teste no Worker e devolve o MP3. */
    suspend fun testTts(voice: String): ByteArray = withContext(Dispatchers.IO) {
        val conn = URL(AdminPrefs.workerUrl.trimEnd('/') + "/admin/tts/test").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            conn.setRequestProperty("X-Admin-Key", AdminPrefs.adminKey)
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(JSONObject().put("voice", voice).toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val text = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val msg = runCatching { JSONObject(text).optString("error") }.getOrNull()
                throw AdminException(msg?.takeIf { it.isNotBlank() } ?: "Erro HTTP $code")
            }
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    /** v0.52 — Ativa/altera plano Pro/VIP/Gratuito remotamente para um aparelho sem código. */
    suspend fun grantDevicePlan(deviceId: String, plan: String, days: Int) {
        call(
            "POST",
            "/admin/device/grant-plan",
            JSONObject()
                .put("device_id", deviceId)
                .put("plan", plan)
                .put("days", days)
        )
    }

    suspend fun setDeviceNote(deviceId: String, note: String) {
        call("POST", "/admin/devices", JSONObject().put("device_id", deviceId).put("note", note))
    }

    suspend fun setDeviceChannel(deviceId: String, channel: String) {
        call("POST", "/admin/devices", JSONObject().put("device_id", deviceId).put("channel", channel))
    }

    suspend fun generateAutoBriefing() {
        call("POST", "/admin/pro/briefing", JSONObject())
    }

    suspend fun sendDigestEmail(): String {
        val j = call("POST", "/admin/pro/send-digest", JSONObject())
        val err = j.optString("error")
        if (err.isNotBlank()) return err
        return "Enviado para ${j.optInt("sent")} assinante(s)"
    }

    private fun parseSubscriber(o: JSONObject) = Subscriber(
        id = o.optLong("id"),
        email = o.optString("email"),
        accessCode = o.optString("access_code"),
        plan = o.optString("plan", "pro"),
        status = o.optString("status"),
        effectiveStatus = o.optString("effective_status", o.optString("status")),
        expiresAt = o.optLong("expires_at"),
        deviceLabel = o.optString("device_label"),
        channel = o.optString("channel", "stable").ifBlank { "stable" },
    )

    suspend fun checkUpdate(): AdminUpdateInfo? = withContext(Dispatchers.IO) {
        val base = AdminPrefs.workerUrl.trimEnd('/')
        if (!base.startsWith("http")) return@withContext null
        val ch = "alpha" // v0.13: Admin pega a mais nova de qualquer canal (o Worker também força isso)
        val conn = URL("$base/api/update?target=admin&channel=$ch").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            if (conn.responseCode !in 200..299) return@withContext null
            val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val code = j.optInt("version_code", 0)
            val url = j.optString("download_url")
            if (code <= 0 || url.isBlank()) null
            else AdminUpdateInfo(code, j.optString("version_name"), j.optString("notes"), url)
        } finally {
            conn.disconnect()
        }
    }
}
