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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
    private const val MAX_QUEUE = 120
    private var placement = ""
    private var gameId = ""
    @Volatile private var ready = false
    @Volatile private var loading = false
    var bannerUnit by androidx.compose.runtime.mutableStateOf(""); private set
    var sdkReady by androidx.compose.runtime.mutableStateOf(false); private set
    /** "break" = intervalo com o episódio em card ao lado de um banner grande; "interstitial" = tela cheia. */
    private var adFormat = "break"
    /** Segundos do intervalo antes de liberar o episódio. */
    var breakSeconds = 10; private set
    private var everyEpisodes = 5
    private var helpMoreEvery = 3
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
        everyEpisodes = cfg.adEveryEpisodes.coerceIn(1, 50)
        helpMoreEvery = cfg.helpMoreEvery.coerceIn(1, 50)
        adFormat = cfg.adFormat
        breakSeconds = cfg.adBreakSeconds.coerceIn(5, 60)
        if (cfg.unityGameId.isBlank()) return
        if (bannerUnit != cfg.unityBannerUnit) bannerUnit = cfg.unityBannerUnit
        if (cfg.unityAdUnit.isBlank()) return
        placement = cfg.unityAdUnit
        if (UnityAds.isInitialized && gameId == cfg.unityGameId) { sdkReady = true; load(); return }
        gameId = cfg.unityGameId
        UnityAds.initialize(context.applicationContext, cfg.unityGameId, cfg.unityTest, object : IUnityAdsInitializationListener {
            override fun onInitializationComplete() { sdkReady = true; track("init_ok"); load() }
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

    // ---------- Anúncio a cada N episódios ----------
    // Conta episódios assistidos (≥ 70% ou até o fim), cada episódio uma vez só.
    // Ao abrir o próximo episódio com o contador em N, o anúncio aparece antes do vídeo.

    /** Chamado pelo player a cada gravação de progresso. */
    fun onProgress(key: String, positionMs: Long, durationMs: Long) {
        if (appContext == null || durationMs <= 0 || positionMs < durationMs * 7 / 10) return
        val counted = prefs.getStringSet("counted", emptySet()).orEmpty()
        if (key in counted) return
        val next = (counted + key).let { if (it.size > 300) it.drop(it.size - 300).toSet() else it }
        val n = prefs.getInt("since_ad", 0) + 1
        prefs.edit().putStringSet("counted", next).putInt("since_ad", n).apply()
        track("episode_watched", "$n/$effectiveEvery")
        appContext?.let { ReviewPrompt.episodeWatched(it) }
    }

    /** Há anúncio pendente antes deste episódio? (nunca para VIP ou sem anúncio configurado) */
    /** "Ajudar mais" ligado: anúncio a cada 3 episódios (valor do painel); desligado: a cada 5. */
    private val effectiveEvery get() = if (AppState.helpMore) helpMoreEvery else everyEpisodes

    fun dueBeforeEpisode(): Boolean =
        appContext != null && !AppState.isVip && (placement.isNotBlank() || useBreak) && prefs.getInt("since_ad", 0) >= effectiveEvery

    /** Espera o SDK da Unity terminar de iniciar (logo após abrir o app), até [maxMs]. */
    suspend fun awaitReady(maxMs: Long = 4_000) {
        var waited = 0L
        while (!sdkReady && waited < maxMs) { delay(200); waited += 200 }
    }

    /** Usar o intervalo com card + banner (painel em "break", banner configurado e SDK pronto). */
    val useBreak get() = adFormat == "break" && bannerUnit.isNotBlank() && sdkReady

    // ---------- Intervalo com card + banner ----------
    // Usa os mesmos eventos do anúncio de tela cheia, para o monitoramento continuar valendo:
    // início ao aparecer o banner, conclusão ao fim da contagem; app fechado no meio = "abandoned".
    fun breakStarted() {
        if (appContext == null) return
        track("opportunity", "break")
        prefs.edit().putBoolean("showing", true).putString("showing_placement", "BREAK $bannerUnit").apply()
        track("show_start", "BREAK")
    }
    fun breakCompleted() {
        if (appContext == null) return
        prefs.edit().putBoolean("showing", false).putInt("since_ad", 0).apply()
        track("show_complete", "BREAK"); flush()
    }
    /** Saiu do intervalo antes do fim: não conta como visto, o anúncio continua devido. */
    fun breakLeft() {
        if (appContext == null) return
        prefs.edit().putBoolean("showing", false).apply(); flush()
    }

    /**
     * Mostra o anúncio pendente e chama [onDone] ao terminar (concluído, pulado ou falha).
     * Concluído/pulado zera o contador. Falha ou anúncio indisponível mantém o contador:
     * o próximo episódio tenta de novo. Espera até 6 s o anúncio carregar.
     */
    suspend fun showBeforeEpisode(activity: Activity?, onDone: () -> Unit) {
        if (activity == null || !dueBeforeEpisode()) { onDone(); return }
        if (!ready) {
            load()
            var waited = 0
            while (!ready && waited < 6000) { delay(250); waited += 250 }
        }
        if (!ready) {
            track("opportunity", if (UnityAds.isInitialized) "not_ready" else "not_initialized")
            flush(); onDone(); return
        }
        track("opportunity", "ready")
        ready = false
        val shownPlacement = placement
        var finished = false
        var started = false
        fun finish() { if (!finished) { finished = true; onDone() } }
        // Se o anúncio não começar em 12 s (activity fechada, SDK travado), libera o episódio.
        scope.launch {
            delay(12_000)
            if (!started && !finished) kotlinx.coroutines.withContext(Dispatchers.Main) {
                track("show_failed", "TIMEOUT sem início"); finish()
            }
        }
        UnityAds.show(activity, shownPlacement, UnityAdsShowOptions(), object : IUnityAdsShowListener {
            override fun onUnityAdsShowStart(placementId: String?) {
                started = true
                prefs.edit().putBoolean("showing", true).putString("showing_placement", shownPlacement).apply()
                track("show_start")
            }
            override fun onUnityAdsShowFailure(placementId: String?, error: UnityAds.UnityAdsShowError?, message: String?) {
                prefs.edit().putBoolean("showing", false).apply()
                track("show_failed", "${error?.name ?: "UNKNOWN"} ${message.orEmpty()}")
                load(); flush(); finish()
            }
            override fun onUnityAdsShowClick(placementId: String?) {}
            override fun onUnityAdsShowComplete(placementId: String?, state: UnityAds.UnityAdsShowCompletionState?) {
                prefs.edit().putBoolean("showing", false).putInt("since_ad", 0).apply()
                track("show_complete", state?.name ?: "")
                load(); flush(); finish()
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
    fun reset() {
        if (appContext == null) return
        // Mantém o contador de episódios (trocar de conta não "zera" anúncios); descarta só a fila de eventos.
        prefs.edit().remove("queue").apply(); openedFor = null
    }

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
