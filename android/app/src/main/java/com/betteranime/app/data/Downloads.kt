package com.betteranime.app.data

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Downloads de episódios para assistir sem internet. Os arquivos ficam no armazenamento privado
 * do app (como em apps de streaming): não aparecem na galeria nem podem ser copiados para fora,
 * o que protege o conteúdo licenciado. Apagar o app apaga os downloads.
 */
@OptIn(UnstableApi::class)
object Downloads {
    data class Item(
        val id: String, val title: String, val path: String, val image: String,
        val season: Int, val episode: Int, val episodeTitle: String, val episodeId: String?, val language: String,
        val state: Int, val percent: Float, val bytes: Long, val uri: Uri
    ) {
        val done get() = state == Download.STATE_COMPLETED
        val failed get() = state == Download.STATE_FAILED
        val active get() = state == Download.STATE_DOWNLOADING || state == Download.STATE_QUEUED || state == Download.STATE_RESTARTING
        fun ref() = CatalogRef(title, path, imageUrl = image)
        fun ep() = CatalogEpisode(episode, episodeTitle, language, season, episodeId)
    }

    /** Lista observável pela interface (atualizada enquanto baixa). */
    val items = mutableStateListOf<Item>()

    private var manager: DownloadManager? = null
    @Volatile private var cache: SimpleCache? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var polling = false

    fun id(path: String, season: Int, episode: Int, language: String) = "$path:$season:$episode:${language.lowercase()}"

    fun cache(context: Context): Cache = cache ?: synchronized(this) {
        cache ?: SimpleCache(File(context.filesDir, "offline_episodes"), NoOpCacheEvictor(), db(context)).also { cache = it }
    }

    @Volatile private var dbProvider: StandaloneDatabaseProvider? = null
    private fun db(context: Context) = dbProvider ?: synchronized(this) {
        dbProvider ?: StandaloneDatabaseProvider(context.applicationContext).also { dbProvider = it }
    }

    fun manager(context: Context): DownloadManager = manager ?: synchronized(this) {
        manager ?: DownloadManager(
            context.applicationContext, db(context), cache(context),
            OkHttpDataSource.Factory(PlayerFactory.httpClient()).setUserAgent("BetterAnime/53 (Android)"),
            Executors.newFixedThreadPool(3)
        ).apply {
            maxParallelDownloads = 2
            addListener(object : DownloadManager.Listener {
                override fun onDownloadChanged(m: DownloadManager, d: Download, e: Exception?) = refresh(context)
                override fun onDownloadRemoved(m: DownloadManager, d: Download) = refresh(context)
            })
        }.also { manager = it; refresh(context) }
    }

    /** Recarrega a lista; enquanto houver download ativo, atualiza o progresso a cada segundo. */
    fun refresh(context: Context) {
        val m = manager ?: return
        val list = mutableListOf<Item>()
        m.downloadIndex.getDownloads().use { c -> while (c.moveToNext()) toItem(c.download)?.let(list::add) }
        list.sortByDescending { it.id }
        items.clear(); items.addAll(list)
        if (!polling && list.any { it.active }) {
            polling = true
            scope.launch {
                while (manager?.currentDownloads?.isNotEmpty() == true) { delay(1000); refreshProgress() }
                polling = false; refresh(context)
            }
        }
    }

    private fun refreshProgress() {
        val cur = manager?.currentDownloads ?: return
        cur.forEach { d -> val idx = items.indexOfFirst { it.id == d.request.id }; toItem(d)?.let { if (idx >= 0) items[idx] = it } }
    }

    private fun toItem(d: Download): Item? = runCatching {
        val m = JSONObject(String(d.request.data))
        Item(d.request.id, m.optString("title"), m.optString("path"), m.optString("image"), m.optInt("season", 1),
            m.optInt("episode"), m.optString("episodeTitle"), m.optString("episodeId").ifBlank { null }, m.optString("language"),
            d.state, d.percentDownloaded.coerceAtLeast(0f), d.bytesDownloaded, d.request.uri)
    }.getOrNull()

    fun find(path: String, season: Int, episode: Int, language: String): Item? =
        items.firstOrNull { it.id == id(path, season, episode, language) }

    /** Mídia baixada pronta para tocar sem internet, se existir. */
    fun offlineMedia(path: String, season: Int, episode: Int, language: String): AuthorizedMedia? =
        find(path, season, episode, language)?.takeIf { it.done }?.let { AuthorizedMedia(it.uri, true, it.language) }

    /**
     * Botão "Baixar" ligado ou desligado no painel, separado para animes e filmes (padrão: desligado).
     * Desligado, os episódios já baixados continuam tocando e podem ser apagados.
     * O download roda com o app aberto (sem serviço em primeiro plano).
     */
    var animeEnabled by androidx.compose.runtime.mutableStateOf(false); private set
    var filmsEnabled by androidx.compose.runtime.mutableStateOf(false); private set
    /** Algum dos dois ligado (menu e Definições mostram a tela de downloads). */
    val ENABLED get() = animeEnabled || filmsEnabled

    fun loadSwitches(context: Context) {
        val p = context.getSharedPreferences("downloads_switch", Context.MODE_PRIVATE)
        animeEnabled = p.getBoolean("anime", false); filmsEnabled = p.getBoolean("films", false)
    }
    fun applySwitches(context: Context, anime: Boolean, films: Boolean) {
        if (anime != animeEnabled) animeEnabled = anime
        if (films != filmsEnabled) filmsEnabled = films
        context.getSharedPreferences("downloads_switch", Context.MODE_PRIVATE).edit().putBoolean("anime", anime).putBoolean("films", films).apply()
    }
    /** O botão aparece para esta obra? (filme segue a chave de filmes; o resto, a de animes). */
    fun allowedFor(context: Context, ref: CatalogRef): Boolean {
        if (!ENABLED) return false
        val movie = DetailSource.snapshot(context, ref)?.isMovie == true
        return if (movie) filmsEnabled else animeEnabled
    }

    fun start(context: Context, ref: CatalogRef, ep: CatalogEpisode, media: AuthorizedMedia) {
        if (!allowedFor(context, ref)) return
        manager(context)
        val meta = JSONObject().put("title", ref.title).put("path", ref.path).put("image", ref.imageUrl)
            .put("season", ep.season).put("episode", ep.number).put("episodeTitle", ep.title)
            .put("episodeId", ep.episodeId ?: "").put("language", media.language)
        val req = DownloadRequest.Builder(id(ref.path, ep.season, ep.number, media.language), media.uri)
            .setMimeType(if (media.hls) MimeTypes.APPLICATION_M3U8 else null)
            .setData(meta.toString().toByteArray())
            .build()
        manager(context).addDownload(req)
    }

    fun remove(context: Context, id: String) = manager(context).removeDownload(id)

    fun removeAll(context: Context) = manager(context).removeAllDownloads()

    fun usedBytes(): Long = items.sumOf { it.bytes }
}
