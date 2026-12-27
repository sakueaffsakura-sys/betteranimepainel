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
/**
 * Fotos de perfil e banners guardados no celular (pasta de cache, até ~40 MB): abrem na hora e não gastam
 * internet de novo. O link muda quando a imagem muda (galeria com o hash no nome, foto enviada com ?v=).
 */
object ImageDisk {
    private var dir: java.io.File? = null
    private const val MAX_BYTES = 40L * 1024 * 1024
    fun init(context: android.content.Context) { if (dir == null) dir = java.io.File(context.cacheDir, "perfil_img").apply { mkdirs() } }
    private fun file(url: String): java.io.File? = dir?.let { d ->
        val key = java.security.MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
        java.io.File(d, key)
    }
    fun read(url: String): ByteArray? = runCatching {
        file(url)?.takeIf { it.isFile && it.length() > 0 }?.let { f -> f.setLastModified(System.currentTimeMillis()); f.readBytes() }
    }.getOrNull()
    fun write(url: String, bytes: ByteArray) {
        runCatching {
            val f = file(url) ?: return
            val tmp = java.io.File(f.path + ".tmp"); tmp.writeBytes(bytes); tmp.renameTo(f)
            prune()
        }
    }
    private fun prune() {
        val files = dir?.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_BYTES) return
        for (f in files.sortedBy { it.lastModified() }) { if (total <= MAX_BYTES * 3 / 4) break; total -= f.length(); f.delete() }
    }
    /** Do celular, ou baixa (até [limit] bytes) e guarda. */
    fun bytes(url: String, limit: Int): ByteArray? {
        read(url)?.let { return it }
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 12000; c.instanceFollowRedirects = true
        val bytes = c.inputStream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024); var total = 0
            while (true) { val n = input.read(buf); if (n < 0) break; total += n; require(total <= limit); out.write(buf, 0, n) }
            out.toByteArray()
        }
        // Só guarda se for imagem de verdade.
        val ok = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }.outWidth > 0
        if (ok) write(url, bytes)
        return bytes
    }
}

/** Banners do perfil (imagens largas, 3:1): cache pequeno e reduzidas para a largura da tela. */
object BannerImages {
    private val cache = LruCache<String, Bitmap>(10)
    private val animatedUrls = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    /** GIF ou WebP com animação? (pelo começo do arquivo) */
    private fun isAnimated(b: ByteArray): Boolean {
        if (b.size > 4 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte()) return true
        if (b.size > 21 && String(b, 0, 4, Charsets.ISO_8859_1) == "RIFF" && String(b, 8, 4, Charsets.ISO_8859_1) == "WEBP" &&
            String(b, 12, 4, Charsets.ISO_8859_1) == "VP8X") return (b[20].toInt() and 0x02) != 0
        return false
    }

