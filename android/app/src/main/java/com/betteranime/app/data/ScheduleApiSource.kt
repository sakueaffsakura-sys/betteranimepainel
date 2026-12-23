package com.betteranime.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.net.URI

internal object ScheduleApiSource {
    /** Converte a programação publicada; só inclui as rotas já revisadas do catálogo. */
    internal fun normalize(raw: String, approved: Map<String, String>): String? = runCatching {
        val rows = JSONObject(raw).optJSONObject("data")?.optJSONArray("animes") ?: return null
        val days = (0..6).associateWith { JSONArray() }
        val seen = mutableSetOf<Pair<Int, String>>()
        for (i in 0 until minOf(rows.length(), 1000)) {
            val anime = rows.optJSONObject(i) ?: continue
            val title = anime.optJSONObject("titles")?.optString("BR").orEmpty().trim()
            val path = "/anime/" + anime.optString("id")
            if (approved[title] != path || !HeroSource.validDetailPath(path)) continue
            val next = anime.optJSONObject("next_air")
            val date = next?.optString("date").orEmpty()
            val time = next?.optString("time").orEmpty().take(5)
            val day = runCatching { LocalDate.parse(date).dayOfWeek.value % 7 }.getOrNull() ?: continue
            val poster = PosterUrls.preferred(anime)
            if (seen.add(day to path)) days.getValue(day).put(
                JSONObject().put("title", title).put("path", path).put("poster", poster)
                    .put("time", time).put("new", next?.optBoolean("is_new_season", false) ?: false)
            )
        }
        if (seen.isEmpty()) return null
        JSONArray((0..6).map { day -> JSONObject().put("day", day).put("entries", days.getValue(day)) }).toString()
    }.getOrNull()

    /** Aceita somente rotas públicas de programação, sem parâmetros pessoais. */
    internal fun validEndpoint(endpoint: String): Boolean = runCatching {
        val uri = URI(endpoint)
        uri.scheme == "https" && uri.host == "api.animefire.one" &&
            uri.userInfo == null && uri.port in setOf(-1, 443) && uri.fragment == null &&
            uri.path == "/animes/lancamentos" && uri.rawQuery == "v=3"
    }.getOrDefault(false)

    suspend fun load(endpoint: String, approved: Map<String, String>): String? {
        if (!validEndpoint(endpoint)) return null
        return MetadataHttp.get(endpoint)?.let { normalize(it, approved) }
    }
}
