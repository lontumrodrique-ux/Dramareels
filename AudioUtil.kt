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

    fun resample(src: ShortArray, from: Int, to: Int): ShortArray {
        if (from == to || src.isEmpty()) return src
        val n = (src.size.toLong() * to / from).toInt()
        val ratio = from.toDouble() / to
        // smooth (windowed sinc) conversion: joining the dots with straight lines makes voices sound metallic
        val half = 12
        val steps = 256
        val cut = minOf(1.0, to.toDouble() / from) * 0.96
        val table = Array(steps + 1) { p ->
            val fr = p.toDouble() / steps
            val w = FloatArray(half * 2) { k ->
                val d = k - half + 1 - fr
                val s = if (abs(d) < 1e-9) cut else sin(PI * d * cut) / (PI * d)
                val e = d / half
                (s * (if (abs(e) >= 1) 0.0 else 0.42 + 0.5 * kotlin.math.cos(PI * e) + 0.08 * kotlin.math.cos(2 * PI * e))).toFloat()
            }
            val sum = w.sum()
            FloatArray(w.size) { w[it] / sum }
        }
        return ShortArray(n) { i ->
            val x = i * ratio
            val i0 = x.toInt()
            val w = table[((x - i0) * steps + 0.5).toInt()]
            var s = 0f
            for (k in w.indices) {
                val j = i0 + k - half + 1
                if (j >= 0 && j < src.size) s += src[j] * w[k]
            }
            s.toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    /** Wraps raw 16-bit mono sound in a .wav header. */
    fun wavBytes(pcm: ByteArray, sampleRate: Int): ByteArray {
        val b = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(pcm.size).put(pcm)
        return b.array()
    }

    fun toWav(pcm: ShortArray): ByteArray {
        val b = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) b.putShort(s)
        return wavBytes(b.array(), RATE)
    }

    /** Every line equally loud and full, without distortion or clicks at the edges. */
    fun level(pcm: ShortArray, loudness: Float = 4600f): ShortArray {
        val win = RATE / 50
        if (pcm.size < win * 2) return pcm
        val r = FloatArray(pcm.size / win) { i ->
            var s = 0.0
            for (j in i * win until (i + 1) * win) { val v = pcm[j].toDouble(); s += v * v }
            kotlin.math.sqrt(s / win).toFloat()
        }
        val top = r.maxOrNull() ?: 0f
        if (top < 60f) return pcm
        val speech = r.filter { it > top * 0.15f }
        val gain = (loudness / speech.average()).coerceIn(0.2, 8.0)
        val fade = RATE / 125
        return ShortArray(pcm.size) { i ->
            var v = pcm[i] * gain / 32768.0
            val a = abs(v)
            if (a > 0.6) v = (if (v < 0) -1 else 1) * (0.6 + 0.35 * kotlin.math.tanh((a - 0.6) / 0.35))
            val edge = minOf(i, pcm.size - 1 - i)
            if (edge < fade) v *= edge.toDouble() / fade
            (v * 32767).toInt().toShort()
        }
    }

    /** Shortens silences inside a line so the joke keeps moving. [keep] = longest pause left, in seconds. */
    fun tighten(pcm: ShortArray, keep: Float): ShortArray {
        val win = RATE / 100
        val n = pcm.size / win
        if (n < 20) return pcm
        val r = FloatArray(n) { i -> var s = 0.0; for (j in i * win until (i + 1) * win) { val v = pcm[j].toDouble(); s += v * v }; kotlin.math.sqrt(s / win).toFloat() }
        val quiet = maxOf((r.maxOrNull() ?: 0f) * 0.03f, 30f)
        val most = (keep * 100).toInt()
        val out = PcmBuilder()
        var i = 0; var from = 0
        while (i < n) {
            if (r[i] > quiet) { i++; continue }
            var j = i
            while (j < n && r[j] <= quiet) j++
            if (j - i > most && i > 0 && j < n) { out.add(pcm.copyOfRange(from * win, (i + most / 2) * win)); from = j - (most - most / 2) }
            i = j
        }
        if (from == 0) return pcm
        out.add(pcm.copyOfRange(from * win, pcm.size))
        return out.toArray()
    }

    /** Final loudness, as loud as the popular reels, with a limiter so nothing distorts. */
    fun master(pcm: ShortArray, target: Float = 6900f) {
        val win = RATE * 2 / 5
        val blocks = (0 until pcm.size / win).map { b -> var s = 0.0; for (j in b * win until (b + 1) * win) { val v = pcm[j].toDouble(); s += v * v }; kotlin.math.sqrt(s / win) }
        val top = blocks.maxOrNull() ?: return
        val voiced = blocks.filter { it > top * 0.18 }
        if (top < 50 || voiced.isEmpty()) return
        val gain = (target / kotlin.math.sqrt(voiced.sumOf { it * it } / voiced.size)).coerceIn(0.4, 4.0)
        val hop = 128
        val limit = 30000.0
        val need = DoubleArray(pcm.size / hop + 1) { b -> var m = 1.0; for (j in b * hop until minOf(pcm.size, (b + 1) * hop)) m = maxOf(m, abs(pcm[j].toInt()) * gain); minOf(1.0, limit / m) }
        // look ahead a few milliseconds and let go slowly
        val soft = DoubleArray(need.size)
        var g = 1.0
        for (b in need.indices) { var m = 1.0; for (k in b..minOf(need.size - 1, b + 3)) m = minOf(m, need[k]); g = if (m < g) m else g + (m - g) * 0.03; soft[b] = g }
        for (i in pcm.indices) { val b = i / hop; val f = (i % hop) / hop.toDouble(); val a = soft[b]; val z = soft[minOf(soft.size - 1, b + 1)]; pcm[i] = (pcm[i] * gain * (a + (z - a) * f)).toInt().coerceIn(-32000, 32000).toShort() }
    }

    /** A wooden knock (the judge's gavel) added to the sound at [at]. */
    fun knock(pcm: ShortArray, at: Int) {
        val n = RATE / 6
        for (i in 0 until n) {
            val j = at + i
            if (j < 0 || j >= pcm.size) continue
            val t = i.toDouble() / RATE
            val v = sin(2 * PI * 310 * t) * Math.exp(-t * 38) * 9000 + sin(2 * PI * 760 * t) * Math.exp(-t * 70) * 6000 + sin(2 * PI * 1930 * t) * Math.exp(-t * 160) * 5000
            pcm[j] = (pcm[j] + v).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    /** Music under the voices: it drops while somebody speaks. */
    fun mixUnder(voice: ShortArray, music: ShortArray): ShortArray {
        val out = ShortArray(voice.size)
        var level = 0f
        var g = 0.8f
        for (i in voice.indices) {
            val a = abs(voice[i].toInt()).toFloat()
            level = if (a > level) level + (a - level) * 0.01f else level * 0.99995f
            val want = if (level > 500f) 0.3f else 0.8f
            g += (want - g) * 0.0002f
            val m = if (i < music.size) music[i] * g else 0f
            out[i] = (voice[i] + m).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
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
