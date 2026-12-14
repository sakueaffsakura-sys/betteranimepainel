package com.betteranime.app.data

import android.content.Context
import android.graphics.Bitmap
import com.betteranime.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONObject

data class CatalogRef(val title: String, val path: String, val preview: Bitmap? = null, val imageUrl: String = "")

data class CatalogEpisode(val number: Int, val title: String, val language: String = "", val season: Int = 1,
    val episodeId: String? = null, val imageUrl: String = "")
data class CatalogDetail(
    val title: String, val year: String, val day: String, val genres: List<String>,
    val description: String, val imageUrl: String, val episodes: List<CatalogEpisode>,
    val age: Int, val season: Int = 1, val seasons: List<Int> = listOf(season),
    /** Filme (formato "movie" na API) e duração, ex.: "49min". */
    val isMovie: Boolean = false, val runtime: String = ""
)

object DetailSource {
    private val requests = ConcurrentHashMap<String, Mutex>()
    private val failures = ConcurrentHashMap<String, String>()
    fun failure(hero: CatalogRef, season: Int): String? = failures[cacheKey(hero, season)]
    private fun script(season: Int) = """
      (() => {
        const hero = document.querySelector('app-anime-hero');
        if (!hero) return '';
        const title = hero.querySelector('h1')?.textContent?.trim() || '';
        const age = hero.querySelector('img[alt="Faixa etária"]')?.getAttribute('src')?.match(/\/age\/([^/.]+)\.png/i)?.[1] || '';
        if (!['L','l','0','10','12','14'].includes(age)) return '';
        const list = document.querySelector('app-episodes');
        if (!list) return '';
        const trigger = list.querySelector('app-dropdown [aria-haspopup="menu"]');
        const current = Number(trigger?.textContent.match(/Temporada\s+(\d+)/i)?.[1] || (trigger ? 0 : 1));
        const cards = Array.from(list.querySelectorAll('app-episode-card'));
        const signature = cards.slice(0,8).map(c => (c.querySelector('h3')?.textContent || '') + (c.querySelector('img[appimagefallback="episode"]')?.getAttribute('src') || '')).join('|');
        if (trigger) {
          const menu = document.getElementById(trigger.getAttribute('aria-controls') || '');
          const options = Array.from(menu?.querySelectorAll('button') || []).map(button => ({
            button, number: Number(button.textContent.trim().match(/^Temporada\s+(\d+)$/i)?.[1] || 0)
          })).filter(x => x.number > 0);
          if (options.length) list.dataset.baSeasons = JSON.stringify(options.map(x => x.number));
          if (!list.dataset.baSeasons || current !== $season) {
            if (trigger.getAttribute('aria-expanded') !== 'true') {
              (trigger.querySelector('button') || trigger).click();
            } else if (options.length && current !== $season) {
              const target = options.find(x => x.number === $season);
              if (target) {
                list.dataset.baPrevious = signature;
                target.button.click();
              }
            }
            return '';
          }
        }
        const seasons = trigger ? JSON.parse(list.dataset.baSeasons || '[]') : [current];
        if (current !== $season || !seasons.includes(current) || !cards.length ||
            (list.dataset.baPrevious && list.dataset.baPrevious === signature)) return '';
        const episodes = cards.slice(0,1000).map(card => {
          const m = (card.querySelector('h3')?.textContent || '').trim().match(/^EP\.?\s*(\d+)\s*[-–:]?\s*(.*)/i);
          const img = card.querySelector('img[appimagefallback="episode"]');
          const sources = [img?.getAttribute('src'), img?.getAttribute('data-src'), img?.currentSrc,
            ...(img?.getAttribute('srcset') || '').split(',').map(s => s.trim().split(/\s+/)[0])];
          const image = sources.find(s => s && /^https:\/\/image\.tmdb\.org\/t\/p\//i.test(s)) || '';
          return m ? {number: Number(m[1]), title:m[2], language:card.querySelector('h3 + div span')?.textContent.trim() || '', image} : null;
        }).filter(Boolean);
        const tags = hero.querySelector('app-tags')?.textContent || '';
        const day = tags.match(/domingo|segunda-feira|terça-feira|quarta-feira|quinta-feira|sexta-feira|sábado/i)?.[0] || '';
        return JSON.stringify({title, age, day, episodes, season:current, seasons,
          year: hero.querySelector('time')?.textContent?.trim() || '',
          description: hero.querySelector('app-anime-hero-synopsis')?.textContent?.trim() || '',
          genres:Array.from(hero.querySelectorAll('a[href^="/animes?genre="]')).map(a=>a.textContent.trim()),
          image:hero.querySelector('picture source')?.getAttribute('srcset')?.split(' ')[0] || hero.querySelector('picture img')?.getAttribute('src') || ''});
      })()
    """.trimIndent()

