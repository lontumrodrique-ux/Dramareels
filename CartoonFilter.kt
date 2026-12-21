package com.lontum.dramareels

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Cartoon filter that runs on the phone's processor (works on every phone).
 * Kuwahara smoothing (painted look, sharp edges) using summed tables so it stays fast,
 * then stronger colours, fewer colour steps and black ink outlines.
 * Modes: 0 flat cartoon, 1 cartoon, 2 anime, 3 comic book, 4 pencil sketch.
 */
class CartoonFilter(private val w: Int, private val h: Int) {
    private val n = w * h
    private val W1 = w + 1
    private val sR = IntArray(W1 * (h + 1))
    private val sG = IntArray(W1 * (h + 1))
    private val sB = IntArray(W1 * (h + 1))
    private val sL = IntArray(W1 * (h + 1))
    private val sLL = LongArray(W1 * (h + 1))
    private val lum = IntArray(n)
    private val outR = IntArray(n)
    private val outG = IntArray(n)
    private val outB = IntArray(n)
    private val ol = IntArray(n)

    fun apply(src: IntArray, dst: IntArray, mode: Int) {
        // summed-area tables
        for (y in 0 until h) {
            var rr = 0; var gg = 0; var bb = 0; var ll = 0; var l2 = 0L
            val row = y * w
            val o = (y + 1) * W1
            val up = y * W1
            for (x in 0 until w) {
                val c = src[row + x]
                val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                val l = (r * 77 + g * 150 + b * 29) shr 8
                lum[row + x] = l
                rr += r; gg += g; bb += b; ll += l; l2 += (l * l).toLong()
                sR[o + x + 1] = sR[up + x + 1] + rr
                sG[o + x + 1] = sG[up + x + 1] + gg
                sB[o + x + 1] = sB[up + x + 1] + bb
                sL[o + x + 1] = sL[up + x + 1] + ll
                sLL[o + x + 1] = sLL[up + x + 1] + l2
            }
        }
        val rad = when (mode) { 0 -> 4; 2 -> 5; 3 -> 3; else -> 3 }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var best = Long.MAX_VALUE
                var br = 0; var bg = 0; var bbv = 0
                for (q in 0 until 4) {
                    val x0 = if (q and 1 == 0) max(0, x - rad) else x
                    val x1 = if (q and 1 == 0) x else min(w - 1, x + rad)
                    val y0 = if (q < 2) max(0, y - rad) else y
                    val y1 = if (q < 2) y else min(h - 1, y + rad)
                    val a = y0 * W1 + x0; val b = y0 * W1 + x1 + 1; val c = (y1 + 1) * W1 + x0; val d = (y1 + 1) * W1 + x1 + 1
                    val cnt = (x1 - x0 + 1) * (y1 - y0 + 1)
                    val sl = (sL[d] - sL[b] - sL[c] + sL[a]).toLong()
                    val sll = sLL[d] - sLL[b] - sLL[c] + sLL[a]
                    val v = (sll * cnt - sl * sl) / cnt  // variance * cnt
                    if (v < best) {
                        best = v
                        br = (sR[d] - sR[b] - sR[c] + sR[a]) / cnt
                        bg = (sG[d] - sG[b] - sG[c] + sG[a]) / cnt
                        bbv = (sB[d] - sB[b] - sB[c] + sB[a]) / cnt
                    }
                }
                val i = y * w + x
                outR[i] = br; outG[i] = bg; outB[i] = bbv
                ol[i] = (br * 77 + bg * 150 + bbv * 29) shr 8
            }
        }
        val sat = when (mode) { 0 -> 1.55f; 2 -> 1.45f; 3 -> 1.6f; else -> 1.3f }
        val levels = when (mode) { 0 -> 4f; 1 -> 6f; 2 -> 8f; 3 -> 3f; else -> 6f }
        val inkLo = when (mode) { 0 -> 34f; 1 -> 40f; 2 -> 55f; 3 -> 28f; else -> 22f }
        val inkHi = inkLo + 60f
        val inkMax = when (mode) { 2 -> 0.6f; 4 -> 0.9f; else -> 0.92f }
        for (y in 0 until h) {
            val ym = max(0, y - 1) * w; val y0 = y * w; val yp = min(h - 1, y + 1) * w
            for (x in 0 until w) {
                val xm = max(0, x - 1); val xp = min(w - 1, x + 1)
                // Sobel edges on the smoothed picture
                val gx = -ol[ym + xm] - 2 * ol[y0 + xm] - ol[yp + xm] + ol[ym + xp] + 2 * ol[y0 + xp] + ol[yp + xp]
                val gy = -ol[ym + xm] - 2 * ol[ym + x] - ol[ym + xp] + ol[yp + xm] + 2 * ol[yp + x] + ol[yp + xp]
                val mag = sqrt((gx * gx + gy * gy).toFloat())
                val ink = (((mag - inkLo) / (inkHi - inkLo)).coerceIn(0f, 1f)) * inkMax
                val i = y0 + x
                var r = outR[i].toFloat(); var g = outG[i].toFloat(); var b = outB[i].toFloat()
                val l = ol[i].toFloat()
                if (mode == 4) {
                    // pencil sketch on cream paper with a light colour wash
                    val wash = 0.3f
                    r = 248f * (1 - wash) + r * wash; g = 242f * (1 - wash) + g * wash; b = 230f * (1 - wash) + b * wash
                    var k = 1f - ink
                    if (l < 110 && ((x + y) % 6) < 2) k *= 0.8f
                    if (l < 60 && ((x - y + 600) % 6) < 2) k *= 0.8f
                    dst[i] = rgb(r * k, g * k, b * k)
                    continue
                }
                // stronger colours
                r = l + (r - l) * sat; g = l + (g - l) * sat; b = l + (b - l) * sat
                // fewer colour steps (posterize brightness, keep the colour)
                val lv = (l / 255f) * levels
                val fl = lv.toInt().toFloat()
                val fr = lv - fl
                val step = if (fr < 0.3f) 0f else if (fr > 0.7f) 1f else (fr - 0.3f) / 0.4f
                val lq = ((fl + step) / levels) * 255f
                val mix = if (mode == 2) 0.55f else 0.85f
                val scale = (l + (lq - l) * mix) / max(l, 6f)
                r *= scale; g *= scale; b *= scale
                if (mode == 0) { r = r * 0.9f + 25f; g = g * 0.9f + 25f; b = b * 0.9f + 25f }
                if (mode == 2) { r = r * 0.92f + 22f; g = g * 0.92f + 22f; b = b * 0.92f + 26f }
                if (mode == 3 && l < 115) {
                    val cx = (x % 7) - 3; val cy = (y % 7) - 3
                    if (cx * cx + cy * cy < ((115 - l) / 115f * 14f)) { r *= 0.55f; g *= 0.55f; b *= 0.55f }
                }
                val k = 1f - ink
                dst[i] = rgb(r * k + 18f * ink, g * k + 14f * ink, b * k + 16f * ink)
            }
        }
    }

    private fun rgb(r: Float, g: Float, b: Float): Int =
        (0xFF shl 24) or (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)

    @Suppress("unused")
    private fun dummy() = abs(0)
}
