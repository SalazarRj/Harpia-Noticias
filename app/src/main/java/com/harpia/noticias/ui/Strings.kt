package com.harpia.noticias.ui

import com.harpia.noticias.data.Store
import java.util.Locale

object I18n {
    /** Idioma da interface: escolhido no Perfil, ou o do celular ("auto"). v0.17: + japonês. */
    fun activeLang(): String {
        val pref = Store.appLang.value
        if (pref == "pt" || pref == "en" || pref == "es" || pref == "ja") return pref
        return when (Locale.getDefault().language.lowercase()) {
            "pt" -> "pt"
            "es" -> "es"
            "ja" -> "ja"
            "en" -> "en"
            else -> "en" // celular em outro idioma: inglês é o mais universal
        }
    }

    /** Idioma do conteúdo (notícias, voz): não há fontes em japonês, então japonês usa inglês. */
    fun contentLang(): String = activeLang().let { if (it == "ja") "en" else it }

    fun locale(): Locale = when (activeLang()) {
        "en" -> Locale.US
        "es" -> Locale("es", "ES")
        "ja" -> Locale.JAPAN
        else -> Locale("pt", "BR")
    }

    fun ttsLocale(): Locale = when (contentLang()) {
        "en" -> Locale.US
        "es" -> Locale("es", "ES")
        else -> Locale("pt", "BR")
    }

    private val EN = mapOf(
        "tab_home" to "Home",
        "tab_news" to "News",
        "tab_sports" to "Sports",
        "tab_finance" to "Finance",
        "news_and_sports" to "News & Sports",
        "matches_today" to "Today's Matches",
        "continue_reading" to "Continue reading",
        "clear" to "Clear",
        "featured" to "Top Stories",
        "your_sections" to "Your Sections",
        "customize" to "Customize",
        "latest" to "Latest",
        "search_news" to "Search news",
        "today" to "Today",
        "saved" to "Saved",
        "hide_read" to "Hide read",
        "hiding_read" to "Hiding read",
        "already_read" to "Read",
        "leagues" to "Leagues",
        "standings" to "Table",
        "my_teams" to "My Teams",
        "teams" to "Teams",
        "schedule_scores" to "Schedule & Scores",
        "alerts_center" to "Alert Center",
        "profile" to "Profile",
        "appearance" to "Appearance & Reading",
        "language" to "Language",
        "theme" to "Theme",
        "font_size" to "Font size",
        "championships" to "Championships",
        "championships_sub" to "Choose which leagues appear on match cards",
        "widget_home" to "Home screen widget",
        "widget_sub" to "Weather, FX, indices and top headline on your home screen",
        "about" to "About",
        "privacy_policy" to "Privacy policy",
        "delete_account" to "Delete account data",
        "check_updates" to "Check",
        "close" to "Close",
        "done" to "Done",
        "listening" to "Listening to article",
        "neural_hd" to "Neural HD Voice",
        "paused" to "Reading paused",
        "now" to "now",
        "yesterday" to "yesterday",
    )

    private val ES = mapOf(
        "tab_home" to "Inicio",
        "tab_news" to "Noticias",
        "tab_sports" to "Deportes",
        "tab_finance" to "Finanzas",
        "news_and_sports" to "Noticias y Deportes",
        "matches_today" to "Partidos de hoy",
        "continue_reading" to "Seguir leyendo",
        "clear" to "Limpiar",
        "featured" to "Destacados",
        "your_sections" to "Tus secciones",
        "customize" to "Personalizar",
        "latest" to "Últimas",
        "search_news" to "Buscar noticias",
        "today" to "Hoy",
        "saved" to "Guardadas",
        "hide_read" to "Ocultar leídas",
        "hiding_read" to "Ocultando leídas",
        "already_read" to "Leída",
        "leagues" to "Ligas",
        "standings" to "Tabla",
        "my_teams" to "Mis Equipos",
        "teams" to "Equipos",
        "schedule_scores" to "Agenda y marcadores",
        "alerts_center" to "Central de Alertas",
        "profile" to "Perfil",
        "appearance" to "Apariencia y lectura",
        "language" to "Idioma",
        "theme" to "Tema",
        "font_size" to "Tamaño de fuente",
        "championships" to "Campeonatos",
        "championships_sub" to "Elige qué ligas aparecen en los partidos",
        "widget_home" to "Widget en la pantalla de inicio",
        "widget_sub" to "Clima, dólar, bolsa y titular directo en tu pantalla",
        "about" to "Acerca de",
        "privacy_policy" to "Política de privacidad",
        "delete_account" to "Eliminar datos de la cuenta",
        "check_updates" to "Verificar",
        "close" to "Cerrar",
        "done" to "Listo",
        "listening" to "Escuchando noticia",
        "neural_hd" to "Voz Neural HD",
        "paused" to "Lectura pausada",
        "now" to "ahora",
        "yesterday" to "ayer",
    )

