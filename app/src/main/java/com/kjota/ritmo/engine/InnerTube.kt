package com.kjota.ritmo.engine

import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resolución RÁPIDA de la dirección del audio: una sola petición HTTP al reproductor de YouTube
 * (cliente "Android VR", el mismo que usa yt-dlp), sin arrancar Python. Tarda ~0,5 s en vez de varios segundos.
 * Si algo falla (video con restricción, cambio de YouTube…) devuelve null y se usa yt-dlp como respaldo.
 */
object InnerTube {
    /** Debe coincidir con el User-Agent del reproductor (PlaybackService). */
    const val PLAYER_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"

    private const val VERSION = "1.60.19"
    private const val VR_UA =
        "com.google.android.apps.youtube.vr.oculus/$VERSION (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

    @Volatile var status: String = "sin usar"
    @Volatile private var fails = 0
    @Volatile private var pausedUntil = 0L

    /** Si falla varias veces seguidas, se desactiva 10 minutos para no hacer esperar al reproductor. */
    fun audioUrl(id: String): String? {
        if (System.currentTimeMillis() < pausedUntil) return null
        val t0 = System.currentTimeMillis()
        val r = resolve(id)
        if (r.first != null) {
            fails = 0
            status = "ok (${System.currentTimeMillis() - t0} ms)"
        } else {
            status = "falló: ${r.second}"
            // LOGIN_REQUIRED = YouTube pide verificación en esta red: no tiene sentido insistir en un buen rato
            if (r.second.contains("LOGIN_REQUIRED")) {
                pausedUntil = System.currentTimeMillis() + 6 * 60 * 60 * 1000
            } else if (++fails >= 2) {
                pausedUntil = System.currentTimeMillis() + 10 * 60 * 1000; fails = 0
            }
        }
        return r.first
    }

    class Song(val id: String, val title: String, val artist: String, val durSec: Int)

