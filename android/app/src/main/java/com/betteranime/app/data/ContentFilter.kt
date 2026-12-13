package com.betteranime.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Normalizer
import java.util.Locale

/**
 * Filtro de Ecchi (DESLIGADO: ENABLED = false). Com ele desligado o app mostra todo o catálogo,
 * e a classificação etária e o público-alvo no Google Play precisam refletir isso.
 * Quando ligado: o app não mostra obras do gênero Ecchi.
 * A lista vem da própria API (?genre=Ecchi), fica guardada no aparelho e é renovada a cada 12 h.
 * Filtra listas, busca, Home, calendário, gêneros, detalhes e reprodução.
 */
object ContentFilter {
    /** false = nenhum conteúdo é bloqueado. */
    const val ENABLED = false
    const val BLOCKED_GENRE = "Ecchi"
    private const val PREFS = "content_filter_v1"
    private const val TTL = 12 * 60 * 60 * 1000L
    private val bases = listOf("https://api.animefire.one/animes", "https://api.animefire.one/animes/filmes")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var paths: Set<String> = emptySet()
    @Volatile private var titles: Set<String> = emptySet()
    @Volatile private var loadedAt = 0L
    /** Muda a cada lista nova: caches da interface usam como chave. */
    @Volatile var version = 0
        private set
    private var inFlight: Deferred<Boolean>? = null

    private fun fold(value: String) = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).trim().replace(Regex("\\s+"), " ")

    /** Lê a lista guardada (rápido, sem rede). Chamar no início do app. */
    fun init(context: Context) {
        if (!ENABLED || loadedAt > 0L) return
        val p = context.applicationContext.getSharedPreferences(PREFS, 0)
        paths = p.getStringSet("paths", emptySet()).orEmpty().toSet()
        titles = p.getStringSet("titles", emptySet()).orEmpty().toSet()
        loadedAt = p.getLong("time", 0L)
        version++
        if (System.currentTimeMillis() - loadedAt > TTL) refreshAsync(context)
    }

    fun allowsPath(path: String?): Boolean = !ENABLED || path == null || path !in paths
    fun allowsTitle(title: String?): Boolean = !ENABLED || title.isNullOrBlank() || fold(title) !in titles
    fun allows(ref: CatalogRef): Boolean = allowsPath(ref.path) && allowsTitle(ref.title)
    fun allowsGenres(genres: List<String>): Boolean = !ENABLED || genres.none { it.trim().equals(BLOCKED_GENRE, true) }
    fun visibleGenres(genres: List<String>): List<String> =
        if (!ENABLED) genres else genres.filterNot { it.trim().equals(BLOCKED_GENRE, true) }

    /** Garante que a lista exista antes de mostrar o catálogo (primeira abertura espera até 8 s). */
    suspend fun ensure(context: Context) {
        if (!ENABLED) return
        init(context)
        if (paths.isNotEmpty()) { if (System.currentTimeMillis() - loadedAt > TTL) refreshAsync(context); return }
        withTimeoutOrNull(8_000L) { job(context).await() }
    }

    private fun refreshAsync(context: Context) { job(context) }

    private fun job(context: Context): Deferred<Boolean> = synchronized(this) {
        inFlight?.takeIf { it.isActive } ?: scope.async { fetch(context.applicationContext) }.also { inFlight = it }
    }

    private suspend fun page(base: String, page: Int): SearchPage? {
        val raw = MetadataHttp.request("$base?genre=$BLOCKED_GENRE&page=$page", fresh = true).body ?: return null
        return SearchApiSource.normalize(raw, null, page, base, applyFilter = false)
    }

    /** Só troca a lista quando todas as páginas chegaram: lista parcial deixaria obras passarem. */
    private suspend fun fetch(context: Context): Boolean = runCatching {
        val all = coroutineScope {
            bases.map { base ->
                async {
                    val first = page(base, 1) ?: error("sem resposta")
                    val last = if (first.nextPage == null) 1 else firstPageLast(base)
                    val rest = (2..last).map { n -> async { page(base, n) ?: error("página $n") } }.awaitAll()
                    (listOf(first) + rest).flatMap { it.items }
                }
            }.awaitAll().flatten()
        }
        if (all.isEmpty()) return false
        val newPaths = all.map { it.ref.path }.toSet()
        val newTitles = all.map { fold(it.ref.title) }.filter { it.isNotBlank() }.toSet()
        context.getSharedPreferences(PREFS, 0).edit()
            .putStringSet("paths", newPaths).putStringSet("titles", newTitles)
            .putLong("time", System.currentTimeMillis()).apply()
        paths = newPaths; titles = newTitles; loadedAt = System.currentTimeMillis(); version++
        true
    }.getOrDefault(false)

    /** Última página informada pela API (meta.last_page) para o gênero bloqueado. */
    private suspend fun firstPageLast(base: String): Int {
        val raw = MetadataHttp.request("$base?genre=$BLOCKED_GENRE&page=1").body ?: return 1
        return runCatching { org.json.JSONObject(raw).optJSONObject("meta")?.optInt("last_page", 1) ?: 1 }.getOrDefault(1).coerceIn(1, 60)
    }
}
