package com.betteranime.app.ui.screens

import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.LayoutInflater
import com.betteranime.app.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import kotlin.math.roundToInt
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.HttpDataSource
import androidx.media3.ui.PlayerView
import com.betteranime.app.data.AppState
import com.betteranime.app.data.CatalogEpisode
import com.betteranime.app.data.CatalogPlayback
import com.betteranime.app.data.CommentCountApiSource
import com.betteranime.app.data.PlaybackAvailability
import com.betteranime.app.data.PlaybackIssue
import com.betteranime.app.data.CatalogRef
import com.betteranime.app.data.DetailSource
import com.betteranime.app.ui.theme.BAColors
import kotlinx.coroutines.delay

private fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun fmtShort(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60)
    else "%02d:%02d".format(s / 60, s % 60)
}

/** Tela de episódio com a disposição original, alimentada exclusivamente por dados reais. */
@Composable
fun CatalogPlayerScreen(ref: CatalogRef, episode: CatalogEpisode, language: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // TV já é sempre deitada: lá o voltar sai do player (antes tentava girar a tela e não saía).
    val tvMode = remember { com.betteranime.app.ui.components.Tv.isTv(context) }
    val rotates = landscape && !tvMode
    // Modo janela (picture-in-picture): só o vídeo, sem controles.
    val inPip = PlayerPip.inPip
    var detail by remember(ref.path, episode.season) { mutableStateOf(DetailSource.snapshot(context, ref, episode.season)) }
    var selectedNumber by rememberSaveable(ref.path, episode.season, episode.number) { mutableIntStateOf(episode.number) }
    var selectedLanguage by rememberSaveable(ref.path, episode.season, episode.number) { mutableStateOf(language) }
    var showComments by rememberSaveable { mutableStateOf(false) }
    var pendingEpisode by remember { mutableStateOf<CatalogEpisode?>(null) }
    val adScope = androidx.compose.runtime.rememberCoroutineScope()
    val prefetchScope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(ref.path, episode.season) {
        detail = DetailSource.load(context.applicationContext, ref, episode.season) ?: detail
    }
    val episodes = (detail?.episodes.orEmpty() + episode).filter { it.season == episode.season }.distinctBy { it.number }.sortedBy { it.number }
    val current = (episodes.firstOrNull { it.number == selectedNumber } ?: episode).let {
        if (it.number == episode.number && episode.episodeId != null)
            it.copy(episodeId = episode.episodeId) else it
    }
    val next = episodes.firstOrNull { it.number > selectedNumber }
    // Estatística do painel: episódio aberto (anime + episódio).
    LaunchedEffect(ref.path, current.season, current.number) {
        com.betteranime.app.data.Ads.track("episode_play", "${ref.path}|${ref.title.take(120)}|${current.season}:${current.number}")
    }
    // Comentários do próprio app, por episódio (carregados só quando a pessoa abre).
    val comments = remember(ref.path, current.season, current.number) { CommentsState("${ref.path}:${current.season}:${current.number}") }
    val commentScope = androidx.compose.runtime.rememberCoroutineScope()
    val episodeListState = rememberLazyListState()
    LaunchedEffect(comments, showComments) {
        // Os comentários entram acima dos episódios: volta ao topo para eles ficarem visíveis.
        if (showComments) { episodeListState.scrollToItem(0); comments.loadIfNeeded() }
    }
    val playbackRef = ref.copy(imageUrl = detail?.imageUrl?.ifBlank { ref.imageUrl } ?: ref.imageUrl)

    // Intervalo de anúncio (card + banner) antes do próximo episódio, quando devido.
    var breakTarget by remember { mutableStateOf<Pair<CatalogEpisode, String>?>(null) }
    // Troca de idioma no meio do episódio: o novo áudio continua do mesmo ponto.
    var carryPosition by remember { mutableStateOf<Long?>(null) }
    fun startEpisode(ep: CatalogEpisode, lang: String) { selectedNumber = ep.number; selectedLanguage = lang }
    fun playEpisode(ep: CatalogEpisode, lang: String) {
        carryPosition = null
        if (com.betteranime.app.data.Ads.dueBeforeEpisode()) adScope.launch {
            com.betteranime.app.data.Ads.awaitReady()
            if (com.betteranime.app.data.Ads.useBreak) breakTarget = ep to lang
            else com.betteranime.app.data.Ads.showBeforeEpisode(activity) { startEpisode(ep, lang) }
        } else startEpisode(ep, lang)
    }

    // Avaliação do episódio (não gostei / gostei / amei) e reporte de problema.
    val episodeKey = "${ref.path}:${current.season}:${current.number}"
    var rating by remember(episodeKey) { mutableStateOf<Int?>(null) }
    LaunchedEffect(episodeKey) { rating = runCatching { com.betteranime.app.data.Cloud.myRating(episodeKey) }.getOrNull() }
    val rateScope = androidx.compose.runtime.rememberCoroutineScope()
    fun rate(value: Int) {
        val old = rating
        val new = if (old == value) null else value
        rating = new
        rateScope.launch {
            runCatching { com.betteranime.app.data.Cloud.rateEpisode(episodeKey, ref.path, ref.title, new) }.onFailure {
                rating = old
                android.widget.Toast.makeText(context, "Não foi possível salvar a avaliação.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    var reporting by remember { mutableStateOf(false) }
    // "Assistir junto": cria a sala com este episódio a partir do ponto atual.
    var together by remember { mutableStateOf(false) }
    // Reporte aberto pela caixa de erro: motivo e diagnóstico já preenchidos.
    var reportPrefill by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun toggleFullscreen() {
        activity?.requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
    BackHandler(enabled = rotates) { toggleFullscreen() }
    LaunchedEffect(activity, landscape) {
        activity?.window?.let { window ->
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            if (landscape) {
                bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                bars.hide(WindowInsetsCompat.Type.systemBars())
            } else bars.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(activity) {
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose {
            // Saindo do player depois de alguns episódios: pede a avaliação na Play Store (uma vez).
            com.betteranime.app.data.ReviewPrompt.maybeAsk(activity)
            activity?.window?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = previousOrientation
            // Brilho ajustado no player vale só dentro dele.
            PlayerSession.brightness = -1f
            PlayerSession.locked = false
            activity?.window?.let { w -> w.attributes = w.attributes.apply {
                screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        }
    }

    val video: @Composable (Modifier) -> Unit = { modifier ->
        key(ref.path, current.season, current.number, selectedLanguage) {
            EpisodeVideo(
                ref = playbackRef, episode = current, language = selectedLanguage,
                landscape = landscape, modifier = modifier,
                onBack = { if (rotates) toggleFullscreen() else onBack() },
                onNext = next?.let { ep -> { playEpisode(ep, selectedLanguage) } },
                episodes = episodes, onPickEpisode = { ep -> playEpisode(ep, selectedLanguage) },
                onLanguage = { lang, pos -> carryPosition = pos; selectedLanguage = lang },
                startAt = carryPosition, rating = rating, onRate = ::rate, onReport = { reporting = true },
                onReportError = { diag -> reportPrefill = "nao_carrega" to diag; reporting = true },
                onFullscreen = { toggleFullscreen() },
                onTogether = { together = true },
                onNearEnd = next?.let { ep -> {
                    // Perto do fim: já descobre o vídeo do próximo episódio e abre a conexão com o servidor dele.
                    prefetchScope.launch {
                        runCatching { CatalogPlayback.inspect(context.applicationContext, ref, ep.number, ep.season, ep.episodeId) }
                            .getOrNull()?.sources?.let { list ->
                                (list.firstOrNull { it.language.equals(selectedLanguage, true) } ?: list.firstOrNull())
                                    ?.let { com.betteranime.app.data.PlayerFactory.warmUp(it.uri) }
                            }
                    }
                } }
            )
        }
    }

    breakTarget?.let { (target, lang) ->
        com.betteranime.app.ui.components.AdBreakScreen(playbackRef, target, lang,
            onDone = { breakTarget = null; startEpisode(target, lang) },
            onLeave = { breakTarget = null },
            onFallback = {
                breakTarget = null
                adScope.launch { com.betteranime.app.data.Ads.showBeforeEpisode(activity) { startEpisode(target, lang) } }
            })
        return
    }

    // Uma única instância do player permanece na composição ao girar o dispositivo.
    Column(Modifier.fillMaxSize().clipToBounds().background(if (landscape || inPip) Color.Black else BAColors.Background)) {
        video(if (landscape || inPip) Modifier.fillMaxSize() else Modifier.statusBarsPadding().fillMaxWidth().aspectRatio(16f / 9f))
        if (!landscape && !inPip) {
            // Banner da Unity logo abaixo do vídeo (só em pé; some na tela cheia e para VIP).
            com.betteranime.app.ui.components.BannerAd(Modifier.padding(top = 8.dp), bottomInset = false)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF55555C)))
            Spacer(Modifier.height(20.dp))
            RatingRow(rating, ::rate, onReport = { reporting = true })
            Spacer(Modifier.height(12.dp))
            WatchTogetherRow { together = true }
            Spacer(Modifier.height(14.dp))
            if (com.betteranime.app.data.Downloads.ENABLED && remember(playbackRef.path, com.betteranime.app.data.Downloads.animeEnabled, com.betteranime.app.data.Downloads.filmsEnabled) {
                com.betteranime.app.data.Downloads.allowedFor(context, playbackRef) }) DownloadRow(playbackRef, current, selectedLanguage)
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.padding(horizontal = 9.5.dp).fillMaxWidth().height(30.dp)
                    .background(BAColors.AccentDark, RoundedCornerShape(3.dp))
                    .clickable { showComments = !showComments },
                contentAlignment = Alignment.Center
            ) {
                Text(if (showComments) "OCULTAR COMENTÁRIOS"
                    else "MOSTRAR COMENTÁRIOS" + (comments.comments.size.takeIf { it > 0 }?.let { " ($it)" } ?: ""),
                    color = Color(0xFFD5D5DD), fontSize = 16.sp, fontWeight = FontWeight.Light)
            }
            Spacer(Modifier.height(28.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(), state = episodeListState,
                contentPadding = PaddingValues(horizontal = 9.5.dp)) {
                if (showComments) commentItems(comments,
                    onSend = { commentScope.launch { comments.post() } },
                    onDelete = { c -> commentScope.launch { comments.delete(c) } },
                    onLike = { c -> commentScope.launch { comments.like(c) } })
                // Lista fornecida pelo catálogo; não gera números de episódios de exemplo.
                items(episodes, key = { it.number }) { ep ->
                    Column(Modifier.background(BAColors.Surface)) {
                        Box(Modifier.fillMaxWidth().height(52.dp)
                            .clickable { pendingEpisode = ep }.padding(start = 19.5.dp),
                            contentAlignment = Alignment.CenterStart) {
                            Text("Episódio %02d".format(ep.number), color = Color(0xFFD3D3D8),
                                fontSize = 18.sp, fontWeight = FontWeight.Light)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(BAColors.Divider))
                    }
                }
            }
        }
    }
    if (together) {
        WatchTogetherDialog(playbackRef, current, selectedLanguage, onDismiss = { together = false })
    }
    if (reporting) {
        ReportDialog(
            label = "T${current.season}:E${current.number} • ${ref.title}",
            initialReason = reportPrefill?.first, initialDetails = reportPrefill?.second.orEmpty(),
            onDismiss = { reporting = false; reportPrefill = null },
            onSend = { reason, details ->
                rateScope.launch {
                    val msg = runCatching {
                        com.betteranime.app.data.Cloud.reportEpisode(episodeKey, ref.path, ref.title,
                            "T${current.season}:E${current.number} ${current.title}".trim(), reason, details)
                    }.fold({ "Obrigado! O problema foi enviado." }, { it.message?.takeIf { m -> m.length < 90 } ?: "Não foi possível enviar." })
                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                }
                reporting = false; reportPrefill = null
            })
    }
    pendingEpisode?.let { target ->
        val availability by androidx.compose.runtime.produceState(com.betteranime.app.data.PlaybackAvailability(emptyList()), ref.path, target.number, target.season, target.episodeId) {
            value = CatalogPlayback.inspect(context, ref, target.number, target.season, target.episodeId)
        }
        val authorized = availability.sources.map { it.language }.distinct()
        val observed = episodeLanguageOptions(target.language)
        EpisodeOptionsDialog(
            onDismiss = { pendingEpisode = null },
            onConfirm = { selected, _, _ ->
                pendingEpisode = null
                // Mesmo episódio e idioma que já estão tocando: só fecha a janela.
                if (target.number != selectedNumber || !selected.equals(selectedLanguage, true))
                    // A cada N episódios assistidos, o anúncio aparece antes do próximo começar.
                    playEpisode(target, selected)
            },
            languages = observed,
            authorizedLanguages = authorized,
            availabilityKnown = availability.verified,
            ref = playbackRef, episode = target
        )
    }
}

/** Uma opção corresponde a uma faixa de vídeo efetivamente anunciada pelo player. */
private data class VideoQuality(val height: Int, val group: TrackGroup, val index: Int, val bitrate: Int)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun videoQualities(tracks: Tracks): List<VideoQuality> =
    tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.flatMap { group ->
        (0 until group.length).mapNotNull { index ->
            val format = group.getTrackFormat(index)
            if (group.isTrackSupported(index) && format.height > 0)
                VideoQuality(format.height, group.mediaTrackGroup, index, format.bitrate)
            else null
        }
    }.sortedByDescending { it.bitrate }.distinctBy { it.height }.sortedByDescending { it.height }

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun EpisodeVideo(
    ref: CatalogRef, episode: CatalogEpisode, language: String, landscape: Boolean,
    modifier: Modifier, onBack: () -> Unit, onNext: (() -> Unit)?,
    onFullscreen: () -> Unit, onNearEnd: (() -> Unit)? = null,
    episodes: List<CatalogEpisode> = emptyList(), onPickEpisode: (CatalogEpisode) -> Unit = {},
    onLanguage: (String, Long) -> Unit = { _, _ -> }, startAt: Long? = null,
    rating: Int? = null, onRate: (Int) -> Unit = {}, onReport: () -> Unit = {},
    onReportError: (String) -> Unit = {}, onTogether: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    var attempt by remember { mutableIntStateOf(0) }
    val result by key(ref.path, episode.number, episode.season, language, episode.episodeId, attempt) {
        produceState<Pair<Int, PlaybackAvailability?>>(Pair(-1, null)) {
            val generation = attempt
            val availability = CatalogPlayback.inspect(context, ref, episode.number, episode.season, episode.episodeId,
                forceRefresh = generation > 0)
            value = generation to availability
        }
    }
    // Episódio baixado neste idioma: toca do aparelho, sem esperar a internet.
    val offline = com.betteranime.app.data.Downloads.offlineMedia(ref.path, episode.season, episode.number, language)
    val loading = offline == null && result.first != attempt
    val availability = result.second.takeIf { result.first == attempt }
    val asset = offline ?: availability?.sources?.firstOrNull { it.language.equals(language, true) }
    val unavailableReason = when (availability?.issue) {
        PlaybackIssue.CATALOG_UNAVAILABLE -> "Catálogo indisponível ou não verificado."
        PlaybackIssue.EPISODE_NOT_FOUND -> "Episódio não encontrado na temporada."
        PlaybackIssue.EPISODE_MISMATCH -> "Identificação do episódio divergente."
        PlaybackIssue.API_UNAVAILABLE -> "A fonte deste episódio não respondeu agora. Tente de novo em alguns minutos."
        PlaybackIssue.NO_ONLINE_STREAM -> "Este episódio ainda não está disponível online."
        PlaybackIssue.SOURCE_NOT_ALLOWED -> "Fonte de mídia não autorizada."
        PlaybackIssue.NOT_CONFIGURED -> "Fonte de mídia não configurada."
        null -> if (availability?.sources?.isNotEmpty() == true && asset == null) "Idioma selecionado indisponível." else "Mídia indisponível"
    }
    // Player de outro site (painel > Mídias, tipo embed): WebView no lugar do vídeo.
    if (asset?.embed == true) {
        EmbedVideo(asset.uri, availability?.sources?.map { it.language }.orEmpty().distinctBy { it.lowercase() }, language, landscape, modifier,
            onBack = onBack, onFullscreen = onFullscreen, onLanguage = { onLanguage(it, 0L) })
        return
    }
    // Abertura marcada no painel para este anime (usada quando a API não informa).
    val manualIntro by produceState<LongRange?>(null, ref.path) { value = com.betteranime.app.data.Cloud.manualIntro(ref.path) }
    val player = remember(asset) { asset?.let { com.betteranime.app.data.PlayerFactory.create(context.applicationContext) } }
    val latestRef by rememberUpdatedState(ref)
    val latestEpisode by rememberUpdatedState(episode)
    val latestNext by rememberUpdatedState(onNext)
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    var touch by remember { mutableIntStateOf(0) }
    var zoomed by remember { mutableStateOf(false) }
    var error by remember(player) { mutableStateOf<String?>(null) }
    var buffering by remember(player) { mutableStateOf(player != null) }
    var seeking by remember { mutableStateOf(false) }
    var seekPosition by remember { mutableLongStateOf(0L) }
    var qualityOptions by remember(player) { mutableStateOf(emptyList<VideoQuality>()) }
    var selectedQuality by remember(player) { mutableStateOf<Int?>(null) }
    var actualHeight by remember(player) { mutableIntStateOf(0) }
    var qualityMenuOpen by remember { mutableStateOf(false) }
    var autoRecoveries by remember(player) { mutableIntStateOf(0) }
    // Internet caiu no meio do vídeo: espera a conexão voltar e continua sozinho do mesmo ponto.
    var waitingNet by remember(player) { mutableStateOf(false) }
    var panel by remember { mutableStateOf(PlayerPanel.None) }
    // Fim do episódio: contagem para o próximo (cancelável).
    var ended by remember(player) { mutableStateOf(false) }
    var autoNextCancelled by remember(player) { mutableStateOf(false) }
    // Toque duplo: lado e segundos acumulados do salto (-1 esquerda, 1 direita).
    var seekFlashSide by remember { mutableIntStateOf(0) }
    var seekFlashSeconds by remember { mutableIntStateOf(0) }
    var seekFlashKey by remember { mutableIntStateOf(0) }
    val inPip = PlayerPip.inPip
    // Tocando = pode virar janela ao sair do app.
    LaunchedEffect(playing) { PlayerPip.setEligible(activity, playing) }
    DisposableEffect(Unit) { onDispose { PlayerPip.setEligible(activity, false) } }
    LaunchedEffect(inPip) { if (inPip) { controls = false; panel = PlayerPanel.None } }
    var locked by remember { mutableStateOf(PlayerSession.locked) }
    var lockHint by remember { mutableIntStateOf(0) }
    LaunchedEffect(locked) { PlayerSession.locked = locked }
    // Velocidade escolhida vale para os próximos episódios da sessão.
    LaunchedEffect(player, PlayerSession.speed) { player?.setPlaybackSpeed(PlayerSession.speed) }
    // Brilho do player (só enquanto ele está aberto).
    LaunchedEffect(activity) { if (PlayerSession.brightness >= 0f) applyBrightness(activity, PlayerSession.brightness) }
    val brightness = if (PlayerSession.brightness >= 0f) PlayerSession.brightness else systemBrightness(activity)
    // Idiomas que a API confirmou para este episódio.
    val languages = (availability?.sources?.map { it.language }.orEmpty() + language).distinctBy { it.lowercase() }
    androidx.activity.compose.BackHandler(enabled = locked || panel != PlayerPanel.None) {
        if (panel != PlayerPanel.None) panel = PlayerPanel.None else lockHint++
    }
    // TV: com os controles na tela, o primeiro voltar só esconde os controles (o segundo sai do player).
    val tvRemote = remember { com.betteranime.app.ui.components.Tv.isTv(context) }
    androidx.activity.compose.BackHandler(enabled = tvRemote && controls && !locked && panel == PlayerPanel.None && error == null && player != null) {
        controls = false
    }

    fun retry() {
        player?.let { AppState.recordPlayback(latestRef, latestEpisode, language, it.currentPosition, it.duration) }
        error = null
        buffering = false
        playing = false
        qualityMenuOpen = false
        controls = true
        touch++
        attempt++
    }

    fun changeQuality(height: Int?) {
        val activePlayer = player ?: return
        val option = height?.let { h -> qualityOptions.firstOrNull { it.height == h } }
        if (height != null && option == null) return
        val parameters = activePlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        if (option != null) {
            parameters.setOverrideForType(TrackSelectionOverride(option.group, listOf(option.index)))
        }
        activePlayer.trackSelectionParameters = parameters.build()
        selectedQuality = height
        qualityMenuOpen = false
        touch++
    }

    if (player != null && asset != null) {
        DisposableEffect(player) {
            fun save() {
                AppState.recordPlayback(latestRef, latestEpisode, language, player.currentPosition, player.duration)
            }
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
                override fun onTracksChanged(tracks: Tracks) {
                    qualityOptions = videoQualities(tracks)
                    if (qualityOptions.isNotEmpty() && selectedQuality != null &&
                        qualityOptions.none { it.height == selectedQuality }) {
                        changeQuality(null)
                    }
                }
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    actualHeight = player.videoFormat?.height?.takeIf { it > 0 }
                        ?: videoSize.height.coerceAtLeast(0)
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    buffering = playbackState == Player.STATE_BUFFERING
                    ended = playbackState == Player.STATE_ENDED
                    if (playbackState == Player.STATE_READY) { error = null; autoRecoveries = 0 }
                    if (playbackState == Player.STATE_ENDED) {
                        save()
                        if (!AppState.isWatched(latestRef, latestEpisode.number, latestEpisode.season))
                            AppState.toggleWatched(latestRef, latestEpisode.number, latestEpisode.season)
                        // Com próximo episódio, o card de contagem aparece no lugar dos controles.
                        controls = latestNext == null
                        // Timer "fim do episódio": não passa para o próximo.
                        if (PlayerSession.sleepEnd) { PlayerSession.sleepEnd = false; autoNextCancelled = true; controls = true }
                    }
                }
                override fun onPlayerError(exception: PlaybackException) {
                    // Falha de rede passageira: recupera sozinho da mesma posição (até 3 vezes seguidas),
                    // sem mostrar erro. O contador zera quando o vídeo volta a tocar.
                    val transient = exception.errorCode in setOf(
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
                        PlaybackException.ERROR_CODE_TIMEOUT
                    ) || (exception.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS &&
                        generateSequence<Throwable>(exception) { it.cause }.take(12)
                            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode in 500..599)
                    if (transient && !com.betteranime.app.data.Net.online) {
                        waitingNet = true
                        buffering = true
                        return
                    }
                    if (transient && autoRecoveries < 3) {
                        autoRecoveries++
                        buffering = true
                        player.prepare()
                        player.playWhenReady = true
                        return
                    }
                    val httpCode = generateSequence<Throwable>(exception) { it.cause }.take(12)
                        .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
                    error = when (exception.errorCodeName) {
                        "ERROR_CODE_IO_BAD_HTTP_STATUS" -> when (httpCode) {
                            401, 403 -> "A fonte bloqueou o vídeo agora. Tente o outro idioma ou de novo mais tarde."
                            404, 410 -> "Mídia não encontrada no servidor."
                            429 -> "Limite de solicitações do servidor."
                            else -> "Servidor recusou ou não entregou a mídia."
                        }
                        "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED" -> "Falha de conexão com o servidor."
                        "ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT" -> "Servidor demorou para responder."
                        "ERROR_CODE_PARSING_MANIFEST_MALFORMED", "ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED" ->
                            "Formato da mídia inválido ou incompatível."
                        "ERROR_CODE_DECODER_INIT_FAILED", "ERROR_CODE_DECODING_FAILED" ->
                            "Falha de decodificação no aparelho."
                        else -> exception.errorCodeName
                    } + (httpCode?.let { " HTTP $it" } ?: "") + " [" + exception.errorCodeName + "]"
                    buffering = false
                    playing = false
                    controls = true
                }
            }
            val lifecycle = (activity as? LifecycleOwner)?.lifecycle
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) { player.pause(); save() }
            }
            player.addListener(listener)
            lifecycle?.addObserver(observer)
            val resume = startAt ?: AppState.history.firstOrNull {
                it.ref.path == ref.path && it.episode.number == episode.number && it.episode.season == episode.season && it.language.equals(language, true)
                    && it.positionMs < it.durationMs
            }?.positionMs ?: 0L
            player.setMediaItem(MediaItem.Builder().setUri(asset.uri)
                .setMimeType(when {
                    asset.hls -> MimeTypes.APPLICATION_M3U8
                    asset.uri.path.orEmpty().lowercase().endsWith(".webm") -> MimeTypes.VIDEO_WEBM
                    else -> MimeTypes.VIDEO_MP4
                }).build(), resume)
            player.prepare()
            player.playWhenReady = true
            onDispose {
                save()
                lifecycle?.removeObserver(observer)
                player.removeListener(listener)
                player.release()
            }
        }
        LaunchedEffect(player) {
            var lastSaved = 0L
            var nextPrefetched = false
            while (true) {
                val pos = player.currentPosition.coerceAtLeast(0)
                val dur = player.duration.coerceAtLeast(0)
                // Só atualiza o estado da tela quando algo visível depende dele (controles abertos ou
                // trecho da abertura). Com os controles escondidos, a tela não é redesenhada 5x por segundo.
                val watchIntro = asset.intro != null || manualIntro != null
                if (controls || seeking || watchIntro || kotlin.math.abs(pos - position) > 5_000) position = pos
                if (dur != duration) duration = dur
                PlayerSession.lastPos = pos; PlayerSession.lastDur = dur
                player.videoFormat?.height?.takeIf { it > 0 && it != actualHeight }?.let { actualHeight = it }
                // Perto do fim, prepara o próximo episódio (dados + conexão) para ele abrir mais rápido.
                if (!nextPrefetched && dur > 0 && pos > dur * 85 / 100) {
                    nextPrefetched = true
                    onNearEnd?.invoke()
                }
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastSaved >= 5_000) {
                    lastSaved = now
                    if (player.isPlaying) AppState.recordPlayback(latestRef, latestEpisode, language, pos, dur)
                }
                // TV/modo leve: com os controles escondidos, confere a abertura 2x por segundo (antes 4x, redesenhando o player).
                delay(if (controls || seeking) 250 else if (watchIntro) (if (com.betteranime.app.data.Perf.lite) 500L else 250L) else 1_000)
            }
        }
    }
    LaunchedEffect(player, waitingNet, com.betteranime.app.data.Net.online) {
        if (player != null && waitingNet && com.betteranime.app.data.Net.online) {
            delay(800)
            waitingNet = false
            autoRecoveries = 0
            player.prepare()
            player.playWhenReady = true
        }
    }
    // Timer para desligar: pausa na hora marcada.
    LaunchedEffect(player, PlayerSession.sleepAt) {
        val at = PlayerSession.sleepAt
        if (player == null || at <= 0L) return@LaunchedEffect
        while (System.currentTimeMillis() < at) delay(1_000)
        player.pause(); PlayerSession.sleepAt = 0L; controls = true
        android.widget.Toast.makeText(context, "Timer: vídeo pausado", android.widget.Toast.LENGTH_SHORT).show()
    }
    // Economia de dados: vídeo em até 480p (a escolha manual de qualidade continua valendo).
    LaunchedEffect(player, com.betteranime.app.data.DataSaver.active) {
        val p = player ?: return@LaunchedEffect
        val b = p.trackSelectionParameters.buildUpon()
        if (com.betteranime.app.data.DataSaver.active) b.setMaxVideoSize(854, 480) else b.clearVideoSizeConstraints()
        p.trackSelectionParameters = b.build()
    }
    LaunchedEffect(player, buffering, error, waitingNet) {
        if (player != null && buffering && error == null && !waitingNet) {
            delay(30_000)
            if (player.playbackState == Player.STATE_BUFFERING) {
                AppState.recordPlayback(latestRef, latestEpisode, language, player.currentPosition, player.duration)
                player.pause()
                player.stop()
                error = "Tempo de carregamento excedido"
                buffering = false
                controls = true
            }
        }
    }
    LaunchedEffect(controls, playing, touch, seeking, qualityMenuOpen, panel) {
        if (controls && playing && !seeking && !qualityMenuOpen && panel == PlayerPanel.None) { delay(3500); controls = false }
    }
    fun seekTo(value: Long) {
        if (duration > 0 && player != null) {
            position = value.coerceIn(0L, duration)
            player.seekTo(position)
        }
    }

    // Marcador de abertura do stream escolhido (se a API informar).
    // Abertura: a da API; se não vier, a marcada no painel para este anime.
    val intro = asset?.intro ?: manualIntro
    val inIntro = intro != null && player != null && position >= intro.first && position < intro.last - 800
    val skipIntro: (() -> Unit)? = if (intro != null && player != null) ({ seekTo(intro.last) }) else null

    // Controle remoto (TV) e teclado: OK = tocar/pausar, ◀ ▶ = 10 s, ▲ ▼ = mostrar controles, teclas de mídia.
    val keyFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var rootFocused by remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(Unit) { runCatching { keyFocus.requestFocus() } }
    LaunchedEffect(controls) { if (!controls) runCatching { keyFocus.requestFocus() } }
    // TV: painel aberto (episódios, idioma, velocidade) já recebe o controle, sem precisar de mais uma seta.
    LaunchedEffect(panel) {
        if (tvRemote && panel != PlayerPanel.None) { delay(150); runCatching { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Enter) } }
        else if (tvRemote) runCatching { keyFocus.requestFocus() }
    }
    fun togglePlayKey() {
        val p = player ?: return
        if (error != null) retry()
        else if (p.playWhenReady && p.playbackState != Player.STATE_ENDED) p.pause()
        else { if (p.playbackState == Player.STATE_ENDED) p.seekTo(0); p.play() }
    }
    // Segurar ◀ ▶ acelera: 10 s, depois 30 s, depois 1 min por passo.
    fun seekKey(side: Int, repeat: Int = 0) {
        val p = player ?: return
        if (duration <= 0) return
        val step = when { repeat > 24 -> 60; repeat > 8 -> 30; else -> 10 }
        seekFlashSeconds = if (seekFlashSide == side) seekFlashSeconds + step else step
        seekFlashSide = side; seekFlashKey++
        seekTo(p.currentPosition + side * step * 1000L)
    }
    Box(modifier.clipToBounds().background(Color.Black)
        .focusRequester(keyFocus)
        .onFocusChanged { rootFocused = it.isFocused }
        .onPreviewKeyEvent { e ->
            if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown || locked) return@onPreviewKeyEvent false
            when (e.key) {
                androidx.compose.ui.input.key.Key.MediaPlayPause, androidx.compose.ui.input.key.Key.MediaPlay,
                androidx.compose.ui.input.key.Key.MediaPause -> { togglePlayKey(); touch++; true }
                androidx.compose.ui.input.key.Key.MediaFastForward -> { seekKey(1, e.nativeKeyEvent.repeatCount); true }
                androidx.compose.ui.input.key.Key.MediaRewind -> { seekKey(-1, e.nativeKeyEvent.repeatCount); true }
                androidx.compose.ui.input.key.Key.MediaNext, androidx.compose.ui.input.key.Key.ChannelUp -> { onNext?.invoke(); onNext != null }
                // Canal ▼ / anterior: volta para o episódio anterior da lista.
                androidx.compose.ui.input.key.Key.MediaPrevious, androidx.compose.ui.input.key.Key.ChannelDown -> {
                    val prev = episodes.sortedWith(compareBy({ it.season }, { it.number }))
                        .lastOrNull { it.season < episode.season || (it.season == episode.season && it.number < episode.number) }
                    if (prev != null) onPickEpisode(prev)
                    prev != null
                }
                // Tecla de legenda/áudio do controle: escolhe o idioma.
                androidx.compose.ui.input.key.Key.Captions, androidx.compose.ui.input.key.Key.MediaAudioTrack -> {
                    if (languages.size > 1) { panel = PlayerPanel.Language; true } else false
                }
                else -> if (!controls && panel == PlayerPanel.None) when (e.key) {
                    // Durante a abertura, OK pula a abertura (o botão já aparece na tela); fora dela, pausa/continua.
                    androidx.compose.ui.input.key.Key.DirectionCenter, androidx.compose.ui.input.key.Key.Enter,
                    androidx.compose.ui.input.key.Key.NumPadEnter -> {
                        if (inIntro && skipIntro != null && tvRemote) skipIntro() else { togglePlayKey(); controls = true }
                        touch++; true
                    }
                    androidx.compose.ui.input.key.Key.DirectionLeft -> { seekKey(-1, e.nativeKeyEvent.repeatCount); true }
                    androidx.compose.ui.input.key.Key.DirectionRight -> { seekKey(1, e.nativeKeyEvent.repeatCount); true }
                    // TV: ▼ abre a lista de episódios por cima do vídeo (sem sair do player); ▲ mostra os controles.
                    androidx.compose.ui.input.key.Key.DirectionDown -> {
                        if (tvRemote && episodes.size > 1) panel = PlayerPanel.Episodes else controls = true
                        touch++; true
                    }
                    androidx.compose.ui.input.key.Key.DirectionUp -> { controls = true; touch++; true }
                    else -> false
                } else {
                    touch++
                    // Controles na tela e nada selecionado: a seta entra nos botões.
                    if (rootFocused && e.key in setOf(androidx.compose.ui.input.key.Key.DirectionLeft, androidx.compose.ui.input.key.Key.DirectionRight,
                            androidx.compose.ui.input.key.Key.DirectionUp, androidx.compose.ui.input.key.Key.DirectionDown,
                            androidx.compose.ui.input.key.Key.DirectionCenter)) {
                        focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Enter)
                        true
                    } else false
                }
            }
        }
        .focusable()) {
        if (player != null) {
            // TV: SurfaceView (o vídeo vai direto para a tela, sem passar pela placa de vídeo do app). Com TextureView
            // cada quadro era copiado e redesenhado junto com os botões, o que travava TV Box fraca. Na TV o zoom
            // usa o modo "preencher" do player; no celular continua o zoom de 1,2x.
            AndroidView(factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(if (tvRemote) R.layout.ba_player_view_tv else R.layout.ba_player_view, null, false) as PlayerView).apply {
                    useController = false
                    this.player = player
                }
            }, modifier = Modifier.matchParentSize().then(if (tvRemote) Modifier else Modifier.graphicsLayer {
                scaleX = if (zoomed) 1.2f else 1f
                scaleY = if (zoomed) 1.2f else 1f
            }), onReset = null, onRelease = { it.player = null; it.keepScreenOn = false },
                // Tela ligada enquanto o vídeo toca (antes o celular podia apagar no meio do episódio).
                update = {
                    it.player = player; it.keepScreenOn = playing || buffering
                    if (tvRemote) it.resizeMode = if (zoomed) androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                })
        }
        // Marca d'água: logo azul no canto nos primeiros segundos do episódio; depois some e o vídeo segue limpo.
        val markMs = com.betteranime.app.data.Watermark.seconds * 1000L
        val showMark = player != null && error == null && markMs > 0 && duration > 0 && position < markMs && !inPip
        val markAlpha by androidx.compose.animation.core.animateFloatAsState(if (showMark) 0.82f else 0f,
            androidx.compose.animation.core.tween(if (showMark) 400 else 900), label = "marca")
        if (markAlpha > 0.01f) Image(painterResource(R.drawable.marca_dagua), null,
            Modifier.align(Alignment.TopEnd).padding(top = if (landscape) 18.dp else 10.dp, end = if (landscape) 26.dp else 12.dp)
                .width(if (landscape) 82.dp else 54.dp).graphicsLayer { alpha = markAlpha }, contentScale = ContentScale.Fit)
        // Toque: mostra/esconde controles. Toque duplo: volta (esquerda) ou avança (direita) 10 s.
        Box(Modifier.fillMaxSize().pointerInput(locked, panel, player, duration) {
            detectTapGestures(
                onTap = {
                    when {
                        locked -> lockHint++
                        panel != PlayerPanel.None -> panel = PlayerPanel.None
                        else -> { controls = !controls; touch++ }
                    }
                },
                onDoubleTap = { o ->
                    if (!locked && panel == PlayerPanel.None && player != null && duration > 0) {
                        val side = if (o.x < size.width / 2f) -1 else 1
                        seekFlashSeconds = if (seekFlashSide == side) seekFlashSeconds + 10 else 10
                        seekFlashSide = side; seekFlashKey++
                        seekTo(player.currentPosition + side * 10_000L)
                        touch++
                    }
                })
        })
        if (seekFlashSide != 0 && !inPip) {
            LaunchedEffect(seekFlashKey) { delay(700); seekFlashSide = 0; seekFlashSeconds = 0 }
            Box(Modifier.align(if (seekFlashSide < 0) Alignment.CenterStart else Alignment.CenterEnd)
                .fillMaxHeight().fillMaxWidth(0.32f)
                .clip(if (seekFlashSide < 0) RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
                      else RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50))
                .background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (seekFlashSide < 0) Icons.Filled.Replay10 else Icons.Filled.Forward10, null,
                        tint = Color.White, modifier = Modifier.size(30.dp))
                    Text((if (seekFlashSide < 0) "-" else "+") + "${seekFlashSeconds}s", color = Color.White,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (controls && !locked && panel == PlayerPanel.None && !inPip) {
            PlayerControls(
                modifier = if (landscape) Modifier.fillMaxSize().displayCutoutPadding() else Modifier.fillMaxSize(),
                title = "T${episode.season}:E${episode.number} \"" + episode.title.ifBlank { "Episódio %02d".format(episode.number) } + "\"",
                subtitle = ref.title,
                landscape = landscape, playing = playing, position = if (seeking) seekPosition else position,
                duration = duration, hasMedia = player != null && error == null, seeking = seeking,
                qualities = qualityOptions.map { it.height }, selectedQuality = selectedQuality,
                actualHeight = actualHeight, qualityMenuOpen = qualityMenuOpen,
                onQualityMenu = { open -> qualityMenuOpen = open; touch++ },
                onQualitySelected = ::changeQuality,
                onBack = onBack, onNext = onNext,
                onReplay = { seekTo(position - 10_000); touch++ },
                onForward = { seekTo(position + 10_000); touch++ },
                onTogglePlay = {
                    if (player != null) {
                        if (error != null) retry()
                        else if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) player.pause()
                        else { if (player.playbackState == Player.STATE_ENDED) player.seekTo(0); player.play() }
                    }
                    touch++
                },
                onSeekChange = { seeking = true; seekPosition = it; touch++ },
                onSeekFinished = { if (seeking) seekTo(seekPosition); seeking = false; touch++ },
                onZoom = { zoomed = !zoomed; touch++ }, onFullscreen = onFullscreen,
                rating = rating, onRate = { onRate(it); touch++ }, onReport = { player?.pause(); onReport() },
                onLock = { locked = true; controls = false; lockHint++ },
                brightness = brightness,
                onBrightness = { PlayerSession.brightness = it; applyBrightness(activity, it); touch++ },
                speed = PlayerSession.speed,
                onPanel = { panel = it; touch++ },
                onTogether = { player?.pause(); onTogether() }
            )
        }
        // Painéis por cima do vídeo: velocidade, episódios, idioma.
        when (panel) {
            PlayerPanel.Speed -> SpeedPanel(PlayerSession.speed, landscape, Modifier.align(Alignment.BottomCenter)) {
                PlayerSession.speed = it; panel = PlayerPanel.None
            }
            PlayerPanel.Sleep -> SleepPanel(landscape, Modifier.align(Alignment.BottomCenter)) { minutes ->
                when (minutes) {
                    0 -> { PlayerSession.sleepAt = 0L; PlayerSession.sleepEnd = false }
                    -1 -> { PlayerSession.sleepAt = 0L; PlayerSession.sleepEnd = true }
                    else -> { PlayerSession.sleepEnd = false; PlayerSession.sleepAt = System.currentTimeMillis() + minutes * 60_000L }
                }
                android.widget.Toast.makeText(context, when (minutes) { 0 -> "Timer desligado"; -1 -> "Pausa no fim do episódio"; else -> "Pausa em $minutes min" },
                    android.widget.Toast.LENGTH_SHORT).show()
                panel = PlayerPanel.None
            }
            PlayerPanel.Episodes -> EpisodesPanel(episodes, episode, ref, landscape, Modifier.align(Alignment.CenterEnd),
                onClose = { panel = PlayerPanel.None }) { ep -> panel = PlayerPanel.None; if (ep.number != episode.number) onPickEpisode(ep) }
            PlayerPanel.Language -> LanguagePanel(languages, language, Modifier.align(Alignment.Center),
                onClose = { panel = PlayerPanel.None }) { lang ->
                panel = PlayerPanel.None
                if (!lang.equals(language, true)) onLanguage(lang, player?.currentPosition ?: 0L)
            }
            PlayerPanel.None -> Unit
        }
        // Tela travada: só o cadeado aparece (por 2,5 s a cada toque) para destravar.
        if (locked && !inPip) {
            var showLock by remember { mutableStateOf(true) }
            LaunchedEffect(lockHint) { showLock = true; delay(2_500); showLock = false }
            androidx.compose.animation.AnimatedVisibility(showLock, Modifier.align(Alignment.Center),
                enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(56.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xCC1A1A22))
                        .clickable { locked = false; controls = true; touch++ }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Lock, "Destravar tela", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Tela travada • toque no cadeado para destravar", color = Color.White, fontSize = 12.sp,
                        modifier = Modifier.background(Color(0x99000000), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }
        // Botão "Pular abertura": aparece sozinho durante a abertura (mesmo com os controles escondidos).
        androidx.compose.animation.AnimatedVisibility(
            visible = inIntro && !seeking && error == null && !inPip,
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = if (landscape) 40.dp else 12.dp, bottom = if (landscape) 70.dp else 46.dp),
            enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xE6FFFFFF))
                    .clickable { skipIntro?.invoke(); touch++ }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.SkipNext, null, tint = Color(0xFF111118), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (tvRemote) "Pular abertura (OK)" else "Pular abertura", color = Color(0xFF111118), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        val nextAction = onNext
        if (ended && nextAction != null && !autoNextCancelled && !locked) {
            NextEpisodeCard(landscape = landscape && !inPip, compact = inPip,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = if (landscape) 36.dp else 10.dp, bottom = if (landscape) 40.dp else 12.dp),
                onPlay = {
                    // Em janela, com anúncio devido, não abre o intervalo sozinho.
                    if (!(inPip && com.betteranime.app.data.Ads.dueBeforeEpisode())) nextAction()
                    else autoNextCancelled = true
                },
                onCancel = { autoNextCancelled = true; controls = true })
        }
        if (loading || buffering || player == null || error != null) {
            Column(
                Modifier.align(Alignment.Center)
                    .background(Color(0xE8111118), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (loading || (buffering && error == null)) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = Color(0xFF9AAAF0), strokeWidth = 2.dp)
                    Text(when {
                        waitingNet -> "Sem internet. O vídeo continua sozinho quando a conexão voltar."
                        loading -> "Carregando mídia…"
                        else -> "Carregando vídeo…"
                    }, color = Color.White, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                } else {
                    Text(if (error != null) "Não foi possível reproduzir o vídeo." else "Mídia indisponível",
                        color = Color.White, fontSize = 12.sp)
                    Text(error ?: unavailableReason, color = Color(0xFFB8B8C0), fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 4.dp))
                    availability?.diagnostic?.let {
                        Text(it, color = Color(0xFFB8B8C0), fontSize = 10.sp)
                    }
                    Text("T${episode.season} • EP ${episode.number} • $language",
                        color = Color(0xFFB8B8C0), fontSize = 10.sp)
                    // Outro idioma disponível: um toque para tentar nele.
                    val otherLanguage = availability?.sources?.map { it.language }?.distinct()?.firstOrNull { !it.equals(language, true) }
                    Row {
                        TextButton(onClick = ::retry, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                            Text("Tentar novamente", color = Color(0xFF9AAAF0), fontSize = 12.sp)
                        }
                        if (otherLanguage != null) TextButton(onClick = { onLanguage(otherLanguage, 0L) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                            Text("Ver $otherLanguage", color = Color(0xFF9AE6B4), fontSize = 12.sp)
                        }
                        TextButton(onClick = {
                            onReportError(listOfNotNull(error ?: unavailableReason, availability?.diagnostic,
                                "T${episode.season} EP ${episode.number} $language").joinToString(" | "))
                        }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                            Text("Reportar", color = Color(0xFFFF9AA6), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Modo janela (picture-in-picture). O player avisa se está tocando; ao sair do app pelo Início,
 * o vídeo continua numa janela pequena. Android 12+: entra sozinho; antes disso, pela MainActivity.
 */
object PlayerPip {
    var inPip by mutableStateOf(false)
    var eligible = false; private set

    // Janelinha do vídeo só no Android 8+ (no 7 o app funciona igual, só sem a janelinha).
    private fun supported(activity: Activity) = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
        activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)

    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.O)
    private fun params(autoEnter: Boolean): android.app.PictureInPictureParams =
        android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).apply {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                setAutoEnterEnabled(autoEnter); setSeamlessResizeEnabled(true)
            }
        }.build()

    fun setEligible(activity: Activity?, value: Boolean) {
        eligible = value
        if (activity == null || !supported(activity)) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
            runCatching { activity.setPictureInPictureParams(params(value)) }
    }

    /** Android 8–11: chamado quando a pessoa aperta Início com o vídeo tocando. */
    fun enter(activity: Activity) {
        if (!eligible || inPip || !supported(activity)) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
            runCatching { activity.enterPictureInPictureMode(params(true)) }
    }
}

/** Fim do episódio: "Próximo episódio em 5s" com Assistir agora / Cancelar. */
@Composable
private fun NextEpisodeCard(landscape: Boolean, compact: Boolean, modifier: Modifier, onPlay: () -> Unit, onCancel: () -> Unit) {
    var left by remember { mutableIntStateOf(5) }
    val play by rememberUpdatedState(onPlay)
    LaunchedEffect(Unit) { while (left > 0) { delay(1_000); left-- }; play() }
    if (compact) {
        Text("Próximo em ${left}s", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = modifier.background(Color(0xCC000000), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 3.dp))
        return
    }
    Column(modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xEE121219))
        .padding(if (landscape) 16.dp else 10.dp)) {
        Text("Próximo episódio em ${left}s", color = Color.White, fontSize = if (landscape) 16.sp else 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(if (landscape) 12.dp else 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(6.dp)).background(PlayerBlue).clickable { play() }
                .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Assistir agora", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Text("Cancelar", color = Color(0xFFD0D2DC), fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(6.dp))
                    .clickable(onClick = onCancel).padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

/** Painel aberto por cima do vídeo. */
private enum class PlayerPanel { None, Speed, Episodes, Language, Sleep }

/** Preferências do player que valem enquanto o app está aberto (entre episódios). */
internal object PlayerSession {
    var speed by mutableFloatStateOf(1f)
    /** Timer para desligar: hora (ms) em que pausa (0 = desligado) ou no fim do episódio. */
    var sleepAt by mutableLongStateOf(0L)
    var sleepEnd by mutableStateOf(false)
    var brightness by mutableFloatStateOf(-1f)
    var locked = false
    /** Onde o vídeo está (ms) e a duração: a sala "Assistir junto" começa desse ponto. */
    @Volatile var lastPos = 0L
    @Volatile var lastDur = 0L
}

private val PlayerBlue = Color(0xFF2F6BFF)
private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private fun speedLabel(v: Float) = (if (v % 1f == 0f) "%.0f".format(v) else "%s".format(v.toString().trimEnd('0'))).replace('.', ',') + "x"

private fun applyBrightness(activity: Activity?, value: Float) {
    activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = value.coerceIn(0.02f, 1f) } }
}

private fun systemBrightness(activity: Activity?): Float = runCatching {
    android.provider.Settings.System.getInt(activity!!.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f
}.getOrDefault(0.5f).coerceIn(0f, 1f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerControls(
    modifier: Modifier, title: String, subtitle: String, landscape: Boolean, playing: Boolean, position: Long,
    duration: Long, hasMedia: Boolean, seeking: Boolean,
    qualities: List<Int>, selectedQuality: Int?, actualHeight: Int, qualityMenuOpen: Boolean,
    onQualityMenu: (Boolean) -> Unit, onQualitySelected: (Int?) -> Unit,
    onBack: () -> Unit, onNext: (() -> Unit)?, onReplay: () -> Unit, onForward: () -> Unit,
    onTogglePlay: () -> Unit, onSeekChange: (Long) -> Unit, onSeekFinished: () -> Unit,
    onZoom: () -> Unit, onFullscreen: () -> Unit,
    rating: Int?, onRate: (Int) -> Unit, onReport: () -> Unit, onLock: () -> Unit,
    brightness: Float, onBrightness: (Float) -> Unit, speed: Float, onPanel: (PlayerPanel) -> Unit,
    onTogether: () -> Unit
) {
    // Tamanho dos controles conforme a tela: celular pequeno encolhe, tela grande cresce (sem cortar nada).
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val s = if (landscape) (conf.screenHeightDp / 380f).coerceIn(0.8f, 1.2f) else 1f
    val k = if (landscape) 1.3f * s else 1f
    val white = Color.White
    val inactive = Color(0xFF6A6A74)
    val mediaColor = if (hasMedia) white else inactive
    Box(modifier.background(Brush.verticalGradient(listOf(Color(0xB0000000), Color(0x55000000), Color(0x55000000), Color(0xC0000000))))) {
      Column(Modifier.fillMaxSize().then(if (landscape) Modifier.windowInsetsPadding(
          WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)) else Modifier)) {
        // ---------- Topo: voltar + título | avaliar | reportar, qualidade, travar ----------
        Row(Modifier.fillMaxWidth()
            .padding(start = 4.dp, end = if (landscape) 14.dp else 6.dp, top = if (landscape) (8 * s).dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = white, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = white, fontSize = if (landscape) (17 * s).sp else 13.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (landscape) Text(subtitle, color = Color(0xFFB9BBC6), fontSize = (12 * s).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (landscape) {
                RatingButtons(rating, onRate, size = (40 * s).dp)
                Spacer(Modifier.width((20 * s).dp))
            }
            IconButton(onClick = onReport, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Outlined.Flag, "Reportar problema", tint = white, modifier = Modifier.size(24.dp))
            }
            Box {
                IconButton(enabled = hasMedia && qualities.isNotEmpty(), onClick = { onQualityMenu(true) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Settings, "Qualidade do vídeo",
                        tint = if (hasMedia && qualities.isNotEmpty()) white else inactive, modifier = Modifier.size(23.dp))
                }
                DropdownMenu(expanded = qualityMenuOpen, onDismissRequest = { onQualityMenu(false) }) {
                    Text("Qualidade", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = BAColors.TextSecondary, fontWeight = FontWeight.Bold)
                    DropdownMenuItem(
                        text = { Text(if (selectedQuality == null && actualHeight > 0) "Auto (${actualHeight}p)" else "Auto") },
                        trailingIcon = { if (selectedQuality == null) Icon(Icons.Filled.Check, "Selecionado") },
                        onClick = { onQualitySelected(null) })
                    qualities.forEach { height ->
                        DropdownMenuItem(text = { Text("${height}p") },
                            trailingIcon = { if (selectedQuality == height) Icon(Icons.Filled.Check, "Selecionado") },
                            onClick = { onQualitySelected(height) })
                    }
                }
            }
            IconButton(onClick = onLock, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Outlined.LockOpen, "Travar tela", tint = white, modifier = Modifier.size(23.dp))
            }
        }

        // ---------- Meio: brilho | -10 play +10 | volume (as barras nunca invadem a barra do tempo) ----------
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val barH = (maxHeight - 40.dp).coerceIn(36.dp, (150 * s).dp)
            val sidePad = if (landscape) (22 * s).dp else 6.dp
            if (maxHeight >= 70.dp) {
                BrightnessBar(brightness, onBrightness, height = barH, modifier = Modifier.align(Alignment.CenterStart).padding(start = sidePad))
                VolumeBar(height = barH, modifier = Modifier.align(Alignment.CenterEnd).padding(end = sidePad))
            }
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((if (landscape) 84 * s else 30f).dp)) {
                IconButton(onClick = onReplay, enabled = hasMedia && duration > 0, modifier = Modifier.size((44 * k).dp)) {
                    Icon(Icons.Filled.Replay10, "Voltar 10 segundos", tint = mediaColor, modifier = Modifier.size((32 * k).dp))
                }
                IconButton(onClick = onTogglePlay, enabled = hasMedia, modifier = Modifier.size((60 * k).dp)) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (playing) "Pausar" else "Reproduzir", tint = mediaColor, modifier = Modifier.size((56 * k).dp))
                }
                IconButton(onClick = onForward, enabled = hasMedia && duration > 0, modifier = Modifier.size((44 * k).dp)) {
                    Icon(Icons.Filled.Forward10, "Avançar 10 segundos", tint = mediaColor, modifier = Modifier.size((32 * k).dp))
                }
            }
        }

        // ---------- Base: tempo | barra | duração; ações ----------
        Column(Modifier.fillMaxWidth()
            .padding(start = if (landscape) 18.dp else 8.dp, end = if (landscape) 18.dp else 4.dp, bottom = if (landscape) (6 * s).dp else 0.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val seekable = hasMedia && duration > 0
                val timeSize = if (landscape) (14 * s).sp else 12.sp
                if (landscape) {
                    Text(if (duration > 0) fmtShort(position.coerceIn(0L, duration)) else "--:--", color = white, fontSize = timeSize,
                        modifier = Modifier.widthIn(min = 44.dp), maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                }
                SeekBar(
                    fraction = if (duration > 0) (position.coerceIn(0L, duration).toFloat() / duration) else 0f,
                    enabled = seekable,
                    color = if (seekable) PlayerBlue else inactive,
                    thumbSize = if (landscape) 16.dp else 14.dp,
                    onSeek = { f -> onSeekChange((f * duration).toLong()) },
                    onSeekFinished = onSeekFinished,
                    modifier = Modifier.weight(1f).height(if (landscape) 34.dp else 30.dp)
                )
                Spacer(Modifier.width(10.dp))
                // Paisagem: duração total. Retrato: quanto falta (ao arrastar, o ponto escolhido).
                Text(when {
                    duration <= 0 -> "--:--"
                    landscape -> fmtShort(duration)
                    seeking -> fmtShort(position)
                    else -> fmtShort(duration - position)
                }, color = white, fontSize = timeSize, maxLines = 1)
                if (!landscape) {
                    IconButton(onClick = onFullscreen, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Fullscreen, "Tela cheia", tint = white, modifier = Modifier.size(25.dp))
                    }
                }
            }
            val actions = listOf(
                PlayerActionSpec(Icons.Outlined.Speed, "Velocidade (${speedLabel(speed)})", "Vel. ${speedLabel(speed)}", speedLabel(speed)) { onPanel(PlayerPanel.Speed) },
                PlayerActionSpec(Icons.Outlined.Bedtime, "Timer", "Timer", null) { onPanel(PlayerPanel.Sleep) },
                PlayerActionSpec(Icons.Outlined.VideoLibrary, "Episódios", "Episódios", null) { onPanel(PlayerPanel.Episodes) },
                PlayerActionSpec(Icons.Outlined.Subtitles, "Idioma e legendas", "Idioma", null) { onPanel(PlayerPanel.Language) },
                PlayerActionSpec(Icons.Outlined.AspectRatio, "Ajustar tela", "Tela", null, enabled = hasMedia) { onZoom() },
                PlayerActionSpec(Icons.Outlined.Groups, "Assistir junto", "Juntos", null) { onTogether() },
                PlayerActionSpec(Icons.Filled.SkipNext, "Próximo episódio", "Próximo", null, enabled = onNext != null) { onNext?.invoke() },
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Cabe ícone + texto na mesma linha? Senão, texto pequeno embaixo do ícone (nunca quebra letra por letra).
                val inlineNeed = actions.sumOf { 46 + (it.label.length * 7.6 * s).toInt() }.dp
                when {
                    !landscape -> Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) { actions.forEach { PlayerAction(it, PlayerActionStyle.Icon, s) } }
                    maxWidth >= inlineNeed -> Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) { actions.forEach { PlayerAction(it, PlayerActionStyle.Inline, s) } }
                    else -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        actions.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PlayerAction(it, PlayerActionStyle.Stacked, s) } }
                    }
                }
            }
        }
      }
    }
}

