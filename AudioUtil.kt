package com.lontum.dramareels

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

object AudioUtil {
    const val RATE = 44100

    /** Reads a TTS .wav file and returns mono 16-bit samples at 44.1 kHz. */
    fun readWav(f: File): ShortArray {
        if (!f.exists() || f.length() < 46) return ShortArray(0)
        val b = f.readBytes()
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var sr = 22050
        var ch = 1
        var bits = 16
        var dataOff = -1
        var dataLen = 0
        while (pos + 8 <= b.size) {
            val id = String(b, pos, 4, Charsets.US_ASCII)
            val len = bb.getInt(pos + 4)
            if (id == "fmt " && pos + 24 <= b.size) {
                ch = bb.getShort(pos + 10).toInt().coerceAtLeast(1)
                sr = bb.getInt(pos + 12)
                bits = bb.getShort(pos + 22).toInt()
            } else if (id == "data") {
                dataOff = pos + 8
                dataLen = if (len <= 0 || dataOff + len > b.size) b.size - dataOff else len
                break
            }
            if (len < 0) break
            pos += 8 + len + (len and 1)
        }
        if (dataOff < 0 || sr <= 0) return ShortArray(0)
        val mono: ShortArray = when (bits) {
            16 -> {
                val frames = dataLen / (2 * ch)
                ShortArray(frames) { i ->
                    var s = 0
                    for (c in 0 until ch) s += bb.getShort(dataOff + (i * ch + c) * 2)
                    (s / ch).toShort()
                }
            }
            8 -> {
                val frames = dataLen / ch
                ShortArray(frames) { i -> (((b[dataOff + i * ch].toInt() and 0xFF) - 128) shl 8).toShort() }
            }
            else -> return ShortArray(0)
        }
        return resample(mono, sr, RATE)
    }

    private fun resample(src: ShortArray, from: Int, to: Int): ShortArray {
        if (from == to || src.isEmpty()) return src
        val n = (src.size.toLong() * to / from).toInt()
        val ratio = from.toDouble() / to
        return ShortArray(n) { i ->
            val x = i * ratio
            val i0 = x.toInt().coerceAtMost(src.size - 1)
            val i1 = (i0 + 1).coerceAtMost(src.size - 1)
            val fr = x - i0
            (src[i0] * (1 - fr) + src[i1] * fr).toInt().toShort()
        }
    }

    /** Cuts the silence TTS engines add at the start and end, so the drama feels fast. */
    fun trim(pcm: ShortArray, threshold: Int = 350): ShortArray {
        if (pcm.isEmpty()) return pcm
        var a = 0
        while (a < pcm.size && abs(pcm[a].toInt()) < threshold) a++
        var z = pcm.size - 1
        while (z > a && abs(pcm[z].toInt()) < threshold) z--
        if (a >= z) return ShortArray(0)
        val margin = RATE / 25
        a = (a - margin).coerceAtLeast(0)
        z = (z + margin).coerceAtMost(pcm.size - 1)
        return pcm.copyOfRange(a, z + 1)
    }

    /** Soft background pad music generated on the phone (no copyright problems). */
    fun musicPad(n: Int, genre: String): ShortArray {
        val g = genre.lowercase()
        val dark = listOf("thriller", "revenge", "mystery", "ghost", "supernatural", "betrayal").any { g.contains(it) }
        val chords: List<IntArray> = if (dark)
            listOf(intArrayOf(45, 57, 60, 64), intArrayOf(41, 53, 57, 60), intArrayOf(40, 52, 56, 59), intArrayOf(45, 57, 60, 64))
        else
            listOf(intArrayOf(45, 57, 60, 64), intArrayOf(41, 53, 57, 60), intArrayOf(48, 55, 60, 64), intArrayOf(43, 55, 59, 62))
        fun hz(m: Int) = 440.0 * 2.0.pow((m - 69) / 12.0)
        val out = ShortArray(n)
        val chordLen = 8 * RATE
        val phase = DoubleArray(4)
        val gains = doubleArrayOf(0.34, 0.24, 0.22, 0.20)
        val amp = 1700.0
        val fade = 2 * RATE
        for (i in 0 until n) {
            val ci = (i / chordLen) % chords.size
            val pos = (i % chordLen).toDouble() / chordLen
            val chord = chords[ci]
            var s = 0.0
            for (k in 0 until 4) {
                phase[k] += 2 * PI * hz(chord[k]) / RATE
                if (phase[k] > 2 * PI) phase[k] -= 2 * PI
                s += sin(phase[k]) * gains[k]
            }
            val swell = 0.55 + 0.45 * sin(PI * pos)
            val trem = 0.9 + 0.1 * sin(2 * PI * i / (RATE * 3.0))
            var env = swell * trem
            if (i < fade) env *= i.toDouble() / fade
            if (i > n - fade) env *= (n - i).toDouble() / fade
            out[i] = (s * amp * env).toInt().toShort()
        }
        return out
    }

    fun mix(voice: ShortArray, music: ShortArray): ShortArray =
        ShortArray(voice.size) { i ->
            val m = if (i < music.size) music[i].toInt() else 0
            (voice[i] + m).coerceIn(-32768, 32767).toShort()
        }
}

/** Growable array of audio samples. */
class PcmBuilder {
    private var data = ShortArray(RATE_START)
    var size = 0
        private set

    fun add(s: ShortArray) {
        ensure(size + s.size)
        System.arraycopy(s, 0, data, size, s.size)
        size += s.size
    }

    fun silence(samples: Int) {
        ensure(size + samples)
        size += samples // already zero
    }

    private fun ensure(n: Int) {
        if (n > data.size) data = data.copyOf(maxOf(n, data.size * 2))
    }

    fun toArray(): ShortArray = data.copyOf(size)

    companion object { private const val RATE_START = AudioUtil.RATE * 30 }
}
