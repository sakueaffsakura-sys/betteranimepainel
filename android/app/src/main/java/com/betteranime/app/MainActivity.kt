package com.betteranime.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.betteranime.app.ui.BetterAnimeApp
import com.betteranime.app.ui.theme.BetterAnimeTheme

class MainActivity : ComponentActivity() {
    override fun onStop() {
        super.onStop()
        com.betteranime.app.data.AppState.flushLibrary()
    }

    // Modo janela: Android 8–11 entra ao apertar Início com o vídeo tocando (12+ entra sozinho).
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S)
            com.betteranime.app.ui.screens.PlayerPip.enter(this)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        com.betteranime.app.ui.screens.PlayerPip.inPip = isInPictureInPictureMode
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.betteranime.app.data.ArtCache.onTrimMemory(level)
        com.betteranime.app.data.MangaImages.onTrimMemory(level)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        takeOpenPath(intent)
    }

    /** Notificação de convite: guarda a sala para o app abrir assim que estiver pronto. */
    private fun takeOpenPath(intent: android.content.Intent?) {
        intent?.getStringExtra(com.betteranime.app.data.WatchNext.EXTRA_RESUME)?.let { key ->
            intent.removeExtra(com.betteranime.app.data.WatchNext.EXTRA_RESUME)
            if (key.length < 600) com.betteranime.app.ui.SiteNav.pendingResume = key
        }
        val path = intent?.getStringExtra(com.betteranime.app.data.NotifyWorker.EXTRA_OPEN) ?: return
        intent.removeExtra(com.betteranime.app.data.NotifyWorker.EXTRA_OPEN)
        if (com.betteranime.app.data.Cloud.ROOM_PATH.matches(path) || com.betteranime.app.data.Cloud.USER_PATH.matches(path)) com.betteranime.app.ui.SiteNav.pending = path
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.betteranime.app.data.CrashReporter.install(this)
        // Modo leve na TV e em aparelho com pouca memória (decidido uma vez, antes da primeira tela).
        com.betteranime.app.data.Perf.init(this)
        com.betteranime.app.data.Net.start(this)
        com.betteranime.app.data.DataSaver.init(this)
        if (savedInstanceState == null) takeOpenPath(intent)
        com.betteranime.app.data.ContentFilter.init(this)
        com.betteranime.app.data.ImageDisk.init(this)
        com.betteranime.app.data.PCloud.init(this)
        com.betteranime.app.data.AppState.initialize(this)
        com.betteranime.app.data.HomeCatalog.warmUp(this)
        com.betteranime.app.data.Ads.init(this)
        com.betteranime.app.data.Appearance.init(this)
        // Carrega a lista de downloads (para tocar offline e mostrar o progresso).
        com.betteranime.app.data.Downloads.loadSwitches(this)
        // O gerenciador de downloads abre o banco em outra linha de execução: a primeira tela aparece antes.
        val app = applicationContext
        Thread({ runCatching { com.betteranime.app.data.Downloads.manager(app) } }, "downloads-init").start()
        // Lê já em segundo plano os dados guardados maiores (detalhes, capas, agenda): ao tocar num anime
        // ou abrir a pesquisa, a tela não espera o arquivo carregar.
        Thread({
            listOf("catalog_details_v29", "episode_artwork_v28", "catalog_profile_v24", "schedule_live_v24",
                "home_verified_routes_v44", "online_detail_bookmarks", "search", "player_prefs").forEach { name ->
                runCatching { app.getSharedPreferences(name, 0).contains("_") }
            }
            runCatching { com.betteranime.app.data.SearchApiSource.approved(app) }
        }, "prefs-warm").start()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            BetterAnimeTheme {
                BetterAnimeApp()
            }
        }
        // Modo leve: as telas já pintam o próprio fundo; sem o fundo da janela, a TV Box pinta a tela uma vez a menos por quadro.
        if (com.betteranime.app.data.Perf.lite) window.setBackgroundDrawable(null)
    }
}
