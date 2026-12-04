package com.kjota.ritmo.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.CallSplit
import com.kjota.ritmo.player.CarSplitService
import kotlinx.coroutines.delay
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.kjota.ritmo.MainViewModel

/**
 * Modo auto: pantalla horizontal con botones grandes, pensada para ir manejando.
 * Se adapta al ancho: completa en pantalla entera, o compacta cuando la ventana es la mitad
 * (pantalla dividida con Waze u otra app de mapas).
 */
@Composable
fun CarScreen(vm: MainViewModel) {
    val now by vm.now.collectAsStateWithLifecycle()
    val lib by vm.lib.collectAsStateWithLifecycle()
    val shelves by vm.shelves.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val t = now.track
    var drag by remember { mutableStateOf<Float?>(null) }

    KeepScreenOn()
    var vertical by remember { mutableStateOf(com.kjota.ritmo.data.Prefs.getLong(ctx, "car_vertical", 0L) == 1L) }
    SystemUi(hideBars = false, landscape = !vertical, portrait = vertical)
    var ambient by remember { androidx.compose.runtime.mutableIntStateOf(com.kjota.ritmo.data.Prefs.getLong(ctx, "ambient", 0L).toInt()) }
    var palette by remember { mutableStateOf(CoverPalette.fallback) }
    LaunchedEffect(t?.id) { t?.let { palette = CoverPalette.colors(ctx, it.thumbHq) } }

    fun openWaze() {
        val i = ctx.packageManager.getLaunchIntentForPackage("com.waze")
        if (i == null) {
            Toast.makeText(ctx, "Waze no está instalado", Toast.LENGTH_SHORT).show()
        } else {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
            try { ctx.startActivity(i) } catch (_: Throwable) {
                Toast.makeText(ctx, "No se pudo abrir Waze", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Al entrar al modo auto: divide la pantalla (si el permiso está activo) y abre Waze al lado.
    var weSplit by rememberSaveable { mutableStateOf(false) }
    var autoDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (autoDone) return@LaunchedEffect
        autoDone = true
        val act = ctx.findActivity()
        if (act != null && !act.isInMultiWindowMode && CarSplitService.enabled) {
            weSplit = CarSplitService.toggleSplit()
            delay(1200)
        }
        if (act != null && (act.isInMultiWindowMode || !CarSplitService.enabled)) openWaze()
    }

    fun exitCar() {
        val act = ctx.findActivity()
        if (weSplit && act != null && act.isInMultiWindowMode) CarSplitService.toggleSplit()
        vm.setCarMode(false)
    }
    androidx.activity.compose.BackHandler { exitCar() }

    AuroraBackground {
        if (t != null) {
            AsyncImage(
                model = t.thumbHq, contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = 1.6f; scaleY = 1.6f }
                    .androidxBlur()
                    .graphicsLayer { alpha = 0.45f },
            )
            Box(Modifier.fillMaxSize().background(Color(0x99000000)))
        }
        if (t != null) AmbientLights(ambient, palette)

        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            val mh = this.maxHeight
            val mw = maxWidth
            val wide = mw >= 560.dp
            var mode by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
            var videoFull by rememberSaveable { mutableStateOf(false) }
            var lyricsFull by rememberSaveable { mutableStateOf(false) }
            val video = if (mode == 2) rememberVideoState(vm) else null
            val vOn = video != null
            val dur = (if (vOn && video!!.dur > 0) video.dur else now.durationMs).coerceAtLeast(1L)
            val curPos = if (vOn) video!!.pos else now.positionMs
            val playingNow = if (vOn) video!!.playing else now.isPlaying
            val frac = drag ?: (curPos.toFloat() / dur).coerceIn(0f, 1f)
            val shown = if (drag != null) (drag!! * dur).toLong() else curPos
            val liked = t != null && lib.liked.any { it.id == t.id }

            @Composable
            fun Info(modifier: Modifier = Modifier) {
                Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        t?.title ?: "Modo auto", color = Color.White, fontWeight = FontWeight.ExtraBold,
                        fontSize = if (wide) 24.sp else 19.sp, lineHeight = if (wide) 28.sp else 23.sp,
                        maxLines = if (mh < 420.dp) 1 else 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        t?.artist ?: "Elige qué escuchar", color = Pal.Dim,
                        fontSize = if (wide) 18.sp else 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            @Composable
            fun Progress() {
                if (t == null) return
                Column {
                    WaveBar(
                        frac = frac, playing = playingNow,
                        onChange = { drag = it },
                        onDone = { drag?.let { f -> val ms = (f * dur).toLong(); if (vOn) video!!.seekTo(ms) else vm.seekTo(ms) }; drag = null },
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(formatTime((shown / 1000).toInt()), fontSize = 13.sp, color = Pal.Dim, modifier = Modifier.weight(1f))
                        Text(formatTime((dur / 1000).toInt()), fontSize = 13.sp, color = Pal.Dim)
                    }
                }
            }

            @Composable
            fun Controls() {
                val big = (mh * 0.2f).coerceIn(56.dp, 88.dp)
                val side = big * 0.72f
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CarBtn(Icons.Rounded.SkipPrevious, "Anterior", side) { vm.previous() }
                    Box(
                        Modifier.size(big).clip(CircleShape).background(Color.White).clickable { if (vOn) video!!.togglePlay() else vm.togglePlay() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (now.buffering && !now.isPlaying) {
                            CircularProgressIndicator(color = Color.Black, strokeWidth = 3.5.dp, modifier = Modifier.size(40.dp))
                        } else {
                            Icon(
                                if (playingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                if (playingNow) "Pausa" else "Reproducir",
                                tint = Color.Black, modifier = Modifier.size(big * 0.58f),
                            )
                        }
                    }
                    CarBtn(Icons.Rounded.SkipNext, "Siguiente", side) { vm.next() }
                }
            }

            @Composable
            fun Quick() {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (t != null) {
                        item { CarChip(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorita", liked) { vm.toggleLike(t) } }
                        item { CarChip(Icons.Rounded.Shuffle, "Aleatorio", now.shuffle) { vm.toggleShuffle() } }
                        item {
                            CarChip(
                                if (now.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                "Repetir", now.repeatMode != Player.REPEAT_MODE_OFF,
                            ) { vm.cycleRepeat() }
                        }
                    }
                    item {
                        CarChip(null, "Mis favoritas", false) {
                            if (lib.liked.isNotEmpty()) vm.play(lib.liked.shuffled(), 0, radio = true)
                            else Toast.makeText(ctx, "Aún no tienes favoritas", Toast.LENGTH_SHORT).show()
                        }
                    }
                    item {
                        CarChip(null, "Escuchado hace poco", false) {
                            if (lib.recent.isNotEmpty()) vm.play(lib.recent, 0, radio = true)
                            else Toast.makeText(ctx, "Aún no hay historial", Toast.LENGTH_SHORT).show()
                        }
                    }
                    item {
                        CarChip(null, "Mix de hoy", false) {
                            shelves.firstOrNull()?.tracks?.takeIf { it.isNotEmpty() }?.let { vm.play(it.shuffled(), 0, radio = true) }
                                ?: Toast.makeText(ctx, "Cargando… prueba en un momento", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            @Composable
            fun Media(w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp) {
                if (t == null) return
                when (mode) {
                    1 -> LyricsPanel(vm, t, now.positionMs, Modifier.width(w).height(h), onExpand = { lyricsFull = true })
                    2 -> {
                        val vw = minOf(w, h * (16f / 9f))
                        Box(Modifier.width(vw)) { if (video != null) VideoInline(vm, video, onFullscreen = { videoFull = true }) }
                    }
                    else -> {
                        // Carátula redonda que gira, igual que en el reproductor
                        val side = minOf(w, h)
                        Box(Modifier.size(side), contentAlignment = Alignment.Center) {
                            DiscCover(
                                thumb = t.thumbHq, playing = now.isPlaying, posMs = now.positionMs, durMs = now.durationMs,
                                onScrub = { vm.seekTo(it) }, modifier = Modifier.fillMaxWidth(0.94f),
                            )
                        }
                    }
                }
            }

            if (wide) {
                val cover = (mh - 32.dp).coerceAtLeast(120.dp)
                Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    val leftW = if (mode == 2) mw * 0.5f else cover
                    Box(Modifier.fillMaxHeight().width(leftW), contentAlignment = Alignment.Center) {
                        Media(leftW, cover)
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    ) {
                        Spacer(Modifier.height(if (mh < 420.dp) 20.dp else 40.dp))
                        ModeToggle(mode) { mode = it }
                        Info()
                        Progress()
                        Controls()
                        Quick()
                    }
                }
            } else {
                // Ventana chica (pantalla dividida): todo cabe sin scroll. La carátula usa el espacio que sobra.
                val tight = mh < 460.dp
                val stack = mw < 460.dp
                val multi = ctx.findActivity()?.isInMultiWindowMode == true
                // Ancho que ocupan los botones de arriba a la derecha (para no taparse con el selector)
                val nBtns = 2 + (if (!multi) 1 else 0) + (if (!CarSplitService.enabled) 1 else 0)
                val topBtnsW = ((if (stack) 0 else 40) + nBtns * 60 + 20).dp
                val big = (mh * 0.15f).coerceIn(44.dp, 72.dp)
                val sideBtn = big * 0.78f
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Título a la izquierda; los botones Waze/Salir quedan arriba a la derecha
                    // Selector audio / letra / video a la izquierda; Waze y Salir quedan a la derecha
                    if (stack) {
                        // Vertical: los botones van solos arriba y el selector queda debajo, sin tapar nada
                        Spacer(Modifier.height(if (multi) 90.dp else 64.dp))
                        Box(Modifier.fillMaxWidth().height(46.dp), contentAlignment = Alignment.CenterStart) {
                            ModeToggle(mode) { mode = it }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().padding(end = topBtnsW).height(46.dp), contentAlignment = Alignment.CenterStart) {
                            ModeToggle(mode) { mode = it }
                        }
                    }
                    Info()
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Media(maxWidth, maxHeight.coerceAtLeast(48.dp))
                        }
                    }
                    Progress()
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (t != null) CarBtn(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorita", sideBtn * 0.8f) { vm.toggleLike(t) }
                        CarBtn(Icons.Rounded.SkipPrevious, "Anterior", sideBtn) { vm.previous() }
                        Box(
                            Modifier.size(big).clip(CircleShape).background(Color.White).clickable { if (vOn) video!!.togglePlay() else vm.togglePlay() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (now.buffering && !now.isPlaying) {
                                CircularProgressIndicator(color = Color.Black, strokeWidth = 3.dp, modifier = Modifier.size(big * 0.5f))
                            } else {
                                Icon(
                                    if (playingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    if (playingNow) "Pausa" else "Reproducir",
                                    tint = Color.Black, modifier = Modifier.size(big * 0.58f),
                                )
                            }
                        }
                        CarBtn(Icons.Rounded.SkipNext, "Siguiente", sideBtn) { vm.next() }
                        if (t != null) CarBtn(
                            if (now.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            "Repetir", sideBtn * 0.8f,
                        ) { vm.cycleRepeat() }
                    }
                    if (!tight && !stack) Quick()
                    if (stack && t != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CarChip(Icons.Rounded.Shuffle, "Aleatorio", now.shuffle) { vm.toggleShuffle() }
                    }
                }
            }

            // Salir y Waze siempre visibles arriba a la derecha
            // En pantalla dividida el asa del sistema queda justo arriba y en el centro: se baja un poco la fila
            // y en vertical la bola de luces va a la izquierda para no chocar con ese menú.
            val splitNow = ctx.findActivity()?.isInMultiWindowMode == true
            val ballLeft = mw < 460.dp
            if (ballLeft) Box(Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = if (splitNow) 34.dp else 10.dp)) {
                LightsButton(ambient) {
                    ambient = (ambient + 1) % 3
                    com.kjota.ritmo.data.Prefs.putLong(ctx, "ambient", ambient.toLong())
                }
            }
            Row(
                Modifier.align(Alignment.TopEnd).padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = if (splitNow) 34.dp else 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!ballLeft) LightsButton(ambient) {
                    ambient = (ambient + 1) % 3
                    com.kjota.ritmo.data.Prefs.putLong(ctx, "ambient", ambient.toLong())
                }
                // En pantalla dividida Android no permite girar, así que el botón solo aparece a pantalla completa
                if (ctx.findActivity()?.isInMultiWindowMode != true) CarRound(Icons.Rounded.ScreenRotation, if (vertical) "Poner horizontal" else "Poner vertical") {
                    vertical = !vertical
                    com.kjota.ritmo.data.Prefs.putLong(ctx, "car_vertical", if (vertical) 1L else 0L)
                }
                CarRound(Icons.Rounded.Navigation, "Abrir Waze") { openWaze() }
                if (!CarSplitService.enabled) {
                    CarRound(Icons.Rounded.CallSplit, "Activar pantalla dividida automática") {
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                CarRound(Icons.Rounded.Close, "Salir del modo auto") { exitCar() }
            }

            if (mode != 1) lyricsFull = false
            if (mode != 2) videoFull = false
            androidx.activity.compose.BackHandler(enabled = videoFull || lyricsFull) { videoFull = false; lyricsFull = false }
            if (lyricsFull) LyricsFullScreen(vm, onClose = { lyricsFull = false })
            if (videoFull && video != null) VideoFullScreen(vm, video, onClose = { videoFull = false })
            DownloadHost(vm)
            TipHost()
        }
    }
}

private fun Modifier.androidxBlur(): Modifier = this.then(Modifier.blur(70.dp))

@Composable
private fun CarRound(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).tipClickable(label, onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(24.dp)) }
}

@Composable
private fun CarBtn(icon: ImageVector, label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).tipClickable(label, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
private fun CarChip(icon: ImageVector?, label: String, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .height(46.dp)
            .clip(RoundedCornerShape(50))
            .background(if (active) Pal.Green.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = if (active) Pal.Green else Color.White, modifier = Modifier.size(24.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
    }
}
