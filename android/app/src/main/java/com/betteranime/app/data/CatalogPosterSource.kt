package com.betteranime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Capas de obras; não reutiliza miniaturas de episódios nem imagens de outros títulos. */
internal object CatalogPosterSource {
    private val known = LruCache<String, String>(256)
    private val locks = Array(32) { Mutex() }
    private fun key(ref: CatalogRef) = "${ref.path}:${ref.title}"

    private fun sources(context: Context, ref: CatalogRef): List<String> =
        listOf(known.get(key(ref)).orEmpty(), ref.imageUrl,
            ScheduleSource.snapshot(context).values.flatten().firstOrNull { it.path == ref.path && it.title == ref.title }?.imageUrl.orEmpty(),
            DetailSource.snapshot(context, ref)?.imageUrl.orEmpty())
            .filter { HeroSource.imageAllowed(it) }.distinct()

    fun snapshot(context: Context, ref: CatalogRef): String =
        sources(context, ref).flatMap { listOf(it) + PosterUrls.candidates(it) }
            .firstOrNull { ArtCache.peek(it) != null }
            ?: sources(context, ref).firstOrNull().orEmpty()

    suspend fun load(context: Context, ref: CatalogRef): Bitmap? {
        if (!HeroSource.validDetailPath(ref.path)) return null
        val lock = locks[(key(ref).hashCode() and Int.MAX_VALUE) % locks.size]
        return lock.withLock {
            val attempted = mutableSetOf<String>()
            suspend fun tryPoster(url: String): Bitmap? {
                val options = (listOf(url) + PosterUrls.candidates(url))
                    .filter { HeroSource.imageAllowed(it) }.distinct()
                for (candidate in options) {
                    if (!attempted.add(candidate)) continue
                    val bitmap = ArtCache.load(context, candidate) ?: continue
                    known.put(key(ref), candidate)
                    return bitmap
                }
                return null
            }
            for (source in sources(context, ref)) {
                tryPoster(source)?.let { return@withLock it }
            }
            val poster = AnimeDetailApiSource.poster(ref) ?: return@withLock null
            tryPoster(poster)
        }
    }
}
