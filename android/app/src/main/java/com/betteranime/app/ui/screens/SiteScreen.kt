package com.betteranime.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.betteranime.app.data.AppState
import com.betteranime.app.data.Cloud
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * Páginas do site dentro do app: salas para assistir junto (vídeo sincronizado, chat e voz), amigos e
 * perfis públicos. O site abre em "modo app" (sem cabeçalho e rodapé) e usa a conta e o perfil do app
 * pelo objeto window.BAApp, que só as páginas do próprio site recebem.
 */
private const val SITE = "https://betteranime.org"
private val SITE_HOSTS = setOf("betteranime.org", "www.betteranime.org")
private val SITE_ORIGINS = setOf("https://betteranime.org", "https://www.betteranime.org")

private fun isSite(url: String?): Boolean = runCatching { Uri.parse(url) }.getOrNull()
    ?.let { it.scheme == "https" && it.host?.lowercase() in SITE_HOSTS } == true

private fun siteUrl(path: String): String {
    val p = if (path.startsWith("/")) path else "/$path"
    return SITE + p + (if ('?' in p) "&" else "?") + "app=1"
}

private fun titleOf(url: String?): String? {
    val path = runCatching { Uri.parse(url).path }.getOrNull().orEmpty()
    return when {
        path.startsWith("/sala/") -> null // A sala tem o próprio topo (voltar, nome e pessoas).
        path.startsWith("/salas") -> "Assistir junto"
        path.startsWith("/amigos") -> "Amigos"
        path.startsWith("/u/") -> "Perfil"
        path.startsWith("/ranking") -> "Ranking"
        else -> "Better Anime"
    }
}

/** Dados da conta que o site lê pelo window.BAApp. */
private class BridgeData {
    @Volatile var token: String = ""
    @Volatile var topIsSite: Boolean = false
    val userId: String get() = Cloud.userId.orEmpty()
    val email: String get() = AppState.email
    val profileId: String get() = AppState.profileId ?: Cloud.userId.orEmpty()
}

private fun bridgeScript(d: BridgeData): String {
    fun q(v: String) = JSONObject.quote(v)
    return """
        (function(){
          var s = {t: ${q(d.token)}, u: ${q(d.userId)}, e: ${q(d.email)}, p: ${q(d.profileId)}};
          window.__baSet = function(t){ s.t = t || ""; };
          function post(o){ try { BANative.postMessage(JSON.stringify(o)); } catch (e) {} }
          window.BAApp = {
            token: function(){ return s.t; }, userId: function(){ return s.u; },
            email: function(){ return s.e; }, profileId: function(){ return s.p; },
            share: function(t, u){ post({share: [String(t || ""), String(u || "")]}); },
            close: function(){ post({close: true}); }
          };
        })();
    """.trimIndent()
}

/** Versão para WebViews antigas (sem script por origem): responde só com uma página do site na tela. */
private class LegacyBridge(val d: BridgeData, val onShare: (String, String) -> Unit, val onClose: () -> Unit) {
    @JavascriptInterface fun token(): String = if (d.topIsSite) d.token else ""
    @JavascriptInterface fun userId(): String = if (d.topIsSite) d.userId else ""
    @JavascriptInterface fun email(): String = if (d.topIsSite) d.email else ""
    @JavascriptInterface fun profileId(): String = if (d.topIsSite) d.profileId else ""
    @JavascriptInterface fun share(text: String?, url: String?) { if (d.topIsSite) onShare(text.orEmpty(), url.orEmpty()) }
    @JavascriptInterface fun close() { if (d.topIsSite) onClose() }
}

