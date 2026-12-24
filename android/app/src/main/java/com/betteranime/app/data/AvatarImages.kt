package com.betteranime.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fotos de perfil (galeria do painel, foto antiga da conta no Cloudinary/Supabase ou link colado no painel).
 * Cache em memória por link: trocar a foto mostra a nova na hora, sem fechar o app.
 */
/** Banners do perfil (imagens largas, 3:1): cache pequeno e reduzidas para a largura da tela. */
object BannerImages {
    private val cache = LruCache<String, Bitmap>(10)
    private val failed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun peek(url: String): Bitmap? = if (url.startsWith("https://")) cache.get(url) else null
    suspend fun load(url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://") || url.length > 1000) return@withContext null
        cache.get(url)?.let { return@withContext it }
        failed[url]?.let { if (System.currentTimeMillis() - it < 60_000) return@withContext null }
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 12000; c.instanceFollowRedirects = true
            val bytes = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024); var total = 0
                while (true) { val n = input.read(buf); if (n < 0) break; total += n; require(total <= 12 * 1024 * 1024); out.write(buf, 0, n) }
                out.toByteArray()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1000) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull().also { if (it != null) { cache.put(url, it); failed.remove(url) } else failed[url] = System.currentTimeMillis() }
    }
}

object AvatarImages {
    private val cache = LruCache<String, Bitmap>(60)
    private val failed = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun peek(url: String): Bitmap? = if (url.startsWith("https://")) cache.get(url) else null

    suspend fun load(url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://") || url.length > 600) return@withContext null
        cache.get(url)?.let { return@withContext it }
        failed[url]?.let { if (System.currentTimeMillis() - it < 60_000) return@withContext null }
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 10000; c.instanceFollowRedirects = true
            val bytes = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024); var total = 0
                while (true) { val n = input.read(buf); if (n < 0) break; total += n; require(total <= 6 * 1024 * 1024); out.write(buf, 0, n) }
                out.toByteArray()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 320) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull().also { if (it != null) { cache.put(url, it); failed.remove(url) } else failed[url] = System.currentTimeMillis() }
    }
}
