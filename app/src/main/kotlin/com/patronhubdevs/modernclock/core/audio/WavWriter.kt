package com.patronhubdevs.modernclock.core.audio

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Minimal 16-bit mono PCM WAV encoder. */
object WavWriter {
    fun encode(samples: ShortArray, sampleRate: Int): ByteArray {
        val dataLen = samples.size * 2
        val buf = ByteBuffer.allocate(44 + dataLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray()).putInt(36 + dataLen).put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
        buf.put("data".toByteArray()).putInt(dataLen)
        for (s in samples) buf.putShort(s)
        return buf.array()
    }

    fun write(out: java.io.OutputStream, samples: ShortArray, sampleRate: Int) = out.write(encode(samples, sampleRate))
}