private class PlayerActionSpec(val icon: androidx.compose.ui.graphics.vector.ImageVector, val label: String, val short: String,
                               val portraitLabel: String?, val enabled: Boolean = true, val onClick: () -> Unit)
private enum class PlayerActionStyle { Icon, Inline, Stacked }

/** Botão da barra de baixo: ícone + texto ao lado, texto embaixo (tela estreita) ou só ícone (retrato). */
@Composable
private fun PlayerAction(a: PlayerActionSpec, style: PlayerActionStyle, s: Float) {
    val tint = if (a.enabled) Color.White else Color(0xFF6A6A74)
    val base = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = a.enabled, onClick = a.onClick)
    when (style) {
        PlayerActionStyle.Inline -> Row(base.padding(horizontal = 9.dp, vertical = (8 * s).dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(a.icon, a.label, tint = tint, modifier = Modifier.size((22 * s).dp))
            Spacer(Modifier.width(7.dp))
            Text(a.label, color = tint, fontSize = (14 * s).sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        }
        PlayerActionStyle.Stacked -> Column(base.padding(horizontal = 4.dp, vertical = (5 * s).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(a.icon, a.label, tint = tint, modifier = Modifier.size((22 * s).dp))
            Spacer(Modifier.height(3.dp))
            Text(a.short, color = tint, fontSize = (11.5f * s).sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
                overflow = TextOverflow.Clip)
        }
        PlayerActionStyle.Icon -> Row(base.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(a.icon, a.label, tint = tint, modifier = Modifier.size(20.dp))
            a.portraitLabel?.let { Spacer(Modifier.width(4.dp)); Text(it, color = tint, fontSize = 12.sp, maxLines = 1) }
        }
    }
}

/** Não gostei / Gostei / Amei. Tocar de novo na mesma opção tira a avaliação. */
@Composable
private fun RatingButtons(rating: Int?, onRate: (Int) -> Unit, size: androidx.compose.ui.unit.Dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(
            Triple(-1, if (rating == -1) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown, "Não gostei"),
            Triple(1, if (rating == 1) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "Gostei"),
            Triple(2, if (rating == 2) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, "Amei")
        ).forEach { (value, icon, label) ->
            val on = rating == value
            Box(Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (on) PlayerBlue else Color(0x8C3A3A42)).clickable { onRate(value) },
                contentAlignment = Alignment.Center) {
                Icon(icon, label, tint = Color.White, modifier = Modifier.size(size * 0.48f))
            }
        }
    }
}