    private fun parse(json: String, expected: String, requestedSeason: Int): CatalogDetail? = runCatching {
        val obj = JSONObject(json)
        val title = obj.optString("title").trim()
        if (!AnimeDetailApiSource.sameTitle(title, expected)) return null
        val ageRaw = obj.optString("age")
        val age = if (ageRaw.equals("L", true)) 0 else ageRaw.toIntOrNull() ?: return null
        val season = obj.optInt("season", 1)
        if (season != requestedSeason || season !in 1..100) return null
        val seasonArray = obj.optJSONArray("seasons")
        val seasons = (0 until minOf(seasonArray?.length() ?: 0, 100))
            .mapNotNull { seasonArray?.optInt(it)?.takeIf { n -> n in 1..100 } }
            .distinct().sorted().ifEmpty { listOf(season) }
        if (season !in seasons) return null
        val eps = obj.optJSONArray("episodes")
        val episodes = (0 until minOf(eps?.length() ?: 0, 1000)).mapNotNull { i ->
            val ep = eps?.optJSONObject(i) ?: return@mapNotNull null
            val number = ep.optInt("number")
            val id = ep.optString("episodeId").takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,80}")) }
            val still = ep.optString("image").replace("/t/p/original/", "/t/p/w780/")
                .takeIf { HeroSource.imageAllowed(it) }.orEmpty()
            if (number !in 1..10000) null else CatalogEpisode(number, ep.text("title").take(180), ep.text("language").take(60), season, id, still)
        }.distinctBy { it.number }
        val genres = obj.optJSONArray("genres")
        val image = obj.optString("image").replace("/t/p/original/", "/t/p/w780/")
        CatalogDetail(title, obj.optString("year").take(10), obj.optString("day").replaceFirstChar { it.uppercase() }.take(30),
            (0 until minOf(genres?.length() ?: 0, 10)).mapNotNull { i -> genres?.optString(i)?.take(30) },
            obj.optString("description").take(1800), if (HeroSource.imageAllowed(image)) image else "", episodes, age, season, seasons,
            obj.optString("format") == "movie", obj.optString("runtime").take(20))
    }.getOrNull()

    private fun cacheKey(hero: CatalogRef, season: Int) = "${hero.path}:$season"
    private val webTried = java.util.concurrent.ConcurrentHashMap<String, Long>()

    // O JSON salvo só é reprocessado quando muda: telas e o player consultam o mesmo detalhe várias vezes.
    private val parsed = android.util.LruCache<String, Pair<String, CatalogDetail>>(24)

    fun snapshot(context: Context, hero: CatalogRef, season: Int = 1): CatalogDetail? {
        val key = cacheKey(hero, season) + "|" + hero.title
        val saved = context.getSharedPreferences("catalog_details_v29", 0).getString(cacheKey(hero, season), null)
        if (saved != null) {
            parsed.get(key)?.takeIf { it.first == saved }?.let { return it.second }
            parse(saved, hero.title, season)?.let { detail -> parsed.put(key, saved to detail); return detail }
        }
        if (season == 1) {
            val legacy = context.getSharedPreferences("catalog_details_v23", 0).getString(hero.path, null)
            legacy?.let { parse(it, hero.title, 1)?.let { detail -> return detail } }
        }
        return null
    }

    /** Só seleciona uma temporada que já existe no cache validado da obra. */
    fun firstAvailable(context: Context, hero: CatalogRef): CatalogDetail? {
        val prefix = "${hero.path}:"
        val prefs = context.getSharedPreferences("catalog_details_v29", 0)
        return prefs.all.keys.asSequence().filter { it.startsWith(prefix) }
            .mapNotNull { it.removePrefix(prefix).toIntOrNull() }.filter { it in 1..100 }
            .sorted().mapNotNull { snapshot(context, hero, it) }.firstOrNull()
    }

    private fun hasArtwork(detail: CatalogDetail, number: Int?, episodeId: String?): Boolean =
        number == null || detail.episodes.any { it.number == number && it.imageUrl.isNotBlank() &&
            (episodeId == null || it.episodeId == null || it.episodeId == episodeId) }

    suspend fun load(context: Context, hero: CatalogRef, season: Int = 1, force: Boolean = false,
        artworkEpisode: Int? = null, artworkEpisodeId: String? = null): CatalogDetail? {
        if (season !in 1..100 || !HeroSource.validDetailPath(hero.path)) return null
        val mutex = requests.computeIfAbsent(hero.path) { Mutex() }
        return mutex.withLock { loadLocked(context, hero, season, force, artworkEpisode, artworkEpisodeId) }
    }

    private suspend fun loadLocked(context: Context, hero: CatalogRef, season: Int, force: Boolean,
        artworkEpisode: Int?, artworkEpisodeId: String?): CatalogDetail? {
        val prefs = context.getSharedPreferences("catalog_details_v29", 0)
        val key = cacheKey(hero, season)
        val saved = prefs.getString(key, null)
        if (!force && saved != null && System.currentTimeMillis() - prefs.getLong("$key:time", 0L) < 15 * 60 * 1000L) {
            parse(saved, hero.title, season)?.takeIf { it.episodes.isNotEmpty() && hasArtwork(it, artworkEpisode, artworkEpisodeId) }?.let {
                failures.remove(key)
                return it
            }
        }
        failures.remove(key)
        val result = AnimeDetailApiSource.load(hero, fresh = force)
        if (result.restricted) {
            failures[key] = result.error ?: "Classificação não permitida"
            // Uma classificação explicitamente incompatível nunca reutiliza dados antigos.
            val editor = prefs.edit()
            prefs.all.keys.filter { it.startsWith("${hero.path}:") }.forEach { editor.remove(it) }
            editor.apply()
            context.getSharedPreferences("catalog_details_v23", 0).edit().remove(hero.path).apply()
            return null
        }
        result.error?.let { failures[key] = it }
        val api = result.rows
        if (api.isNotEmpty()) {
            val editor = prefs.edit()
            var selected: CatalogDetail? = null
            for (obj in api) {
                val n = obj.optInt("season")
                // Preserva miniaturas já confirmadas quando uma atualização da API omite still_src.
                val prior = snapshot(context, hero, n)
                val rows = obj.optJSONArray("episodes")
                if (prior != null && rows != null) {
                    for (i in 0 until rows.length()) {
                        val row = rows.optJSONObject(i) ?: continue
                        if (HeroSource.imageAllowed(row.optString("image"))) continue
                        val id = row.optString("episodeId")
                        val old = prior.episodes.firstOrNull { it.number == row.optInt("number") &&
                            (it.episodeId == null || it.episodeId == id) } ?: continue
                        if (HeroSource.imageAllowed(old.imageUrl)) row.put("image", old.imageUrl)
                    }
                }
                val parsed = parse(obj.toString(), hero.title, n) ?: continue
                val seasonKey = cacheKey(hero, n)
                editor.putString(seasonKey, obj.toString()).putLong("$seasonKey:time", System.currentTimeMillis())
                if (n == season) selected = parsed
            }
            editor.apply()
            // A API respondeu: usa os dados dela mesmo sem a imagem do episódio. Antes, faltando a
            // miniatura, abria a página num navegador escondido (até 12 s) para cada cartão da Home.
            selected?.let {
                failures.remove(key)
                return it
            }
            failures[key] = "Temporada não encontrada"
            return null

        }
        // Obra própria não tem página no site da API: fica com a cópia guardada.
        if (CustomCatalog.isCustom(hero.path)) return saved?.let { parse(it, hero.title, season) }
        // Leitura pela página só se a API falhou, e no máximo uma vez a cada 30 min por obra.
        val now = System.currentTimeMillis()
        if (now - (webTried[key] ?: 0L) < 30 * 60_000L) return saved?.let { parse(it, hero.title, season) }
        webTried[key] = now
        val raw = try {
            withTimeoutOrNull(12_000L) {
                HeroSource.readMetadata(context, hero.path, script(season)) {
                    val value = parse(it, hero.title, season)
                    value != null && value.episodes.isNotEmpty() && hasArtwork(value, artworkEpisode, artworkEpisodeId)
                }
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        val live = raw?.let { parse(it, hero.title, season) }
        if (live != null && raw != null) {
            val prior = snapshot(context, hero, season)
            val merged = JSONObject(raw)
            val items = merged.optJSONArray("episodes")
            if (items != null && prior != null) {
                for (i in 0 until items.length()) {
                    val row = items.optJSONObject(i) ?: continue
                    val old = prior.episodes.firstOrNull { it.number == row.optInt("number") } ?: continue
                    if (old.title.isNotBlank() && AnimeDetailApiSource.sameTitle(old.title, row.optString("title"))) {
                        old.episodeId?.let { row.put("episodeId", it) }
                        if (row.optString("image").isBlank() && old.imageUrl.isNotBlank()) row.put("image", old.imageUrl)
                    }
                }
            }
            val normalized = merged.toString()
            failures.remove(key)
            prefs.edit().putString(key, normalized).putLong("$key:time", System.currentTimeMillis()).apply()
            return parse(normalized, hero.title, season) ?: live
        }
        failures.putIfAbsent(key, if (artworkEpisode != null) "Miniatura do episódio indisponível" else "Dados da temporada indisponíveis")
        return snapshot(context, hero, season)
    }

    suspend fun cover(context: Context, detail: CatalogDetail): Bitmap? = withContext(Dispatchers.IO) {
        ArtCache.load(context, detail.imageUrl)
    }
}
