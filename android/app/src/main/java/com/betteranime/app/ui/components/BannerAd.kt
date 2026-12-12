package com.betteranime.app.ui.components

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.betteranime.app.data.Ads
import com.betteranime.app.data.AppState
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize

/**
 * Banner Unity (320×50): embaixo das telas (menos a Home) e abaixo do vídeo no player. Não aparece para VIP, sem banner configurado
 * no painel ou antes do SDK iniciar. Se falhar, a faixa some e não ocupa espaço.
 */
@Composable
fun BannerAd(modifier: Modifier = Modifier, bottomInset: Boolean = true) {
    val activity = LocalContext.current as? Activity ?: return
    val unit = Ads.bannerUnit
    if (AppState.isVip || unit.isBlank() || !Ads.sdkReady) return
    var loaded by remember(unit) { mutableStateOf(false) }
    var failed by remember(unit) { mutableStateOf(false) }
    if (failed) return
    val view = remember(unit) {
        BannerView(activity, unit, UnityBannerSize(320, 50)).apply {
            listener = object : BannerView.Listener() {
                override fun onBannerLoaded(bannerAdView: BannerView?) { loaded = true }
                override fun onBannerFailedToLoad(bannerAdView: BannerView?, errorInfo: BannerErrorInfo?) {
                    failed = true
                    Ads.track("load_failed", "BANNER ${errorInfo?.errorCode?.name ?: ""} ${errorInfo?.errorMessage.orEmpty()}")
                }
            }
            load()
        }
    }
    DisposableEffect(view) { onDispose { view.destroy() } }
    Box(modifier.fillMaxWidth().then(if (bottomInset) Modifier.navigationBarsPadding() else Modifier)
        .height(if (loaded) 50.dp else 0.dp), contentAlignment = Alignment.Center) {
        AndroidView(factory = { view })
    }
}
