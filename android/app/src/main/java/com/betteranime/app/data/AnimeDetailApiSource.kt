package com.betteranime.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/** Converte apenas metadados da obra verificada, descartando recomendações e dados de reprodução. */
internal data class DetailApiResult(val rows: List<JSONObject> = emptyList(), val error: String? = null, val restricted: Boolean = false)

internal object AnimeDetailApiSource {
    private const val BASE = "https://api.animefire.one"
    private val idPattern = Regex("[A-Za-z0-9_-]{1,80}")

    private fun rows(array: JSONArray?, limit: Int): List<JSONObject> =
        (0 until minOf(array?.length() ?: 0, limit)).mapNotNull { array?.optJSONObject(it) }

    private fun folded(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFC)
        .trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

    internal fun sameTitle(first: String, second: String): Boolean = folded(first) == folded(second)

    private fun matchesIdentity(hero: JSONObject, ref: CatalogRef): Boolean {
        val id = hero.optString("id")
        val titles = hero.optJSONObject("titles") ?: return false
        return idPattern.matches(id) && "/anime/$id" == ref.path &&
            listOf("BR", "JP", "US").any { titles.optString(it).isNotBlank() && sameTitle(titles.optString(it), ref.title) }
    }

    private fun age(hero: JSONObject): Int? {
        val rating = hero.optString("age_rating").trim()
        return if (rating.equals("L", true)) 0 else rating.toIntOrNull()
    }

    internal fun normalize(raw: String, ref: CatalogRef): List<JSONObject> = runCatching {
        val data = JSONObject(raw).optJSONObject("data") ?: return emptyList()
        val hero = data.optJSONObject("hero") ?: return emptyList()
        if (!matchesIdentity(hero, ref)) return emptyList()
        val age = age(hero) ?: 0
        val episodes = rows(data.optJSONArray("episodes"), 10000)
        val seasons = (rows(data.optJSONArray("seasons"), 100).map { it.optInt("number") } +
            episodes.map { it.seasonOrOne() }).filter { it in 1..100 }.distinct().sorted().ifEmpty { listOf(1) }
        val poster = PosterUrls.preferred(hero)
        // Filme: um "episódio" só, sem temporada; o app mostra "Filme" e a duração.
        val movie = hero.text("format").equals("movie", true)
        val runtime = hero.text("runtime").take(20)
        val year = hero.optString("published_at").take(4).takeIf { it.matches(Regex("[0-9]{4}")) }.orEmpty()
        seasons.mapNotNull { season ->
            val items = episodes.filter { it.seasonOrOne() == season }.mapNotNull epLoop@ { ep ->
                val number = ep.optInt("number")
                val episodeId = ep.optString("id")
                if (number !in 1..10000 || !idPattern.matches(episodeId)) return@epLoop null
                val still = ep.optString("still_src").takeIf { HeroSource.imageAllowed(it) }.orEmpty()
                val epTitle = ep.text("title").ifBlank { if (movie && episodes.size == 1) "Filme completo" else "" }
                JSONObject().put("number", number).put("title", epTitle)
                    .put("language", ep.text("audio")).put("episodeId", episodeId)
                    .put("image", still)
            }.distinctBy { it.optInt("number") }
            JSONObject().put("title", ref.title).put("age", age.toString()).put("season", season)
                .put("seasons", JSONArray(seasons)).put("year", year).put("day", "")
                .put("description", hero.text("synopsis")).put("image", poster)
                .put("format", if (movie) "movie" else "series").put("runtime", runtime)
                .put("genres", hero.optJSONArray("genres") ?: JSONArray())
                .put("episodes", JSONArray(items)).put("source", "api")
        }
    }.getOrDefault(emptyList())

    /** Confirma a classificação sem exibir sinopse, imagens ou episódios de resultados ainda não revisados. */
    internal suspend fun rating(ref: CatalogRef): Int? {
        if (!HeroSource.validDetailPath(ref.path)) return null
        // Uma nova tentativa cobre falhas transitórias (timeout, rede, resposta momentaneamente vazia).
        var raw: String? = null
        for (attempt in 0..1) {
            raw = MetadataHttp.get(CustomCatalog.detailUrl(ref.path, BASE))
            if (raw != null) break
            if (attempt == 0) kotlinx.coroutines.delay(1500)
        }
        if (raw == null) return null
        return runCatching {
            val hero = JSONObject(raw).optJSONObject("data")?.optJSONObject("hero") ?: return null
            if (!matchesIdentity(hero, ref)) return null
            age(hero)
        }.getOrNull()
    }

    internal suspend fun poster(ref: CatalogRef): String? {
        if (!HeroSource.validDetailPath(ref.path)) return null
        val raw = MetadataHttp.get(CustomCatalog.detailUrl(ref.path, BASE)) ?: return null
        return runCatching {
            val hero = JSONObject(raw).optJSONObject("data")?.optJSONObject("hero") ?: return null
            if (!matchesIdentity(hero, ref)) return null
            PosterUrls.preferred(hero).takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    suspend fun load(ref: CatalogRef, fresh: Boolean = false): DetailApiResult {
        if (!HeroSource.validDetailPath(ref.path)) return DetailApiResult(error = "Rota inválida")
        val response = MetadataHttp.request(CustomCatalog.detailUrl(ref.path, BASE), fresh = fresh)
        val raw = response.body ?: return DetailApiResult(error = response.error ?: "API indisponível")
        val hero = runCatching { JSONObject(raw).optJSONObject("data")?.optJSONObject("hero") }.getOrNull()
            ?: return DetailApiResult(error = "Resposta sem dados da obra")
        if (!matchesIdentity(hero, ref)) return DetailApiResult(error = "Identificação da obra divergente", restricted = true)
        // Classificação 12+: obras do gênero bloqueado não abrem (nem por histórico ou favoritos antigos).
        val genres = hero.optJSONArray("genres")
        val genreList = (0 until (genres?.length() ?: 0)).map { genres!!.optString(it) }
        if (!ContentFilter.allowsGenres(genreList) || !ContentFilter.allows(ref))
            return DetailApiResult(error = "Este título não está disponível no app.", restricted = true)
        val rows = normalize(raw, ref)
        return DetailApiResult(rows, if (rows.isEmpty()) "Formato dos detalhes inesperado" else null)
    }
}
