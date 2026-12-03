package com.kjota.ritmo.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kjota.ritmo.data.Profiles

private val ICONS: List<Pair<String, ImageVector>> = listOf(
    "headphones" to Icons.Rounded.Headphones, "note" to Icons.Rounded.MusicNote, "star" to Icons.Rounded.Star,
    "heart" to Icons.Rounded.Favorite, "bolt" to Icons.Rounded.Bolt, "fire" to Icons.Rounded.LocalFireDepartment,
    "pets" to Icons.Rounded.Pets, "game" to Icons.Rounded.SportsEsports, "cake" to Icons.Rounded.Cake,
    "car" to Icons.Rounded.DirectionsCar, "smile" to Icons.Rounded.EmojiEmotions, "face" to Icons.Rounded.Face,
    "rocket" to Icons.Rounded.RocketLaunch, "moon" to Icons.Rounded.NightsStay, "mic" to Icons.Rounded.Mic,
    "disc" to Icons.Rounded.Album,
)
private val SYMBOLS = listOf("😎", "🔥", "🎸", "🚀", "🦊", "🐶", "🐱", "🎧", "🌙", "💜", "⭐", "🎤", "🏆", "👑", "★", "♪", "☾", "⚡")

/** Círculo del perfil sin estado: letra, foto, ícono o símbolo. */
@Composable
fun AvatarView(name: String, spec: String, bmp: Bitmap?, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(Pal.Green, Pal.Violet))),
        contentAlignment = Alignment.Center,
    ) {
        when {
            spec == "photo" && bmp != null ->
                Image(bmp.asImageBitmap(), name, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
            spec.startsWith("icon:") -> {
                val ic = ICONS.firstOrNull { it.first == spec.removePrefix("icon:") }?.second
                if (ic != null) Icon(ic, name, tint = Color.White, modifier = Modifier.size(size * 0.58f))
                else Text(name.trim().take(1).uppercase(), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.44f).sp)
            }
            spec.startsWith("sym:") -> Text(spec.removePrefix("sym:"), color = Color.White, fontSize = (size.value * 0.5f).sp)
            else -> Text(name.trim().take(1).uppercase(), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.44f).sp)
        }
    }
}

/** Círculo del perfil guardado. [version] cambia para recargar la foto. */
@Composable
fun ProfileFace(p: Profiles.P, size: Dp, version: Int = 0, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val spec = Profiles.avatarSpec(ctx, p.id)
    val stamp = Profiles.avatarFile(ctx, p.id).lastModified()
    val bmp = remember(p.id, version, spec, stamp) { Profiles.avatarBitmap(ctx, p.id) }
    AvatarView(p.name, spec, bmp, size, modifier)
}

/**
 * Diálogo para crear o editar un perfil: nombre + cómo se ve (letra, foto, ícono o símbolo).
 * [profileId] es null al crear. Devuelve nombre, forma elegida y la foto nueva (si eligió una).
 */
@Composable
fun ProfileDialog(
    title: String,
    confirmText: String,
    profileId: String?,
    initName: String,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onConfirm: (name: String, spec: String, photo: Uri?) -> Unit,
) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(initName) }
    var spec by remember { mutableStateOf(if (profileId != null) Profiles.avatarSpec(ctx, profileId) else "letter") }
    var picked by remember { mutableStateOf<Uri?>(null) }
    val existing = remember { profileId?.let { Profiles.avatarBitmap(ctx, it) } }
    val pickedBmp = remember(picked) {
        picked?.let { u ->
            try {
                ctx.contentResolver.openInputStream(u)?.use {
                    val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                    android.graphics.BitmapFactory.decodeStream(it, null, o)
                }
            } catch (_: Throwable) { null }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) { picked = u; spec = "photo" }
    }
    val bmp = pickedBmp ?: existing

    @Composable
    fun Opt(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
        Box(
            Modifier.size(46.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .then(if (selected) Modifier.border(2.dp, Pal.Green, CircleShape) else Modifier)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { content() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AvatarView(name.ifBlank { "?" }, spec, bmp, 84.dp)
                OutlinedTextField(value = name, onValueChange = { name = it.take(20) }, singleLine = true, label = { Text("Nombre") })
                Text("Cómo se ve", color = Pal.Dim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Opt(spec == "letter", { spec = "letter" }) {
                        Text(name.trim().take(1).uppercase().ifEmpty { "A" }, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    }
                    Opt(spec == "photo", { launcher.launch("image/*") }) {
                        Text("📷", fontSize = 20.sp)
                    }
                    Text(
                        if (bmp != null) "Foto: toca para cambiarla" else "Foto: toca para elegir",
                        color = Pal.Dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp).align(Alignment.CenterVertically),
                    )
                }
                Text("Íconos", color = Pal.Dim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
                ICONS.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { (k, ic) ->
                            Opt(spec == "icon:$k", { spec = "icon:$k" }) { Icon(ic, k, tint = Color.White, modifier = Modifier.size(26.dp)) }
                        }
                    }
                }
                Text("Símbolos", color = Pal.Dim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
                SYMBOLS.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { sy -> Opt(spec == "sym:$sy", { spec = "sym:$sy" }) { Text(sy, fontSize = 22.sp, color = Color.White) } }
                    }
                }
                if (onDelete != null) {
                    Text("Eliminar perfil", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onDelete() }.padding(6.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(name, if (spec == "photo" && bmp == null) "letter" else spec, picked) }) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
