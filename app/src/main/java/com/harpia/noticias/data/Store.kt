package com.harpia.noticias.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.harpia.noticias.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class TeamInfo(
    val name: String,
    val abbr: String,
    val league: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val apiName: String = name,
)

data class SavedCity(val name: String, val state: String, val lat: Double, val lon: Double)

data class CurrencyOption(val symbol: String, val name: String)

data class PriceAlert(
    val id: String,
    val symbol: String,
    val name: String,
    val targetPrice: Double,
    val isBuyBelow: Boolean,
    val enabled: Boolean = true,
)

data class AlertHistoryItem(
    val id: String,
    val kind: String, // weather | price | match | news
    val title: String,
    val body: String,
    val link: String = "",
    val deepTab: String = "home",
    val expandWeather: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
    val read: Boolean = false,
)

data class CopilotArchiveItem(
    val id: String,
    val message: String,
    val link: String = "",
    val savedAt: Long = System.currentTimeMillis(),
)

/** Preferências locais: servidor, salvos, tópicos, moedas, alertas e times favoritos. */
data class WalletAsset(
    val symbol: String,
    val name: String,
    val quantity: Double,
    val fallbackPriceBrl: Double = 0.0,
)

object Store {
    private lateinit var prefs: SharedPreferences

    val ALL_TOPICS = listOf("Geral", "Brasil", "Economia", "Mercados", "Finanças", "Futebol", "F1", "Esportes", "Mundo", "Tecnologia")
    val DEFAULT_QUOTES = setOf("IBOV", "USD", "BTC", "EUR")
    val DEFAULT_CURRENCIES = listOf("USD", "EUR", "BTC")
    val CURRENCY_PRESETS = listOf(
        CurrencyOption("USD", "Dólar Americano"),
        CurrencyOption("USDT", "Dólar Cripto (USDT · Binance)"),
        CurrencyOption("USDC", "USD Coin (USDC)"),
        CurrencyOption("EUR", "Euro"),
        CurrencyOption("BTC", "Bitcoin"),
        CurrencyOption("ETH", "Ethereum"),
        CurrencyOption("SOL", "Solana"),
        CurrencyOption("BNB", "BNB (Binance)"),
        CurrencyOption("XRP", "XRP (Ripple)"),
        CurrencyOption("ADA", "Cardano (ADA)"),
        CurrencyOption("DOGE", "Dogecoin (DOGE)"),
        CurrencyOption("LINK", "Chainlink (LINK)"),
        CurrencyOption("AVAX", "Avalanche (AVAX)"),
        CurrencyOption("DOT", "Polkadot (DOT)"),
        CurrencyOption("LTC", "Litecoin (LTC)"),
        CurrencyOption("GOLD", "Ouro (Onça · US$)"),
        CurrencyOption("OIL", "Petróleo Brent (US$)"),
        CurrencyOption("SILVER", "Prata (Onça · US$)"),
        CurrencyOption("GBP", "Libra Esterlina"),
        CurrencyOption("ARS", "Peso Argentino"),
        CurrencyOption("JPY", "Iene Japonês"),
        CurrencyOption("CAD", "Dólar Canadense"),
        CurrencyOption("CHF", "Franco Suíço"),
        CurrencyOption("AUD", "Dólar Australiano"),
        CurrencyOption("CNY", "Yuan Chinês"),
        CurrencyOption("MXN", "Peso Mexicano"),
        CurrencyOption("CLP", "Peso Chileno"),
        CurrencyOption("UYU", "Peso Uruguaio"),
        CurrencyOption("PYG", "Guarani Paraguaio"),
        CurrencyOption("TRY", "Lira Turca"),
        CurrencyOption("ZAR", "Rand Sul-Africano"),
        CurrencyOption("INR", "Rúpia Indiana"),
        CurrencyOption("KRW", "Won Sul-Coreano"),
    )
    val DEFAULT_EXCHANGES = listOf("B3", "NASDAQ", "SP500")
    val EXCHANGE_PRESETS = listOf(
        CurrencyOption("B3", "B3 · Ibovespa (Brasil)"),
        CurrencyOption("NASDAQ", "Nasdaq (EUA · Tech)"),
        CurrencyOption("SP500", "S&P 500 (EUA)"),
        CurrencyOption("DOW", "Dow Jones (EUA)"),
        CurrencyOption("EUROSTOXX", "Euro Stoxx 50 (Europa)"),
        CurrencyOption("NIKKEI", "Nikkei 225 (Japão)"),
        CurrencyOption("FTSE", "FTSE 100 (Londres)"),
        CurrencyOption("IFIX", "IFIX · Fundos Imobiliários (B3)"),
        CurrencyOption("BINANCE", "Binance · Cripto 24h"),
        CurrencyOption("COMMODITIES", "Commodities · Ouro, Petróleo & Agro"),
    )

    val TEAM_LEAGUES = listOf("Todos", "Série A", "Série B", "Europa")
    val TEAM_CATALOG = listOf(
        TeamInfo("Flamengo", "FLA", "Série A", 0xFFC52613, 0xFF111111, "Flamengo"),
        TeamInfo("Palmeiras", "PAL", "Série A", 0xFF006437, 0xFFFFFFFF, "Palmeiras"),
        TeamInfo("Botafogo", "BOT", "Série A", 0xFF1A1A1A, 0xFFFFFFFF, "Botafogo"),
        TeamInfo("Corinthians", "COR", "Série A", 0xFF111111, 0xFFFFFFFF, "Corinthians"),
        TeamInfo("São Paulo", "SAO", "Série A", 0xFFC52613, 0xFF111111, "Sao Paulo"),
        TeamInfo("Atlético-MG", "CAM", "Série A", 0xFF1A1A1A, 0xFFFFFFFF, "Atletico Mineiro"),
        TeamInfo("Cruzeiro", "CRU", "Série A", 0xFF003DA5, 0xFFFFFFFF, "Cruzeiro"),
        TeamInfo("Grêmio", "GRE", "Série A", 0xFF0D80BF, 0xFF111111, "Gremio"),
        TeamInfo("Internacional", "INT", "Série A", 0xFFE5050F, 0xFFFFFFFF, "Internacional"),
        TeamInfo("Vasco", "VAS", "Série A", 0xFF111111, 0xFFFFFFFF, "Vasco da Gama"),
        TeamInfo("Fluminense", "FLU", "Série A", 0xFF8A0538, 0xFF00613C, "Fluminense"),
        TeamInfo("Bahia", "BAH", "Série A", 0xFF005CA9, 0xFFE30613, "Bahia"),
        TeamInfo("Fortaleza", "FOR", "Série A", 0xFF004B9B, 0xFFE30613, "Fortaleza"),
        TeamInfo("Santos", "SAN", "Série A", 0xFF222222, 0xFFFFFFFF, "Santos"),
        TeamInfo("Bragantino", "RBB", "Série A", 0xFFD2003C, 0xFFFFFFFF, "Red Bull Bragantino"),
        TeamInfo("Vitória", "VIT", "Série A", 0xFFC52613, 0xFF111111, "Vitoria"),
        TeamInfo("Athletico-PR", "CAP", "Série B", 0xFFC8102E, 0xFF111111, "Athletico Paranaense"),
        TeamInfo("Coritiba", "CFC", "Série B", 0xFF005B36, 0xFFFFFFFF, "Coritiba"),
        TeamInfo("Goiás", "GOI", "Série B", 0xFF006A4E, 0xFFFFFFFF, "Goias"),
        TeamInfo("Ceará", "CEA", "Série B", 0xFF111111, 0xFFFFFFFF, "Ceara"),
        TeamInfo("Sport", "SPT", "Série B", 0xFFC8102E, 0xFF111111, "Sport Recife"),
        TeamInfo("Real Madrid", "RMA", "Europa", 0xFFFEBE10, 0xFF00529F, "Real Madrid"),
        TeamInfo("Barcelona", "BAR", "Europa", 0xFF004D98, 0xFFA50044, "Barcelona"),
        TeamInfo("Manchester City", "MCI", "Europa", 0xFF6CABDD, 0xFF1C2C5B, "Manchester City"),
        TeamInfo("Arsenal", "ARS", "Europa", 0xFFEF0107, 0xFFFFFFFF, "Arsenal"),
        TeamInfo("Liverpool", "LIV", "Europa", 0xFFC8102E, 0xFF00B2A9, "Liverpool"),
        TeamInfo("PSG", "PSG", "Europa", 0xFF004170, 0xFFDA291C, "Paris Saint-Germain")
    )

