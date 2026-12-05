package com.harpia.noticias

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Article as ArticleFilled
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Article as ArticleOutlined
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.SportMatch
import com.harpia.noticias.data.UpdateDialog
import com.harpia.noticias.data.UpdateInfo
import com.harpia.noticias.data.Store
import com.harpia.noticias.push.PushWorker
import com.harpia.noticias.widget.HarpiaWidgetProvider
import com.harpia.noticias.ui.Chip
import com.harpia.noticias.ui.FinanceScreen
import com.harpia.noticias.ui.FinanceState
import com.harpia.noticias.ui.HomeScreen
import com.harpia.noticias.ui.HomeState
import com.harpia.noticias.ui.LocalNewsColors
import com.harpia.noticias.ui.CopilotFab
import com.harpia.noticias.ui.CopilotSheetDialog
import com.harpia.noticias.ui.NewsScreen
import com.harpia.noticias.ui.countProactiveInsights
import com.harpia.noticias.ui.NewsState
import com.harpia.noticias.ui.NewsTheme
import com.harpia.noticias.ui.ArticleReaderScreen
import com.harpia.noticias.ui.ProScreen
import com.harpia.noticias.ui.ProfileScreen
import com.harpia.noticias.ui.WidgetGalleryScreen
import com.harpia.noticias.ui.MatchDetailScreen
import com.harpia.noticias.ui.WeatherDetailScreen
import com.harpia.noticias.ui.openLink
import com.harpia.noticias.ui.tr
import com.harpia.noticias.ui.tl
import com.harpia.noticias.data.Story
import com.harpia.noticias.push.LiveMatchService
import com.harpia.noticias.widget.ScoreWidgetProvider
import com.harpia.noticias.ui.BolaoScreen
import com.harpia.noticias.ui.DailyAudioScreen
import com.harpia.noticias.ui.MyTeamScreen
import com.harpia.noticias.ui.ALL_INTEREST_OPTIONS
import com.harpia.noticias.ui.dynamicInterestOptions
import com.harpia.noticias.ui.HarpiaSplashScreen
import com.harpia.noticias.ui.RoundPanelScreen
import com.harpia.noticias.ui.Onboarding
import com.harpia.noticias.ui.OnboardingScreen
import com.harpia.noticias.ui.StoryScreen
import com.harpia.noticias.ui.SavedScreen
import com.harpia.noticias.ui.VipActivationDialog
import com.harpia.noticias.ui.VipInvite
import kotlinx.coroutines.launch
import kotlin.coroutines.resume

class MainActivity : ComponentActivity() {
    private val pendingIntentState = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        if (Store.backgroundPaused()) {
            Store.setBackgroundPaused(false)
            PushWorker.schedule(this)
        }
        pendingIntentState.value = intent
        com.harpia.noticias.data.ReviewHelper.recordUsageAndMaybePrompt(this)
        enableEdgeToEdge()
        setContent { NewsTheme { NewsRoot(pendingIntentState.value) { pendingIntentState.value = null } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIntentState.value = intent
    }
}

private data class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val TAB_KEYS = listOf("tab_home", "tab_news", "tab_sports", "tab_finance", "saved")
private val TABS = listOf(
    Tab("Início", Icons.Outlined.Home, Icons.Filled.Home),
    Tab("Notícias", Icons.Outlined.ArticleOutlined, Icons.Filled.ArticleFilled),
    Tab("Esportes", Icons.Outlined.SportsSoccer, Icons.Filled.SportsSoccer),
    Tab("Finanças", Icons.Outlined.TrendingUp, Icons.Filled.TrendingUp),
    Tab("Salvas", Icons.Outlined.BookmarkBorder, Icons.Filled.Bookmark),
)

private fun hasPermission(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

private fun hasAnyLocationPermission(ctx: Context): Boolean =
    hasPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ||
        hasPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)

@SuppressLint("MissingPermission")
private fun lastLocation(ctx: Context): Location? {
    if (!hasAnyLocationPermission(ctx)) return null
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        if (hasPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION)) add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.PASSIVE_PROVIDER)
    }
    return try {
        providers
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    } catch (_: SecurityException) {
        null
    }
}

