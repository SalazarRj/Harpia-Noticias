package com.harpia.noticias.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// ---------------------------------------------------------------- v0.15 — modelos

data class TeamInfoX(val id: String, val name: String, val fullName: String, val logo: String, val leagueSlug: String, val league: String)

data class TeamGame(
    val id: String,
    val leagueSlug: String,
    val league: String,
    val dateIso: String,
    val home: String,
    val homeLogo: String,
    val away: String,
    val awayLogo: String,
    val homeScore: String,
    val awayScore: String,
    val state: String,
    val statusText: String,
    val broadcast: String,
    val result: String,
) {
    fun toSportMatch(): SportMatch = SportMatch(
        id = id, league = league, leagueSlug = leagueSlug, home = home, homeLogo = homeLogo, homeScore = homeScore,
        away = away, awayLogo = awayLogo, awayScore = awayScore, state = state, statusText = statusText,
        broadcast = broadcast, dateIso = dateIso,
    )
}

data class TeamStanding(
    val leagueSlug: String,
    val league: String,
    val rank: Int,
    val points: Int,
    val played: Int,
    val zoneLabel: String,
    val zoneColor: String,
    val around: List<StandingRow>,
)

data class TeamOverview(
    val found: Boolean,
    val team: TeamInfoX?,
    val live: TeamGame?,
    val next: List<TeamGame>,
    val last: List<TeamGame>,
    val standing: TeamStanding?,
)

data class Story(
    val key: String,
    val title: String,
    val summary: String,
    val why: String,
    val image: String,
    val category: String,
    val published: Long,
    val sourceCount: Int,
    val items: List<Article>,
    val ai: Boolean,
)

data class AudioParagraph(val kind: String, val title: String, val text: String, val link: String, val headline: String = "")
data class DailyAudio(val title: String, val paragraphs: List<AudioParagraph>)

data class PoolSummary(
    val code: String,
    val name: String,
    val members: Int,
    val isOwner: Boolean,
    val nickname: String,
    val myPoints: Int,
    val myPosition: Int,
    val openCount: Int,
)

data class PoolRankRow(val position: Int, val nickname: String, val points: Int, val exact: Int, val hits: Int, val played: Int, val me: Boolean)
data class PoolOpenMatch(
    val id: String,
    val league: String,
    val home: String,
    val homeLogo: String,
    val away: String,
    val awayLogo: String,
    val dateIso: String,
    val statusText: String,
    val myHome: Int?,
    val myAway: Int?,
)
data class PoolGuess(val nickname: String, val homePred: Int, val awayPred: Int, val points: Int, val me: Boolean)
data class PoolResult(val matchId: String, val home: String, val away: String, val homeScore: Int, val awayScore: Int, val guesses: List<PoolGuess>)
data class PoolPending(val matchId: String, val home: String, val away: String, val homePred: Int, val awayPred: Int)
data class PoolDetail(
    val code: String,
    val name: String,
    val isOwner: Boolean,
    val isMember: Boolean,
    val members: Int,
    val ranking: List<PoolRankRow>,
    val open: List<PoolOpenMatch>,
    val pending: List<PoolPending>,
    val results: List<PoolResult>,
    val rules: String,
)

/** Resposta de uma ação (criar/entrar/palpite): ok ou mensagem de erro do servidor. */
data class ActionResult(val ok: Boolean, val error: String = "", val code: String = "", val name: String = "")

// ---------------------------------------------------------------- v0.15 — chamadas

