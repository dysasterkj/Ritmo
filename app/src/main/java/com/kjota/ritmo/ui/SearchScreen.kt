package com.kjota.ritmo.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.rounded.History
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import com.kjota.ritmo.engine.Suggest
import kotlinx.coroutines.delay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kjota.ritmo.MainViewModel
import com.kjota.ritmo.data.Track

internal data class Genre(val name: String, val query: String, val color: Color)

internal val genres = listOf(
    Genre("Pop", "pop hits", Pal.Pink),
    Genre("Reguetón", "reguetón", Pal.Orange),
    Genre("Rock", "rock", Color(0xFFE5484D)),
    Genre("Hip hop", "hip hop rap", Pal.Violet),
    Genre("Lo-fi", "lo-fi beats", Pal.Mint),
    Genre("Baladas", "baladas románticas", Color(0xFFE879F9)),
    Genre("Cumbia", "cumbia", Pal.Green),
    Genre("Electrónica", "electronic dance music", Pal.Blue),
    Genre("Salsa", "salsa clásicos", Color(0xFFF5B83D)),
    Genre("Jazz", "jazz relax", Color(0xFF8D6E63)),
    Genre("Clásica", "música clásica", Color(0xFF64B5F6)),
    Genre("Indie", "indie alternativo", Color(0xFF81C784)),
)

@Composable
fun SearchScreen(
    vm: MainViewModel,
    currentId: String?,
    onPickPlaylist: (Track) -> Unit,
) {
    val st by vm.search.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf(st.query) }
    var typing by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    val focus = LocalFocusManager.current
    val history by com.kjota.ritmo.data.SearchHistory.state.collectAsStateWithLifecycle()
    val q = text.trim().lowercase()
    val queriesAll by com.kjota.ritmo.data.SearchHistory.queries.collectAsStateWithLifecycle()
    val qHist = if (typing && q.isNotEmpty()) queriesAll.filter { it.lowercase().contains(q) && it.lowercase() != q }.take(6) else queriesAll.take(6)
    val recents = if (typing && q.isNotEmpty()) history.filter { (it.title + " " + it.artist).lowercase().contains(q) } else history
    val showRecents = typing || (!st.loading && !st.done && st.error == null)
    LaunchedEffect(text, typing) {
        if (!typing || text.isBlank()) { suggestions = emptyList(); return@LaunchedEffect }
        delay(180)
        suggestions = Suggest.forQuery(text)
    }

    LazyColumn(
        modifier = Modifier.statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { ScreenTitle("Buscar") }
        item {
            GlassSearchField(
                value = text,
                onValueChange = { text = it; typing = true },
                onSearch = { typing = false; com.kjota.ritmo.data.SearchHistory.pushQuery(text); vm.search(text); focus.clearFocus() },
                onClear = { text = ""; typing = false; vm.clearSearch() },
            )
        }

        if (showRecents && (recents.isNotEmpty() || qHist.isNotEmpty())) {
            item(key = "recent_h") {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Búsquedas recientes", fontSize = 16.sp, color = Pal.Dim, modifier = Modifier.weight(1f))
                    Text("Borrar todo", color = Pal.Dim, fontSize = 13.sp,
                        modifier = Modifier.clickable { com.kjota.ritmo.data.SearchHistory.clear() }.padding(6.dp))
                }
            }
            if (recents.isNotEmpty()) item(key = "recent_row") {
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(recents.size, key = { recents[it].id }) { n ->
                        val t = recents[n]
                        Column(
                            Modifier.width(132.dp).clickable { focus.clearFocus(); typing = false; vm.playFromSearch(t) },
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(132.dp).clip(RoundedCornerShape(12.dp))) {
                                coil.compose.AsyncImage(
                                    model = t.thumbHq, contentDescription = null,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.34f; scaleY = 1.34f },
                                )
                            }
                            Text(t.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            itemsIndexed(qHist, key = { _, q -> "q_" + q }) { _, qs ->
                SuggestionRow(
                    qs,
                    onPick = { text = qs; typing = false; com.kjota.ritmo.data.SearchHistory.pushQuery(qs); vm.search(qs); focus.clearFocus() },
                    onFill = { text = qs; typing = true },
                    icon = Icons.Rounded.History,
                )
            }
        }

        when {
            typing && suggestions.isNotEmpty() -> {
                itemsIndexed(suggestions) { _, sug ->
                    SuggestionRow(
                        sug,
                        onPick = { text = sug; typing = false; com.kjota.ritmo.data.SearchHistory.pushQuery(sug); vm.search(sug); focus.clearFocus() },
                        onFill = { text = sug },
                    )
                }
            }

            st.loading -> item { Loader() }

            st.done && st.results.isNotEmpty() -> {
                itemsIndexed(st.results, key = { _, t -> t.id }) { i, t ->
                    VideoCard(
                        t, vm, onClick = { vm.playFromSearch(t) }, onPickPlaylist = onPickPlaylist,
                        isCurrent = t.id == currentId,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
            }

            st.error != null -> item {
                Text(st.error!!, color = Pal.Dim, modifier = Modifier.padding(vertical = 24.dp))
            }

            else -> {
                item {
                    Text("Explorar todo", fontWeight = FontWeight.Bold, fontSize = 18.sp,
                        color = Color.White, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                }
                genres.chunked(2).forEach { pair ->
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { g ->
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(84.dp)
                                        .glass(RoundedCornerShape(18.dp), tint = g.color, strength = 2.2f)
                                        .clickable { text = g.name; typing = false; vm.search(g.query) }
                                        .padding(14.dp),
                                ) {
                                    Text(g.name, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GlassSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(30.dp), strength = 1.3f)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = Pal.Dim)
        Box(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 12.dp)) {
            if (value.isEmpty()) {
                Text("¿Qué quieres escuchar?", color = Pal.Dim, fontSize = 16.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                cursorBrush = SolidColor(Pal.Green),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            IconButton(onClick = onClear) { Icon(Icons.Rounded.Clear, "Borrar", tint = Pal.Dim) }
        }
    }
}

@Composable
internal fun SuggestionRow(text: String, onPick: () -> Unit, onFill: () -> Unit, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.Search) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onPick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Pal.Dim, modifier = Modifier.padding(horizontal = 10.dp).size(22.dp))
        Text(text, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1)
        IconButton(onClick = onFill) {
            Icon(Icons.Rounded.NorthWest, "Usar este texto", tint = Pal.Dim)
        }
    }
}
