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

    // ---- Video (aparte del audio): se guarda en Películas/Ritmo ----
    private val vQueue = ConcurrentLinkedQueue<Track>()
    private val _vProgress = MutableStateFlow<Map<String, Int>>(emptyMap())
    val videoProgress: StateFlow<Map<String, Int>> = _vProgress.asStateFlow()
    private val _vDone = MutableStateFlow<Set<String>>(emptySet())
    /** ids de canciones cuyo video ya se guardó. */
    val videoDone: StateFlow<Set<String>> = _vDone.asStateFlow()

    private fun vsp(ctx: Context) = ctx.applicationContext.getSharedPreferences("ritmo_videos", Context.MODE_PRIVATE)

    fun initVideos(ctx: Context) {
        _vDone.value = vsp(ctx).getStringSet("ids", emptySet()) ?: emptySet()
    }

    fun enqueueVideo(ctx: Context, t: Track): Boolean {
        if (_vDone.value.contains(t.id) || _vProgress.value.containsKey(t.id)) return false
        _vProgress.value = _vProgress.value + (t.id to 0)
        vQueue.add(t)
        ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java))
        return true
    }

    internal fun pollVideo(): Track? = vQueue.poll()
    internal fun hasPendingVideo(): Boolean = vQueue.isNotEmpty()
    internal fun setVideoProgress(id: String, percent: Int) {
        _vProgress.value = _vProgress.value + (id to percent.coerceIn(0, 100))
    }

    internal fun finishVideo(ctx: Context, id: String, ok: Boolean) {
        _vProgress.value = _vProgress.value - id
        if (ok) {
            _vDone.value = _vDone.value + id
            vsp(ctx).edit().putStringSet("ids", _vDone.value).apply()
        }
    }
}
