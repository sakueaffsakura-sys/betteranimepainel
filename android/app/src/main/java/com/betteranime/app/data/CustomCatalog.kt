package com.betteranime.app.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Obras próprias cadastradas no painel (aba Catálogo), para animes e filmes que a API não tem.
 * Ficam no Supabase; os detalhes vêm da função anime-api no mesmo formato da API, e os episódios
 * são os players cadastrados (episode_media), que o player já junta pelo anime, temporada e episódio.
 */
internal object CustomCatalog {
    const val EDGE = "https://rexhwwqjmblsmwfyfnwo.supabase.co/functions/v1/anime-api"
    private val pathPattern = Regex("/anime/ba_[a-z0-9]{9}")
    private const val TTL = 5 * 60 * 1000L

    fun isCustom(path: String?): Boolean = path != null && pathPattern.matches(path)

    /** Detalhes: obra própria pela função do Supabase; as demais direto na API. */
    fun detailUrl(path: String, apiBase: String): String = if (isCustom(path)) "$EDGE?path=$path" else "$apiBase$path?v=3"

    data class Work(val ref: CatalogRef, val alt: String, val movie: Boolean, val audio: String, val year: String, val genres: List<String>)

    @Volatile private var cache: Pair<Long, List<Work>>? = null
    private val lock = Mutex()

    suspend fun works(): List<Work> = lock.withLock {
        val now = System.currentTimeMillis()
        cache?.takeIf { now - it.first < TTL }?.let { return@withLock it.second }
        val arr = Cloud.customAnimes() ?: return@withLock cache?.second.orEmpty()
        val list = (0 until minOf(arr.length(), 300)).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val path = "/anime/" + o.optString("id")
            val title = o.optString("title").trim().take(200)
            if (!isCustom(path) || title.isBlank()) return@mapNotNull null
            val poster = o.optString("poster_url").takeIf { it.startsWith("https://") }.orEmpty()
            val genres = o.optJSONArray("genres")
            Work(
                CatalogRef(title, path, imageUrl = poster),
                alt = o.optString("title_alt").trim().take(200),
                movie = o.optString("format") == "movie",
                audio = o.optString("audio").takeIf { it in setOf("Dublado", "Legendado", "Dublado & Legendado") }.orEmpty(),
                year = o.optInt("year", 0).takeIf { it in 1900..2100 }?.toString().orEmpty(),
                genres = (0 until minOf(genres?.length() ?: 0, 12)).mapNotNull { genres?.optString(it)?.trim()?.takeIf { g -> g.isNotBlank() } },
            )
        }
        list.forEach { AudioLabels.remember(it.ref.path, it.audio) }
        cache = now to list
        list
    }

    private fun Work.hit() = SearchHit(ref, audio, year)

    /** Obras próprias cujo título (ou título alternativo) contém a busca. */
    suspend fun search(query: String): List<SearchHit> = works().filter {
        ContentFilter.allows(it.ref) &&
            (SearchApiSource.matches(it.ref.title, query) || (it.alt.isNotBlank() && SearchApiSource.matches(it.alt, query)))
    }.map { it.hit() }

    /** Obras próprias da lista de Animes ou de Filmes, respeitando o gênero escolhido. */
    suspend fun list(films: Boolean, genre: String?): List<SearchHit> = works().filter {
        it.movie == films && ContentFilter.allows(it.ref) &&
            (genre.isNullOrBlank() || it.genres.any { g -> g.equals(genre.trim(), ignoreCase = true) })
    }.map { it.hit() }
}
