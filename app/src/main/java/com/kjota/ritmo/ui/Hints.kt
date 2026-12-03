package com.kjota.ritmo.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import kotlinx.coroutines.delay

/**
 * Tooltips para todos los iconos: estas versiones de IconButton e Icon reemplazan a las de Material (mismo paquete, sin importarlas).
 * Al dejar presionado un botón aparece una etiqueta con su descripción (la `contentDescription` del icono que lleva dentro).
 */
internal class HintHolder { var text: String? = null }
internal val LocalHint = compositionLocalOf<HintHolder?> { null }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val holder = remember { HintHolder() }
    var show by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val up = with(LocalDensity.current) { 46.dp.roundToPx() }
    LaunchedEffect(show) { if (show) { delay(1700); show = false } }
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = {
                    if (!holder.text.isNullOrBlank()) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        show = true
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.38f),
            LocalHint provides holder,
        ) { content() }
        if (show) {
            Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, -up)) {
                Text(
                    holder.text ?: "",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xF0151A22))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val h = LocalHint.current
    SideEffect { if (h != null && !contentDescription.isNullOrBlank()) h.text = contentDescription }
    androidx.compose.material3.Icon(imageVector, contentDescription, modifier, tint)
}

@Composable
fun Icon(
    bitmap: ImageBitmap,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val h = LocalHint.current
    SideEffect { if (h != null && !contentDescription.isNullOrBlank()) h.text = contentDescription }
    androidx.compose.material3.Icon(bitmap, contentDescription, modifier, tint)
}

@Composable
fun Icon(
    painter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val h = LocalHint.current
    SideEffect { if (h != null && !contentDescription.isNullOrBlank()) h.text = contentDescription }
    androidx.compose.material3.Icon(painter, contentDescription, modifier, tint)
}

/** Etiqueta flotante global (para botones que no son IconButton): se muestra con `Tip.show` y la pinta [TipHost]. */
object Tip {
    val text = androidx.compose.runtime.mutableStateOf<String?>(null)
    fun show(t: String) { text.value = t }
}

@Composable
fun TipHost() {
    val t = Tip.text.value
    LaunchedEffect(t) { if (t != null) { delay(1700); if (Tip.text.value == t) Tip.text.value = null } }
    Box(Modifier.androidx_fill().androidx_navPad(), contentAlignment = Alignment.BottomCenter) {
        if (t != null) {
            Text(
                t, color = Color.White, fontSize = 13.sp,
                modifier = Modifier
                    .padding(bottom = 150.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xF0151A22))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

private fun Modifier.androidx_fill(): Modifier = this.then(Modifier.fillMaxSize())
private fun Modifier.androidx_navPad(): Modifier = this.then(Modifier.navigationBarsPadding())

/** Como clickable, pero al dejar presionado muestra [tip] (qué hace el botón). */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tipClickable(tip: String, onClick: () -> Unit): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    this.combinedClickable(
        onClick = onClick,
        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Tip.show(tip) },
    )
}
