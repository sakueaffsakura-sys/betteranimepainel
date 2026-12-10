package com.betteranime.app.data

import android.content.Context
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject

/** Imagens dos cards de episódios, separadas das capas gerais do catálogo. */
object EpisodeArtworkSource {
    private val requests = Semaphore(3)

    private fun find(raw: String?, ref: CatalogRef, season: Int, episode: Int): String = runCatching {
        val obj = JSONObject(raw ?: return "")
        if (!obj.optString("title").trim().equals(ref.title, true) || obj.optInt("season") != season) return ""
        val age = obj.optString("age")
        val episodes = obj.optJSONArray("episodes") ?: return ""
        (0 until minOf(episodes.length(), 1000)).firstNotNullOfOrNull { index ->
            val item = episodes.optJSONObject(index) ?: return@firstNotNullOfOrNull null
            if (item.optInt("number") != episode) return@firstNotNullOfOrNull null
            val image = item.optString("image").replace("/t/p/original/", "/t/p/w780/")
            image.takeIf { HeroSource.imageAllowed(it) }
        }.orEmpty()
    }.getOrDefault("")

    private fun key(ref: CatalogRef, season: Int) = "${ref.path}:$season"

    private fun fromDetail(detail: CatalogDetail?, episode: Int, episodeId: String?): String =
        detail?.episodes?.firstOrNull { it.number == episode &&
            (episodeId == null || it.episodeId == null || it.episodeId == episodeId) }
            ?.imageUrl.orEmpty().takeIf { HeroSource.imageAllowed(it) }.orEmpty()

    fun snapshot(context: Context, ref: CatalogRef, season: Int, episode: Int, episodeId: String? = null): String {
        val detail = DetailSource.snapshot(context, ref, season)
        val image = fromDetail(detail, episode, episodeId)
        if (image.isNotBlank()) return image
        if (episodeId != null && detail?.episodes?.any { it.number == episode && it.episodeId != null && it.episodeId != episodeId } == true) return ""
        val prefs = context.getSharedPreferences("episode_artwork_v28", 0)
        return find(prefs.getString(key(ref, season), null), ref, season, episode)
    }

    /** Algumas respostas de episódio trazem a miniatura apenas em nextEpisode. */
    private suspend fun fromNeighbor(detail: CatalogDetail?, ref: CatalogRef, season: Int, number: Int, episodeId: String?): String {
        if (detail == null || detail.season != season) return ""
        val target = detail.episodes.firstOrNull { it.number == number && it.season == season } ?: return ""
        val id = target.episodeId ?: episodeId ?: return ""
        if (episodeId != null && target.episodeId != null && episodeId != target.episodeId) return ""
        val previous = detail.episodes.firstOrNull { it.number == number - 1 && it.season == season } ?: return ""
        val previousId = previous.episodeId ?: return ""
        if (!previousId.matches(Regex("[A-Za-z0-9_-]{1,80}"))) return ""
        val raw = MetadataHttp.get("https://api.animefire.one/episode/$previousId?v=3") ?: return ""
        return runCatching {
            val data = JSONObject(raw).optJSONObject("data") ?: return ""
            val anime = data.optJSONObject("anime") ?: return ""
            val title = anime.optJSONObject("titles")?.optString("BR").orEmpty()
            if (data.optString("id") != previousId || data.optInt("season") != season ||
                data.optInt("number") != previous.number || "/anime/" + anime.optString("id") != ref.path ||
                !title.equals(ref.title, true)) return ""
            val next = data.optJSONObject("nextEpisode") ?: return ""
            if (next.optString("id") != id || next.optInt("season") != season || next.optInt("number") != number) return ""
            next.optString("still_src").replace("/t/p/original/", "/t/p/w780/")
                .takeIf { HeroSource.imageAllowed(it) }.orEmpty()
        }.getOrDefault("")
    }

    suspend fun load(context: Context, ref: CatalogRef, season: Int, episode: Int, episodeId: String? = null): String {
        if (!HeroSource.validDetailPath(ref.path) || season !in 1..100 || episode !in 1..10000) return ""
        snapshot(context, ref, season, episode, episodeId).takeIf { it.isNotBlank() }?.let { return it }
        return requests.withPermit {
            snapshot(context, ref, season, episode, episodeId).takeIf { it.isNotBlank() }?.let { return@withPermit it }
            val detail = DetailSource.load(context, ref, season, artworkEpisode = episode, artworkEpisodeId = episodeId)
            fromDetail(detail, episode, episodeId).ifBlank {
                fromNeighbor(detail, ref, season, episode, episodeId)
            }
        }
    }
}
