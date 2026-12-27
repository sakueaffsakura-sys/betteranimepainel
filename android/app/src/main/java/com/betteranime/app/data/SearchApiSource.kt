package com.betteranime.app.data

import android.content.Context
import com.betteranime.app.R
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject

internal data class SearchHit(val ref: CatalogRef, val audio: String = "", val year: String = "")
internal data class SearchPage(
    val items: List<SearchHit>, val nextPage: Int?, val incomplete: Boolean = false,
    val failure: String? = null, val receivedCount: Int = items.size, val ignoredCount: Int = 0,
    val restrictedCount: Int = 0,
    /** Gêneros que a API aceita no filtro (meta.genres). */
    val genres: List<String> = emptyList()
)

internal object SearchApiSource {
    private const val ENDPOINT = "https://api.animefire.one/animes/pesquisar"
    private val checks = Semaphore(4)
    private val ratings = android.util.LruCache<String, Pair<Long, Int>>(200)
    private const val RATING_TTL = 10 * 60 * 1000L

    fun approved(context: Context): List<CatalogRef> =
        (HomeCatalog.entries(context) + HomeCatalog.approvedRoutes(context).map { (title, path) ->
            CatalogRef(title, path)
        }).distinctBy { it.path }

    private val marks = Regex("\\p{M}+")
    private val spaces = Regex("\\s+")
    private fun folded(value: String) = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(marks, "").lowercase(Locale.ROOT).trim().replace(spaces, " ")
    /** Título "dobrado" (sem acento, minúsculo) para comparar na pesquisa sem refazer a cada letra. */
    fun fold(value: String) = folded(value)

    fun matches(title: String, query: String): Boolean =
        query.isNotBlank() && folded(title).contains(folded(query))

    private fun samePath(actual: String, expected: String): Boolean {
        val a = runCatching { java.net.URI(actual.trim()).path }.getOrNull()?.trimEnd('/')
        val e = runCatching { java.net.URI(expected).path }.getOrNull()?.trimEnd('/')
        return !a.isNullOrEmpty() && a == e
    }

    /** Analisa o envelope sem apresentar candidatos não verificados na interface. */
    internal fun normalize(raw: String, query: String?, page: Int, expectedPath: String? = null, applyFilter: Boolean = true): SearchPage? = runCatching {
        val root = JSONObject(raw)
        val data = root.optJSONArray("data") ?: return null
        val meta = root.optJSONObject("meta") ?: return null
        if (meta.optInt("current_page") != page) return null
        if (expectedPath != null && !samePath(meta.optString("path"), expectedPath)) return null
        val items = (0 until data.length()).mapNotNull { i ->
            val item = data.optJSONObject(i) ?: return@mapNotNull null
            val titles = item.optJSONObject("titles") ?: return@mapNotNull null
            val title = listOf("BR", "US", "JP").firstNotNullOfOrNull { lang ->
                titles.optString(lang).trim().takeIf { !titles.isNull(lang) && it.isNotBlank() && it.length <= 300 }
            }.orEmpty()
            if (item.isNull("id")) return@mapNotNull null
            val path = "/anime/" + item.optString("id")
            if (title.isBlank() || title.length > 300 || !HeroSource.validDetailPath(path)) return@mapNotNull null
            if (query != null && !listOf("BR", "JP", "US").any { !titles.isNull(it) && matches(titles.optString(it), query) }) return@mapNotNull null
            val image = PosterUrls.preferred(item)
            val audio = item.optString("audio").takeIf { it in setOf("Dublado", "Legendado", "Dublado & Legendado") }.orEmpty()
            val year = item.optString("published_at").take(4).takeIf { it.matches(Regex("[0-9]{4}")) }.orEmpty()
            val ref = CatalogRef(title, path, imageUrl = image)
            if (applyFilter && !ContentFilter.allows(ref)) return@mapNotNull null
            AudioLabels.remember(path, audio)
            SearchHit(ref, audio, year)
        }.distinctBy { it.ref.path }
        val last = meta.optInt("last_page", page)
        val genreArray = meta.optJSONArray("genres")
        val genres = (0 until minOf(genreArray?.length() ?: 0, 80)).mapNotNull { i ->
            genreArray?.optString(i)?.trim()?.takeIf { it.isNotBlank() && it.length <= 40 }
        }.distinct().let { if (applyFilter) ContentFilter.visibleGenres(it) else it }
        SearchPage(items, (page + 1).takeIf { page < last && page < (if (query != null) 100 else 1000) },
            receivedCount = data.length(), ignoredCount = (data.length() - items.size).coerceAtLeast(0), genres = genres)
    }.getOrNull()

    fun configured(context: Context): Boolean =
        context.getString(R.string.search_api_query_parameter) == "q"

    private suspend fun rating(context: Context, ref: CatalogRef): Int? {
        DetailSource.snapshot(context, ref)?.let { return it.age }
        val key = "${ref.path}:${ref.title}"
        return checks.withPermit {
            val now = System.currentTimeMillis()
            ratings.get(key)?.takeIf { now - it.first < RATING_TTL }?.let { return@withPermit it.second }
            AnimeDetailApiSource.rating(ref)?.also { ratings.put(key, now to it) }
        }
    }

    /** Primeira página exatamente como a requisição GET observada no navegador. */
    internal fun requestUrl(query: String, page: Int): String {
        val term = URLEncoder.encode(query.trim(), "UTF-8")
        val suffix = if (page == 1) "" else "&page=$page"
        return "$ENDPOINT?q=$term&v=3$suffix"
    }

    suspend fun load(context: Context, query: String, page: Int = 1): SearchPage? {
        if (!configured(context) || query.trim().length !in 1..300 || page !in 1..100) return null
        val response = MetadataHttp.request(requestUrl(query, page))
        // Obras próprias do painel entram no começo da primeira página.
        val custom = if (page == 1) runCatching { CustomCatalog.search(query) }.getOrDefault(emptyList()) else emptyList()
        val result = response.body?.let { normalize(it, query, page, ENDPOINT) }
            ?: return if (custom.isNotEmpty()) verify(context, SearchPage(custom, null))
                else SearchPage(emptyList(), null, failure = response.error ?: "Formato da pesquisa inesperado")
        return verify(context, if (custom.isEmpty()) result else result.copy(items = (custom + result.items).distinctBy { it.ref.path }))
    }

    /** Classificação 12+: tira as obras do gênero bloqueado (lista garantida antes de exibir). */
    internal suspend fun verify(context: Context, result: SearchPage): SearchPage {
        ContentFilter.ensure(context)
        val kept = result.items.filter { ContentFilter.allows(it.ref) }
        return result.copy(items = kept, restrictedCount = result.restrictedCount + (result.items.size - kept.size),
            genres = ContentFilter.visibleGenres(result.genres))
    }
}
