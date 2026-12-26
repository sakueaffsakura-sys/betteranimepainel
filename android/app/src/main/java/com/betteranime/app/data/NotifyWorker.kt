package com.betteranime.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.betteranime.app.MainActivity
import com.betteranime.app.R
import java.util.concurrent.TimeUnit

/**
 * Notificações com o app fechado, sem Firebase: o Android roda esta verificação a cada ~15 min
 * (só com internet; o sistema agrupa para poupar bateria). Avisos novos do painel viram notificação
 * do sistema; ao abrir o app, o aviso também aparece no diálogo normal.
 */
class NotifyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        Cloud.init(ctx)
        if (!Cloud.hasSession) return Result.success()
        runCatching { checkFavoriteReleases(ctx) }
        val uid = Cloud.userId ?: return Result.success()
        val prefs = ctx.getSharedPreferences("cloud_notices", Context.MODE_PRIVATE)
        val pushedKey = "pushed_$uid"
        // Começa do que o usuário já viu no app, para não notificar avisos antigos.
        val last = maxOf(prefs.getLong(pushedKey, 0L), prefs.getLong("last_$uid", 0L))
        val list = runCatching { Cloud.notificationsAfter(last) }.getOrElse { return Result.retry() }
        if (list.isEmpty()) return Result.success()
        if (last == 0L) { prefs.edit().putLong(pushedKey, list.maxOf { it.id }).apply(); return Result.success() }
        list.filter { !it.stale }.takeLast(5).forEach { show(ctx, it) }
        prefs.edit().putLong(pushedKey, list.maxOf { it.id }).apply()
        return Result.success()
    }

    /**
     * Episódio novo de anime favorito: compara os lançamentos da página inicial com os favoritos
     * (pelo nome). Cada episódio avisa uma vez só. Na primeira vez só memoriza o que já saiu.
     */
    private suspend fun checkFavoriteReleases(ctx: Context) {
        val settings = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (!settings.getBoolean("notify_fav_releases", true)) return
        val favs = runCatching {
            org.json.JSONArray(ctx.getSharedPreferences("catalog_profile_v24", Context.MODE_PRIVATE).getString("favorites", "[]"))
        }.getOrNull() ?: return
        val favTitles = (0 until favs.length()).mapNotNull { favs.optJSONObject(it)?.optString("title")?.let(::norm) }
            .filter { it.length >= 2 }.toSet()
        if (favTitles.isEmpty()) return
        val home = HomeApiSource.load(ctx, HomeCatalog.approvedRoutes(ctx)) ?: return
        val releases = org.json.JSONArray(home.optString("releases", "[]"))
        val store = ctx.getSharedPreferences("cloud_notices", Context.MODE_PRIVATE)
        val firstRun = !store.contains("fav_seen")
        val seen = store.getStringSet("fav_seen", emptySet()).orEmpty().toMutableSet()
        val fresh = mutableListOf<Triple<String, Int, Int>>()
        for (i in 0 until releases.length()) {
            val r = releases.optJSONObject(i) ?: continue
            val title = r.optString("title"); val season = r.optInt("season"); val ep = r.optInt("episode")
            val key = "${norm(title)}|$season|$ep"
            if (key in seen) continue
            seen += key
            if (norm(title) in favTitles || favTitles.any { f -> norm(title).startsWith(f) }) fresh += Triple(title, season, ep)
        }
        store.edit().putStringSet("fav_seen", seen.toList().takeLast(400).toSet()).apply()
        if (firstRun) return
        fresh.take(5).forEach { (title, season, ep) ->
            showRaw(ctx, ("fav$title$season$ep").hashCode(), "Episódio novo: $title",
                "Saiu o episódio $ep" + (if (season > 1) " da temporada $season" else "") + ". Toque para assistir.")
        }
    }

    private fun norm(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim()

    companion object {
        private const val CHANNEL = "avisos"
        private const val WORK = "betteranime-avisos"

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<NotifyWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK)

        private fun show(ctx: Context, n: Cloud.Notice) =
            showRaw(ctx, n.id.toInt(), when (n.kind) { "vip" -> "👑 ${n.about}"; "sala" -> "🍿 ${n.about}"; "social" -> "👥 ${n.about}"; else -> n.about },
                if (n.roomLink != null) "${n.message}\nToque para entrar na sala." else n.message, n.roomLink ?: n.profileLink)

        /** Caminho do site que o app abre ao tocar na notificação (convite de sala). */
        const val EXTRA_OPEN = "open_path"

        fun showRaw(ctx: Context, id: Int, title: String, message: String, openPath: String? = null) {
            // Configurações: notificações desligadas ou horário de silêncio (22h às 8h). Os avisos continuam em Avisos.
            val settings = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
            if (!settings.getBoolean("notify_all", true)) return
            if (settings.getBoolean("quiet_hours", false)) {
                val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                if (h >= 22 || h < 8) return
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null)
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Avisos do Better Anime", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(ctx, if (openPath != null) id else 0,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .apply { if (openPath != null) putExtra(EXTRA_OPEN, openPath) },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notif = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_ba)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setContentIntent(open).setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(ctx).notify(id, notif) }
        }
    }
}