    val saved = mutableStateListOf<Article>()
    /** v0.17 — quando cada notícia foi salva (link -> epoch ms), para a tela "Salvas". */
    val savedAt = mutableStateOf<Map<String, Long>>(emptyMap())
    val topics = mutableStateOf<Set<String>>(emptySet())
    val notificationsOn = mutableStateOf(true)
    val selectedQuotes = mutableStateOf<Set<String>>(DEFAULT_QUOTES)
    val customQuoteSymbols = mutableStateOf<Set<String>>(emptySet())
    val selectedCurrencies = mutableStateOf<List<String>>(DEFAULT_CURRENCIES)
    val selectedExchanges = mutableStateOf<List<String>>(DEFAULT_EXCHANGES)
    val priceAlerts = mutableStateListOf<PriceAlert>()
    val favoriteTeams = mutableStateOf<Set<String>>(emptySet())
    // v0.21 — Modo Secador e som personalizado de gols
    val jinxTeams = mutableStateOf<Set<String>>(emptySet())
    /** v0.53 — Modo Torcida no Painel da Rodada (times para os quais o usuário está torcendo). */
    val cheerTeams = mutableStateOf<Set<String>>(emptySet())
    val goalSoundMode = mutableStateOf("cheer")
    val preferredVoiceName = mutableStateOf("")
    // v0.24/v0.40 — App Dinâmico por Interesses com ordem numerada das fileiras na Home
    val DEFAULT_INTERESTS_ORDER = listOf("Esportes", "Finanças", "Brasil", "Tecnologia")
    val DEFAULT_INTERESTS = DEFAULT_INTERESTS_ORDER.toSet()
    val userInterests = mutableStateOf<Set<String>>(DEFAULT_INTERESTS)
    val userInterestsOrder = mutableStateOf<List<String>>(DEFAULT_INTERESTS_ORDER)
    val favoriteInterest = mutableStateOf("")
    val lastGpsCity = mutableStateOf("")
    val teamBadges = mutableStateOf<Map<String, String>>(emptyMap())
    val manualCity = mutableStateOf("")
    val savedCities = mutableStateListOf<SavedCity>()
    val dynamicCategories = mutableStateOf<List<String>>(emptyList())
    val isPro = mutableStateOf(false)
    val proEmail = mutableStateOf("")
    val proPlan = mutableStateOf("free")
    val emailDigestOn = mutableStateOf(true)
    val themeMode = mutableStateOf("system")
    val appLang = mutableStateOf("auto")
    val updateChannel = mutableStateOf("stable")
    val ALL_LEAGUES = listOf(
        "bra.1" to "Brasileirão",
        "bra.copa_do_brasil" to "Copa do Brasil",
        "conmebol.libertadores" to "Libertadores",
        "uefa.champions" to "Champions",
        "eng.1" to "Premier League",
        "esp.1" to "La Liga",
    )
    val selectedLeagues = mutableStateOf<Set<String>>(ALL_LEAGUES.map { it.first }.toSet())
    val ttsVoiceGender = mutableStateOf("female")
    val audioSpeed = mutableStateOf(1.0f)
    val alertHistory = mutableStateListOf<AlertHistoryItem>()
    val fontScale = mutableStateOf(0) // -1=A-, 0=Padrão, 1=A+
    val hideRead = mutableStateOf(false)
    val HOME_SHELF_OPTIONS = listOf("Esportes", "Finanças", "Brasil", "Tecnologia", "Mundo", "Futebol", "F1", "Economia", "Mercados")
    val DEFAULT_HOME_SHELVES = listOf("Esportes", "Finanças", "Tecnologia")
    val homeShelves = mutableStateOf<List<String>>(DEFAULT_HOME_SHELVES)
    val proConfig = mutableStateOf(ProConfig())
    val proExpiresAt = mutableStateOf(0L)
    val readLinks = mutableStateOf<Set<String>>(emptySet())
    val continueReading = mutableStateListOf<Article>()
    /** v0.16 — nome que o leitor informa (aparece no Admin e na saudação do áudio). */
    val userName = mutableStateOf("")
    /** v0.42 — Foto de perfil salva apenas localmente no aparelho (nunca sobe para o servidor). */
    val profilePhotoPath = mutableStateOf("")
    val profilePhotoTick = mutableStateOf(0L)
    /** v0.42 — Harpia Copiloto Proativo (Exclusivo VIP). */
    val copilotWindowDays = mutableStateOf(30)
    val copilotVisible = mutableStateOf(true)
    val copilotVoiceAlerts = mutableStateOf(false)
    val copilotDismissedIds = mutableStateOf<Set<String>>(emptySet())
    val copilotArchivedItems = mutableStateListOf<CopilotArchiveItem>()
    /** v0.46 — Notificação automática de resumo de fim do dia (ligada por padrão = true). */
    val eveningSummaryOn = mutableStateOf(true)
    val eveningSummaryHour = mutableStateOf(18)
    /** v0.49 — Preferências do Widget Conversor Rápido (Pro/VIP). */
    val widgetConverterSymbol = mutableStateOf("USD")
    val widgetConverterAmount = mutableStateOf(100)
    /** v0.49 — Perfil de mercado na aba Finanças: traditional | crypto | hybrid (default hybrid). */
    val financeMode = mutableStateOf("hybrid")
    /** v0.50 — Minha Carteira (100% local) com alternância BRL <-> USD e aporte rápido. */
    val walletAssets = mutableStateListOf<WalletAsset>()
    val walletCurrency = mutableStateOf("BRL") // "BRL" | "USD"
    /** v0.50 — Personalização do Estúdio de Widgets (tema, fonte, categoria de notícias). */
    val widgetStyle = mutableStateOf("dark") // "dark" | "glass" | "light"
    val widgetFontSize = mutableStateOf("M") // "S" | "M" | "L"
    val widgetNewsTopic = mutableStateOf("all")
    /** v0.50 — Contador diário local do Copiloto (sincronizado com o Worker). */
    val copilotUsedToday = mutableStateOf(0)

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("harpia_noticias", Context.MODE_PRIVATE)
        saved.clear()
        runCatching {
            val arr = JSONArray(prefs.getString("saved", "[]"))
            for (i in 0 until arr.length()) saved.add(Api.articleFrom(arr.getJSONObject(i)))
        }
        runCatching {
            val jo = JSONObject(prefs.getString("saved_at", "{}"))
            val m = mutableMapOf<String, Long>()
            jo.keys().forEach { k -> m[k] = jo.optLong(k) }
            savedAt.value = m
        }
        userName.value = prefs.getString("user_name", "").orEmpty()
        val avatarFile = java.io.File(context.applicationContext.filesDir, "profile_avatar.jpg")
        profilePhotoPath.value = if (avatarFile.exists() && avatarFile.length() > 0L) avatarFile.absolutePath else ""
        profilePhotoTick.value = if (avatarFile.exists()) avatarFile.lastModified() else 0L
        val savedWin = prefs.getInt("copilot_window_days", 30)
        copilotWindowDays.value = if (savedWin in listOf(7, 15, 30, 90)) savedWin else 30
        copilotVisible.value = prefs.getBoolean("copilot_visible", true)
        copilotVoiceAlerts.value = prefs.getBoolean("copilot_voice_alerts", false)
        eveningSummaryOn.value = prefs.getBoolean("evening_summary_on", true)
        val savedEvHour = prefs.getInt("evening_summary_hour", 18)
        eveningSummaryHour.value = if (savedEvHour in listOf(18, 19, 20, 21)) savedEvHour else 18
        widgetConverterSymbol.value = prefs.getString("widget_conv_sym", "USD").orEmpty().ifBlank { "USD" }
        widgetConverterAmount.value = prefs.getInt("widget_conv_amt", 100).coerceAtLeast(1)
        val savedFinMode = prefs.getString("finance_mode", "hybrid").orEmpty()
        financeMode.value = if (savedFinMode in listOf("traditional", "crypto", "hybrid")) savedFinMode else "hybrid"
        walletCurrency.value = if (prefs.getString("wallet_currency", "BRL") == "USD") "USD" else "BRL"
        widgetStyle.value = prefs.getString("widget_style", "dark").orEmpty().takeIf { it in listOf("dark", "glass", "light") } ?: "dark"
        widgetFontSize.value = prefs.getString("widget_font_size", "M").orEmpty().takeIf { it in listOf("S", "M", "L") } ?: "M"
        widgetNewsTopic.value = prefs.getString("widget_news_topic", "all").orEmpty().ifBlank { "all" }
        val todayTag = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        copilotUsedToday.value = if (prefs.getString("copilot_day_tag", "") == todayTag) prefs.getInt("copilot_used_today", 0) else 0
        walletAssets.clear()
        runCatching {
            val wArr = JSONArray(prefs.getString("wallet_assets", "[]"))
            for (i in 0 until wArr.length()) {
                val o = wArr.getJSONObject(i)
                val sym = o.optString("symbol").trim().uppercase()
                val qty = o.optDouble("quantity", 0.0)
                if (sym.isNotBlank() && qty > 0.0) {
                    walletAssets.add(WalletAsset(sym, o.optString("name", sym), qty, o.optDouble("fallback_brl", 0.0)))
                }
            }
        }
        copilotDismissedIds.value = prefs.getStringSet("copilot_dismissed", emptySet())?.toSet().orEmpty()
        copilotArchivedItems.clear()
        runCatching {
            val arr = JSONArray(prefs.getString("copilot_archived", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                copilotArchivedItems.add(
                    CopilotArchiveItem(
                        id = o.optString("id"),
                        message = o.optString("message"),
                        link = o.optString("link"),
                        savedAt = o.optLong("saved_at", 0L),
                    )
                )
            }
        }
        topics.value = prefs.getStringSet("topics", null)?.toSet() ?: ALL_TOPICS.toSet()
        notificationsOn.value = prefs.getBoolean("notifications_on", true)
        selectedQuotes.value = prefs.getStringSet("selected_quotes", null)?.toSet() ?: DEFAULT_QUOTES
        customQuoteSymbols.value = prefs.getStringSet("custom_quotes", null)?.toSet() ?: emptySet()
        val curStr = prefs.getString("selected_currencies", null)
        selectedCurrencies.value = if (!curStr.isNullOrBlank()) curStr.split(",").filter { it.isNotBlank() }.ifEmpty { DEFAULT_CURRENCIES } else DEFAULT_CURRENCIES
        val exStr = prefs.getString("selected_exchanges", null)
        selectedExchanges.value = if (!exStr.isNullOrBlank()) exStr.split(",").filter { it.isNotBlank() }.ifEmpty { DEFAULT_EXCHANGES } else DEFAULT_EXCHANGES

        priceAlerts.clear()
        runCatching {
            val arr = JSONArray(prefs.getString("price_alerts", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                priceAlerts.add(
                    PriceAlert(
                        id = o.optString("id"),
                        symbol = o.optString("symbol"),
                        name = o.optString("name"),
                        targetPrice = o.optDouble("target"),
                        isBuyBelow = o.optBoolean("buy_below", true),
                        enabled = o.optBoolean("enabled", true),
                    )
                )
            }
        }

        val multiTeams = prefs.getStringSet("favorite_teams", null)?.toSet()
        if (multiTeams != null) {
            favoriteTeams.value = multiTeams
        } else {
            val oldSingle = prefs.getString("favorite_team", "").orEmpty().trim()
            favoriteTeams.value = if (oldSingle.isNotBlank()) setOf(oldSingle) else emptySet()
        }

        runCatching {
            val bj = JSONObject(prefs.getString("team_badges", "{}"))
            val map = mutableMapOf<String, String>()
            bj.keys().forEach { k -> map[k] = bj.optString(k) }
            teamBadges.value = map
        }

        manualCity.value = prefs.getString("manual_city", "").orEmpty()
        savedCities.clear()
        runCatching {
            val arr = JSONArray(prefs.getString("saved_cities", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                savedCities.add(SavedCity(o.optString("name"), o.optString("state"), o.optDouble("lat"), o.optDouble("lon")))
            }
        }
        isPro.value = prefs.getBoolean("pro_active", false) && prefs.getString("pro_token", "").orEmpty().isNotBlank()
        proEmail.value = prefs.getString("pro_email", "").orEmpty()
        proPlan.value = if (isPro.value) prefs.getString("pro_plan", "pro").orEmpty().ifBlank { "pro" } else "free"
        emailDigestOn.value = prefs.getBoolean("email_digest_on", true)
        themeMode.value = prefs.getString("theme_mode", "system").orEmpty().ifBlank { "system" }
        appLang.value = prefs.getString("app_lang", "auto").orEmpty().ifBlank { "auto" }
        jinxTeams.value = prefs.getStringSet("jinx_teams", emptySet())?.toSet().orEmpty()
        cheerTeams.value = prefs.getStringSet("cheer_teams", emptySet())?.toSet().orEmpty()
        goalSoundMode.value = prefs.getString("goal_sound_mode", "cheer").orEmpty().ifBlank { "cheer" }
        preferredVoiceName.value = prefs.getString("tts_voice_name", "").orEmpty()
        val savedOrderStr = prefs.getString("user_interests_order", null)
        val savedInt = prefs.getStringSet("user_interests", null)
        val parsedOrder = savedOrderStr?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }?.distinct().orEmpty()
        if (parsedOrder.isNotEmpty()) {
            userInterestsOrder.value = parsedOrder
            userInterests.value = parsedOrder.toSet()
        } else if (savedInt != null && savedInt.isNotEmpty()) {
            val s = savedInt.toSet()
            val ordered = DEFAULT_INTERESTS_ORDER.filter { it in s } + s.filter { it !in DEFAULT_INTERESTS_ORDER }
            userInterestsOrder.value = ordered
            userInterests.value = s
        } else {
            userInterestsOrder.value = DEFAULT_INTERESTS_ORDER
            userInterests.value = DEFAULT_INTERESTS
        }
        favoriteInterest.value = prefs.getString("favorite_interest", "").orEmpty()
        lastGpsCity.value = prefs.getString("last_gps_city", "").orEmpty()
        updateChannel.value = prefs.getString("update_channel", "stable").orEmpty().ifBlank { "stable" }
        selectedLeagues.value = prefs.getStringSet("selected_leagues", null)?.toSet()?.takeIf { it.isNotEmpty() } ?: ALL_LEAGUES.map { it.first }.toSet()
        ttsVoiceGender.value = prefs.getString("tts_voice_gender", "female").orEmpty().ifBlank { "female" }
        audioSpeed.value = prefs.getFloat("audio_speed", 1.0f).coerceIn(0.75f, 2.0f)
        alertHistory.clear()
        runCatching {
            val arr = JSONArray(prefs.getString("alert_history", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                alertHistory.add(
                    AlertHistoryItem(
                        id = o.optString("id"),
                        kind = o.optString("kind", "news"),
                        title = o.optString("title"),
                        body = o.optString("body"),
                        link = o.optString("link"),
                        deepTab = o.optString("deep_tab", "home"),
                        expandWeather = o.optBoolean("expand_weather", false),
                        timestamp = o.optLong("ts", 0L),
                        read = o.optBoolean("read", false),
                    )
                )
            }
        }
        fontScale.value = prefs.getInt("font_scale", 0)
        hideRead.value = prefs.getBoolean("hide_read", false)
        val hs = prefs.getString("home_shelves", null)
        homeShelves.value = if (!hs.isNullOrBlank()) hs.split(",").filter { it.isNotBlank() } else DEFAULT_HOME_SHELVES
        proExpiresAt.value = prefs.getLong("pro_expires_at", 0L)
        readLinks.value = prefs.getStringSet("read_links", null)?.toSet() ?: emptySet()
        continueReading.clear()
        runCatching {
            val arr = JSONArray(prefs.getString("continue_reading", "[]"))
            for (i in 0 until arr.length()) continueReading.add(Api.articleFrom(arr.getJSONObject(i)))
        }
    }

    fun workerUrl(): String {
        val custom = prefs.getString("worker_url", "")?.trim().orEmpty()
        if (custom.contains("salazarsouzaguilherme.workers.dev", ignoreCase = true) ||
            custom.contains("SEU-SUBDOMINIO", ignoreCase = true)
        ) {
            prefs.edit().remove("worker_url").apply()
            return BuildConfig.WORKER_URL
        }
        return custom.ifBlank { BuildConfig.WORKER_URL }
    }

    fun customWorkerUrl(): String = prefs.getString("worker_url", "").orEmpty()

    fun setWorkerUrl(url: String) {
        prefs.edit().putString("worker_url", url.trim()).apply()
    }

    fun bootstrapUrl(): String = prefs.getString("bootstrap_url", "")?.trim().orEmpty()

    fun setBootstrapUrl(url: String) {
        prefs.edit().putString("bootstrap_url", url.trim()).apply()
    }

    // ---------------------------------------------------------------- Harpia Pro e leitura

    fun deviceId(): String {
        val cur = prefs.getString("device_id", null)
        if (!cur.isNullOrBlank()) return cur
        val created = UUID.randomUUID().toString()
        prefs.edit().putString("device_id", created).apply()
        return created
    }

    fun proToken(): String = prefs.getString("pro_token", "").orEmpty()

    fun isVip(): Boolean = isPro.value && proPlan.value.equals("vip", ignoreCase = true)

    fun planBadgeLabel(): String = when {
        !isPro.value -> "Gratuito"
        proPlan.value.equals("vip", ignoreCase = true) -> "VIP ★"
        else -> "Pro ★"
    }

    /** v0.42 — Salva a foto de perfil reduzida (máx 512px) somente no armazenamento interno do celular. */
    /** v0.51 — Carrega foto da galeria corrigindo rotação EXIF (evita foto deitada em câmeras Android). */
    fun loadOrientedProfileBitmap(context: Context, uri: android.net.Uri, maxDim: Int = 1024): android.graphics.Bitmap? = runCatching {
        val appCtx = context.applicationContext
        val orient = if (android.os.Build.VERSION.SDK_INT >= 24) {
            appCtx.contentResolver.openInputStream(uri)?.use { stream ->
                android.media.ExifInterface(stream).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: android.media.ExifInterface.ORIENTATION_NORMAL
        } else {
            android.media.ExifInterface.ORIENTATION_NORMAL
        }
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appCtx.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim * 2) {
                sample *= 2
            }
        }
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = appCtx.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, opts)
        } ?: return@runCatching null

