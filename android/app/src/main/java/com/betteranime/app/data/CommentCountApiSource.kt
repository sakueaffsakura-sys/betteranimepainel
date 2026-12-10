package com.betteranime.app.data

import org.json.JSONObject
import org.json.JSONTokener

/** Consulta somente o total público de comentários do episódio. */
internal object CommentCountApiSource {
    private const val BASE = "https://api.animefire.one/comments/episode/"
    private val idPattern = Regex("[A-Za-z0-9_-]{1,80}")

    private fun count(value: Any?): Int? {
        val number = when (value) {
            is Number -> value.toString().toLongOrNull()
            is String -> value.toLongOrNull()
            else -> null
        } ?: return null
        return number.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt()
    }

    internal fun parse(raw: String): Int? = runCatching {
        val root = JSONTokener(raw).nextValue()
        if (root is JSONObject) {
            val data = root.opt("data")
            count(root.opt("count")) ?: count(data) ?: (data as? JSONObject)?.let { count(it.opt("count")) }
        } else count(root)
    }.getOrNull()

    suspend fun load(episodeId: String?): Int? {
        if (episodeId == null || !idPattern.matches(episodeId)) return null
        return MetadataHttp.get(BASE + episodeId + "/count?v=3")?.let { parse(it) }
    }
}
