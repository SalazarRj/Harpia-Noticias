package com.harpia.noticias.ui

/*
 * v0.17 — Tradução da interface inteira.
 * Os textos ficam escritos em português no código e passam por tl("...").
 * Em inglês, espanhol ou japonês, o texto é trocado pela tradução do dicionário (UiDictionary.kt);
 * o que não estiver no dicionário continua em português (nunca quebra a tela).
 * O idioma segue o Perfil ou, em "Idioma do celular", o idioma do aparelho.
 */
fun tl(pt: String): String = when (I18n.activeLang()) {
    "en" -> UiDictionary.EN[pt] ?: pt
    "es" -> UiDictionary.ES[pt] ?: pt
    "ja" -> UiDictionary.JA[pt] ?: UiDictionary.EN[pt] ?: pt
    else -> pt
}

/** Igual a tl(), com valores no meio: tf("%d fontes", 3). */
fun tf(pt: String, vararg args: Any?): String = runCatching { String.format(I18n.locale(), tl(pt), *args) }.getOrDefault(pt)

/** Status dos jogos vindos do servidor ("Hoje · 21:30", "Encerrado", "Intervalo"...). */
fun localizeStatus(s: String): String =
    if (I18n.activeLang() == "pt") s else s.split(" · ").joinToString(" · ") { part -> tl(part) }
