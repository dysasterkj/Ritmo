package com.kjota.ritmo.player

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/** Niveles del audio que suena (0..1): bajos, medios y agudos. Los lee la UI en cada cuadro. */
object AudioLevels {
    @Volatile var bass = 0f
    @Volatile var mid = 0f
    @Volatile var high = 0f
    @Volatile var stamp = 0L

    /** Si el audio no llega (pausa, buffering) los niveles se consideran 0. */
    fun fresh(): Boolean = SystemClock.uptimeMillis() - stamp < 350L
    fun b() = if (fresh()) bass else 0f
    fun m() = if (fresh()) mid else 0f
    fun h() = if (fresh()) high else 0f
}

/**
 * Procesador de audio "transparente": deja pasar el sonido igual y, de paso, mide la energía en tres bandas
 * con filtros simples (sin FFT ni permiso de micrófono).
 */
@OptIn(UnstableApi::class)
class LevelAnalyzer : BaseAudioProcessor() {
    private var channels = 2
    private var a200 = 0f
    private var a2000 = 0f
    private var lp200 = 0f
    private var lp2000 = 0f
    private var pkB = 0.02f
    private var pkM = 0.02f
    private var pkH = 0.02f
    private var sB = 0f
    private var sM = 0f
    private var sH = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..8) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channels = inputAudioFormat.channelCount
        val fs = inputAudioFormat.sampleRate.toFloat().coerceAtLeast(8000f)
        a200 = (1.0 - exp(-2.0 * PI * 200.0 / fs)).toFloat()
        a2000 = (1.0 - exp(-2.0 * PI * 2000.0 / fs)).toFloat()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        try { analyze(inputBuffer.duplicate().order(ByteOrder.nativeOrder())) } catch (_: Throwable) { }
        val out = replaceOutputBuffer(size)
        out.put(inputBuffer)
        out.flip()
    }

    private fun analyze(b: ByteBuffer) {
        val frames = b.remaining() / (2 * channels)
        if (frames <= 0) return
        var eb = 0f
        var em = 0f
        var eh = 0f
        for (i in 0 until frames) {
            var m = 0f
            for (c in 0 until channels) m += b.short.toFloat()
            m /= (channels * 32768f)
            lp200 += a200 * (m - lp200)
            lp2000 += a2000 * (m - lp2000)
            val bass = lp200
            val mid = lp2000 - lp200
            val high = m - lp2000
            eb += bass * bass
            em += mid * mid
            eh += high * high
        }
        val rb = sqrt(eb / frames)
        val rm = sqrt(em / frames)
        val rh = sqrt(eh / frames)
        // Normaliza cada banda con su propio "techo" que baja despacio (así se ve el movimiento aunque la canción sea suave).
        pkB = max(pkB * 0.9985f, rb).coerceAtLeast(0.01f)
        pkM = max(pkM * 0.9985f, rm).coerceAtLeast(0.01f)
        pkH = max(pkH * 0.9985f, rh).coerceAtLeast(0.01f)
        sB = (rb / pkB).coerceIn(0f, 1f)
        sM = (rm / pkM).coerceIn(0f, 1f)
        sH = (rh / pkH).coerceIn(0f, 1f)
        AudioLevels.bass = sB * sB
        AudioLevels.mid = sM
        AudioLevels.high = sH
        AudioLevels.stamp = SystemClock.uptimeMillis()
    }

    override fun onFlush() { lp200 = 0f; lp2000 = 0f }
    override fun onReset() { lp200 = 0f; lp2000 = 0f }
}
