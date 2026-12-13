package com.betteranime.app.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Player de outro site cadastrado no painel (aba Mídias, tipo "embed"). Fica no lugar do vídeo, dentro do app:
 * sem pop-ups, sem abrir outras janelas e sem sair para outros sites (anúncios e redirecionamentos ficam bloqueados).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun EmbedVideo(
    url: Uri, languages: List<String>, language: String, landscape: Boolean, modifier: Modifier,
    onBack: () -> Unit, onFullscreen: () -> Unit, onLanguage: (String) -> Unit
) {
    val host = url.host.orEmpty().lowercase()
    fun sameSite(h: String) = h == host || h.endsWith(".$host") || host.endsWith(".$h")
    Box(modifier.background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.setSupportMultipleWindows(false)
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            !(request.url.scheme == "https" && sameSite(request.url.host.orEmpty().lowercase()))
                    }
                    loadUrl(url.toString())
                }
            },
            onRelease = { it.stopLoading(); it.loadUrl("about:blank"); it.destroy() },
            modifier = Modifier.matchParentSize()
        )
        Row(Modifier.align(Alignment.TopStart).padding(6.dp)) {
            CircleButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White, modifier = Modifier.size(22.dp)) }
        }
        Row(Modifier.align(Alignment.TopEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (languages.size > 1) languages.forEach { lang ->
                val on = lang.equals(language, true)
                Text(lang, color = Color.White, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Color(0xFF2F6BFF) else Color(0x99000000))
                        .clickable { if (!on) onLanguage(lang) }.padding(horizontal = 10.dp, vertical = 6.dp))
            }
            CircleButton(onFullscreen) {
                Icon(if (landscape) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen, "Tela cheia", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun CircleButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0x99000000)).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

