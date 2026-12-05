package com.harpia.noticias.data

import android.os.Build
import com.harpia.noticias.BuildConfig
import com.harpia.noticias.ui.I18n
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Article(
    val id: Long,
    val title: String,
    val link: String,
    val summary: String,
    val image: String,
    val category: String,
    val published: Long,
    val pinned: Boolean,
    val source: String,
    val brand: String,
    val color: String,
)

data class HourlyForecast(val time: String, val temp: Int, val rain: Int, val icon: String)

data class DailyForecast(val date: String, val max: Int, val min: Int, val rain: Int, val description: String, val icon: String)

data class WeatherAlert(val level: String, val title: String, val message: String)

data class Weather(
    val temp: Int,
    val feels: Int,
    val description: String,
    val icon: String,
    val isDay: Boolean,
    val max: Int,
    val min: Int,
    val hourly: List<HourlyForecast> = emptyList(),
    val daily: List<DailyForecast> = emptyList(),
    val alert: WeatherAlert? = null,
    val city: String = "",
    val windSpeed: Double = 0.0,
    val windDir: Double = 0.0,
)

data class FinanceSearchItem(val symbol: String, val name: String, val exchange: String, val type: String)

data class CurrencyHistory(
    val symbol: String,
    val name: String,
    val range: String,
    val value: Double,
    val display: String,
    val change: Double,
    val min: Double,
    val max: Double,
    val points: List<Double>,
    val commercial: Double = 0.0,
    val tourism: Double = 0.0,
    val bid: Double = 0.0,
    val ask: Double = 0.0,
    val note: String = "",
)

data class ExchangeBoard(
    val id: String,
    val name: String,
    val indexName: String,
    val indexDisplay: String,
    val indexChange: Double,
    val currency: String,
    val movers: List<Mover>,
)

data class TeamSearchResult(val name: String, val league: String, val badge: String)

data class SportMatch(
    val id: String,
    val league: String,
    val leagueSlug: String = "",
    val home: String,
    val homeLogo: String,
    val homeScore: String,
    val homeRank: Int = 0,
    val homeDelta: Int = 0,
    val away: String,
    val awayLogo: String,
    val awayScore: String,
    val awayRank: Int = 0,
    val awayDelta: Int = 0,
    val stage: String = "",
    val state: String,
    val statusText: String,
    val broadcast: String = "",
    val dateIso: String = "",
)

data class StandingRow(
    val rank: Int,
    val team: String,
    val logo: String,
    val points: Int,
    val played: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val gd: Int,
    val zone: String = "",
    val group: String = "",
    // v0.14
    val teamId: String = "",
    val goalsFor: Int = 0,
    val goalsAgainst: Int = 0,
    val zoneLabel: String = "",
    val zoneColor: String = "",
    // v0.20 — tabela em tempo real
    val delta: Int = 0,
    val live: Boolean = false,
    val liveResult: String = "",
)

data class StandingZone(val label: String, val color: String)
data class StandingsRules(val format: String, val points: String, val tiebreak: List<String>, val note: String)
data class StandingsCountry(val country: String, val flag: String, val leagues: List<Pair<String, String>>)

data class StandingsData(
    val league: String,
    val label: String,
    val rows: List<StandingRow>,
    val leagues: List<Pair<String, String>>,
    // v0.14
    val country: String = "",
    val flag: String = "",
    val season: String = "",
    val zones: List<StandingZone> = emptyList(),
    val rules: StandingsRules? = null,
    val catalog: List<StandingsCountry> = emptyList(),
    val live: Boolean = false,
)

data class MatchEvent(val clock: String, val kind: String, val side: String, val player: String)
data class MatchStat(val label: String, val home: String, val away: String)
data class MatchDetail(
    val id: String,
    val leagueSlug: String,
    val venue: String,
    val events: List<MatchEvent>,
    val stats: List<MatchStat>,
    // v0.12 — placar/status vindos junto com o detalhe (atualizam sozinhos na tela do jogo)
    val state: String = "",
    val statusText: String = "",
    val homeScore: String = "",
    val awayScore: String = "",
    val refreshS: Int = 0,
    // v0.17 — lance a lance e dados para buscar os melhores momentos
    val commentary: List<CommentaryItem> = emptyList(),
    val highlights: HighlightsInfo? = null,
    val lineups: MatchLineups? = null,
)

data class CommentaryItem(val clock: String, val text: String, val type: String, val goal: Boolean)
data class HighlightsInfo(val teamsScore: String, val competition: String, val year: String, val sp: String)
data class LineupPlayer(val name: String, val jersey: String, val position: String, val starter: Boolean)
data class TeamLineup(val formation: String = "", val starters: List<LineupPlayer> = emptyList(), val bench: List<LineupPlayer> = emptyList())
data class MatchLineups(val home: TeamLineup = TeamLineup(), val away: TeamLineup = TeamLineup())

