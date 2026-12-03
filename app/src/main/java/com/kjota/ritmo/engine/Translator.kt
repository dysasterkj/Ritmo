package com.kjota.ritmo.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Resultado: líneas traducidas (mismo orden y cantidad que las originales) y el idioma detectado (código ISO). */
class Translation(val lines: List<String>, val sourceLang: String)

/**
 * Traduce la letra al español detectando el idioma de origen automáticamente.
 * Usa el servicio web gratuito de Google Translate (sin cuenta): solo se envía el texto de la letra.
 */
object Translator {
    private val cache = ConcurrentHashMap<String, Translation>()

    suspend fun toSpanish(key: String, lines: List<String>): Translation? = withContext(Dispatchers.IO) {
        cache[key]?.let { return@withContext it }
        try {
            val joined = lines.joinToString("\n")
            val (text, lang) = call(joined) ?: return@withContext null
            var out = text.split("\n")
            if (out.size != lines.size) {
                // Si la traducción juntó o partió líneas, se traduce línea por línea.
                val gate = Semaphore(4)
                var detected = lang
                val parts = coroutineScope {
                    lines.map { l ->
                        async {
                            if (l.isBlank()) "" else gate.withPermit { call(l)?.also { detected = it.second }?.first ?: l }
                        }
                    }.awaitAll()
                }
                out = parts
                val r = Translation(out, detected)
                cache[key] = r
                return@withContext r
            }
            Translation(out, lang).also { cache[key] = it }
        } catch (_: Throwable) { null }
    }

    private fun call(text: String): Pair<String, String>? {
        val c = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=es&dt=t").openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            c.setRequestProperty("User-Agent", "Mozilla/5.0")
            c.outputStream.use { it.write(("q=" + URLEncoder.encode(text, "UTF-8")).toByteArray()) }
            if (c.responseCode != 200) return null
            val root = JSONArray(c.inputStream.bufferedReader().use { it.readText() })
            val segs = root.getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until segs.length()) {
                val s = segs.optJSONArray(i) ?: continue
                sb.append(s.optString(0, ""))
            }
            sb.toString().trimEnd('\n') to root.optString(2, "")
        } catch (_: Throwable) { null } finally { c.disconnect() }
    }
}