private fun shareText(context: android.content.Context, text: String, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, listOf(text, url).filter { it.isNotBlank() }.joinToString("\n"))
    runCatching { context.startActivity(Intent.createChooser(send, "Convidar para a sala").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SiteScreen(path: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val main = remember { Handler(Looper.getMainLooper()) }
    val data = remember { BridgeData() }
    val latestClose by rememberUpdatedState(onClose)
    var currentUrl by remember { mutableStateOf(siteUrl(path)) }
    var progress by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    val script = remember { arrayOfNulls<ScriptHandler>(1) }
    val modern = remember {
        WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
    }

    // Microfone para o chat de voz: o site pede, o app pergunta ao Android uma vez.
    var pendingMic by remember { mutableStateOf<PermissionRequest?>(null) }
    /** Explica para que serve o microfone antes de o Android perguntar. */
    var askMic by remember { mutableStateOf(false) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        pendingMic?.let { if (ok) it.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) else it.deny() }
        pendingMic = null
    }

    fun hideCustom() {
        val v = customView ?: return
        (v.parent as? ViewGroup)?.removeView(v)
        customView = null
        customCallback?.onCustomViewHidden(); customCallback = null
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.window?.let { w ->
            WindowCompat.getInsetsController(w, w.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val web = remember {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#0B0B10"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.setSupportMultipleWindows(false)
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.userAgentString = settings.userAgentString + " BetterAnimeApp"
            if (modern) {
                WebViewCompat.addWebMessageListener(this, "BANative", SITE_ORIGINS) { _, message, origin, isMainFrame, _ ->
                    if (!isMainFrame || origin.toString().trimEnd('/') !in SITE_ORIGINS) return@addWebMessageListener
                    val o = runCatching { JSONObject(message.data.orEmpty()) }.getOrNull() ?: return@addWebMessageListener
                    o.optJSONArray("share")?.let { shareText(context, it.optString(0), it.optString(1)) }
                    if (o.optBoolean("close")) latestClose()
                }
                script[0] = WebViewCompat.addDocumentStartJavaScript(this, bridgeScript(data), SITE_ORIGINS)
            } else {
                addJavascriptInterface(LegacyBridge(data, { t, u -> main.post { shareText(context, t, u) } },
                    { main.post { latestClose() } }), "BAApp")
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame || isSite(request.url.toString())) return false
                    // Links de fora do site abrem no navegador.
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    return true
                }
                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    data.topIsSite = isSite(url); failed = false
                }
                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    if (url != null) { currentUrl = url; data.topIsSite = isSite(url) }
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) failed = true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                override fun onPermissionRequest(request: PermissionRequest) {
                    val wantsMic = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
                    if (!wantsMic || !isSite(request.origin.toString())) { request.deny(); return }
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                        request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                    else { pendingMic?.deny(); pendingMic = request; askMic = true }
                }
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    if (customView != null) { callback.onCustomViewHidden(); return }
                    customView = view; customCallback = callback
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    activity?.window?.let { w ->
                        WindowCompat.getInsetsController(w, w.decorView).apply {
                            hide(WindowInsetsCompat.Type.systemBars())
                            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        }
                    }
                }
                override fun onHideCustomView() { hideCustom() }
            }
        }
    }

    // A página abre já na conta e no perfil do app: um código de uso único (2 min) faz o login do site.
    LaunchedEffect(web) {
        val code = if (AppState.signedIn) Cloud.webLoginCode(AppState.profileId) else null
        val target = if (path.startsWith("/")) path else "/$path"
        web.loadUrl(if (code != null) "$SITE/entrar-app?c=" + Uri.encode(code) + "&next=" + Uri.encode(target) else siteUrl(path))
    }

    DisposableEffect(web) {
        onDispose {
            hideCustom()
            pendingMic?.deny(); pendingMic = null
            // Sai da página antes de fechar: a sala salva o ponto do vídeo e desliga a voz.
            web.loadUrl("about:blank")
            main.postDelayed({ runCatching { web.destroy() } }, 3_000)
        }
    }

    BackHandler {
        when {
            customView != null -> hideCustom()
            web.canGoBack() && isSite(web.url) && web.copyBackForwardList().currentIndex > 0 -> web.goBack()
            else -> onClose()
        }
    }

    if (askMic) AlertDialog(
        onDismissRequest = { askMic = false; pendingMic?.deny(); pendingMic = null },
        title = { Text("Conversar por voz na sala") },
        text = { Text("Para falar com quem está na sala, o Better Anime usa o microfone só enquanto o chat de voz estiver ligado. " +
            "O áudio vai direto para a sala e não é gravado.") },
        confirmButton = { TextButton(onClick = { askMic = false; micLauncher.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = { askMic = false; pendingMic?.deny(); pendingMic = null }) { Text("Agora não") } },
    )

    val title = titleOf(currentUrl)
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B10))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            if (title != null) {
                Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (web.canGoBack() && web.copyBackForwardList().currentIndex > 0) web.goBack() else onClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White)
                    }
                    Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().height(2.dp),
                color = BAColors.AccentLight, trackColor = Color.Transparent)
            Box(Modifier.fillMaxSize()) {
                AndroidView(factory = { web.also { (it.parent as? ViewGroup)?.removeView(it) } }, modifier = Modifier.fillMaxSize())
                if (failed) {
                    Column(Modifier.fillMaxSize().background(Color(0xFF0B0B10)).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Outlined.CloudOff, null, tint = BAColors.TextDim, modifier = Modifier.size(42.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Sem conexão com o servidor.", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { failed = false; web.reload() }) { Text("Tentar de novo") }
                    }
                }
            }
        }
        // Tela cheia do vídeo da sala.
        customView?.let { v ->
            AndroidView(factory = { ctx -> FrameLayout(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                (v.parent as? ViewGroup)?.removeView(v)
                addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            } }, modifier = Modifier.fillMaxSize())
        }
    }
}