object ApiX {
    private fun base(): String = Store.workerUrl().trimEnd('/')
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun request(method: String, path: String, body: JSONObject? = null): Pair<Int, JSONObject> =
        withContext(Dispatchers.IO) {
            val conn = URL(base() + path).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = method
                conn.connectTimeout = 12_000
                conn.readTimeout = 25_000
                conn.useCaches = false
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("Cache-Control", "no-cache")
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                code to (runCatching { JSONObject(text) }.getOrNull() ?: JSONObject())
            } finally {
                conn.disconnect()
            }
        }

    private suspend fun getJson(path: String): JSONObject {
        val (code, j) = request("GET", path)
        if (code !in 200..299) throw ApiException(j.optString("error").ifBlank { "Erro HTTP $code" })
        return j
    }

    private fun action(code: Int, j: JSONObject) = ActionResult(
        ok = code in 200..299 && j.optString("error").isBlank(),
        error = j.optString("error").ifBlank { if (code in 200..299) "" else "Erro HTTP $code" },
        code = j.optString("code"),
        name = j.optString("name"),
    )

    private fun JSONObject.intOrNull(key: String): Int? = if (has(key) && !isNull(key)) optInt(key) else null

    // ------------------------------------------------------------ Meu time

    private fun game(o: JSONObject) = TeamGame(
        id = o.optString("id"),
        leagueSlug = o.optString("league_slug"),
        league = o.optString("league"),
        dateIso = o.optString("date_iso"),
        home = o.optString("home"),
        homeLogo = o.optString("home_logo"),
        away = o.optString("away"),
        awayLogo = o.optString("away_logo"),
        homeScore = o.optString("home_score"),
        awayScore = o.optString("away_score"),
        state = o.optString("state", "pre"),
        statusText = o.optString("status_text"),
        broadcast = o.optString("broadcast"),
        result = o.optString("result"),
    )

    private fun games(arr: JSONArray?): List<TeamGame> =
        if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { game(it) } }

    suspend fun teamOverview(name: String): TeamOverview {
        val j = getJson("/api/sports/team?name=${enc(name)}")
        if (!j.optBoolean("found", false)) return TeamOverview(false, null, null, emptyList(), emptyList(), null)
        val t = j.optJSONObject("team") ?: JSONObject()
        val st = j.optJSONObject("standing")
        val standing = st?.let { s ->
            val arr = s.optJSONArray("around") ?: JSONArray()
            TeamStanding(
                leagueSlug = s.optString("league_slug"),
                league = s.optString("league"),
                rank = s.optInt("rank"),
                points = s.optInt("points"),
                played = s.optInt("played"),
                zoneLabel = s.optString("zone_label"),
                zoneColor = s.optString("zone_color"),
                around = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    StandingRow(
                        rank = o.optInt("rank"), team = o.optString("team"), logo = o.optString("logo"),
                        points = o.optInt("points"), played = o.optInt("played"), wins = o.optInt("wins"),
                        draws = o.optInt("draws"), losses = o.optInt("losses"), gd = o.optInt("gd"),
                        teamId = o.optString("team_id"), zoneLabel = o.optString("zone_label"), zoneColor = o.optString("zone_color"),
                        delta = o.optInt("delta", 0), live = o.optBoolean("live", false), liveResult = o.optString("live_result"),
                    )
                },
            )
        }
        return TeamOverview(
            found = true,
            team = TeamInfoX(
                id = t.optString("id"), name = t.optString("name"), fullName = t.optString("full_name"),
                logo = t.optString("logo"), leagueSlug = t.optString("league_slug"), league = t.optString("league"),
            ),
            live = j.optJSONObject("live")?.let { game(it) },
            next = games(j.optJSONArray("next")),
            last = games(j.optJSONArray("last")),
            standing = standing,
        )
    }

    // ------------------------------------------------------------ Histórias

    suspend fun stories(): List<Story> {
        val arr = getJson("/api/stories").optJSONArray("items") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Story(
                key = o.optString("key"),
                title = o.optString("title"),
                summary = o.optString("summary"),
                why = o.optString("why"),
                image = o.optString("image"),
                category = o.optString("category"),
                published = o.optLong("published"),
                sourceCount = o.optInt("source_count", 2),
                items = Api.parseArticles(o.optJSONArray("items")),
                ai = o.optBoolean("ai", false),
            )
        }
    }

    // ------------------------------------------------------------ Harpia em 5 minutos

    suspend fun dailyAudio(teams: List<String>, lat: Double?, lon: Double?): DailyAudio {
        val params = mutableListOf(
            "teams=${enc(teams.take(3).joinToString("|"))}",
            "name=${enc(Store.userName.value.substringBefore(" "))}",
            // v0.18 — resumo pelos assuntos de interesse da pessoa
            "topics=${enc(dailyTopicsKey())}",
        )
        if (lat != null && lon != null) { params += "lat=$lat"; params += "lon=$lon" }
        val j = getJson("/api/daily-audio?" + params.joinToString("&"))
        val arr = j.optJSONArray("paragraphs") ?: JSONArray()
        return DailyAudio(
            title = j.optString("title", "Harpia em 5 minutos"),
            paragraphs = (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                AudioParagraph(o.optString("kind"), o.optString("title"), o.optString("text"), o.optString("link"), o.optString("headline"))
            }.filter { it.text.isNotBlank() },
        )
    }

    // ------------------------------------------------------------ Bolão

    suspend fun myPools(): List<PoolSummary> {
        val arr = getJson("/api/pools?device_id=${enc(Store.deviceId())}").optJSONArray("pools") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            PoolSummary(
                code = o.optString("code"), name = o.optString("name"), members = o.optInt("members"),
                isOwner = o.optBoolean("is_owner"), nickname = o.optString("nickname"),
                myPoints = o.optInt("my_points"), myPosition = o.optInt("my_position"), openCount = o.optInt("open_count"),
            )
        }
    }

    suspend fun createPool(name: String, nickname: String): ActionResult {
        val (c, j) = request("POST", "/api/pools", JSONObject().put("device_id", Store.deviceId()).put("name", name).put("nickname", nickname))
        return action(c, j)
    }

    suspend fun joinPool(code: String, nickname: String): ActionResult {
        val (c, j) = request("POST", "/api/pools/join", JSONObject().put("device_id", Store.deviceId()).put("code", code.trim().uppercase()).put("nickname", nickname))
        return action(c, j)
    }

    suspend fun leavePool(code: String): ActionResult {
        val (c, j) = request("POST", "/api/pools/${enc(code)}/leave", JSONObject().put("device_id", Store.deviceId()))
        return action(c, j)
    }

    suspend fun predict(code: String, matchId: String, home: Int, away: Int): ActionResult {
        val body = JSONObject().put("device_id", Store.deviceId()).put("match_id", matchId).put("home_pred", home).put("away_pred", away)
        val (c, j) = request("POST", "/api/pools/${enc(code)}/predict", body)
        return action(c, j)
    }

    suspend fun pool(code: String): PoolDetail {
        val j = getJson("/api/pools/${enc(code)}?device_id=${enc(Store.deviceId())}")
        val ra = j.optJSONArray("ranking") ?: JSONArray()
        val oa = j.optJSONArray("open") ?: JSONArray()
        val pa = j.optJSONArray("pending") ?: JSONArray()
        val rs = j.optJSONArray("results") ?: JSONArray()
        return PoolDetail(
            code = j.optString("code", code),
            name = j.optString("name"),
            isOwner = j.optBoolean("is_owner"),
            isMember = j.optBoolean("is_member"),
            members = j.optInt("members"),
            ranking = (0 until ra.length()).mapNotNull { i ->
                val o = ra.optJSONObject(i) ?: return@mapNotNull null
                PoolRankRow(o.optInt("position"), o.optString("nickname"), o.optInt("points"), o.optInt("exact"), o.optInt("hits"), o.optInt("played"), o.optBoolean("me"))
            },
            open = (0 until oa.length()).mapNotNull { i ->
                val o = oa.optJSONObject(i) ?: return@mapNotNull null
                PoolOpenMatch(
                    id = o.optString("id"), league = o.optString("league"), home = o.optString("home"), homeLogo = o.optString("home_logo"),
                    away = o.optString("away"), awayLogo = o.optString("away_logo"), dateIso = o.optString("date_iso"),
                    statusText = o.optString("status_text"), myHome = o.intOrNull("my_home"), myAway = o.intOrNull("my_away"),
                )
            },
            pending = (0 until pa.length()).mapNotNull { i ->
                val o = pa.optJSONObject(i) ?: return@mapNotNull null
                PoolPending(o.optString("match_id"), o.optString("home"), o.optString("away"), o.optInt("home_pred"), o.optInt("away_pred"))
            },
            results = (0 until rs.length()).mapNotNull { i ->
                val o = rs.optJSONObject(i) ?: return@mapNotNull null
                val ga = o.optJSONArray("guesses") ?: JSONArray()
                PoolResult(
                    matchId = o.optString("match_id"), home = o.optString("home"), away = o.optString("away"),
                    homeScore = o.optInt("home_score"), awayScore = o.optInt("away_score"),
                    guesses = (0 until ga.length()).mapNotNull { k ->
                        val g = ga.optJSONObject(k) ?: return@mapNotNull null
                        PoolGuess(g.optString("nickname"), g.optInt("home_pred"), g.optInt("away_pred"), g.optInt("points"), g.optBoolean("me"))
                    },
                )
            },
            rules = j.optString("rules"),
        )
    }
}

