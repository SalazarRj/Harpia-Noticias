package com.harpia.noticias.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.harpia.noticias.data.Api
import com.harpia.noticias.data.Article
import com.harpia.noticias.data.FinanceData
import com.harpia.noticias.data.HomeData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private fun friendly(e: Throwable): String = when (e) {
    is java.net.UnknownHostException -> "Sem conexão com a internet ou servidor não encontrado."
    is java.net.SocketTimeoutException -> "O servidor demorou para responder."
    else -> e.message ?: "Erro desconhecido"
}

class HomeState(private val scope: CoroutineScope) {
    var data by mutableStateOf<HomeData?>(Api.cachedHome())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var lat: Double? = null
    var lon: Double? = null
    var loadedForGps by mutableStateOf(com.harpia.noticias.data.Store.manualCity.value.isBlank())
    private var job: Job? = null
    private var token = 0

    fun load(onComplete: (() -> Unit)? = null) {
        job?.cancel()
        val t = ++token
        val reqLat = lat
        val reqLon = lon
        val reqIsGps = com.harpia.noticias.data.Store.manualCity.value.isBlank()
        job = scope.launch {
            loading = true
            try {
                data = Api.home(reqLat, reqLon)
                loadedForGps = reqIsGps
                error = null
                onComplete?.invoke()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendly(e)
            } finally {
                if (t == token) loading = false
            }
        }
    }
}

data class Chip(val label: String, val category: String?)

class NewsState(private val scope: CoroutineScope, val group: String?, val chips: List<Chip>) {
    var selected by mutableStateOf(chips.first())
    var query by mutableStateOf("")
    var items by mutableStateOf<List<Article>>(emptyList())
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var endReached by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var loadedOnce = false
    private var job: Job? = null
    private var token = 0

    fun select(c: Chip) {
        if (c == selected) return
        selected = c
        load()
    }

    fun search(q: String) {
        query = q
        load()
    }

    fun load() {
        job?.cancel()
        val t = ++token
        loadedOnce = true
        job = scope.launch {
            loading = true
            try {
                val list = Api.news(selected.category, if (selected.category == null) group else null, query.trim(), null)
                items = list
                endReached = list.size < 30
                error = null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendly(e)
            } finally {
                if (t == token) loading = false
            }
        }
    }

    fun loadMore() {
        if (loading || loadingMore || endReached || items.isEmpty()) return
        scope.launch {
            loadingMore = true
            try {
                val before = items.last().published
                val more = Api.news(selected.category, if (selected.category == null) group else null, query.trim(), before)
                val known = items.map { it.id }.toHashSet()
                items = items + more.filter { it.id !in known }
                endReached = more.size < 30
            } catch (_: Exception) {
                endReached = true
            } finally {
                loadingMore = false
            }
        }
    }
}

class FinanceState(private val scope: CoroutineScope) {
    var data by mutableStateOf<FinanceData?>(Api.cachedFinance())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var loadedOnce = false
    private var job: Job? = null
    private var token = 0

    fun load() {
        job?.cancel()
        val t = ++token
        loadedOnce = true
        job = scope.launch {
            loading = true
            try {
                data = Api.finance()
                error = null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendly(e)
            } finally {
                if (t == token) loading = false
            }
        }
    }
}