@SuppressLint("MissingPermission")
private suspend fun resolveCurrentLocation(ctx: Context, forceFresh: Boolean): Location? {
    if (!hasAnyLocationPermission(ctx)) return null
    val cached = lastLocation(ctx)
    val maxAgeMs = 8 * 60_000L
    if (!forceFresh && cached != null && (System.currentTimeMillis() - cached.time) < maxAgeMs) {
        return cached
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return cached
        val provider = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.allProviders.contains(LocationManager.FUSED_PROVIDER) ->
                LocationManager.FUSED_PROVIDER
            hasPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) && lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                LocationManager.NETWORK_PROVIDER
            else -> null
        }
        if (provider != null) {
            val fresh = kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                kotlinx.coroutines.suspendCancellableCoroutine<Location?> { cont ->
                    val cs = android.os.CancellationSignal()
                    cont.invokeOnCancellation { cs.cancel() }
                    runCatching {
                        lm.getCurrentLocation(provider, cs, ctx.mainExecutor) { loc ->
                            if (cont.isActive) cont.resume(loc) {}
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null) {}
                    }
                }
            }
            if (fresh != null) return fresh
        }
    }
    return cached
}

private sealed interface AppRoute {
    data object Profile : AppRoute
    data object WidgetGallery : AppRoute
    data object Pro : AppRoute
    data object Weather : AppRoute
    data object Audio : AppRoute
    data object MyTeam : AppRoute
    data object Saved : AppRoute
    data class Bolao(val joinCode: String? = null) : AppRoute
    data class RoundPanel(val league: String = "bra.1") : AppRoute
    data class ArticleDetail(val article: Article) : AppRoute
    data class MatchDetail(val match: SportMatch) : AppRoute
    data class StoryDetail(val story: Story) : AppRoute
}

