package com.betteranime.app.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Android TV: o episódio em andamento aparece na fileira "Continuar assistindo" da tela inicial da TV
 * (Watch Next). Um item por anime; OK no item abre o app direto no player, do ponto onde parou.
 * Se a pessoa tirar o item da fileira, ele não volta sozinho para aquele anime.
 */
object WatchNext {
    const val EXTRA_RESUME = "resume_key"
    private const val PREFS = "watch_next_v1"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = HashMap<String, Job>()

    fun key(e: WatchEntry) = "${e.ref.path}|${e.episode.season}|${e.episode.number}|${e.language}"

    /** O player informa o progresso a cada poucos segundos: grava 3 s depois do último aviso. */
    fun publish(context: Context, e: WatchEntry) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !Perf.tv) return
        val app = context.applicationContext
        synchronized(pending) {
            pending.remove(e.ref.path)?.cancel()
            pending[e.ref.path] = scope.launch {
                delay(3_000)
                runCatching { upsert(app, e) }
                synchronized(pending) { pending.remove(e.ref.path) }
            }
        }
    }

    fun remove(context: Context, path: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !Perf.tv) return
        val app = context.applicationContext
        scope.launch {
            runCatching {
                val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val id = prefs.getLong(path, -1L)
                if (id >= 0) app.contentResolver.delete(TvContract.buildWatchNextProgramUri(id), null, null)
                prefs.edit().remove(path).apply()
            }
        }
    }

    /** Saiu da conta: tira todos os itens do app da tela inicial da TV. */
    fun clear(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !Perf.tv) return
        val app = context.applicationContext
        scope.launch {
            runCatching {
                val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                prefs.all.values.forEach { v ->
                    (v as? Long)?.let { app.contentResolver.delete(TvContract.buildWatchNextProgramUri(it), null, null) }
                }
                prefs.edit().clear().apply()
            }
        }
    }

    private fun upsert(ctx: Context, e: WatchEntry) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val path = e.ref.path
        val old = prefs.getLong(path, -1L)
        val finished = e.durationMs > 0 && e.positionMs >= e.durationMs * 95 / 100
        if (finished || e.hidden) {
            if (old >= 0) ctx.contentResolver.delete(TvContract.buildWatchNextProgramUri(old), null, null)
            prefs.edit().remove(path).apply()
            return
        }
        val open = Intent(ctx, com.betteranime.app.MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(EXTRA_RESUME, key(e))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val poster = e.ref.imageUrl.ifBlank { e.episode.imageUrl }
        val v = ContentValues().apply {
            put(TvContract.WatchNextPrograms.COLUMN_TYPE, TvContract.WatchNextPrograms.TYPE_TV_EPISODE)
            put(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            put(TvContract.WatchNextPrograms.COLUMN_TITLE, e.ref.title)
            put(TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE,
                (if (e.episode.season > 1) "T${e.episode.season} • " else "") + "Episódio ${e.episode.number}")
            put(TvContract.WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER, e.episode.number.toString())
            put(TvContract.WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER, e.episode.season.toString())
            if (poster.startsWith("http")) {
                put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI, poster)
                put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_ASPECT_RATIO, TvContract.WatchNextPrograms.ASPECT_RATIO_2_3)
            }
            put(TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS, e.timeMillis)
            put(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, e.positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            put(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS, e.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            put(TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID, path)
            put(TvContract.WatchNextPrograms.COLUMN_INTENT_URI, open.toUri(Intent.URI_INTENT_SCHEME))
        }
        // Já existe: só atualiza (se a pessoa tirou da fileira, continua fora). Sumiu: cria de novo.
        val updated = old >= 0 && ctx.contentResolver.update(TvContract.buildWatchNextProgramUri(old), v, null, null) > 0
        if (!updated) {
            val uri = ctx.contentResolver.insert(TvContract.WatchNextPrograms.CONTENT_URI, v) ?: return
            prefs.edit().putLong(path, ContentUris.parseId(uri)).apply()
        }
    }
}
