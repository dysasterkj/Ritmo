package com.kjota.ritmo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kjota.ritmo.MainViewModel
import com.kjota.ritmo.data.Track
import com.kjota.ritmo.moodChips
import com.kjota.ritmo.update.Updater
import java.util.Calendar

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 12 -> "Buenos días"
        h < 20 -> "Buenas tardes"
        else -> "Buenas noches"
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenCollection: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onPickPlaylist: (Track) -> Unit = {},
) {
    val now by vm.now.collectAsStateWithLifecycle()
    val lib by vm.lib.collectAsStateWithLifecycle()
    val tasteRev by com.kjota.ritmo.data.Taste.rev.collectAsStateWithLifecycle()
    val recent = remember(lib.recent, tasteRev) { lib.recent.filter { !com.kjota.ritmo.data.Taste.isBlocked(it) } }
    val shelves by vm.shelves.collectAsStateWithLifecycle()
    val loading by vm.shelvesLoading.collectAsStateWithLifecycle()
    val mood by vm.mood.collectAsStateWithLifecycle()
    val upd by Updater.state.collectAsStateWithLifecycle()
    val customMoods by vm.customMoods.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val homeScope = rememberCoroutineScope()
    var moodDialog by remember { mutableStateOf(false) }
    var moodDelete by remember { mutableStateOf<Int?>(null) }
    val pickMood: (Int) -> Unit = { i -> vm.setMood(i); homeScope.launch { listState.animateScrollToItem(0) } }

    // El indicador de carga solo sale cuando TÚ deslizas para recargar (no al abrir la app).
    var manualRefresh by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(loading) { if (!loading) manualRefresh = false }
    val refreshing = manualRefresh && loading
    val pullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    val pullPx = with(androidx.compose.ui.platform.LocalDensity.current) { 84.dp.toPx() }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { manualRefresh = true; vm.loadShelves(force = true) },
        state = pullState,
        modifier = Modifier.statusBarsPadding(),
        indicator = {
            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().height(84.dp),
                contentAlignment = Alignment.Center,
            ) {
                val a = if (refreshing) 1f else pullState.distanceFraction.coerceIn(0f, 1f)
                if (refreshing) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = Pal.Green, strokeWidth = 3.dp, modifier = Modifier.size(34.dp),
                    )
                } else if (pullState.distanceFraction > 0.02f) {
                    androidx.compose.material3.CircularProgressIndicator(
                        progress = { pullState.distanceFraction.coerceIn(0f, 1f) },
                        color = Pal.Green, strokeWidth = 3.dp, modifier = Modifier.size(34.dp).graphicsLayer { alpha = a },
                    )
                }
            }
        },
    ) {
    var party by remember { mutableStateOf(false) }
    if (party) PartyOverlay { party = false }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().graphicsLayer {
            translationY = (if (refreshing) 1f else pullState.distanceFraction.coerceIn(0f, 1.2f)) * pullPx
        },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Logo animado (GIF) como en YouTube Music
                coil.compose.AsyncImage(
                    model = "file:///android_asset/ritmo_logo.gif",
                    contentDescription = "Ritmo",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.height(46.dp).aspectRatio(724f / 241f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { party = true; vm.playRandom() },
                )
                Box(Modifier.weight(1f))
                IconButton(onClick = { vm.setCarMode(true) }) {
                    Icon(Icons.Rounded.DirectionsCar, "Modo auto", tint = Color.White)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, "Ajustes", tint = Color.White)
                }
                ProfileAvatar(onManage = onOpenSettings)
            }
        }

        upd.release?.let { rel ->
            item(key = "update") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .glass(RoundedCornerShape(18.dp), tint = Pal.Green, strength = 1.6f)
                        .tvClickable(RoundedCornerShape(18.dp)) { onOpenSettings() }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Nueva versión ${rel.tag}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Toca para actualizar desde Ajustes", color = Pal.Dim, fontSize = 12.5.sp)
                    }
                    Icon(Icons.Rounded.Download, "Actualizar", tint = Pal.Green)
                }
            }
        }

        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 8.dp),
            ) {
                // El estado de ánimo activo pasa al primer lugar; al quitarlo vuelve a su sitio.
                val allMoods = (moodChips + customMoods.map { it.name }).withIndex().toList()
                val ordered = allMoods.filter { it.index == mood } + allMoods.filter { it.index != mood }
                itemsIndexed(ordered, key = { _, m -> m.index }) { _, (i, name) ->
                    val sel = mood == i
                    Text(
                        name,
                        color = if (sel) Color(0xFF00210B) else Color.White,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .then(if (sel) Modifier.background(Pal.Green) else Modifier.glass(RoundedCornerShape(50), strength = 0.9f))
                            .combinedClickable(
                                onClick = { vm.setMood(i) },
                                onLongClick = { if (i >= moodChips.size) moodDelete = i },
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                item {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .glass(RoundedCornerShape(50), strength = 0.9f)
                            .tvClickable(RoundedCornerShape(50)) { moodDialog = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, "Crear estado de ánimo", tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(" Crear", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                    }
                }
            }
        }

        // Accesos rápidos estilo Spotify
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile(
                        "Favoritas", Modifier.weight(1f), onClick = { onOpenCollection("liked") },
                        leading = { GradientIcon(listOf(Pal.Violet, Pal.Blue), Icons.Rounded.Favorite, Modifier.size(56.dp), 0) },
                    )
                    QuickTile(
                        "Descargadas", Modifier.weight(1f), onClick = { onOpenCollection("downloads") },
                        leading = { GradientIcon(listOf(Pal.Green, Pal.Mint), Icons.Rounded.Download, Modifier.size(56.dp), 0) },
                    )
                }
                recent.take(4).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { t ->
                            QuickTile(
                                t.title, Modifier.weight(1f),
                                onClick = { vm.play(recent, recent.indexOf(t), radio = true) },
                                leading = { Cover(t.thumb, Modifier.size(56.dp), 0) },
                            )
                        }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }

        val thumbsList = lib.thumbs.filter { !com.kjota.ritmo.data.Taste.isBlocked(it) }
        if (thumbsList.isNotEmpty()) {
            item(key = "thumbs") { ShelfRow("Te gustaron", thumbsList, vm, now.track?.id, onPickPlaylist) { i -> vm.play(thumbsList, i, radio = true) } }
        }

        if (recent.size > 4) {
            item { ShelfRow("Escuchado hace poco", recent, vm, now.track?.id, onPickPlaylist) { i -> vm.play(recent, i) } }
        }

        shelves.firstOrNull { !it.title.startsWith("Ranking") && it.title != "Nuevos lanzamientos" }?.let { first ->
            item(key = "hero") { MixHero(first.tracks) { vm.play(first.tracks.shuffled(), 0, radio = true) } }
        }

        item(key = "moods") {
            val tiles = (1..6).map { it to moodChips[it] } + customMoods.mapIndexed { k, m -> (moodChips.size + k) to m.name }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Estados de ánimo y momentos")
                (tiles.map<Pair<Int, String>, Pair<Int, String>?> { it } + listOf<Pair<Int, String>?>(null)).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { t ->
                            if (t == null) {
                                QuickTile(
                                    "Crear el tuyo", Modifier.weight(1f), onClick = { moodDialog = true },
                                    leading = { GradientIcon(listOf(Pal.Green, Pal.Violet), Icons.Rounded.Add, Modifier.size(56.dp), 0) },
                                )
                            } else {
                                val (i, name) = t
                                val icon = when (i) {
                                    1 -> Icons.Rounded.Bolt; 2 -> Icons.Rounded.Spa; 3 -> Icons.Rounded.FitnessCenter
                                    4 -> Icons.Rounded.Celebration; 5 -> Icons.Rounded.Favorite; 6 -> Icons.Rounded.DirectionsCar
                                    else -> Icons.Rounded.EmojiEmotions
                                }
                                val cols = if (i % 2 == 0) listOf(Pal.Violet, Pal.Blue) else listOf(Pal.Green, Pal.Mint)
                                QuickTile(
                                    name, Modifier.weight(1f), onClick = { pickMood(i) },
                                    leading = { GradientIcon(cols, icon, Modifier.size(56.dp), 0) },
                                )
                            }
                        }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }

        shelves.forEachIndexed { idx, shelf ->
            item(key = "${shelf.title}#$idx") {
                if (shelf.title.startsWith("Ranking")) {
                    RankingRow(shelf.title, shelf.tracks, now.track?.id) { i -> vm.play(shelf.tracks, i) }
                } else {
                    ShelfRow(shelf.title, shelf.tracks, vm, now.track?.id, onPickPlaylist) { i -> vm.play(shelf.tracks, i) }
                }
            }
        }

        if (loading && shelves.isEmpty()) item { Loader() }

        if (!loading && shelves.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sin conexión por ahora", fontWeight = FontWeight.Bold, color = Color.White)
                    Text(
                        "Tus canciones descargadas siguen disponibles en Biblioteca. Toca aquí para reintentar.",
                        color = Pal.Dim, fontSize = 14.sp,
                        modifier = Modifier.clickable { vm.loadShelves(force = true) },
                    )
                }
            }
        }
    }
    }
    if (moodDialog) {
        var mName by remember { mutableStateOf("") }
        var mDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { moodDialog = false },
            title = { Text("Crear estado de ánimo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedTextField(
                        value = mName, onValueChange = { mName = it.take(24) }, singleLine = true,
                        label = { Text("Nombre") }, placeholder = { Text("Ej.: Bienvenido, Feliz, Alegre") },
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = mDesc, onValueChange = { mDesc = it.take(60) }, singleLine = true,
                        label = { Text("Qué música (opcional)") }, placeholder = { Text("Ej.: canciones alegres para bailar") },
                    )
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    enabled = mName.isNotBlank(),
                    onClick = { vm.addMood(mName, mDesc); moodDialog = false; homeScope.launch { listState.animateScrollToItem(0) } },
                ) { Text("Crear") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { moodDialog = false }) { Text("Cancelar") } },
        )
    }
    moodDelete?.let { di ->
        AlertDialog(
            onDismissRequest = { moodDelete = null },
            title = { Text("Borrar “${customMoods.getOrNull(di - moodChips.size)?.name ?: ""}”") },
            text = { Text("Se quita de tus estados de ánimo.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.removeMood(di); moodDelete = null }) { Text("Borrar") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { moodDelete = null }) { Text("Cancelar") } },
        )
    }
}

/** Avatar del perfil activo (inicial del nombre). Al tocar: cambiar de perfil rápido. */
@Composable
private fun ProfileAvatar(onManage: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val profiles = remember { com.kjota.ritmo.data.Profiles.list(ctx) }
    val curId = com.kjota.ritmo.data.Profiles.currentId(ctx)
    val cur = profiles.firstOrNull { it.id == curId } ?: profiles.first()
    var open by remember { mutableStateOf(false) }
    Box {
        ProfileFace(cur, 36.dp, modifier = Modifier.padding(start = 4.dp, end = 2.dp).clickable { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            profiles.forEach { p ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(if (p.id == curId) "✓  ${p.name}" else p.name) },
                    onClick = { open = false; if (p.id != curId) com.kjota.ritmo.data.Profiles.switchTo(ctx, p.id) },
                )
            }
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Administrar perfiles") },
                onClick = { open = false; onManage() },
            )
        }
    }
}

