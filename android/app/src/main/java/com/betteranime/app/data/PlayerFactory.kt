package com.betteranime.app.data

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy

/**
 * Player ajustado ao servidor de vídeo observado: cada segmento HLS leva de 2 a 7 s para chegar
 * e às vezes um falha no meio. Por isso:
 * - tempo de leitura maior (o padrão de 8 s quase estoura com segmentos de 7 s);
 * - mais tentativas por segmento antes de mostrar erro;
 * - buffer maior à frente, para segmentos lentos não travarem a reprodução;
 * - início sem esperar baixar um segmento só para descobrir as faixas (chunkless).
 */
@OptIn(UnstableApi::class)
object PlayerFactory {
    fun create(context: Context): ExoPlayer {
        val http = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(false)
            .setUserAgent("BetterAnime/52 (Android)")
        val dataSource = DefaultDataSource.Factory(context, http)
        val errors = DefaultLoadErrorHandlingPolicy(6)
        val mediaSources = DefaultMediaSourceFactory(dataSource)
            .setLoadErrorHandlingPolicy(errors)
        val hls = HlsMediaSource.Factory(dataSource)
            .setAllowChunklessPreparation(true)
            .setLoadErrorHandlingPolicy(errors)
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBuffer */ 30_000,
                /* maxBuffer */ 120_000,
                /* para começar */ 2_500,
                /* após travar */ 6_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(object : androidx.media3.exoplayer.source.MediaSource.Factory by mediaSources {
                override fun createMediaSource(mediaItem: androidx.media3.common.MediaItem) =
                    if (mediaItem.localConfiguration?.mimeType == androidx.media3.common.MimeTypes.APPLICATION_M3U8)
                        hls.createMediaSource(mediaItem)
                    else mediaSources.createMediaSource(mediaItem)
            })
            .setLoadControl(load)
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            .build()
    }
}
