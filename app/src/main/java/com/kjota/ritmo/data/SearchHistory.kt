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

    fun init(ctx: Context) {
        val f = File(Profiles.dir(ctx), "search_tracks.json")
        file = f
        _state.value = try { if (f.exists()) JSONArray(f.readText()).toTracks() else emptyList() } catch (_: Throwable) { emptyList() }
    }

    fun push(t: Track) = set(listOf(t) + _state.value.filterNot { it.id == t.id })
    fun remove(id: String) = set(_state.value.filterNot { it.id == id })
    fun clear() = set(emptyList())

    private fun set(list: List<Track>) {
        val l = list.take(MAX)
        _state.value = l
        try { file?.writeText(l.toJsonArray().toString()) } catch (_: Throwable) { }
    }
}
