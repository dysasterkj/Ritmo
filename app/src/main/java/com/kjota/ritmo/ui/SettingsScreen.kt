package com.kjota.ritmo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kjota.ritmo.MainViewModel
import com.kjota.ritmo.data.Library
import com.kjota.ritmo.engine.Engine
import com.kjota.ritmo.update.Updater
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.platform.LocalContext

@Composable
fun SettingsScreen(vm: MainViewModel, onOpenEq: () -> Unit) {
    val version by Engine.version.collectAsStateWithLifecycle()
    val lib by vm.lib.collectAsStateWithLifecycle()
    val mixOn by vm.mixOn.collectAsStateWithLifecycle()
    val carOn by vm.carMode.collectAsStateWithLifecycle()
    val autoDlOn by vm.autoDl.collectAsStateWithLifecycle()
    val mixSec by vm.mixSec.collectAsStateWithLifecycle()
    val curve by vm.mixCurve.collectAsStateWithLifecycle()
    val eqOn by vm.eqOn.collectAsStateWithLifecycle()
    val vh by vm.videoHeight.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val upd by Updater.state.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenTitle("Ajustes")

        SettingsCard(
            "Actualizaciones",
            "Versión instalada: " + (upd.installed.ifEmpty { "…" }),
        ) {
            val rel = upd.release
            when {
                upd.downloading -> {
                    Text("Descargando… ${upd.progress} %", color = Color.White, fontWeight = FontWeight.SemiBold)
                    LinearProgressIndicator(
                        progress = { upd.progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = Pal.Green,
                        trackColor = Color.White.copy(alpha = 0.18f),
                    )
                }
                rel != null -> {
                    Text(
                        "Hay una versión nueva: ${rel.tag}" +
                            (if (rel.sizeBytes > 0) " (${formatSize(rel.sizeBytes)})" else ""),
                        color = Color.White, fontWeight = FontWeight.SemiBold,
                    )
                    if (upd.downloaded) {
                        GreenPill("Instalar ${rel.tag}") { Updater.install(ctx) }
                    } else {
                        GreenPill("Descargar e instalar") { Updater.downloadAsync(ctx) }
                    }
                }
                else -> GreenPill(if (upd.checking) "Buscando…" else "Buscar actualizaciones") {
                    if (!upd.checking) Updater.checkAsync(ctx, manual = true)
                }
            }
            upd.message?.let { Text(it, color = Pal.Dim, fontSize = 13.sp) }
        }

        SettingsCard(
            "Modo auto",
            "Pantalla horizontal con botones grandes, dividida con Waze al lado (como Android Auto).",
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Activar modo auto", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Switch(checked = carOn, onCheckedChange = { vm.setCarMode(it) }, colors = switchColors())
            }
            Text(
                "Para que se divida sola y abra Waze al lado, activa \"Ritmo: pantalla dividida\" en Accesibilidad (una sola vez).",
                color = Pal.Dim, fontSize = 13.sp,
            )
            GreenPill("Abrir Accesibilidad") {
                ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }

        SettingsCard("Descarga automática", "Guarda tus favoritas y lo último que escuchas (solo con Wi-Fi, hasta 150 canciones) para que suenen al instante.") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Descargar automáticamente", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Switch(checked = autoDlOn, onCheckedChange = { vm.setAutoDl(it) }, colors = switchColors())
            }
        }

        if (!isTv(androidx.compose.ui.platform.LocalContext.current)) SettingsCard("Mix DJ", "Las canciones se mezclan solas, sin cortes.") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Activar Mix DJ", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Switch(checked = mixOn, onCheckedChange = { vm.setMix(it) }, colors = switchColors())
            }
            Label("Duración de la mezcla")
            ChipRow(listOf("5 s", "8 s", "12 s", "16 s"), listOf(5, 8, 12, 16).indexOf(mixSec)) {
                vm.setMixSeconds(listOf(5, 8, 12, 16)[it])
            }
            Label("Curva")
            ChipRow(listOf("Suave", "Corte rápido", "Lineal", "Limpia"), curve) { vm.setMixCurve(it) }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            var beat by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.kjota.ritmo.data.Prefs.getLong(ctx, "mix_beat", 1L) == 1L) }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Igualar el ritmo (BPM)", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("La canción que entra se ajusta un poco al tempo de la que sale.", color = Pal.Dim, fontSize = 12.sp)
                }
                Switch(checked = beat, onCheckedChange = { beat = it; com.kjota.ritmo.data.Prefs.putLong(ctx, "mix_beat", if (it) 1L else 0L) }, colors = switchColors())
            }
        }

        if (!isTv(androidx.compose.ui.platform.LocalContext.current)) SettingsCard("Audio", "Siempre la mejor calidad que entrega YouTube.") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .tvClickable(RoundedCornerShape(16.dp)) { onOpenEq() }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Ecualizador", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(if (eqOn) "Activado" else "Apagado", color = if (eqOn) Pal.Green else Pal.Dim, fontSize = 13.sp)
            }
        }

        run {
            val pctx = androidx.compose.ui.platform.LocalContext.current
            var refresh by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
            val plist = androidx.compose.runtime.remember(refresh) { com.kjota.ritmo.data.Profiles.list(pctx) }
            var addOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            var newName by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
            val curId = com.kjota.ritmo.data.Profiles.currentId(pctx)
            SettingsCard("Perfiles", "Cada perfil tiene sus propias favoritas, recientes y gustos. Sin cuenta ni contraseña. Al cambiar, la app se reinicia.") {
                var avV by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
                var editing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.kjota.ritmo.data.Profiles.P?>(null) }
                var editName by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
                val photo = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.GetContent(),
                ) { uri -> val e = editing; if (uri != null && e != null) { com.kjota.ritmo.data.Profiles.setAvatar(pctx, e.id, uri); avV++ } }
                plist.forEach { p ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        ProfileFace(p, 44.dp, avV)
                        Text(
                            p.name + if (p.id == curId) "  ✓ activo" else "",
                            color = Color.White, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f).padding(start = 12.dp)
                                .clickable { com.kjota.ritmo.data.Profiles.switchTo(pctx, p.id) },
                        )
                        Text("Editar", color = Pal.Green, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                            modifier = Modifier.clickable { editName = p.name; editing = p }.padding(8.dp))
                    }
                }
                editing?.let { e ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { editing = null },
                        title = { Text("Editar perfil") },
                        text = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                ProfileFace(e, 84.dp, avV)
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text("Cambiar foto", color = Pal.Green, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { photo.launch("image/*") }.padding(6.dp))
                                    Text("Quitar foto", color = Pal.Dim, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { com.kjota.ritmo.data.Profiles.removeAvatar(pctx, e.id); avV++ }.padding(6.dp))
                                }
                                androidx.compose.material3.OutlinedTextField(
                                    value = editName, onValueChange = { editName = it.take(20) }, singleLine = true, label = { Text("Nombre") },
                                )
                                if (e.id != "p0" && e.id != curId) {
                                    Text("Eliminar perfil", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            com.kjota.ritmo.data.Profiles.delete(pctx, e.id); editing = null; refresh++
                                        }.padding(6.dp))
                                }
                            }
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                com.kjota.ritmo.data.Profiles.rename(pctx, e.id, editName); editing = null; refresh++
                            }) { Text("Guardar") }
                        },
                        dismissButton = { androidx.compose.material3.TextButton(onClick = { editing = null }) { Text("Cerrar") } },
                    )
                }
                Text(
                    "Nuevo perfil",
                    color = Color(0xFF00210B), fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).background(Pal.Green)
                        .tvClickable(RoundedCornerShape(50)) { newName = ""; addOpen = true }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
            if (addOpen) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { addOpen = false },
                    title = { Text("Nuevo perfil") },
                    text = {
                        androidx.compose.material3.OutlinedTextField(
                            value = newName, onValueChange = { newName = it.take(20) }, singleLine = true,
                            placeholder = { Text("Nombre") },
                        )
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            val p = com.kjota.ritmo.data.Profiles.add(pctx, newName)
                            addOpen = false
                            com.kjota.ritmo.data.Profiles.switchTo(pctx, p.id)
                        }) { Text("Crear y cambiar") }
                    },
                    dismissButton = { androidx.compose.material3.TextButton(onClick = { addOpen = false }) { Text("Cancelar") } },
                )
            }
        }

        run {
            val bctx = androidx.compose.ui.platform.LocalContext.current
            var restoreAsk by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
            var lastBackup by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.kjota.ritmo.data.Backup.lastInfo(bctx)) }
            var bmsg by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
            val save = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
            ) { uri ->
                if (uri != null) {
                    bmsg = try {
                        bctx.contentResolver.openOutputStream(uri)?.use { it.write(com.kjota.ritmo.data.Backup.build(bctx).toByteArray()) }
                        val (where, folder) = com.kjota.ritmo.data.Backup.describe(bctx, uri)
                        com.kjota.ritmo.data.Backup.markSaved(bctx, where, folder)
                        lastBackup = com.kjota.ritmo.data.Backup.lastInfo(bctx)
                        "Respaldo guardado"
                    } catch (_: Throwable) { "No se pudo guardar" }
                }
            }
            val pick = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri != null) {
                    val txt = try { bctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } } catch (_: Throwable) { null }
                    if (txt != null && txt.contains("\"app\"")) restoreAsk = txt else bmsg = "Ese archivo no es un respaldo de Ritmo"
                }
            }
            SettingsCard("Respaldo", "Guarda tus favoritas, playlists, gustos y ajustes en un archivo. Tú eliges dónde: correo, Drive o el teléfono. No incluye el audio descargado.") {
                GreenPill("Enviar por correo / Drive") {
                    try {
                        val f = com.kjota.ritmo.data.Backup.toCacheFile(bctx)
                        val uri = androidx.core.content.FileProvider.getUriForFile(bctx, "${bctx.packageName}.fileprovider", f)
                        val i = android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("application/json")
                            .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            .putExtra(android.content.Intent.EXTRA_SUBJECT, "Respaldo de Ritmo")
                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        bctx.startActivity(android.content.Intent.createChooser(i, "Enviar respaldo").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        com.kjota.ritmo.data.Backup.markSaved(bctx, "Enviado por correo / Drive (${f.name})")
                        lastBackup = com.kjota.ritmo.data.Backup.lastInfo(bctx)
                    } catch (_: Throwable) { bmsg = "No se pudo preparar el respaldo" }
                }
                Spacer(Modifier.height(8.dp))
                GreenPill("Guardar en el teléfono") { save.launch(com.kjota.ritmo.data.Backup.suggestedName()) }
                Spacer(Modifier.height(8.dp))
                GreenPill("Restaurar desde archivo") { pick.launch(arrayOf("application/json", "*/*")) }
                Text(
                    lastBackup?.let { "Último respaldo: $it" } ?: "Último respaldo: todavía no has guardado ninguno",
                    color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
                )
                if (com.kjota.ritmo.data.Backup.lastFolder(bctx) != null && lastBackup != null) {
                    GreenPill("Abrir carpeta del respaldo") {
                        if (!com.kjota.ritmo.data.PublicFiles.openFolder(bctx, com.kjota.ritmo.data.Backup.lastFolder(bctx)!!)) bmsg = "No pude abrir la carpeta"
                    }
                }
                if (bmsg.isNotEmpty()) Text(bmsg, color = Pal.Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
            restoreAsk?.let { txt ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { restoreAsk = null },
                    title = { Text("Restaurar respaldo") },
                    text = { Text("Reemplaza tus favoritas, playlists, gustos y ajustes de este perfil por los del archivo. La app se reinicia.") },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            restoreAsk = null
                            if (com.kjota.ritmo.data.Backup.restore(bctx, txt)) com.kjota.ritmo.data.Profiles.restart(bctx)
                            else bmsg = "El respaldo está dañado"
                        }) { Text("Restaurar") }
                    },
                    dismissButton = { androidx.compose.material3.TextButton(onClick = { restoreAsk = null }) { Text("Cancelar") } },
                )
            }
        }

        SettingsCard("Video", "Calidad máxima al ver videos. Si va entrecortado, baja la calidad.") {
            ChipRow(listOf("360p", "480p", "720p", "1080p"), listOf(360, 480, 720, 1080).indexOf(vh)) {
                vm.setVideoHeight(listOf(360, 480, 720, 1080)[it])
            }
        }

        SettingsCard("Motor de YouTube", "yt-dlp: ${version ?: "iniciando…"} · ruta rápida: ${com.kjota.ritmo.engine.InnerTube.status}") {
            Text(
                "Si las búsquedas, los videos o la reproducción fallan, actualiza el motor: YouTube cambia seguido.",
                color = Pal.Dim, fontSize = 13.sp,
            )
            Text(
                "Actualizar motor ahora",
                color = Color(0xFF00210B), fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Pal.Green)
                    .tvClickable(RoundedCornerShape(50)) { vm.updateEngine() }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

        val words by com.kjota.ritmo.data.Taste.wordsText.collectAsStateWithLifecycle()
        val disliked by com.kjota.ritmo.data.Taste.dislikedCount.collectAsStateWithLifecycle()
        SettingsCard(
            "Filtro de contenido",
            "Palabras que no quieres en las sugerencias (separadas por coma). No afecta lo que buscas tú. Con 👎 también se bloquea al artista.",
        ) {
            androidx.compose.material3.OutlinedTextField(
                value = words,
                onValueChange = { com.kjota.ritmo.data.Taste.setWords(it) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
            )
            Spacer(Modifier.height(8.dp))
            Text("Canciones con 👎: $disliked", color = Pal.Dim, fontSize = 13.sp)
            var showList by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(showList) { if (showList) com.kjota.ritmo.data.Taste.fillMissing() }
            val rev by com.kjota.ritmo.data.Taste.rev.collectAsStateWithLifecycle()
            if (disliked > 0) {
                Text(
                    if (showList) "Ocultar lista" else "Ver cuáles son",
                    color = Pal.Green, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { showList = !showList }.padding(vertical = 4.dp),
                )
            }
            if (showList) {
                val items = androidx.compose.runtime.remember(rev, disliked) { com.kjota.ritmo.data.Taste.dislikedList() }
                items.forEach { d ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(d.title.ifEmpty { "Canción (${d.id})" }, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (d.artist.isNotEmpty()) Text(d.artist, color = Pal.Dim, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        Text(
                            "Quitar 👎", color = Pal.Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { com.kjota.ritmo.data.Taste.undislike(d.id) }.padding(8.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Borrar los 👎",
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable { com.kjota.ritmo.data.Taste.clearDislikes() }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

        run {
            val sctx = androidx.compose.ui.platform.LocalContext.current
            val used = Library.usedBytes()
            val stat = android.os.StatFs(sctx.filesDir.path)
            val total = stat.totalBytes
            val free = stat.availableBytes
            var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            SettingsCard("Almacenamiento", "${lib.downloads.size} canciones descargadas · ${formatSize(used)}") {
                val appFrac = (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                val othersFrac = ((total - free - used).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                Row(
                    Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)),
                ) {
                    if (appFrac > 0f) Box(Modifier.weight(appFrac.coerceAtLeast(0.01f)).fillMaxSize().background(Pal.Green))
                    if (othersFrac > 0f) Box(Modifier.weight(othersFrac).fillMaxSize().background(Color.White.copy(alpha = 0.35f)))
                    Box(Modifier.weight((1f - appFrac - othersFrac).coerceAtLeast(0.001f)).fillMaxSize())
                }
                Text("Ritmo: ${formatSize(used)} · Otros: ${formatSize((total - free - used).coerceAtLeast(0))} · Libre: ${formatSize(free)} de ${formatSize(total)}", color = Pal.Dim, fontSize = 12.sp)
                Text("Carpeta: ${Library.musicDir().absolutePath}\n(es privada de la app: no se ve en el explorador de archivos; desinstalar Ritmo la borra)", color = Pal.Dim, fontSize = 12.sp)
                val vids by vm.videoDone.collectAsStateWithLifecycle()
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                var smsg by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
                var exporting by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                Text("Videos descargados: ${vids.size} (se guardan en Películas/Ritmo, visibles en tu galería y explorador).", color = Pal.Dim, fontSize = 12.sp)
                GreenPill("Abrir carpeta de videos") {
                    if (!com.kjota.ritmo.data.PublicFiles.openFolder(sctx, com.kjota.ritmo.data.PublicFiles.VIDEO)) smsg = "No pude abrir la carpeta"
                }
                GreenPill(if (exporting) "Copiando…" else "Copiar canciones a Música/Ritmo") {
                    if (!exporting) {
                        exporting = true
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            var n = 0
                            val done = com.kjota.ritmo.data.PublicFiles.exportedIds(sctx)
                            for (t in lib.downloads) {
                                if (t.id in done) continue
                                val f = Library.localFile(t.id) ?: continue
                                if (com.kjota.ritmo.data.PublicFiles.save(
                                        sctx, f, com.kjota.ritmo.data.PublicFiles.safeName(t.title) + "." + f.extension,
                                        com.kjota.ritmo.data.PublicFiles.mimeAudio(f.extension), video = false,
                                    )
                                ) { com.kjota.ritmo.data.PublicFiles.markExported(sctx, t.id); n++ }
                            }
                            smsg = if (n > 0) "Copiadas $n canciones a Música/Ritmo" else "No hay canciones nuevas por copiar"
                            exporting = false
                        }
                    }
                }
                GreenPill("Abrir carpeta de música") {
                    if (!com.kjota.ritmo.data.PublicFiles.openFolder(sctx, com.kjota.ritmo.data.PublicFiles.MUSIC)) smsg = "No pude abrir la carpeta (copia canciones primero)"
                }
                if (smsg.isNotEmpty()) Text(smsg, color = Color.White, fontSize = 13.sp)
                if (lib.downloads.isNotEmpty()) {
                    Text(
                        if (open) "Ocultar canciones guardadas" else "Ver canciones guardadas",
                        color = Pal.Green, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { open = !open }.padding(vertical = 4.dp),
                    )
                }
                if (open) {
                    lib.downloads.forEach { t ->
                        val size = Library.localFile(t.id)?.length() ?: 0L
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("${t.artist} · ${formatSize(size)}", color = Pal.Dim, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            Text("Borrar", color = Color(0xFFFF6B6B), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { vm.removeDownload(t) }.padding(8.dp))
                        }
                    }
                }
                Text("Sin anuncios, sin cuentas y sin seguimiento. Todo se guarda solo en este dispositivo.", color = Pal.Dim, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), strength = 1.25f).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Text(subtitle, color = Pal.Dim, fontSize = 13.sp)
        }
        content()
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = Pal.Dim, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
}

@Composable
private fun ChipRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, name ->
            val on = i == selected
            Text(
                name,
                color = if (on) Color(0xFF00210B) else Color.White,
                fontWeight = FontWeight.Bold, fontSize = 13.5.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Pal.Green else Color.White.copy(alpha = 0.14f))
                    .tvClickable(RoundedCornerShape(50)) { onSelect(i) }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun switchColors() = SwitchDefaults.colors(
    checkedTrackColor = Pal.Green, checkedThumbColor = Color.White,
    uncheckedTrackColor = Color.White.copy(alpha = 0.2f), uncheckedThumbColor = Color.White,
    uncheckedBorderColor = Color.Transparent,
)

@Composable
private fun GreenPill(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = Color(0xFF00210B), fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Pal.Green)
            .tvClickable(RoundedCornerShape(50), onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    )
}
