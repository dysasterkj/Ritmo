package com.kjota.ritmo.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Respaldo de tu biblioteca en un solo archivo .json: favoritas, recientes, playlists, gustos,
 * estados de ánimo propios, búsquedas y ajustes. No incluye el audio descargado (se vuelve a descargar).
 * Sin cuentas: tú eliges a dónde va el archivo (correo, Drive, el teléfono…).
 */
object Backup {
    private val files = listOf("library.json", "taste.json", "search_tracks.json", "search_queries.json", "moods.json")

    fun suggestedName(): String =
        "ritmo-respaldo-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json"

    fun build(ctx: Context): String {
        val app = ctx.applicationContext
        val root = JSONObject().put("app", "ritmo").put("version", 1).put("created", System.currentTimeMillis())
        val dir = Profiles.dir(app)
        val data = JSONObject()
        files.forEach { n -> File(dir, n).takeIf { it.exists() }?.let { data.put(n, it.readText()) } }
        root.put("files", data)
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
            val data = root.getJSONObject("files")
            val dir = Profiles.dir(app)
            files.forEach { n -> if (data.has(n)) File(dir, n).writeText(data.getString(n)) }
            File(dir, "home_cache.json").delete()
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
