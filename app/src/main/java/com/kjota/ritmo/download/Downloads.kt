package com.kjota.ritmo.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.kjota.ritmo.data.Library
import com.kjota.ritmo.data.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentLinkedQueue

/** Cola de descargas de canciones. El trabajo real lo hace [DownloadService]. */
object Downloads {
    private val _progress = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** id de canción -> porcentaje (0..100) de las que están en cola o descargándose. */
    val progress: StateFlow<Map<String, Int>> = _progress.asStateFlow()

    private val queue = ConcurrentLinkedQueue<Track>()

    fun enqueue(ctx: Context, vararg tracks: Track): Int {
        var added = 0
        for (t in tracks) {
            if (Library.localFile(t.id) != null) continue
            if (_progress.value.containsKey(t.id)) continue
            setProgress(t.id, 0)
            queue.add(t)
            added++
        }
        if (added > 0) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java))
        }
        return added
    }

    internal fun poll(): Track? = queue.poll()

    internal fun hasPending(): Boolean = queue.isNotEmpty()

    internal fun setProgress(id: String, percent: Int) {
        _progress.value = _progress.value + (id to percent.coerceIn(0, 100))
    }

    internal fun finish(id: String) {
        _progress.value = _progress.value - id
    }

    // ---- Descargas con opciones (video, o audio "local" para compartir) ----
    /** [offline]: dentro de la app (privado, suena sin conexión). [local]: archivo público (Música/Ritmo o Películas/Ritmo). */
    data class Opts(val offline: Boolean, val local: Boolean, val video: Boolean, val format: String, val quality: Int)
    class Job(val track: Track, val o: Opts)

    private val jobs = ConcurrentLinkedQueue<Job>()
    private val _vProgress = MutableStateFlow<Map<String, Int>>(emptyMap())
    /** Progreso de los trabajos con opciones; clave "v:<id>" (video) o "a:<id>" (audio local). */
    val videoProgress: StateFlow<Map<String, Int>> = _vProgress.asStateFlow()
    private val _vDone = MutableStateFlow<Set<String>>(emptySet())
    /** ids de canciones cuyo video está guardado offline en la app. */
    val videoDone: StateFlow<Set<String>> = _vDone.asStateFlow()

    private fun vsp(ctx: Context) = ctx.applicationContext.getSharedPreferences("ritmo_videos", Context.MODE_PRIVATE)

    fun initVideos(ctx: Context) {
        _vDone.value = vsp(ctx).getStringSet("ids", emptySet()) ?: emptySet()
    }

    fun keyOf(t: Track, video: Boolean) = (if (video) "v:" else "a:") + t.id

    fun enqueueJob(ctx: Context, t: Track, o: Opts): Boolean {
        val key = keyOf(t, o.video)
        if (_vProgress.value.containsKey(key)) return false
        if (o.video && o.offline && !o.local && _vDone.value.contains(t.id)) return false
        _vProgress.value = _vProgress.value + (key to 0)
        jobs.add(Job(t, o))
        ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java))
        return true
    }

    internal fun pollJob(): Job? = jobs.poll()
    internal fun hasPendingJob(): Boolean = jobs.isNotEmpty()
    internal fun setJobProgress(key: String, percent: Int) {
        _vProgress.value = _vProgress.value + (key to percent.coerceIn(0, 100))
    }

    internal fun finishJob(ctx: Context, key: String, j: Job, ok: Boolean) {
        _vProgress.value = _vProgress.value - key
        if (ok && j.o.video && j.o.offline) {
            _vDone.value = _vDone.value + j.track.id
            vsp(ctx).edit().putStringSet("ids", _vDone.value).apply()
        }
    }
}
