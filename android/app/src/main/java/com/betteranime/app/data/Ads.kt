package com.betteranime.app.data

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.betteranime.app.BuildConfig
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * Unity Ads com a chave vinda do painel e registro de eventos para o monitoramento.
 *
 * Cada evento leva se o aparelho estava com internet validada naquele instante; assim o servidor
 * separa falha de conexão de bloqueio. Um anúncio iniciado e não concluído fica marcado localmente:
 * se o app for fechado no meio, o próximo início envia "abandoned". Contas VIP não veem anúncios.
 * Os eventos ficam numa fila no aparelho e são enviados em lote; sem internet, aguardam.
 */
object Ads {
    private const val INTERVAL_MS = 4 * 60_000L
    private const val MAX_QUEUE = 120
    private var placement = ""
    private var gameId = ""
    @Volatile private var ready = false
    @Volatile private var loading = false
    private var lastShown = 0L
    private var appContext: Context? = null
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueLock = Mutex()
    private var retryLoadAt = 0L

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        prefs = context.getSharedPreferences("ads_monitor", Context.MODE_PRIVATE)
        // Anúncio que começou e nunca terminou numa execução anterior = app fechado durante o anúncio.
        if (prefs.getBoolean("showing", false)) {
            prefs.edit().putBoolean("showing", false).apply()
            track("abandoned", prefs.getString("showing_placement", "").orEmpty())
        }
    }

    private var openedFor: String? = null
    /** Uma abertura por processo e por conta (rotação/recomposição não contam de novo). */
    fun appOpened() {
        val uid = Cloud.userId ?: return
        if (openedFor == uid) return
        openedFor = uid; track("app_open"); flush()
    }

    fun configure(context: Context, cfg: Cloud.Config) {
        init(context)
        if (cfg.unityGameId.isBlank() || cfg.unityAdUnit.isBlank()) return
        placement = cfg.unityAdUnit
        if (UnityAds.isInitialized && gameId == cfg.unityGameId) { load(); return }
        gameId = cfg.unityGameId
        UnityAds.initialize(context.applicationContext, cfg.unityGameId, cfg.unityTest, object : IUnityAdsInitializationListener {
            override fun onInitializationComplete() { track("init_ok"); load() }
            override fun onInitializationFailed(error: UnityAds.UnityAdsInitializationError?, message: String?) {
                track("init_failed", "${error?.name ?: "UNKNOWN"} ${message.orEmpty()}")
            }
        })
    }

    private fun load() {
        if (placement.isBlank() || loading || ready) return
        if (System.currentTimeMillis() < retryLoadAt) return
        loading = true
        UnityAds.load(placement, object : IUnityAdsLoadListener {
            override fun onUnityAdsAdLoaded(placementId: String?) { loading = false; ready = true; track("load_ok") }
            override fun onUnityAdsFailedToLoad(placementId: String?, error: UnityAds.UnityAdsLoadError?, message: String?) {
                loading = false; ready = false
                // Espera crescente entre tentativas: evita martelar o servidor de anúncios sem estoque ou sem rede.
                retryLoadAt = System.currentTimeMillis() + if (error == UnityAds.UnityAdsLoadError.NO_FILL) 60_000L else 20_000L
                track("load_failed", "${error?.name ?: "UNKNOWN"} ${message.orEmpty()}")
            }
        })
    }

    /** Ao abrir um episódio: mostra um intersticial no máximo a cada 4 minutos e registra a oportunidade. */
    fun maybeShow(activity: Activity?) {
        if (activity == null || AppState.isVip || placement.isBlank()) return
        if (System.currentTimeMillis() - lastShown < INTERVAL_MS) return
        if (!ready) {
            track("opportunity", if (UnityAds.isInitialized) "not_ready" else "not_initialized")
            load(); flush(); return
        }
        track("opportunity", "ready")
        ready = false; lastShown = System.currentTimeMillis()
        val shownPlacement = placement
        UnityAds.show(activity, shownPlacement, UnityAdsShowOptions(), object : IUnityAdsShowListener {
            override fun onUnityAdsShowStart(placementId: String?) {
                prefs.edit().putBoolean("showing", true).putString("showing_placement", shownPlacement).apply()
                track("show_start")
            }
            override fun onUnityAdsShowFailure(placementId: String?, error: UnityAds.UnityAdsShowError?, message: String?) {
                prefs.edit().putBoolean("showing", false).apply()
                lastShown = 0L // falha não conta como anúncio visto: tenta de novo no próximo episódio
                track("show_failed", "${error?.name ?: "UNKNOWN"} ${message.orEmpty()}")
                load(); flush()
            }
            override fun onUnityAdsShowClick(placementId: String?) {}
            override fun onUnityAdsShowComplete(placementId: String?, state: UnityAds.UnityAdsShowCompletionState?) {
                prefs.edit().putBoolean("showing", false).apply()
                track("show_complete", state?.name ?: "")
                load(); flush()
            }
        })
    }

    private fun online(): Boolean = runCatching {
        val cm = appContext?.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(true)

    /** Registra um evento na fila local (gravação imediata, envio em lote). */
    fun track(kind: String, detail: String = "") {
        if (appContext == null || !AppState.signedIn) return
        val row = JSONObject().put("kind", kind).put("detail", detail.trim().take(200)).put("online", online())
            .put("app_version", BuildConfig.VERSION_CODE).put("occurred_at", Instant.now().toString())
        scope.launch {
            queueLock.withLock {
                val q = runCatching { JSONArray(prefs.getString("queue", "[]")) }.getOrDefault(JSONArray())
                q.put(row)
                val trimmed = if (q.length() > MAX_QUEUE) JSONArray().also { t -> for (i in q.length() - MAX_QUEUE until q.length()) t.put(q.get(i)) } else q
                prefs.edit().putString("queue", trimmed.toString()).apply()
            }
        }
    }

    /** Ao sair da conta: descarta eventos pendentes para não atribuí-los à próxima conta. */
    fun reset() { if (appContext != null) prefs.edit().clear().apply(); openedFor = null }

    /** Envia a fila; o que falhar continua guardado para a próxima tentativa. */
    fun flush() {
        if (appContext == null) return
        scope.launch {
            delay(1500) // agrupa eventos que chegam juntos
            queueLock.withLock {
                val q = runCatching { JSONArray(prefs.getString("queue", "[]")) }.getOrDefault(JSONArray())
                if (q.length() == 0) return@withLock
                if (Cloud.sendAdEvents(q)) prefs.edit().putString("queue", "[]").apply()
            }
        }
    }
}
