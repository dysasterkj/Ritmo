package com.kjota.ritmo.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kjota.ritmo.player.AudioLevels
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Reloj de cuadros: cambia en cada frame; leerlo dentro de un dibujo lo vuelve animado. */
@Composable
fun frameTick(): MutableLongState {
    val s = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) androidx.compose.runtime.withFrameNanos { s.longValue = it } }
    return s
}

/** Colores dominantes (vivos) de la portada, para las luces. */
object CoverPalette {
    private val cache = HashMap<String, List<Color>>()
    val fallback = listOf(Color(0xFFFF8A3D), Color(0xFFE91E8C), Color(0xFF7C4DFF), Color(0xFFFFC53D))

    suspend fun colors(ctx: Context, url: String): List<Color> {
        cache[url]?.let { return it }
        val out = try {
            val loader = coil.Coil.imageLoader(ctx)
            val req = coil.request.ImageRequest.Builder(ctx).data(url).size(56).allowHardware(false).build()
            val d = loader.execute(req).drawable
            val bm = (d as? android.graphics.drawable.BitmapDrawable)?.bitmap
            if (bm != null) paletteOf(bm) else fallback
        } catch (_: Throwable) { fallback }
        cache[url] = out
        return out
    }

    private fun paletteOf(bm: Bitmap): List<Color> {
        val w = bm.width
        val h = bm.height
        val px = IntArray(w * h)
        bm.getPixels(px, 0, w, 0, 0, w, h)
        val bins = 12
        val wt = FloatArray(bins)
        val rr = FloatArray(bins)
        val gg = FloatArray(bins)
        val bb = FloatArray(bins)
        val hsv = FloatArray(3)
        for (p in px) {
            android.graphics.Color.colorToHSV(p, hsv)
            if (hsv[2] < 0.2f || hsv[1] < 0.28f) continue
            val k = ((hsv[0] / 360f) * bins).toInt().coerceIn(0, bins - 1)
            val weight = hsv[1] * hsv[2]
            wt[k] += weight
            rr[k] += android.graphics.Color.red(p) * weight
            gg[k] += android.graphics.Color.green(p) * weight
            bb[k] += android.graphics.Color.blue(p) * weight
        }
        val order = (0 until bins).sortedByDescending { wt[it] }.filter { wt[it] > 0.5f }.take(4)
        if (order.size < 2) return listOf(Color(0xFF9FB4FF), Color(0xFFFFFFFF), Color(0xFFB69CFF), Color(0xFFFFD6A5))
        val cols = order.map { k ->
            val c = android.graphics.Color.rgb((rr[k] / wt[k]).toInt(), (gg[k] / wt[k]).toInt(), (bb[k] / wt[k]).toInt())
            android.graphics.Color.colorToHSV(c, hsv)
            hsv[1] = max(hsv[1], 0.7f)
            hsv[2] = max(hsv[2], 0.9f)
            Color(android.graphics.Color.HSVToColor(hsv))
        }
        return List(4) { cols[it % cols.size] }
    }
}

private fun smooth(cur: Float, target: Float): Float = cur + (target - cur) * (if (target > cur) 0.55f else 0.10f)

