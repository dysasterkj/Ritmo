package com.kjota.ritmo.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File

/** Últimas canciones que el usuario eligió desde la búsqueda (máx. 10), por perfil. */
object SearchHistory {
    private const val MAX = 10
    private val _state = MutableStateFlow<List<Track>>(emptyList())
    val state: StateFlow<List<Track>> = _state.asStateFlow()
    private var file: File? = null
    private var qFile: File? = null
    private val _queries = MutableStateFlow<List<String>>(emptyList())
    val queries: StateFlow<List<String>> = _queries.asStateFlow()

    fun init(ctx: Context) {
        val f = File(Profiles.dir(ctx), "search_tracks.json")
        file = f
        val qf = File(Profiles.dir(ctx), "search_queries.json")
        qFile = qf
        _queries.value = try {
            if (qf.exists()) JSONArray(qf.readText()).let { a -> (0 until a.length()).map { a.getString(it) } } else emptyList()
        } catch (_: Throwable) { emptyList() }
        _state.value = try { if (f.exists()) JSONArray(f.readText()).toTracks() else emptyList() } catch (_: Throwable) { emptyList() }
    }

    fun push(t: Track) = set(listOf(t) + _state.value.filterNot { it.id == t.id })
    fun remove(id: String) = set(_state.value.filterNot { it.id == id })
    fun clear() { set(emptyList()); setQueries(emptyList()) }

    fun pushQuery(q: String) {
        val t = q.trim()
        if (t.isEmpty()) return
        setQueries(listOf(t) + _queries.value.filterNot { it.equals(t, ignoreCase = true) })
    }
    fun removeQuery(q: String) = setQueries(_queries.value.filterNot { it == q })

    private fun setQueries(list: List<String>) {
        val l = list.take(15)
        _queries.value = l
        try { qFile?.writeText(JSONArray().also { a -> l.forEach { a.put(it) } }.toString()) } catch (_: Throwable) { }
    }

    private fun set(list: List<Track>) {
        val l = list.take(MAX)
        _state.value = l
        try { file?.writeText(l.toJsonArray().toString()) } catch (_: Throwable) { }
    }
}