    /**
     * Búsqueda de YouTube Music filtrada por "Canciones": devuelve las versiones de ESTUDIO (audio oficial, sin intro ni silencios).
     * Una sola petición HTTP, sin Python.
     */
    fun musicSongs(query: String): List<Song> {
        return try {
            val body = JSONObject()
                .put("context", JSONObject().put("client", JSONObject()
                    .put("clientName", "WEB_REMIX").put("clientVersion", "1.20241127.01.00").put("hl", "es").put("gl", "US")))
                .put("query", query)
                .put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA==")
                .toString()
            val c = URL("https://music.youtube.com/youtubei/v1/search?prettyPrint=false&key=AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30")
                .openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 4000
            c.readTimeout = 6000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0")
            c.setRequestProperty("Origin", "https://music.youtube.com")
            c.setRequestProperty("X-YouTube-Client-Name", "67")
            c.setRequestProperty("X-YouTube-Client-Version", "1.20241127.01.00")
            c.outputStream.use { it.write(body.toByteArray()) }
            if (c.responseCode != 200) return emptyList()
            val root = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val out = ArrayList<Song>()
            fun walk(n: Any?) {
                when (n) {
                    is JSONObject -> {
                        n.optJSONObject("musicResponsiveListItemRenderer")?.let { item ->
                            val txt = item.toString()
                            val vid = Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"").find(txt)?.groupValues?.get(1)
                            val cols = item.optJSONArray("flexColumns")
                            fun runs(i: Int): List<String> {
                                val r = cols?.optJSONObject(i)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                    ?.optJSONObject("text")?.optJSONArray("runs") ?: return emptyList()
                                return (0 until r.length()).map { r.optJSONObject(it)?.optString("text") ?: "" }
                            }
                            val title = runs(0).firstOrNull().orEmpty()
                            val meta = runs(1)
                            val dur = meta.lastOrNull()?.let { Regex("^(\\d+):(\\d\\d)$").find(it.trim()) }
                                ?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() } ?: 0
                            val artist = meta.firstOrNull { it.isNotBlank() && it.trim() != "•" && it.trim() != "Canción" && it.trim() != "Song" }.orEmpty()
                            if (vid != null && title.isNotBlank()) out.add(Song(vid, title, artist, dur))
                        }
                        val k = n.keys()
                        while (k.hasNext()) walk(n.opt(k.next()))
                    }
                    is org.json.JSONArray -> for (i in 0 until n.length()) walk(n.opt(i))
                }
            }
            walk(root)
            out
        } catch (_: Throwable) { emptyList() }
    }

    private fun player(id: String): Pair<JSONObject?, String> {
        return try {
            val body = JSONObject()
                .put(
                    "context", JSONObject().put(
                        "client", JSONObject()
                            .put("clientName", "ANDROID_VR")
                            .put("clientVersion", VERSION)
                            .put("deviceMake", "Oculus")
                            .put("deviceModel", "Quest 3")
                            .put("androidSdkVersion", 32)
                            .put("osName", "Android")
                            .put("osVersion", "12L")
                            .put("hl", "es")
                    )
                )
                .put("videoId", id)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .toString()

            val c = URL("https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false")
                .openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 3000
            c.readTimeout = 4000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("User-Agent", VR_UA)
            c.setRequestProperty("X-YouTube-Client-Name", "28")
            c.setRequestProperty("X-YouTube-Client-Version", VERSION)
            c.outputStream.use { it.write(body.toByteArray()) }
            if (c.responseCode != 200) return null to "HTTP ${c.responseCode}"
            val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val ps = json.optJSONObject("playabilityStatus")?.optString("status")
            if (ps != "OK") return null to "estado $ps"
            json to "ok"
        } catch (e: Throwable) {
            null to (e.javaClass.simpleName)
        }
    }

    private fun resolve(id: String): Pair<String?, String> {
        return try {
            val (json, why) = player(id)
            if (json == null) return null to why
            val formats = json.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats") ?: return null to "sin formatos"

            var best: JSONObject? = null
            var bestScore = -1L
            for (i in 0 until formats.length()) {
                val f = formats.getJSONObject(i)
                val mime = f.optString("mimeType")
                if (!mime.startsWith("audio/") || f.optString("url").isEmpty()) continue
                // Prefiere Opus (webm) y, dentro del tipo, la mayor tasa de bits
                val score = f.optLong("bitrate") + if (mime.contains("opus")) 1_000_000L else 0L
                if (score > bestScore) { bestScore = score; best = f }
            }
            val url = best?.optString("url")?.takeIf { it.startsWith("http") } ?: return null to "sin audio directo"
            if (!reachable(url)) return null to "URL no abre"
            url to "ok"
        } catch (e: Throwable) {
            null to (e.javaClass.simpleName)
        }
    }

    /** Video (H.264) + audio (AAC) directos, sin Python: mucho más rápido en el TV. null si no se puede. */
    fun videoUrls(id: String, maxHeight: Int): Pair<String, String?>? {
        if (System.currentTimeMillis() < pausedUntil) return null
        return try {
            val json = player(id).first ?: return null
            val formats = json.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats") ?: return null
            var bestV: JSONObject? = null
            var bestA: JSONObject? = null
            for (i in 0 until formats.length()) {
                val f = formats.getJSONObject(i)
                val mime = f.optString("mimeType")
                if (f.optString("url").isEmpty()) continue
                if (mime.startsWith("video/mp4") && mime.contains("avc1")) {
                    val h = f.optInt("height")
                    if (h in 1..maxHeight && (bestV == null || h > bestV.optInt("height") ||
                            (h == bestV.optInt("height") && f.optLong("bitrate") > bestV.optLong("bitrate")))) bestV = f
                } else if (mime.startsWith("audio/mp4") && mime.contains("mp4a")) {
                    if (bestA == null || f.optLong("bitrate") > bestA.optLong("bitrate")) bestA = f
                }
            }
            val v = bestV?.optString("url")?.takeIf { it.startsWith("http") } ?: return null
            val a = bestA?.optString("url")?.takeIf { it.startsWith("http") }
            if (!reachable(v)) return null
            v to a
        } catch (_: Throwable) { null }
    }

    /** Comprueba con una petición mínima que el reproductor podrá abrir esa dirección. */
    private fun reachable(url: String): Boolean = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 3000
        c.readTimeout = 3000
        c.setRequestProperty("User-Agent", PLAYER_UA)
        c.setRequestProperty("Range", "bytes=0-1")
        val code = c.responseCode
        c.disconnect()
        code == 200 || code == 206
    } catch (_: Throwable) {
        false
    }
}
