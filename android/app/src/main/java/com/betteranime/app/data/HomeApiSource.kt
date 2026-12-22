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
            item.optString("audio").takeIf { it in setOf("Dublado", "Legendado", "Dublado & Legendado") }?.let { AudioLabels.remember(route, it) }
            JSONObject().put("title", name).put("path", route).put("image", image)
        }
        val releases = rows("new-episodes").mapNotNull { item ->
            val name = title(item)
            val id = item.optString("id")
            val image = PosterUrls.preferred(item)
            val season = item.seasonOrOne()
            val episode = item.optInt("number")
            if (!idPattern.matches(id) ||
                season !in 1..100 || episode !in 1..10000) return@mapNotNull null
            JSONObject().put("title", name).put("season", season).put("episode", episode)
                .put("language", item.optString("audio")).put("image", image.takeIf { HeroSource.imageAllowed(it) }.orEmpty()).put("episodeId", id)
                .put("episodeImage", item.optString("still_src").takeIf { HeroSource.imageAllowed(it) }.orEmpty())
                .put("createdAt", item.optString("created_at"))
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
        val normalized = normalize(raw, approvedPaths + verified.associate { it.first to it.second }) ?: return null
        return runCatching { withManualReleases(normalized, raw) }.getOrDefault(normalized)
    }

    // ---------- Episódios lançados pelo painel ----------
    // Entram em "Lançamentos" pela data em que foram cadastrados: um card por episódio (dublado + legendado
    // juntos), no máximo 4 por obra e 24 no total, dos últimos 30 dias. Se a API já mostra o episódio, não repete.
    private const val MANUAL_DAYS = 30L
    private const val MANUAL_MAX = 24
    private const val MANUAL_PER_ANIME = 4
    private val posterCache = android.util.LruCache<String, String>(200)

    /** Data ISO do Supabase ou da API ("2026-12-18T10:00:00+00:00", "2026-12-18 10:00:00", "...Z"). */
    private fun time(value: String): Long {
        val v = value.trim().replace(' ', 'T')
        if (v.isBlank()) return 0L
        return runCatching { java.time.OffsetDateTime.parse(v).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { java.time.Instant.parse(v).toEpochMilli() }.getOrNull()
            ?: runCatching { java.time.LocalDateTime.parse(v).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }.getOrNull()
            ?: 0L
    }

    private suspend fun posterOf(animeId: String, raw: String, customs: Map<String, JSONObject>): String {
        customs[animeId]?.let { return it.optString("poster_url").takeIf { u -> HeroSource.imageAllowed(u) }.orEmpty() }
        posterCache.get(animeId)?.let { return it }
        // Primeiro procura a obra na própria Home; senão pede os detalhes à API.
        val fromHome = runCatching {
            val carousels = JSONObject(raw).optJSONObject("data")?.optJSONArray("carousels")
            (0 until (carousels?.length() ?: 0)).asSequence().mapNotNull { carousels?.optJSONObject(it)?.optJSONArray("items") }
                .flatMap { a -> (0 until a.length()).asSequence().mapNotNull { a.optJSONObject(it) } }
                .firstOrNull { it.optString("id") == animeId && !it.has("number") }?.let { PosterUrls.preferred(it) }
        }.getOrNull()
        val image = fromHome ?: runCatching {
            MetadataHttp.get("https://api.animefire.one/anime/$animeId?v=3")?.let { body ->
                JSONObject(body).optJSONObject("data")?.optJSONObject("hero")?.let { PosterUrls.preferred(it) }
            }
        }.getOrNull()
        val ok = image?.takeIf { HeroSource.imageAllowed(it) }.orEmpty()
        posterCache.put(animeId, ok)
        return ok
    }

    private suspend fun withManualReleases(normalized: JSONObject, raw: String): JSONObject {
        val manual = Cloud.recentReleases()
        if (manual.isEmpty()) return normalized
        val api = JSONArray(normalized.optString("releases", "[]"))
        val apiIds = (0 until api.length()).mapNotNull { api.optJSONObject(it)?.optString("episodeId") }.toSet()
        val customs = Cloud.customAnimes()?.let { arr -> (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.associateBy { it.optString("id") } }.orEmpty()
        val since = System.currentTimeMillis() - MANUAL_DAYS * 86_400_000L
        data class Group(val row: Cloud.ManualRelease, val audios: MutableSet<String>)
        val groups = LinkedHashMap<String, Group>()
        val perAnime = mutableMapOf<String, Int>()
        for (m in manual) {
            if (time(m.createdAt) < since || m.number !in 1..10000 || m.season !in 1..100) continue
            val own = CustomCatalog.isCustom("/anime/${m.animeId}")
            if (own && m.animeId !in customs) continue // obra própria oculta ou apagada
            val id = if (own) "${m.animeId}_${m.season}_${m.number}" else m.episodeId ?: continue
            if (id in apiIds) continue
            val existing = groups[id]
            if (existing != null) { existing.audios.add(m.audio); continue }
            val n = perAnime[m.animeId] ?: 0
            if (n >= MANUAL_PER_ANIME) continue
            perAnime[m.animeId] = n + 1
            groups[id] = Group(m, mutableSetOf(m.audio))
            if (groups.size >= MANUAL_MAX) break
        }
        if (groups.isEmpty()) return normalized
        val gate = Semaphore(4)
        val rows = coroutineScope {
            groups.map { (id, g) -> async {
                gate.withPermit {
                    val m = g.row
                    val path = "/anime/${m.animeId}"
                    val title = customs[m.animeId]?.optString("title")?.takeIf { it.isNotBlank() } ?: m.title
                    if (title.isBlank() || !ContentFilter.allows(CatalogRef(title, path))) return@withPermit null
                    val language = when {
                        "dublado" in g.audios && "legendado" in g.audios -> "Dublado & Legendado"
                        "dublado" in g.audios -> "Dublado"
                        else -> "Legendado"
                    }
                    JSONObject().put("title", title).put("season", m.season).put("episode", m.number)
                        .put("language", language).put("image", posterOf(m.animeId, raw, customs)).put("episodeId", id)
                        .put("episodeImage", "").put("createdAt", m.createdAt).put("path", path)
                }
            } }.awaitAll().filterNotNull()
        }
        val all = rows + (0 until api.length()).mapNotNull { api.optJSONObject(it) }
        val merged = all.sortedByDescending { time(it.optString("createdAt")) }.take(60)
        return normalized.put("releases", JSONArray(merged).toString())
    }
}
