package com.kjota.ritmo.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val SLOGANS = listOf(
    "¡Dale RITMO a tu vida!",
    "Tu música, tu fiesta",
    "Sube el volumen, sube el ánimo",
    "Que no pare la música",
    "Hoy se baila",
)
private val PARTY = listOf(Color(0xFFFF2D95), Color(0xFF00E5FF), Color(0xFFFFD60A), Color(0xFF7C4DFF), Color(0xFF30D158), Color(0xFFFF6B1A))

/** Logo al centro con efecto de discoteca (rayos, reflectores, confeti) unos segundos; se cierra solo o al tocar. */
@Composable
fun PartyOverlay(seconds: Int = 5, onDismiss: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val slogan = remember { SLOGANS.random() }
    val pop = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    val confetti = remember { List(70) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), 0.2f + Random.nextFloat() * 0.6f, Random.nextFloat(), Random.nextInt(PARTY.size).toFloat()) } }
    var now by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        fade.animateTo(1f, tween(300))
        pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(Unit) {
        val t0 = System.nanoTime()
        while (true) androidx.compose.runtime.withFrameNanos { now = it - t0 }
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(seconds * 1000L)
        fade.animateTo(0f, tween(450))
        onDismiss()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val t = now / 1e9f
        Box(
            Modifier
                .fillMaxSize()
                .alpha(fade.value)
                .background(Color(0xE6050309))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                // Rayos giratorios desde arriba (reflectores)
                for (k in 0 until 6) {
                    val ox = if (k % 2 == 0) w * 0.1f else w * 0.9f
                    val base = (if (k % 2 == 0) 90f else 90f) + (k / 2 - 1) * 14f
                    val sw = sin(t * (1.1f + k * 0.17f) + k) * 38f
                    val ang = (base + sw * (if (k % 2 == 0) 1f else -1f)) * PI.toFloat() / 180f
                    val len = h * 1.3f
                    val spread = 0.11f
                    val p = Path().apply {
                        moveTo(ox, -20f)
                        lineTo(ox + cos(ang - spread) * len, -20f + sin(ang - spread) * len)
                        lineTo(ox + cos(ang + spread) * len, -20f + sin(ang + spread) * len)
                        close()
                    }
                    val c = PARTY[k % PARTY.size]
                    drawPath(p, Brush.linearGradient(listOf(c.copy(alpha = 0.55f), Color.Transparent), Offset(ox, 0f), Offset(ox + cos(ang) * len, sin(ang) * len)), blendMode = BlendMode.Plus)
                }
                // Reflectores desde abajo
                for (k in 0 until 3) {
                    val ox = w * (0.2f + 0.3f * k)
                    val ang = (-90f + sin(t * 1.4f + k * 2f) * 30f) * PI.toFloat() / 180f
                    val len = h * 0.9f
                    val p = Path().apply {
                        moveTo(ox, h + 20f)
                        lineTo(ox + cos(ang - 0.08f) * len, h + 20f + sin(ang - 0.08f) * len)
                        lineTo(ox + cos(ang + 0.08f) * len, h + 20f + sin(ang + 0.08f) * len)
                        close()
                    }
                    drawPath(p, Brush.linearGradient(listOf(PARTY[(k + 3) % PARTY.size].copy(alpha = 0.4f), Color.Transparent), Offset(ox, h), Offset(ox, h - len)), blendMode = BlendMode.Plus)
                }
                // Confeti y destellos que caen
                confetti.forEach { c ->
                    val y = ((c[1] + t * c[2] * 0.25f) % 1f) * (h + 40f) - 20f
                    val x = (c[0] * w + sin(t * 2f + c[3] * 6f) * 18f)
                    val col = PARTY[c[4].toInt()]
                    val tw = (0.5f + 0.5f * sin(t * 6f + c[3] * 10f)).coerceIn(0.2f, 1f)
                    drawCircle(col.copy(alpha = tw), radius = 3f + c[3] * 5f, center = Offset(x, y))
                }
                // Destello central pulsante
                val pulse = 0.5f + 0.5f * sin(t * 5f)
                drawCircle(
                    Brush.radialGradient(listOf(PARTY[((t * 2).toInt()) % PARTY.size].copy(alpha = 0.35f + 0.2f * pulse), Color.Transparent), Offset(w / 2, h / 2), w * 0.7f),
                    radius = w * 0.7f, center = Offset(w / 2, h / 2), blendMode = BlendMode.Plus,
                )
            }
            Column(Modifier.align(Alignment.Center).padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(
                    model = "file:///android_asset/ritmo_logo.gif",
                    contentDescription = "Ritmo",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(724f / 241f)
                        .graphicsLayer {
                            val s = 0.2f + 0.8f * pop.value + 0.03f * sin(t * 6f)
                            scaleX = s; scaleY = s
                            rotationZ = (1f - pop.value) * -14f + sin(t * 3f) * 1.5f
                        },
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    slogan,
                    color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        alpha = pop.value.coerceIn(0f, 1f)
                        translationY = (1f - pop.value) * 40f
                    },
                )
            }
        }
    }
}
