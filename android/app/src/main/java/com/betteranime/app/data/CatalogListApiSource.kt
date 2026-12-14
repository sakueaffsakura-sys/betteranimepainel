package com.betteranime.app.data

import android.content.Context

/** Listagens paginadas confirmadas nos dois JSONs da API. */
internal object CatalogListApiSource {
    private const val ANIMES = "https://api.animefire.one/animes"
    private const val FILMS = "https://api.animefire.one/animes/filmes"

    /** [genre]: filtro feito pela própria API (?genre=Ação), com paginação normal. */
    suspend fun load(context: Context, films: Boolean, page: Int, genre: String? = null): SearchPage {
        if (page !in 1..1000) return SearchPage(emptyList(), null, failure = "Página inválida")
        val endpoint = if (films) FILMS else ANIMES
        val filter = genre?.takeIf { it.isNotBlank() }?.let { "genre=" + java.net.URLEncoder.encode(it, "UTF-8") + "&" }.orEmpty()
        val response = MetadataHttp.request("$endpoint?${filter}page=$page")
        // Obras próprias do painel (aba Catálogo) entram no começo da primeira página.
        val custom = if (page == 1) runCatching { CustomCatalog.list(films, genre) }.getOrDefault(emptyList()) else emptyList()
        val result = response.body?.let { SearchApiSource.normalize(it, null, page, endpoint) }
            ?: return if (custom.isNotEmpty()) SearchApiSource.verify(context, SearchPage(custom, null))
                else SearchPage(emptyList(), null, failure = response.error ?: "Formato do catálogo inesperado")
        return SearchApiSource.verify(context, if (custom.isEmpty()) result else result.copy(items = (custom + result.items).distinctBy { it.ref.path }))
    }
}
