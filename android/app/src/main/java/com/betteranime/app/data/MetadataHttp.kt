package com.betteranime.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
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

    // Respostas recentes em memória (só corpos pequenos) e pedidos idênticos simultâneos compartilhados:
    // abrir o mesmo anime pela Home, pelo diálogo e pelo player gera uma única requisição.
    private const val CACHE_TTL_MS = 90_000L
    private const val CACHE_MAX_BODY = 768 * 1024
    private val cache = android.util.LruCache<String, Pair<Long, Response>>(48)
    private val inflight = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<Response>>()
    private val shared = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /** Remove o cache em memória de um endereço (usado em "tentar novamente"). */
    fun invalidate(endpoint: String) { cache.remove(endpoint) }

    suspend fun request(endpoint: String, fresh: Boolean = false): Response {
        val now = System.currentTimeMillis()
        if (!fresh) cache.get(endpoint)?.takeIf { now - it.first < CACHE_TTL_MS }?.let { return it.second }
        if (now < limitedUntil.get()) return Response(status = 429, error = "Limite temporário de solicitações (HTTP 429)")
        val job = inflight.computeIfAbsent(endpoint) {
            shared.async {
                try {
                    requests.withPermit { execute(endpoint) }.also { r ->
                        if (r.body != null && r.body.length <= CACHE_MAX_BODY) cache.put(endpoint, System.currentTimeMillis() to r)
                    }
                } finally { inflight.remove(endpoint) }
            }
        }
        return job.await()
    }

    private suspend fun execute(endpoint: String): Response = withContext(Dispatchers.IO) {
        try {
            val url = URL(endpoint)
            // Só a API pública e a função do Supabase que serve as obras próprias do painel.
            val edge = url.host == "rexhwwqjmblsmwfyfnwo.supabase.co" && url.path == "/functions/v1/anime-api"
            if (url.protocol != "https" || (url.host != "api.animefire.one" && !edge) ||
                url.userInfo != null || url.port !in setOf(-1,443)) return@withContext Response(error = "Endereço inválido")
            val conn = url.openConnection() as HttpsURLConnection
            var ok = false
            try {
                conn.requestMethod = "GET"
                conn.connectTimeout = 6500
                conn.readTimeout = 6500
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("Accept", "application/json, text/plain")
                conn.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9")
                conn.setRequestProperty("User-Agent", "BetterAnime/52 (Android; +app)")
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
                ok = true
                Response(body, status, ageSeconds = conn.getHeaderField("Age")?.toLongOrNull()?.takeIf { it >= 0 })
            } finally {
                // Sem disconnect() no sucesso: o socket HTTPS volta ao pool e a próxima requisição não refaz o handshake TLS.
                if (!ok) conn.disconnect()
            }
        } catch (e: CancellationException) { throw e }
        catch (_: SocketTimeoutException) { Response(error = "Tempo de conexão esgotado") }
        catch (_: UnknownHostException) { Response(error = "Servidor não encontrado") }
        catch (_: SSLException) { Response(error = "Falha na conexão segura") }
        catch (_: Exception) { Response(error = "Falha de conexão") }
    }
}
