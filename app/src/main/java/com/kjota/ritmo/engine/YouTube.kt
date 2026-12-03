package com.kjota.ritmo.engine

import com.kjota.ritmo.data.Track
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Acceso a YouTube a través de yt-dlp: búsqueda, "radio" (canciones parecidas) y dirección directa del audio.
 * No usa la app ni la API oficial de YouTube: sin cuenta, sin anuncios, sin seguimiento.
 */
object YouTube {
    private const val WATCH = "https://www.youtube.com/watch?v="
    private const val URL_TTL_MS = 3L * 60 * 60 * 1000

    /** [exp]: hasta cuándo sirve la dirección (YouTube las vence a las ~6 h). */
    private class Cached(val url: String, val exp: Long)
    private val urlCache = ConcurrentHashMap<String, Cached>()
    private var cacheFile: java.io.File? = null

    /** Las direcciones se guardan en disco: al reabrir la app lo escuchado hace poco sigue listo. */
    fun init(ctx: android.content.Context) {
        val f = java.io.File(ctx.applicationContext.filesDir, "urlcache.json")
        cacheFile = f
        try {
            if (f.exists()) {
                val o = JSONObject(f.readText())
                val now = System.currentTimeMillis()
                o.keys().forEach { id ->
                    val e = o.getJSONObject(id)
                    if (e.getLong("exp") > now) urlCache[id] = Cached(e.getString("url"), e.getLong("exp"))
                }
            }
        } catch (_: Throwable) { }
    }

    private fun expiryOf(url: String): Long {
        val now = System.currentTimeMillis()
        val sec = Regex("[?&]expire=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull()
        // Sirve hasta que YouTube la venza (menos 10 min de margen), con tope de 24 h
        val byUrl = if (sec != null) sec * 1000 - 10 * 60 * 1000 else now + 3L * 60 * 60 * 1000
        return minOf(byUrl, now + 24L * 60 * 60 * 1000)
    }

    @Synchronized
    private fun remember(id: String, url: String) {
        urlCache[id] = Cached(url, expiryOf(url))
        val f = cacheFile ?: return
        try {
            val now = System.currentTimeMillis()
            val live = urlCache.entries.filter { it.value.exp > now }.sortedByDescending { it.value.exp }.take(400)
            val o = JSONObject()
            live.forEach { o.put(it.key, JSONObject().put("url", it.value.url).put("exp", it.value.exp)) }
            f.writeText(o.toString())
        } catch (_: Throwable) { }
    }

    suspend fun search(query: String, count: Int = 25, maxSec: Int = 25 * 60): List<Track> = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        val req = YoutubeDLRequest("ytsearch$count:$query")
        flatOptions(req)
        parse(YoutubeDL.getInstance().execute(req, null, null).out, maxSec)
    }

