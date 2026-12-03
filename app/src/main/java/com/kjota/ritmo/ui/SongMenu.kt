package com.kjota.ritmo.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kjota.ritmo.MainActivity
import com.kjota.ritmo.MainViewModel
import com.kjota.ritmo.data.Track
import com.kjota.ritmo.engine.YouTube
import kotlinx.coroutines.launch

private enum class Sub { ARTIST, ALBUM, CREDITS, SLEEP }

/**
 * Menú completo de una canción (como YouTube Music). Cada opción de "ir a…" abre su propia pantalla.
 * [queueIndex]: si la canción está en la cola, ofrece "Quitar de la fila" y "Reproducir a continuación" desde esa posición.
 */
@Composable
fun SongMenu(
    track: Track, vm: MainViewModel, onDismiss: () -> Unit, onPickPlaylist: (Track) -> Unit,
    queueIndex: Int? = null,
    extra: List<Pair<String, () -> Unit>> = emptyList(),
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lib by vm.lib.collectAsStateWithLifecycle()
    val prog by vm.downloading.collectAsStateWithLifecycle()
    val liked = lib.liked.any { it.id == track.id }
    val thumbed = lib.thumbs.any { it.id == track.id }
    val downloaded = lib.downloads.any { it.id == track.id }
    var sub by remember { mutableStateOf<Sub?>(null) }
    var albumName by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val tv = isTv(ctx)

    when (sub) {
        Sub.ARTIST -> { ArtistScreen(vm, track.mainArtist) { onDismiss() }; return }
        Sub.ALBUM -> { ArtistScreen(vm, track.mainArtist, openAlbum = albumName) { onDismiss() }; return }
        Sub.CREDITS -> { CreditsScreen(track, vm) { sub = null }; return }
        Sub.SLEEP -> { SleepDialog { sub = null; onDismiss() }; return }
        null -> {}
    }

    @Composable
    fun Tile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
        Column(modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
            Spacer(Modifier.height(6.dp))
            Text(label, fontSize = 12.sp, color = Color.White, textAlign = TextAlign.Center, maxLines = 2)
        }
    }

    @Composable
    fun Item(icon: ImageVector, label: String, tint: Color = Color.White, close: Boolean = true, onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .clickable { if (close) onDismiss(); onClick() }.padding(horizontal = 8.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(18.dp))
            Text(label, fontSize = 16.sp, color = Color.White)
        }
    }

    GlassDialog(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(track.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White)
                Text(track.artist + " • " + formatTime(track.durationSec), fontSize = 13.sp, color = Pal.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { vm.toggleLike(track) }) {
                Icon(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorita (agregar a Favoritas)", tint = if (liked) Pal.Pink else Color.White)
            }
            IconButton(onClick = { vm.toggleThumb(track) }) {
                Icon(Icons.Rounded.ThumbUp, "Me gusta (mejora tus recomendaciones)", tint = if (thumbed) Pal.Green else Color.White)
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Cerrar", tint = Color.White) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.15f)))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(Icons.Rounded.PlaylistPlay, "Reproducir a continuación", Modifier.weight(1f)) {
                    onDismiss(); if (queueIndex != null) vm.queueToNext(queueIndex) else vm.playNext(track)
                }
                Tile(Icons.Rounded.PlaylistAdd, "Guardar en una playlist", Modifier.weight(1f)) { onDismiss(); onPickPlaylist(track) }
                Tile(Icons.Rounded.Share, "Compartir", Modifier.weight(1f)) {
                    onDismiss()
                    val i = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${track.title} - ${track.artist}\nhttps://music.youtube.com/watch?v=${track.id}")
                    }
                    ctx.startActivity(Intent.createChooser(i, "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            Spacer(Modifier.height(6.dp))
            Item(Icons.Rounded.Radio, "Comenzar mix") { vm.playFromSearch(track) }
            if (queueIndex == null) Item(Icons.Rounded.QueueMusic, "Agregar a la fila") { vm.addToQueue(track) }
            Item(Icons.Rounded.Videocam, "Ver video") { vm.watchVideo(track) }
            if (downloaded) Item(Icons.Rounded.Delete, "Eliminar descarga") { vm.removeDownload(track) }
            else if (prog[track.id] == null && !tv) Item(Icons.Rounded.Download, "Descargar") { vm.askDownload(listOf(track)) }
            Item(Icons.Rounded.Album, if (busy) "Buscando álbum…" else "Ir al álbum", close = false) {
                if (busy) return@Item
                busy = true
                scope.launch {
                    val a = YouTube.songInfo(track.id)?.album
                    busy = false
                    if (a.isNullOrBlank()) vm.say("Esta canción no tiene álbum registrado")
                    else { albumName = a; sub = Sub.ALBUM }
                }
            }
            Item(Icons.Rounded.Person, "Ir al artista", close = false) { sub = Sub.ARTIST }
            Item(Icons.Rounded.Groups, "Ver créditos de la canción", close = false) { sub = Sub.CREDITS }
            if (!tv) Item(Icons.Rounded.PushPin, "Fijar en Accesos directos") { pinShortcut(ctx, track, vm) }
            Item(Icons.Rounded.Bedtime, "Temporizador de apagado", close = false) { sub = Sub.SLEEP }
            if (queueIndex != null && queueIndex != vm.queue.value.index) Item(Icons.Rounded.Close, "Quitar de la fila") { vm.removeFromQueue(queueIndex) }
            extra.forEach { (label, action) -> Item(Icons.Rounded.Delete, label) { action() } }
            Item(Icons.Rounded.Block, "No recomendar este artista") { vm.dislike(track) }
            Item(Icons.Rounded.Flag, "Denunciar") {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=" + track.id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    vm.say("Abre el video y usa ⋮ → Denunciar")
                } catch (_: Throwable) { vm.say("No pude abrir YouTube") }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Crea un acceso directo en la pantalla de inicio que reproduce esta canción. */
private fun pinShortcut(ctx: android.content.Context, t: Track, vm: MainViewModel) {
    try {
        if (!androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(ctx)) {
            vm.say("Tu launcher no permite fijar accesos directos"); return
        }
        val i = Intent(ctx, MainActivity::class.java).setAction("com.kjota.ritmo.PLAY")
            .putExtra("sc_id", t.id).putExtra("sc_title", t.title).putExtra("sc_artist", t.artist).putExtra("sc_dur", t.durationSec)
        val info = androidx.core.content.pm.ShortcutInfoCompat.Builder(ctx, "song_" + t.id)
            .setShortLabel(t.title.take(24)).setLongLabel(t.title)
            .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(ctx, ctx.applicationInfo.icon))
            .setIntent(i).build()
        androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(ctx, info, null)
    } catch (_: Throwable) { vm.say("No pude crear el acceso directo") }
}

/** Temporizador de apagado (mismo que el chip del reproductor). */
@Composable
fun SleepDialog(onClose: () -> Unit) {
    val st = com.kjota.ritmo.player.SleepTimer
    @Composable
    fun Row1(text: String, tint: Color = Color.White, onClick: () -> Unit) {
        Text(
            text, color = tint, fontSize = 16.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onClick(); onClose() }.padding(horizontal = 8.dp, vertical = 13.dp),
        )
    }
    GlassDialog(onClose) {
        Text("Temporizador de apagado", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text("La música se apaga sola con un fundido suave", color = Pal.Dim, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        listOf(15, 30, 45, 60, 90).forEach { m -> Row1("$m minutos") { st.startMinutes(m) } }
        Row1("Al terminar la canción") { st.endOfSong() }
        Row1("Desactivar", Pal.Green) { st.cancel() }
    }
}

/** Créditos y datos de la canción (álbum, artistas, sello, compositores…) leídos de YouTube. */
@Composable
fun CreditsScreen(track: Track, vm: MainViewModel, onClose: () -> Unit) {
    var info by remember { mutableStateOf<YouTube.SongInfo?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(track.id) { info = YouTube.songInfo(track.id); loading = false }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Pal.Ink).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Cerrar", tint = Color.White, modifier = Modifier.size(32.dp)) }
                Text("Créditos de la canción", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
                AsyncImage(
                    model = track.thumb, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(20.dp)),
                )
                Spacer(Modifier.height(14.dp))
                Text(track.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(track.artist, color = Pal.Dim, fontSize = 14.sp)
                Spacer(Modifier.height(16.dp))
                val i = info
                when {
                    loading -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Pal.Green) }
                    i == null -> Text("No pude leer los datos de esta canción. Revisa tu conexión.", color = Pal.Dim)
                    else -> {
                        @Composable
                        fun Block(title: String, rows: List<Pair<String, String?>>) {
                            val r = rows.filter { !it.second.isNullOrBlank() }
                            if (r.isEmpty()) return
                            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                r.forEach { (k, v) ->
                                    Column {
                                        Text(k, color = Pal.Dim, fontSize = 12.sp)
                                        Text(v ?: "", color = Color.White, fontSize = 15.sp)
                                    }
                                }
                            }
                        }
                        Block("Canción", listOf(
                            "Título" to i.title, "Artistas" to i.artists, "Álbum" to i.album,
                            "Año" to i.year, "Género" to i.genre, "Lanzamiento" to i.released,
                        ))
                        Block("Créditos", i.credits.map { it.first to it.second })
                        Block("Sello y derechos", listOf("Distribuido por" to i.label, "Derechos" to i.copyright))
                        Block("En YouTube", listOf(
                            "Canal" to i.channel, "Subido el" to i.uploadDate,
                            "Reproducciones" to i.views.takeIf { it > 0 }?.let { "%,d".format(it) },
                        ))
                        if (i.credits.isEmpty() && i.label == null) {
                            Spacer(Modifier.height(10.dp))
                            Text("YouTube no publica compositores ni productores para este video; solo los de canciones con versión oficial de estudio.", color = Pal.Dim, fontSize = 13.sp)
                        }
                    }
                }
                Spacer(Modifier.height(110.dp))
            }
        }
    }
}
