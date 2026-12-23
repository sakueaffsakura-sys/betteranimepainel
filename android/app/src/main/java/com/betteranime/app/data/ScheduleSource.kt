package com.betteranime.app.data

import android.content.Context
import com.betteranime.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray

/** Um anime do calendário: título, rota, capa, horário aproximado ("10:15") e se é estreia de temporada. */
data class ScheduleEntry(
    val title: String, val path: String, val imageUrl: String = "",
    val time: String = "", val newSeason: Boolean = false,
)

object ScheduleSource {
    private const val PAGE = "/animes/lancamentos"
    private val script = """
      (() => {
        const days = ['domingo','segunda-feira','terça-feira','quarta-feira','quinta-feira','sexta-feira','sábado'];
        const sections = Array.from(document.querySelectorAll('section')).filter(s =>
          days.includes(s.querySelector('app-carousel-header h2')?.textContent.trim().toLowerCase()) &&
          s.querySelector('app-anime-grid'));
        if (!sections.length) return '';
        const rows = sections.map(s => ({
          day:days.indexOf(s.querySelector('app-carousel-header h2').textContent.trim().toLowerCase()),
          entries:Array.from(s.querySelectorAll('app-anime-grid app-anime-card')).map(c => ({
            title:c.querySelector('h3')?.textContent.trim() || '',
            path:c.querySelector('a[href^="/anime/"]')?.getAttribute('href') || ''
          })).filter(x=>x.title && x.path)
        }));
        return JSON.stringify(rows);
      })()
    """.trimIndent()

    private val timePattern = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")
    private fun timeOk(t: String) = timePattern.matches(t)

    private var cache: Map<Int, List<ScheduleEntry>> = emptyMap()
    private var cachedAt = 0L

    private fun parse(json: String, approvedPaths: Map<String, String>? = null): Map<Int, List<ScheduleEntry>> = runCatching {
        val array = JSONArray(json)
        (0 until minOf(array.length(), 7)).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            val day = obj.optInt("day", -1)
            if (day !in 0..6) return@mapNotNull null
            val rows = obj.optJSONArray("entries")
            val entries = (0 until minOf(rows?.length() ?: 0, 100)).mapNotNull { j ->
                val item = rows?.optJSONObject(j) ?: return@mapNotNull null
                val title = item.optString("title").trim().take(180)
                val path = item.optString("path")
                if (title.isBlank() || (approvedPaths != null && approvedPaths[title] != path) ||
                    !HeroSource.validDetailPath(path) || !ContentFilter.allowsPath(path) || !ContentFilter.allowsTitle(title)) null
                else ScheduleEntry(
                    title, path, item.optString("poster").takeIf { HeroSource.imageAllowed(it) }.orEmpty(),
                    time = item.optString("time").takeIf { timeOk(it) }.orEmpty(), newSeason = item.optBoolean("new", false),
                )
            }.distinctBy { it.path }
                // Em ordem de horário; quem não tem horário vai para o fim.
                .sortedBy { it.time.ifBlank { "99:99" } }
            day to entries
        }.toMap()
    }.getOrDefault(emptyMap())

    fun approvedEntries(context: Context): Map<Int, List<ScheduleEntry>> =
        parse(context.resources.openRawResource(R.raw.schedule_approved).bufferedReader().use { it.readText() })

    fun snapshot(context: Context): Map<Int, List<ScheduleEntry>> {
        val raw = context.getSharedPreferences("schedule_live_v24", 0).getString("json", null) ?: return emptyMap()
        return parse(raw, approvedEntries(context).values.flatten().associate { it.title to it.path })
    }

    suspend fun load(context: Context): Map<Int, List<ScheduleEntry>> {
        ContentFilter.ensure(context)
        if (cache.isNotEmpty() && System.currentTimeMillis() - cachedAt < 15 * 60 * 1000L) return cache
        val backup = approvedEntries(context)
        // A lista de títulos revisados fica na reserva: a página não informa a faixa etária.
        val approvedPaths = backup.values.flatten().associate { it.title to it.path }
        val prefs = context.getSharedPreferences("schedule_live_v24", 0)
        val endpoint = context.getString(R.string.schedule_api_endpoint)
        fun accept(raw: String): Map<Int, List<ScheduleEntry>>? {
            val parsed = parse(raw, approvedPaths)
            if (parsed.values.none { it.isNotEmpty() }) return null
            val old = snapshot(context).values.flatten().associateBy { it.path }
            val merged = parsed.mapValues { (_, entries) -> entries.map { entry ->
                val before = old[entry.path]
                entry.copy(
                    imageUrl = entry.imageUrl.ifBlank { before?.imageUrl.orEmpty() },
                    time = entry.time.ifBlank { before?.time.orEmpty() },
                )
            } }
            val normalized = JSONArray(merged.map { (day, entries) ->
                org.json.JSONObject().put("day", day).put("entries", JSONArray(entries.map {
                    org.json.JSONObject().put("title", it.title).put("path", it.path).put("poster", it.imageUrl)
                        .put("time", it.time).put("new", it.newSeason)
                }))
            }).toString()
            prefs.edit().putString("json", normalized).remove("verified_endpoint").apply()
            cache = merged
            cachedAt = System.currentTimeMillis()
            return merged
        }
        ScheduleApiSource.load(endpoint, approvedPaths)?.let { accept(it)?.let { found -> return found } }
        val result = try {
            withTimeoutOrNull(14_000L) {
                HeroSource.readMetadata(context, PAGE, script) { raw ->
                    val parsed = parse(raw, approvedPaths)
                    parsed.keys == (0..6).toSet() && parsed.values.any { it.isNotEmpty() }
                }
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        result?.let { accept(it)?.let { found -> return found } }
        return cache.ifEmpty { snapshot(context) }
    }
}
