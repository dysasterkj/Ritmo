package com.kjota.ritmo.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Volumen aplicado DENTRO del audio (antes del AudioTrack y de los efectos del sistema).
 * El Mix DJ sube/baja con esto en vez de `player.volume`: con el ecualizador/graves activos el volumen del
 * AudioTrack no se comporta igual y las dos canciones sonaban a la vez, deformadas. Aquí el cambio es
 * por muestra y suavizado (~40 ms), así que no hay saltos ni "clics".
 */
@OptIn(UnstableApi::class)
class GainProcessor : BaseAudioProcessor() {
    @Volatile var target = 1f
    private var cur = 1f
    private var channels = 2
    private var step = 0.001f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..8) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channels = inputAudioFormat.channelCount
        step = 1f / (0.04f * inputAudioFormat.sampleRate.coerceAtLeast(8000))
        cur = target
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size).order(ByteOrder.nativeOrder())
        val inp = inputBuffer.order(ByteOrder.nativeOrder())
        val t = target
        if (cur == t && t == 1f) {
            out.put(inp)
        } else {
            val frames = size / (2 * channels)
            for (i in 0 until frames) {
                if (cur < t) cur = minOf(t, cur + step) else if (cur > t) cur = maxOf(t, cur - step)
                for (c in 0 until channels) {
                    val s = (inp.short * cur).toInt().coerceIn(-32768, 32767)
                    out.putShort(s.toShort())
                }
            }
            while (inp.hasRemaining()) out.put(inp.get())
        }
        out.flip()
    }

    override fun onFlush() { cur = target }
}
