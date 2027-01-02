package com.betteranime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.net.Uri
import com.betteranime.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume

data class HeroBanner(val title: String, val alternative: String, val imageUrl: String, val path: String)
private data class HeroEntry(val title: String, val alternative: String, val image: String, val path: String)

/** Somente metadados de destaque. Não extrai episódios, streams ou credenciais. */
object HeroSource {
    private const val SOURCE = "https://animefire.one/"
    private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024

    // Os cartões são inseridos pelo JavaScript do site, não por XML Android.
    internal val script = """
        (() => JSON.stringify(Array.from(document.querySelectorAll('app-home-hero app-hero-backdrop')).slice(0, 10).map(card => {
          const a = card.querySelector('a[title][href^="/anime/"]');
          const img = card.querySelector('picture img');
          const alt = card.querySelector('h2');
          return {title: a?.getAttribute('title') || a?.textContent?.trim() || '',
                  path: a?.getAttribute('href') || '',
                  alternative: alt?.getAttribute('title') || alt?.textContent?.trim() || '',
                  image: img?.getAttribute('src') || ''};
        }).filter(x => x.title && x.image)))()
    """.trimIndent()

    internal fun banners(json: String): List<HeroBanner> = parse(json).take(5).map {
        HeroBanner(it.title, it.alternative, it.image, it.path)
    }

    internal fun imageAllowed(url: String): Boolean {
        val uri = Uri.parse(url)
        // TMDB e as capas que o admin envia no painel (pasta /uploads/ do site; as antigas ficaram no Supabase).
        return uri.scheme == "https" && ((uri.host == "image.tmdb.org" && uri.path?.startsWith("/t/p/") == true) ||
            (uri.host == "betteranime.org" && uri.path?.startsWith("/uploads/") == true) ||
            (uri.host == "rexhwwqjmblsmwfyfnwo.supabase.co" && uri.path?.startsWith("/storage/v1/object/public/appearance/") == true))
    }

    private fun parse(json: String): List<HeroEntry> = runCatching {
        val list = JSONArray(json)
        (0 until minOf(list.length(), 10)).mapNotNull { index ->
            val item = list.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title").trim().take(180)
            val image = item.optString("image").replace("/t/p/original/", "/t/p/w1280/")
            val path = item.optString("path")
            if (!imageAllowed(image) || !validDetailPath(path)) null
            else HeroEntry(title, item.optString("alternative").trim().take(180), image, path)
        }.distinctBy { it.title }
    }.getOrDefault(emptyList())

    internal fun validDetailPath(path: String) = path.matches(Regex("/anime/[A-Za-z0-9_-]{1,80}"))

    internal suspend fun readMetadata(context: Context, pagePath: String, script: String, ready: (String) -> Boolean): String? = withContext(Dispatchers.Main) {
        require(pagePath == "/" || pagePath == "/animes/lancamentos" || validDetailPath(pagePath))
        val web = WebView(context)
        try {
            web.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                javaScriptCanOpenWindowsAutomatically = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                mediaPlaybackRequiresUserGesture = true
                blockNetworkImage = true
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)
            web.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.isForMainFrame && (request.url.scheme != "https" || request.url.host != "animefire.one" ||
                        request.url.path != pagePath)

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val host = request.url.host.orEmpty()
                    val path = request.url.path.orEmpty().lowercase()
                    val allowed = request.url.scheme == "https" &&
                        (host == "animefire.one" || host.endsWith(".animefire.one")) &&
                        !path.matches(Regex(".*\\.(m3u8|mpd|mp4|webm|ts|m4s|mp3|aac|woff2?|ttf|otf|ico)$"))
                    return if (allowed) null else WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                }
            }
            web.loadUrl(SOURCE.trimEnd('/') + pagePath)
            repeat(75) {
                delay(150)
                val raw = suspendCancellableCoroutine<String> { cont ->
                    web.evaluateJavascript(script) { result ->
                        if (cont.isActive) cont.resume(result ?: "null")
                    }
                }
                val value = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
                if (value != null && ready(value)) return@withContext value
            }
            null
        } finally {
            web.stopLoading()
            web.destroy()
        }
    }

    /** Baixa os bytes da imagem. Não chama disconnect() no sucesso, para o pool reaproveitar a conexão TLS. */
    // Algumas operadoras bloqueiam o image.tmdb.org no DNS (o navegador contorna com DNS seguro, o app não).
    // Se a TMDB não responder, a mesma imagem vem por um espelho de imagens (CDN pública).
    private val tmdbMirrors = listOf("https://wsrv.nl/?url=", "https://images.weserv.nl/?url=")
    @Volatile private var tmdbBlockedUntil = 0L

    internal fun getBytes(url: String): ByteArray? {
        if (!imageAllowed(url)) return null
        val tmdb = url.startsWith("https://image.tmdb.org/t/p/")
        // Depois de uma falha da TMDB, vai direto ao espelho por 10 min (não espera o tempo limite toda vez).
        if (!tmdb || System.currentTimeMillis() > tmdbBlockedUntil) {
            fetchBytes(url)?.let { return it }
            if (!tmdb) return null
            tmdbBlockedUntil = System.currentTimeMillis() + 10 * 60_000L
        }
        val target = java.net.URLEncoder.encode(url.removePrefix("https://"), "UTF-8")
        for (mirror in tmdbMirrors) fetchBytes(mirror + target)?.let { return it }
        // Espelho falhou também: tenta a TMDB de novo na próxima imagem.
        tmdbBlockedUntil = 0L
        return null
    }

    private fun fetchBytes(url: String): ByteArray? = runCatching {
        val conn = URL(url).openConnection() as HttpsURLConnection
        var ok = false
        try {
            conn.connectTimeout = 6000
            conn.readTimeout = 8000
            conn.instanceFollowRedirects = false
            if (conn.responseCode != 200 || conn.contentLengthLong > MAX_IMAGE_BYTES ||
                !conn.contentType.orEmpty().startsWith("image/")) return null
            val bytes = conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16384)
                var count = input.read(buffer)
                while (count != -1) {
                    if (out.size() + count > MAX_IMAGE_BYTES) return null
                    out.write(buffer, 0, count)
                    count = input.read(buffer)
                }
                out.toByteArray()
            }
            ok = true
            bytes
        } finally { if (!ok) conn.disconnect() }
    }.getOrNull()

    private fun sampleFor(width: Int, height: Int): Int {
        // Modo leve (TV/pouca memória): até 800 px de altura. Capa grande do TMDB (1170 px) ocupa 1/4 da memória
        // e chega à placa de vídeo bem mais rápido; banners (720 px) ficam iguais.
        val maxH = if (Perf.lite) 800 else 1280
        var sample = 1
        while (width / sample > 1280 || height / sample > maxH) sample *= 2
        return sample
    }

    /** JPEG não tem transparência: RGB_565 usa metade da memória por imagem, sem diferença visível em capas. */
    private fun BitmapFactory.Options.opaque(bounds: BitmapFactory.Options) {
        if (bounds.outMimeType == "image/jpeg") inPreferredConfig = Bitmap.Config.RGB_565
    }

    internal fun decodeBytes(bytes: ByteArray): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight); opaque(bounds) })
    }.getOrNull()?.also { it.prepareToDraw() }

    internal fun decodeFile(path: String): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        BitmapFactory.decodeFile(path,
            BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight); opaque(bounds) })
    }.getOrNull()?.also { it.prepareToDraw() }

    internal fun getBitmap(url: String): Bitmap? = getBytes(url)?.let { decodeBytes(it) }
}
