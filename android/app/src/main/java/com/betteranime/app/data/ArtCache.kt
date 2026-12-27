package com.betteranime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

object ArtCache {
    private val memory = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 8).toInt().coerceIn(24 * 1024 * 1024, 96 * 1024 * 1024)
    ) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val permits by lazy { Semaphore(if (Perf.lite) 3 else 6) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Deferred<Bitmap?>>()
    private val writes = AtomicInteger()

    fun peek(url: String): Bitmap? = memory.get(url)

    /** Pressão de memória do sistema: libera metade (ou tudo, em segundo plano) do cache de imagens. */
    fun onTrimMemory(level: Int) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) memory.trimToSize(memory.maxSize() / 2)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) memory.evictAll()
    }

    /** Começa a baixar/decodificar as imagens em segundo plano, na ordem recebida. */
    fun prefetch(context: Context, urls: List<String>) {
        val app = context.applicationContext
        // Economia de dados: não baixa antes da hora (cada capa vem só quando aparece na tela).
        if (DataSaver.active) return
        // Modo leve: adianta só as primeiras (o resto vem quando aparece), sem ocupar o processador na abertura.
        urls.filter { it.isNotBlank() }.distinct().take(if (Perf.lite) 8 else Int.MAX_VALUE).forEach { url -> scope.launch { load(app, url) } }
    }

    /** Pedidos simultâneos da mesma URL (card + prefetch) compartilham um único download. */
    suspend fun load(context: Context, url: String): Bitmap? {
        if (!HeroSource.imageAllowed(url)) return null
        peek(url)?.let { return it }
        val app = context.applicationContext
        val created = scope.async(start = CoroutineStart.LAZY) {
            try { fetch(app, url) } finally { inFlight.remove(url) }
        }
        val existing = inFlight.putIfAbsent(url, created)
        if (existing != null) {
            created.cancel()
            return existing.await()
        }
        created.start()
        return created.await()
    }

    private suspend fun fetch(context: Context, url: String): Bitmap? = permits.withPermit {
        peek(url)?.let { return@withPermit it }
        val folder = File(context.cacheDir, "catalog_art").apply { mkdirs() }
        val key = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
        val file = File(folder, "$key.jpg")
        val fromDisk = if (file.isFile) HeroSource.decodeFile(file.path) else null
        if (fromDisk != null) {
            file.setLastModified(System.currentTimeMillis())
            memory.put(url, fromDisk)
            return@withPermit fromDisk
        }
        // Baixa a versão redimensionada do TMDB (bem mais leve); se falhar, tenta a original.
        val bytes = PosterUrls.sized(url).takeIf { it != url }?.let { HeroSource.getBytes(it) }
            ?: HeroSource.getBytes(url) ?: return@withPermit null
        val bitmap = HeroSource.decodeBytes(bytes) ?: return@withPermit null
        // Grava os bytes originais, sem recomprimir o JPEG.
        runCatching {
            val temp = File.createTempFile("image", ".tmp", folder)
            try {
                temp.writeBytes(bytes)
                temp.renameTo(file)
            } finally { temp.delete() }
        }
        if (writes.incrementAndGet() % 12 == 0) trim(folder)
        memory.put(url, bitmap)
        bitmap
    }

    private fun trim(folder: File) = synchronized(memory) {
        val files = folder.listFiles { f -> f.extension == "jpg" }.orEmpty().sortedByDescending { it.lastModified() }
        var bytes = 0L
        files.forEach { f -> bytes += f.length(); if (bytes > 40L * 1024 * 1024) f.delete() }
    }
}
