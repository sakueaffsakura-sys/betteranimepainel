package com.betteranime.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Episódios guardados no pCloud (painel > Obras, tipo "pCloud").
 * O painel salva só o link compartilhado (arquivo, ou pasta + "#fileid=N"). O endereço do MP4 é pedido
 * aqui, pelo próprio celular, porque o pCloud amarra esse endereço ao IP de quem pediu. O pedido vai
 * sem Referer (o pCloud recusa pedidos que dizem vir de outro site, erro 7010).
 */
object PCloud {
    @Volatile private var hlsDir: java.io.File? = null
    /** Pasta dos playlists M3U8 reescritos (fica em files: o Android não apaga, e o download offline continua tocando). */
    fun init(context: android.content.Context) {
        if (hlsDir == null) hlsDir = java.io.File(context.filesDir, "pcloud_hls").apply { mkdirs() }
    }
    private val API = listOf("https://api.pcloud.com", "https://eapi.pcloud.com") // EUA e Europa
    private const val TTL = 20 * 60_000L // o endereço vale horas; renova antes para o caso de trocar de rede
    private val cache = android.util.LruCache<String, Pair<Long, String>>(800) // links e pedaços de M3U8

    fun isLink(url: String): Boolean = ref(url) != null

    private fun ref(url: String): Pair<String, String?>? = runCatching {
        val u = URL(url)
        if (u.protocol != "https" || !Regex("(^|\\.)pcloud\\.(link|com)$", RegexOption.IGNORE_CASE).containsMatchIn(u.host)) return null
        val query = u.query.orEmpty().split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        val code = query["code"]?.takeIf { Regex("^[A-Za-z0-9_-]{6,80}$").matches(it) } ?: return null
        val fileId = (Regex("fileid=(\\d+)").find(u.ref.orEmpty())?.groupValues?.get(1) ?: query["fileid"])
            ?.takeIf { Regex("^\\d{1,20}$").matches(it) }
        code to fileId
    }.getOrNull()

    /** Endereço direto do vídeo, ou null se o link não existe ou o tráfego do mês acabou. */
    suspend fun resolve(shareUrl: String): String? = withContext(Dispatchers.IO) {
        cache.get(shareUrl)?.takeIf { System.currentTimeMillis() - it.first < TTL }?.let { return@withContext it.second }
        val (code, fileId) = ref(shareUrl) ?: return@withContext null
        for (host in API) {
            val q = "code=" + URLEncoder.encode(code, "UTF-8") + (fileId?.let { "&fileid=$it" } ?: "")
            val json = runCatching {
                val c = URL("$host/getpublinkdownload?$q").openConnection() as HttpURLConnection
                c.connectTimeout = 8_000; c.readTimeout = 10_000
                c.setRequestProperty("Accept", "application/json")
                try { JSONObject(c.inputStream.bufferedReader().use { it.readText().take(20_000) }) } finally { c.disconnect() }
            }.getOrNull() ?: continue
            val result = json.optInt("result", -1)
            if (result == 0) {
                val hosts = json.optJSONArray("hosts")
                val path = json.optString("path")
                val h = hosts?.optString(0).orEmpty()
                if (h.isNotBlank() && path.startsWith("/") && Regex("^[a-z0-9.-]+\\.pcloud\\.com$").matches(h)) {
                    val url = "https://$h$path"
                    cache.put(shareUrl, System.currentTimeMillis() to url)
                    return@withContext url
                }
                return@withContext null
            }
            // 7001/7002: o link é da outra região (EUA x Europa). Outro erro (tráfego acabou etc.) não muda.
            if (result != 7001 && result != 7002) return@withContext null
        }
        null
    }

    // ---------- M3U8 guardado no pCloud ----------
    // No pCloud cada arquivo tem o próprio endereço: o playlist (Ep1/1x1.m3u8) aponta para "1x1_0000.ts", que lá não existe
    // como caminho. Então o playlist é baixado, cada pedaço vira "pcloud://seg/código/fileid" e o player pede o endereço
    // de cada pedaço na hora de baixá-lo (PlayerFactory). O que fica no cache do player usa esse nome fixo.

