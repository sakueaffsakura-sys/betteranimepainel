package com.betteranime.app.data

import android.content.Context

/** Listagens paginadas confirmadas nos dois JSONs da API. */
internal object CatalogListApiSource {
    private const val ANIMES = "https://api.animefire.one/animes"
    private const val FILMS = "https://api.animefire.one/animes/filmes"

    suspend fun load(context: Context, films: Boolean, page: Int): SearchPage {
        if (page !in 1..1000) return SearchPage(emptyList(), null, failure = "Página inválida")
        val endpoint = if (films) FILMS else ANIMES
        val response = MetadataHttp.request("$endpoint?page=$page")
        val result = response.body?.let { SearchApiSource.normalize(it, null, page, endpoint) }
            ?: return SearchPage(emptyList(), null, failure = response.error ?: "Formato do catálogo inesperado")
        return SearchApiSource.verify(context, result)
    }
}