/** Ranking numerado en columnas de 4, como YouTube Music. */
@Composable
private fun RankingRow(title: String, tracks: List<Track>, currentId: String?, onPlay: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(tracks.chunked(4).withIndex().toList()) { (ci, col) ->
                Column(Modifier.width(300.dp)) {
                    col.forEachIndexed { j, t ->
                        val idx = ci * 4 + j
                        Row(
                            Modifier.fillMaxWidth()
                                .tvClickable(RoundedCornerShape(10.dp)) { onPlay(idx) }
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${idx + 1}", modifier = Modifier.width(30.dp),
                                color = if (idx < 3) Pal.Green else Pal.Dim, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
                            )
                            Cover(t.thumb, Modifier.size(48.dp), 8)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(
                                    t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold, color = if (t.id == currentId) Pal.Green else Color.White,
                                )
                                Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Pal.Dim)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MixHero(tracks: List<Track>, onPlay: () -> Unit) {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val name = when { h < 12 -> "mañana"; h < 20 -> "tarde"; else -> "noche" }
    Box(
        Modifier
            .fillMaxWidth()
            .height(168.dp)
            .glass(RoundedCornerShape(26.dp), strength = 1.4f),
    ) {
        val covers = tracks.take(3)
        covers.forEachIndexed { i, t ->
            Cover(
                t.thumb,
                Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = (-(2 - i) * 46 + 10).dp, y = (i * 12 - 10).dp)
                    .size(116.dp)
                    .graphicsLayer { rotationZ = (i - 1) * 7f },
                18,
            )
        }
        Column(Modifier.padding(18.dp).fillMaxWidth(0.55f)) {
            Text("MIX DE HOY", color = Pal.Green, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 1.2.sp)
            Text("Tu mix de la $name", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 25.sp)
            Text("Para escuchar sin pensar", color = Pal.Dim, fontSize = 12.5.sp)
        }
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp)
                .size(48.dp)
                .clip(CircleShape)
                .background(Pal.Green)
                .tipClickable("Reproducir mix", onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, "Reproducir mix", tint = Color(0xFF00210B), modifier = Modifier.size(30.dp))
        }
    }
}

@Composable
private fun QuickTile(
    title: String,
    modifier: Modifier,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .glass(RoundedCornerShape(14.dp))
            .tvClickable(RoundedCornerShape(14.dp), onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Text(
            title,
            modifier = Modifier.padding(horizontal = 10.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = Color.White,
        )
    }
}

@Composable
private fun ShelfRow(
    title: String,
    tracks: List<Track>,
    vm: MainViewModel,
    currentId: String?,
    onPickPlaylist: (Track) -> Unit,
    onPlay: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(tracks, key = { _, t -> t.id }) { i, t ->
                VideoCard(
                    t, vm, onClick = { onPlay(i) }, onPickPlaylist = onPickPlaylist,
                    isCurrent = t.id == currentId, modifier = Modifier.width(250.dp),
                )
            }
        }
    }
}