    private class Listing(val at: Long, val dirOf: Map<Long, String>, val byDir: Map<String, Map<String, Long>>)
    private val listings = android.util.LruCache<String, Listing>(6)

    private fun api(method: String, q: String): JSONObject? {
        for (host in API) {
            val json = runCatching {
                val c = URL("$host/$method?$q").openConnection() as HttpURLConnection
                c.connectTimeout = 8_000; c.readTimeout = 20_000
                c.setRequestProperty("Accept", "application/json")
                try { JSONObject(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
            }.getOrNull() ?: continue
            val result = json.optInt("result", -1)
            if (result == 0) return json
            if (result != 7001 && result != 7002) return null
        }
        return null
    }

    /** Lista da pasta compartilhada (todos os arquivos com o fileid), guardada por 10 min. */
    private fun listing(code: String): Listing? {
        listings.get(code)?.takeIf { System.currentTimeMillis() - it.at < 10 * 60_000L }?.let { return it }
        val meta = api("showpublink", "code=" + URLEncoder.encode(code, "UTF-8"))?.optJSONObject("metadata") ?: return null
        val dirOf = HashMap<Long, String>()
        val byDir = HashMap<String, HashMap<String, Long>>()
        fun walk(node: JSONObject, dir: String) {
            val items = node.optJSONArray("contents") ?: return
            for (i in 0 until items.length()) {
                val it = items.optJSONObject(i) ?: continue
                val name = it.optString("name")
                if (it.optBoolean("isfolder")) walk(it, if (dir.isEmpty()) name else "$dir/$name")
                else {
                    val id = it.optLong("fileid", -1L).takeIf { v -> v > 0 } ?: continue
                    dirOf[id] = dir
                    byDir.getOrPut(dir) { HashMap() }[name] = id
                }
            }
        }
        walk(meta, "")
        return Listing(System.currentTimeMillis(), dirOf, byDir).also { listings.put(code, it) }
    }

    private fun download(url: String, max: Int = 4 * 1024 * 1024): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8_000; c.readTimeout = 15_000
        try {
            require(c.responseCode in 200..299) { "HTTP ${c.responseCode}" }
            val bytes = c.inputStream.use { it.readBytes() }
            require(bytes.size <= max) { "playlist grande demais" }
            return String(bytes, Charsets.UTF_8)
        } finally { c.disconnect() }
    }

    private fun directBlocking(code: String, fileId: Long): String? {
        val key = "$code#$fileId"
        cache.get(key)?.takeIf { System.currentTimeMillis() - it.first < TTL }?.let { return it.second }
        val json = api("getpublinkdownload", "code=" + URLEncoder.encode(code, "UTF-8") + "&fileid=$fileId") ?: return null
        val h = json.optJSONArray("hosts")?.optString(0).orEmpty()
        val path = json.optString("path")
        if (h.isBlank() || !path.startsWith("/") || !Regex("^[a-z0-9.-]+\\.pcloud\\.com$").matches(h)) return null
        return "https://$h$path".also { cache.put(key, System.currentTimeMillis() to it) }
    }

    /** Endereço de um pedaço "pcloud://seg/código/fileid" (chamado pelo player, fora da tela). O código vai no caminho, que mantém maiúsculas. */
    fun segmentUrl(uri: android.net.Uri): String? {
        val seg = uri.pathSegments
        val code = seg.getOrNull(0)?.takeIf { Regex("^[A-Za-z0-9_-]{6,80}$").matches(it) } ?: return null
        val id = seg.getOrNull(1)?.toLongOrNull() ?: return null
        return directBlocking(code, id)
    }

    /**
     * Prepara um M3U8 do pCloud para o player: baixa o playlist (e os de vídeo/áudio, se houver),
     * troca cada pedaço pelo nome fixo "pcloud://…" e devolve o playlist salvo no aparelho.
     */
    suspend fun prepareHls(shareUrl: String, directUrl: String): android.net.Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val (code, fileIdText) = ref(shareUrl) ?: return@runCatching null
            val fileId = fileIdText?.toLongOrNull() ?: return@runCatching null
            val l = listing(code) ?: return@runCatching null
            val dir = l.dirOf[fileId] ?: return@runCatching null
            val files = l.byDir[dir] ?: return@runCatching null
            val mainName = files.entries.firstOrNull { it.value == fileId }?.key ?: return@runCatching null
            val base = hlsDir ?: return@runCatching null
            val out = java.io.File(base, "${code.takeLast(12)}_$fileId").apply { deleteRecursively(); mkdirs() }
            // Troca cada pedaço pelo endereço pcloud://seg/... Se faltar um pedaço (vídeo ainda subindo),
            // toca até ali em vez de não abrir nada; o resto entra sozinho quando terminar de subir.
            fun rewriteMedia(text: String): String {
                val out = ArrayList<String>()
                val pending = ArrayList<String>()
                for (raw in text.lineSequence()) {
                    val line = raw.trim()
                    if (line.isEmpty()) continue
                    if (line.startsWith("#")) {
                        val perSegment = line.startsWith("#EXTINF") || line.startsWith("#EXT-X-BYTERANGE") ||
                            line.startsWith("#EXT-X-DISCONTINUITY") || line.startsWith("#EXT-X-PROGRAM-DATE-TIME")
                        if (perSegment) pending += raw else if (line != "#EXT-X-ENDLIST") out += raw
                        continue
                    }
                    val name = line.substringBefore('?').substringAfterLast('/')
                    val id = files[name] ?: runCatching { files[java.net.URLDecoder.decode(name.replace("+", "%2B"), "UTF-8")] }.getOrNull() ?: break
                    out += pending; pending.clear()
                    out += "pcloud://seg/$code/$id"
                }
                require(out.any { it.startsWith("pcloud://") }) { "nenhum pedaço do vídeo está na pasta do pCloud" }
                out += "#EXT-X-ENDLIST"
                return out.joinToString("\n")
            }
            val main = download(directUrl)
            require(main.trimStart().startsWith("#EXTM3U")) { "não é um playlist M3U8" }
            if (main.contains("#EXT-X-STREAM-INF") || main.contains("#EXT-X-MEDIA:")) {
                // Master: baixa os playlists de vídeo e de cada áudio (os nomes ficam iguais, lado a lado no aparelho).
                val children = LinkedHashSet<String>()
                val lines = main.lines()
                lines.forEachIndexed { i, raw ->
                    val t = raw.trim()
                    Regex("URI=\"([^\"]+)\"").find(t)?.let { children += it.groupValues[1] }
                    if (t.startsWith("#EXT-X-STREAM-INF")) lines.getOrNull(i + 1)?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("#") }?.let { children += it }
                }
                for (child in children) {
                    val name = child.substringBefore('?').substringAfterLast('/')
                    require(Regex("^[^/\\\\]{1,120}\\.m3u8$", RegexOption.IGNORE_CASE).matches(name)) { "playlist estranho: $name" }
                    val id = files[name] ?: error("playlist $name não está na pasta")
                    val direct = directBlocking(code, id) ?: error("sem link para $name")
                    java.io.File(out, name).writeText(rewriteMedia(download(direct)))
                }
                java.io.File(out, mainName).writeText(lines.joinToString("\n") { raw ->
                    val t = raw.trim(); if (t.isNotEmpty() && !t.startsWith("#")) t.substringBefore('?').substringAfterLast('/') else raw.replace(Regex("URI=\"([^\"]*/)?([^\"/?]+)(\\?[^\"]*)?\""), "URI=\"$2\"")
                })
            } else java.io.File(out, mainName).writeText(rewriteMedia(main))
            android.net.Uri.fromFile(java.io.File(out, mainName))
        }.onFailure { android.util.Log.w("PCloud", "M3U8 do pCloud não preparou", it) }.getOrNull()
    }
}
