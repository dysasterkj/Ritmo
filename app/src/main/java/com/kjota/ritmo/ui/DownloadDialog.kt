package com.kjota.ritmo.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kjota.ritmo.MainViewModel
import com.kjota.ritmo.download.Downloads

private enum class Dest { OFFLINE, LOCAL, BOTH }

@Composable
private fun Opt(title: String, sub: String, selected: Boolean, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    androidx.compose.foundation.layout.Box(
        modifier
            .clip(shape)
            .clickable { onClick() }
            .then(
                Modifier.androidxBorder(if (selected) Color(0xFF1ED760) else Color(0x33FFFFFF), shape)
            )
            .padding(12.dp)
    ) {
        Column {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            if (sub.isNotEmpty()) Text(sub, color = Color(0xB3FFFFFF), fontSize = 12.sp)
        }
    }
}

private fun Modifier.androidxBorder(c: Color, shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.then(Modifier.androidxBorderImpl(c, shape))

private fun Modifier.androidxBorderImpl(c: Color, shape: androidx.compose.ui.graphics.Shape): Modifier =
    androidx.compose.foundation.border(BorderStroke(1.5.dp, c), shape)

/** Diálogo "¿Cómo descargar?": Offline / Local / Ambos y, para Local, formato y calidad. */
@Composable
fun DownloadHost(vm: MainViewModel) {
    val ask by vm.downloadAsk.collectAsStateWithLifecycle()
    val a = ask ?: return
    val n = a.tracks.size
    var step by remember(a) { mutableStateOf(0) }
    var dest by remember(a) { mutableStateOf(Dest.OFFLINE) }
    var video by remember(a) { mutableStateOf(a.video) }
    var fmt by remember(a) { mutableStateOf(if (a.video) "mp4" else "mp3") }
    var q by remember(a) { mutableStateOf(0) }

    val audioFmts = listOf("mp3" to "MP3", "m4a" to "M4A (AAC)", "opus" to "Opus", "wav" to "WAV (sin pérdida)", "flac" to "FLAC (sin pérdida)")
    val videoFmts = listOf("mp4" to "MP4", "mkv" to "MKV", "webm" to "WebM")
    val audioQ = listOf(0 to "Mejor calidad", 320 to "320 kbps", 192 to "192 kbps", 128 to "128 kbps")
    val videoQ = listOf(0 to "Mejor disponible", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p")

    fun go(local: Boolean, offline: Boolean) {
        val o = Downloads.Opts(offline, local, video, fmt, if (local) q else -1)
        vm.startDownload(a.tracks, o)
        vm.cancelDownloadAsk()
    }

    val what = if (n > 1) "$n canciones" else "esta canción"
    AlertDialog(
        onDismissRequest = { vm.cancelDownloadAsk() },
        containerColor = Color(0xFF14181F),
        title = { Text(if (step == 0) "Descargar $what" else "Formato y calidad", color = Color.White) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Opt("Audio", "Solo música", !video, Modifier.weight(1f)) { video = false; fmt = "mp3"; q = 0 }
                        Opt("Video", "Con imagen", video, Modifier.weight(1f)) { video = true; fmt = "mp4"; q = 0 }
                    }
                    Opt("Offline", "Guardada dentro de la app, ningún explorador puede abrirla. Suena sin conexión.", dest == Dest.OFFLINE) { dest = Dest.OFFLINE }
                    Opt("Local", "Archivo normal para pasar o compartir (${if (video) "Películas/Ritmo" else "Música/Ritmo"}). No suena sin conexión dentro de la app.", dest == Dest.LOCAL) { dest = Dest.LOCAL }
                    Opt("Ambos", "Offline y Local (ocupa el espacio dos veces).", dest == Dest.BOTH) { dest = Dest.BOTH }
                } else {
                    Text("Formato", color = Color(0xB3FFFFFF), fontSize = 12.sp)
                    for ((k, l) in if (video) videoFmts else audioFmts) Opt(l, "", fmt == k) { fmt = k }
                    Spacer(Modifier.height(4.dp))
                    Text("Calidad", color = Color(0xB3FFFFFF), fontSize = 12.sp)
                    for ((k, l) in if (video) videoQ else audioQ) Opt(l, "", q == k) { q = k }
                }
            }
        },
        confirmButton = {
            if (step == 0) {
                TextButton(onClick = {
                    when (dest) {
                        Dest.OFFLINE -> go(local = false, offline = true)
                        else -> step = 1
                    }
                }) { Text(if (dest == Dest.OFFLINE) "Descargar" else "Siguiente", color = Color(0xFF1ED760)) }
            } else {
                TextButton(onClick = { go(local = true, offline = dest == Dest.BOTH) }) { Text("Descargar", color = Color(0xFF1ED760)) }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (step == 1) step = 0 else vm.cancelDownloadAsk() }) {
                Text(if (step == 1) "Atrás" else "Cancelar", color = Color.White)
            }
        },
    )
}
