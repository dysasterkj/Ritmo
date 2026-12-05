package com.kjota.ritmo.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Respaldo de tu biblioteca en un solo archivo .json: todos tus perfiles (nombre y foto) con sus favoritas,
 * recientes, playlists, gustos, estados de ánimo propios y búsquedas, más los ajustes. No incluye el audio descargado (se vuelve a descargar).
 * Sin cuentas: tú eliges a dónde va el archivo (correo, Drive, el teléfono…).
 */
object Backup {
    private val files = listOf("library.json", "taste.json", "search_tracks.json", "search_queries.json", "moods.json")

    private fun bp(ctx: Context) = ctx.applicationContext.getSharedPreferences("ritmo_backup", Context.MODE_PRIVATE)

    fun markSaved(ctx: Context, where: String, folder: String? = null) {
        bp(ctx).edit().putLong("time", System.currentTimeMillis()).putString("where", where).putString("folder", folder).apply()
    }

    /** Carpeta (dentro del almacenamiento interno) donde quedó el último respaldo, o null. */
    fun lastFolder(ctx: Context): String? = bp(ctx).getString("folder", null)?.takeIf { it.isNotEmpty() }

    /** "03/12/2026 02:44 · Almacenamiento interno/Download/…" o null si nunca se hizo. */
    fun lastInfo(ctx: Context): String? {
        val p = bp(ctx)
        val t = p.getLong("time", 0L)
        if (t == 0L) return null
        val d = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es")).format(Date(t))
        return d + "\n" + p.getString("where", "")
    }

    /** Ruta legible y carpeta (relativa al almacenamiento interno) de un archivo elegido con el selector del sistema. */
    fun describe(ctx: Context, uri: android.net.Uri): Pair<String, String?> {
        val name = try {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: Throwable) { null } ?: uri.lastPathSegment ?: "respaldo.json"
        val auth = uri.authority.orEmpty()
        if (auth == "com.android.externalstorage.documents") {
            val id = try { android.provider.DocumentsContract.getDocumentId(uri) } catch (_: Throwable) { "" }
            val path = id.substringAfter(':', "")
            val vol = id.substringBefore(':')
            if (vol == "primary" && path.isNotEmpty()) {
                return "Almacenamiento interno/$path" to path.substringBeforeLast('/', "")
            }
        }
        if (auth.contains("downloads")) return "Descargas/$name" to "Download"
        return "$name (carpeta elegida en el selector)" to null
    }

    fun suggestedName(): String =
        "ritmo-respaldo-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json"

    fun build(ctx: Context): String {
        val app = ctx.applicationContext
        val root = JSONObject().put("app", "ritmo").put("version", 2).put("created", System.currentTimeMillis())
        // Todos los perfiles: nombre, foto o icono y sus datos (biblioteca, gustos, búsquedas, moods)
        val profs = org.json.JSONArray()
        Profiles.list(app).forEach { p ->
            val o = JSONObject().put("id", p.id).put("name", p.name).put("spec", Profiles.avatarSpec(app, p.id))
            val fo = JSONObject()
            val d = Profiles.dirOf(app, p.id)
            files.forEach { n -> File(d, n).takeIf { it.exists() }?.let { fo.put(n, it.readText()) } }
            o.put("files", fo)
            Profiles.avatarFile(app, p.id).takeIf { it.exists() }?.let {
                o.put("avatar", android.util.Base64.encodeToString(it.readBytes(), android.util.Base64.NO_WRAP))
            }
            profs.put(o)
        }
        root.put("profiles", profs).put("current", Profiles.currentId(app))
        val prefs = JSONObject()
        app.getSharedPreferences("ritmo", Context.MODE_PRIVATE).all.forEach { (k, v) -> if (v is Long) prefs.put(k, v) }
        root.put("prefs", prefs)
        return root.toString()
    }

    /** Escribe el respaldo en una carpeta temporal para compartirlo. */
    fun toCacheFile(ctx: Context): File {
        val d = File(ctx.applicationContext.cacheDir, "backup").also { it.mkdirs() }
        d.listFiles()?.forEach { it.delete() }
        return File(d, suggestedName()).also { it.writeText(build(ctx)) }
    }

    /** Devuelve true si el archivo era un respaldo válido de Ritmo y quedó aplicado (hay que reiniciar la app). */
    fun restore(ctx: Context, text: String): Boolean {
        val app = ctx.applicationContext
        return try {
            val root = JSONObject(text)
            if (root.optString("app") != "ritmo") return false
            val arr = root.optJSONArray("profiles")
            if (arr != null && arr.length() > 0) {
                // Respaldo nuevo: vuelven todos los perfiles con su nombre y foto
                val incoming = ArrayList<Pair<String, String>>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.getString("id")
                    incoming.add(id to o.optString("name", id))
                    val d = Profiles.dirOf(app, id).also { it.mkdirs() }
                    val fo = o.optJSONObject("files")
                    if (fo != null) files.forEach { n -> if (fo.has(n)) File(d, n).writeText(fo.getString(n)) }
                    File(d, "home_cache.json").delete()
                    val av = o.optString("avatar")
                    if (av.isNotEmpty()) Profiles.avatarFile(app, id).writeBytes(android.util.Base64.decode(av, android.util.Base64.NO_WRAP))
                    val spec = o.optString("spec")
                    if (spec.isNotEmpty()) Profiles.setAvatarSpec(app, id, spec)
                }
                Profiles.mergeRestored(app, incoming, root.optString("current"))
            } else {
                // Respaldo antiguo (versión 1): solo datos del perfil activo
                val data = root.getJSONObject("files")
                val dir = Profiles.dir(app)
                files.forEach { n -> if (data.has(n)) File(dir, n).writeText(data.getString(n)) }
                File(dir, "home_cache.json").delete()
            }
            val prefs = root.optJSONObject("prefs")
            if (prefs != null) {
                val e = app.getSharedPreferences("ritmo", Context.MODE_PRIVATE).edit()
                prefs.keys().forEach { k -> e.putLong(k, prefs.getLong(k)) }
                e.commit()
            }
            true
        } catch (_: Throwable) { false }
    }
}
