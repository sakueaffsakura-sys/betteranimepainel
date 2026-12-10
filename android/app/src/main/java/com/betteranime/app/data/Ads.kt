package com.betteranime.app.data

import android.app.Activity
import android.content.Context
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions

/** Unity Ads com a chave vinda do painel. Contas VIP não veem anúncios. */
object Ads {
    private var placement = ""
    private var ready = false
    private var lastShown = 0L
    private const val INTERVAL_MS = 4 * 60_000L

    fun configure(context: Context, cfg: Cloud.Config) {
        if (cfg.unityGameId.isBlank() || cfg.unityAdUnit.isBlank()) return
        placement = cfg.unityAdUnit
        if (UnityAds.isInitialized) { load(); return }
        UnityAds.initialize(context.applicationContext, cfg.unityGameId, cfg.unityTest, object : IUnityAdsInitializationListener {
            override fun onInitializationComplete() = load()
            override fun onInitializationFailed(error: UnityAds.UnityAdsInitializationError?, message: String?) {}
        })
    }

    private fun load() {
        if (placement.isBlank()) return
        UnityAds.load(placement, object : IUnityAdsLoadListener {
            override fun onUnityAdsAdLoaded(placementId: String?) { ready = true }
            override fun onUnityAdsFailedToLoad(placementId: String?, error: UnityAds.UnityAdsLoadError?, message: String?) { ready = false }
        })
    }

    /** Mostra um intersticial ao abrir um episódio, no máximo a cada 4 minutos. */
    fun maybeShow(activity: Activity?) {
        if (activity == null || AppState.isVip || !ready || placement.isBlank()) return
        if (System.currentTimeMillis() - lastShown < INTERVAL_MS) return
        ready = false; lastShown = System.currentTimeMillis()
        UnityAds.show(activity, placement, UnityAdsShowOptions(), object : IUnityAdsShowListener {
            override fun onUnityAdsShowFailure(placementId: String?, error: UnityAds.UnityAdsShowError?, message: String?) = load()
            override fun onUnityAdsShowStart(placementId: String?) {}
            override fun onUnityAdsShowClick(placementId: String?) {}
            override fun onUnityAdsShowComplete(placementId: String?, state: UnityAds.UnityAdsShowCompletionState?) = load()
        })
    }
}
