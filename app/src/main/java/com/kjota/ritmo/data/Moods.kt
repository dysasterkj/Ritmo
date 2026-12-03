package com.kjota.ritmo.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Estados de ánimo creados por el usuario (nombre + tipo de música). Se guardan por perfil. */
object Moods {
    class M(val name: String, val query: String)

    private fun file(ctx: Context) = File(Profiles.dir(ctx), "moods.json")

    fun load(ctx: Context): List<M> = try {
        val f = file(ctx)
        if (!f.exists()) emptyList() else {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { a.getJSONObject(it).let { o -> M(o.getString("name"), o.optString("query", o.getString("name"))) } }
        }
    } catch (_: Throwable) { emptyList() }

    fun save(ctx: Context, list: List<M>) {
        try {
            val a = JSONArray()
            list.forEach { a.put(JSONObject().put("name", it.name).put("query", it.query)) }
            file(ctx).writeText(a.toString())
        } catch (_: Throwable) { }
    }
}
