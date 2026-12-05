package com.kjota.ritmo.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.kjota.ritmo.data.Track
import com.kjota.ritmo.engine.Translation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Botones flotantes de la letra a pantalla completa: Compartir y Traducir. */
/** Color con el que se "pinta" la letra al cantarse (karaoke). Se cambia en Ajustes → Letra o con el círculo del panel. */
object LyricStyle {
    val names = listOf("Amarillo", "Verde", "Rosa", "Celeste", "Naranja", "Blanco")
    val colors = listOf(
        Color(0xFFFFD60A), Color(0xFF30E070), Color(0xFFFF6FD8),
        Color(0xFF4FC3F7), Color(0xFFFF9F43), Color(0xFFFFFFFF),
    )
    var idx by androidx.compose.runtime.mutableIntStateOf(0)
    fun load(ctx: android.content.Context) {
        idx = com.kjota.ritmo.data.Prefs.getLong(ctx, "lyric_color", 0L).toInt().coerceIn(0, colors.size - 1)
    }
    fun set(ctx: android.content.Context, i: Int) {
        idx = i.coerceIn(0, colors.size - 1)
        com.kjota.ritmo.data.Prefs.putLong(ctx, "lyric_color", idx.toLong())
    }
}

@Composable
fun LyricsActionPills(trLabel: String, busy: Boolean, onShare: () -> Unit, onTranslate: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
        Pill(Icons.Rounded.Share, "Compartir", onShare)
        Pill(Icons.Rounded.Translate, if (busy) "Traduciendo…" else trLabel, onTranslate)
    }
}

@Composable
private fun Pill(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xCC2A1A26))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Text("  $text", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

private val swatches = listOf(
    Color(0xFF5A0E48), Color(0xFFE05BB5), Color(0xFFFFFFFF), Color(0xFF111111),
    Color(0xFF1B4D40), Color(0xFF1E3F91), Color(0xFFCC5B50), Color(0xFFBDF0AB),
)

private fun isLight(c: Color) = (0.299f * c.red + 0.587f * c.green + 0.114f * c.blue) > 0.62f

/**
 * Compartir letra como en YouTube Music: 1) elige hasta 6 líneas, 2) tarjeta con portada + color y se comparte como imagen.
 */
@Composable
fun LyricsShareFlow(track: Track, lines: List<String>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) }
    val picked = remember { mutableStateListOf<Int>() }
    var palette by remember { mutableStateOf(CoverPalette.fallback) }
    LaunchedEffect(track.id) { palette = CoverPalette.colors(ctx, track.thumbHq) }
    val bgBase = remember(palette) { androidx.compose.ui.graphics.lerp(palette.first(), Color.Black, 0.55f) }
    var swatch by remember { mutableStateOf(-1) } // -1 = color de la portada
    val layer = rememberGraphicsLayer()
    var sharing by remember { mutableStateOf(false) }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgBase, Color(0xFF0E070C))))
            .clickable(enabled = false) { },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step == 1) {
                    IconButton(onClick = { step = 0 }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás", tint = Color.White) }
                } else Spacer(Modifier.size(12.dp))
                Text(
                    if (step == 0) "Selecciona la letra" else "Comparte la letra",
                    color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Cerrar", tint = Color.White, modifier = Modifier.size(30.dp)) }
            }

            if (step == 0) {
                Text(
                    "Toca hasta 6 líneas para la tarjeta", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 12.dp)) {
                    itemsIndexed(lines) { i, l ->
                        if (l.isBlank()) return@itemsIndexed
                        val sel = i in picked
                        Text(
                            l, color = if (sel) Color.White else Color.White.copy(alpha = 0.55f),
                            fontSize = 20.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (sel) Color.White.copy(alpha = 0.28f) else Color.Transparent)
                                .clickable { if (sel) picked.remove(i) else if (picked.size < 6) picked.add(i) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().padding(bottom = 16.dp, top = 8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Siguiente", color = if (picked.isEmpty()) Color(0xFF777777) else Color.Black, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFF1F1F1))
                            .clickable(enabled = picked.isNotEmpty()) { step = 1 }
                            .padding(horizontal = 44.dp, vertical = 16.dp),
                    )
                }
            } else {
                val cardBg = if (swatch < 0) bgBase.copy(alpha = 1f) else swatches[swatch]
                val light = isLight(cardBg)
                val fg = if (light) Color(0xFF111111) else Color.White
                val dim = fg.copy(alpha = 0.65f)
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.fillMaxWidth()
                            .drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            }
                            .clip(RoundedCornerShape(24.dp))
                            .background(cardBg)
                            .padding(22.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(
                                model = coil.request.ImageRequest.Builder(ctx).data(track.thumbHq).allowHardware(false).build(),
                                contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(78.dp).clip(RoundedCornerShape(10.dp)),
                            )
                            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                                Text(track.title, color = fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, color = dim, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(vertical = 16.dp).height(1.dp).background(fg.copy(alpha = 0.18f)))
                        picked.sorted().forEach { i ->
                            Text(lines[i], color = fg, fontSize = 24.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(vertical = 4.dp))
                        }
                        Spacer(Modifier.height(18.dp))
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(com.kjota.ritmo.R.drawable.ritmo_logo_share),
                            contentDescription = "Ritmo",
                            modifier = Modifier.height(44.dp),
                        )
                    }
                }
                LazyRow(
                    Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                ) {
                    itemsIndexed(listOf(bgBase) + swatches) { k, c ->
                        val idx = k - 1
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(c)
                                .then(if (swatch == idx) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
                                .clickable { swatch = idx },
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().padding(bottom = 16.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (sharing) "Preparando…" else "Compartir", color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFF1F1F1))
                            .clickable(enabled = !sharing) {
                                sharing = true
                                scope.launch {
                                    try {
                                        val bmp: Bitmap = layer.toImageBitmap().asAndroidBitmap()
                                        val f = withContext(Dispatchers.IO) {
                                            val d = File(ctx.cacheDir, "share").also { it.mkdirs() }
                                            d.listFiles()?.forEach { it.delete() }
                                            File(d, "letra-ritmo.png").also { out -> out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                                        }
                                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                                        val i = Intent(Intent.ACTION_SEND).setType("image/png")
                                            .putExtra(Intent.EXTRA_STREAM, uri)
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        ctx.startActivity(Intent.createChooser(i, "Compartir letra").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    } catch (_: Throwable) {
                                        android.widget.Toast.makeText(ctx, "No se pudo crear la imagen", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                    sharing = false
                                }
                            }
                            .padding(horizontal = 44.dp, vertical = 16.dp),
                    )
                }
            }
        }
    }
}
