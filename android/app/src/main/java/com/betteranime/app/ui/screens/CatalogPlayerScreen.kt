package com.betteranime.app.ui.screens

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
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    val previous = episodes.lastOrNull { it.number < selectedNumber }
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

    fun toggleFullscreen() {
        activity?.requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
    BackHandler(enabled = landscape) { toggleFullscreen() }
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
            activity?.window?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = previousOrientation
        }
    }

    val video: @Composable (Modifier) -> Unit = { modifier ->
        key(ref.path, current.season, current.number, selectedLanguage) {
            EpisodeVideo(
                ref = playbackRef, episode = current, language = selectedLanguage,
                landscape = landscape, modifier = modifier,
                onBack = { if (landscape) toggleFullscreen() else onBack() },
                onPrev = previous?.let { ep -> { pendingEpisode = ep } },
                onNext = next?.let { ep -> { pendingEpisode = ep } },
                onFullscreen = { toggleFullscreen() },
                onNearEnd = next?.let { ep -> {
                    prefetchScope.launch {
                        runCatching { CatalogPlayback.inspect(context.applicationContext, ref, ep.number, ep.season, ep.episodeId) }
                    }
                } }
            )
        }
    }

    // Uma única instância do player permanece na composição ao girar o dispositivo.
    Column(Modifier.fillMaxSize().clipToBounds().background(if (landscape) Color.Black else BAColors.Background)) {
        video(if (landscape) Modifier.fillMaxSize() else Modifier.statusBarsPadding().fillMaxWidth().aspectRatio(16f / 9f))
        if (!landscape) {
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF55555C)))
            Spacer(Modifier.height(20.dp))
            DownloadRow(playbackRef, current, selectedLanguage)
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
                    onDelete = { c -> commentScope.launch { comments.delete(c) } })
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
                val switchTo = { selectedNumber = target.number; selectedLanguage = selected }
                // A cada N episódios assistidos, o anúncio aparece antes do próximo começar.
                if (com.betteranime.app.data.Ads.dueBeforeEpisode()) {
                    adScope.launch { com.betteranime.app.data.Ads.showBeforeEpisode(activity) { switchTo() } }
                } else switchTo()
            },
            languages = observed,
            authorizedLanguages = authorized,
            availabilityKnown = availability.verified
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
    modifier: Modifier, onBack: () -> Unit, onPrev: (() -> Unit)?, onNext: (() -> Unit)?,
    onFullscreen: () -> Unit, onNearEnd: (() -> Unit)? = null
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
        PlaybackIssue.API_UNAVAILABLE -> "A API não confirmou a mídia deste episódio."
        PlaybackIssue.NO_ONLINE_STREAM -> "Sem mídia online neste momento."
        PlaybackIssue.SOURCE_NOT_ALLOWED -> "Fonte de mídia não autorizada."
        PlaybackIssue.NOT_CONFIGURED -> "Fonte de mídia não configurada."
        null -> if (availability?.sources?.isNotEmpty() == true && asset == null) "Idioma selecionado indisponível." else "Mídia indisponível"
    }
    // Abertura marcada no painel para este anime (usada quando a API não informa).
    val manualIntro by produceState<LongRange?>(null, ref.path) { value = com.betteranime.app.data.Cloud.manualIntro(ref.path) }
    val player = remember(asset) { asset?.let { com.betteranime.app.data.PlayerFactory.create(context.applicationContext) } }
    val latestRef by rememberUpdatedState(ref)
    val latestEpisode by rememberUpdatedState(episode)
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
                    if (playbackState == Player.STATE_READY) { error = null; autoRecoveries = 0 }
                    if (playbackState == Player.STATE_ENDED) {
                        save()
                        if (!AppState.isWatched(latestRef, latestEpisode.number, latestEpisode.season))
                            AppState.toggleWatched(latestRef, latestEpisode.number, latestEpisode.season)
                        controls = true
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
                            401, 403 -> "Servidor de mídia não autorizou a reprodução."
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
            val resume = AppState.history.firstOrNull {
                it.ref.path == ref.path && it.episode.number == episode.number && it.episode.season == episode.season && it.language.equals(language, true)
                    && it.positionMs < it.durationMs
            }?.positionMs ?: 0L
            player.setMediaItem(MediaItem.Builder().setUri(asset.uri)
                .setMimeType(if (asset.hls) MimeTypes.APPLICATION_M3U8 else MimeTypes.VIDEO_MP4).build(), resume)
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
                delay(if (controls || seeking || watchIntro) 250 else 1_000)
            }
        }
    }
    LaunchedEffect(player, buffering, error) {
        if (player != null && buffering && error == null) {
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
    LaunchedEffect(controls, playing, touch, seeking, qualityMenuOpen) {
        if (controls && playing && !seeking && !qualityMenuOpen) { delay(3500); controls = false }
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

    Box(modifier.clipToBounds().background(Color.Black)) {
        if (player != null) {
            AndroidView(factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.ba_player_view, null, false) as PlayerView).apply {
                    useController = false
                    this.player = player
                }
            }, modifier = Modifier.matchParentSize().graphicsLayer {
                scaleX = if (zoomed) 1.2f else 1f
                scaleY = if (zoomed) 1.2f else 1f
            }, onReset = null, onRelease = { it.player = null; it.keepScreenOn = false },
                // Tela ligada enquanto o vídeo toca (antes o celular podia apagar no meio do episódio).
                update = { it.player = player; it.keepScreenOn = playing || buffering })
        }
        Box(Modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null
        ) { controls = !controls; touch++ })
        if (controls) {
            PlayerControls(
                modifier = if (landscape) Modifier.fillMaxSize().displayCutoutPadding() else Modifier.fillMaxSize(),
                title = (if (episode.season > 1) "T${episode.season} " else "") + "Episódio %02d - %s".format(episode.number, ref.title),
                landscape = landscape, playing = playing, position = if (seeking) seekPosition else position,
                duration = duration, hasMedia = player != null && error == null,
                qualities = qualityOptions.map { it.height }, selectedQuality = selectedQuality,
                actualHeight = actualHeight, qualityMenuOpen = qualityMenuOpen,
                onQualityMenu = { open -> qualityMenuOpen = open; touch++ },
                onQualitySelected = ::changeQuality,
                onBack = onBack, onPrev = onPrev, onNext = onNext,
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
                onSkipIntro = skipIntro
            )
        }
        // Botão "Pular abertura": aparece sozinho durante a abertura (mesmo com os controles escondidos).
        androidx.compose.animation.AnimatedVisibility(
            visible = inIntro && !seeking && error == null,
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
                Text("Pular abertura", color = Color(0xFF111118), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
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
                    Text(if (loading) "Carregando mídia…" else "Carregando vídeo…", color = Color.White, fontSize = 12.sp)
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
                    TextButton(onClick = ::retry, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                        Text("Tentar novamente", color = Color(0xFF9AAAF0), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerControls(
    modifier: Modifier, title: String, landscape: Boolean, playing: Boolean, position: Long,
    duration: Long, hasMedia: Boolean,
    qualities: List<Int>, selectedQuality: Int?, actualHeight: Int, qualityMenuOpen: Boolean,
    onQualityMenu: (Boolean) -> Unit, onQualitySelected: (Int?) -> Unit,
    onBack: () -> Unit,
    onPrev: (() -> Unit)?, onNext: (() -> Unit)?, onReplay: () -> Unit, onForward: () -> Unit,
    onTogglePlay: () -> Unit, onSeekChange: (Long) -> Unit, onSeekFinished: () -> Unit,
    onZoom: () -> Unit, onFullscreen: () -> Unit,
    onSkipIntro: (() -> Unit)? = null
) {
    val k = if (landscape) 1.5f else 1f
    val white = Color.White
    val inactive = Color(0xFF55555F)
    val mediaColor = if (hasMedia) white else inactive
    Box(modifier.background(Color(0x73000000))) {
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = white, modifier = Modifier.size(26.dp))
            }
            Text(title, color = white, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Box {
                IconButton(
                    enabled = hasMedia && qualities.isNotEmpty(),
                    onClick = { onQualityMenu(true) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Filled.Settings, "Qualidade do vídeo",
                        tint = if (hasMedia && qualities.isNotEmpty()) white else inactive,
                        modifier = Modifier.size(23.dp)
                    )
                }
                DropdownMenu(expanded = qualityMenuOpen, onDismissRequest = { onQualityMenu(false) }) {
                    Text("Qualidade", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = BAColors.TextSecondary, fontWeight = FontWeight.Bold)
                    DropdownMenuItem(
                        text = { Text(if (selectedQuality == null && actualHeight > 0) "Auto (${actualHeight}p)" else "Auto") },
                        trailingIcon = { if (selectedQuality == null) Icon(Icons.Filled.Check, "Selecionado") },
                        onClick = { onQualitySelected(null) }
                    )
                    qualities.forEach { height ->
                        DropdownMenuItem(
                            text = { Text("${height}p") },
                            trailingIcon = { if (selectedQuality == height) Icon(Icons.Filled.Check, "Selecionado") },
                            onClick = { onQualitySelected(height) }
                        )
                    }
                }
            }
            // Transmissão ainda sem integração (ícone inativo). ">> INTRO" ativa quando o episódio tem marcador de abertura.
            Icon(Icons.Filled.Cast, "Transmitir (indisponível)", tint = inactive, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            val introColor = if (onSkipIntro != null) white else inactive
            Box(Modifier.border(BorderStroke(1.dp, introColor))
                .then(if (onSkipIntro != null) Modifier.clickable(onClick = onSkipIntro) else Modifier)
                .padding(horizontal = 7.dp, vertical = 6.dp)) {
                Text(">> INTRO", color = introColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (onPrev != null) {
            IconButton(onClick = onPrev, modifier = Modifier.align(Alignment.CenterStart)
                .padding(start = if (landscape) 30.dp else 4.dp).size(50.dp)) {
                Icon(Icons.Filled.SkipPrevious, "Anterior", tint = white, modifier = Modifier.size((32 * k).dp))
            }
        }
        if (onNext != null) {
            IconButton(onClick = onNext, modifier = Modifier.align(Alignment.CenterEnd)
                .padding(end = if (landscape) 30.dp else 4.dp).size(50.dp)) {
                Icon(Icons.Filled.SkipNext, "Próximo", tint = white, modifier = Modifier.size((32 * k).dp))
            }
        }
        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((if (landscape) 40 else 16).dp)) {
            IconButton(onClick = onReplay, enabled = hasMedia && duration > 0, modifier = Modifier.size((45 * k).dp)) {
                Icon(Icons.Filled.Replay10, "-10s", tint = mediaColor, modifier = Modifier.size((30 * k).dp))
            }
            IconButton(onClick = onTogglePlay, enabled = hasMedia, modifier = Modifier.size((58 * k).dp)) {
                Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (playing) "Pausar" else "Reproduzir", tint = mediaColor, modifier = Modifier.size((58 * k).dp))
            }
            IconButton(onClick = onForward, enabled = hasMedia && duration > 0, modifier = Modifier.size((45 * k).dp)) {
                Icon(Icons.Filled.Forward10, "+10s", tint = mediaColor, modifier = Modifier.size((30 * k).dp))
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 9.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (duration > 0) fmtShort(position) else "--:--", color = white, fontSize = 13.sp)
            Slider(value = position.coerceIn(0L, duration.coerceAtLeast(1)).toFloat(),
                onValueChange = { onSeekChange(it.toLong()) }, onValueChangeFinished = onSeekFinished,
                enabled = hasMedia && duration > 0, valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                colors = SliderDefaults.colors(thumbColor = Color(0xFF1E3AA8),
                    activeTrackColor = Color(0xFF1E3AA8), inactiveTrackColor = Color.White),
                modifier = Modifier.weight(1f).padding(horizontal = 7.dp))
            Text(if (duration > 0) fmtShort(duration) else "--:--", color = white, fontSize = 13.sp)
            IconButton(onClick = onZoom, enabled = hasMedia, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Filled.CloseFullscreen, "Ajustar", tint = mediaColor, modifier = Modifier.size(23.dp))
            }
            IconButton(onClick = onFullscreen, modifier = Modifier.size(30.dp)) {
                Icon(if (landscape) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    "Tela cheia", tint = white, modifier = Modifier.size(25.dp))
            }
        }
    }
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