    /** Canciones parecidas (el "mix" automático de YouTube). */
    suspend fun radio(id: String, count: Int = 25): List<Track> = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        val req = YoutubeDLRequest("${WATCH}$id&list=RD$id")
        flatOptions(req)
        req.addOption("--playlist-end", count)
        parse(YoutubeDL.getInstance().execute(req, null, null).out).filter { it.id != id }
    }

    class SongInfo(
        val title: String, val artists: String?, val album: String?, val year: String?, val genre: String?,
        val channel: String?, val uploadDate: String?, val views: Long, val label: String?, val copyright: String?,
        val released: String?, val credits: List<Pair<String, String>>,
    )

    /** Metadatos de una canción (álbum, créditos, sello…) leídos de YouTube. */
    suspend fun songInfo(id: String): SongInfo? = withContext(Dispatchers.IO) {
        try {
            Engine.awaitReady()
            val req = YoutubeDLRequest("${WATCH}$id")
            req.addOption("-J")
            req.addOption("--skip-download")
            req.addOption("--no-playlist")
            req.addOption("--no-warnings")
            req.addOption("--socket-timeout", 20)
            val out = YoutubeDL.getInstance().execute(req, null, null).out
            val o = JSONObject(out.substring(out.indexOf('{')))
            val desc = o.optString("description")
            val credits = ArrayList<Pair<String, String>>()
            var label: String? = null
            var copy: String? = null
            var released: String? = null
            for (raw in desc.lines()) {
                val l = raw.trim()
                when {
                    l.startsWith("Provided to YouTube by") -> label = l.removePrefix("Provided to YouTube by").trim()
                    l.startsWith("℗") -> copy = l
                    l.startsWith("Released on:") -> released = l.removePrefix("Released on:").trim()
                    Regex("^[\\p{L} ,&/-]{3,40}: .+").matches(l) -> credits.add(l.substringBefore(": ").trim() to l.substringAfter(": ").trim())
                }
            }
            val arts = o.optJSONArray("artists")?.let { a -> (0 until a.length()).map { a.optString(it) } }?.joinToString(", ")
                ?: o.str("artist")
            SongInfo(
                title = o.str("track") ?: o.optString("title"),
                artists = arts, album = o.str("album"), year = o.str("release_year") ?: released?.take(4),
                genre = o.str("genre"), channel = o.str("channel") ?: o.str("uploader"),
                uploadDate = o.str("upload_date")?.let { if (it.length == 8) "${it.substring(6)}/${it.substring(4, 6)}/${it.substring(0, 4)}" else it },
                views = o.optLong("view_count", 0L), label = label, copyright = copy, released = released, credits = credits,
            )
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { null }
    }

    class AlbumRef(val id: String, val title: String, val thumb: String?)

    /** Álbumes y playlists del artista (búsqueda de YouTube filtrada por "playlists"). */
    suspend fun artistAlbums(name: String, max: Int = 12): List<AlbumRef> {
        val q = java.net.URLEncoder.encode("$name álbum", "UTF-8")
        val (_, entries) = flatList("https://www.youtube.com/results?search_query=$q&sp=EgIQAw%253D%253D", max)
        val out = ArrayList<AlbumRef>()
        val seen = HashSet<String>()
        for (e in entries) {
            val url = e.optString("url")
            val id = Regex("list=([A-Za-z0-9_-]+)").find(url)?.groupValues?.get(1)
                ?: e.optString("id").takeIf { it.length > 12 && (it.startsWith("PL") || it.startsWith("OLAK") || it.startsWith("RD")) }
                ?: continue
            if (!seen.add(id)) continue
            val th = e.optJSONArray("thumbnails")?.let { a -> if (a.length() > 0) a.optJSONObject(a.length() - 1)?.optString("url") else null }
            out.add(AlbumRef(id, e.optString("title", "Playlist"), th?.takeIf { it.startsWith("http") }))
        }
        return out
    }

    suspend fun playlistTracks(listId: String, max: Int = 100): List<Track> {
        val (_, entries) = flatList("https://www.youtube.com/playlist?list=$listId", max)
        val seen = HashSet<String>()
        return entries.mapNotNull { entryToTrack(it) }.filter { seen.add(it.id) }
    }

    private fun flatOptions(req: YoutubeDLRequest) {
        req.addOption("--flat-playlist")
        req.addOption("-J")
        req.addOption("--no-warnings")
        req.addOption("--ignore-errors")
        req.addOption("--socket-timeout", 20)
    }

    private fun parse(json: String, maxSec: Int = 25 * 60): List<Track> {
        val start = json.indexOf('{')
        if (start < 0) return emptyList()
        val entries = JSONObject(json.substring(start)).optJSONArray("entries") ?: return emptyList()
        val out = ArrayList<Track>()
        val seen = HashSet<String>()
        for (i in 0 until entries.length()) {
            val t = entryToTrack(entries.optJSONObject(i) ?: continue, maxSec) ?: continue
            if (seen.add(t.id)) out.add(t)
        }
        return out
    }

    private fun JSONObject.str(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }

    /** Convierte una entrada de yt-dlp en canción. Devuelve null si no es un video de YouTube utilizable. */
    fun entryToTrack(e: JSONObject, maxSec: Int = 25 * 60): Track? {
        val id = e.optString("id")
        if (id.length != 11) return null
        val dur = e.optDouble("duration", 0.0).toInt()
        val live = e.optString("live_status")
        if (live == "is_live" || live == "is_upcoming") return null
        if (dur > maxSec) return null // evita mixes larguísimos y transmisiones
        val artist = (e.str("channel") ?: e.str("uploader") ?: "YouTube").removeSuffix(" - Topic")
        return Track(id, e.optString("title", "Sin título"), artist, dur).also { metaMap[id] = it }
    }

    // --- Audio "solo música": si la canción es un video oficial, se busca su versión de audio (canal "- Topic").
    private val metaMap = ConcurrentHashMap<String, Track>()
    private val twins = ConcurrentHashMap<String, String>()
    private val videoWords = Regex(
        "official|oficial|video|vídeo|videoclip|clip|lyric|letra|visuali[sz]er|\\blive\\b|en vivo|\\baudio\\b|vevo|\\bhd\\b|\\b4k\\b|remaster",
        RegexOption.IGNORE_CASE,
    )

    /** Registra los datos de una canción (el título hace falta para encontrar su versión de audio). */
    fun note(t: Track) { metaMap.putIfAbsent(t.id, t) }
    private val tidy = Regex("[^\\p{L}\\p{N}]+")

    /** Id a reproducir en modo audio: el mismo, o el de la versión de estudio si el original es un video. */
    fun audioTwin(id: String): String {
        twins[id]?.let { return it }
        val t = metaMap[id] ?: return id
        // Parece subida de video (título "Artista - Canción", "Official…", "Lyric Video", etc.): se busca su versión de estudio
        if (!videoWords.containsMatchIn(t.title) && !t.title.contains(" - ") && !t.title.contains("|")) { twins[id] = id; return id }
        val (artist, title) = com.kjota.ritmo.engine.Lyrics.guessArtistAndTitle(t)
        var found = id
        val want0 = title.lowercase().replace(tidy, "")
        val wantArtist = artist.lowercase().replace(tidy, "")
        // 1) YouTube Music, filtro "Canciones": versión de estudio oficial (rápido, sin Python)
        try {
            val cands = InnerTube.musicSongs("$artist $title")
            val best = cands.filter { c ->
                val ct = c.title.lowercase().replace(tidy, "")
                val ca = c.artist.lowercase().replace(tidy, "")
                val titleOk = ct.isNotEmpty() && (ct.contains(want0) || want0.contains(ct))
                val artistOk = wantArtist.isEmpty() || ca.contains(wantArtist.take(8)) || wantArtist.contains(ca.take(8).ifEmpty { "\u0000" })
                val durOk = t.durationSec <= 0 || c.durSec <= 0 || kotlin.math.abs(c.durSec - t.durationSec) <= 90
                titleOk && artistOk && durOk
            }.minByOrNull { c -> if (t.durationSec > 0 && c.durSec > 0) kotlin.math.abs(c.durSec - t.durationSec) else 0 }
            if (best != null) { twins[id] = best.id; return best.id }
        } catch (_: Throwable) { }
        // 2) Respaldo: búsqueda normal con yt-dlp
        try {
            val q = java.net.URLEncoder.encode("$artist $title", "UTF-8")
            val (_, entries) = kotlinx.coroutines.runBlocking {
                flatList("https://www.youtube.com/results?search_query=$q+topic", 12)
            }
            val want = title.lowercase().replace(tidy, "")
            // 1º canal "- Topic" (audio de estudio); 2º "Official Audio" del propio artista
            fun pick(topicOnly: Boolean): String? {
                for (e in entries) {
                    val cid = e.optString("id")
                    if (cid.length != 11 || cid == id) continue
                    val ch = e.optString("channel").ifBlank { e.optString("uploader") }
                    val rawTitle = e.optString("title")
                    val isTopic = ch.endsWith(" - Topic")
                    if (topicOnly && !isTopic) continue
                    if (!topicOnly && (isTopic || !Regex("\\b(official )?audio\\b|audio oficial", RegexOption.IGNORE_CASE).containsMatchIn(rawTitle))) continue
                    if (!topicOnly && Regex("lyric|letra|video|live|en vivo|remix|karaoke|cover", RegexOption.IGNORE_CASE).containsMatchIn(rawTitle.replace(Regex("audio", RegexOption.IGNORE_CASE), ""))) continue
                    val ct = rawTitle.lowercase().replace(tidy, "")
                    val d = e.optDouble("duration", 0.0)
                    val okDur = t.durationSec <= 0 || d <= 0 || kotlin.math.abs(d - t.durationSec) <= (if (topicOnly) 90 else 45)
                    if (okDur && ct.isNotEmpty() && (ct.contains(want) || want.contains(ct))) return cid
                }
                return null
            }
            found = pick(true) ?: pick(false) ?: id
        } catch (_: Throwable) { }
        twins[id] = found
        return found
    }

    /** Lista plana de cualquier enlace que yt-dlp entienda: (título de la lista, entradas crudas). */
    suspend fun flatList(url: String, max: Int = 300): Pair<String, List<JSONObject>> = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        val req = YoutubeDLRequest(url)
        flatOptions(req)
        req.addOption("--playlist-end", max)
        val json = YoutubeDL.getInstance().execute(req, null, null).out
        val start = json.indexOf('{')
        if (start < 0) return@withContext "" to emptyList()
        val root = JSONObject(json.substring(start))
        val arr = root.optJSONArray("entries")
        val list = ArrayList<JSONObject>()
        if (arr != null) {
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { list.add(it) }
        } else if (root.has("id")) {
            list.add(root) // era un solo video
        }
        (root.str("title") ?: "") to list
    }

    /** Dirección directa del audio (bloqueante: se llama desde el hilo de carga del reproductor). */
    private val locks = ConcurrentHashMap<String, Any>()

    fun streamUrl(id0: String, quickOnly: Boolean = false): String {
        val id = if (quickOnly) (twins[id0] ?: id0) else audioTwin(id0)
        fresh(id)?.let { return it }
        // Un solo cálculo por canción: si ya se está resolviendo (precarga), se espera ese resultado.
        synchronized(locks.getOrPut(id) { Any() }) {
            fresh(id)?.let { return it }
            // 1) Rápido: petición directa (sin Python). 2) Respaldo: yt-dlp.
            val quick = InnerTube.audioUrl(id)
            if (quick != null) {
                remember(id, quick)
                return quick
            }
            if (quickOnly) throw IllegalStateException("sin ruta rápida")
            runBlocking { Engine.awaitReady() }
            val req = YoutubeDLRequest("$WATCH$id")
            req.addOption("-f", "bestaudio/best")
            req.addOption("-g")
            req.addOption("--no-playlist")
            req.addOption("--no-warnings")
            // Menos descargas por canción: sin manifiestos DASH/HLS ni subtítulos (solo se necesita el audio)
            req.addOption("--extractor-args", "youtube:skip=dash,hls,translated_subs")
            req.addOption("--no-write-subs")
            req.addOption("--socket-timeout", 15)
            val out = YoutubeDL.getInstance().execute(req, null, null).out
            val url = out.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("http") }
                ?: throw IllegalStateException("No se encontró el audio")
            remember(id, url)
            return url
        }
    }

    private fun fresh(id: String): String? {
        val c = urlCache[id] ?: return null
        return if (System.currentTimeMillis() < c.exp) c.url else null
    }

    private class CachedVideo(val video: String, val audio: String?, val at: Long)
    private val videoCache = ConcurrentHashMap<String, CachedVideo>()

    /**
     * Direcciones directas del VIDEO: (video, audio). Con calidades altas YouTube separa imagen y sonido,
     * así que devuelve dos direcciones y el reproductor las une. Prefiere H.264 + AAC (lo entienden todos los teléfonos y TV).
     */
    suspend fun videoUrls(id: String, maxHeight: Int): Pair<String, String?> = withContext(Dispatchers.IO) {
        val key = "$id@$maxHeight"
        val c = videoCache[key]
        if (c != null && System.currentTimeMillis() - c.at < 2L * 60 * 60 * 1000) return@withContext c.video to c.audio
        InnerTube.videoUrls(id, maxHeight)?.let { (v, a) ->
            videoCache[key] = CachedVideo(v, a, System.currentTimeMillis())
            return@withContext v to a
        }
        Engine.awaitReady()
        val h = maxHeight
        val req = YoutubeDLRequest("$WATCH$id")
        req.addOption(
            "-f",
            "bv*[height<=$h][vcodec^=avc1]+ba[acodec^=mp4a]/b[height<=$h][ext=mp4]/bv*[height<=$h]+ba/b[height<=$h]/b",
        )
        req.addOption("-g")
        req.addOption("--no-playlist")
        req.addOption("--no-warnings")
        req.addOption("--socket-timeout", 20)
        val out = YoutubeDL.getInstance().execute(req, null, null).out
        val urls = out.lineSequence().map { it.trim() }.filter { it.startsWith("http") }.toList()
        if (urls.isEmpty()) throw IllegalStateException("No se encontró el video")
        videoCache[key] = CachedVideo(urls[0], urls.getOrNull(1), System.currentTimeMillis())
        urls[0] to urls.getOrNull(1)
    }

    // Precarga de a UNA a la vez (varios yt-dlp en paralelo harían todo más lento)
    private val prefetcher = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "ritmo-prefetch").apply { isDaemon = true }
    }

    private val inflight = ConcurrentHashMap.newKeySet<String>()

    /** Prioridad máxima (la siguiente canción): sin esperar la fila de precarga. */
    fun prefetchNow(id: String) {
        if (fresh(id) != null || !inflight.add(id)) return
        Thread({
            try { streamUrl(id) } catch (_: Throwable) { } finally { inflight.remove(id) }
        }, "ritmo-prefetch-now").apply { isDaemon = true }.start()
    }

    /** Resuelve canciones con anticipación, en orden, para que suenen casi al instante al tocarlas. */
    fun prefetch(id: String) {
        if (fresh(id) != null) return
        prefetcher.execute { try { streamUrl(id) } catch (_: Throwable) { } }
    }
}
