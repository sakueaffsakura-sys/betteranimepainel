package com.betteranime.app.data

import android.content.Context
import com.betteranime.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray

/** Metadados de catálogo, na ordem do carrossel público "Mais curtidos". */
object PopularSource {
    private data class Entry(val title: String, val path: String, val image: String)

    // Lista revisada de obras de catálogo geral; a seção não fornece faixa etária.
    internal val allowed = setOf(
        "Overgeared", "Black Clover", "That Time I Got Reincarnated as a Slime",
        "Diários de uma Apotecária", "TSUKIMICHI -Moonlit Fantasy-", "One Piece"
    )
    internal val script = """
        (() => {
          const carousel = Array.from(document.querySelectorAll('app-carousel')).find(c =>
            c.querySelector('app-carousel-header h2')?.textContent.trim().toLowerCase() === 'mais curtidos');
          if (!carousel) return '';
          return JSON.stringify(Array.from(carousel.querySelectorAll('app-anime-card')).slice(0, 60).map(c => ({
            title: c.querySelector('h3')?.textContent.trim() || '',
            path: c.querySelector('a[href^="/anime/"]')?.getAttribute('href') || '',
            image: c.querySelector('img[alt="Poster"]')?.getAttribute('src') || ''
          })).filter(x => x.title && x.path && x.image));
        })()
    """.trimIndent()
    private var cache: List<HeroBanner> = emptyList()
    private var cachedAt = 0L

    private fun parse(json: String): List<Entry> = runCatching {
        val list = JSONArray(json)
        (0 until minOf(list.length(), 60)).mapNotNull { i ->
            val x = list.optJSONObject(i) ?: return@mapNotNull null
            val title = x.optString("title").trim()
            val path = x.optString("path")
            val image = x.optString("image").replace("/t/p/original/", "/t/p/w500/")
            if (!HeroSource.validDetailPath(path) || !HeroSource.imageAllowed(image)) null
            else Entry(title, path, image)
        }.distinctBy { it.path }
    }.getOrDefault(emptyList())

    internal fun banners(json: String): List<HeroBanner> = parse(json).map {
        HeroBanner(it.title, "", it.image, it.path)
    }
}
