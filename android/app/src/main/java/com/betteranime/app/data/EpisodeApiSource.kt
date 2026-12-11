package com.betteranime.app.data

import android.net.Uri
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

internal data class EpisodeStream(
    val language: String,
    val uri: Uri,
    val qualities: List<String>,
    val hls: Boolean,
    /** Trecho da abertura em milissegundos (início..fim), quando a API informa nos "chapters". */
    val intro: LongRange? = null
)

internal data class EpisodeLookup(val data: EpisodeMetadata? = null, val error: String? = null, val ageSeconds: Long? = null)

internal data class EpisodeMetadata(
    val title: String,
    val streams: List<EpisodeStream>,
    val nextEpisode: CatalogEpisode?
)

/** Resposta dinâmica da API de episódio, validada contra a obra e a temporada. */
internal object EpisodeApiSource {
    private const val BASE = "https://api.animefire.one/episode/"
    private const val TTL = 15_000L
    private val idPattern = Regex("[A-Za-z0-9_-]{1,80}")
    private val qualityPattern = Regex("[1-9][0-9]{2,3}p(?:-x264)?")
    private data class Cached(val timestamp: Long, val result: EpisodeLookup)
    private val cache = ConcurrentHashMap<String, Cached>()
    private val request = Mutex()

    internal fun parse(raw: String, ref: CatalogRef, id: String, season: Int, number: Int): EpisodeMetadata? = runCatching {
        val item = JSONObject(raw).optJSONObject("data") ?: return null
        val anime = item.optJSONObject("anime") ?: return null
        val titles = anime.optJSONObject("titles")
        val titleMatches = listOf("BR", "JP", "US").any { lang ->
            val value = titles?.optString(lang).orEmpty()
            value.isNotBlank() && AnimeDetailApiSource.sameTitle(value, ref.title)
        }
        if (item.optString("id") != id || "/anime/" + anime.optString("id") != ref.path ||
            !titleMatches || item.optInt("season") != season || item.optInt("number") != number)
            return null
        val list = item.optJSONArray("streams") ?: return null
        val streams = (0 until minOf(list.length(), 30)).mapNotNull { i ->
            val stream = list.optJSONObject(i) ?: return@mapNotNull null
            if (stream.optBoolean("is_offline", true)) return@mapNotNull null
            val label = when (stream.optString("audio").lowercase().trim()) {
                "legendado" -> "Legendado"
                "dublado" -> "Dublado"
                "original" -> "Original"
                else -> return@mapNotNull null
            }
            val uri = Uri.parse(stream.optString("url"))
            if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null ||
                uri.port !in setOf(-1, 443)) return@mapNotNull null
            val qualityArray = stream.optJSONArray("qualities")
            val qualities = (0 until minOf(qualityArray?.length() ?: 0, 30))
                .mapNotNull { qualityArray?.optString(it)?.takeIf { q -> qualityPattern.matches(q) } }.distinct()
            // Respeita o formato explícito quando o serviço o fornece.
            // Não interpreta imagens nem modifica URLs de mídia.
            val format = stream.optString("mime_type").ifBlank { stream.optString("content_type") }
                .ifBlank { stream.optString("format") }.substringBefore(';').trim().lowercase()
            val hls = when (format) {
                "hls", "application/vnd.apple.mpegurl", "application/x-mpegurl", "audio/mpegurl" -> true
                "mp4", "video/mp4" -> false
                "" -> !uri.path.orEmpty().endsWith(".mp4", true)
                else -> return@mapNotNull null
            }
            EpisodeStream(label, uri, qualities, hls, IntroMarkers.find(stream.optJSONArray("chapters")))
        }
        val next = item.optJSONObject("nextEpisode")?.let { ep ->
            val nextId = ep.optString("id")
            val nextSeason = ep.optInt("season")
            val nextNumber = ep.optInt("number")
            if (!idPattern.matches(nextId) || nextSeason !in 1..100 || nextNumber !in 1..10000) null
            else CatalogEpisode(nextNumber, ep.optString("title").take(180), ep.optString("audio").take(60),
                nextSeason, nextId, ep.optString("still_src").takeIf { HeroSource.imageAllowed(it) }.orEmpty())
        }
        EpisodeMetadata(item.optString("title").take(180), streams, next)
    }.getOrNull()

    suspend fun load(ref: CatalogRef, id: String, season: Int, number: Int, force: Boolean = false): EpisodeLookup {
        if (!idPattern.matches(id) || !HeroSource.validDetailPath(ref.path) ||
            season !in 1..100 || number !in 1..10000) return EpisodeLookup(error = "Identificação inválida")
        val key = "${ref.path}:$season:$number:$id"
        return request.withLock {
            val now = System.currentTimeMillis()
            cache.entries.removeAll { now - it.value.timestamp >= TTL }
            if (force) cache.remove(key) else cache[key]?.let { return@withLock it.result }
            val response = MetadataHttp.request(BASE + id + "?v=3", fresh = force)
            val raw = response.body ?: return@withLock EpisodeLookup(error = response.error ?: "API indisponível")
            val data = parse(raw, ref, id, season, number)
                ?: return@withLock EpisodeLookup(error = "Formato ou identificação divergente", ageSeconds = response.ageSeconds)
            val result = EpisodeLookup(data, ageSeconds = response.ageSeconds)
            cache[key] = Cached(System.currentTimeMillis(), result)
            result
        }
    }
}

