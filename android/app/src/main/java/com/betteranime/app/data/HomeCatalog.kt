package com.betteranime.app.data

import android.content.Context
import com.betteranime.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONArray

data class HomeCatalogState(
    val banners: List<HeroBanner>,
    val releases: List<OnlineRelease>,
    val popular: List<HeroBanner>,
    val status: String
)

/** API primeiro, página de metadados como alternativa; sem esperar o download das imagens. */
object HomeCatalog {
    internal val approvedHeroTitles = setOf(
        "So What's Wrong with Getting Reborn as a Goblin?",
        "Hello, I am a Witch and my Crush Wants me to Make a Love Potion!",
        "PSYREN", "Black Clover", "Overgeared"
    )
    private val combinedScript = """
        (() => JSON.stringify({
          hero: (${HeroSource.script}),
          releases: (${ReleaseSource.script}),
          popular: (${PopularSource.script})
        }))()
    """.trimIndent()
    private const val TTL = 2 * 60 * 1000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var inFlight: Deferred<HomeCatalogState>? = null

    /** Inicia, ainda na abertura do app, o pré-carregamento das imagens em cache e a atualização do catálogo. */
    fun warmUp(context: Context) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                val cached = initial(app)
                ArtCache.prefetch(app, (cached.banners + cached.popular).map { it.imageUrl })
                val fresh = refresh(app)
                ArtCache.prefetch(app, (fresh.banners + fresh.popular).map { it.imageUrl })
            }
        }
    }

    @Volatile private var reviewedCache: Map<String, String>? = null
    // Estado decodificado do cache: só refaz quando o JSON salvo muda (antes era refeito a cada tela aberta).
    @Volatile private var initialCache: Pair<String?, HomeCatalogState>? = null
    // Leitura pela página (WebView) é pesada: no máximo uma vez a cada 30 min, e só se a API falhar.
    @Volatile private var lastWebFallback = 0L

    internal fun approvedRoutes(context: Context): Map<String, String> {
        val reviewed = reviewedCache ?: runCatching {
            val rows = JSONArray(context.resources.openRawResource(R.raw.catalog_routes).bufferedReader().use { it.readText() })
            (0 until rows.length()).mapNotNull { i ->
                val row = rows.optJSONObject(i) ?: return@mapNotNull null
                val title = row.optString("title")
                val path = row.optString("path")
                if (title.isBlank() || !HeroSource.validDetailPath(path)) null else title to path
            }.toMap()
        }.getOrDefault(emptyMap()).also { reviewedCache = it }
        val saved = context.getSharedPreferences("home_verified_routes_v44", 0)
        val now = System.currentTimeMillis()
        val verified = runCatching {
            val rows = JSONObject(saved.getString("routes", "{}") ?: "{}")
            rows.keys().asSequence().mapNotNull { title ->
                val row = rows.optJSONObject(title) ?: return@mapNotNull null
                val path = row.optString("path")
                val age = row.optInt("age", -1)
                val checked = row.optLong("checked", 0L)
                if (now - checked !in 0..86_400_000L || !HeroSource.validDetailPath(path)) null
                else title to path
            }.toMap()
        }.getOrDefault(emptyMap())
        return verified + reviewed + ScheduleSource.approvedEntries(context).values.flatten().associate { it.title to it.path }
    }

    internal fun rememberVerifiedRoutes(context: Context, routes: List<Triple<String, String, Int>>) {
        if (routes.isEmpty()) return
        val prefs = context.getSharedPreferences("home_verified_routes_v44", 0)
        val rows = runCatching { JSONObject(prefs.getString("routes", "{}") ?: "{}") }.getOrDefault(JSONObject())
        val now = System.currentTimeMillis()
        for ((title, path, age) in routes) {
            if (HeroSource.validDetailPath(path))
                rows.put(title, JSONObject().put("path", path).put("age", age).put("checked", now))
        }
        val expired = rows.keys().asSequence().filter { now - (rows.optJSONObject(it)?.optLong("checked") ?: 0L) > 86_400_000L }.toList()
        expired.forEach { rows.remove(it) }
        prefs.edit().putString("routes", rows.toString()).apply()
    }

    private fun decode(context: Context, json: JSONObject, status: String): HomeCatalogState {
        ContentFilter.init(context)
        val banners = HeroSource.banners(json.optString("hero")).filter { ContentFilter.allowsPath(it.path) && ContentFilter.allowsTitle(it.title) }
        val popular = PopularSource.banners(json.optString("popular")).filter { ContentFilter.allowsPath(it.path) && ContentFilter.allowsTitle(it.title) }
        val paths = approvedRoutes(context) +
            (popular + banners).associate { it.title to it.path }
        val releases = ReleaseSource.releases(json.optString("releases"), paths)
            .filter { ContentFilter.allowsPath(it.detailPath) && ContentFilter.allowsTitle(it.title) }
        return HomeCatalogState(banners, releases, popular, status)
    }

    fun entries(context: Context): List<CatalogRef> {
        val home = initial(context)
        return (home.popular.map { CatalogRef(it.title, it.path, imageUrl = it.imageUrl) } +
            home.releases.mapNotNull { r -> r.detailPath?.let { CatalogRef(r.title, it, imageUrl = r.imageUrl) } } +
            ScheduleSource.snapshot(context).values.flatten().map { CatalogRef(it.title, it.path, imageUrl = it.imageUrl) } +
            home.banners.map { CatalogRef(it.title, it.path) })
            .groupBy { it.path }.values.map { candidates ->
                candidates.firstOrNull { HeroSource.imageAllowed(it.imageUrl) } ?: candidates.first()
            }.sortedBy { it.title.lowercase() }
    }

    fun initial(context: Context): HomeCatalogState {
        val prefs = context.getSharedPreferences("home_catalog_v24", 0)
        val raw = prefs.getString("json", null)
        val key = (raw ?: "") + "#" + ContentFilter.version
        initialCache?.takeIf { it.first == key }?.let { return it.second }
        val saved = runCatching { JSONObject(raw ?: "") }.getOrNull()
        return decode(context, saved ?: JSONObject(), if (saved != null) "Catálogo em cache" else "Aguardando catálogo")
            .also { initialCache = key to it }
    }

    /** Chamadas simultâneas (abertura do app, Home, lista) compartilham uma única leitura do site. */
    suspend fun refresh(context: Context, force: Boolean = false): HomeCatalogState {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("home_catalog_v24", 0)
        if (!force && prefs.contains("json") && System.currentTimeMillis() - prefs.getLong("time", 0L) < TTL) {
            return initial(app)
        }
        val job = synchronized(this) {
            inFlight?.takeIf { it.isActive } ?: scope.async { fetch(app) }.also { inFlight = it }
        }
        return job.await()
    }

    private suspend fun fetch(context: Context): HomeCatalogState {
        ContentFilter.ensure(context)
        val prefs = context.getSharedPreferences("home_catalog_v24", 0)
        val current = initial(context)
        val merged = runCatching { JSONObject(prefs.getString("json", null) ?: "") }.getOrNull() ?: JSONObject()
        val updated = mutableSetOf<String>()
        fun accept(response: JSONObject) {
            for (key in listOf("hero", "releases", "popular")) {
                if (key in updated) continue
                val raw = response.optString(key)
                val valid = when (key) {
                    "hero" -> HeroSource.banners(raw).isNotEmpty()
                    "releases" -> ReleaseSource.releases(raw, approvedRoutes(context)).isNotEmpty() || response.optBoolean("releaseFeedEmpty", false)
                    else -> PopularSource.banners(raw).isNotEmpty()
                }
                if (valid) {
                    merged.put(key, raw)
                    updated.add(key)
                }
            }
        }
        var apiAnswered = false
        try {
            HomeApiSource.load(context, approvedRoutes(context))?.let { response ->
                apiAnswered = true
                accept(response)
                // A API respondeu: seção vazia é vazia de verdade (não é falha). Não abre o WebView por isso.
                for (key in listOf("hero", "releases", "popular")) if (key !in updated) { if (!merged.has(key)) merged.put(key, "[]"); updated.add(key) }
            }
            val now = System.currentTimeMillis()
            if (!apiAnswered && updated.size < 3 && now - lastWebFallback > 30 * 60_000L) {
                lastWebFallback = now
                withTimeoutOrNull(12_000L) {
                    HeroSource.readMetadata(context, "/", combinedScript) { value ->
                        runCatching { JSONObject(value) }.getOrNull()?.let { accept(it) }
                        updated.size == 3
                    }
                }
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        if (updated.isEmpty()) return current.copy(status = if (current.banners.isEmpty() && current.popular.isEmpty() && current.releases.isEmpty()) "Catálogo indisponível" else "Fonte indisponível • dados em cache")
        val editor = prefs.edit().putString("json", merged.toString())
        if (updated.size == 3) editor.putLong("time", System.currentTimeMillis()) else editor.remove("time")
        editor.apply()
        return decode(context, merged, if (updated.size == 3) "Catálogo atualizado" else "Atualização parcial • ${updated.size}/3 seções")

    }
}
