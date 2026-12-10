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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.betteranime.app.data.AppState.initialize(this)
        com.betteranime.app.data.HomeCatalog.warmUp(this)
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