    private val JA_KEYS = mapOf(
        "tab_home" to "ホーム",
        "tab_news" to "ニュース",
        "tab_sports" to "スポーツ",
        "tab_finance" to "金融",
        "news_and_sports" to "ニュースとスポーツ",
        "matches_today" to "今日の試合",
        "continue_reading" to "続きを読む",
        "clear" to "消去",
        "featured" to "トップニュース",
        "your_sections" to "あなたのセクション",
        "customize" to "カスタマイズ",
        "latest" to "最新",
        "search_news" to "ニュースを検索",
        "today" to "今日",
        "saved" to "保存済み",
        "hide_read" to "既読を隠す",
        "hiding_read" to "既読を非表示中",
        "already_read" to "既読",
        "leagues" to "リーグ",
        "standings" to "順位表",
        "my_teams" to "マイチーム",
        "teams" to "チーム",
        "schedule_scores" to "日程と結果",
        "alerts_center" to "アラートセンター",
        "profile" to "プロフィール",
        "appearance" to "表示と読書",
        "language" to "言語",
        "theme" to "テーマ",
        "font_size" to "文字サイズ",
        "championships" to "大会",
        "championships_sub" to "試合カードに表示するリーグを選択",
        "widget_home" to "ホーム画面ウィジェット",
        "widget_sub" to "天気・為替・指数・トップ見出しをホーム画面に",
        "about" to "このアプリについて",
        "privacy_policy" to "プライバシーポリシー",
        "delete_account" to "アカウントデータを削除",
        "check_updates" to "確認",
        "close" to "閉じる",
        "done" to "完了",
        "listening" to "記事を再生中",
        "neural_hd" to "ニューラルHD音声",
        "paused" to "一時停止中",
        "now" to "今",
        "yesterday" to "昨日",
    )

    private val PT = mapOf(
        "tab_home" to "Início",
        "tab_news" to "Notícias",
        "tab_sports" to "Esportes",
        "tab_finance" to "Finanças",
        "news_and_sports" to "Notícias e Esportes",
        "matches_today" to "Jogos de hoje",
        "continue_reading" to "Continuar lendo",
        "clear" to "Limpar",
        "featured" to "Destaques",
        "your_sections" to "Suas seções",
        "customize" to "Personalizar",
        "latest" to "Últimas",
        "search_news" to "Buscar notícias",
        "today" to "Hoje",
        "saved" to "Salvas",
        "hide_read" to "Ocultar lidas",
        "hiding_read" to "Ocultando lidas",
        "already_read" to "Já lida",
        "leagues" to "Ligas",
        "standings" to "Tabela",
        "my_teams" to "Meus Times",
        "teams" to "Times",
        "schedule_scores" to "Agenda e placares",
        "alerts_center" to "Central de Alertas",
        "profile" to "Perfil",
        "appearance" to "Aparência e leitura",
        "language" to "Idioma",
        "theme" to "Tema",
        "font_size" to "Tamanho da fonte",
        "championships" to "Campeonatos",
        "championships_sub" to "Escolha quais ligas aparecem nos cards de jogos",
        "widget_home" to "Widget na tela inicial",
        "widget_sub" to "Clima, Dólar, IBOV e manchete direto na sua tela",
        "about" to "Sobre",
        "privacy_policy" to "Política de privacidade",
        "delete_account" to "Excluir dados da conta",
        "check_updates" to "Verificar",
        "close" to "Fechar",
        "done" to "Pronto",
        "listening" to "Ouvindo matéria",
        "neural_hd" to "Voz Neural HD",
        "paused" to "Leitura pausada",
        "now" to "agora",
        "yesterday" to "ontem",
    )

    fun t(key: String): String = when (activeLang()) {
        "en" -> EN[key] ?: PT[key] ?: key
        "es" -> ES[key] ?: PT[key] ?: key
        "ja" -> JA_KEYS[key] ?: EN[key] ?: PT[key] ?: key
        else -> PT[key] ?: key
    }
}

fun tr(key: String): String = I18n.t(key)