    /**
     * Banner animado (Android 9+): devolve uma animação nova a cada chamada (cada tela anima a sua).
     * Null quando a imagem não é animada ou o aparelho não anima: aí vale a imagem parada de [load].
     */
    suspend fun animated(url: String): android.graphics.drawable.Drawable? = withContext(Dispatchers.IO) {
        if (android.os.Build.VERSION.SDK_INT < 28 || !url.startsWith("https://") || animatedUrls[url] == false) return@withContext null
        runCatching {
            val bytes = ImageDisk.bytes(url, 25 * 1024 * 1024) ?: return@runCatching null
            if (!isAnimated(bytes)) { animatedUrls[url] = false; return@runCatching null }
            val d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                val w = info.size.width; val h = info.size.height
                if (w > 900 && h > 0) decoder.setTargetSize(900, (h * 900L / w).toInt().coerceAtLeast(1))
            }
            if (d is android.graphics.drawable.AnimatedImageDrawable) { animatedUrls[url] = true; d } else { animatedUrls[url] = false; null }
        }.onFailure { android.util.Log.w("BannerImages", "GIF não animou: $url", it) }.getOrNull()
    }

    private fun videoKey(url: String) =
        java.security.MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }

    /** Capa (um quadro) e proporção de um banner em vídeo. */
    class VideoInfo(val poster: Bitmap?, val ratio: Float?)
    private val videoInfos = LruCache<String, VideoInfo>(16)
    fun peekVideo(url: String): VideoInfo? = videoInfos.get(url)

    /**
     * Um quadro do vídeo e o tamanho dele, sem baixar o vídeo todo (lê só o começo pela internet) — serve de
     * capa enquanto o vídeo carrega e de miniatura na galeria. Fica guardado no celular (cache).
     */
    suspend fun videoInfo(context: android.content.Context, url: String): VideoInfo? = withContext(Dispatchers.IO) {
        videoInfos.get(url)?.let { return@withContext it }
        runCatching {
            val dir = java.io.File(context.cacheDir, "perfil_video").apply { mkdirs() }
            val key = videoKey(url)
            val jpg = java.io.File(dir, "$key.jpg"); val meta = java.io.File(dir, "$key.ratio")
            if (jpg.isFile && meta.isFile) {
                val info = VideoInfo(BitmapFactory.decodeFile(jpg.path), meta.readText().toFloatOrNull())
                videoInfos.put(url, info); return@runCatching info
            }
            val r = android.media.MediaMetadataRetriever()
            try {
                val local = java.io.File(dir, "$key.mp4")
                if (local.isFile && local.length() > 0) r.setDataSource(local.path) else r.setDataSource(url, HashMap())
                var w = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                var h = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rot = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rot == 90 || rot == 270) { val t = w; w = h; h = t }
                val ratio = if (w > 0 && h > 0) w.toFloat() / h else null
                val tw = if (w > 0) minOf(w, 720) else 720
                val th = if (w > 0 && h > 0) (tw.toLong() * h / w).toInt().coerceAtLeast(1) else 405
                // Android 8.1+ já devolve o quadro no tamanho certo; no 7/8.0 pega o quadro e reduz.
                val frame = runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= 27)
                        r.getScaledFrameAtTime(400_000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, tw, th)
                    else r.getFrameAtTime(400_000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?.let { b -> if (b.width > tw) Bitmap.createScaledBitmap(b, tw, th, true).also { if (it !== b) b.recycle() } else b }
                }.getOrNull() ?: runCatching { r.frameAtTime }.getOrNull()
                frame?.let { b -> jpg.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 82, it) } }
                ratio?.let { meta.writeText(it.toString()) }
                VideoInfo(frame, ratio).also { videoInfos.put(url, it) }
            } finally { runCatching { r.release() } }
        }.onFailure { android.util.Log.w("BannerImages", "capa do vídeo não saiu: $url", it) }.getOrNull()
    }

    /** Banner em vídeo: baixa uma vez para o celular (até 35 MB) e toca do arquivo. Guarda os 3 últimos. */
    suspend fun videoFile(context: android.content.Context, url: String): java.io.File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = java.io.File(context.cacheDir, "perfil_video").apply { mkdirs() }
            val key = videoKey(url)
            val file = java.io.File(dir, "$key.mp4")
            if (file.isFile && file.length() > 0) { file.setLastModified(System.currentTimeMillis()); return@runCatching file }
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 20_000; c.instanceFollowRedirects = true
            val tmp = java.io.File(dir, "$key.tmp")
            c.inputStream.use { input -> tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024); var total = 0L
                while (true) { val n = input.read(buf); if (n < 0) break; total += n; require(total <= 35L * 1024 * 1024); out.write(buf, 0, n) }
            } }
            tmp.renameTo(file)
            dir.listFiles { f -> f.name.endsWith(".mp4") }?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }
            file
        }.onFailure { android.util.Log.w("BannerImages", "vídeo do banner não baixou: $url", it) }.getOrNull()
    }
    private val failed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun peek(url: String): Bitmap? = if (url.startsWith("https://")) cache.get(url) else null
    suspend fun load(url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://") || url.length > 1000) return@withContext null
        cache.get(url)?.let { return@withContext it }
        failed[url]?.let { if (System.currentTimeMillis() - it < 60_000) return@withContext null }
        runCatching {
            val bytes = ImageDisk.bytes(url, 25 * 1024 * 1024)!!
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1000) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull().also { if (it != null) { it.prepareToDraw(); cache.put(url, it); failed.remove(url) } else failed[url] = System.currentTimeMillis() }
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
            val bytes = ImageDisk.bytes(url, 6 * 1024 * 1024)!!
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 320) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull().also { if (it != null) { it.prepareToDraw(); cache.put(url, it); failed.remove(url) } else failed[url] = System.currentTimeMillis() }
    }
}
