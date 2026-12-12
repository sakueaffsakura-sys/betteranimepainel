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

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.betteranime.app.data.ArtCache.onTrimMemory(level)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.betteranime.app.data.AppState.initialize(this)
        com.betteranime.app.data.HomeCatalog.warmUp(this)
        com.betteranime.app.data.Ads.init(this)
        com.betteranime.app.data.Appearance.init(this)
        // Carrega a lista de downloads (para tocar offline e mostrar o progresso).
        com.betteranime.app.data.Downloads.manager(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            BetterAnimeTheme {
                BetterAnimeApp()
            }
        }
    }
}
