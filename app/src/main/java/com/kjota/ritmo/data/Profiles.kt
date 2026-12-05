package com.kjota.ritmo.data

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Perfiles locales, sin cuenta ni contraseña. Cada perfil tiene su propia biblioteca, recientes,
 * gustos y última sesión. El primer perfil usa las carpetas de siempre (no se pierde nada).
 * Las descargas de audio se comparten entre perfiles.
 */
object Profiles {
    class P(val id: String, val name: String)

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("ritmo_profiles", Context.MODE_PRIVATE)

    fun list(ctx: Context, defaultName: String = "Principal"): List<P> {
        val raw = sp(ctx).getString("list", null)
        if (raw != null) {
            try {
                val a = JSONArray(raw)
                val out = (0 until a.length()).map { a.getJSONObject(it).let { o -> P(o.getString("id"), o.getString("name")) } }
                if (out.isNotEmpty()) return out
            } catch (_: Throwable) { }
        }
        val first = listOf(P("p0", defaultName))
        save(ctx, first)
        return first
    }

    private fun save(ctx: Context, l: List<P>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name)) }
        sp(ctx).edit().putString("list", a.toString()).commit()
    }

    fun currentId(ctx: Context): String = sp(ctx).getString("current", "p0") ?: "p0"

    fun current(ctx: Context): P = list(ctx).firstOrNull { it.id == currentId(ctx) } ?: list(ctx).first()

    /** Carpeta de datos del perfil activo. */
    fun dir(ctx: Context): File = dirOf(ctx, currentId(ctx)).also { it.mkdirs() }

    /** Carpeta de datos de cualquier perfil (no la crea). */
    fun dirOf(ctx: Context, id: String): File {
        val base = ctx.applicationContext.filesDir
        return if (id == "p0") base else File(base, "profiles/$id")
    }

    /**
     * Al restaurar un respaldo: vuelven los perfiles del respaldo (con su nombre) y los que ya existían
     * en este teléfono se conservan. El perfil activo pasa a ser el que estaba activo al hacer el respaldo.
     */
    fun mergeRestored(ctx: Context, incoming: List<Pair<String, String>>, current: String) {
        val ids = incoming.map { it.first }.toSet()
        val merged = (incoming.map { P(it.first, it.second) } + list(ctx).filter { it.id !in ids })
            .sortedBy { if (it.id == "p0") 0 else 1 }
        save(ctx, merged)
        if (current.isNotEmpty() && merged.any { it.id == current }) sp(ctx).edit().putString("current", current).commit()
    }

    fun add(ctx: Context, name: String): P {
        val l = list(ctx)
        val p = P("p" + System.currentTimeMillis().toString(36), name.trim().ifBlank { "Perfil ${l.size + 1}" })
        save(ctx, l + p)
        return p
    }

    fun rename(ctx: Context, id: String, name: String) {
        if (name.isBlank()) return
        save(ctx, list(ctx).map { if (it.id == id) P(id, name.trim()) else it })
    }

    fun delete(ctx: Context, id: String) {
        if (id == "p0" || id == currentId(ctx)) return
        save(ctx, list(ctx).filterNot { it.id == id })
        File(ctx.applicationContext.filesDir, "profiles/$id").deleteRecursively()
        avatarFile(ctx, id).delete()
        sp(ctx).edit().remove("av_$id").apply()
    }

    /** Cambia de perfil y reinicia la app para cargar sus datos. */
    fun switchTo(ctx: Context, id: String) {
        if (id == currentId(ctx)) return
        sp(ctx).edit().putString("current", id).commit()
        restart(ctx)
    }

    /** Reinicia la app (para cargar datos nuevos desde disco). */
    fun restart(ctx: Context) {
        val app = ctx.applicationContext
        val i = app.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        app.startActivity(i)
        Handler(Looper.getMainLooper()).postDelayed({ Runtime.getRuntime().exit(0) }, 250)
    }

    // ---- Foto de perfil ----
    fun avatarFile(ctx: Context, id: String): File =
        File(ctx.applicationContext.filesDir, "avatars").also { it.mkdirs() }.let { File(it, "$id.jpg") }

    /** Bitmap de la foto del perfil (o null). */
    fun avatarBitmap(ctx: Context, id: String): android.graphics.Bitmap? =
        try { avatarFile(ctx, id).takeIf { it.exists() }?.let { android.graphics.BitmapFactory.decodeFile(it.path) } } catch (_: Throwable) { null }

    /** Guarda la foto elegida, recortada al centro en cuadrado de 256 px. */
    fun setAvatar(ctx: Context, id: String, uri: android.net.Uri): Boolean = try {
        val app = ctx.applicationContext
        val src = app.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }!!
        val side = minOf(src.width, src.height)
        val sq = android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val out = android.graphics.Bitmap.createScaledBitmap(sq, 256, 256, true)
        avatarFile(app, id).outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        true
    } catch (_: Throwable) { false }

    fun removeAvatar(ctx: Context, id: String) {
        avatarFile(ctx, id).delete()
        if (avatarSpec(ctx, id) == "photo") setAvatarSpec(ctx, id, "letter")
    }

    /** Cómo se dibuja el perfil: "letter", "photo", "icon:<clave>" o "sym:<símbolo>". */
    fun avatarSpec(ctx: Context, id: String): String =
        sp(ctx).getString("av_$id", null) ?: if (avatarFile(ctx, id).exists()) "photo" else "letter"

    fun setAvatarSpec(ctx: Context, id: String, spec: String) {
        sp(ctx).edit().putString("av_$id", spec).commit()
    }
}