/** Lista de jogos + intervalo sugerido pelo Worker para a próxima atualização. */
data class MatchesFeed(val items: List<SportMatch>, val refreshS: Int)

data class ProConfig(
    val freeMaxAlerts: Int = 2,
    val freeMaxTeams: Int = 1,
    val freeMaxOffline: Int = 5,
    val freeMaxCities: Int = 1,
    val proMaxCities: Int = 5,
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
    // v0.15
    val freeMaxLiveFollow: Int = 1,
    val freeMaxPools: Int = 2,
    val freeAudioParagraphs: Int = 4,
    // v0.50 — Tabela dinâmica de planos, limites e flags (Admin)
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

data class CopilotReply(
    val answer: String,
    val planTier: String = "free",
    val dailyLimit: Int = 3,
    val usedToday: Int = 0,
    val remainingToday: Int = 0,
)

data class TickerItem(val label: String, val value: String, val change: Double)

data class Quote(
    val symbol: String,
    val name: String,
    val value: Double,
    val display: String,
    val change: Double,
    val points: List<Double>,
)

data class Mover(val symbol: String, val name: String, val value: Double, val change: Double)

data class HomeData(
    val weather: Weather?,
    val ticker: List<TickerItem>,
    val featured: List<Article>,
    val latest: List<Article>,
)

data class FinanceData(
    val quotes: List<Quote>,
    val movers: List<Mover>,
    val news: List<Article>,
)

data class MacroIndicators(
    val selic: String,
    val cdi: String,
    val ipca: String,
    val fearGreedVal: Int = 50,
    val fearGreedLabel: String = "Neutro",
    val focusYear: String = "",
    val focusNextYear: String = "",
    val focusSelic: String = "",
    val focusSelicNext: String = "",
    val focusIpca: String = "",
    val focusIpcaNext: String = "",
    val focusUsd: String = "",
    val focusUsdNext: String = "",
    val focusPib: String = "",
    val focusPibNext: String = "",
    val outlookSummary: String = "",
)

data class PushMsg(val id: Long, val title: String, val body: String, val topic: String, val link: String)

data class PushResult(val latestId: Long, val items: List<PushMsg>)

data class ProPost(
    val id: Long,
    val title: String,
    val tag: String,
    val preview: String,
    val body: String,
    val locked: Boolean,
    val createdAt: Long,
)

data class ProPostsResponse(
    val isPro: Boolean,
    val reason: String,
    val posts: List<ProPost>,
)

data class ProActivateResult(
    val ok: Boolean,
    val token: String,
    val email: String,
    val plan: String,
    val expiresAt: Long,
    val replacedPrevious: Boolean,
    val error: String = "",
)

data class ProStatusResult(
    val active: Boolean,
    val email: String,
    val plan: String,
    val expiresAt: Long,
    val reason: String,
)

data class ArticleBody(
    val title: String,
    val image: String,
    val author: String,
    val paragraphs: List<String>,
    val paywall: Boolean,
    val error: String = "",
)

data class CityOption(val name: String, val state: String, val country: String, val lat: Double, val lon: Double)

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val downloadUrl: String,
    val channel: String = "stable",
    val forceUpdate: Boolean = false,
)

class ApiException(message: String) : Exception(message)

object Api {

    private fun base(): String = Store.workerUrl().trimEnd('/')

