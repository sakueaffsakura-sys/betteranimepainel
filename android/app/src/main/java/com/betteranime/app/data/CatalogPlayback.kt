package com.betteranime.app.data

import android.content.Context
import android.net.Uri
import com.betteranime.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class AuthorizedMedia(val uri: Uri, val hls: Boolean, val language: String, val qualities: List<String> = emptyList(), val intro: LongRange? = null,
                           /** Player de outro site (painel > Mídias, tipo embed): abre numa WebView, não no ExoPlayer. */
                           val embed: Boolean = false)
enum class PlaybackIssue { CATALOG_UNAVAILABLE, EPISODE_NOT_FOUND, EPISODE_MISMATCH, API_UNAVAILABLE, NO_ONLINE_STREAM, SOURCE_NOT_ALLOWED, NOT_CONFIGURED }
data class PlaybackAvailability(val sources: List<AuthorizedMedia>, val verified: Boolean = false, val issue: PlaybackIssue? = null, val diagnostic: String? = null)

/** API HTTPS configurada pelo titular dos direitos. Não depende do DOM nem de URLs blob. */
object CatalogPlayback {
    private const val MAX_BYTES = 512 * 1024

    @Volatile private var cachedConfig: JSONObject? = null
    private fun config(context: Context): JSONObject = cachedConfig
        ?: JSONObject(context.resources.openRawResource(R.raw.authorized_media).bufferedReader().use { it.readText() }).also { cachedConfig = it }

    // O diálogo de idioma e o player consultam o mesmo episódio em sequência: reaproveita por 60 s.
    private const val INSPECT_TTL = 60_000L
    private val recent = android.util.LruCache<String, Pair<Long, PlaybackAvailability>>(16)

    private fun parse(config: JSONObject, data: JSONObject, ref: CatalogRef, episode: Int, season: Int): List<AuthorizedMedia> {
        val hostArray = config.optJSONArray("authorizedHosts") ?: return emptyList()
        val hosts = (0 until hostArray.length()).map { hostArray.optString(it).lowercase() }.toSet()
        val sources = data.optJSONArray("sources") ?: return emptyList()
        return (0 until minOf(sources.length(), 2000)).mapNotNull { i ->
            val item = sources.optJSONObject(i) ?: return@mapNotNull null
            if (item.optString("catalogPath") != ref.path || item.optInt("episode") != episode || item.optInt("season", 1) != season) return@mapNotNull null
            val uri = Uri.parse(item.optString("url"))
            val kind = item.optString("kind").lowercase()
            val language = when (item.optString("language").lowercase().trim()) {
                "dublado" -> "Dublado"
                "legendado" -> "Legendado"
                "original" -> "Original"
                else -> return@mapNotNull null
            }
            if (uri.scheme != "https" || uri.host?.lowercase() !in hosts || uri.userInfo != null ||
                uri.port !in setOf(-1, 443) || kind !in setOf("mp4", "hls")) return@mapNotNull null
            AuthorizedMedia(uri, kind == "hls", language)
        }.distinctBy { it.language }
    }

    /** Só usa mídia de uma obra cujo catálogo já passou pela verificação etária. */
    suspend fun load(context: Context, ref: CatalogRef, episode: Int, season: Int = 1, episodeId: String? = null, forceRefresh: Boolean = false): List<AuthorizedMedia> =
        inspect(context, ref, episode, season, episodeId, forceRefresh).sources

    suspend fun inspect(context: Context, ref: CatalogRef, episode: Int, season: Int = 1, episodeId: String? = null, forceRefresh: Boolean = false): PlaybackAvailability {
        if (!ContentFilter.allows(ref)) return PlaybackAvailability(emptyList(), issue = PlaybackIssue.SOURCE_NOT_ALLOWED, diagnostic = "Este título não está disponível no app.")
        val memoKey = "${ref.path}:$season:$episode:$episodeId"
        if (!forceRefresh) recent.get(memoKey)?.takeIf { System.currentTimeMillis() - it.first < INSPECT_TTL }?.let { return it.second }
        return withCustom(inspectUncached(context, ref, episode, season, episodeId, forceRefresh), ref, episode, season).also {
            if (it.sources.isNotEmpty()) {
                recent.put(memoKey, System.currentTimeMillis() to it)
                // Abre a conexão com o servidor do vídeo enquanto a pessoa ainda escolhe o idioma.
                it.sources.filterNot { s -> s.embed }.map { s -> s.uri }.distinctBy { u -> u.host }.forEach(PlayerFactory::warmUp)
            } else recent.remove(memoKey)
        }
    }

