package com.kjota.ritmo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kjota.ritmo.MainViewModel
import com.kjota.ritmo.download.Downloads

/** Ventana emergente con el mismo estilo de vidrio de la app. */
@Composable
fun GlassDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(horizontal = 18.dp, vertical = 24.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .clip(shape)
                .background(Color(0xF2101520))
                .glass(shape, strength = 1.2f)
                .padding(20.dp),
            content = content,
        )
    }
}

@Composable
fun GlassPrimary(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(CircleShape).background(Pal.Green).clickable(onClick = onClick).padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
fun GlassGhost(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
}

@Composable
private fun Choice(
    title: String, sub: String, selected: Boolean, icon: ImageVector? = null,
    modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .clip(shape)
            .background(if (selected) Pal.Green.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.07f))
            .border(1.5.dp, if (selected) Pal.Green else Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) Pal.Green else Color.White, modifier = Modifier.size(26.dp))
            Box(Modifier.size(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            if (sub.isNotEmpty()) Text(sub, color = Color(0xB3FFFFFF), fontSize = 12.sp, lineHeight = 16.sp)
        }
        if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = Pal.Green, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun Section(n: Int, title: String, hint: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(Pal.Green), contentAlignment = Alignment.Center) {
            Text("$n", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Box(Modifier.size(10.dp))
        Column {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(hint, color = Color(0xB3FFFFFF), fontSize = 12.sp)
        }
    }
}

private enum class Dest { OFFLINE, LOCAL, BOTH }

/** Diálogo "Descargar": Audio/Video, Offline / Local / Ambos y, para Local, formato y calidad. */
@Composable
fun DownloadHost(vm: MainViewModel) {
    val thumbAsk by vm.thumbAsk.collectAsStateWithLifecycle()
    if (thumbAsk) {
        GlassDialog({ vm.answerThumbAsk(false) }) {
            Text("¿Descargar tus Me gusta?", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Box(Modifier.size(8.dp))
            Text(
                "Puedo guardar cada canción a la que le des 👍 en modo offline, dentro de la app, para que suene sin internet. " +
                    "Si prefieres no descargar, el 👍 solo ayudará a mejorar tus recomendaciones. " +
                    "Lo puedes cambiar cuando quieras en Ajustes.",
                color = Color(0xCCFFFFFF), fontSize = 14.sp, lineHeight = 20.sp,
            )
            Box(Modifier.size(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                GlassGhost("No, solo Me gusta") { vm.answerThumbAsk(false) }
                Box(Modifier.size(8.dp))
                GlassPrimary("Sí, descargar") { vm.answerThumbAsk(true) }
            }
        }
    }
    val ask by vm.downloadAsk.collectAsStateWithLifecycle()
    val a = ask ?: return
    val n = a.tracks.size
    var step by remember(a) { mutableStateOf(0) }
    var dest by remember(a) { mutableStateOf(Dest.OFFLINE) }
    var video by remember(a) { mutableStateOf(a.video) }
    var fmt by remember(a) { mutableStateOf(if (a.video) "mp4" else "mp3") }
    var q by remember(a) { mutableStateOf(0) }

    val audioFmts = listOf(
        Triple("mp3", "MP3", "Suena en cualquier aparato"),
        Triple("m4a", "M4A (AAC)", "Buena calidad y liviano"),
        Triple("opus", "Opus", "Muy eficiente, calidad original de YouTube"),
        Triple("wav", "WAV", "Sin comprimir, archivo muy pesado"),
        Triple("flac", "FLAC", "Sin pérdida, más liviano que WAV"),
    )
    val videoFmts = listOf(
        Triple("mp4", "MP4", "El más compatible (WhatsApp, galería, TV)"),
        Triple("mkv", "MKV", "Contenedor flexible, buena calidad"),
        Triple("webm", "WebM", "Formato de YouTube"),
    )
    val audioQ = listOf(0 to "Mejor calidad", 320 to "320 kbps (alta)", 192 to "192 kbps (media)", 128 to "128 kbps (ahorra espacio)")
    val videoQ = listOf(0 to "Mejor disponible", 1080 to "1080p (Full HD)", 720 to "720p (HD)", 480 to "480p", 360 to "360p (ahorra espacio)")

    fun go(local: Boolean, offline: Boolean) {
        vm.startDownload(a.tracks, Downloads.Opts(offline, local, video, fmt, if (local) q else -1))
        vm.cancelDownloadAsk()
    }

    val what = if (n > 1) "$n canciones" else "1 canción"
    GlassDialog({ vm.cancelDownloadAsk() }) {
        Text(if (step == 0) "Descargar" else "Descarga local", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text(
            if (step == 0) what else "$what · ${if (video) "Video" else "Audio"} · ${if (dest == Dest.BOTH) "Ambos" else "Local"}",
            color = Pal.Dim, fontSize = 13.sp,
        )
        Box(Modifier.size(12.dp))
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (step == 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("Audio", "Solo música", !video, Icons.Rounded.MusicNote, Modifier.weight(1f)) { video = false; fmt = "mp3"; q = 0 }
                    Choice("Video", "Con imagen", video, Icons.Rounded.Videocam, Modifier.weight(1f)) { video = true; fmt = "mp4"; q = 0 }
                }
                Choice(
                    "Offline", "Dentro de la app, privada: ningún explorador de archivos la ve. Suena y se ve sin conexión.",
                    dest == Dest.OFFLINE, Icons.Rounded.OfflinePin,
                ) { dest = Dest.OFFLINE }
                Choice(
                    "Local", "Archivo normal en ${if (video) "Películas/Ritmo" else "Música/Ritmo"} para pasar o compartir. No suena sin conexión dentro de la app.",
                    dest == Dest.LOCAL, Icons.Rounded.FolderOpen,
                ) { dest = Dest.LOCAL }
                Choice(
                    "Ambos", "Offline y Local a la vez (ocupa el espacio dos veces).",
                    dest == Dest.BOTH, Icons.Rounded.ContentCopy,
                ) { dest = Dest.BOTH }
            } else {
                Section(1, "Formato del archivo", "Elige el tipo de archivo que se va a guardar")
                for ((k, l, d) in if (video) videoFmts else audioFmts) Choice(l, d, fmt == k) { fmt = k }
                Box(Modifier.size(6.dp))
                Section(2, if (video) "Calidad de imagen" else "Calidad de sonido", "Más calidad = archivo más pesado")
                for ((k, l) in if (video) videoQ else audioQ) Choice(l, "", q == k) { q = k }
            }
        }
        Box(Modifier.size(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            GlassGhost(if (step == 1) "Atrás" else "Cancelar") { if (step == 1) step = 0 else vm.cancelDownloadAsk() }
            Box(Modifier.size(8.dp))
            if (step == 0) {
                GlassPrimary(if (dest == Dest.OFFLINE) "Descargar" else "Siguiente") {
                    if (dest == Dest.OFFLINE) go(local = false, offline = true) else step = 1
                }
            } else {
                GlassPrimary("Descargar") { go(local = true, offline = dest == Dest.BOTH) }
            }
        }
    }
}

/** Reemplazo de AlertDialog de Material: misma firma básica, pero con el estilo de vidrio de la app. */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = Color.Unspecified,
) {
    GlassDialog(onDismissRequest) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
            if (icon != null) { icon(); Box(Modifier.size(8.dp)) }
            if (title != null) {
                androidx.compose.material3.ProvideTextStyle(androidx.compose.ui.text.TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold)) { title() }
                Box(Modifier.size(10.dp))
            }
            if (text != null) {
                Box(Modifier.weight(1f, fill = false)) {
                    androidx.compose.material3.ProvideTextStyle(androidx.compose.ui.text.TextStyle(fontSize = 15.sp)) { text() }
                }
            }
            Box(Modifier.size(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                dismissButton?.invoke()
                Box(Modifier.size(6.dp))
                confirmButton()
            }
        }
    }
}

/** Reemplazo de DropdownMenu de Material con esquinas redondeadas y borde de vidrio. */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        containerColor = Color(0xF2101520),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        content = content,
    )
}
