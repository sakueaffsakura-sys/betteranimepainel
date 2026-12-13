package com.betteranime.app.data

import android.app.Notification
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import com.betteranime.app.R

/** Serviço que continua baixando com o app em segundo plano e mostra o progresso na notificação. */
@OptIn(UnstableApi::class)
class EpisodeDownloadService : DownloadService(
    7101, DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL, "downloads", R.string.downloads_channel, 0
) {
    private val helper by lazy { DownloadNotificationHelper(this, "downloads") }

    override fun getDownloadManager(): DownloadManager = Downloads.manager(this)
    override fun getScheduler(): Scheduler? = null
    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        helper.buildProgressNotification(this, R.drawable.ic_stat_ba, null,
            if (downloads.size == 1) "Baixando episódio" else "Baixando ${downloads.size} episódios", downloads, notMetRequirements)

    // Android 15+: serviço do tipo dataSync tem limite de 6 h por dia; ao estourar, precisa parar
    // na hora, senão o sistema fecha o app com erro. Os downloads continuam da próxima vez que o app abrir.
    override fun onTimeout(startId: Int, fgsType: Int) {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }
}