/** Fondo de luces: 1 = chimenea (sube desde abajo, cambia de color despacio), 2 = fiesta (luces que bailan con el ritmo). */
@Composable
fun AmbientLights(mode: Int, palette: List<Color>, modifier: Modifier = Modifier) {
    if (mode == 0) return
    val tick = frameTick()
    val st = remember { FloatArray(4) }
    val last = remember { longArrayOf(0L) }
    val pal = if (palette.size >= 2) palette else CoverPalette.fallback
    Canvas(modifier.fillMaxSize()) {
        val now = tick.longValue
        val dt = if (last[0] == 0L) 0.016f else ((now - last[0]) / 1e9f).coerceIn(0f, 0.1f)
        last[0] = now
        st[0] = smooth(st[0], AudioLevels.b())
        st[1] = smooth(st[1], AudioLevels.m())
        st[2] = smooth(st[2], AudioLevels.h())
        st[3] += dt
        val t = st[3]
        val bass = st[0]
        val w = size.width
        val h = size.height
        fun colorAt(pos: Float): Color {
            val n = pal.size
            val p = ((pos % n) + n) % n
            val i = floor(p).toInt()
            return lerp(pal[i % n], pal[(i + 1) % n], p - i)
        }
        if (mode == 1) {
            val base = colorAt(t * 0.10f)
            val flick = 0.55f + 0.20f * sin(t * 1.7f) * sin(t * 2.9f + 1f) + 0.18f * bass
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f - flick * 0.75f to Color.Transparent,
                    1f to base.copy(alpha = 0.55f + 0.2f * bass),
                ),
            )
            for (i in 0 until 6) {
                val cx = w * (i + 0.5f) / 6f + sin(t * 0.8f + i * 1.3f) * w * 0.05f
                val r = w * 0.36f * (0.8f + 0.25f * sin(t * 1.3f + i * 1.9f) + 0.35f * bass)
                val c = colorAt(t * 0.10f + i * 0.55f)
                drawCircle(
                    Brush.radialGradient(listOf(c.copy(alpha = 0.55f), Color.Transparent), center = Offset(cx, h), radius = r),
                    radius = r, center = Offset(cx, h),
                )
            }
        } else {
            for (i in 0 until 4) {
                val cx = w * (0.5f + 0.38f * sin(t * (0.45f + i * 0.17f) + i * 1.7f))
                val cy = h * (0.5f + 0.36f * sin(t * (0.38f + i * 0.13f) + i * 2.3f))
                val r = w * (0.30f + 0.34f * bass + 0.08f * st[1])
                val c = colorAt(i.toFloat() + t * 0.05f)
                drawCircle(
                    Brush.radialGradient(listOf(c.copy(alpha = 0.30f + 0.45f * bass), Color.Transparent), center = Offset(cx, cy), radius = r),
                    radius = r, center = Offset(cx, cy),
                )
            }
        }
    }
}

/** Barra de progreso en onda: la parte sonada ondula con bajos, medios y agudos; lo que falta es una línea tenue. */
@Composable
fun WaveBar(
    frac: Float, playing: Boolean, onChange: (Float) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier,
    barHeight: androidx.compose.ui.unit.Dp = 46.dp, amp: Float = 1f,
    stroke: androidx.compose.ui.unit.Dp = 4.dp, interactive: Boolean = true,
) {
    val tick = frameTick()
    val st = remember { FloatArray(5) }
    val last = remember { longArrayOf(0L) }
    val onC by rememberUpdatedState(onChange)
    val onD by rememberUpdatedState(onDone)
    val f by rememberUpdatedState(frac)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(barHeight)
            .then(
                if (!interactive) Modifier else Modifier
                    .pointerInput(Unit) {
                        detectTapGestures { o -> onC((o.x / size.width).coerceIn(0f, 1f)); onD() }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { o -> onC((o.x / size.width).coerceIn(0f, 1f)) },
                            onDragEnd = { onD() },
                            onDragCancel = { onD() },
                        ) { c, _ -> c.consume(); onC((c.position.x / size.width).coerceIn(0f, 1f)) }
                    },
            ),
    ) {
        val now = tick.longValue
        val dt = if (last[0] == 0L) 0.016f else ((now - last[0]) / 1e9f).coerceIn(0f, 0.1f)
        last[0] = now
        st[0] = smooth(st[0], AudioLevels.b())
        st[1] = smooth(st[1], AudioLevels.m())
        st[2] = smooth(st[2], AudioLevels.h())
        if (playing) st[3] += dt
        val ph = st[3]
        val dp = 1.dp.toPx()
        val x0 = 10 * dp
        val x1 = size.width - 10 * dp
        val px = x0 + (x1 - x0) * f.coerceIn(0f, 1f)
        val cy = size.height / 2f
        val a1 = (1.2f + 7f * st[0]) * dp * amp
        val a2 = (0.4f + 4f * st[1]) * dp * amp
        val a3 = (0.2f + 2.4f * st[2]) * dp * amp
        val sw = stroke.toPx()
        val hh = min(12 * dp, size.height / 2f - 1f)
        val k1 = (2 * PI / (58 * dp)).toFloat()
        val k2 = (2 * PI / (27 * dp)).toFloat()
        val k3 = (2 * PI / (12 * dp)).toFloat()
        drawLine(Color.White.copy(alpha = 0.28f), Offset(px, cy), Offset(x1, cy), strokeWidth = sw, cap = StrokeCap.Round)
        val path = Path()
        var x = x0
        var first = true
        while (x <= px) {
            val taper = min(1f, (x - x0) / (16 * dp))
            val y = cy + taper * (a1 * sin(k1 * x - ph * 4.5f) + a2 * sin(k2 * x + ph * 7f) + a3 * sin(k3 * x - ph * 11f))
            if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
            x += 3f
        }
        if (first) path.moveTo(x0, cy)
        drawPath(path, Color.White, style = Stroke(width = sw, cap = StrokeCap.Round))
        drawRoundRect(Color.White, Offset(px - 1.5f * dp, cy - hh), Size(3 * dp, hh * 2f), CornerRadius(2 * dp))
    }
}

