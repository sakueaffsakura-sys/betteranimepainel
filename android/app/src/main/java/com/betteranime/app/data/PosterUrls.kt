package com.betteranime.app.data

import org.json.JSONObject

/** Variantes TMDB da mesma imagem; nunca usa a capa de uma obra diferente. */
internal object PosterUrls {
    private val pattern = Regex("https://image\\.tmdb\\.org/t/p/(?:original|w[0-9]{2,4})/([A-Za-z0-9_-]+\\.(?:jpg|jpeg|png|webp))")

    private fun file(url: String): String? = pattern.matchEntire(url.trim())?.groupValues?.get(1)

    /** Mesma imagem do TMDB em tamanho de tela de celular (w780): a "original" chega a vários MB. */
    fun sized(url: String): String = url.trim().replace("https://image.tmdb.org/t/p/original/", "https://image.tmdb.org/t/p/w780/")

    fun candidates(url: String): List<String> {
        val name = file(url) ?: return emptyList()
        return (listOf("w500", "w342", "w185", "original").map {
            "https://image.tmdb.org/t/p/$it/$name"
        } + url.trim()).distinct()
    }

    fun preferred(item: JSONObject): String {
        val original = item.optString("poster_src").trim()
        val srcset = item.optString("poster_srcset").split(',').map {
            it.trim().substringBefore(' ')
        }.filter { file(it) != null }
        // Se poster_src existe, não aceita variantes com outro nome de arquivo.
        val name = file(original) ?: srcset.firstOrNull()?.let { file(it) } ?: return ""
        val same = srcset.filter { file(it) == name }
        return same.firstOrNull { "/w500/" in it }
            ?: same.firstOrNull { "/w342/" in it }
            ?: same.firstOrNull { "/w185/" in it }
            ?: candidates(original.takeIf { file(it) != null } ?: same.firstOrNull().orEmpty()).firstOrNull()
            ?: same.firstOrNull().orEmpty()
    }
}