    private suspend fun get(path: String, proToken: String = ""): JSONObject = withContext(Dispatchers.IO) {
        val conn = URL(base() + path).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 12_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("Accept", "application/json")
            if (path.startsWith("/api/sports/") || path.startsWith("/api/update") || path.startsWith("/api/endpoint")) {
                conn.useCaches = false
                conn.setRequestProperty("Cache-Control", "no-cache, no-store")
            }
            if (proToken.isNotBlank()) conn.setRequestProperty("X-Pro-Token", proToken)
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).optString("error") }.getOrNull()
                throw ApiException(msg?.takeIf { it.isNotBlank() } ?: "Erro HTTP $code")
            }
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun postJson(path: String, body: JSONObject, proToken: String = ""): JSONObject = withContext(Dispatchers.IO) {
        val conn = URL(base() + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 12_000
            conn.readTimeout = 20_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Accept", "application/json")
            if (proToken.isNotBlank()) conn.setRequestProperty("X-Pro-Token", proToken)
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun fetchJsonAbsolute(fullUrl: String, timeoutMs: Int = 5500): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(fullUrl).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = timeoutMs
                conn.readTimeout = timeoutMs
                conn.useCaches = false
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("Cache-Control", "no-cache")
                if (conn.responseCode !in 200..299) return@runCatching null
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(text)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /**
     * Sincroniza roteamento remoto do servidor:
     * 1) Se o Worker atual informar redirect_url, valida o novo servidor e migra automaticamente.
     * 2) Atualiza bootstrap_url (JSON público de emergência) sempre que o Worker informar.
     * 3) Se o Worker atual estiver fora do ar, consulta o bootstrap_url salvo e migra automaticamente.
     */
    suspend fun syncEndpointConfig(): Boolean {
        val currentBase = base()
        val live = fetchJsonAbsolute("$currentBase/api/endpoint")
        if (live != null) {
            if (live.has("bootstrap_url")) {
                val bUrl = live.optString("bootstrap_url").trim()
                if (bUrl.isBlank() || bUrl.startsWith("http://") || bUrl.startsWith("https://")) {
                    Store.setBootstrapUrl(bUrl)
                }
            }
            val redir = live.optString("redirect_url").trim().trimEnd('/')
            if (redir.startsWith("http") && !redir.equals(currentBase, ignoreCase = true)) {
                val probe = fetchJsonAbsolute("$redir/api/endpoint")
                if (probe != null && probe.optBoolean("ok", true)) {
                    Store.setWorkerUrl(redir)
                    return true
                }
            }
            return false
        }
        // Worker principal inacessível: tenta JSON de emergência (bootstrap_url)
        val boot = Store.bootstrapUrl()
        if (boot.startsWith("http")) {
            val remote = fetchJsonAbsolute(boot)
            val candidate = remote?.optString("worker_url").orEmpty()
                .ifBlank { remote?.optString("redirect_url").orEmpty() }
                .trim().trimEnd('/')
            if (candidate.startsWith("http") && !candidate.equals(currentBase, ignoreCase = true)) {
                val probe = fetchJsonAbsolute("$candidate/api/endpoint")
                if (probe != null && probe.optBoolean("ok", true)) {
                    Store.setWorkerUrl(candidate)
                    return true
                }
            }
        }
        val defUrl = BuildConfig.WORKER_URL.trim().trimEnd('/')
        if (defUrl.startsWith("http") && !defUrl.equals(currentBase, ignoreCase = true)) {
            val probe = fetchJsonAbsolute("$defUrl/api/endpoint")
            if (probe != null && probe.optBoolean("ok", true)) {
                Store.setWorkerUrl("")
                return true
            }
        }
        return false
    }

    // ---------------------------------------------------------------- endpoints

    suspend fun weather(lat: Double?, lon: Double?): Weather? {
        val q = if (lat != null && lon != null) "?lat=$lat&lon=$lon" else ""
        val j = get("/api/weather$q")
        return parseWeatherObj(j.optJSONObject("weather") ?: j)
    }

    suspend fun home(lat: Double?, lon: Double?): HomeData {
        val params = mutableListOf("lang=${I18n.contentLang()}")
        if (lat != null && lon != null) { params += "lat=$lat"; params += "lon=$lon" }
        val j = get("/api/home?" + params.joinToString("&"))
        Store.cacheHome(j.toString())
        return parseHome(j)
    }

    fun cachedHome(): HomeData? = Store.cachedHome()?.let { runCatching { parseHome(JSONObject(it)) }.getOrNull() }

    suspend fun news(category: String?, group: String?, query: String?, before: Long?): List<Article> {
        val params = mutableListOf("limit=30", "lang=${I18n.contentLang()}")
        if (!category.isNullOrBlank()) params += "category=${enc(category)}"
        if (!group.isNullOrBlank()) params += "group=${enc(group)}"
        if (!query.isNullOrBlank()) params += "q=${enc(query)}"
        if (before != null) params += "before=$before"
        return parseArticles(get("/api/news?" + params.joinToString("&")).optJSONArray("items"))
    }

    suspend fun currencyHistory(symbol: String, range: String): CurrencyHistory {
        val j = get("/api/currency/history?symbol=${enc(symbol)}&range=${enc(range)}")
        val pa = j.optJSONArray("points") ?: JSONArray()
        return CurrencyHistory(
            symbol = j.optString("symbol"),
            name = j.optString("name"),
            range = j.optString("range"),
            value = j.optDouble("value").takeIf { it.isFinite() } ?: 0.0,
            display = j.optString("display"),
            change = j.optDouble("change").takeIf { it.isFinite() } ?: 0.0,
            min = j.optDouble("min").takeIf { it.isFinite() } ?: 0.0,
            max = j.optDouble("max").takeIf { it.isFinite() } ?: 0.0,
            points = (0 until pa.length()).mapNotNull { i -> pa.optDouble(i).takeIf { it.isFinite() } },
            commercial = j.optDouble("commercial", 0.0).takeIf { it.isFinite() } ?: 0.0,
            tourism = j.optDouble("tourism", 0.0).takeIf { it.isFinite() } ?: 0.0,
            bid = j.optDouble("bid", 0.0).takeIf { it.isFinite() } ?: 0.0,
            ask = j.optDouble("ask", 0.0).takeIf { it.isFinite() } ?: 0.0,
            note = j.optString("note"),
        )
    }

    suspend fun exchangeBoard(id: String): ExchangeBoard {
        val j = get("/api/finance/exchange?id=${enc(id)}")
        val ma = j.optJSONArray("movers") ?: JSONArray()
        val movers = (0 until ma.length()).mapNotNull { i ->
            val o = ma.optJSONObject(i) ?: return@mapNotNull null
            Mover(
                symbol = o.optString("symbol"),
                name = o.optString("name"),
                value = o.optDouble("value").takeIf { it.isFinite() } ?: 0.0,
                change = o.optDouble("change").takeIf { it.isFinite() } ?: 0.0,
            )
        }
        return ExchangeBoard(
            id = j.optString("id", id),
            name = j.optString("name", id),
            indexName = j.optString("index_name", id),
            indexDisplay = j.optString("index_display", "—"),
            indexChange = j.optDouble("index_change", 0.0).takeIf { it.isFinite() } ?: 0.0,
            currency = j.optString("currency", "R$"),
            movers = movers,
        )
    }

    suspend fun teamNews(team: String): List<Article> {
        val l = Store.appLang.value.let { if (it in listOf("en", "es")) it else "pt" }
        val j = get("/api/news/team?name=${enc(team)}&lang=$l")
        return parseArticles(j.optJSONArray("items"))
    }

    suspend fun sportsMatches(): List<SportMatch> = sportsFeed().items

    /** date = "yyyyMMdd" para outro dia (fuso de Brasília); vazio = jogos de agora. */
    suspend fun sportsFeed(force: Boolean = false, date: String = ""): MatchesFeed {
        val q = mutableListOf<String>()
        if (force) q += "force=1"
        if (date.isNotBlank()) q += "date=${enc(date)}"
        val j = get("/api/sports/matches" + if (q.isEmpty()) "" else "?" + q.joinToString("&"))
        val arr = j.optJSONArray("items") ?: JSONArray()
        val items = parseMatches(arr)
        val live = items.any { it.state == "in" }
        val refresh = j.optInt("refresh_s", 0).takeIf { it > 0 } ?: if (live) 20 else 120
        return MatchesFeed(items, refresh)
    }

    private fun parseMatches(arr: JSONArray): List<SportMatch> {
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            SportMatch(
                id = o.optString("id"),
                league = o.optString("league"),
                leagueSlug = o.optString("league_slug"),
                home = o.optString("home"),
                homeLogo = o.optString("home_logo"),
                homeScore = o.optString("home_score"),
                homeRank = o.optInt("home_rank", 0),
                homeDelta = o.optInt("home_delta", 0),
                away = o.optString("away"),
                awayLogo = o.optString("away_logo"),
                awayScore = o.optString("away_score"),
                awayRank = o.optInt("away_rank", 0),
                awayDelta = o.optInt("away_delta", 0),
                stage = o.optString("stage"),
                state = o.optString("state", "pre"),
                statusText = o.optString("status_text"),
                broadcast = o.optString("broadcast"),
                dateIso = o.optString("date_iso"),
            )
        }
    }

    suspend fun standings(leagueSlug: String = "bra.1"): StandingsData {
        val j = get("/api/sports/standings?league=${enc(leagueSlug)}")
        val arr = j.optJSONArray("rows") ?: JSONArray()
        val rows = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            StandingRow(
                rank = o.optInt("rank", i + 1),
                team = o.optString("team"),
                logo = o.optString("logo"),
                points = o.optInt("points", 0),
                played = o.optInt("played", 0),
                wins = o.optInt("wins", 0),
                draws = o.optInt("draws", 0),
                losses = o.optInt("losses", 0),
                gd = o.optInt("gd", 0),
                zone = o.optString("zone"),
                group = o.optString("group"),
                teamId = o.optString("team_id"),
                goalsFor = o.optInt("goals_for", 0),
                goalsAgainst = o.optInt("goals_against", 0),
                zoneLabel = o.optString("zone_label"),
                zoneColor = o.optString("zone_color"),
                delta = o.optInt("delta", 0),
                live = o.optBoolean("live", false),
                liveResult = o.optString("live_result"),
            )
        }
        val la = j.optJSONArray("leagues") ?: JSONArray()
        val leagues = (0 until la.length()).mapNotNull { i ->
            val o = la.optJSONObject(i) ?: return@mapNotNull null
            o.optString("slug") to o.optString("label")
        }
        val za = j.optJSONArray("zones") ?: JSONArray()
        val zones = (0 until za.length()).mapNotNull { i ->
            val o = za.optJSONObject(i) ?: return@mapNotNull null
            StandingZone(o.optString("label"), o.optString("color"))
        }
        val rules = j.optJSONObject("rules")?.let { r ->
            val tb = r.optJSONArray("tiebreak") ?: JSONArray()
            StandingsRules(
                format = r.optString("format"),
                points = r.optString("points"),
                tiebreak = (0 until tb.length()).map { tb.optString(it) }.filter { it.isNotBlank() },
                note = r.optString("note"),
            )
        }
        return StandingsData(
            league = j.optString("league", leagueSlug),
            label = j.optString("label", "Brasileirão"),
            rows = rows,
            leagues = leagues,
            country = j.optString("country"),
            flag = j.optString("flag"),
            season = j.optString("season"),
            zones = zones,
            rules = rules,
            catalog = parseCatalog(j.optJSONArray("catalog")),
            live = j.optBoolean("live", false),
        )
    }

    suspend fun standingsCatalog(): List<StandingsCountry> =
        parseCatalog(get("/api/sports/catalog").optJSONArray("catalog"))

    private fun parseCatalog(arr: JSONArray?): List<StandingsCountry> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val la = o.optJSONArray("leagues") ?: JSONArray()
            StandingsCountry(
                country = o.optString("country"),
                flag = o.optString("flag"),
                leagues = (0 until la.length()).mapNotNull { k ->
                    val l = la.optJSONObject(k) ?: return@mapNotNull null
                    l.optString("slug") to l.optString("label")
                },
            )
        }
    }

    suspend fun teamBadges(): Map<String, String> {
        val j = get("/api/sports/badges").optJSONObject("badges") ?: return emptyMap()
        val out = mutableMapOf<String, String>()
        j.keys().forEach { k -> out[k] = j.optString(k) }
        return out
    }

    suspend fun searchTeams(query: String): List<TeamSearchResult> {
        if (query.trim().length < 2) return emptyList()
        val arr = get("/api/sports/teams?q=${enc(query.trim())}").optJSONArray("results") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            TeamSearchResult(o.optString("name"), o.optString("league"), o.optString("badge"))
        }
    }

    suspend fun searchFinance(query: String): List<FinanceSearchItem> {
        if (query.trim().length < 2) return emptyList()
        val arr = get("/api/finance/search?q=${enc(query.trim())}").optJSONArray("results") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            FinanceSearchItem(o.optString("symbol"), o.optString("name"), o.optString("exchange"), o.optString("type"))
        }
    }

    suspend fun finance(): FinanceData {
        val extra = Store.customQuoteSymbols.value
        val params = mutableListOf("lang=${I18n.contentLang()}")
        if (extra.isNotEmpty()) params += "extra=${enc(extra.joinToString(","))}"
        val j = get("/api/finance?" + params.joinToString("&"))
        Store.cacheFinance(j.toString())
        return parseFinance(j)
    }

    fun cachedFinance(): FinanceData? = Store.cachedFinance()?.let { runCatching { parseFinance(JSONObject(it)) }.getOrNull() }

    suspend fun push(since: Long): PushResult {
        val j = get("/api/push?since=$since")
        val arr = j.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            PushMsg(o.optLong("id"), o.optString("title"), o.optString("body"), o.optString("topic", "Geral"), o.optString("link"))
        }
        return PushResult(j.optLong("latest_id"), items)
    }

    suspend fun searchCities(query: String): List<CityOption> {
        if (query.trim().length < 2) return emptyList()
        val arr = get("/api/geocode?q=${enc(query.trim())}").optJSONArray("results") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            CityOption(o.optString("name"), o.optString("state"), o.optString("country"), o.optDouble("lat"), o.optDouble("lon"))
        }
    }

    suspend fun readArticle(articleUrl: String): ArticleBody {
        val j = get("/api/article?url=${enc(articleUrl)}")
        val pa = j.optJSONArray("paragraphs") ?: JSONArray()
        return ArticleBody(
            title = j.optString("title"),
            image = j.optString("image"),
            author = j.optString("author"),
            paragraphs = (0 until pa.length()).mapNotNull { i -> pa.optString(i).takeIf { it.isNotBlank() } },
            paywall = j.optBoolean("paywall", false),
            error = j.optString("error"),
        )
    }

    suspend fun matchDetail(leagueSlug: String, eventId: String, fast: Boolean = false): MatchDetail {
        val j = get("/api/sports/match?league=${enc(leagueSlug.ifBlank { "bra.1" })}&id=${enc(eventId)}" + if (fast) "&fast=1" else "")
        val ea = j.optJSONArray("events") ?: JSONArray()
        val events = (0 until ea.length()).mapNotNull { i ->
            val o = ea.optJSONObject(i) ?: return@mapNotNull null
            MatchEvent(o.optString("clock"), o.optString("kind"), o.optString("side"), o.optString("player"))
        }
        val sa = j.optJSONArray("stats") ?: JSONArray()
        val stats = (0 until sa.length()).mapNotNull { i ->
            val o = sa.optJSONObject(i) ?: return@mapNotNull null
            MatchStat(o.optString("label"), o.optString("home"), o.optString("away"))
        }
        return MatchDetail(
            id = j.optString("id", eventId),
            leagueSlug = j.optString("league_slug", leagueSlug),
            venue = j.optString("venue"),
            events = events,
            stats = stats,
            state = j.optString("state"),
            statusText = j.optString("status_text"),
            homeScore = j.optString("home_score"),
            awayScore = j.optString("away_score"),
            refreshS = j.optInt("refresh_s", 0),
            commentary = (j.optJSONArray("commentary") ?: JSONArray()).let { ca ->
                (0 until ca.length()).mapNotNull { i ->
                    val o = ca.optJSONObject(i) ?: return@mapNotNull null
                    CommentaryItem(o.optString("clock"), o.optString("text"), o.optString("type"), o.optBoolean("goal"))
                }
            },
            highlights = j.optJSONObject("highlights")?.let { h ->
                HighlightsInfo(h.optString("teams_score"), h.optString("competition"), h.optString("year"), h.optString("sp"))
            },
            lineups = j.optJSONObject("lineups")?.let { lu ->
                fun parseTeam(o: JSONObject?): TeamLineup {
                    if (o == null) return TeamLineup()
                    fun parseList(arr: JSONArray?): List<LineupPlayer> =
                        if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { i ->
                            val p = arr.optJSONObject(i) ?: return@mapNotNull null
                            LineupPlayer(p.optString("name"), p.optString("jersey"), p.optString("position"), p.optBoolean("starter", true))
                        }
                    return TeamLineup(o.optString("formation"), parseList(o.optJSONArray("starters")), parseList(o.optJSONArray("bench")))
                }
                MatchLineups(parseTeam(lu.optJSONObject("home")), parseTeam(lu.optJSONObject("away")))
            },
        )
    }

    suspend fun neuralTts(text: String, voice: String = "female", rate: Float = 1.0f): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(base() + "/api/tts").openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 5_000
                conn.readTimeout = 12_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val payload = JSONObject().put("text", text.take(2400)).put("voice", voice).put("rate", rate.toDouble()).put("lang", I18n.contentLang())
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode in 200..299) conn.inputStream.use { it.readBytes() } else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun pingDevice() {
        val lbl = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        val clicks = Store.peekPendingClicks()
        val body = JSONObject()
            .put("device_id", Store.deviceId())
            .put("label", lbl)
            .put("v", BuildConfig.VERSION_NAME)
            .put("name", Store.userName.value)
            .put("interests", JSONArray(Store.userInterestsOrder.value))
            .put("teams", JSONArray(Store.favoriteTeams.value.toList()))
        if (clicks.length() > 0) body.put("clicks", clicks)
        val resp = postJson("/api/device/ping", body)
        if (clicks.length() > 0) Store.clearPendingClicks()
        val rp = resp.optJSONObject("remote_plan")
        if (rp != null) {
            if (rp.optBoolean("active", false)) {
                val tok = rp.optString("token")
                val pl = rp.optString("plan", "pro")
                val em = rp.optString("email", "")
                val exp = rp.optLong("expires_at", 0L)
                if (tok.isNotBlank() && (tok != Store.proToken() || !Store.isPro.value || Store.proPlan.value != pl || Store.proExpiresAt.value != exp)) {
                    Store.saveProSession(tok, em, exp, pl)
                }
            } else if (rp.optBoolean("revoked", false) && Store.isPro.value) {
                Store.clearProSession()
            }
        }
    }

    suspend fun checkUpdate(target: String = "app"): UpdateInfo? {
        val lbl = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        val ts = System.currentTimeMillis()
        val j = get("/api/update?target=${enc(target)}&device_id=${enc(Store.deviceId())}&label=${enc(lbl)}&v=${enc(BuildConfig.VERSION_NAME)}&name=${enc(Store.userName.value)}&_t=$ts")
        val code = j.optInt("version_code", 0)
        val url = j.optString("download_url")
        if (code <= 0 || url.isBlank()) return null
        return UpdateInfo(
            versionCode = code,
            versionName = j.optString("version_name"),
            notes = j.optString("notes"),
            downloadUrl = url,
            channel = j.optString("channel", "stable"),
            forceUpdate = j.optBoolean("force_update", false),
        )
    }

    suspend fun activatePro(identifier: String, deviceId: String, deviceLabel: String): ProActivateResult {
        val j = postJson(
            "/api/pro/activate",
            JSONObject()
                .put("identifier", identifier.trim())
                .put("device_id", deviceId)
                .put("device_label", deviceLabel)
        )
        return ProActivateResult(
            ok = j.optBoolean("ok", false),
            token = j.optString("token"),
            email = j.optString("email"),
            plan = j.optString("plan", "pro"),
            expiresAt = j.optLong("expires_at", 0L),
            replacedPrevious = j.optBoolean("replaced_previous_device", false),
            error = j.optString("error"),
        )
    }

    suspend fun proStatus(token: String, deviceId: String): ProStatusResult {
        val j = get("/api/pro/status?token=${enc(token)}&device_id=${enc(deviceId)}", proToken = token)
        return ProStatusResult(
            active = j.optBoolean("active", false),
            email = j.optString("email"),
            plan = j.optString("plan", "pro"),
            expiresAt = j.optLong("expires_at", 0L),
            reason = j.optString("reason"),
        )
    }

    suspend fun proPosts(token: String): ProPostsResponse {
        val j = get("/api/pro/posts", proToken = token)
        val arr = j.optJSONArray("posts") ?: JSONArray()
        val list = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            ProPost(
                id = o.optLong("id"),
                title = o.optString("title"),
                tag = o.optString("tag", "Radar Pro"),
                preview = o.optString("preview"),
                body = o.optString("body"),
                locked = o.optBoolean("locked", true),
                createdAt = o.optLong("created_at"),
            )
        }
        return ProPostsResponse(
            isPro = j.optBoolean("is_pro", false),
            reason = j.optString("reason"),
            posts = list,
        )
    }

    suspend fun activeCategories(): List<String> {
        val arr = get("/api/categories").optJSONArray("active_categories") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
    }

    suspend fun proConfig(): ProConfig {
        val j = get("/api/pro/config")
        return ProConfig(
            freeMaxAlerts = j.optInt("free_max_alerts", 2),
            freeMaxTeams = j.optInt("free_max_teams", 1),
            freeMaxOffline = j.optInt("free_max_offline", 5),
            freeMaxCities = j.optInt("free_max_cities", 1),
            proMaxCities = j.optInt("pro_max_cities", 5),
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
            freeMaxLiveFollow = j.optInt("free_max_live_follow", 1),
            freeMaxPools = j.optInt("free_max_pools", 2),
            freeAudioParagraphs = j.optInt("free_audio_paragraphs", 4),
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

    suspend fun setEmailDigest(token: String, enabled: Boolean): Boolean {
        val j = postJson("/api/pro/email-pref", JSONObject().put("enabled", enabled), proToken = token)
        return j.optBoolean("ok", false)
    }

    suspend fun deleteProAccount(token: String): Boolean {
        val j = postJson("/api/pro/delete-account", JSONObject(), proToken = token)
        return j.optBoolean("ok", false)
    }

    // ---------------------------------------------------------------- parsing

    private fun parseHome(j: JSONObject): HomeData {
        val w = j.optJSONObject("weather")
        val weather = w?.let { parseWeatherObj(it) }
        val t = j.optJSONArray("ticker") ?: JSONArray()
        val ticker = (0 until t.length()).map { i ->
            val o = t.getJSONObject(i)
            TickerItem(o.optString("label"), o.optString("value"), o.optDouble("change", 0.0))
        }
        return HomeData(weather, ticker, parseArticles(j.optJSONArray("featured")), parseArticles(j.optJSONArray("latest")))
    }

    private fun parseWeatherObj(it: JSONObject): Weather? {
        if (!it.has("temp")) return null
        val ha = it.optJSONArray("hourly") ?: JSONArray()
        val hourly = (0 until ha.length()).mapNotNull { i ->
            val o = ha.optJSONObject(i) ?: return@mapNotNull null
            HourlyForecast(o.optString("time"), o.optInt("temp"), o.optInt("rain"), o.optString("icon", "cloud"))
        }
        val da = it.optJSONArray("daily") ?: JSONArray()
        val daily = (0 until da.length()).mapNotNull { i ->
            val o = da.optJSONObject(i) ?: return@mapNotNull null
            DailyForecast(o.optString("date"), o.optInt("max"), o.optInt("min"), o.optInt("rain"), o.optString("description"), o.optString("icon", "cloud"))
        }
        val alObj = it.optJSONObject("alert")
        val alert = alObj?.let { a ->
            val t = a.optString("title")
            if (t.isNotBlank()) WeatherAlert(a.optString("level", "warning"), t, a.optString("message")) else null
        }
        return Weather(
            temp = it.optInt("temp"),
            feels = it.optInt("feels"),
            description = it.optString("description"),
            icon = it.optString("icon", "cloud"),
            isDay = it.optBoolean("is_day", true),
            max = it.optInt("max"),
            min = it.optInt("min"),
            hourly = hourly,
            daily = daily,
            alert = alert,
            city = it.optString("city"),
            windSpeed = it.optDouble("wind_speed", 0.0).takeIf { v -> v.isFinite() } ?: 0.0,
            windDir = it.optDouble("wind_dir", 0.0).takeIf { v -> v.isFinite() } ?: 0.0,
        )
    }

    private fun parseFinance(j: JSONObject): FinanceData {
        val qa = j.optJSONArray("quotes") ?: JSONArray()
        val quotes = (0 until qa.length()).map { i ->
            val o = qa.getJSONObject(i)
            val pa = o.optJSONArray("points") ?: JSONArray()
            Quote(
                symbol = o.optString("symbol"),
                name = o.optString("name"),
                value = o.optDouble("value", 0.0),
                display = o.optString("display"),
                change = o.optDouble("change", 0.0),
                points = (0 until pa.length()).map { k -> pa.optDouble(k, 0.0) },
            )
        }
        val ma = j.optJSONArray("movers") ?: JSONArray()
        val movers = (0 until ma.length()).map { i ->
            val o = ma.getJSONObject(i)
            Mover(o.optString("symbol"), o.optString("name"), o.optDouble("value", 0.0), o.optDouble("change", 0.0))
        }
        return FinanceData(quotes, movers, parseArticles(j.optJSONArray("news")))
    }

    fun parseArticles(arr: JSONArray?): List<Article> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { articleFrom(it) } }
    }

    fun articleFrom(o: JSONObject) = Article(
        id = o.optLong("id"),
        title = o.optString("title"),
        link = o.optString("link"),
        summary = o.optString("summary"),
        image = o.optString("image"),
        category = o.optString("category"),
        published = o.optLong("published"),
        pinned = o.optBoolean("pinned"),
        source = o.optString("source"),
        brand = o.optString("brand"),
        color = o.optString("color", "#3F5878"),
    )

    /** v0.49 — Indicadores macro do Brasil (Selic, CDI e IPCA 12m via Banco Central). */
    suspend fun financeMacro(): MacroIndicators? = runCatching {
        val j = get("/api/finance/macro")
        MacroIndicators(
            selic = j.optString("selic", "—"),
            cdi = j.optString("cdi", "—"),
            ipca = j.optString("ipca", "—"),
            fearGreedVal = j.optInt("fear_greed_value", 50),
            fearGreedLabel = j.optString("fear_greed_label", "Neutro"),
            focusYear = j.optString("focus_year", ""),
            focusNextYear = j.optString("focus_next_year", ""),
            focusSelic = j.optString("focus_selic", ""),
            focusSelicNext = j.optString("focus_selic_next", ""),
            focusIpca = j.optString("focus_ipca", ""),
            focusIpcaNext = j.optString("focus_ipca_next", ""),
            focusUsd = j.optString("focus_usd", ""),
            focusUsdNext = j.optString("focus_usd_next", ""),
            focusPib = j.optString("focus_pib", ""),
            focusPibNext = j.optString("focus_pib_next", ""),
            outlookSummary = j.optString("outlook_summary", ""),
        )
    }.getOrNull()

    /** v0.50 — Harpia Copiloto em todos os planos (com cota diária controlada pelo Admin). */
    suspend fun copilotAsk(
        prompt: String,
        lat: Double? = null,
        lon: Double? = null,
        windowDays: Int = 30,
        teams: List<String> = emptyList(),
    ): CopilotReply {
        val body = JSONObject()
            .put("prompt", prompt.trim().take(280))
            .put("window_days", windowDays)
            .put("user_name", Store.userName.value.trim().take(40))
            .put("device_id", Store.deviceId())
            .put("teams", JSONArray(teams.take(5)))
        if (lat != null && lon != null) {
            body.put("lat", lat)
            body.put("lon", lon)
        }
        val j = postJson("/api/copilot/ask", body, proToken = Store.proToken())
        val ans = j.optString("answer").ifBlank { throw ApiException(j.optString("error").ifBlank { "Sem resposta do Copiloto." }) }
        val limit = j.optInt("daily_limit", Store.copilotDailyLimit())
        val used = j.optInt("used_today", Store.copilotUsedToday.value + 1)
        val rem = j.optInt("remaining_today", (limit - used).coerceAtLeast(0))
        Store.syncCopilotQuota(used)
        return CopilotReply(
            answer = ans,
            planTier = j.optString("plan_tier", if (Store.isVip()) "vip" else if (Store.isPro.value) "pro" else "free"),
            dailyLimit = limit,
            usedToday = used,
            remainingToday = rem,
        )
    }

    fun articleToJson(a: Article): JSONObject = JSONObject()
        .put("id", a.id).put("title", a.title).put("link", a.link).put("summary", a.summary)
        .put("image", a.image).put("category", a.category).put("published", a.published)
        .put("pinned", a.pinned).put("source", a.source).put("brand", a.brand).put("color", a.color)
}