/**
 * Carátula como disco: gira mientras suena (frena suave al pausar). Con el dedo se gira como un plato de DJ:
 * una vuelta completa mueve la canción unos segundos. Sin portada se dibuja un CD de los de antes.
 */
@Composable
fun DiscCover(
    thumb: String, playing: Boolean, posMs: Long, durMs: Long,
    onScrub: (Long) -> Unit, modifier: Modifier = Modifier,
) {
    val angle = remember { mutableFloatStateOf(0f) }
    val vel = remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var failed by remember(thumb) { mutableStateOf(false) }
    val playingNow by rememberUpdatedState(playing)
    val posNow by rememberUpdatedState(posMs)
    val durNow by rememberUpdatedState(durMs)
    val scrub by rememberUpdatedState(onScrub)

    LaunchedEffect(Unit) {
        var lastN = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            val n = androidx.compose.runtime.withFrameNanos { it }
            val dt = ((n - lastN) / 1e9f).coerceIn(0f, 0.1f)
            lastN = n
            if (!dragging) {
                val target = if (playingNow) 66f else 0f
                vel.floatValue += (target - vel.floatValue) * min(1f, dt * 2.0f)
                angle.floatValue = (angle.floatValue + vel.floatValue * dt) % 360f
            }
        }
    }

    Box(
        modifier
            .aspectRatio(1f)
            .pointerInput(Unit) {
                var lastA = 0f
                var lastT = 0L
                var scrubPos = 0f
                var lastSeek = 0L
                detectDragGestures(
                    onDragStart = { o ->
                        dragging = true
                        lastA = atan2(o.y - size.height / 2f, o.x - size.width / 2f)
                        lastT = System.nanoTime()
                        scrubPos = posNow.toFloat()
                    },
                    onDragEnd = { dragging = false; scrub(scrubPos.toLong()) },
                    onDragCancel = { dragging = false },
                ) { change, _ ->
                    change.consume()
                    val a = atan2(change.position.y - size.height / 2f, change.position.x - size.width / 2f)
                    var d = a - lastA
                    if (d > PI) d -= (2 * PI).toFloat()
                    if (d < -PI) d += (2 * PI).toFloat()
                    lastA = a
                    val deg = Math.toDegrees(d.toDouble()).toFloat()
                    angle.floatValue = (angle.floatValue + deg) % 360f
                    val nowT = System.nanoTime()
                    val dts = ((nowT - lastT) / 1e9f).coerceAtLeast(0.008f)
                    lastT = nowT
                    vel.floatValue = (deg / dts).coerceIn(-900f, 900f)
                    scrubPos = (scrubPos + deg / 360f * 2500f).coerceIn(0f, max(0L, durNow - 500L).toFloat())
                    if (nowT - lastSeek > 100_000_000L) { lastSeek = nowT; scrub(scrubPos.toLong()) }
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle.floatValue; compositingStrategy = CompositingStrategy.Offscreen }
                .clip(CircleShape)
                .drawWithContent {
                    drawContent()
                    drawCircle(Color.Black, radius = size.minDimension * 0.055f, blendMode = BlendMode.Clear)
                },
        ) {
            if (!failed) {
                val ctx = LocalContext.current
                AsyncImage(
                    model = coil.request.ImageRequest.Builder(ctx).data(thumb).crossfade(600).build(),
                    contentDescription = null, contentScale = ContentScale.Crop,
                    onError = { failed = true },
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.34f; scaleY = 1.34f },
                )
            } else {
                CdFace(Modifier.fillMaxSize())
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                Brush.sweepGradient(
                    listOf(
                        Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent,
                        Color.Transparent, Color.White.copy(alpha = 0.14f), Color.Transparent,
                    ),
                    center = c,
                ),
                radius = r, center = c,
            )
            drawCircle(Color.White.copy(alpha = 0.16f), radius = r * 0.20f, center = c, style = Stroke(width = r * 0.05f))
            drawCircle(Color.White.copy(alpha = 0.35f), radius = r * 0.095f, center = c, style = Stroke(width = 1.5f))
            drawCircle(Color.White.copy(alpha = 0.30f), radius = r - 1f, center = c, style = Stroke(width = 2f))
        }
    }
}

