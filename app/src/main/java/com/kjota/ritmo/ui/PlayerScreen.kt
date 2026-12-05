package com.kjota.ritmo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil.compose.AsyncImage
import androidx.compose.animation.togetherWith
import com.kjota.ritmo.MainViewModel
import com.kjota.ritmo.data.Track

@Composable
fun PlayerScreen(
    vm: MainViewModel,
    mode: Int,
    onMode: (Int) -> Unit,
    video: VideoState?,
    onClose: () -> Unit,
    onPickPlaylist: (Track) -> Unit,
    onOpenEq: () -> Unit,
    onFullLyrics: () -> Unit,
    onVideoFull: () -> Unit,
    collapse: () -> Float = { 0f },
) {
    val now by vm.now.collectAsStateWithLifecycle()
    val lib by vm.lib.collectAsStateWithLifecycle()
    val prog by vm.downloading.collectAsStateWithLifecycle()
    val vProg by vm.videoDownloading.collectAsStateWithLifecycle()
    val vDone by vm.videoDone.collectAsStateWithLifecycle()
    val t = now.track
    var drag by remember { mutableStateOf<Float?>(null) }
    val vOn = video != null && mode == 2
    if (mode == 1 || mode == 2) KeepScreenOn()
    val qFrac = remember { androidx.compose.animation.core.Animatable(0f) }
    val qScope = androidx.compose.runtime.rememberCoroutineScope()
    var rootH by remember { mutableStateOf(0f) }
    var showArtist by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        vm.openQueue.collect {
            qFrac.animateTo(1f, queueAnim())
        }
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var ambient by remember { androidx.compose.runtime.mutableIntStateOf(com.kjota.ritmo.data.Prefs.getLong(ctx, "ambient", 0L).toInt()) }
    var palette by remember { mutableStateOf(CoverPalette.fallback) }
    LaunchedEffect(now.track?.id) {
        now.track?.let { palette = CoverPalette.colors(ctx, it.thumbHq) }
    }
    val mixOn by vm.mixOn.collectAsStateWithLifecycle()
    val mixState by vm.mixBus.collectAsStateWithLifecycle()
    val eqOn by vm.eqOn.collectAsStateWithLifecycle()

    Box(
        Modifier
            .fillMaxSize()
            .background(Pal.Ink)
            .onSizeChanged { rootH = it.height.toFloat() }
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        if (t != null) {
            // Fondo: la propia carátula, muy desenfocada, como vidrio esmerilado.
            androidx.compose.animation.Crossfade(targetState = t.thumbHq, animationSpec = androidx.compose.animation.core.tween(800), modifier = Modifier.fillMaxSize(), label = "bg") { url ->
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { scaleX = 1.6f; scaleY = 1.6f }
                        .blur(70.dp)
                        .alpha(0.6f),
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0x33000000), Color(0xE607090C)))
            )
        )

        if (t != null) AmbientLights(ambient, palette)

        if (t == null) return@Box

        // Ventana baja (pantalla dividida, p. ej. con Waze): todo más chico y el área central se adapta.
        val compact = with(androidx.compose.ui.platform.LocalDensity.current) { rootH.toDp() } < 600.dp
        val liked = lib.liked.any { it.id == t.id }
        val thumbed = lib.thumbs.any { it.id == t.id }
        var songMenu by remember { mutableStateOf(false) }
        if (songMenu) SongMenu(t, vm, { songMenu = false }, onPickPlaylist)
        val downloaded = lib.downloads.any { it.id == t.id }
        val percent = prog[t.id]
        val curPos = if (vOn) video!!.pos else now.positionMs
        val dur = (if (vOn && video!!.dur > 0) video.dur else now.durationMs).coerceAtLeast(1L)
        val frac = drag ?: (curPos.toFloat() / dur).coerceIn(0f, 1f)
        val shownMs = if (drag != null) (drag!! * dur).toLong() else curPos
        val isPlayingNow = if (vOn) video!!.playing else now.isPlaying
        val isBufferingNow = if (vOn) (video!!.loading || video.buffering) else now.buffering

        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Al subir "A continuación" el reproductor se aparta con un leve paralaje.
                    val q = qFrac.value
                    scaleX = 1f - 0.07f * q
                    scaleY = 1f - 0.07f * q
                    alpha = 1f - 0.55f * q
                    translationY = -q * 24.dp.toPx()
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (compact) 16.dp else 24.dp, vertical = if (compact) 2.dp else 8.dp),
        ) {
            if (!compact) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(width = 40.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.45f))
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose, modifier = Modifier.size(if (compact) 36.dp else 48.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "Cerrar", tint = Color.White, modifier = Modifier.size(if (compact) 26.dp else 32.dp))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    ModeToggle(mode, onMode)
                }
                if (compact) {
                    // En ventana baja los chips se ocultan: Me gusta / No me gusta pasan arriba.
                    IconButton(onClick = { vm.toggleLike(t) }, modifier = Modifier.size(36.dp)) {
                        Icon(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorita (agregar a Favoritas)", tint = if (liked) Pal.Pink else Color.White, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { vm.toggleThumb(t) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.ThumbUp, "Me gusta (mejora tus recomendaciones)", tint = if (thumbed) Pal.Green else Color.White, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { vm.dislike(t) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.ThumbDown, "No me gusta", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    if (mode == 2) IconButton(
                        onClick = { if (vProg["v:" + t.id] == null) vm.askDownload(listOf(t), true) }, modifier = Modifier.size(36.dp),
                    ) {
                        Icon(if (t.id in vDone) Icons.Rounded.DownloadDone else Icons.Rounded.Download, "Descargar video",
                            tint = if (t.id in vDone) Pal.Green else Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                LightsButton(ambient) {
                    ambient = (ambient + 1) % 3
                    com.kjota.ritmo.data.Prefs.putLong(ctx, "ambient", ambient.toLong())
                }
                if (mode == 1) {
                    IconButton(onClick = onFullLyrics, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Fullscreen, "Letra a pantalla completa", tint = Color.White)
                    }
                } else if (mode == 2) {
                    IconButton(onClick = onVideoFull, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Fullscreen, "Video a pantalla completa", tint = Color.White)
                    }
                }
            }

            if (mode == 1) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LyricsPanel(
                        vm = vm,
                        track = t,
                        positionMs = now.positionMs,
                        modifier = Modifier.fillMaxSize(),
                        onExpand = onFullLyrics,
                    )
                }
                Spacer(Modifier.height(10.dp))
            } else if (mode == 2) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    // El video queda grande pero encaja en el alto disponible (16:9).
                    val w = minOf(maxWidth, maxHeight * (16f / 9f))
                    if (video != null) {
                        Box(Modifier.width(w)) { VideoInline(vm, video, onFullscreen = onVideoFull) }
                    } else {
                        Box(Modifier.width(w).aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Pal.Green, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                        }
                    }
                }
            } else {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight)
                // Carátula en marco de vidrio (recorta las franjas negras de la miniatura de YouTube)
                var swipeX by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                var boxPx by remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
                Box(
                    Modifier
                        .size(side)
                        .onSizeChanged { boxPx = it.width.toFloat() }
                        .graphicsLayer {
                            // Al minimizar, el disco viaja y se encoge hasta la carátula del mini reproductor (como YouTube Music).
                            val c = collapse().coerceIn(0f, 1f)
                            val e = c * c * (3f - 2f * c)
                            val tx = 44.dp.toPx() - (24.dp.toPx() + boxPx / 2f)
                            val ty = rootH * 0.38f + 150.dp.toPx()
                            translationX = swipeX + tx * e
                            translationY = -ty * e
                            val target = (44.dp.toPx() / (0.86f * boxPx)).coerceIn(0.05f, 1f)
                            val sc = 1f + (target - 1f) * e
                            scaleX = sc; scaleY = sc
                            alpha = 1f - (kotlin.math.abs(swipeX) / 1600f).coerceIn(0f, 0.4f)
                        }
                        .skipSwipe(
                            accept = { o -> kotlin.math.hypot(o.x - boxPx / 2f, o.y - boxPx / 2f) > boxPx * 0.43f },
                            onDelta = { swipeX = it * 0.8f },
                            onEnd = {
                                qScope.launch {
                                    androidx.compose.animation.core.animate(
                                        swipeX, 0f,
                                        animationSpec = androidx.compose.animation.core.tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                    ) { v, _ -> swipeX = v }
                                }
                            },
                            onNext = { vm.next() },
                            onPrev = { vm.prevTrack() },
                        ),
                ) {
                    DiscCover(
                        thumb = t.thumbHq,
                        playing = isPlayingNow,
                        posMs = curPos,
                        durMs = dur,
                        onScrub = { vm.seekTo(it) },
                        modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.86f),
                    )
                }

                }
            }

            if (mixState.mixing) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .glass(RoundedCornerShape(18.dp), tint = Pal.Green, strength = 1.6f)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = Pal.Green, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("MEZCLANDO", color = Pal.Green, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    Spacer(Modifier.size(10.dp))
                    Text(
                        "${mixState.outTitle} → ${mixState.inTitle}",
                        color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${(mixState.progress * 100).toInt()}%", color = Pal.Dim, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
            }

            Row(
                Modifier.fillMaxWidth().skipSwipe(onNext = { vm.next() }, onPrev = { vm.prevTrack() }).clickable { showArtist = true },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.animation.AnimatedContent(
                    targetState = t.title to t.artist,
                    transitionSpec = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(450, delayMillis = 120)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(250)) },
                    modifier = Modifier.weight(1f),
                    label = "titles",
                ) { (title, artist) ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(title, fontSize = if (compact) 16.sp else 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                            maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                        Text(artist, fontSize = if (compact) 12.sp else 15.sp, color = Pal.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Icon(Icons.Rounded.ChevronRight, "Más del artista", tint = Pal.Dim, modifier = Modifier.size(28.dp))
            }

            Spacer(Modifier.height(if (compact) 2.dp else 8.dp))
            if (!compact) Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            ) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { vm.toggleThumb(t) }, modifier = Modifier.size(if (compact) 36.dp else 48.dp)) {
                        Icon(Icons.Rounded.ThumbUp, "Me gusta (mejora tus recomendaciones)", tint = if (thumbed) Pal.Green else Color.White, modifier = Modifier.size(if (compact) 18.dp else 24.dp))
                    }
                    Box(Modifier.width(1.dp).height(22.dp).background(Color.White.copy(alpha = 0.25f)))
                    IconButton(onClick = { vm.dislike(t) }, modifier = Modifier.size(if (compact) 36.dp else 48.dp)) {
                        Icon(Icons.Rounded.ThumbDown, "No me gusta (no vuelve a sonar ni su artista)", tint = Color.White, modifier = Modifier.size(if (compact) 18.dp else 24.dp))
                    }
                }
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { vm.toggleLike(t) }, modifier = Modifier.size(if (compact) 36.dp else 48.dp)) {
                        Icon(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorita (agregar a Favoritas)", tint = if (liked) Pal.Pink else Color.White, modifier = Modifier.size(if (compact) 18.dp else 24.dp))
                    }
                }
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { songMenu = true }, modifier = Modifier.size(if (compact) 36.dp else 48.dp)) {
                        Icon(Icons.Rounded.MoreVert, "Más opciones de la canción", tint = Color.White, modifier = Modifier.size(if (compact) 18.dp else 24.dp))
                    }
                }
                ActionChip("Guardar", false, { onPickPlaylist(t) }) { Icon(Icons.Rounded.PlaylistAdd, null, tint = it, modifier = Modifier.size(22.dp)) }
                ActionChip(
                    when {
                        downloaded -> "Descargada"
                        percent != null -> "Descargando $percent%"
                        else -> "Descargar"
                    },
                    downloaded,
                    { if (downloaded) vm.removeDownload(t) else if (percent == null) vm.askDownload(listOf(t)) },
                ) {
                    Icon(if (downloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download, null, tint = it, modifier = Modifier.size(22.dp))
                }
                if (mode == 2) {
                    val vd = t.id in vDone
                    val vp = vProg["v:" + t.id]
                    ActionChip(
                        when { vd -> "Video offline ✓"; vp != null -> "Video $vp%"; else -> "Descargar video" },
                        vd,
                        { if (vp == null) vm.askDownload(listOf(t), true) },
                    ) {
                        Icon(if (vd) Icons.Rounded.DownloadDone else Icons.Rounded.Download, null, tint = it, modifier = Modifier.size(22.dp))
                    }
                }
                if (!compact) ActionChip(if (mixOn) "Mix DJ: sí" else "Mix DJ", mixOn, { vm.setMix(!mixOn) }) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = it, modifier = Modifier.size(22.dp))
                }
                if (!compact) ActionChip(if (eqOn) "Ecualizador: sí" else "Ecualizador", eqOn, onOpenEq) {
                    Icon(Icons.Rounded.Tune, null, tint = it, modifier = Modifier.size(22.dp))
                }
                val sleepMs by com.kjota.ritmo.player.SleepTimer.remainingMs.collectAsStateWithLifecycle()
                if (!compact) ActionChip(
                    when {
                        sleepMs == -1L -> "Al terminar la canción"
                        sleepMs > 0 -> "Apagado en ${(sleepMs / 60_000L) + 1} min"
                        else -> "Temporizador"
                    },
                    sleepMs != 0L,
                    { showSleep = true },
                ) { Icon(Icons.Rounded.Bedtime, null, tint = it, modifier = Modifier.size(22.dp)) }
            }
            Spacer(Modifier.height(if (compact) 0.dp else 4.dp))

            WaveBar(
                frac = frac,
                playing = isPlayingNow,
                onChange = { drag = it },
                onDone = {
                    drag?.let { f ->
                        val ms = (f * dur).toLong()
                        if (vOn) video!!.seekTo(ms) else vm.seekTo(ms)
                    }
                    drag = null
                },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(formatTime((shownMs / 1000).toInt()), fontSize = 12.sp, color = Pal.Dim, modifier = Modifier.weight(1f))
                Text(formatTime((dur / 1000).toInt()), fontSize = 12.sp, color = Pal.Dim)
            }

            Spacer(Modifier.height(if (compact) 0.dp else 8.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.toggleShuffle() }, modifier = Modifier.size(if (compact) 38.dp else 48.dp)) {
                    Icon(Icons.Rounded.Shuffle, "Aleatorio", tint = if (now.shuffle) Pal.Green else Color.White, modifier = Modifier.size(if (compact) 20.dp else 24.dp))
                }
                IconButton(onClick = { vm.previous() }, modifier = Modifier.size(if (compact) 40.dp else 56.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, "Anterior", tint = Color.White, modifier = Modifier.size(if (compact) 28.dp else 40.dp))
                }
                Box(
                    Modifier
                        .size(if (compact) 48.dp else 72.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .tipClickable(if (isPlayingNow) "Pausa" else "Reproducir") { if (vOn) video!!.togglePlay() else vm.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isBufferingNow && !isPlayingNow) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 3.dp, modifier = Modifier.size(if (compact) 22.dp else 32.dp))
                    } else {
                        Icon(
                            if (isPlayingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (isPlayingNow) "Pausa" else "Reproducir",
                            tint = Color.Black, modifier = Modifier.size(if (compact) 28.dp else 42.dp),
                        )
                    }
                }
                IconButton(onClick = { vm.next() }, modifier = Modifier.size(if (compact) 40.dp else 56.dp)) {
                    Icon(Icons.Rounded.SkipNext, "Siguiente", tint = Color.White, modifier = Modifier.size(if (compact) 28.dp else 40.dp))
                }
                IconButton(onClick = { vm.cycleRepeat() }, modifier = Modifier.size(if (compact) 38.dp else 48.dp)) {
                    Icon(
                        if (now.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        "Repetir", modifier = Modifier.size(if (compact) 20.dp else 24.dp),
                        tint = if (now.repeatMode == Player.REPEAT_MODE_OFF) Color.White else Pal.Green,
                    )
                }
            }

            if (!compact) Spacer(Modifier.weight(0.3f))

            Spacer(Modifier.height(if (compact) 0.dp else 6.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .pointerInput(rootH) {
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = { tracker.resetTracking() },
                            onVerticalDrag = { change, dy ->
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                if (rootH > 0f) qScope.launch { qFrac.snapTo((qFrac.value - dy / rootH).coerceIn(0f, 1f)) }
                            },
                            onDragEnd = {
                                val v = tracker.calculateVelocity().y
                                qScope.launch {
                                    val target = if (v < -800f) 1f else if (v > 800f) 0f else if (qFrac.value > 0.3f) 1f else 0f
                                    qFrac.animateTo(target, queueAnim())
                                }
                            },
                        )
                    }
                    .padding(vertical = if (compact) 4.dp else 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.4f)))
                if (!compact) {
                    Spacer(Modifier.height(8.dp))
                    Text("A continuación", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (qFrac.value > 0.001f) QueuePanel(vm, qFrac, rootH, onPickPlaylist)
        if (showSleep) {
            val st = com.kjota.ritmo.player.SleepTimer
            AlertDialog(
                onDismissRequest = { showSleep = false },
                containerColor = Color(0xFF1C1C1E),
                title = { Text("Temporizador de apagado", color = Color.White) },
                text = {
                    Column {
                        listOf(15, 30, 45, 60, 90).forEach { m ->
                            Text(
                                "$m minutos", color = Color.White, fontSize = 16.sp,
                                modifier = Modifier.fillMaxWidth().clickable { st.startMinutes(m); showSleep = false }.padding(vertical = 12.dp),
                            )
                        }
                        Text(
                            "Al terminar la canción", color = Color.White, fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth().clickable { st.endOfSong(); showSleep = false }.padding(vertical = 12.dp),
                        )
                        Text(
                            "Desactivar", color = Pal.Green, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().clickable { st.cancel(); showSleep = false }.padding(vertical = 12.dp),
                        )
                    }
                },
                confirmButton = {},
            )
        }
        if (showArtist) ArtistScreen(vm, t.mainArtist) { showArtist = false }
    }
}