@Composable
private fun NewsRoot(deepIntent: Intent?, onDeepIntentConsumed: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // v0.40 — Pilha real de navegação (Back Stack) para Voltar sempre retornar à tela anterior exata
    val navStack = remember { mutableStateListOf<AppRoute>() }
    val tabHistory = remember { mutableStateListOf<Int>() }
    var returnTabForProfile by remember { mutableStateOf<Int?>(null) }

    fun pushRoute(route: AppRoute) {
        if (navStack.lastOrNull() != route) navStack.add(route)
    }

    fun selectTab(nextTab: Int, fromProfile: Boolean = false) {
        if (fromProfile) {
            returnTabForProfile = tab
            navStack.clear()
            tab = nextTab
        } else {
            returnTabForProfile = null
            if (tab != nextTab) {
                tabHistory.removeAll { it == nextTab }
                tabHistory.add(tab)
                if (tabHistory.size > 10) tabHistory.removeAt(0)
                tab = nextTab
            }
        }
    }

    fun popRoute() {
        if (navStack.isNotEmpty()) {
            navStack.removeAt(navStack.lastIndex)
            return
        }
        returnTabForProfile?.let { prevTab ->
            returnTabForProfile = null
            tab = prevTab
            pushRoute(AppRoute.Profile)
            return
        }
        if (tabHistory.isNotEmpty()) {
            tab = tabHistory.removeAt(tabHistory.lastIndex)
        } else if (tab != 0) {
            tab = 0
        }
    }

    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var lastAutoRefresh by remember { mutableStateOf(0L) }
    var expandWeatherSignal by remember { mutableIntStateOf(0) }
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var showOnboarding by remember { mutableStateOf(Onboarding.needed(context)) }
    var showExitDialog by remember { mutableStateOf(false) }
    var vipCode by remember { mutableStateOf<String?>(null) }
    var vipAskFirst by remember { mutableStateOf(false) }
    var showCopilot by remember { mutableStateOf(false) }
    var copilotSpeakOnOpen by remember { mutableStateOf(false) }
    var copilotAlertMsg by remember { mutableStateOf("") }
    var copilotStartTutorial by remember { mutableStateOf(false) }

    val home = remember { HomeState(scope) }
    val news = remember(Store.userInterests.value, Store.dynamicCategories.value) {
        val dynChips = buildList {
            add(Chip("Tudo", null))
            dynamicInterestOptions()
                .filter { it.id in Store.userInterests.value }
                .forEach { opt ->
                    add(Chip("${opt.emoji} ${opt.shortTab}", opt.categories.joinToString(",")))
                }
        }
        NewsState(scope, null, dynChips)
    }
    val sports = remember {
        NewsState(scope, "sports", listOf(Chip("Tudo", null), Chip("Futebol", "Futebol"), Chip("F1", "F1"), Chip("Mais esportes", "Esportes")))
    }
    val finance = remember { FinanceState(scope) }
    // v0.47 — Estados de rolagem preservados no MainActivity (voltar da matéria mantém a altura exata!)
    val homeListState = rememberLazyListState()
    val newsListState = rememberLazyListState()
    val sportsListState = rememberLazyListState()
    val financeListState = rememberLazyListState()
    val favListState = rememberLazyListState()

    var hasLocation by remember { mutableStateOf(hasAnyLocationPermission(context)) }

    fun reloadHome(forceGps: Boolean = false) {
        val manual = Store.manualLatLon()
        if (manual != null) {
            home.lat = manual.first
            home.lon = manual.second
            home.load { HarpiaWidgetProvider.refresh(context) }
        } else {
            val quick = lastLocation(context)
            home.lat = quick?.latitude ?: Store.lastGpsLatLon()?.first
            home.lon = quick?.longitude ?: Store.lastGpsLatLon()?.second
            scope.launch {
                val loc = resolveCurrentLocation(context, forceFresh = forceGps)
                if (Store.manualLatLon() != null) return@launch
                if (loc != null) {
                    home.lat = loc.latitude
                    home.lon = loc.longitude
                    Store.saveLastGps(loc.latitude, loc.longitude)
                    launch(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            val gc = android.location.Geocoder(context, java.util.Locale("pt", "BR"))
                            @Suppress("DEPRECATION")
                            val list = gc.getFromLocation(loc.latitude, loc.longitude, 1)
                            val a = list?.firstOrNull()
                            val mun = a?.subAdminArea?.takeIf { it.isNotBlank() }
                                ?: a?.locality?.takeIf { it.isNotBlank() }
                                ?: a?.subLocality.orEmpty()
                            val uf = a?.adminArea.orEmpty()
                            val ufShort = when {
                                uf.contains("Rio de Janeiro", true) -> "RJ"
                                uf.contains("São Paulo", true) -> "SP"
                                uf.contains("Minas Gerais", true) -> "MG"
                                uf.length == 2 -> uf.uppercase()
                                else -> ""
                            }
                            val label = if (mun.isNotBlank() && ufShort.isNotBlank()) "$mun, $ufShort" else mun
                            if (label.isNotBlank()) Store.saveLastGpsCity(label)
                        }
                    }
                }
                home.load { HarpiaWidgetProvider.refresh(context) }
            }
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasLocation = granted
        if (granted) reloadHome()
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val startupPermsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val locGranted = res[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        hasLocation = locGranted
        if (locGranted) reloadHome()
    }

    fun requestStartupPerms(askLocation: Boolean) {
        Store.setAskedInitialPermissions()
        Store.setAskedNotificationPermission()
        val perms = mutableListOf<String>()
        if (askLocation && !hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)) {
            perms += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= 33 && !hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        if (perms.isNotEmpty()) startupPermsLauncher.launch(perms.toTypedArray())
    }

    fun askNotifications(force: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 && !hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)) {
            if (force || !Store.askedNotificationPermission()) {
                Store.setAskedNotificationPermission()
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasLocation = hasAnyLocationPermission(context)
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastAutoRefresh > 5 * 60_000L) {
                    lastAutoRefresh = nowMs
                    reloadHome()
                    if (BuildConfig.ENABLE_SELF_UPDATE) {
                        scope.launch {
                            val upd = runCatching { Api.checkUpdate("app") }.getOrNull()
                            if (upd != null && upd.versionCode > BuildConfig.VERSION_CODE) updateInfo = upd
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(deepIntent) {
        val itx = deepIntent ?: return@LaunchedEffect
        // v0.17 — links de convite: harpianoticias://vip?code=... e harpianoticias://bolao?code=...
        val link = itx.data
        if (link != null && link.scheme == "harpianoticias") {
            val code = link.getQueryParameter("code").orEmpty().trim()
            when (link.host) {
                "vip" -> VipInvite.extract(code)?.let { vipCode = it; vipAskFirst = false }
                "bolao" -> if (code.isNotBlank()) {
                    pushRoute(AppRoute.Bolao(code.uppercase()))
                }
            }
            onDeepIntentConsumed()
            return@LaunchedEffect
        }
        // v0.17 — notificação "Resumo da noite" abre direto o jogo
        com.harpia.noticias.data.sportMatchFromJson(itx.getStringExtra("open_match_json"))?.let { m ->
            navStack.clear()
            returnTabForProfile = null
            tab = 2
            pushRoute(AppRoute.MatchDetail(m))
            onDeepIntentConsumed()
            return@LaunchedEffect
        }
        if (itx.getBooleanExtra("open_round_panel", false)) {
            navStack.clear()
            returnTabForProfile = null
            val league = itx.getStringExtra("round_league").orEmpty().ifBlank { "bra.1" }
            pushRoute(AppRoute.RoundPanel(league))
            onDeepIntentConsumed()
            return@LaunchedEffect
        }
        if (itx.getBooleanExtra("open_copilot", false)) {
            navStack.clear()
            returnTabForProfile = null
            if (itx.getStringExtra("deep_tab") == "finance" && Store.hasFinanceInterest()) tab = 3
            copilotAlertMsg = itx.getStringExtra("copilot_alert_msg").orEmpty()
            copilotSpeakOnOpen = true
            showCopilot = true
            onDeepIntentConsumed()
            return@LaunchedEffect
        }
        val dt = itx.getStringExtra("deep_tab").orEmpty()
        val expW = itx.getBooleanExtra("expand_weather", false)
        val artUrl = itx.getStringExtra("article_url").orEmpty()
        if (dt.isNotBlank() || expW || artUrl.isNotBlank()) {
            navStack.clear()
            returnTabForProfile = null
            when {
                dt == "reader" && artUrl.isNotBlank() -> {
                    val art = Article(
                        id = System.currentTimeMillis(),
                        title = itx.getStringExtra("article_title").orEmpty().ifBlank { "Notícia" },
                        link = artUrl,
                        summary = "",
                        image = "",
                        category = itx.getStringExtra("article_source").orEmpty().ifBlank { "Geral" },
                        published = System.currentTimeMillis(),
                        pinned = false,
                        source = itx.getStringExtra("article_source").orEmpty().ifBlank { "Harpia Notícias" },
                        brand = itx.getStringExtra("article_source").orEmpty().ifBlank { "Harpia" },
                        color = "#2962FF",
                    )
                    Store.markArticleOpened(art)
                    pushRoute(AppRoute.ArticleDetail(art))
                }
                dt == "audio" -> { Store.trackFeatureClick("Harpia em 5 min"); pushRoute(AppRoute.Audio) }
                dt == "myteam" -> { Store.trackFeatureClick("Meu Time"); pushRoute(AppRoute.MyTeam) }
                dt == "finance" -> tab = 3
                dt == "sports" -> tab = 2
                dt == "news" -> tab = 1
                else -> {
                    tab = 0
                    if (expW) { expandWeatherSignal++; pushRoute(AppRoute.Weather) }
                }
            }
            onDeepIntentConsumed()
        }
    }

    LaunchedEffect(Unit) {
        lastAutoRefresh = System.currentTimeMillis()
        reloadHome()
        LiveMatchService.loadFollowing(context)
        ScoreWidgetProvider.refresh(context)
        if (!showOnboarding && !Store.askedInitialPermissions()) {
            requestStartupPerms(askLocation = true)
        }
        val switchedServer = runCatching { Api.syncEndpointConfig() }.getOrDefault(false)
        if (switchedServer) reloadHome()
        launch { runCatching { Api.pingDevice() } }
        launch(kotlinx.coroutines.Dispatchers.IO) {
            com.harpia.noticias.data.AppUpdater.cleanupOldApks(context)
        }
        if (BuildConfig.ENABLE_SELF_UPDATE) {
            launch {
                val upd = runCatching { Api.checkUpdate("app") }.getOrNull()
                if (upd != null && upd.versionCode > BuildConfig.VERSION_CODE) updateInfo = upd
            }
        }
        runCatching { Store.proConfig.value = Api.proConfig() }
        runCatching { val cats = Api.activeCategories(); if (cats.isNotEmpty()) Store.dynamicCategories.value = cats }
        val tok = Store.proToken()
        if (tok.isNotBlank()) {
            val st = runCatching { Api.proStatus(tok, Store.deviceId()) }.getOrNull()
            if (st != null) {
                if (st.active) Store.saveProSession(tok, st.email, st.expiresAt, st.plan)
                else if (st.reason in listOf("SESSION_REVOKED", "EXPIRED", "SUSPENDED", "NOT_FOUND")) Store.clearProSession()
            }
        }
    }

    LaunchedEffect(home.data?.weather?.alert?.title, home.data?.weather?.alert?.level) {
        home.data?.weather?.let { w ->
            if (w.alert != null) PushWorker.notifyWeatherIfNeeded(context, w)
        }
    }

    val onOpen: (Article) -> Unit = { Store.markArticleOpened(it); pushRoute(AppRoute.ArticleDetail(it)) }

    BackHandler(enabled = !showSplash && !showOnboarding && (navStack.isNotEmpty() || (returnTabForProfile != null) || tabHistory.isNotEmpty() || tab != 0)) {
        popRoute()
    }

    // v0.18 — Voltar na tela Início (pilha vazia): mostra o modal (segundo plano · encerrar · cancelar).
    BackHandler(enabled = !showSplash && !showOnboarding && navStack.isEmpty() && returnTabForProfile == null && tabHistory.isEmpty() && tab == 0) {
        showExitDialog = true
    }

    if (showExitDialog) {
        com.harpia.noticias.ui.ExitAppDialog(
            liveCount = LiveMatchService.following.value.size,
            onBackground = {
                showExitDialog = false
                Store.setBackgroundPaused(false)
                PushWorker.schedule(context)
                (context as? android.app.Activity)?.moveTaskToBack(true)
            },
            onClose = {
                showExitDialog = false
                Store.setBackgroundPaused(true)
                LiveMatchService.stopAll(context)
                PushWorker.cancelAll(context)
                runCatching { androidx.core.app.NotificationManagerCompat.from(context).cancelAll() }
                (context as? android.app.Activity)?.finishAndRemoveTask()
            },
            onCloseAndStopLive = {
                showExitDialog = false
                Store.setBackgroundPaused(true)
                LiveMatchService.stopAll(context)
                PushWorker.cancelAll(context)
                runCatching { androidx.core.app.NotificationManagerCompat.from(context).cancelAll() }
                (context as? android.app.Activity)?.finishAndRemoveTask()
            },
            onCancel = { showExitDialog = false },
        )
    }

    // Convite VIP copiado (veio da página /convite): oferece ativar ao abrir o app
    LaunchedEffect(showOnboarding) {
        kotlinx.coroutines.delay(900)
        if (BuildConfig.ENABLE_SELF_UPDATE && vipCode == null && !Store.isPro.value) {
            VipInvite.fromClipboard(context)?.let { vipCode = it; vipAskFirst = true }
        }
    }

    vipCode?.let { code ->
        VipActivationDialog(code = code, askFirst = vipAskFirst, onClose = { vipCode = null })
    }

    if (showSplash) {
        HarpiaSplashScreen(onFinished = { showSplash = false })
        return
    }

    if (showOnboarding) {
        OnboardingScreen(onFinish = { askLocation ->
            Onboarding.markDone(context)
            showOnboarding = false
            requestStartupPerms(askLocation)
            reloadHome(forceGps = askLocation)
            ScoreWidgetProvider.refresh(context)
        })
        return
    }

    updateInfo?.let { info ->
        UpdateDialog(info = info, onDismiss = { updateInfo = null })
    }

    when (val topRoute = navStack.lastOrNull()) {
        is AppRoute.ArticleDetail -> {
            ArticleReaderScreen(article = topRoute.article, onBack = { popRoute() })
            return
        }
        is AppRoute.MatchDetail -> {
            MatchDetailScreen(match = topRoute.match, onBack = { popRoute() })
            return
        }
        is AppRoute.StoryDetail -> {
            StoryScreen(story = topRoute.story, onBack = { popRoute() }, onOpen = onOpen)
            return
        }
        is AppRoute.Pro -> {
            ProScreen(onBack = { popRoute() })
            return
        }
        is AppRoute.Audio -> {
            DailyAudioScreen(lat = home.lat, lon = home.lon, onBack = { popRoute() }, onPro = { pushRoute(AppRoute.Pro) })
            return
        }
        is AppRoute.Bolao -> {
            BolaoScreen(
                onBack = { popRoute() },
                onPro = { pushRoute(AppRoute.Pro) },
                initialJoinCode = topRoute.joinCode,
            )
            return
        }
        is AppRoute.RoundPanel -> {
            RoundPanelScreen(
                initialLeague = topRoute.league,
                onBack = { popRoute() },
                onOpenMatch = { pushRoute(AppRoute.MatchDetail(it)) },
            )
            return
        }
        is AppRoute.MyTeam -> {
            MyTeamScreen(
                onBack = { popRoute() },
                onOpenMatch = { pushRoute(AppRoute.MatchDetail(it)) },
                onOpen = onOpen,
                onPro = { pushRoute(AppRoute.Pro) },
            )
            return
        }
        is AppRoute.Weather -> {
            WeatherDetailScreen(
                weather = home.data?.weather,
                lat = home.lat,
                lon = home.lon,
                onBack = { popRoute() },
            )
            return
        }
        is AppRoute.WidgetGallery -> {
            WidgetGalleryScreen(
                onBack = { popRoute() },
                onPro = { pushRoute(AppRoute.Pro) },
            )
            return
        }
        is AppRoute.Saved -> {
            Scaffold { pad ->
                Box(Modifier.padding(pad)) {
                    SavedScreen(onBack = { popRoute() }, onOpen = onOpen, showBack = true)
                }
            }
            return
        }
        is AppRoute.Profile -> {
            Scaffold { pad ->
                Box(Modifier.padding(pad)) {
                    ProfileScreen(
                        onBack = { popRoute() },
                        onPro = { pushRoute(AppRoute.Pro) },
                        onOpen = onOpen,
                        onEnableNotifications = { askNotifications(true) },
                        onServerChanged = {
                            reloadHome()
                            news.load(); sports.load(); finance.load()
                            PushWorker.schedule(context)
                        },
                        onJumpTab = { targetTab -> selectTab(targetTab, fromProfile = true) },
                        onOpenSaved = { pushRoute(AppRoute.Saved) },
                        onOpenWidgets = { pushRoute(AppRoute.WidgetGallery) },
                        onOpenTutorial = {
                            navStack.clear()
                            returnTabForProfile = null
                            copilotAlertMsg = ""
                            copilotSpeakOnOpen = false
                            copilotStartTutorial = true
                            showCopilot = true
                        },
                        onResetApp = {
                            LiveMatchService.stopAll(context)
                            home.lat = null
                            home.lon = null
                            ScoreWidgetProvider.refresh(context)
                            com.harpia.noticias.widget.HarpiaWidgetProvider.refresh(context)
                            navStack.clear()
                            tabHistory.clear()
                            returnTabForProfile = null
                            tab = 0
                            showOnboarding = true
                        },
                    )
                }
            }
            return
        }
        null -> Unit
    }

    val showSportsTab = Store.hasSportsInterest()
    val showFinanceTab = Store.hasFinanceInterest()
    val favCustom = remember(Store.favoriteInterest.value, Store.userInterests.value, Store.dynamicCategories.value) {
        val explicit = dynamicInterestOptions().firstOrNull {
            it.id == Store.favoriteInterest.value && it.id in Store.userInterests.value && it.id != "Esportes" && it.id != "Finanças"
        }
        explicit ?: if (!showSportsTab && !showFinanceTab) {
            dynamicInterestOptions().firstOrNull { it.id in Store.userInterests.value && it.id != "Esportes" && it.id != "Finanças" }
        } else null
    }
    val favTabState = remember(favCustom?.id) {
        favCustom?.let { opt ->
            val allCats = opt.categories.joinToString(",")
            val chips = if (opt.categories.size > 1) {
                listOf(Chip("Tudo", allCats)) + opt.categories.map { Chip(it, it) }
            } else {
                listOf(Chip("Tudo", allCats))
            }
            NewsState(scope, null, chips)
        }
    }
    // IDs lógicos mantidos: 0=Início, 1=Notícias, 2=Esportes, 3=Finanças, 4=Salvas, 5=Favorita⭐
    val visibleTabIds = buildList {
        add(0)
        add(1)
        if (showSportsTab) add(2)
        if (showFinanceTab) add(3)
        if (favCustom != null && size < 4) add(5)
        add(4)
    }
    LaunchedEffect(visibleTabIds) {
        tabHistory.removeAll { it !in visibleTabIds }
        if (tab !in visibleTabIds && returnTabForProfile == null) tab = 0
    }

    Scaffold(
        bottomBar = {
            Surface(
                color = LocalNewsColors.current.card,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        visibleTabIds.forEach { tabId ->
                            val sel = tab == tabId
                            val dynLabel = when (tabId) {
                                5 -> favCustom?.shortTab ?: "Favorita"
                                else -> tr(TAB_KEYS[tabId])
                            }
                            val dynIcon = when (tabId) {
                                5 -> if (sel) (favCustom?.selectedIcon ?: Icons.Outlined.AutoAwesome) else (favCustom?.icon ?: Icons.Outlined.AutoAwesome)
                                else -> if (sel) TABS[tabId].selectedIcon else TABS[tabId].icon
                            }
                            val pending = if (tabId == 4) Store.saved.count { !Store.isRead(it.link) } else 0
                            val tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            Surface(
                                onClick = { selectTab(tabId) },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                color = androidx.compose.ui.graphics.Color.Transparent,
                                modifier = Modifier.weight(1f),
                            ) {
                                Column(
                                    Modifier.padding(vertical = 5.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    if (pending > 0) {
                                        BadgedBox(badge = { Badge { Text(if (pending > 99) "99+" else pending.toString()) } }) {
                                            Icon(dynIcon, dynLabel, tint = tint, modifier = Modifier.size(22.dp))
                                        }
                                    } else {
                                        Icon(dynIcon, dynLabel, tint = tint, modifier = Modifier.size(22.dp))
                                    }
                                    Text(
                                        dynLabel,
                                        color = tint,
                                        fontSize = 11.sp,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (tab) {
                0 -> HomeScreen(home, hasLocation, expandWeatherSignal = expandWeatherSignal, onReloadHome = { forceGps -> reloadHome(forceGps) }, onProfile = { pushRoute(AppRoute.Profile) }, onPro = { pushRoute(AppRoute.Pro) }, onOpen = { art -> Store.trackFeatureClick("Leitura de Matéria"); onOpen(art) },
                    onOpenWeather = { Store.trackFeatureClick("Radar de Chuva"); pushRoute(AppRoute.Weather) },
                    onOpenMatch = { Store.trackFeatureClick("Jogos ao Vivo"); pushRoute(AppRoute.MatchDetail(it)) },
                    onOpenMyTeam = { Store.trackFeatureClick("Meu Time"); pushRoute(AppRoute.MyTeam) },
                    onOpenStory = { Store.trackFeatureClick("Resumo Multi-fontes"); pushRoute(AppRoute.StoryDetail(it)) },
                    onOpenAudio = { Store.trackFeatureClick("Harpia em 5 min"); pushRoute(AppRoute.Audio) },
                    onOpenSaved = { selectTab(4) },
                    onOpenRoundPanel = { slug -> pushRoute(AppRoute.RoundPanel(slug)) },
                    onAlertClick = { al ->
                        when {
                            al.expandWeather -> pushRoute(AppRoute.Weather)
                            al.deepTab == "finance" && 3 in visibleTabIds -> selectTab(3)
                            al.deepTab == "sports" && 2 in visibleTabIds -> selectTab(2)
                            al.link.isNotBlank() -> onOpen(
                                Article(
                                    id = System.currentTimeMillis(),
                                    title = al.title,
                                    link = al.link,
                                    summary = al.body,
                                    image = "",
                                    category = "Geral",
                                    published = al.timestamp,
                                    pinned = false,
                                    source = "Harpia Notícias",
                                    brand = "Harpia",
                                    color = "#2962FF",
                                )
                            )
                        }
                    },
                    onRequestLocation = {
                        locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    },
                    listState = homeListState,
                )
                1 -> NewsScreen(tr("news_and_sports"), news, onOpen, listState = newsListState)
                2 -> NewsScreen(
                    tr("tab_sports"), sports, onOpen,
                    onOpenMatch = { pushRoute(AppRoute.MatchDetail(it)) },
                    onOpenMyTeam = { pushRoute(AppRoute.MyTeam) },
                    onOpenBolao = { pushRoute(AppRoute.Bolao()) },
                    onOpenRoundPanel = { slug -> pushRoute(AppRoute.RoundPanel(slug)) },
                    listState = sportsListState,
                )
                3 -> FinanceScreen(finance, onOpen, listState = financeListState)
                5 -> if (favCustom != null && favTabState != null) {
                    NewsScreen("${favCustom.emoji} ${favCustom.label}", favTabState, onOpen, listState = favListState)
                } else {
                    NewsScreen(tr("news_and_sports"), news, onOpen, listState = newsListState)
                }
                else -> SavedScreen(onBack = { popRoute() }, onOpen = onOpen, showBack = false)
            }
            if (Store.copilotVisible.value) {
                val badgeCnt = countProactiveInsights(home.data, finance.data)
                CopilotFab(
                    badgeCount = badgeCnt,
                    onClick = {
                        Store.trackFeatureClick("Harpia Copiloto")
                        copilotAlertMsg = ""
                        copilotSpeakOnOpen = false
                        copilotStartTutorial = false
                        showCopilot = true
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 14.dp),
                )
            }
        }
    }
    if (showCopilot) {
        CopilotSheetDialog(
            home = home.data,
            finance = finance.data,
            lat = home.lat,
            lon = home.lon,
            speakOnOpen = copilotSpeakOnOpen,
            triggeredAlertMessage = copilotAlertMsg,
            initialTutorial = copilotStartTutorial,
            onDismiss = {
                showCopilot = false
                copilotSpeakOnOpen = false
                copilotAlertMsg = ""
                copilotStartTutorial = false
            },
            onOpenPro = {
                showCopilot = false
                copilotStartTutorial = false
                pushRoute(AppRoute.Pro)
            },
            onOpenFinance = {
                showCopilot = false
                copilotStartTutorial = false
                if (3 in visibleTabIds) selectTab(3)
            },
            onOpenWeather = {
                showCopilot = false
                copilotStartTutorial = false
                pushRoute(AppRoute.Weather)
            },
            onOpenMyTeam = {
                showCopilot = false
                copilotStartTutorial = false
                pushRoute(AppRoute.MyTeam)
            },
            onOpenAudio = {
                showCopilot = false
                copilotStartTutorial = false
                pushRoute(AppRoute.Audio)
            },
            onOpenProfile = {
                showCopilot = false
                copilotStartTutorial = false
                pushRoute(AppRoute.Profile)
            },
            onOpenArticle = { art ->
                showCopilot = false
                onOpen(art)
            },
        )
    }
}