/** CD pequeño (mini reproductor, cola): portada redonda que gira mientras suena y se frena al pausar. */
@Composable
fun MiniDisc(thumb: String, playing: Boolean, modifier: Modifier = Modifier) {
    val angle = remember { mutableFloatStateOf(0f) }
    val vel = remember { mutableFloatStateOf(0f) }
    var failed by remember(thumb) { mutableStateOf(false) }
    val playingNow by rememberUpdatedState(playing)
    LaunchedEffect(Unit) {
        var lastN = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            val n = androidx.compose.runtime.withFrameNanos { it }
            val dt = ((n - lastN) / 1e9f).coerceIn(0f, 0.1f)
            lastN = n
            vel.floatValue += ((if (playingNow) 66f else 0f) - vel.floatValue) * min(1f, dt * 2.0f)
            angle.floatValue = (angle.floatValue + vel.floatValue * dt) % 360f
        }
    }
    Box(modifier.aspectRatio(1f)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle.floatValue; compositingStrategy = CompositingStrategy.Offscreen }
                .clip(CircleShape)
                .drawWithContent {
                    drawContent()
                    drawCircle(Color.Black, radius = size.minDimension * 0.07f, blendMode = BlendMode.Clear)
                },
        ) {
            if (!failed) {
                AsyncImage(
                    model = thumb, contentDescription = null, contentScale = ContentScale.Crop,
                    onError = { failed = true },
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.34f; scaleY = 1.34f },
                )
            } else {
                CdFace(Modifier.fillMaxSize())
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Color.White.copy(alpha = 0.18f), radius = r * 0.20f, center = c, style = Stroke(width = r * 0.06f))
            drawCircle(Color.White.copy(alpha = 0.30f), radius = r - 1f, center = c, style = Stroke(width = 1.5f))
        }
    }
}

/** CD de los de antes: plata con reflejos, surcos y anillo del centro. */
@Composable
private fun CdFace(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            Brush.sweepGradient(
                listOf(
                    Color(0xFFD9DDE6), Color(0xFFF4F6FA), Color(0xFFB5C0D8), Color(0xFFE9D7F2),
                    Color(0xFFCFE4EE), Color(0xFFF6F2EC), Color(0xFFB9B9C9), Color(0xFFD9DDE6),
                ),
                center = c,
            ),
            radius = r, center = c,
        )
        var rad = r * 0.30f
        while (rad < r * 0.97f) {
            drawCircle(Color.Black.copy(alpha = 0.06f), radius = rad, center = c, style = Stroke(width = 1f))
            rad += r * 0.035f
        }
        drawCircle(Color(0xFF1C1C22), radius = r * 0.30f, center = c)
        drawCircle(Color(0xFF3DDC84), radius = r * 0.26f, center = c, style = Stroke(width = r * 0.02f))
        drawCircle(Color(0xFF2A2A33), radius = r * 0.20f, center = c)
    }
}

