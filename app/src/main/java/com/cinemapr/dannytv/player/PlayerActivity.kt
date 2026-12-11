package com.cinemapr.dannytv.player

import android.os.Bundle
import androidx.annotation.OptIn
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.cinemapr.dannytv.DannyApp
import com.cinemapr.dannytv.core.Const
import com.cinemapr.dannytv.core.Dates
import com.cinemapr.dannytv.ui.components.NeonButton
import com.cinemapr.dannytv.ui.theme.Cyan
import com.cinemapr.dannytv.ui.theme.DannyTheme
import com.cinemapr.dannytv.ui.theme.Orange
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var isLive = false
    private var retried = false

    private var title by mutableStateOf("")
    private var error by mutableStateOf<String?>(null)
    private var buffering by mutableStateOf(true)
    private var controlsVisible by mutableStateOf(true)
    private var resizeMode by mutableStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    private var notice by mutableStateOf<String?>(null)
    private var nextPrompt by mutableStateOf<NextPrompt?>(null)
    private var endsText by mutableStateOf<String?>(null)

    // Cambio automático de enlace
    private var skips = 0
    private var skipping = false
    // Siguiente episodio
    private var autoCount = 0
    private var nextJob: kotlinx.coroutines.Job? = null

    private data class NextPrompt(val stillWatching: Boolean, val seconds: Int)

    private val modes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "Ajustar",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "Estirar",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Zoom",
        AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH to "Ancho"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val url = intent.getStringExtra(Const.EXTRA_URL)
        if (url.isNullOrBlank()) { finish(); return }
        title = intent.getStringExtra(Const.EXTRA_TITLE).orEmpty()
        isLive = intent.getBooleanExtra(Const.EXTRA_LIVE, false)

        val prefs = DannyApp.prefs
        resizeMode = when (prefs.aspect) {
            "fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            "zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }

        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(prefs.userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)

        val (minB, maxB) = when (prefs.buffer) {
            "low" -> 5_000 to 20_000
            "high" -> 30_000 to 120_000
            else -> 15_000 to 50_000
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minB, maxB, 2_500, 5_000)
            .build()
        val renderers = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)
            // FFmpeg de respaldo: si el equipo no decodifica AC3/E-AC3/DTS/TrueHD, lo hace FFmpeg (sonido en todo aparato)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        val p = ExoPlayer.Builder(this, renderers)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http)))
            .build()
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage("es")
            .setPreferredTextLanguage("es")
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) { error = null; notice = null }
                if (state == Player.STATE_ENDED) onEnded()
            }

            override fun onPlayerError(e: PlaybackException) {
                if (isLive && !retried) {
                    retried = true
                    p.prepare()
                    p.play()
                    return
                }
                if (!isLive && trySkip(p.currentPosition)) return
                error = "No se pudo reproducir (${e.errorCodeName})"
            }
        })
        player = p

        val current = PlayerQueue.current
        val startAt = if (!isLive && prefs.resume && current != null) DannyApp.repo.positionOf(current.key) else 0L
        load(url, startAt)

        setContent { DannyTheme { PlayerScreen(p) } }
    }

    private fun load(url: String, startAt: Long = 0L) {
        val p = player ?: return
        val mi = MediaItem.Builder().setUri(url)
        if (url.contains(".m3u8", ignoreCase = true)) mi.setMimeType(MimeTypes.APPLICATION_M3U8)
        if (url.contains(".mpd", ignoreCase = true)) mi.setMimeType(MimeTypes.APPLICATION_MPD)
        error = null
        retried = false
        p.setMediaItem(mi.build(), if (startAt > 5_000) startAt else 0L)
        p.prepare()
        p.playWhenReady = true
    }

    /** Si el enlace falla en los primeros 3 minutos, prueba solo el siguiente (hasta 3 veces). */
    private fun trySkip(positionMs: Long): Boolean {
        if (!DannyApp.prefs.autoSkip || skipping) return false
        if (skips >= 3 || positionMs > 180_000 || PlayerQueue.fallbacks.isEmpty()) return false
        skipping = true
        skips++
        val resumeAt = positionMs
        lifecycleScope.launch {
            while (PlayerQueue.fallbacks.isNotEmpty()) {
                val opt = PlayerQueue.fallbacks.first()
                PlayerQueue.fallbacks = PlayerQueue.fallbacks.drop(1)
                notice = "Ese enlace falló. Probando otro ($skips/3)…"
                buffering = true
                val url = runCatching { DannyApp.repo.resolveStream(opt) { notice = it } }.getOrNull()
                if (url != null) {
                    load(url, resumeAt)
                    skipping = false
                    return@launch
                }
            }
            skipping = false
            notice = null
            error = "Ningún enlace de reserva funcionó"
        }
        return true
    }

    private fun hasNext(): Boolean {
        val cur = PlayerQueue.current ?: return false
        if (cur.kind == com.cinemapr.dannytv.data.Kind.LIVE) return false
        return PlayerQueue.episode != null ||
            (cur.group.startsWith("Temporada") && PlayerQueue.items.size > 1 && PlayerQueue.index < PlayerQueue.items.lastIndex)
    }

    private fun onEnded() {
        saveProgress()
        if (!DannyApp.prefs.autoNext || !hasNext()) return
        nextJob?.cancel()
        if (autoCount >= AutoNext.threshold()) {
            nextPrompt = NextPrompt(stillWatching = true, seconds = 0)
            return
        }
        nextJob = lifecycleScope.launch {
            for (sec in 10 downTo 1) {
                nextPrompt = NextPrompt(stillWatching = false, seconds = sec)
                kotlinx.coroutines.delay(1000)
            }
            nextPrompt = null
            autoCount++
            playNext()
        }
    }

    private fun cancelNext() {
        nextJob?.cancel()
        nextPrompt = null
    }

    private fun playNext() {
        nextJob?.cancel()
        nextPrompt = null
        skips = 0
        val ep = PlayerQueue.episode
        if (ep != null) {
            buffering = true
            lifecycleScope.launch {
                val r = AutoNext.find(ep) { notice = it }
                notice = null
                if (r == null) { error = "No encontré el siguiente episodio"; return@launch }
                PlayerQueue.episode = r.ctx
                PlayerQueue.fallbacks = r.fallbacks
                PlayerQueue.current = r.item
                PlayerQueue.items = listOf(r.item)
                PlayerQueue.index = 0
                title = r.item.title
                load(r.url)
            }
            return
        }
        val list = PlayerQueue.items
        val idx = PlayerQueue.index + 1
        if (idx > list.lastIndex) return
        val item = list[idx]
        PlayerQueue.index = idx
        PlayerQueue.current = item
        PlayerQueue.fallbacks = emptyList()
        title = item.title
        buffering = true
        lifecycleScope.launch {
            runCatching { DannyApp.repo.resolve(item) }
                .onSuccess { load(it, if (DannyApp.prefs.resume) DannyApp.repo.positionOf(item.key) else 0L) }
                .onFailure { error = it.message ?: "Error" }
        }
    }

    private fun zap(delta: Int) {
        val list = PlayerQueue.items
        if (list.size < 2) return
        saveProgress()
        val idx = (PlayerQueue.index + delta).mod(list.size)
        val item = list[idx]
        PlayerQueue.index = idx
        PlayerQueue.current = item
        title = item.title
        buffering = true
        lifecycleScope.launch {
            runCatching { DannyApp.repo.resolve(item) }
                .onSuccess { load(it) }
                .onFailure { error = it.message ?: "Error" }
        }
    }

    private fun cycleAspect() {
        val i = modes.indexOfFirst { it.first == resizeMode }
        resizeMode = modes[(i + 1) % modes.size].first
    }

    private fun saveProgress() {
        val p = player ?: return
        val item = PlayerQueue.current ?: return
        if (isLive) return
        val dur = if (p.duration == C.TIME_UNSET) 0L else p.duration
        if (p.currentPosition > 10_000) DannyApp.repo.savePosition(item, p.currentPosition, dur)
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        autoCount = 0
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) autoCount = 0
        if (event.action == KeyEvent.ACTION_DOWN && isLive && DannyApp.prefs.pluginZapping) {
            val hidden = !controlsVisible
            when (event.keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP -> { zap(1); return true }
                KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(-1); return true }
                KeyEvent.KEYCODE_DPAD_UP -> if (hidden) { zap(-1); return true }
                KeyEvent.KEYCODE_DPAD_DOWN -> if (hidden) { zap(1); return true }
            }
        }
        // Control remoto de Google TV: si el foco no está en el video, se lo pasamos igual
        val pv = playerView
        if (pv != null && !pv.hasFocus() && event.keyCode != KeyEvent.KEYCODE_BACK && !controlsVisible) {
            if (pv.dispatchKeyEvent(event)) return true
        }
        return super.dispatchKeyEvent(event)
    }

    @Composable
    private fun PlayerScreen(p: ExoPlayer) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = p
                        useController = true
                        controllerAutoShow = true
                        setShowSubtitleButton(true)
                        setShowNextButton(false)
                        setShowPreviousButton(false)
                        keepScreenOn = true
                        setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
                            controlsVisible = v == View.VISIBLE
                        })
                        playerView = this
                        isFocusable = true
                        post { requestFocus() }
                    }
                },
                update = { it.resizeMode = resizeMode },
                modifier = Modifier.fillMaxSize()
            )

            if (buffering && error == null) {
                CircularProgressIndicator(color = Orange, modifier = Modifier.align(Alignment.Center))
            }

            androidx.compose.runtime.LaunchedEffect(Unit) {
                while (true) {
                    endsText = if (isLive) {
                        PlayerQueue.current?.let { ch ->
                            val (cur, nxt) = DannyApp.repo.epg?.nowNext(ch) ?: (null to null)
                            val f = java.text.SimpleDateFormat("h:mm a", java.util.Locale.US)
                            listOfNotNull(
                                cur?.let { "Ahora: ${it.title} (hasta ${f.format(java.util.Date(it.end))})" },
                                nxt?.let { "Después: ${it.title}" }
                            ).joinToString("  ·  ").ifBlank { null }
                        }
                    } else {
                        val d = p.duration
                        if (d == C.TIME_UNSET || d <= 0) null else Dates.remaining(p.currentPosition, d)
                    }
                    kotlinx.coroutines.delay(1000)
                }
            }

            notice?.let { n ->
                Text(
                    n, color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 90.dp)
                        .background(Color(0xE6101018), RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            nextPrompt?.let { np ->
                Column(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(28.dp)
                        .background(Color(0xF0101018), RoundedCornerShape(16.dp))
                        .padding(18.dp)
                ) {
                    if (np.stillWatching) {
                        Text("¿Sigues viendo?", color = Orange, fontWeight = FontWeight.Black, fontSize = 20.sp)
                        Text("Pausamos para no seguir solo mientras duermes.", color = Color.White, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        Row {
                            NeonButton("Seguir viendo") { autoCount = 0; playNext() }
                            Spacer(Modifier.width(10.dp))
                            NeonButton("Salir", secondary = true) { finish() }
                        }
                    } else {
                        Text("Siguiente episodio en ${np.seconds} s", color = Cyan, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Spacer(Modifier.height(12.dp))
                        Row {
                            NeonButton("Ver ahora") { autoCount = 0; playNext() }
                            Spacer(Modifier.width(10.dp))
                            NeonButton("Cancelar", secondary = true) { cancelNext() }
                        }
                    }
                }
            }

            AnimatedVisibility(controlsVisible, enter = fadeIn(), exit = fadeOut()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { finish() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás", tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        endsText?.let { Text(it, color = Cyan, fontSize = 13.sp) }
                    }
                    if (isLive && PlayerQueue.items.size > 1) {
                        IconButton(onClick = { zap(-1) }) { Icon(Icons.Rounded.SkipPrevious, "Canal anterior", tint = Cyan) }
                        IconButton(onClick = { zap(1) }) { Icon(Icons.Rounded.SkipNext, "Canal siguiente", tint = Cyan) }
                    }
                    IconButton(onClick = { cycleAspect() }) {
                        Icon(Icons.Rounded.AspectRatio, "Relación de aspecto", tint = Orange)
                    }
                    Text(modes.firstOrNull { it.first == resizeMode }?.second.orEmpty(), color = Orange, fontSize = 12.sp)
                }
            }

            error?.let { msg ->
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .background(Color(0xE6101018), RoundedCornerShape(16.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(msg, color = Color.White)
                    Spacer(Modifier.height(16.dp))
                    Row {
                        NeonButton("Reintentar") { error = null; p.prepare(); p.play() }
                        Spacer(Modifier.width(12.dp))
                        NeonButton("Salir", secondary = true) { finish() }
                    }
                }
            }
        }
    }

    override fun onPause() {
        saveProgress()
        super.onPause()
    }

    override fun onStop() {
        player?.pause()
        super.onStop()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        playerView = null
        super.onDestroy()
    }
}
