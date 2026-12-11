package com.betteranime.app.data

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject

/** API pública de metadados. Não envia credenciais, não extrai streams e não altera o catálogo permitido. */
object HomeApiSource {
    private const val ENDPOINT = "https://api.animefire.one/home?v=3"
    private val idPattern = Regex("[A-Za-z0-9_-]{1,80}")

    private fun title(item: JSONObject) = item.optJSONObject("titles")?.optString("BR").orEmpty().trim()
    private fun items(array: JSONArray?, limit: Int): List<JSONObject> =
        (0 until minOf(array?.length() ?: 0, limit)).mapNotNull { array?.optJSONObject(it) }

    /** Normaliza somente os três blocos já utilizados na Home, no formato do cache existente. */
    internal fun normalize(raw: String, approvedPaths: Map<String, String>): JSONObject? = runCatching {
        val data = JSONObject(raw).optJSONObject("data") ?: return null
        val carousel = items(data.optJSONArray("carousels"), 100)
        fun rows(key: String) = items(carousel.firstOrNull { it.optString("key") == key }?.optJSONArray("items"), 60)
        fun path(item: JSONObject): String? {
            val id = item.optString("id")
            return if (idPattern.matches(id)) "/anime/$id" else null
        }
        val hero = items(data.optJSONObject("hero")?.optJSONArray("items"), 10).mapNotNull { item ->
            val name = title(item).ifBlank { item.optJSONObject("titles")?.optString("JP").orEmpty().trim() }
            val route = path(item) ?: return@mapNotNull null
            if (name.isBlank()) return@mapNotNull null
            // Sem backdrop válido, usa o pôster (antes o destaque inteiro sumia e o banner ficava vazio).
            val image = item.optString("backdrop_src").takeIf { HeroSource.imageAllowed(it) }
                ?: PosterUrls.preferred(item).takeIf { HeroSource.imageAllowed(it) } ?: return@mapNotNull null
            JSONObject().put("title", name).put("path", route).put("image", image)
                .put("alternative", item.optJSONObject("titles")?.optString("JP").orEmpty())
        }
        val popular = rows("most-liked").mapNotNull { item ->
            val name = title(item)
            val route = path(item) ?: return@mapNotNull null
            val image = PosterUrls.preferred(item)
            if (!HeroSource.imageAllowed(image)) return@mapNotNull null
            JSONObject().put("title", name).put("path", route).put("image", image)
        }
        val releases = rows("new-episodes").mapNotNull { item ->
            val name = title(item)
            val id = item.optString("id")
            val image = PosterUrls.preferred(item)
            val season = item.optInt("season")
            val episode = item.optInt("number")
            if (!idPattern.matches(id) ||
                season !in 1..100 || episode !in 1..10000) return@mapNotNull null
            JSONObject().put("title", name).put("season", season).put("episode", episode)
                .put("language", item.optString("audio")).put("image", image.takeIf { HeroSource.imageAllowed(it) }.orEmpty()).put("episodeId", id)
                .put("episodeImage", item.optString("still_src").takeIf { HeroSource.imageAllowed(it) }.orEmpty())
        }
        JSONObject().put("hero", JSONArray(hero).toString())
            .put("popular", JSONArray(popular).toString()).put("releases", JSONArray(releases).toString())
            .put("releaseFeedEmpty", carousel.firstOrNull { it.optString("key") == "new-episodes" }
                ?.optJSONArray("items")?.length() == 0)
    }.getOrNull()

    /** Relaciona lançamentos às obras da própria Home. Só publica as novas rotas com classificação confirmada. */
    private fun missingRoutes(raw: String, approved: Map<String, String>): List<CatalogRef> = runCatching {
        val data = JSONObject(raw).optJSONObject("data") ?: return emptyList()
        val carousels = items(data.optJSONArray("carousels"), 100)
        val wanted = items(carousels.firstOrNull { it.optString("key") == "new-episodes" }?.optJSONArray("items"), 60)
            .map { title(it) }.filter { it.isNotBlank() && it !in approved }.distinct()
        val routes = mutableMapOf<String, MutableSet<String>>()
        for (carousel in carousels) {
            if (carousel.optString("key") == "new-episodes") continue
            for (item in items(carousel.optJSONArray("items"), 60)) {
                val name = title(item)
                val id = item.optString("id")
                if (name in wanted && idPattern.matches(id) && item.has("published_at") && !item.has("number")) {
                    routes.getOrPut(name) { mutableSetOf() }.add("/anime/$id")
                }
            }
        }
        wanted.mapNotNull { name -> routes[name]?.singleOrNull()?.let { CatalogRef(name, it) } }.take(12)
    }.getOrDefault(emptyList())

    suspend fun load(context: Context, approvedPaths: Map<String, String>): JSONObject? {
        val raw = MetadataHttp.get(ENDPOINT) ?: return null
        val gate = Semaphore(4)
        val verified = coroutineScope {
            missingRoutes(raw, approvedPaths).map { ref -> async {
                gate.withPermit {
                    val age = AnimeDetailApiSource.rating(ref)
                    Triple(ref.title, ref.path, age ?: 0)
                }
            } }.awaitAll().filterNotNull()
        }
        HomeCatalog.rememberVerifiedRoutes(context, verified)
        return normalize(raw, approvedPaths + verified.associate { it.first to it.second })
    }
}
