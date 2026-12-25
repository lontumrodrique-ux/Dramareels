package com.lontum.dramareels

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.sin

/**
 * Indoor sets drawn like an animated series: a room seen into its corner, with a ceiling, two walls,
 * a tiled floor and things hanging on the walls in perspective. Designed on a 720 x 1280 canvas.
 */
class Rooms(private val c: Canvas, private val night: Boolean) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val tx = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER }
    private val ink = 0xFF4A4038.toInt()
    private val cx = 372f
    private val top = floatArrayOf(150f, 212f, 118f)        // where wall meets ceiling: left edge, corner, right edge
    private val bot = floatArrayOf(842f, 792f, 852f)        // where wall meets floor

    companion object { val names = listOf("living_room", "bedroom", "office", "classroom", "restaurant", "hospital", "kitchen", "police_station") }

    fun draw(place: String) {
        when (place) {
            "bedroom" -> bedroom(); "office" -> office(); "classroom" -> classroom(); "restaurant" -> restaurant()
            "hospital" -> hospital(); "kitchen" -> kitchen(); "police_station" -> police(); else -> living()
        }
    }

    // ---------------------------------------------------------------- tools
    private fun n(col: Int): Int = if (!night) col else Color.rgb((Color.red(col) * 0.56f).toInt(), (Color.green(col) * 0.60f).toInt(), (Color.blue(col) * 0.82f).toInt())
    private fun sh(col: Int, k: Float) = ToonCharacter.shade(col, k)
    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun fill(path: Path, col: Int, line: Float = 2.6f, raw: Boolean = false) {
        p.shader = null; p.color = if (raw) col else n(col); c.drawPath(path, p)
        if (line > 0f) { s.color = if (night) 0xFF1E1C2C.toInt() else ink; s.strokeWidth = line; c.drawPath(path, s) }
    }
    private fun poly(vararg v: Float): Path { val q = Path(); q.moveTo(v[0], v[1]); var i = 2; while (i < v.size) { q.lineTo(v[i], v[i + 1]); i += 2 }; q.close(); return q }
    private fun rr(l: Float, t: Float, r: Float, b: Float, rad: Float): Path { val q = Path(); q.addRoundRect(RectF(l, t, r, b), rad, rad, Path.Direction.CW); return q }
    private fun line(x: Float, y: Float, x2: Float, y2: Float, col: Int, w: Float) { s.color = n(col); s.strokeWidth = w; c.drawLine(x, y, x2, y2, s) }
    private fun dot(x: Float, y: Float, r: Float, col: Int, l: Float = 0f) { p.shader = null; p.color = n(col); c.drawCircle(x, y, r, p); if (l > 0f) { s.color = if (night) 0xFF1E1C2C.toInt() else ink; s.strokeWidth = l; c.drawCircle(x, y, r, s) } }

    /** A point on the left (0) or right (1) wall; u goes left to right, v goes top to bottom. */
    private fun wx(side: Int, u: Float) = if (side == 0) cx * u else cx + (720f - cx) * u
    private fun wy(side: Int, u: Float, v: Float) = mix(mix(top[side], top[side + 1], u), mix(bot[side], bot[side + 1], u), v)
    private fun quad(side: Int, u0: Float, v0: Float, u1: Float, v1: Float) =
        poly(wx(side, u0), wy(side, u0, v0), wx(side, u1), wy(side, u1, v0), wx(side, u1), wy(side, u1, v1), wx(side, u0), wy(side, u0, v1))

    /** A box standing on the floor, seen slightly from above: front face, top and side. */
    private fun prism(l: Float, t: Float, r: Float, b: Float, dx: Float, dy: Float, col: Int) {
        fill(poly(l, t, l + dx, t - dy, r + dx, t - dy, r, t), sh(col, 1.14f))
        if (dx > 0) fill(poly(r, t, r + dx, t - dy, r + dx, b - dy, r, b), sh(col, 0.78f)) else fill(poly(l, t, l + dx, t - dy, l + dx, b - dy, l, b), sh(col, 0.78f))
        fill(poly(l, t, r, t, r, b, l, b), col)
    }
    private fun shadow(x: Float, y: Float, w: Float, h: Float) { p.shader = null; p.color = Color.argb(38, 20, 20, 30); c.drawOval(x - w, y - h, x + w, y + h, p) }

    private fun shell(left: Int, right: Int, floor: Int, ceiling: Int = 0xFFE4E2DC.toInt(), tiles: Boolean = true, skirt: Int = 0xFFD9D2C4.toInt(), panel: Boolean = true) {
        // ceiling
        val ce = poly(0f, 0f, 720f, 0f, 720f, top[2], cx, top[1], 0f, top[0]); fill(ce, ceiling, 0f)
        c.save(); c.clipPath(ce)
        for (k in 0..7) { line(-40f, top[0] - 34f - k * 46f, 760f, top[0] - 34f - k * 46f + 800f * 0.167f, sh(ceiling, 0.86f), 2f); line(-40f, top[1] + 62f - k * 62f, 760f, top[1] + 62f - k * 62f - 800f * 0.27f, sh(ceiling, 0.86f), 2f) }
        if (panel) { p.shader = null; p.color = if (night) 0xFFFFF0C2.toInt() else 0xFFFFFDF0.toInt(); val lp = poly(236f, 92f, 338f, 42f, 466f, 74f, 364f, 124f); c.drawPath(lp, p); s.color = n(sh(ceiling, 0.7f)); s.strokeWidth = 3f; c.drawPath(lp, s) }
        c.restore()
        // walls
        val lw = poly(0f, top[0], cx, top[1], cx, bot[1], 0f, bot[0]); val rw = poly(cx, top[1], 720f, top[2], 720f, bot[2], cx, bot[1])
        fill(lw, sh(left, 0.95f), 0f); fill(rw, right, 0f)
        // a little darkness in the corner gives depth
        p.color = Color.BLACK; p.shader = LinearGradient(cx - 110f, 0f, cx, 0f, Color.argb(0, 60, 50, 40), Color.argb(34, 60, 50, 40), Shader.TileMode.CLAMP); c.drawPath(lw, p)
        p.shader = LinearGradient(cx, 0f, cx + 110f, 0f, Color.argb(24, 60, 50, 40), Color.argb(0, 60, 50, 40), Shader.TileMode.CLAMP); c.drawPath(rw, p); p.shader = null
        // floor
        val fl = poly(0f, bot[0], cx, bot[1], 720f, bot[2], 720f, 1280f, 0f, 1280f)
        p.color = Color.BLACK; p.shader = LinearGradient(0f, 800f, 0f, 1280f, n(sh(floor, 1.04f)), n(sh(floor, 0.88f)), Shader.TileMode.CLAMP); c.drawPath(fl, p); p.shader = null
        c.save(); c.clipPath(fl)
        if (tiles) { var d = 0f; var g = 46f; while (d < 760f) { d += g; g *= 1.17f; line(-10f, bot[0] + d, 730f, bot[0] + d - 740f * 0.134f, sh(floor, 0.86f), 2.2f); line(-10f, bot[1] + d - cx * 0.172f, 730f, bot[1] + d - cx * 0.172f + 740f * 0.172f, sh(floor, 0.86f), 2.2f) } }
        c.restore()
        // skirting boards and room edges
        fill(quad(0, 0f, 0.965f, 1f, 1f), skirt, 1.8f); fill(quad(1, 0f, 0.965f, 1f, 1f), skirt, 1.8f)
        for (q in listOf(floatArrayOf(0f, top[0], cx, top[1]), floatArrayOf(cx, top[1], 720f, top[2]), floatArrayOf(cx, top[1], cx, bot[1]))) line(q[0], q[1], q[2], q[3], sh(left, 0.62f), 2.6f)
    }

    /** Light from a window lying on the floor. */
    private fun sun(x: Float, y: Float) {
        if (night) return
        p.shader = null; p.color = Color.argb(88, 255, 250, 214)
        for (i in 0..1) for (j in 0..1) { val a = x + i * 112f - j * 62f; val b = y + j * 58f + i * 16f; c.drawPath(poly(a, b, a + 100f, b + 14f, a + 44f, b + 64f, a - 56f, b + 50f), p) }
    }

    private fun window(side: Int, u0: Float, v0: Float, u1: Float, v1: Float, city: Boolean = false, curtain: Int? = null) {
        val m = 0.022f
        fill(quad(side, u0 - m * 1.6f, v0 - m, u1 + m * 1.6f, v1 + m), 0xFFF3EDE0.toInt())
        val g = quad(side, u0, v0, u1, v1)
        c.save(); c.clipPath(g)
        val y0 = wy(side, u0, v0) - 40f; val y1 = wy(side, u0, v1) + 40f; val x0 = wx(side, u0); val x1 = wx(side, u1)
        p.color = Color.BLACK
        p.shader = LinearGradient(0f, y0, 0f, y1, if (night) 0xFF0D1838.toInt() else 0xFF6BBDEB.toInt(), if (night) 0xFF2C447A.toInt() else 0xFFCDEBF8.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(x0, y0, x1, y1, p); p.shader = null
        if (night) {
            p.color = 0xFFF8F2CC.toInt(); c.drawCircle(mix(x0, x1, 0.7f), mix(y0, y1, 0.33f), 24f, p); p.color = 0xFF13214A.toInt(); c.drawCircle(mix(x0, x1, 0.7f) + 11f, mix(y0, y1, 0.33f) - 6f, 21f, p)
            p.color = Color.WHITE; for (i in 0 until 9) c.drawCircle(mix(x0, x1, (i * 0.37f) % 1f), mix(y0, y1, 0.15f + (i * 0.23f) % 0.6f), 2f, p)
        } else {
            p.color = Color.WHITE
            for (k in 0..1) { val x = mix(x0, x1, 0.38f + 0.4f * k); val y = mix(y0, y1, 0.36f + 0.2f * k); c.drawCircle(x, y, 17f, p); c.drawCircle(x + 22f, y - 8f, 22f, p); c.drawCircle(x + 46f, y, 16f, p); c.drawRoundRect(RectF(x - 16f, y, x + 62f, y + 16f), 8f, 8f, p) }
        }
        if (city) { var x = x0; var i = 0; while (x < x1) { val w = 30f + (i * 17) % 22; val h = (y1 - y0) * (0.25f + ((i * 37) % 30) / 100f); p.color = n(if (i % 2 == 0) 0xFF8FA6BF.toInt() else 0xFF7690AE.toInt()); c.drawRect(x, y1 - h, x + w, y1, p)
            p.color = if (night) 0xFFFFDC7A.toInt() else 0xFFC9DBEA.toInt(); var yy = y1 - h + 9f; while (yy < y1) { var xx = x + 6f; while (xx < x + w - 6f) { if ((i + xx.toInt() + yy.toInt()) % 3 != 0) c.drawRect(xx, yy, xx + 5f, yy + 7f, p); xx += 11f }; yy += 15f }; x += w + 3f; i++ } }
        c.restore()
        s.color = if (night) 0xFF1E1C2C.toInt() else ink; s.strokeWidth = 2.6f; c.drawPath(g, s)
        val um = (u0 + u1) / 2f; val vm = (v0 + v1) / 2f
        fill(quad(side, um - 0.013f, v0, um + 0.013f, v1), 0xFFF3EDE0.toInt(), 1.8f); fill(quad(side, u0, vm - 0.008f, u1, vm + 0.008f), 0xFFF3EDE0.toInt(), 1.8f)
        fill(quad(side, u0 - 0.06f, v1 + m, u1 + 0.06f, v1 + m + 0.02f), 0xFFE8DFCC.toInt())
        if (curtain != null) {
            for (k in 0..1) {
                val a = if (k == 0) u0 - 0.13f else u1 - 0.05f; val b = a + 0.18f
                val q = Path(); val yT = v0 - 0.05f; val yB = v1 + 0.12f
                q.moveTo(wx(side, a), wy(side, a, yT)); q.lineTo(wx(side, b), wy(side, b, yT))
                val inn = if (k == 0) b - 0.07f else b; val out = if (k == 0) a else a + 0.07f
                q.quadTo(wx(side, inn), wy(side, inn, 0.35f), wx(side, inn), wy(side, inn, yB)); q.lineTo(wx(side, out), wy(side, out, yB)); q.quadTo(wx(side, out), wy(side, out, 0.35f), wx(side, a), wy(side, a, yT)); q.close()
                fill(q, curtain)
                for (e in 1..3) { val u = mix(out, inn, e / 4f); line(wx(side, mix(a, b, e / 4f)), wy(side, u, yT + 0.02f), wx(side, u), wy(side, u, yB - 0.01f), sh(curtain, 0.8f), 2.4f) }
            }
            fill(quad(side, u0 - 0.17f, v0 - 0.068f, u1 + 0.17f, v0 - 0.048f), 0xFF8A5F3C.toInt())
        }
    }

    private fun clock(side: Int, u: Float, v: Float, r: Float = 44f) {
        val x = wx(side, u); val y = wy(side, u, v)
        dot(x, y, r, 0xFF5F93A8.toInt(), 3f); dot(x, y, r - 8f, 0xFFFBFAF4.toInt(), 1.6f)
        for (i in 0 until 12) { val a = i * 0.5236f; line(x + cos(a) * (r - 15f), y + sin(a) * (r - 15f), x + cos(a) * (r - 11f), y + sin(a) * (r - 11f), 0xFF333333.toInt(), 2.6f) }
        line(x, y, x - 13f, y - 11f, 0xFF222222.toInt(), 4f); line(x, y, x + 1f, y - r + 18f, 0xFF222222.toInt(), 3f)
    }

    private fun flag(side: Int, u0: Float, v0: Float, u1: Float, v1: Float) {
        val cols = intArrayOf(0xFF1D8A5F.toInt(), 0xFFD63A3A.toInt(), 0xFFF6CF3F.toInt())
        for (i in 0..2) fill(quad(side, mix(u0, u1, i / 3f), v0, mix(u0, u1, (i + 1) / 3f), v1), cols[i], 0f)
        val um = (u0 + u1) / 2f; val x = wx(side, um); val y = wy(side, um, (v0 + v1) / 2f); val r = (wx(side, u1) - wx(side, u0)) * 0.12f
        val st = Path(); for (k in 0 until 10) { val a = -1.5708f + k * 0.62832f; val q = if (k % 2 == 0) r else r * 0.42f; if (k == 0) st.moveTo(x + cos(a) * q, y + sin(a) * q) else st.lineTo(x + cos(a) * q, y + sin(a) * q) }; st.close(); fill(st, 0xFFF6CF3F.toInt(), 0f)
        s.color = if (night) 0xFF1E1C2C.toInt() else ink; s.strokeWidth = 2.4f; c.drawPath(quad(side, u0, v0, u1, v1), s)
        for (k in 1..2) { val u = mix(u0, u1, k * 0.36f); line(wx(side, u), wy(side, u, v0 + 0.02f), wx(side, u) + 6f, wy(side, u, v1 - 0.02f), 0x22000000, 5f) }
    }

    private fun picture(side: Int, u0: Float, v0: Float, u1: Float, v1: Float, kind: Int) {
        fill(quad(side, u0, v0, u1, v1), 0xFF9A6A40.toInt()); val e = 0.025f
        val q = quad(side, u0 + e, v0 + e * 0.6f, u1 - e, v1 - e * 0.6f); fill(q, if (kind == 0) 0xFFF7C983.toInt() else 0xFFFAF6EA.toInt(), 1.6f)
        c.save(); c.clipPath(q); val x0 = wx(side, u0); val x1 = wx(side, u1); val yb = wy(side, u0, v1); val yt = wy(side, u0, v0)
        if (kind == 0) { dot(mix(x0, x1, 0.68f), mix(yt, yb, 0.36f), 15f, 0xFFFFF3C4.toInt()); fill(poly(x0, yb + 30f, mix(x0, x1, 0.35f), mix(yt, yb, 0.42f), mix(x0, x1, 0.7f), yb + 30f), 0xFF5E9A6B.toInt(), 0f); fill(poly(mix(x0, x1, 0.3f), yb + 30f, mix(x0, x1, 0.75f), mix(yt, yb, 0.55f), x1 + 30f, yb + 30f), 0xFF47815A.toInt(), 0f) }
        else for (k in 0..3) line(mix(x0, x1, 0.22f), mix(yt, yb, 0.3f + k * 0.13f), mix(x0, x1, 0.78f - 0.1f * (k % 2)), mix(yt, yb, 0.3f + k * 0.13f), 0xFF9A958A.toInt(), 3f)
        c.restore()
    }

    private fun plant(x: Float, y: Float, k: Float) {
        shadow(x, y, 52f * k, 10f * k)
        for (i in 0 until 9) {
            val a = -2.75f + i * 0.30f; val e = (120f + (i * 31) % 40) * k; val ex = x + cos(a) * e; val ey = y - 74f * k + sin(a) * e; val nx = -sin(a) * 17f * k; val ny = cos(a) * 17f * k; val mx = (x + ex) / 2f; val my = (y - 74f * k + ey) / 2f - 8f * k
            val q = Path(); q.moveTo(x, y - 70f * k); q.quadTo(mx + nx, my + ny, ex, ey); q.quadTo(mx - nx, my - ny, x, y - 70f * k); q.close(); fill(q, if (i % 2 == 0) 0xFF4FA35C.toInt() else 0xFF67B871.toInt(), 2.2f)
        }
        fill(poly(x - 34f * k, y - 72f * k, x + 34f * k, y - 72f * k, x + 25f * k, y, x - 25f * k, y), 0xFFC8714A.toInt()); fill(rr(x - 39f * k, y - 82f * k, x + 39f * k, y - 64f * k, 4f), 0xFFD9835A.toInt())
    }

    private fun glow(x: Float, y: Float, r: Float) { p.color = Color.BLACK; p.shader = RadialGradient(x, y, r, Color.argb(120, 255, 220, 140), Color.argb(0, 255, 220, 140), Shader.TileMode.CLAMP); c.drawCircle(x, y, r, p); p.shader = null }
    private fun text(t: String, x: Float, y: Float, size: Float, col: Int, rot: Float = 0f) { c.save(); c.rotate(rot, x, y); tx.textSize = size; tx.color = n(col); c.drawText(t, x, y, tx); c.restore() }

    // ---------------------------------------------------------------- rooms
    private fun hospital() {
        shell(0xFFEFE8D8.toInt(), 0xFFF1EADB.toInt(), 0xFFA9C6C6.toInt())
        window(0, 0.0f, 0.13f, 0.30f, 0.58f); clock(0, 0.68f, 0.17f)
        for (k in 0..2) { fill(quad(0, 0.78f, 0.40f + k * 0.09f, 0.94f, 0.47f + k * 0.09f), 0xFFBFD8E2.toInt()); fill(quad(0, 0.80f, 0.375f + k * 0.09f, 0.90f, 0.44f + k * 0.09f), if (k == 0) 0xFFF1C66B.toInt() else 0xFFE8F2F6.toInt(), 1.8f) }
        flag(1, 0.16f, 0.09f, 0.86f, 0.36f)
        fill(quad(1, 0.07f, 0.44f, 0.24f, 0.55f), 0xFFC9CDD0.toInt()); dot(wx(1, 0.15f), wy(1, 0.15f, 0.495f), 19f, 0xFF4F5C63.toInt(), 2f)
        fill(quad(1, 0.88f, 0.44f, 1.05f, 0.62f), 0xFFF8F6EE.toInt()); fill(quad(1, 0.92f, 0.49f, 0.98f, 0.55f), 0xFFE05A5A.toInt(), 0f)
        // examination bed
        shadow(250f, 924f, 250f, 14f)
        for (x in listOf(40f, 418f)) line(x, 760f, x, 918f, 0xFF8FA0A6.toInt(), 9f)
        prism(60f, 800f, 400f, 900f, 26f, 22f, 0xFFD9DDD8.toInt()); line(230f, 802f, 230f, 898f, 0xFF9AA5A5.toInt(), 3f); line(120f, 830f, 170f, 830f, 0xFF7C8A8C.toInt(), 5f); line(290f, 830f, 340f, 830f, 0xFF7C8A8C.toInt(), 5f)
        fill(poly(-10f, 736f, 330f, 716f, 470f, 618f, 470f, 656f, 340f, 764f, -10f, 784f), 0xFF6FA5AE.toInt()); fill(poly(-10f, 736f, 330f, 716f, 470f, 618f, 430f, 612f, 300f, 696f, -10f, 712f), 0xFF8FC0C6.toInt())
        val pl = Path(); pl.moveTo(300f, 690f); pl.quadTo(292f, 660f, 330f, 636f); pl.lineTo(388f, 600f); pl.quadTo(440f, 596f, 444f, 612f); pl.quadTo(420f, 650f, 366f, 680f); pl.quadTo(330f, 700f, 300f, 690f); pl.close(); fill(pl, 0xFFFBFAF6.toInt())
        sun(110f, 960f)
    }

    private fun office() {
        shell(0xFFEBDCC0.toInt(), 0xFFF0E3CA.toInt(), 0xFFC49A74.toInt(), ceiling = 0xFFEDE8DE.toInt(), skirt = 0xFFB98E66.toInt())
        window(1, 0.30f, 0.12f, 0.86f, 0.50f, city = true)
        // bookshelf on the left wall
        fill(quad(0, 0.0f, 0.10f, 0.46f, 0.965f), 0xFFA9764A.toInt())
        val bk = intArrayOf(0xFFD85B5B.toInt(), 0xFF4F86C6.toInt(), 0xFFE9B44C.toInt(), 0xFF5AA469.toInt(), 0xFF8E6BBF.toInt(), 0xFFE8E2D2.toInt())
        for (r in 0..4) { fill(quad(0, 0.02f, 0.13f + r * 0.165f, 0.43f, 0.275f + r * 0.165f), 0xFF7A5232.toInt(), 1.8f); var u = 0.04f; var i = r * 2; while (u < 0.40f) { val w = 0.034f + (i % 3) * 0.008f; fill(quad(0, u, 0.155f + r * 0.165f + (i % 2) * 0.015f, u + w, 0.275f + r * 0.165f), bk[i % 6], 1.5f); u += w + (if (i % 4 == 3) 0.05f else 0.003f); i++ } }
        clock(0, 0.74f, 0.14f); picture(0, 0.60f, 0.27f, 0.90f, 0.42f, 1); picture(1, 0.05f, 0.18f, 0.22f, 0.36f, 1)
        prism(420f, 660f, 520f, 850f, 24f, 18f, 0xFF9DA6AE.toInt()); for (k in 0..2) { line(424f, 722f + k * 62f, 516f, 722f + k * 62f, 0xFF6F7982.toInt(), 2.5f); line(456f, 690f + k * 62f, 484f, 690f + k * 62f, 0xFF59636C.toInt(), 5f) }
        plant(664f, 880f, 1.15f); sun(300f, 990f)
    }

    private fun police() {
        shell(0xFFC9D6CF.toInt(), 0xFFD6E0D8.toInt(), 0xFF9DA8A6.toInt(), ceiling = 0xFFDDE0DC.toInt(), skirt = 0xFF6F8579.toInt())
        fill(quad(0, 0f, 0.62f, 1f, 0.965f), 0xFF7FA08E.toInt(), 0f); fill(quad(1, 0f, 0.62f, 1f, 0.965f), 0xFF8BAD9B.toInt(), 0f)
        // the cell
        fill(quad(0, 0.02f, 0.14f, 0.56f, 0.965f), 0xFF3B4448.toInt()); for (k in 0..8) { val u = 0.04f + k * 0.063f; line(wx(0, u), wy(0, u, 0.14f), wx(0, u), wy(0, u, 0.965f), 0xFFB9C1C4.toInt(), 7f) }
        for (v in listOf(0.16f, 0.5f, 0.94f)) line(wx(0, 0.02f), wy(0, 0.02f, v), wx(0, 0.56f), wy(0, 0.56f, v), 0xFFA3ACB0.toInt(), 8f)
        clock(0, 0.79f, 0.16f, 38f); flag(1, 0.05f, 0.10f, 0.40f, 0.26f)
        // notice board
        fill(quad(1, 0.47f, 0.10f, 0.98f, 0.48f), 0xFFB98A5C.toInt()); fill(quad(1, 0.50f, 0.12f, 0.95f, 0.46f), 0xFFDDB98C.toInt(), 1.6f)
        for (k in 0..1) { val u = 0.53f + k * 0.21f; fill(quad(1, u, 0.15f, u + 0.17f, 0.34f), 0xFFF8F1DC.toInt(), 1.8f); text("WANTED", wx(1, u + 0.085f), wy(1, u + 0.085f, 0.185f), 12f, 0xFFB3362F.toInt(), -11f); dot(wx(1, u + 0.085f), wy(1, u + 0.085f, 0.26f), 16f, 0xFFFFFFFF.toInt(), 2f); dot(wx(1, u + 0.075f), wy(1, u + 0.075f, 0.257f), 2.6f, 0xFF222222.toInt()); dot(wx(1, u + 0.105f), wy(1, u + 0.105f, 0.257f), 2.6f, 0xFF222222.toInt()) }
        fill(quad(1, 0.56f, 0.37f, 0.72f, 0.43f), 0xFF9CC7E0.toInt(), 1.8f); fill(quad(1, 0.76f, 0.365f, 0.91f, 0.44f), 0xFFF3D873.toInt(), 1.8f)
        prism(420f, 650f, 520f, 850f, 24f, 18f, 0xFF7F8D92.toInt()); for (k in 0..2) { line(424f, 714f + k * 64f, 516f, 714f + k * 64f, 0xFF56636A.toInt(), 2.5f); line(456f, 682f + k * 64f, 484f, 682f + k * 64f, 0xFF414C52.toInt(), 5f) }
        sun(330f, 980f)
    }

    private fun bedroom() {
        shell(0xFFCFDCEC.toInt(), 0xFFD8E3F0.toInt(), 0xFFC29A78.toInt(), ceiling = 0xFFF0F0F2.toInt(), panel = false)
        window(0, 0.22f, 0.14f, 0.66f, 0.54f, curtain = 0xFFF2C6A0.toInt()); picture(1, 0.30f, 0.14f, 0.72f, 0.34f, 0)
        // bed against the right wall
        shadow(560f, 906f, 220f, 14f)
        fill(rr(424f, 520f, 760f, 720f, 30f), 0xFF9A6B45.toInt()); fill(rr(440f, 538f, 760f, 716f, 22f), 0xFFB98658.toInt(), 2f)
        fill(poly(420f, 700f, 760f, 690f, 760f, 890f, 396f, 896f), 0xFFF6F2EA.toInt())
        val pl = Path(); pl.moveTo(446f, 690f); pl.quadTo(440f, 640f, 480f, 636f); pl.lineTo(576f, 634f); pl.quadTo(604f, 640f, 596f, 690f); pl.quadTo(520f, 704f, 446f, 690f); pl.close(); fill(pl, 0xFFFFFFFF.toInt())
        fill(poly(412f, 760f, 760f, 750f, 760f, 890f, 396f, 896f), 0xFF6D9BC9.toInt()); fill(poly(414f, 744f, 760f, 734f, 760f, 768f, 410f, 780f), 0xFF8FB7DD.toInt()); for (k in 0..3) line(470f + k * 80f, 788f, 462f + k * 82f, 886f, 0xFF5A87B5.toInt(), 2.4f)
        // bedside table with a lamp
        prism(300f, 720f, 376f, 830f, 18f, 14f, 0xFFB4814F.toInt()); line(326f, 756f, 350f, 756f, 0xFF7A5230.toInt(), 5f)
        line(346f, 712f, 346f, 660f, 0xFF8C6A48.toInt(), 6f); if (night) glow(346f, 640f, 230f); fill(poly(326f, 604f, 366f, 604f, 382f, 662f, 310f, 662f), 0xFFFFE3A3.toInt(), raw = night)
        p.color = n(0xFFE9D9C2.toInt()); c.drawOval(70f, 940f, 640f, 1130f, p); s.color = n(0xFFD0B794.toInt()); s.strokeWidth = 5f; c.drawOval(96f, 956f, 614f, 1114f, s)
        sun(90f, 900f)
    }

    private fun living() {
        shell(0xFFF1D9AE.toInt(), 0xFFF6E2BC.toInt(), 0xFFC08E63.toInt(), ceiling = 0xFFF3EEE4.toInt(), skirt = 0xFFFAF4E8.toInt(), panel = false)
        window(1, 0.34f, 0.13f, 0.78f, 0.52f, curtain = 0xFFC9565C.toInt()); picture(0, 0.52f, 0.12f, 0.88f, 0.29f, 0)
        // television on a low cabinet
        fill(quad(0, 0.0f, 0.70f, 0.42f, 0.965f), 0xFF8F6040.toInt()); fill(quad(0, 0.02f, 0.78f, 0.19f, 0.94f), 0xFFA5734E.toInt(), 1.8f); fill(quad(0, 0.22f, 0.78f, 0.40f, 0.94f), 0xFFA5734E.toInt(), 1.8f)
        fill(quad(0, 0.0f, 0.36f, 0.38f, 0.67f), 0xFF2B2E36.toInt()); fill(quad(0, 0.0f, 0.38f, 0.355f, 0.65f), 0xFF4C6E8C.toInt(), 1.5f)
        // sofa
        shadow(420f, 902f, 230f, 14f)
        fill(rr(236f, 600f, 640f, 800f, 38f), 0xFF4E86A8.toInt()); fill(rr(250f, 700f, 628f, 806f, 20f), 0xFF6AA3C4.toInt()); line(438f, 706f, 438f, 800f, 0xFF3F7393.toInt(), 3f)
        fill(rr(236f, 790f, 640f, 886f, 14f), 0xFF5A93B5.toInt()); fill(rr(206f, 676f, 270f, 892f, 28f), 0xFF5F9ABC.toInt()); fill(rr(608f, 676f, 672f, 892f, 28f), 0xFF5F9ABC.toInt())
        fill(rr(286f, 640f, 366f, 712f, 16f), 0xFFF0BF4F.toInt()); fill(rr(516f, 640f, 596f, 712f, 16f), 0xFFE0708A.toInt())
        plant(694f, 900f, 0.95f)
        p.color = n(0xFFB8505A.toInt()); c.drawOval(50f, 950f, 670f, 1150f, p); s.color = n(0xFFF0C878.toInt()); s.strokeWidth = 7f; c.drawOval(82f, 970f, 638f, 1130f, s)
        if (night) glow(360f, 560f, 420f)
    }

    private fun classroom() {
        shell(0xFFDDE7C9.toInt(), 0xFFE6EED4.toInt(), 0xFFC9A67E.toInt())
        window(0, 0.06f, 0.13f, 0.44f, 0.50f); clock(0, 0.70f, 0.13f, 36f)
        fill(quad(0, 0.56f, 0.24f, 0.92f, 0.42f), 0xFFFAF6EA.toInt()); for (i in 0..5) for (j in 0..3) if (!(j == 0 && i in 1..4)) fill(quad(0, 0.585f + i * 0.053f, 0.265f + j * 0.036f, 0.63f + i * 0.053f, 0.295f + j * 0.036f), intArrayOf(0xFFF08A8A.toInt(), 0xFF8AC4F0.toInt(), 0xFFF3D26B.toInt(), 0xFF97D69B.toInt())[(i + j) % 4], 0.8f)
        fill(quad(1, 0.06f, 0.14f, 1.02f, 0.54f), 0xFFA8734A.toInt()); fill(quad(1, 0.09f, 0.16f, 1.02f, 0.52f), 0xFF3E6B57.toInt(), 1.6f)
        text("2H", 470f, 344f, 34f, 0xFFF3F5EE.toInt(), -14f); text("2", 499f, 348f, 20f, 0xFFF3F5EE.toInt(), -14f); text("+ O", 534f, 329f, 34f, 0xFFF3F5EE.toInt(), -14f); text("2", 566f, 332f, 20f, 0xFFF3F5EE.toInt(), -14f); text("→ 2H", 618f, 308f, 34f, 0xFFF3F5EE.toInt(), -14f); text("2", 664f, 307f, 20f, 0xFFF3F5EE.toInt(), -14f); text("O", 684f, 292f, 34f, 0xFFF3F5EE.toInt(), -14f)
        line(440f, 402f, 640f, 358f, 0xFFC9DCCB.toInt(), 3f); line(440f, 434f, 590f, 402f, 0xFFC9DCCB.toInt(), 3f)
        for (x in listOf(60f, 300f, 540f)) { shadow(x + 80f, 906f, 90f, 9f); for (q in listOf(x + 10f, x + 146f)) line(q, 780f, q, 900f, 0xFF77838A.toInt(), 7f); prism(x, 764f, x + 156f, 790f, 20f, 22f, 0xFFD69C62.toInt()); fill(poly(x + 40f, 760f, x + 52f, 746f, x + 106f, 746f, x + 96f, 760f), 0xFFFDFCF6.toInt(), 1.8f) }
        sun(100f, 980f)
    }

    private fun restaurant() {
        shell(0xFFE2A583.toInt(), 0xFFEDB592.toInt(), 0xFFA8704E.toInt(), ceiling = 0xFFF3E3D2.toInt(), skirt = 0xFF8D5638.toInt(), panel = false)
        window(0, 0.08f, 0.13f, 0.56f, 0.52f, city = true)
        fill(quad(1, 0.22f, 0.13f, 0.86f, 0.48f), 0xFF8D5638.toInt()); fill(quad(1, 0.26f, 0.15f, 0.82f, 0.46f), 0xFF35433F.toInt(), 1.6f); text("MENU", wx(1, 0.54f), wy(1, 0.54f, 0.225f), 32f, 0xFFF7E7B4.toInt(), -14f); for (k in 0..3) line(wx(1, 0.34f), wy(1, 0.34f, 0.27f + k * 0.045f), wx(1, 0.74f), wy(1, 0.74f, 0.27f + k * 0.045f), 0xFFC8D3C8.toInt(), 2.6f)
        for (x in listOf(150f, 372f, 600f)) { glow(x, 210f, 130f); line(x, 0f, x, 160f, 0xFF4A3A30.toInt(), 4f); fill(poly(x - 20f, 158f, x + 20f, 158f, x + 52f, 206f, x - 52f, 206f), 0xFFE9B04A.toInt(), raw = true) }
        for (x in listOf(130f, 590f)) { shadow(x, 922f, 120f, 13f); fill(poly(x - 96f, 742f, x + 96f, 742f, x + 122f, 900f, x - 122f, 900f), 0xFFFBF6EC.toInt()); for (k in -2..2) line(x + k * 40f, 752f, x + k * 48f, 894f, 0xFFDDD2C0.toInt(), 2.4f); p.color = n(0xFFFFFFFF.toInt()); c.drawOval(x - 100f, 722f, x + 100f, 764f, p); s.color = ink; s.strokeWidth = 2.6f; c.drawOval(x - 100f, 722f, x + 100f, 764f, s); p.color = n(0xFFE0806A.toInt()); c.drawOval(x - 30f, 730f, x + 30f, 750f, p); fill(rr(x + 44f, 690f, x + 66f, 744f, 5f), 0xFF7FB58A.toInt(), 2f) }
    }

    private fun kitchen() {
        shell(0xFFF6E7B8.toInt(), 0xFFFAEDC6.toInt(), 0xFFD8C4A8.toInt(), ceiling = 0xFFF5F1E6.toInt())
        window(1, 0.36f, 0.16f, 0.74f, 0.46f)
        // fridge
        fill(quad(0, 0.02f, 0.22f, 0.36f, 0.965f), 0xFFDCE6EA.toInt()); line(wx(0, 0.02f), wy(0, 0.02f, 0.48f), wx(0, 0.36f), wy(0, 0.36f, 0.48f), 0xFF8FA0A8.toInt(), 3f); line(wx(0, 0.32f), wy(0, 0.32f, 0.36f), wx(0, 0.32f), wy(0, 0.32f, 0.45f), 0xFF7C8D95.toInt(), 6f); line(wx(0, 0.32f), wy(0, 0.32f, 0.52f), wx(0, 0.32f), wy(0, 0.32f, 0.66f), 0xFF7C8D95.toInt(), 6f)
        // wall cupboards
        for (k in 0..1) { fill(quad(0, 0.44f + k * 0.26f, 0.08f, 0.69f + k * 0.26f, 0.34f), 0xFF6FA88B.toInt()); fill(quad(0, 0.47f + k * 0.26f, 0.10f, 0.66f + k * 0.26f, 0.32f), 0xFF82BB9E.toInt(), 1.6f) }
        // worktop with a stove and a pot
        fill(poly(170f, 700f, 372f, 676f, 760f, 716f, 760f, 890f, 372f, 850f, 170f, 878f), 0xFF6FA88B.toInt()); fill(poly(160f, 696f, 372f, 670f, 760f, 712f, 760f, 690f, 372f, 646f, 160f, 672f), 0xFFF2EBDD.toInt())
        for (k in 0..3) { val x = 400f + k * 86f; val y = 706f + k * 9f; fill(poly(x, y, x + 74f, y + 8f, x + 74f, y + 130f, x, y + 122f), 0xFF82BB9E.toInt(), 2f); dot(x + 62f, y + 60f, 5f, 0xFFF0E6CC.toInt(), 1.5f) }
        fill(poly(196f, 712f, 350f, 694f, 350f, 838f, 196f, 858f), 0xFF4C545A.toInt()); fill(poly(212f, 752f, 334f, 736f, 334f, 812f, 212f, 830f), 0xFF7C6A58.toInt(), 1.8f)
        fill(rr(222f, 606f, 318f, 672f, 12f), 0xFFC9545A.toInt()); fill(rr(214f, 596f, 326f, 614f, 7f), 0xFFDD6A6F.toInt()); dot(270f, 592f, 7f, 0xFF3A3A3A.toInt())
        fill(rr(610f, 640f, 640f, 700f, 6f), 0xFFE9A93F.toInt()); fill(rr(650f, 650f, 684f, 706f, 6f), 0xFF6DA8D0.toInt())
        sun(330f, 960f)
    }
}