/** Desliza a un lado = cambia de canción. `accept` decide si el gesto vale según dónde empezó. */
fun Modifier.skipSwipe(
    accept: (Offset) -> Boolean = { true },
    onDelta: (Float) -> Unit = {},
    onEnd: () -> Unit = {},
    onNext: () -> Unit,
    onPrev: () -> Unit,
): Modifier = this.composed {
    val a by rememberUpdatedState(accept)
    val d by rememberUpdatedState(onDelta)
    val e by rememberUpdatedState(onEnd)
    val n by rememberUpdatedState(onNext)
    val p by rememberUpdatedState(onPrev)
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!a(down.position)) return@awaitEachGesture
            var total = 0f
            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over -> change.consume(); total += over }
            if (slop != null) {
                horizontalDrag(slop.id) { change ->
                    total += change.positionChange().x
                    change.consume()
                    d(total)
                }
                if (total < -size.width * 0.2f) n() else if (total > size.width * 0.2f) p()
                e()
            }
        }
    }
}

/** Botón de luces: neutro → chimenea → fiesta → neutro. Pulsación larga = explicación (tooltip). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun LightsButton(mode: Int, onClick: () -> Unit) {
    val tint = when (mode) {
        1 -> Color(0xFFFF8A3D)
        2 -> Color(0xFFFF4FD8)
        else -> Color.White.copy(alpha = 0.65f)
    }
    var label by remember { mutableStateOf("") }
    var tip by remember { mutableStateOf(0) }
    LaunchedEffect(mode) {
        label = when (mode) { 1 -> "Chimenea"; 2 -> "Fiesta"; else -> "" }
        if (label.isNotEmpty()) { kotlinx.coroutines.delay(1600); label = "" }
    }
    LaunchedEffect(tip) {
        if (tip > 0) { kotlinx.coroutines.delay(2800); tip = 0 }
    }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        if (label.isNotEmpty()) {
            androidx.compose.material3.Text(label, color = tint, fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp))
        }
        Box(
            Modifier
                .height(40.dp).aspectRatio(1f)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .androidx_combined(onClick) {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    tip = tip + 1
                },
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            // Péndulo: la bola se mece de lado a lado solo cuando las luces están activas
            var swing by remember { mutableStateOf(0f) }
            LaunchedEffect(mode) {
                if (mode == 0) { swing = 0f } else {
                    val t0 = System.nanoTime()
                    while (true) {
                        androidx.compose.runtime.withFrameNanos { n ->
                            val t = (n - t0) / 1e9
                            swing = (kotlin.math.sin(t * 4.2) * 16.0).toFloat()
                        }
                    }
                }
            }
            androidx.compose.material3.Icon(
                androidx.compose.ui.res.painterResource(com.kjota.ritmo.R.drawable.ic_disco_ball),
                if (mode == 0) "Luces apagadas" else "Luces encendidas", tint = tint,
                modifier = Modifier.height(26.dp).aspectRatio(1f).graphicsLayer {
                    rotationZ = swing
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                },
            )
            if (tip > 0) {
                androidx.compose.ui.window.Popup(
                    alignment = androidx.compose.ui.Alignment.BottomEnd,
                    offset = androidx.compose.ui.unit.IntOffset(0, 120),
                ) {
                    Box(
                        Modifier
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            .background(Color(0xE61B0F18))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        androidx.compose.material3.Text(
                            "Luces del fondo (toca para cambiar):\nNeutro → Chimenea → Fiesta",
                            color = Color.White, fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.androidx_combined(onClick: () -> Unit, onLong: () -> Unit): Modifier =
    this.combinedClickable(onClick = onClick, onLongClick = onLong)