        val deg = when (orient) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val oriented = if (deg != 0f) {
            val m = android.graphics.Matrix().apply { postRotate(deg) }
            val r = android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            if (r !== raw && !raw.isRecycled) raw.recycle()
            r
        } else {
            raw
        }
        val w = oriented.width
        val h = oriented.height
        if (w > maxDim || h > maxDim) {
            val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
            val nw = (w * ratio).toInt().coerceAtLeast(1)
            val nh = (h * ratio).toInt().coerceAtLeast(1)
            val sc = android.graphics.Bitmap.createScaledBitmap(oriented, nw, nh, true)
            if (sc !== oriented && !oriented.isRecycled) oriented.recycle()
            sc
        } else {
            oriented
        }
    }.getOrNull()

    /** v0.51 — Salva foto de perfil após edição (rotação, zoom e enquadramento) localmente. */
    fun saveEditedProfilePhoto(
        context: Context,
        src: android.graphics.Bitmap,
        rotationDeg: Int = 0,
        zoom: Float = 1f,
        offsetXNorm: Float = 0f,
        offsetYNorm: Float = 0f,
        cropToSquare: Boolean = true,
    ): Boolean = runCatching {
        val appCtx = context.applicationContext
        val rot = ((rotationDeg % 360) + 360) % 360
        val rotated = if (rot != 0) {
            val m = android.graphics.Matrix().apply { postRotate(rot.toFloat()) }
            android.graphics.Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        } else {
            src
        }
        val outSize = 512
        val result = if (cropToSquare) {
            val outBmp = android.graphics.Bitmap.createBitmap(outSize, outSize, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(outBmp)
            canvas.drawColor(android.graphics.Color.BLACK)
            val baseScale = maxOf(outSize.toFloat() / rotated.width.toFloat(), outSize.toFloat() / rotated.height.toFloat())
            val finalScale = baseScale * zoom.coerceIn(1f, 3.5f)
            val drawW = rotated.width * finalScale
            val drawH = rotated.height * finalScale
            val maxDx = ((drawW - outSize) / 2f).coerceAtLeast(0f)
            val maxDy = ((drawH - outSize) / 2f).coerceAtLeast(0f)
            val dx = (outSize - drawW) / 2f + (offsetXNorm.coerceIn(-1f, 1f) * maxDx)
            val dy = (outSize - drawH) / 2f + (offsetYNorm.coerceIn(-1f, 1f) * maxDy)
            val mat = android.graphics.Matrix().apply {
                postScale(finalScale, finalScale)
                postTranslate(dx, dy)
            }
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(rotated, mat, paint)
            outBmp
        } else {
            val ratio = outSize.toFloat() / maxOf(rotated.width, rotated.height).toFloat()
            val nw = (rotated.width * ratio).toInt().coerceAtLeast(1)
            val nh = (rotated.height * ratio).toInt().coerceAtLeast(1)
            android.graphics.Bitmap.createScaledBitmap(rotated, nw, nh, true)
        }
        val dest = java.io.File(appCtx.filesDir, "profile_avatar.jpg")
        try {
            dest.outputStream().use { out ->
                result.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, out)
            }
        } finally {
            if (result !== rotated && result !== src && !result.isRecycled) result.recycle()
            if (rotated !== src && !rotated.isRecycled) rotated.recycle()
        }
        val absPath = dest.absolutePath
        val ts = System.currentTimeMillis()
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            profilePhotoPath.value = absPath
            profilePhotoTick.value = ts
        }
        true
    }.getOrDefault(false)

    fun saveProfilePhoto(context: Context, uri: android.net.Uri): Boolean = runCatching {
        val bmp = loadOrientedProfileBitmap(context, uri, 512) ?: return@runCatching false
        try {
            saveEditedProfilePhoto(context, bmp, 0, 1f, 0f, 0f, false)
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }.getOrDefault(false)

    @Suppress("unused")
    private fun saveProfilePhotoLegacy(context: Context, uri: android.net.Uri): Boolean = runCatching {
        val appCtx = context.applicationContext
        val maxDim = 512
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appCtx.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim * 2) {
                sample *= 2
            }
        }
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = appCtx.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, opts)
        } ?: return@runCatching false
        var scaled: android.graphics.Bitmap? = null
        val dest = java.io.File(appCtx.filesDir, "profile_avatar.jpg")
        try {
            val w = raw.width
            val h = raw.height
            scaled = if (w > maxDim || h > maxDim) {
                val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
                val nw = (w * ratio).toInt().coerceAtLeast(1)
                val nh = (h * ratio).toInt().coerceAtLeast(1)
                android.graphics.Bitmap.createScaledBitmap(raw, nw, nh, true)
            } else {
                raw
            }
            dest.outputStream().use { out ->
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, out)
            }
        } finally {
            if (scaled != null && scaled !== raw && !scaled.isRecycled) scaled.recycle()
            if (!raw.isRecycled) raw.recycle()
        }
        val absPath = dest.absolutePath
        val ts = System.currentTimeMillis()
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            profilePhotoPath.value = absPath
            profilePhotoTick.value = ts
        }
        true
    }.getOrDefault(false)

    fun clearProfilePhoto(context: Context) {
        runCatching { java.io.File(context.applicationContext.filesDir, "profile_avatar.jpg").delete() }
        profilePhotoPath.value = ""
        profilePhotoTick.value = System.currentTimeMillis()
    }

    fun setCopilotWindowDays(days: Int) {
        val norm = if (days in listOf(7, 15, 30, 90)) days else 30
        copilotWindowDays.value = norm
        prefs.edit().putInt("copilot_window_days", norm).apply()
    }

    fun setCopilotVisible(on: Boolean) {
        copilotVisible.value = on
        prefs.edit().putBoolean("copilot_visible", on).apply()
    }

    fun setCopilotVoiceAlerts(on: Boolean) {
        copilotVoiceAlerts.value = on
        prefs.edit().putBoolean("copilot_voice_alerts", on).apply()
    }

    private fun persistCopilotArchived() {
        val arr = JSONArray()
        copilotArchivedItems.take(40).forEach { it ->
            arr.put(JSONObject().put("id", it.id).put("message", it.message).put("link", it.link).put("saved_at", it.savedAt))
        }
        prefs.edit().putString("copilot_archived", arr.toString()).apply()
    }

    fun dismissCopilotInsight(id: String) {
        if (id.isBlank()) return
        val next = (copilotDismissedIds.value + id).toList().takeLast(80).toSet()
        copilotDismissedIds.value = next
        prefs.edit().putStringSet("copilot_dismissed", next).apply()
    }

    fun archiveCopilotInsight(id: String, message: String, link: String = "") {
        if (id.isBlank()) return
        dismissCopilotInsight(id)
        copilotArchivedItems.removeAll { it.id == id }
        copilotArchivedItems.add(0, CopilotArchiveItem(id = id, message = message, link = link))
        while (copilotArchivedItems.size > 40) copilotArchivedItems.removeAt(copilotArchivedItems.lastIndex)
        persistCopilotArchived()
    }

    fun restoreArchivedCopilot(id: String) {
        copilotArchivedItems.removeAll { it.id == id }
        persistCopilotArchived()
        val next = copilotDismissedIds.value - id
        copilotDismissedIds.value = next
        prefs.edit().putStringSet("copilot_dismissed", next).apply()
    }

    fun removeArchivedCopilot(id: String) {
        copilotArchivedItems.removeAll { it.id == id }
        persistCopilotArchived()
    }

    fun clearArchivedCopilot() {
        copilotArchivedItems.clear()
        prefs.edit().remove("copilot_archived").apply()
    }

    fun setEveningSummaryOn(on: Boolean) {
        eveningSummaryOn.value = on
        prefs.edit().putBoolean("evening_summary_on", on).apply()
    }

    fun setEveningSummaryHour(hour: Int) {
        val norm = if (hour in listOf(18, 19, 20, 21)) hour else 18
        eveningSummaryHour.value = norm
        prefs.edit().putInt("evening_summary_hour", norm).apply()
    }

    fun setWidgetConverter(symbol: String, amount: Int) {
        val s = symbol.trim().uppercase().ifBlank { "USD" }
        val a = amount.coerceAtLeast(1)
        widgetConverterSymbol.value = s
        widgetConverterAmount.value = a
        prefs.edit().putString("widget_conv_sym", s).putInt("widget_conv_amt", a).apply()
    }

    fun setFinanceMode(mode: String) {
        val norm = if (mode in listOf("traditional", "crypto", "hybrid")) mode else "hybrid"
        financeMode.value = norm
        prefs.edit().putString("finance_mode", norm).apply()
    }

    fun setWalletCurrency(cur: String) {
        val norm = if (cur.equals("USD", ignoreCase = true)) "USD" else "BRL"
        walletCurrency.value = norm
        prefs.edit().putString("wallet_currency", norm).apply()
    }

    private fun persistWallet() {
        val arr = JSONArray()
        walletAssets.forEach { w ->
            arr.put(
                JSONObject()
                    .put("symbol", w.symbol)
                    .put("name", w.name)
                    .put("quantity", w.quantity)
                    .put("fallback_brl", w.fallbackPriceBrl)
            )
        }
        prefs.edit().putString("wallet_assets", arr.toString()).apply()
    }

    fun addOrTopUpWalletAsset(symbol: String, name: String, deltaQty: Double, fallbackPriceBrl: Double = 0.0) {
        val sym = symbol.trim().uppercase()
        if (sym.isBlank() || deltaQty == 0.0) return
        val idx = walletAssets.indexOfFirst { it.symbol.equals(sym, ignoreCase = true) }
        if (idx >= 0) {
            val cur = walletAssets[idx]
            val nextQty = (cur.quantity + deltaQty).coerceAtLeast(0.0)
            if (nextQty <= 0.0000001) {
                walletAssets.removeAt(idx)
            } else {
                walletAssets[idx] = cur.copy(
                    quantity = nextQty,
                    fallbackPriceBrl = if (fallbackPriceBrl > 0.0) fallbackPriceBrl else cur.fallbackPriceBrl,
                )
            }
        } else if (deltaQty > 0.0) {
            walletAssets.add(WalletAsset(sym, name.ifBlank { sym }, deltaQty, fallbackPriceBrl))
        }
        persistWallet()
    }

    fun removeWalletAsset(symbol: String) {
        val idx = walletAssets.indexOfFirst { it.symbol.equals(symbol, ignoreCase = true) }
        if (idx >= 0) {
            walletAssets.removeAt(idx)
            persistWallet()
        }
    }

    fun setWidgetStyle(style: String) {
        val norm = if (style in listOf("dark", "glass", "light")) style else "dark"
        widgetStyle.value = norm
        prefs.edit().putString("widget_style", norm).apply()
    }

    fun setWidgetFontSize(size: String) {
        val norm = if (size in listOf("S", "M", "L")) size else "M"
        widgetFontSize.value = norm
        prefs.edit().putString("widget_font_size", norm).apply()
    }

    fun setWidgetNewsTopic(topic: String) {
        val norm = topic.trim().lowercase().ifBlank { "all" }
        widgetNewsTopic.value = norm
        prefs.edit().putString("widget_news_topic", norm).apply()
    }

    fun copilotDailyLimit(): Int {
        val cfg = proConfig.value
        return when {
            isVip() -> cfg.vipCopilotDaily
            isPro.value -> cfg.proCopilotDaily
            else -> cfg.freeCopilotDaily
        }
    }

    fun syncCopilotQuota(used: Int) {
        val todayTag = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        copilotUsedToday.value = used.coerceAtLeast(0)
        if (::prefs.isInitialized) {
            prefs.edit().putString("copilot_day_tag", todayTag).putInt("copilot_used_today", copilotUsedToday.value).apply()
        }
    }

    /** v0.46 — Acumula cliques em recursos localmente (enviado em lote 1x por sessão no pingDevice). */
    fun trackFeatureClick(feature: String) {
        if (!::prefs.isInitialized || feature.isBlank()) return
        runCatching {
            val jo = JSONObject(prefs.getString("pending_feature_clicks", "{}") ?: "{}")
            jo.put(feature, jo.optInt(feature, 0) + 1)
            prefs.edit().putString("pending_feature_clicks", jo.toString()).apply()
        }
    }

    fun peekPendingClicks(): JSONObject {
        if (!::prefs.isInitialized) return JSONObject()
        return runCatching { JSONObject(prefs.getString("pending_feature_clicks", "{}") ?: "{}") }.getOrDefault(JSONObject())
    }

    fun clearPendingClicks() {
        if (!::prefs.isInitialized) return
        prefs.edit().remove("pending_feature_clicks").apply()
    }

    fun saveProSession(token: String, email: String, expiresAt: Long, plan: String = "pro") {
        isPro.value = true
        proEmail.value = email
        proPlan.value = plan.ifBlank { "pro" }
        proExpiresAt.value = expiresAt
        prefs.edit()
            .putString("pro_token", token)
            .putString("pro_email", email)
            .putString("pro_plan", proPlan.value)
            .putLong("pro_expires_at", expiresAt)
            .putBoolean("pro_active", true)
            .apply()
    }

    fun clearProSession() {
        isPro.value = false
        proEmail.value = ""
        proPlan.value = "free"
        proExpiresAt.value = 0L
        prefs.edit()
            .remove("pro_token")
            .remove("pro_email")
            .remove("pro_plan")
            .remove("pro_expires_at")
            .putBoolean("pro_active", false)
            .apply()
    }

    fun setThemeMode(mode: String) {
        themeMode.value = mode
        prefs.edit().putString("theme_mode", mode).apply()
    }

    fun setAppLang(lang: String) {
        val norm = if (lang in listOf("pt", "en", "es", "ja")) lang else "auto"
        appLang.value = norm
        prefs.edit().putString("app_lang", norm).apply()
    }

    fun setUpdateChannel(ch: String) {
        val norm = if (ch == "alpha" || ch == "beta") ch else "stable"
        updateChannel.value = norm
        prefs.edit().putString("update_channel", norm).apply()
    }

    fun toggleLeague(slug: String) {
        val cur = selectedLeagues.value.toMutableSet()
        if (slug in cur && cur.size > 1) cur.remove(slug) else cur.add(slug)
        selectedLeagues.value = cur
        prefs.edit().putStringSet("selected_leagues", cur).apply()
    }

    fun setTtsVoiceGender(gender: String) {
        val norm = if (gender == "male") "male" else "female"
        ttsVoiceGender.value = norm
        prefs.edit().putString("tts_voice_gender", norm).apply()
    }

    fun setAudioSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 2.0f)
        audioSpeed.value = clamped
        prefs.edit().putFloat("audio_speed", clamped).apply()
    }

    /** v0.38 — Redefine todas as preferências, sessões locais e caches para testar/voltar ao zero. */
    fun resetAll(context: Context) {
        val appCtx = context.applicationContext
        if (::prefs.isInitialized) {
            prefs.edit().clear().commit()
        } else {
            appCtx.getSharedPreferences("harpia_noticias", Context.MODE_PRIVATE).edit().clear().commit()
        }
        listOf("onboarding", "daily_audio", "live_follow", "bolao", "vip_invite", "score_widget", "morning_summary", "harpia_review").forEach { name ->
            runCatching { appCtx.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
        }
        runCatching { java.io.File(appCtx.cacheDir, "narration").deleteRecursively() }
        runCatching { java.io.File(appCtx.filesDir, "profile_avatar.jpg").delete() }
        profilePhotoPath.value = ""
        profilePhotoTick.value = 0L
        copilotWindowDays.value = 30
        copilotVisible.value = true
        copilotVoiceAlerts.value = false
        copilotDismissedIds.value = emptySet()
        copilotArchivedItems.clear()
        eveningSummaryOn.value = true
        eveningSummaryHour.value = 18
        widgetConverterSymbol.value = "USD"
        widgetConverterAmount.value = 100
        financeMode.value = "hybrid"
        AppUpdater.cleanupOldApks(appCtx)

        saved.clear()
        savedAt.value = emptyMap()
        topics.value = ALL_TOPICS.toSet()
        notificationsOn.value = true
        selectedQuotes.value = DEFAULT_QUOTES
        customQuoteSymbols.value = emptySet()
        selectedCurrencies.value = DEFAULT_CURRENCIES
        selectedExchanges.value = DEFAULT_EXCHANGES
        priceAlerts.clear()
        favoriteTeams.value = emptySet()
        jinxTeams.value = emptySet()
        cheerTeams.value = emptySet()
        goalSoundMode.value = "cheer"
        preferredVoiceName.value = ""
        userInterests.value = DEFAULT_INTERESTS
        userInterestsOrder.value = DEFAULT_INTERESTS_ORDER
        favoriteInterest.value = ""
        lastGpsCity.value = ""
        teamBadges.value = emptyMap()
        manualCity.value = ""
        savedCities.clear()
        isPro.value = false
        proEmail.value = ""
        proPlan.value = "free"
        emailDigestOn.value = true
        themeMode.value = "system"
        appLang.value = "auto"
        updateChannel.value = "stable"
        selectedLeagues.value = ALL_LEAGUES.map { it.first }.toSet()
        ttsVoiceGender.value = "female"
        audioSpeed.value = 1.0f
        alertHistory.clear()
        fontScale.value = 0
        hideRead.value = false
        homeShelves.value = DEFAULT_HOME_SHELVES
        proExpiresAt.value = 0L
        readLinks.value = emptySet()
        continueReading.clear()
        userName.value = ""
    }

    private fun saveAlertHistory() {
        val arr = JSONArray()
        alertHistory.take(40).forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("kind", a.kind)
                    .put("title", a.title)
                    .put("body", a.body)
                    .put("link", a.link)
                    .put("deep_tab", a.deepTab)
                    .put("expand_weather", a.expandWeather)
                    .put("ts", a.timestamp)
                    .put("read", a.read)
            )
        }
        prefs.edit().putString("alert_history", arr.toString()).commit()
    }

    fun addAlertHistory(kind: String, title: String, body: String, link: String = "", deepTab: String = "home", expandWeather: Boolean = false) {
        val id = "${kind}_${title.hashCode()}_${System.currentTimeMillis() / 60_000}"
        if (alertHistory.any { it.id == id }) return
        alertHistory.add(0, AlertHistoryItem(id, kind, title, body, link, deepTab, expandWeather, System.currentTimeMillis(), false))
        while (alertHistory.size > 40) alertHistory.removeAt(alertHistory.lastIndex)
        saveAlertHistory()
    }

    fun markAllAlertsRead() {
        var changed = false
        for (i in alertHistory.indices) {
            if (!alertHistory[i].read) {
                alertHistory[i] = alertHistory[i].copy(read = true)
                changed = true
            }
        }
        if (changed) saveAlertHistory()
    }

    fun clearAlertHistory() {
        alertHistory.clear()
        saveAlertHistory()
    }

    fun unreadAlertsCount(): Int = alertHistory.count { !it.read }

    fun setFontScale(scale: Int) {
        val clamped = scale.coerceIn(-1, 1)
        fontScale.value = clamped
        prefs.edit().putInt("font_scale", clamped).apply()
    }

    fun toggleHomeShelf(name: String) {
        val cur = homeShelves.value.toMutableList()
        if (name in cur) cur.remove(name) else cur.add(name)
        homeShelves.value = cur
        prefs.edit().putString("home_shelves", cur.joinToString(",")).apply()
    }

    fun hasNotifiedMatch(matchKey: String): Boolean {
        val set = prefs.getStringSet("notified_matches", emptySet()) ?: emptySet()
        return matchKey in set
    }

    fun markMatchNotified(matchKey: String) {
        val set = (prefs.getStringSet("notified_matches", emptySet()) ?: emptySet()).toMutableSet()
        set.add(matchKey)
        val trimmed = if (set.size > 60) set.toList().takeLast(60).toSet() else set
        prefs.edit().putStringSet("notified_matches", trimmed).apply()
    }

    fun setHideRead(hide: Boolean) {
        hideRead.value = hide
        prefs.edit().putBoolean("hide_read", hide).apply()
    }

    fun setEmailDigestOn(on: Boolean) {
        emailDigestOn.value = on
        prefs.edit().putBoolean("email_digest_on", on).apply()
    }

    fun isRead(link: String): Boolean = link in readLinks.value

    fun markArticleOpened(a: Article) {
        if (a.link.isBlank()) return
        val newRead = readLinks.value.toMutableSet().apply { add(a.link) }
        val trimmedRead = if (newRead.size > 400) newRead.toList().takeLast(400).toSet() else newRead
        readLinks.value = trimmedRead
        continueReading.removeAll { it.link == a.link }
        continueReading.add(0, a)
        while (continueReading.size > 10) continueReading.removeAt(continueReading.lastIndex)
        val arr = JSONArray()
        continueReading.forEach { arr.put(Api.articleToJson(it)) }
        prefs.edit()
            .putStringSet("read_links", trimmedRead)
            .putString("continue_reading", arr.toString())
            .apply()
    }

    fun clearContinueReading() {
        continueReading.clear()
        prefs.edit().putString("continue_reading", "[]").apply()
    }

    // ---------------------------------------------------------------- salvos

    fun isSaved(a: Article) = saved.any { it.link == a.link }

    fun saveOfflineBody(link: String, body: ArticleBody) {
        if (link.isBlank() || body.paragraphs.isEmpty()) return
        val jo = runCatching { JSONObject(prefs.getString("offline_bodies", "{}")) }.getOrDefault(JSONObject())
        val pa = JSONArray().apply { body.paragraphs.forEach { put(it) } }
        jo.put(
            link,
            JSONObject()
                .put("title", body.title)
                .put("image", body.image)
                .put("author", body.author)
                .put("paywall", body.paywall)
                .put("paragraphs", pa)
        )
        while (jo.length() > 60) {
            val firstKey = jo.keys().next()
            jo.remove(firstKey)
        }
        prefs.edit().putString("offline_bodies", jo.toString()).apply()
    }

    fun offlineBody(link: String): ArticleBody? {
        if (link.isBlank()) return null
        val jo = runCatching { JSONObject(prefs.getString("offline_bodies", "{}")) }.getOrNull() ?: return null
        val o = jo.optJSONObject(link) ?: return null
        val pa = o.optJSONArray("paragraphs") ?: JSONArray()
        return ArticleBody(
            title = o.optString("title"),
            image = o.optString("image"),
            author = o.optString("author"),
            paragraphs = (0 until pa.length()).mapNotNull { i -> pa.optString(i).takeIf { it.isNotBlank() } },
            paywall = o.optBoolean("paywall", false),
        )
    }

    fun hasOfflineBody(link: String): Boolean = offlineBody(link) != null

    fun toggleSaved(a: Article) {
        val idx = saved.indexOfFirst { it.link == a.link }
        if (idx >= 0) {
            saved.removeAt(idx)
            savedAt.value = savedAt.value - a.link
        } else {
            saved.add(0, a)
            savedAt.value = savedAt.value + (a.link to System.currentTimeMillis())
            // v0.19 — ao salvar uma notícia, garante que ela entre como pendente ("Para ler")
            if (a.link in readLinks.value) setRead(a.link, false)
        }
        persistSaved()
    }

    private fun persistSaved() {
        val arr = JSONArray()
        saved.take(200).forEach { arr.put(Api.articleToJson(it)) }
        val keep = saved.take(200).map { it.link }.toSet()
        val at = JSONObject()
        savedAt.value.filterKeys { it in keep }.forEach { (k, v) -> at.put(k, v) }
        prefs.edit().putString("saved", arr.toString()).putString("saved_at", at.toString()).apply()
    }

    /** Remove dos salvos e devolve a posição (para o "Desfazer"). -1 se não estava salva. */
    fun removeSaved(a: Article): Int {
        val idx = saved.indexOfFirst { it.link == a.link }
        if (idx < 0) return -1
        saved.removeAt(idx)
        persistSaved()
        return idx
    }

    /** Desfazer: devolve a notícia para a mesma posição, mantendo a data em que foi salva. */
    fun restoreSaved(a: Article, index: Int) {
        if (isSaved(a)) return
        saved.add(index.coerceIn(0, saved.size), a)
        if (a.link !in savedAt.value) savedAt.value = savedAt.value + (a.link to System.currentTimeMillis())
        persistSaved()
    }

    /** Marca/desmarca como lida sem abrir a notícia. */
    fun setRead(link: String, read: Boolean) {
        if (link.isBlank()) return
        val cur = readLinks.value
        val next = if (read) {
            val s = cur.toMutableSet().apply { add(link) }
            if (s.size > 400) s.toList().takeLast(400).toSet() else s
        } else cur - link
        readLinks.value = next
        prefs.edit().putStringSet("read_links", next).apply()
    }

    /** Remove de uma vez todas as salvas já lidas. Devolve quantas saíram. */
    fun clearSavedRead(): List<Article> {
        val gone = saved.filter { isRead(it.link) }
        if (gone.isEmpty()) return gone
        saved.removeAll { isRead(it.link) }
        persistSaved()
        return gone
    }

    /** Apaga todas as salvas e os textos offline (usado em "Excluir dados da conta"). */
    fun clearAllSaved() {
        saved.clear()
        savedAt.value = emptyMap()
        prefs.edit().putString("saved", "[]").putString("saved_at", "{}").putString("offline_bodies", "{}").apply()
    }

    /** Links que têm texto guardado para leitura offline (lê o JSON uma vez só). */
    fun offlineLinks(): Set<String> =
        runCatching { JSONObject(prefs.getString("offline_bodies", "{}")).keys().asSequence().toSet() }.getOrDefault(emptySet())

    // ---------------------------------------------------------------- finanças e alertas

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

    fun toggleCurrency(symbol: String) {
        val sym = symbol.trim().uppercase()
        if (sym.isBlank()) return
        val cur = selectedCurrencies.value.toMutableList()
        if (sym in cur && cur.size > 1) cur.remove(sym) else if (sym !in cur) cur.add(sym)
        selectedCurrencies.value = cur
        prefs.edit().putString("selected_currencies", cur.joinToString(",")).apply()
    }

    fun toggleExchange(id: String) {
        val norm = id.trim().uppercase()
        if (norm.isBlank()) return
        val cur = selectedExchanges.value.toMutableList()
        if (norm in cur && cur.size > 1) cur.remove(norm) else if (norm !in cur) cur.add(norm)
        selectedExchanges.value = cur
        prefs.edit().putString("selected_exchanges", cur.joinToString(",")).apply()
    }

    private fun saveAlerts() {
        val arr = JSONArray()
        priceAlerts.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("symbol", a.symbol)
                    .put("name", a.name)
                    .put("target", a.targetPrice)
                    .put("buy_below", a.isBuyBelow)
                    .put("enabled", a.enabled)
            )
        }
        prefs.edit().putString("price_alerts", arr.toString()).commit()
    }

    fun addPriceAlert(symbol: String, name: String, targetPrice: Double, isBuyBelow: Boolean) {
        val id = "${symbol}_${System.currentTimeMillis()}"
        priceAlerts.add(0, PriceAlert(id, symbol.uppercase(), name, targetPrice, isBuyBelow, true))
        saveAlerts()
    }

    fun updatePriceAlert(id: String, targetPrice: Double, isBuyBelow: Boolean) {
        val idx = priceAlerts.indexOfFirst { it.id == id }
        if (idx >= 0) {
            priceAlerts[idx] = priceAlerts[idx].copy(targetPrice = targetPrice, isBuyBelow = isBuyBelow, enabled = true)
            saveAlerts()
        }
    }

    fun hasActiveAlert(symbol: String): Boolean =
        priceAlerts.any { it.enabled && it.symbol.equals(symbol, ignoreCase = true) }

    fun removePriceAlert(id: String) {
        priceAlerts.removeAll { it.id == id }
        saveAlerts()
    }

    fun togglePriceAlert(id: String) {
        val idx = priceAlerts.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val cur = priceAlerts[idx]
            priceAlerts[idx] = cur.copy(enabled = !cur.enabled)
            saveAlerts()
        }
    }

    fun disablePriceAlert(id: String) {
        val idx = priceAlerts.indexOfFirst { it.id == id }
        if (idx >= 0) {
            priceAlerts[idx] = priceAlerts[idx].copy(enabled = false)
            saveAlerts()
        }
    }

    // ---------------------------------------------------------------- times (multipipe)

    fun setUserName(name: String) {
        val clean = name.replace(Regex("[\\u0000-\\u001f<>]"), "").trim().take(40)
        userName.value = clean
        prefs.edit().putString("user_name", clean).apply()
    }

    fun toggleFavoriteTeam(team: String) {
        val clean = team.trim()
        if (clean.isBlank()) return
        val cur = favoriteTeams.value.toMutableSet()
        if (!cur.add(clean)) cur.remove(clean)
        favoriteTeams.value = cur
        prefs.edit().putStringSet("favorite_teams", cur).apply()
    }

    fun clearFavoriteTeams() {
        favoriteTeams.value = emptySet()
        prefs.edit().putStringSet("favorite_teams", emptySet()).apply()
    }

    fun toggleJinxTeam(team: String) {
        val clean = team.trim()
        if (clean.isBlank()) return
        val cur = jinxTeams.value.toMutableSet()
        val existing = cur.firstOrNull { it.equals(clean, ignoreCase = true) }
        if (existing != null) cur.remove(existing) else cur.add(clean)
        jinxTeams.value = cur
        prefs.edit().putStringSet("jinx_teams", cur).apply()
    }

    fun clearJinxTeams() {
        jinxTeams.value = emptySet()
        prefs.edit().remove("jinx_teams").apply()
    }

    fun toggleCheerTeam(team: String) {
        val clean = team.trim()
        if (clean.isBlank()) return
        val cur = cheerTeams.value.toMutableSet()
        val existed = cur.removeAll { it.equals(clean, ignoreCase = true) }
        if (!existed) {
            cur.add(clean)
            // Se estava secando esse mesmo time, remove do secador
            val j = jinxTeams.value.toMutableSet()
            if (j.removeAll { it.equals(clean, ignoreCase = true) }) {
                jinxTeams.value = j
                prefs.edit().putStringSet("jinx_teams", j).apply()
            }
        }
        cheerTeams.value = cur
        prefs.edit().putStringSet("cheer_teams", cur).apply()
    }

    fun clearCheerTeams() {
        cheerTeams.value = emptySet()
        prefs.edit().remove("cheer_teams").apply()
    }

    fun isCheering(team: String): Boolean {
        val clean = team.trim()
        if (clean.isBlank()) return false
        return cheerTeams.value.any { c ->
            c.equals(clean, ignoreCase = true) ||
                clean.contains(c, ignoreCase = true) ||
                c.contains(clean, ignoreCase = true)
        }
    }

    fun isJinxing(team: String): Boolean {
        val q = team.trim().lowercase()
        if (q.isBlank()) return false
        return jinxTeams.value.any { j ->
            val x = j.trim().lowercase()
            x == q || (x.length >= 4 && q.contains(x)) || (q.length >= 4 && x.contains(q))
        }
    }

    fun isFavoriteTeam(team: String): Boolean {
        val q = team.trim().lowercase()
        if (q.isBlank()) return false
        return favoriteTeams.value.any { f ->
            val x = f.trim().lowercase()
            x == q || (x.length >= 4 && q.contains(x)) || (q.length >= 4 && x.contains(q))
        }
    }

    fun setGoalSoundMode(mode: String) {
        val norm = if (mode in listOf("cheer", "whistle", "default")) mode else "cheer"
        goalSoundMode.value = norm
        prefs.edit().putString("goal_sound_mode", norm).apply()
    }

    fun setPreferredVoiceName(name: String) {
        preferredVoiceName.value = name.trim()
        prefs.edit().putString("tts_voice_name", preferredVoiceName.value).commit()
    }

    fun hasSportsInterest(): Boolean = "Esportes" in userInterests.value
    fun hasFinanceInterest(): Boolean = "Finanças" in userInterests.value

    fun setFavoriteInterest(id: String) {
        val next = if (favoriteInterest.value == id) "" else id
        favoriteInterest.value = next
        prefs.edit().putString("favorite_interest", next).apply()
        if (next.isNotBlank() && next !in userInterests.value) {
            toggleUserInterest(next)
        }
    }

    fun matchesUserInterests(article: Article): Boolean {
        val cat = article.category.trim().lowercase()
        val src = (article.brand.ifBlank { article.source }).trim().lowercase()
        if (!hasSportsInterest()) {
            val isSportCat = cat in setOf("esportes", "futebol", "f1", "sports")
            val isSportSrc = src == "ge" || src.contains("globoesporte") || src.contains("lance") || src.contains("espn")
            if (isSportCat || isSportSrc) return false
        }
        if (!hasFinanceInterest()) {
            val isFinCat = cat in setOf("economia", "mercados", "finanças", "financas", "finance")
            if (isFinCat) return false
        }
        return true
    }

    fun toggleUserInterest(id: String) {
        val order = userInterestsOrder.value.toMutableList()
        if (id in order) {
            if (order.size > 1) {
                order.remove(id)
                if (favoriteInterest.value == id) {
                    favoriteInterest.value = ""
                    prefs.edit().putString("favorite_interest", "").apply()
                }
            }
        } else {
            order.add(id)
        }
        userInterestsOrder.value = order
        val cur = order.toSet()
        userInterests.value = cur
        prefs.edit()
            .putString("user_interests_order", order.joinToString(","))
            .putStringSet("user_interests", cur)
            .apply()
        // Sincroniza fileiras da Home na ordem exata escolhida pelo usuário
        val shelfKeys = order.filter { it !in setOf("Esportes", "Finanças") }.ifEmpty { listOf("Brasil", "Tecnologia") }
        homeShelves.value = shelfKeys
        prefs.edit().putString("home_shelves", shelfKeys.joinToString(",")).apply()
    }

    fun saveTeamBadges(newBadges: Map<String, String>) {
        if (newBadges.isEmpty()) return
        val merged = teamBadges.value.toMutableMap().apply { putAll(newBadges) }
        teamBadges.value = merged
        val jo = JSONObject()
        merged.forEach { (k, v) -> if (v.isNotBlank()) jo.put(k, v) }
        prefs.edit().putString("team_badges", jo.toString()).apply()
    }

    fun badgeFor(team: TeamInfo): String? =
        teamBadges.value[team.name]?.takeIf { it.isNotBlank() }
            ?: teamBadges.value[team.apiName]?.takeIf { it.isNotBlank() }

    // ---------------------------------------------------------------- notificações e clima

    fun toggleTopic(t: String) {
        val cur = topics.value.toMutableSet()
        if (!cur.add(t)) cur.remove(t)
        topics.value = cur
        prefs.edit().putStringSet("topics", cur).apply()
    }

    fun backgroundPaused(): Boolean = prefs.getBoolean("bg_paused", false)

    fun setBackgroundPaused(paused: Boolean) {
        prefs.edit().putBoolean("bg_paused", paused).commit()
    }

    fun setNotificationsOn(on: Boolean) {
        notificationsOn.value = on
        prefs.edit().putBoolean("notifications_on", on).apply()
    }

    fun canNotifyWeatherAlert(level: String): Boolean {
        val lastAt = prefs.getLong("last_weather_alert_at", 0L)
        val lastLvl = prefs.getString("last_weather_alert_lvl", "").orEmpty()
        return lastLvl != level || (System.currentTimeMillis() - lastAt) > 4 * 3600_000L
    }

    fun markWeatherAlertNotified(level: String) {
        prefs.edit()
            .putLong("last_weather_alert_at", System.currentTimeMillis())
            .putString("last_weather_alert_lvl", level)
            .apply()
    }

    fun lastPushId(): Long = prefs.getLong("last_push_id", -1L)
    fun setLastPushId(id: Long) = prefs.edit().putLong("last_push_id", id).apply()

    fun askedNotificationPermission(): Boolean = prefs.getBoolean("asked_notif", false)
    fun setAskedNotificationPermission() = prefs.edit().putBoolean("asked_notif", true).apply()

    fun askedInitialPermissions(): Boolean = prefs.getBoolean("asked_initial_perms", false)
    fun setAskedInitialPermissions() = prefs.edit().putBoolean("asked_initial_perms", true).apply()

    fun maxExtraCities(): Int = if (isPro.value) proConfig.value.proMaxCities else proConfig.value.freeMaxCities

    private fun persistSavedCities() {
        val arr = JSONArray()
        savedCities.forEach { c ->
            arr.put(JSONObject().put("name", c.name).put("state", c.state).put("lat", c.lat).put("lon", c.lon))
        }
        prefs.edit().putString("saved_cities", arr.toString()).commit()
    }

    fun addSavedCity(city: SavedCity): Boolean {
        if (savedCities.any { it.name.equals(city.name, true) }) {
            setManualCity(city.name, city.lat, city.lon)
            return true
        }
        if (savedCities.size >= maxExtraCities()) return false
        savedCities.add(city)
        persistSavedCities()
        setManualCity(city.name, city.lat, city.lon)
        return true
    }

    fun removeSavedCity(name: String) {
        savedCities.removeAll { it.name.equals(name, true) }
        persistSavedCities()
        if (manualCity.value.equals(name, true)) clearManualCity()
    }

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
        val la = prefs.getString("manual_lat", null)?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        val lo = prefs.getString("manual_lon", null)?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        return la to lo
    }

    fun saveLastGps(lat: Double, lon: Double) {
        if (!lat.isFinite() || !lon.isFinite()) return
        prefs.edit()
            .putString("last_gps_lat", lat.toString())
            .putString("last_gps_lon", lon.toString())
            .putLong("last_gps_at", System.currentTimeMillis())
            .apply()
    }

    fun saveLastGpsCity(city: String) {
        val c = city.trim()
        if (c.isBlank()) return
        lastGpsCity.value = c
        prefs.edit().putString("last_gps_city", c).apply()
    }

    fun lastGpsLatLon(): Pair<Double, Double>? {
        val la = prefs.getString("last_gps_lat", null)?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        val lo = prefs.getString("last_gps_lon", null)?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        return la to lo
    }

    fun cacheHome(json: String) = prefs.edit().putString("cache_home", json).apply()
    fun cachedHome(): String? = prefs.getString("cache_home", null)
    fun cacheFinance(json: String) = prefs.edit().putString("cache_finance", json).apply()
    fun cachedFinance(): String? = prefs.getString("cache_finance", null)
}
