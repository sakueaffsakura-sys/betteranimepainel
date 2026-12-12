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
        val uid = Cloud.userId ?: return Result.success()
        val prefs = ctx.getSharedPreferences("cloud_notices", Context.MODE_PRIVATE)
        val pushedKey = "pushed_$uid"
        // Começa do que o usuário já viu no app, para não notificar avisos antigos.
        val last = maxOf(prefs.getLong(pushedKey, 0L), prefs.getLong("last_$uid", 0L))
        val list = runCatching { Cloud.notificationsAfter(last) }.getOrElse { return Result.retry() }
        if (list.isEmpty()) return Result.success()
        if (last == 0L) { prefs.edit().putLong(pushedKey, list.maxOf { it.id }).apply(); return Result.success() }
        list.takeLast(5).forEach { show(ctx, it) }
        prefs.edit().putLong(pushedKey, list.maxOf { it.id }).apply()
        return Result.success()
    }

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

        private fun show(ctx: Context, n: Cloud.Notice) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null)
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Avisos do Better Anime", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(ctx, 0,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val title = if (n.kind == "vip") "👑 ${n.about}" else n.about
            val notif = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_ba)
                .setContentTitle(title)
                .setContentText(n.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(n.message))
                .setContentIntent(open).setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(ctx).notify(n.id.toInt(), notif) }
        }
    }
}
