package com.betteranime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Imagens dos mangás: capas e páginas dos capítulos (ficam no CDN de onde as obras vieram).
 *
 * As páginas de webtoon podem ter mais de 10 mil pixels de altura: em vez de abrir a imagem inteira (estoura a
 * memória e o limite de desenho do Android), o leitor recorta em fatias ([slices]) e abre só as que estão na tela.
 */
object MangaImages {
    /** Altura máxima de cada fatia, em pixels da imagem original. */
    const val SLICE = 1400

    data class Info(val file: File, val width: Int, val height: Int) {
        val slices: Int get() = ((height + SLICE - 1) / SLICE).coerceAtLeast(1)
        fun sliceHeight(i: Int): Int = if (i < slices - 1) SLICE else height - SLICE * (slices - 1)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val permits by lazy { Semaphore(if (Perf.lite) 3 else 5) }
    private val inFlight = ConcurrentHashMap<String, Deferred<Info?>>()
    private val infos = ConcurrentHashMap<String, Info>()
    private val writes = AtomicInteger()
    private val memory = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 6).toInt().coerceIn(24 * 1024 * 1024, 120 * 1024 * 1024)
    ) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }

    fun onTrimMemory(level: Int) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) memory.trimToSize(memory.maxSize() / 3)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) memory.evictAll()
    }

    fun peekInfo(url: String): Info? = infos[url]
    fun sliceKey(info: Info, index: Int, targetWidth: Int) = "${info.file.name}#$index#$targetWidth"
    fun peek(key: String): Bitmap? = memory.get(key)

    private fun folder(context: Context) = File(context.cacheDir, "manga_pages").apply { mkdirs() }
    private fun hash(url: String) = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        .joinToString("") { "%02x".format(it.toInt() and 255) }

    /** Baixa (ou pega do disco) e lê o tamanho. Pedidos da mesma página ao mesmo tempo viram um só. */
    suspend fun info(context: Context, url: String): Info? {
        infos[url]?.let { if (it.file.isFile) return it }
        if (!url.startsWith("https://")) return null
        val app = context.applicationContext
        val created = scope.async(start = CoroutineStart.LAZY) {
            try { fetch(app, url) } finally { inFlight.remove(url) }
        }
        val existing = inFlight.putIfAbsent(url, created)
        if (existing != null) { created.cancel(); return existing.await() }
        created.start()
        return created.await()
    }

    /** Adianta as próximas páginas em segundo plano (na ordem de leitura). */
    fun prefetch(context: Context, urls: List<String>) {
        if (DataSaver.active) return
        val app = context.applicationContext
        urls.forEach { url -> if (!infos.containsKey(url)) scope.async { info(app, url) } }
    }

    private suspend fun fetch(context: Context, url: String): Info? = permits.withPermit {
        val dir = folder(context)
        val file = File(dir, hash(url) + ".img")
        if (!file.isFile || file.length() == 0L) {
            var ok = false
            for (attempt in 0 until 3) {
                ok = runCatching { download(url, dir, file) }.getOrDefault(false)
                if (ok) break
                kotlinx.coroutines.delay(600L * (attempt + 1))
            }
            if (!ok) return@withPermit null
            if (writes.incrementAndGet() % 20 == 0) trim(dir)
        } else file.setLastModified(System.currentTimeMillis())
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, b)
        if (b.outWidth <= 0 || b.outHeight <= 0) { file.delete(); return@withPermit null }
        Info(file, b.outWidth, b.outHeight).also { infos[url] = it }
    }

    private fun download(url: String, dir: File, target: File): Boolean {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) BetterAnimeApp/" + com.betteranime.app.BuildConfig.VERSION_CODE)
        c.setRequestProperty("Accept", "image/webp,image/avif,image/*,*/*;q=0.8")
        try {
            if (c.responseCode !in 200..299) return false
            val temp = File.createTempFile("page", ".tmp", dir)
            try {
                c.inputStream.use { input -> temp.outputStream().use { input.copyTo(it, 64 * 1024) } }
                if (temp.length() == 0L) return false
                return temp.renameTo(target) || run { temp.copyTo(target, overwrite = true); true }
            } finally { temp.delete() }
        } finally { c.disconnect() }
    }

    /** Mantém no máximo ~250 MB de páginas no aparelho (apaga as mais antigas). */
    private fun trim(dir: File) = synchronized(this) {
        val files = dir.listFiles { f -> f.extension == "img" }.orEmpty().sortedByDescending { it.lastModified() }
        var bytes = 0L
        files.forEach { f -> bytes += f.length(); if (bytes > 250L * 1024 * 1024) f.delete() }
    }

    private fun sampleFor(width: Int, target: Int): Int {
        var s = 1
        while (width / (s * 2) >= target) s *= 2
        return s
    }

    /** Uma fatia da página, na largura da tela (ou menor, se a imagem for mais estreita). */
    suspend fun slice(info: Info, index: Int, targetWidth: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = sliceKey(info, index, targetWidth)
        memory.get(key)?.let { return@withContext it }
        val top = index * SLICE
        val rect = Rect(0, top, info.width, (top + info.sliceHeight(index)).coerceAtMost(info.height))
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleFor(info.width, targetWidth)
            inPreferredConfig = if (Perf.lite) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        }
        val bmp = runCatching {
            val decoder = if (Build.VERSION.SDK_INT >= 31) BitmapRegionDecoder.newInstance(info.file.path)
                else @Suppress("DEPRECATION") BitmapRegionDecoder.newInstance(info.file.path, false)
            try { decoder.decodeRegion(rect, opts) } finally { decoder.recycle() }
        }.getOrNull() ?: runCatching {
            // Formato que não recorta (GIF): abre inteira e corta aqui (só acontece com páginas pequenas).
            BitmapFactory.decodeFile(info.file.path, opts)?.let { full ->
                val s = opts.inSampleSize
                val y = (rect.top / s).coerceAtMost(full.height - 1)
                val h = (rect.height() / s).coerceIn(1, full.height - y)
                Bitmap.createBitmap(full, 0, y, full.width, h)
            }
        }.getOrNull()
        bmp?.also { it.prepareToDraw(); memory.put(key, it) }
    }

    /** Página inteira cabendo na tela (modo Páginas). */
    suspend fun fit(info: Info, maxWidth: Int, maxHeight: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "${info.file.name}#fit#$maxWidth#$maxHeight"
        memory.get(key)?.let { return@withContext it }
        var s = 1
        while (info.width / (s * 2) >= maxWidth && info.height / (s * 2) >= maxHeight / 2) s *= 2
        // Limite de desenho do Android: nenhuma imagem maior que ~8 mil pixels de altura.
        while (info.height / s > 8000) s *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = s
            inPreferredConfig = if (Perf.lite) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        }
        runCatching { BitmapFactory.decodeFile(info.file.path, opts) }.getOrNull()?.also { it.prepareToDraw(); memory.put(key, it) }
    }

    /** Capas: tamanho pequeno, guardadas na memória. */
    suspend fun cover(context: Context, url: String, targetWidth: Int = 360): Bitmap? {
        if (url.isBlank()) return null
        val key = "cover#$url#$targetWidth"
        memory.get(key)?.let { return it }
        val info = info(context, url) ?: return null
        return withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleFor(info.width, targetWidth) }
            runCatching { BitmapFactory.decodeFile(info.file.path, opts) }.getOrNull()?.also { it.prepareToDraw(); memory.put(key, it) }
        }
    }
    fun peekCover(url: String, targetWidth: Int = 360): Bitmap? = memory.get("cover#$url#$targetWidth")
}
