package com.betteranime.app.data

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Player mais rápido e estável, sem aumentar tempos de espera:
 * - começa a tocar com 1 s de vídeo carregado e volta após uma pausa com 2 s (antes esperava mais);
 * - continua baixando até 2 min à frente enquanto toca, para um trecho lento não travar a imagem;
 * - conexões HTTP/2 reaproveitadas (OkHttp): cada pedaço do vídeo não abre conexão nova;
 * - cache de 200 MB em disco: voltar alguns segundos, repetir ou tentar de novo não baixa outra vez;
 * - HLS inicia sem baixar um pedaço só para descobrir as faixas (chunkless);
 * - "aquecimento": abre a conexão com o servidor do vídeo antes do player, enquanto a pessoa escolhe o idioma.
 * Os tempos limite de conexão/leitura continuam os padrões do player (8 s).
 */
@OptIn(UnstableApi::class)
object PlayerFactory {
    fun httpClient(): OkHttpClient = client
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .followRedirects(false)
            .build()
    }
    @Volatile private var cache: SimpleCache? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun cache(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.cacheDir, "media_cache"),
            LeastRecentlyUsedCacheEvictor(200L * 1024 * 1024),
            StandaloneDatabaseProvider(context)
        ).also { cache = it }
    }

    /**
     * Fonte dos dados do player e dos downloads: internet (OkHttp), arquivos do aparelho e os pedaços de M3U8
     * do pCloud ("pcloud://código/fileid"), cujo endereço é pedido na hora de baixar cada pedaço.
     */
    fun upstream(context: Context): androidx.media3.datasource.DataSource.Factory {
        val http = OkHttpDataSource.Factory(client).setUserAgent("BetterAnime/53 (Android)")
        return androidx.media3.datasource.ResolvingDataSource.Factory(DefaultDataSource.Factory(context.applicationContext, http)) { spec ->
            if (spec.uri.scheme == "pcloud") {
                val url = PCloud.segmentUrl(spec.uri) ?: throw java.io.IOException("pCloud não liberou o pedaço do vídeo")
                spec.withUri(Uri.parse(url))
            } else spec
        }
    }

    fun create(context: Context): ExoPlayer {
        val app = context.applicationContext
        val upstream = upstream(app)
        val streaming = CacheDataSource.Factory()
            .setCache(cache(app))
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // Episódio baixado: lido do armazenamento do app (sem internet); o que faltar vem do streaming.
        val cached = CacheDataSource.Factory()
            .setCache(Downloads.cache(app))
            .setUpstreamDataSourceFactory(streaming)
            .setCacheWriteDataSinkFactory(null)
        val hls = HlsMediaSource.Factory(cached).setAllowChunklessPreparation(true)
        val other = DefaultMediaSourceFactory(cached)
        val sources = object : MediaSource.Factory by other {
            override fun createMediaSource(mediaItem: MediaItem): MediaSource =
                if (mediaItem.localConfiguration?.mimeType == MimeTypes.APPLICATION_M3U8) hls.createMediaSource(mediaItem)
                else other.createMediaSource(mediaItem)
        }
        // Modo leve (TV Box/pouca memória): até 50 s à frente e no máximo 40 MB na memória. Antes guardava até
        // 2 min de vídeo (dezenas de MB) e a TV Box parava para limpar memória, travando imagem e controle.
        val lite = Perf.lite
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* mínimo à frente */ if (lite) 20_000 else 40_000,
                /* máximo à frente */ if (lite) 50_000 else 120_000,
                /* para começar */ if (lite) 1_500 else 1_000,
                /* para voltar após travar */ if (lite) 3_000 else 2_000
            )
            .apply { if (lite) setTargetBufferBytes(40 * 1024 * 1024) }
            .setPrioritizeTimeOverSizeThresholds(!lite)
            .build()
        // Se o decodificador de vídeo da TV Box falhar ao abrir, tenta o próximo do aparelho em vez de dar erro.
        val renderers = androidx.media3.exoplayer.DefaultRenderersFactory(app).setEnableDecoderFallback(true)
        return ExoPlayer.Builder(app, renderers)
            .setMediaSourceFactory(sources)
            .setLoadControl(load)
            // Foco de áudio: pausa em ligação ou quando outro app toca som e volta depois.
            .setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(), /* handleAudioFocus = */ true)
            // Tirou o fone / desconectou o Bluetooth: pausa em vez de tocar no alto-falante.
            .setHandleAudioBecomingNoisy(true)
            // Mantém o Wi-Fi/CPU acordados só enquanto o vídeo toca (evita travar com a tela em janela).
            .setWakeMode(androidx.media3.common.C.WAKE_MODE_NETWORK)
            .build()
    }

    /** Abre (e mantém no pool) a conexão com o servidor do vídeo antes de o player pedir. */
    fun warmUp(uri: Uri) {
        if (uri.scheme != "https") return
        scope.launch {
            runCatching {
                client.newCall(Request.Builder().url(uri.toString()).header("Range", "bytes=0-0").build())
                    .execute().close()
            }
        }
    }
}