/** Linha abaixo do vídeo (retrato): avaliar e reportar. */
@Composable
private fun RatingRow(rating: Int?, onRate: (Int) -> Unit, onReport: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RatingButtons(rating, onRate, size = 38.dp)
        Spacer(Modifier.width(10.dp))
        Text(when (rating) { -1 -> "Não gostei"; 1 -> "Gostei"; 2 -> "Amei!"; else -> "Avalie o episódio" },
            color = Color(0xFFB9BBC6), fontSize = 13.sp, modifier = Modifier.weight(1f))
        Row(Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onReport).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Flag, null, tint = Color(0xFFB9BBC6), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Reportar", color = Color(0xFFB9BBC6), fontSize = 13.sp)
        }
    }
}

/** Barra vertical de volume (do celular): arraste para cima/baixo ou toque num ponto. */
@Composable
private fun VolumeBar(height: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(android.media.AudioManager::class.java) }
    val max = remember { audio?.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 1 }
    var value by remember { mutableFloatStateOf((audio?.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) ?: 0) / max.toFloat()) }
    // Botões de volume do celular também mexem na barra (aviso do sistema, sem ficar perguntando a cada meio segundo).
    DisposableEffect(Unit) {
        val rx = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) {
                value = (audio?.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) ?: 0) / max.toFloat()
            }
        }
        val filter = android.content.IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        runCatching { androidx.core.content.ContextCompat.registerReceiver(context, rx, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED) }
        onDispose { runCatching { context.unregisterReceiver(rx) } }
    }
    val latest by rememberUpdatedState(value)
    fun change(v: Float) {
        value = v
        runCatching { audio?.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, (v * max).roundToInt().coerceIn(0, max), 0) }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(if (value <= 0.001f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, "Volume",
            tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(8.dp))
        Box(Modifier.width(36.dp).height(height)
            .pointerInput(Unit) {
                detectVerticalDragGestures { c, drag -> c.consume(); change((latest - drag / size.height).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) { detectTapGestures { o -> change((1f - o.y / size.height).coerceIn(0f, 1f)) } },
            contentAlignment = Alignment.Center) {
            Box(Modifier.width(4.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color(0x55FFFFFF))) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(value.coerceIn(0f, 1f)).background(Color.White))
            }
        }
    }
}