// ---------------------------------------------------------------- v0.17 — jogo em JSON (para abrir pela notificação)

fun SportMatch.toJsonString(): String = JSONObject()
    .put("id", id).put("league", league).put("league_slug", leagueSlug)
    .put("home", home).put("home_logo", homeLogo).put("home_score", homeScore).put("home_rank", homeRank)
    .put("away", away).put("away_logo", awayLogo).put("away_score", awayScore).put("away_rank", awayRank)
    .put("stage", stage).put("state", state).put("status_text", statusText).put("broadcast", broadcast).put("date_iso", dateIso)
    .toString()

fun sportMatchFromJson(raw: String?): SportMatch? {
    val o = runCatching { JSONObject(raw ?: return null) }.getOrNull() ?: return null
    if (o.optString("id").isBlank()) return null
    return SportMatch(
        id = o.optString("id"), league = o.optString("league"), leagueSlug = o.optString("league_slug"),
        home = o.optString("home"), homeLogo = o.optString("home_logo"), homeScore = o.optString("home_score"), homeRank = o.optInt("home_rank"),
        away = o.optString("away"), awayLogo = o.optString("away_logo"), awayScore = o.optString("away_score"), awayRank = o.optInt("away_rank"),
        stage = o.optString("stage"), state = o.optString("state", "post"), statusText = o.optString("status_text"),
        broadcast = o.optString("broadcast"), dateIso = o.optString("date_iso"),
    )
}

/** "Vasco" casa com "Vasco da Gama"; "Atlético-MG" casa com "Atlético Mineiro" pelo começo do nome. */
fun sameTeamName(a: String, b: String): Boolean {
    fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    val x = norm(a)
    val y = norm(b)
    if (x.isEmpty() || y.isEmpty()) return false
    if (x == y || (x.length >= 4 && y.contains(x)) || (y.length >= 4 && x.contains(y))) return true
    val fx = x.substringBefore(" ")
    val fy = y.substringBefore(" ")
    return fx.length >= 5 && fx == fy
}

/** v0.18 — assuntos escolhidos (ordem fixa), usados no resumo diário e no cache dele. */
fun dailyTopicsKey(): String = Store.ALL_TOPICS.filter { it in Store.topics.value }.joinToString("|")
