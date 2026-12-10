package com.betteranime.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicLong
import java.net.URL
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException
import org.json.JSONTokener

/** Transporte HTTPS limitado a metadados públicos, sem credenciais ou redirecionamentos. */
internal object MetadataHttp {
    private const val MAX_BYTES = 4 * 1024 * 1024
    private val requests = Semaphore(4)
    private val limitedUntil = AtomicLong(0L)
    internal data class Response(val body: String? = null, val status: Int? = null, val error: String? = null, val ageSeconds: Long? = null)

    suspend fun get(endpoint: String): String? = request(endpoint).body

    suspend fun request(endpoint: String): Response = requests.withPermit {
        if (System.currentTimeMillis() < limitedUntil.get()) Response(status = 429, error = "Limite temporário de solicitações (HTTP 429)")
        else execute(endpoint)
    }

    private suspend fun execute(endpoint: String): Response = withContext(Dispatchers.IO) {
        try {
            val url = URL(endpoint)
            if (url.protocol != "https" || url.host != "api.animefire.one" ||
                url.userInfo != null || url.port !in setOf(-1,443)) return@withContext Response(error = "Endereço inválido")
            val conn = url.openConnection() as HttpsURLConnection
            try {
                conn.requestMethod = "GET"
                conn.connectTimeout = 6500
                conn.readTimeout = 6500
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("Accept", "application/json, text/plain")
                conn.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9")
                conn.setRequestProperty("User-Agent", "BetterAnime/51 (Android; +app)")
                conn.useCaches = false
                val status = conn.responseCode
                if (status == 429) {
                    val seconds = conn.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1L, 300L) ?: 60L
                    limitedUntil.set(System.currentTimeMillis() + seconds * 1000)
                }
                if (status != 200) return@withContext Response(status = status, error = "HTTP $status")
                if (conn.contentLengthLong > MAX_BYTES) return@withContext Response(status = status, error = "Resposta muito grande")
                val body = conn.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (out.size() + count > MAX_BYTES) return@withContext Response(status = status, error = "Resposta muito grande")
                        out.write(buffer, 0, count)
                    }
                    out.toString("UTF-8").trim().removePrefix("\uFEFF")
                }
                val type = conn.contentType.orEmpty().substringBefore(';').trim().lowercase()
                if (type !in setOf("application/json", "text/json", "text/plain") && !type.endsWith("+json"))
                    return@withContext Response(status = status, error = "Resposta não é JSON")
                val valid = runCatching {
                    val parser = JSONTokener(body)
                    val value = parser.nextValue()
                    (value is org.json.JSONObject || value is org.json.JSONArray || value is Number) && parser.nextClean() == '\u0000'
                }.getOrDefault(false)
                if (!valid) return@withContext Response(status = status, error = "JSON inválido")
                Response(body, status, ageSeconds = conn.getHeaderField("Age")?.toLongOrNull()?.takeIf { it >= 0 })
            } finally { conn.disconnect() }
        } catch (e: CancellationException) { throw e }
        catch (_: SocketTimeoutException) { Response(error = "Tempo de conexão esgotado") }
        catch (_: UnknownHostException) { Response(error = "Servidor não encontrado") }
        catch (_: SSLException) { Response(error = "Falha na conexão segura") }
        catch (_: Exception) { Response(error = "Falha de conexão") }
    }
}