    /** Players cadastrados no painel (aba Mídias): entram no lugar do mesmo idioma da API ou suprem a falta dele. */
    private suspend fun withCustom(base: PlaybackAvailability, ref: CatalogRef, episode: Int, season: Int): PlaybackAvailability {
        if (!ContentFilter.allows(ref)) return base
        val custom = Cloud.customMedia(ref.path, season, episode).mapNotNull { m ->
            val language = when (m.audio) { "dublado" -> "Dublado"; "legendado" -> "Legendado"; else -> return@mapNotNull null }
            // pCloud: pede agora o endereço do MP4 (vale só para este aparelho). Sem ele, fica o player da API.
            val link = if (m.kind == "pcloud") PCloud.resolve(m.url) ?: return@mapNotNull null else m.url
            var uri = Uri.parse(link)
            if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null) return@mapNotNull null
            val hls = !m.embed && uri.path.orEmpty().lowercase().endsWith(".m3u8")
            // M3U8 do pCloud (pasta do episódio com os pedaços): o playlist é preparado no aparelho.
            if (m.kind == "pcloud" && hls) uri = PCloud.prepareHls(m.url, link) ?: return@mapNotNull null
            AuthorizedMedia(uri, hls = hls, language = language, embed = m.embed)
        }
        if (custom.isEmpty()) return base
        return base.copy(sources = (custom + base.sources).distinctBy { it.language.lowercase() }, issue = null)
    }

    private suspend fun inspectUncached(context: Context, ref: CatalogRef, episode: Int, season: Int, episodeId: String?, forceRefresh: Boolean): PlaybackAvailability {
        fun unavailable(issue: PlaybackIssue) = PlaybackAvailability(emptyList(), issue = issue)
        if (!HeroSource.validDetailPath(ref.path) || episode !in 1..10000 || season !in 1..100)
            return unavailable(PlaybackIssue.EPISODE_NOT_FOUND)
        val cfg = runCatching { config(context) }.getOrNull() ?: return unavailable(PlaybackIssue.NOT_CONFIGURED)
        val cached = DetailSource.snapshot(context, ref, season)
        var detail = if (forceRefresh || cached == null) DetailSource.load(context, ref, season, force = forceRefresh)
            else cached
        if (detail == null) return unavailable(PlaybackIssue.CATALOG_UNAVAILABLE)
        var catalogEpisode = detail.episodes.firstOrNull { it.number == episode && it.season == season }
        val apiEnabled = cfg.optBoolean("useEpisodeApi", false)
        fun needsRefresh(value: CatalogEpisode?): Boolean = value == null ||
            (value.episodeId == null && episodeId == null) ||
            (value.episodeId != null && episodeId != null && value.episodeId != episodeId)
        // Lançamentos e detalhes podem ter caches de momentos diferentes. Revalida antes de rejeitar.
        if (apiEnabled && !forceRefresh && cached != null && needsRefresh(catalogEpisode)) {
            detail = DetailSource.load(context, ref, season, force = true)
            if (detail == null) return unavailable(PlaybackIssue.CATALOG_UNAVAILABLE)
            catalogEpisode = detail.episodes.firstOrNull { it.number == episode && it.season == season }
        }
        val verifiedEpisode = catalogEpisode ?: return unavailable(PlaybackIssue.EPISODE_NOT_FOUND)
        if (verifiedEpisode.episodeId != null && episodeId != null && verifiedEpisode.episodeId != episodeId)
            return unavailable(PlaybackIssue.EPISODE_MISMATCH)
        val id = verifiedEpisode.episodeId ?: episodeId
        val configured = loadConfigured(cfg, ref, episode, season)
        if (!apiEnabled || id == null)
            return PlaybackAvailability(configured, issue = if (configured.isEmpty()) PlaybackIssue.NOT_CONFIGURED else null)
        // Obra própria: não existe na API; os players vêm do painel (withCustom).
        if (CustomCatalog.isCustom(ref.path))
            return PlaybackAvailability(configured, issue = if (configured.isEmpty()) PlaybackIssue.NO_ONLINE_STREAM else null)
        val lookup = EpisodeApiSource.load(ref, id, season, episode, forceRefresh)
        val metadata = lookup.data
            ?: return PlaybackAvailability(configured, issue = if (configured.isEmpty()) PlaybackIssue.API_UNAVAILABLE else null,
                diagnostic = lookup.error)
        val cacheInfo = lookup.ageSeconds?.let { "API HTTP 200 • cache: ${it / 60} min" }
        val hostArray = cfg.optJSONArray("authorizedHosts")
        val hosts = (0 until (hostArray?.length() ?: 0)).map { hostArray?.optString(it).orEmpty().lowercase() }.toSet()
        val sources = metadata.streams.filter { it.uri.host?.lowercase() in hosts }.map {
            AuthorizedMedia(it.uri, it.hls, it.language, it.qualities, it.intro)
        }
        val combined = (configured + sources).distinctBy { it.language }
        val issue = if (combined.isNotEmpty()) null else if (metadata.streams.isEmpty()) PlaybackIssue.NO_ONLINE_STREAM else PlaybackIssue.SOURCE_NOT_ALLOWED
        return PlaybackAvailability(combined, true, issue, cacheInfo)
    }

    private suspend fun loadConfigured(cfg: JSONObject, ref: CatalogRef, episode: Int, season: Int): List<AuthorizedMedia> =
        withContext(Dispatchers.IO) {
            runCatching {
                val local = parse(cfg, cfg, ref, episode, season)
                val endpoint = Uri.parse(cfg.optString("endpoint"))
                if (endpoint.scheme != "https" || endpoint.host.isNullOrBlank() ||
                    endpoint.userInfo != null || endpoint.port !in setOf(-1, 443)) return@runCatching local
                val request = endpoint.buildUpon().appendQueryParameter("catalogPath", ref.path)
                    .appendQueryParameter("episode", episode.toString()).appendQueryParameter("season", season.toString()).build()
                val conn = runCatching { URL(request.toString()).openConnection() as HttpsURLConnection }.getOrNull() ?: return@runCatching local
                val remote = try {
                    conn.connectTimeout = 4000
                    conn.readTimeout = 4000
                    conn.instanceFollowRedirects = false
                    conn.setRequestProperty("Accept", "application/json")
                    if (conn.responseCode != 200 || conn.contentLengthLong > MAX_BYTES ||
                        !conn.contentType.orEmpty().startsWith("application/json", true)) emptyList()
                    else {
                        val json = conn.inputStream.use { input ->
                            val result = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                require(result.size() + n <= MAX_BYTES)
                                result.write(buffer, 0, n)
                            }
                            result.toString("UTF-8")
                        }
                        parse(cfg, JSONObject(json), ref, episode, season)
                    }
                } catch (_: Exception) { emptyList() }
                finally { conn.disconnect() }
                (remote + local).distinctBy { it.language }
            }.getOrDefault(emptyList())
        }
}
