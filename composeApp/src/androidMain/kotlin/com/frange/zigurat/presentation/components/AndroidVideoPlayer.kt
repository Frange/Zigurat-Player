package com.frange.zigurat.presentation.components

import com.frange.zigurat.presentation.main.t

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

/** ExoPlayer-based player for phones and tablets, with the same overlay controls as the desktop one. */
@OptIn(UnstableApi::class)
@Composable
fun AndroidVideoPlayer(
    url: String,
    onToggleFullScreen: () -> Unit,
    onFirstFrame: () -> Unit,
    onProblem: () -> Unit,
    startMuted: Boolean,
    showFullscreen: Boolean = true,
    onHealth: (PlayerHealth) -> Unit = {},
    bufferSeconds: Int = 3,
    onStop: (() -> Unit)? = null,
    modifier: Modifier
) {
    val problem by rememberUpdatedState(onProblem)
    val context = LocalContext.current
    val firstFrame by rememberUpdatedState(onFirstFrame)
    var playing by remember { mutableStateOf(true) }
    var muted by remember { mutableStateOf(startMuted) }
    var volume by remember { mutableFloatStateOf(100f) }
    var error by remember { mutableStateOf<String?>(null) }
    var controlsUntil by remember { mutableLongStateOf(System.currentTimeMillis() + 3000) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val healthCallback by rememberUpdatedState(onHealth)
    var stalls by remember(url) { mutableIntStateOf(0) }
    var stalled by remember(url) { mutableStateOf(false) }
    var rendered by remember(url) { mutableStateOf(false) }

    val exo = remember(url) {
        val target = bufferSeconds.coerceIn(1, 60) * 1000
        // A bigger buffer means: wait for more data before (re)starting, and hold more data ahead
        val load = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs((target * 2).coerceAtLeast(15_000), (target * 4).coerceAtLeast(30_000), (target / 2).coerceAtLeast(1_500), target.coerceAtLeast(3_000))
            .build()
        // Web streams: some servers turn away the default player identity or hop between http and https
        val http = androidx.media3.datasource.DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        val sources = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(context)
            .setDataSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(context, http))
        // If the device's main decoder refuses a stream, try the other decoders before giving up
        val renderers = androidx.media3.exoplayer.DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderers).setMediaSourceFactory(sources).setLoadControl(load).build()
    }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { rendered = true; firstFrame() }
            override fun onPlayerError(e: PlaybackException) {
                error = t("player_error", e.errorCodeName)
                com.frange.zigurat.presentation.main.PlaybackFlags.lastError =
                    "${e.errorCodeName}: ${(e.cause?.message ?: e.message ?: "").take(160)}"
                problem()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) problem()
                if (rendered && exo.playWhenReady) {
                    if (state == Player.STATE_BUFFERING && !stalled) { stalled = true; stalls++ }
                    else if (state == Player.STATE_READY && stalled) stalled = false
                }
            }
        }
        exo.addListener(listener)
        val item = MediaItem.Builder().setUri(url).apply {
            // Playlists whose address does not end in .m3u8 (the mark sits in the query) would be taken for plain files
            val path = android.net.Uri.parse(url).path.orEmpty().lowercase()
            if (!path.endsWith(".m3u8") && url.lowercase().contains("m3u8")) setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
            // Play a little behind the live edge so there is always data in front of the playhead
            if (bufferSeconds > 3) setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(bufferSeconds * 1000L).build())
        }.build()
        exo.setMediaItem(item)
        exo.volume = if (startMuted) 0f else 1f
        exo.playWhenReady = true
        exo.prepare()
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            val ahead = if (rendered) (exo.bufferedPosition - exo.currentPosition).coerceAtLeast(0) else -1L
            healthCallback(PlayerHealth(ahead, stalls, stalled))
            delay(500)
        }
    }
    val controlsVisible = !playing || now < controlsUntil

    Box(
        modifier.background(Color.Black).pointerInput(Unit) {
            detectTapGestures(
                onTap = { controlsUntil = System.currentTimeMillis() + 3500 },
                onDoubleTap = { onToggleFullScreen() }
            )
        }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exo
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        error?.let {
            Text(it, color = Color(0xFFFF6B7A), fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
        }

        if (controlsVisible) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Round({
                    playing = !playing
                    exo.playWhenReady = playing
                    controlsUntil = System.currentTimeMillis() + 3500
                }) { if (playing) AppIcons.Pause(Color.White, 18.dp) else AppIcons.Play(Color.White, 18.dp) }

                if (onStop != null) Round({ onStop() }) { AppIcons.Stop(Color.White, 18.dp) }

                Round({
                    muted = !muted
                    exo.volume = if (muted) 0f else volume / 100f
                }) { AppIcons.Volume(Color.White, muted || volume == 0f, 18.dp) }

                Slider(
                    value = if (muted) 0f else volume,
                    onValueChange = {
                        volume = it
                        muted = false
                        exo.volume = it / 100f
                        controlsUntil = System.currentTimeMillis() + 3500
                    },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f).widthIn(max = 220.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White, activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    )
                )
                Spacer(Modifier.weight(0.001f))
                if (showFullscreen) Round(onToggleFullScreen) { AppIcons.Fullscreen(Color.White, 18.dp) }
            }
        }
    }
}

@Composable
private fun Round(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.75f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}
