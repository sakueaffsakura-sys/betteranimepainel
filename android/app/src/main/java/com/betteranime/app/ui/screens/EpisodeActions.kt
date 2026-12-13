package com.betteranime.app.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.betteranime.app.data.Ads
import com.betteranime.app.data.CatalogEpisode
import com.betteranime.app.data.CatalogPlayback
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.Downloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Ações da janela "Selecione as seguintes opções": baixar o episódio ou abrir num app externo
 * (players e apps de transmitir para a TV). Assistir no app (Interno) continua com quem chamou.
 */
object EpisodeActions {
    // Escopo próprio: a janela fecha na hora, mas o download/abertura precisa continuar.
    private val scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    /** Apps externos: nome na janela → pacotes (o primeiro instalado é usado). */
    val externalApps: Map<String, List<String>> = linkedMapOf(
        "MXPlayer" to listOf("com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro"),
        "VLC" to listOf("org.videolan.vlc"),
        "LocalCast" to listOf("de.stefanpledl.localcast"),
        "Web Video Caster" to listOf("com.instantbits.cast.webvideo"),
        "AllCast" to listOf("com.koushikdutta.cast")
    )

    private fun toast(context: Context, text: String) =
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    /** Inicia o download do episódio no idioma escolhido (vai para a tela Downloads). */
    fun download(context: Context, ref: CatalogRef, ep: CatalogEpisode, language: String) {
        val existing = Downloads.find(ref.path, ep.season, ep.number, language)
        if (existing != null && !existing.failed) {
            toast(context, if (existing.done) "Este episódio já está baixado." else "Este episódio já está baixando.")
            return
        }
        toast(context, "Preparando download…")
        scope.launch {
            val media = runCatching {
                CatalogPlayback.inspect(context.applicationContext, ref, ep.number, ep.season, ep.episodeId)
                    .sources.firstOrNull { it.language.equals(language, true) }
            }.getOrNull()
            if (media == null) toast(context, "Este episódio não está disponível para download agora.")
            else {
                Downloads.start(context.applicationContext, ref, ep, media)
                toast(context, "Download iniciado. Acompanhe em Menu → Downloads.")
            }
        }
    }

    /**
     * Abre o episódio num app externo. O anúncio devido aparece antes (como no player do app)
     * e a abertura conta como episódio assistido, para o app externo não pular anúncios.
     */
    fun openExternal(activity: Activity?, context: Context,
                     ref: CatalogRef, ep: CatalogEpisode, language: String, app: String) {
        val packages = externalApps[app] ?: return
        toast(context, "Abrindo no $app…")
        scope.launch {
            val media = runCatching {
                CatalogPlayback.inspect(context.applicationContext, ref, ep.number, ep.season, ep.episodeId)
                    .sources.firstOrNull { it.language.equals(language, true) }
            }.getOrNull()
            if (media == null) { toast(context, "Este episódio não está disponível agora."); return@launch }
            // Player de outro site (embed) só abre dentro do app.
            if (media.embed) { toast(context, "Este episódio toca só dentro do app."); return@launch }
            val title = "${ref.title} - Episódio %02d".format(ep.number)
            val launch = {
                Ads.onProgress("${ref.path}:${ep.season}:${ep.number}", 1, 1)
                Ads.track("episode_play", "${ref.path}|${ref.title.take(120)}|${ep.season}:${ep.number}|$app")
                start(context, media.uri, media.hls, title, packages, app)
            }
            if (Ads.dueBeforeEpisode()) Ads.showBeforeEpisode(activity) { launch() } else launch()
        }
    }

    private fun start(context: Context, uri: Uri, hls: Boolean, title: String, packages: List<String>, app: String) {
        val mime = if (hls) "application/x-mpegURL" else "video/mp4"
        for (pkg in packages) {
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).setPackage(pkg)
                .putExtra("title", title)                       // MX Player, VLC
                .putExtra(Intent.EXTRA_TITLE, title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { context.startActivity(intent); return } catch (_: ActivityNotFoundException) { }
        }
        // Não instalado: abre a página do app na Play Store.
        toast(context, "$app não está instalado. Abrindo a Play Store…")
        val pkg = packages.first()
        val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(store) } catch (_: ActivityNotFoundException) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
