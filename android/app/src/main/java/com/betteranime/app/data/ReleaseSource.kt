package com.betteranime.app.data

import android.content.Context
import android.graphics.Bitmap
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

data class OnlineRelease(
    val title: String, val season: Int, val episode: Int, val language: String,
    val imageUrl: String, val detailPath: String?, val episodeId: String? = null, val episodeImageUrl: String = ""
) {
    val key: String get() = "$title/$season/$episode/$language"
}

object ReleaseSource {
    private data class Entry(
        val title: String, val season: Int, val episode: Int, val language: String, val image: String, val episodeId: String?, val episodeImageUrl: String,
        val path: String? = null
    )

    // O HTML dos lançamentos não contém classificação. Só exibe a seleção de catálogo geral.
    internal val allowed = setOf(
        "PSYREN", "Hello, I am a Witch and my Crush Wants me to Make a Love Potion!",
        "From Far Away", "Dragon Ball Super: Beerus", "Aoashi",
        "A Missão da Família Yozakura", "Blue Box", "Black Clover",
        "Diários de uma Apotecária", "Overgeared"
    )
    internal val script = """
        (() => {
          const carousel = Array.from(document.querySelectorAll('app-carousel')).find(c =>
            c.querySelector('app-carousel-header h2')?.textContent.trim().toLowerCase() === 'novos episódios');
          if (!carousel) return '';
          return JSON.stringify(Array.from(carousel.querySelectorAll('app-anime-card')).slice(0, 60).map(c => {
            const title = c.querySelector('h3')?.textContent.trim() || '';
            const meta = c.querySelector('p')?.textContent.trim() || '';
            const m = meta.match(/T\s*(\d+)\s*EP\.?\s*(\d+)\s*[•·]?\s*(.*)/i);
            return m ? { title, season: Number(m[1]), episode: Number(m[2]), language: m[3].trim(),
                         image: c.querySelector('img[alt="Poster"]')?.getAttribute('src') || '',
                         episodeImage: c.querySelector('img[appimagefallback="episode"]')?.getAttribute('src') || '' } : null;
          }).filter(Boolean));
        })()
    """.trimIndent()

    private var cache: List<OnlineRelease> = emptyList()
    private var cachedAt = 0L

    private fun parse(json: String, paths: Map<String, String>): List<Entry> = runCatching {
        val list = JSONArray(json)
        (0 until minOf(list.length(), 60)).mapNotNull { i ->
            val x = list.optJSONObject(i) ?: return@mapNotNull null
            val title = x.optString("title").trim()
            val season = x.optInt("season")
            val episode = x.optInt("episode")
            val image = x.optString("image").replace("/t/p/original/", "/t/p/w500/")
            val episodeImage = x.optString("episodeImage").replace("/t/p/original/", "/t/p/w780/")
                .takeIf { HeroSource.imageAllowed(it) }.orEmpty()
            if (season !in 1..100 || episode !in 1..10000) null
            else Entry(title, season, episode, x.optString("language").take(60),
                image.takeIf { HeroSource.imageAllowed(it) }.orEmpty(),
                x.optString("episodeId").takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,80}")) }, episodeImage,
                // Lançamento feito no painel já vem com a obra (não depende de achar o título).
                x.optString("path").takeIf { HeroSource.validDetailPath(it) })
        }.distinctBy { listOf(it.title, it.season, it.episode, it.language) }
    }.getOrDefault(emptyList())

    internal fun releases(json: String, paths: Map<String, String>): List<OnlineRelease> =
        parse(json, paths).map { OnlineRelease(it.title, it.season, it.episode, it.language, it.image, it.path ?: paths[it.title], it.episodeId, it.episodeImageUrl) }
}