@Composable
internal fun ModeToggle(mode: Int, onMode: (Int) -> Unit) {
    val items = listOf(
        Icons.Rounded.Headphones to "Carátula",
        Icons.Rounded.Lyrics to "Letra",
        Icons.Rounded.Videocam to "Video",
    )
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(3.dp),
    ) {
        items.forEachIndexed { i, (ic, label) ->
            val sel = i == mode
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (sel) Color.White.copy(alpha = 0.92f) else Color.Transparent)
                    .tvClickable(RoundedCornerShape(50), tip = label) { onMode(i) }
                    .padding(horizontal = 18.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(ic, label, tint = if (sel) Color.Black else Color.White, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun ActionChip(label: String, active: Boolean, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    val tint = if (active) Pal.Green else Color.White
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) Pal.Green.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon(tint)
        Spacer(Modifier.width(8.dp))
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun GlassPill(
    modifier: Modifier,
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    active: Boolean = false,
) {
    Row(
        modifier = modifier
            .glass(RoundedCornerShape(26.dp), tint = if (active) Pal.Green else Color.White, strength = if (active) 1.8f else 1.2f)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.size(8.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

/** Letra de la canción. Con tiempos: resalta la línea actual y al tocar una línea salta a ese momento. */
@Composable
internal fun LyricsPanel(
    vm: MainViewModel, track: Track, positionMs: Long, modifier: Modifier, big: Boolean = false,
    trans: List<String>? = null, onExpand: (() -> Unit)? = null,
) {
    val k = if (big) 1.4f else 1f
    val ly by vm.lyrics.collectAsStateWithLifecycle()
    LaunchedEffect(track.id) { vm.loadLyrics(track) }

    Box(
        modifier.glass(RoundedCornerShape(28.dp), strength = 1.5f),
        contentAlignment = Alignment.Center,
    ) {
        val mine = ly.trackId == track.id
        val data = if (mine) ly.data else null
        val lctx = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(Unit) { LyricStyle.load(lctx) }
        val nowS by vm.now.collectAsStateWithLifecycle()
        val durMs = if (nowS.durationMs > 0) nowS.durationMs else track.durationSec * 1000L
        // Letra sin tiempos: se estiman para mostrarla igual en modo karaoke
        val est = remember(data, durMs) {
            if (data != null && !data.synced && !data.plain.isNullOrBlank() && durMs > 0)
                com.kjota.ritmo.engine.Lyrics.estimate(data.plain, durMs).takeIf { it.isNotEmpty() }
            else null
        }
        when {
            !mine || ly.loading -> CircularProgressIndicator(color = Pal.Green, strokeWidth = 3.dp)

            data == null -> Text(
                "No encontré la letra de esta canción.\nPuede ser instrumental o no estar en la base de datos.",
                color = Pal.Dim,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )

            data.synced || est != null -> KaraokeLines(
                vm = vm,
                lines = if (data.synced) data.lines else est!!,
                positionMs = positionMs,
                estimated = !data.synced,
                k = k,
                trans = trans,
            )

            trans != null -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(data.plain.orEmpty().split("\n")) { i, l ->
                    Column {
                        Text(l, fontSize = (18f * k).sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        val tr = trans.getOrNull(i)
                        if (!tr.isNullOrBlank() && l.isNotBlank()) Text(tr, fontSize = (15f * k).sp, color = Color(0xFFFFD6F0).copy(alpha = 0.8f))
                    }
                }
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(22.dp),
            ) {
                item {
                    Text(
                        data.plain.orEmpty(),
                        fontSize = (18f * k).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        lineHeight = (28f * k).sp,
                    )
                }
            }
        }
        if (data != null) {
            // Círculo de color: cambia el color con el que se pinta la letra
            IconButton(
                onClick = { LyricStyle.set(lctx, (LyricStyle.idx + 1) % LyricStyle.colors.size) },
                modifier = Modifier.align(Alignment.TopEnd).padding(end = if (onExpand != null) 44.dp else 4.dp, top = 4.dp).size(40.dp),
            ) {
                Box(
                    Modifier.size(20.dp).clip(CircleShape).background(LyricStyle.colors[LyricStyle.idx])
                        .border(2.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                )
            }
        }
        if (onExpand != null) {
            IconButton(onClick = onExpand, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp)) {
                Icon(Icons.Rounded.Fullscreen, "Expandir letra", tint = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

/** Letra completa estilo karaoke: lo ya cantado queda de color y la línea actual se va pintando. */
@Composable
private fun KaraokeLines(
    vm: MainViewModel, lines: List<com.kjota.ritmo.engine.LyricLine>, positionMs: Long,
    estimated: Boolean, k: Float, trans: List<String>?,
) {
    val accent = LyricStyle.colors[LyricStyle.idx]
    val state = rememberLazyListState()
    val active = lines.indexOfLast { it.timeMs <= positionMs + 300L && (!estimated || it.text.isNotBlank()) }
    LaunchedEffect(active) {
        val vh = state.layoutInfo.viewportSize.height
        if (active >= 0) state.animateScrollToItem(active, -(vh * 0.30f).toInt())
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 70.dp, bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(lines) { i, line ->
            if (estimated && line.text.isBlank()) {
                Spacer(Modifier.height(8.dp))
                return@itemsIndexed
            }
            val isActive = i == active
            val nextT = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 5000L)
            val span = (nextT - line.timeMs).coerceIn(600L, 7000L)
            val prog = ((positionMs + 200L - line.timeMs).toFloat() / (span * 0.8f)).coerceIn(0f, 1f)
            val target = when { isActive -> prog; i < active -> 1f; else -> 0f }
            val pa by androidx.compose.animation.core.animateFloatAsState(
                target, androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.LinearEasing), label = "karaoke",
            )
            val text = line.text.ifBlank { "♪" }
            val cut = (pa * text.length).toInt().coerceIn(0, text.length)
            val done = if (i < active) accent.copy(alpha = 0.72f) else accent
            val rest = if (i < active) done else Color.White.copy(alpha = if (isActive) 0.95f else 0.5f)
            Column(Modifier.fillMaxWidth().clickable { vm.seekTo(line.timeMs) }) {
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        withStyle(androidx.compose.ui.text.SpanStyle(color = done)) { append(text.substring(0, cut)) }
                        withStyle(androidx.compose.ui.text.SpanStyle(color = rest)) { append(text.substring(cut)) }
                    },
                    fontSize = (22f * k).sp, lineHeight = (29f * k).sp, fontWeight = FontWeight.Bold,
                )
                val tr = trans?.getOrNull(i)
                if (!tr.isNullOrBlank() && line.text.isNotBlank()) {
                    Text(
                        tr, fontSize = (15f * k).sp, fontWeight = FontWeight.Medium,
                        color = if (isActive) Color(0xFFFFD6F0) else Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/** Letra a pantalla completa: sin barras, la pantalla no se apaga y se puede pausar desde aquí. */
@Composable
fun LyricsFullScreen(vm: MainViewModel, onClose: () -> Unit) {
    val now by vm.now.collectAsStateWithLifecycle()
    val t = now.track
    KeepScreenOn()
    SystemUi(hideBars = true, landscape = false)
    val fctx = androidx.compose.ui.platform.LocalContext.current
    val fscope = androidx.compose.runtime.rememberCoroutineScope()
    val fly by vm.lyrics.collectAsStateWithLifecycle()
    val fdata = if (t != null && fly.trackId == t.id) fly.data else null
    val flines: List<String> = remember(fdata) {
        when {
            fdata == null -> emptyList()
            fdata.synced -> fdata.lines.map { it.text }
            else -> fdata.plain.orEmpty().split("\n")
        }
    }
    var ftrans by remember(t?.id) { mutableStateOf<List<String>?>(null) }
    var fshow by remember(t?.id) { mutableStateOf(false) }
    var fbusy by remember { mutableStateOf(false) }
    var fshare by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Pal.Ink)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        if (t != null) {
            AsyncImage(
                model = t.thumbHq,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = 1.6f; scaleY = 1.6f }
                    .blur(70.dp)
                    .alpha(0.5f),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0x55000000), Color(0xE607090C)))
                )
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.FullscreenExit, "Salir de pantalla completa", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(t.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t.artist, color = Pal.Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { vm.previous() }) {
                        Icon(Icons.Rounded.SkipPrevious, "Anterior", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = { vm.togglePlay() }) {
                        Icon(
                            if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (now.isPlaying) "Pausa" else "Reproducir", tint = Color.White, modifier = Modifier.size(34.dp),
                        )
                    }
                    IconButton(onClick = { vm.next() }) {
                        Icon(Icons.Rounded.SkipNext, "Siguiente", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                LyricsPanel(
                    vm = vm, track = t, positionMs = now.positionMs, modifier = Modifier.weight(1f).fillMaxWidth(), big = true,
                    trans = if (fshow) ftrans else null,
                )
            }
            if (flines.isNotEmpty()) {
                LyricsActionPills(
                    trLabel = if (fshow) "Ocultar traducción" else "Traducir",
                    busy = fbusy,
                    onShare = { fshare = true },
                    onTranslate = {
                        when {
                            fshow -> fshow = false
                            ftrans != null -> fshow = true
                            !fbusy -> {
                                fbusy = true
                                fscope.launch {
                                    val r = com.kjota.ritmo.engine.Translator.toSpanish(t.id, flines)
                                    fbusy = false
                                    when {
                                        r == null -> android.widget.Toast.makeText(fctx, "No se pudo traducir (revisa la conexión)", android.widget.Toast.LENGTH_SHORT).show()
                                        r.sourceLang.startsWith("es") -> android.widget.Toast.makeText(fctx, "La letra ya está en español", android.widget.Toast.LENGTH_SHORT).show()
                                        else -> {
                                            ftrans = r.lines; fshow = true
                                            val n = java.util.Locale(r.sourceLang).getDisplayLanguage(java.util.Locale("es"))
                                            if (n.isNotBlank()) android.widget.Toast.makeText(fctx, "Traducido del $n", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp),
                )
            }
            if (fshare) LyricsShareFlow(t, flines, onClose = { fshare = false })
        }
    }
}
