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
    private val API = listOf("https://api.pcloud.com", "https://eapi.pcloud.com") // EUA e Europa
    private const val TTL = 20 * 60_000L // o endereço vale horas; renova antes para o caso de trocar de rede
    private val cache = android.util.LruCache<String, Pair<Long, String>>(64)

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
}
