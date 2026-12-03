package com.kjota.ritmo.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.kjota.ritmo.data.Profiles

/** Círculo del perfil: su foto, o la inicial sobre degradado. [version] cambia para recargar la foto. */
@Composable
fun ProfileFace(p: Profiles.P, size: Dp, version: Int = 0, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp = remember(p.id, version) { Profiles.avatarBitmap(ctx, p.id) }
    Box(
        modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(Pal.Green, Pal.Violet))),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) Image(bmp.asImageBitmap(), p.name, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        else Text(p.name.trim().take(1).uppercase(), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.44f).sp)
    }
}