/**
 * Lê a abertura nos "chapters" do stream. Aceita formatos comuns: título/nome/tipo ("Abertura", "Opening",
 * "OP", "Intro") e início/fim em segundos, milissegundos ou "mm:ss". Sem fim informado, usa o início do
 * capítulo seguinte. Descarta marcadores incoerentes (fim antes do início, abertura maior que 4 min).
 */
internal object IntroMarkers {
    private val introName = Regex("(?i)(abertura|opening|\\bop\\b|intro)")

    private fun ms(o: org.json.JSONObject, keys: List<String>): Long? {
        for (k in keys) {
            if (!o.has(k) || o.isNull(k)) continue
            val v = o.opt(k)
            val n: Double? = when (v) {
                is Number -> v.toDouble()
                is String -> v.trim().let { t ->
                    if (':' in t) t.split(':').fold(0.0) { acc, part -> acc * 60 + (part.toDoubleOrNull() ?: return@let null) }
                    else t.toDoubleOrNull()
                }
                else -> null
            }
            if (n != null && n >= 0) return if (n > 20_000) n.toLong() else (n * 1000).toLong()
        }
        return null
    }

    fun find(chapters: org.json.JSONArray?): LongRange? = runCatching {
        if (chapters == null || chapters.length() == 0) return null
        data class Ch(val name: String, val start: Long, val end: Long?)
        val list = (0 until minOf(chapters.length(), 50)).mapNotNull { i ->
            val o = chapters.optJSONObject(i) ?: return@mapNotNull null
            val name = listOf("title", "name", "type", "label", "kind").firstNotNullOfOrNull { o.optString(it).takeIf { s -> s.isNotBlank() } }.orEmpty()
            val start = ms(o, listOf("start", "start_time", "startTime", "from", "begin", "time")) ?: return@mapNotNull null
            Ch(name, start, ms(o, listOf("end", "end_time", "endTime", "to", "finish", "stop")))
        }.sortedBy { it.start }
        val idx = list.indexOfFirst { introName.containsMatchIn(it.name) }
        if (idx < 0) return null
        val c = list[idx]
        val end = c.end ?: list.getOrNull(idx + 1)?.start ?: return null
        if (end <= c.start || end - c.start > 240_000 || end - c.start < 5_000) return null
        c.start..end
    }.getOrNull()
}