/** Barra vertical de brilho: arraste para cima/baixo ou toque num ponto. */
@Composable
private fun BrightnessBar(value: Float, onChange: (Float) -> Unit, height: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.LightMode, "Brilho", tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(8.dp))
        Box(Modifier.width(36.dp).height(height)
            .pointerInput(Unit) {
                detectVerticalDragGestures { c, drag -> c.consume(); change((latest - drag / size.height).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) { detectTapGestures { o -> change((1f - o.y / size.height).coerceIn(0f, 1f)) } },
            contentAlignment = Alignment.Center) {
            Box(Modifier.width(4.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color(0x55FFFFFF))) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(value.coerceIn(0f, 1f)).background(Color.White))
            }
        }
    }
}

@Composable
private fun PanelSurface(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xF0121219))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
        .padding(14.dp), content = content)
}

@Composable
private fun PanelHeader(title: String, onClose: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (onClose != null) IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Close, "Fechar", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SleepPanel(landscape: Boolean, modifier: Modifier, onPick: (Int) -> Unit) {
    val left = ((PlayerSession.sleepAt - System.currentTimeMillis()) / 60_000L).toInt() + 1
    PanelSurface(modifier.padding(bottom = if (landscape) 24.dp else 6.dp).widthIn(max = 560.dp)) {
        PanelHeader(when {
            PlayerSession.sleepEnd -> "Timer • no fim do episódio"
            PlayerSession.sleepAt > 0 -> "Timer • pausa em $left min"
            else -> "Timer para desligar"
        }, null)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "Desligado", 15 to "15 min", 30 to "30 min", 60 to "1 hora", -1 to "Fim do episódio").forEach { (m, label) ->
                val on = when (m) { 0 -> PlayerSession.sleepAt == 0L && !PlayerSession.sleepEnd; -1 -> PlayerSession.sleepEnd; else -> false }
                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) PlayerBlue else Color(0x22FFFFFF))
                    .clickable { onPick(m) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
private fun SpeedPanel(current: Float, landscape: Boolean, modifier: Modifier, onPick: (Float) -> Unit) {
    PanelSurface(modifier.padding(bottom = if (landscape) 24.dp else 6.dp).widthIn(max = 560.dp)) {
        PanelHeader("Velocidade", null)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(if (landscape) 10.dp else 4.dp)) {
            SPEEDS.forEach { v ->
                val on = v == current
                Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onPick(v) }
                    .padding(horizontal = if (landscape) 12.dp else 6.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(12.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (on) PlayerBlue else Color(0x55FFFFFF)))
                    Spacer(Modifier.height(6.dp))
                    Text(if (v == 1f) "1x (Normal)" else speedLabel(v), color = if (on) Color.White else Color(0xFFB9BBC6),
                        fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
private fun EpisodesPanel(episodes: List<CatalogEpisode>, current: CatalogEpisode, ref: CatalogRef, landscape: Boolean,
                          modifier: Modifier, onClose: () -> Unit, onPick: (CatalogEpisode) -> Unit) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = episodes.indexOfFirst { it.number == current.number }.coerceAtLeast(0))
    PanelSurface(modifier.fillMaxHeight().then(if (landscape) Modifier.width(360.dp).padding(vertical = 12.dp, horizontal = 12.dp)
        else Modifier.fillMaxWidth().padding(4.dp))) {
        PanelHeader("Episódios • Temporada ${current.season}", onClose)
        Spacer(Modifier.height(6.dp))
        LazyColumn(state = state, modifier = Modifier.fillMaxWidth().weight(1f)) {
            items(episodes, key = { it.number }) { ep ->
                val on = ep.number == current.number
                val seen = AppState.isWatched(ref, ep.number, ep.season)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (on) Color(0x402F6BFF) else Color.Transparent)
                    .clickable { onPick(ep) }.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("%02d".format(ep.number), color = if (on) PlayerBlue else Color(0xFF9A9CA8), fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Episódio %02d".format(ep.number), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        if (ep.title.isNotBlank()) Text(ep.title, color = Color(0xFF9A9CA8), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (on) Icon(Icons.Filled.PlayArrow, "Tocando", tint = PlayerBlue, modifier = Modifier.size(20.dp))
                    else if (seen) Icon(Icons.Filled.Check, "Assistido", tint = Color(0xFF6FCF7F), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun LanguagePanel(languages: List<String>, current: String, modifier: Modifier, onClose: () -> Unit, onPick: (String) -> Unit) {
    PanelSurface(modifier.widthIn(min = 260.dp, max = 380.dp)) {
        PanelHeader("Idioma e legendas", onClose)
        Spacer(Modifier.height(6.dp))
        Text("ÁUDIO", color = Color(0xFF9A9CA8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        languages.forEach { lang ->
            val on = lang.equals(current, true)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(lang) }.padding(vertical = 10.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp).border(2.dp, if (on) PlayerBlue else Color(0x88FFFFFF), androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center) {
                    if (on) Box(Modifier.size(9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(PlayerBlue))
                }
                Spacer(Modifier.width(12.dp))
                Text(lang, color = Color.White, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Legendas: o modo Legendado já traz a legenda em português no vídeo.", color = Color(0xFF9A9CA8), fontSize = 12.sp)
    }
}

private val REPORT_REASONS = listOf(
    "nao_carrega" to "O vídeo não carrega",
    "travando" to "Fica travando",
    "audio_legenda" to "Áudio ou legenda com problema",
    "episodio_errado" to "Episódio errado",
    "qualidade" to "Qualidade ruim",
    "outro" to "Outro problema"
)

/** Reportar problema do episódio (vai para o painel, aba Reportes). */
@Composable
private fun ReportDialog(label: String, onDismiss: () -> Unit, onSend: (reason: String, details: String) -> Unit,
                         initialReason: String? = null, initialDetails: String = "") {
    var reason by remember { mutableStateOf(initialReason) }
    var details by remember { mutableStateOf(initialDetails.take(500)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A22),
        title = { Column {
            Text("Reportar problema", color = Color.White, fontWeight = FontWeight.Bold)
            Text(label, color = Color(0xFF9A9CA8), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } },
        text = {
            // Rolável: em paisagem a janela é baixa.
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                REPORT_REASONS.forEach { (code, text) ->
                    val on = reason == code
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { reason = code }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = on, onClick = { reason = code },
                            colors = RadioButtonDefaults.colors(selectedColor = PlayerBlue, unselectedColor = Color(0x88FFFFFF)))
                        Text(text, color = Color.White, fontSize = 14.sp)
                    }
                }
                OutlinedTextField(value = details, onValueChange = { details = it.take(500) },
                    placeholder = { Text("Detalhes (opcional)") }, maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = PlayerBlue, cursorColor = Color.White),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = reason != null, onClick = { reason?.let { onSend(it, details) } }) {
                Text("Enviar", color = if (reason != null) Color(0xFF8FB0FF) else Color(0xFF5A5A66), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = Color(0xFFB9BBC6)) } }
    )
}


/** Botão de download do episódio (idioma escolhido) com progresso, e apagar quando já baixado. */
@Composable
private fun DownloadRow(ref: CatalogRef, ep: CatalogEpisode, language: String) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val item = com.betteranime.app.data.Downloads.find(ref.path, ep.season, ep.number, language)
    var preparing by remember(ref.path, ep.season, ep.number, language) { mutableStateOf(false) }
    val label = when {
        item?.done == true -> "Baixado ✓  ·  toque para apagar"
        item?.failed == true -> "Falhou ao baixar  ·  tentar de novo"
        item != null -> "Baixando… ${item.percent.toInt()}%"
        preparing -> "Preparando download…"
        else -> "BAIXAR EPISÓDIO"
    }
    Box(
        Modifier.padding(horizontal = 9.5.dp).fillMaxWidth().height(30.dp)
            .border(1.dp, Color(0xFF3B4A8A), RoundedCornerShape(3.dp))
            .clickable(enabled = !preparing) {
                when {
                    item?.done == true -> { com.betteranime.app.data.Downloads.remove(context, item.id); android.widget.Toast.makeText(context, "Download apagado", android.widget.Toast.LENGTH_SHORT).show() }
                    item != null && !item.failed -> com.betteranime.app.data.Downloads.remove(context, item.id)
                    else -> {
                        preparing = true
                        scope.launch {
                            val media = CatalogPlayback.inspect(context.applicationContext, ref, ep.number, ep.season, ep.episodeId)
                                .sources.firstOrNull { it.language.equals(language, true) }
                            preparing = false
                            if (media == null) android.widget.Toast.makeText(context, "Este episódio não está disponível para download agora.", android.widget.Toast.LENGTH_LONG).show()
                            else com.betteranime.app.data.Downloads.start(context.applicationContext, ref, ep, media)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        item?.takeIf { it.active }?.let { d ->
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth((d.percent / 100f).coerceIn(0f, 1f)).background(Color(0x553B4A8A)))
        }
        Text(label, color = Color(0xFFC7CCE8), fontSize = 14.sp, fontWeight = FontWeight.Light)
    }
}


/** Barra de progresso própria (fina, azul, bolinha redonda): toque ou arraste para escolher o ponto. */
@Composable
private fun SeekBar(
    fraction: Float, enabled: Boolean, color: Color, thumbSize: androidx.compose.ui.unit.Dp,
    onSeek: (Float) -> Unit, onSeekFinished: () -> Unit, modifier: Modifier = Modifier,
) {
    val latestSeek by androidx.compose.runtime.rememberUpdatedState(onSeek)
    val latestFinish by androidx.compose.runtime.rememberUpdatedState(onSeekFinished)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { o -> latestSeek((o.x / size.width).coerceIn(0f, 1f)); latestFinish() }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { o -> latestSeek((o.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { latestFinish() },
                    onDragCancel = { latestFinish() },
                    onHorizontalDrag = { change, _ -> change.consume(); latestSeek((change.position.x / size.width).coerceIn(0f, 1f)) }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val f = fraction.coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x66FFFFFF))) {
            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(color))
        }
        Box(Modifier.offset(x = (maxWidth - thumbSize) * f).size(thumbSize)
            .clip(androidx.compose.foundation.shape.CircleShape).background(color))
    }
}
