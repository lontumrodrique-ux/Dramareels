package com.lontum.dramareels

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.sin

/** The living parts of the courtroom: people watching from the two balconies, and the judge's high bench. */
class CourtScene {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val tx = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); textAlign = Paint.Align.CENTER }
    private val ink = 0xFF141212.toInt()
    private val clothes = intArrayOf(0xFFE0A030.toInt(), 0xFF3B7DC4.toInt(), 0xFFC94F6D.toInt(), 0xFF4E9A5B.toInt(), 0xFF8A62B8.toInt(), 0xFFE07B3C.toInt())
    private var excite = Glide(7f)
    private val look = Glide(6f)

    /** [mood]: "" quiet, "laugh", "gasp". [toward] -1..1 = where the speaker is. */
    fun crowd(c: Canvas, w: Int, t: Float, dt: Float, mood: String, toward: Float) {
        if (dt == 0f) { excite.snap(0f); look.snap(toward) } else { excite.step(if (mood.isEmpty()) 0f else 1f, dt); look.step(toward, dt) }
        val e = excite.x.coerceIn(0f, 1f)
        c.save(); c.scale(w / 720f, w / 720f)
        for (i in 0 until 6) {
            val left = i < 3
            val x = if (left) 38f + i * 74f else 534f + (i - 3) * 74f
            val laugh = mood == "laugh"
            val y = 440f + (i % 2) * 12f + 2f * sin(t * 1.3f + i * 1.7f) - e * (if (laugh) 6f * abs(sin(t * 8f + i)) else 5f)
            // shoulders and head
            p.shader = null; p.color = clothes[i]; val b = RectF(x - 34f, y + 28f, x + 34f, y + 120f); c.drawRoundRect(b, 22f, 22f, p)
            s.color = ink; s.strokeWidth = 3.4f; c.drawRoundRect(b, 22f, 22f, s)
            val lady = i % 3 == 1
            if (lady) { p.color = 0xFF2A1C18.toInt(); val h = RectF(x - 37f, y - 38f, x + 37f, y + 48f); c.drawRoundRect(h, 30f, 30f, p); c.drawRoundRect(h, 30f, 30f, s) }
            p.color = Color.WHITE; c.drawCircle(x, y, 32f, p); c.drawCircle(x, y, 32f, s)
            if (lady) { p.color = 0xFF2A1C18.toInt(); val f = Path(); f.moveTo(x - 32f, y - 4f); f.cubicTo(x - 30f, y - 42f, x + 30f, y - 42f, x + 32f, y - 4f); f.quadTo(x + 14f, y - 24f, x, y - 25f); f.quadTo(x - 14f, y - 24f, x - 32f, y - 4f); f.close(); c.drawPath(f, p) }
            else if (i == 0 || i == 5) { p.color = 0xFF2A1C18.toInt(); val f = Path(); f.moveTo(x - 32f, y - 6f); f.cubicTo(x - 32f, y - 44f, x + 32f, y - 44f, x + 32f, y - 6f); f.quadTo(x, y - 22f, x - 32f, y - 6f); f.close(); c.drawPath(f, p) }
            val dir = ((look.x * 360f + 360f - x) / 260f).coerceIn(-1f, 1f); val fx = x + dir * 9f
            val blink = ((t + i * 0.77f) % 3.3f) < 0.13f
            for (k in listOf(-1f, 1f)) {
                val ex = fx + k * 9.5f
                if (laugh && e > 0.4f) c.drawArc(RectF(ex - 6f, y - 8f, ex + 6f, y + 4f), 200f, 140f, false, s)
                else if (blink) c.drawLine(ex - 6f, y - 2f, ex + 6f, y - 2f, s)
                else { p.color = Color.WHITE; val r = 8f + (if (mood == "gasp") 2f * e else 0f); c.drawCircle(ex, y - 3f, r, p); s.strokeWidth = 2.2f; c.drawCircle(ex, y - 3f, r, s); s.strokeWidth = 3.4f; p.color = ink; c.drawCircle(ex + dir * 3.5f, y - 2f, 3f, p) }
            }
            if (e > 0.3f) { p.color = 0xFF5A1C22.toInt(); if (laugh) { val m = Path(); m.moveTo(fx - 10f, y + 10f); m.lineTo(fx + 10f, y + 10f); m.quadTo(fx, y + 10f + 18f * e, fx - 10f, y + 10f); m.close(); c.drawPath(m, p) } else c.drawOval(fx - 5f, y + 10f, fx + 5f, y + 10f + 13f * e, p) }
            else c.drawLine(fx - 6f, y + 15f, fx + 6f, y + 15f, s)
        }
        // balcony rails
        for (l in listOf(-10f, 496f)) {
            val r = l + 234f
            block(c, l, 500f, r, 640f, 0xFF9A6238.toInt(), 6f)
            for (k in 0 until 4) block(c, l + 14f + k * 54f, 530f, l + 54f + k * 54f, 622f, 0xFF87532E.toInt(), 4f)
            block(c, l - 4f, 488f, r + 4f, 512f, 0xFFB67A48.toInt(), 8f)
        }
        c.restore()
    }

    fun chair(c: Canvas, w: Int) {
        c.save(); c.scale(w / 720f, w / 720f)
        block(c, 266f, 352f, 454f, 700f, 0xFF7E2230.toInt(), 46f); block(c, 282f, 370f, 438f, 700f, 0xFF9C2F3E.toInt(), 36f)
        c.restore()
    }

    /** The judge sits behind this. */
    fun bench(c: Canvas, w: Int, gavelInHand: Boolean) {
        c.save(); c.scale(w / 720f, w / 720f)
        p.shader = null; p.color = Color.argb(60, 40, 20, 10); c.drawOval(180f, 888f, 540f, 922f, p)
        block(c, 196f, 860f, 524f, 906f, 0xFF7A4826.toInt(), 5f)
        block(c, 214f, 606f, 506f, 866f, 0xFFA2683C.toInt(), 6f)
        block(c, 236f, 640f, 484f, 844f, 0xFF8E5830.toInt(), 6f)
        // scales of justice
        s.color = 0xFFF0C558.toInt(); s.strokeWidth = 6f
        c.drawLine(360f, 672f, 360f, 768f, s); c.drawLine(306f, 692f, 414f, 692f, s); c.drawLine(332f, 770f, 388f, 770f, s)
        s.strokeWidth = 3f
        for (x in listOf(306f, 414f)) { c.drawLine(x, 692f, x - 20f, 730f, s); c.drawLine(x, 692f, x + 20f, 730f, s); p.color = 0xFFF0C558.toInt(); val q = Path(); q.moveTo(x - 24f, 730f); q.lineTo(x + 24f, 730f); q.quadTo(x, 756f, x - 24f, 730f); q.close(); c.drawPath(q, p) }
        tx.textSize = 32f; tx.color = 0xFFF7DE9A.toInt(); c.drawText("JUDGE", 360f, 820f, tx)
        block(c, 198f, 584f, 522f, 616f, 0xFFBE8250.toInt(), 9f)
        // sound block, with the gavel lying on it when the judge is not holding it
        block(c, 440f, 572f, 500f, 586f, 0xFF6E3F20.toInt(), 4f)
        if (!gavelInHand) { block(c, 420f, 559f, 482f, 566f, 0xFFC98F58.toInt(), 3f); block(c, 468f, 546f, 496f, 574f, 0xFF7A4522.toInt(), 5f) }
        c.restore()
    }

    private fun block(c: Canvas, l: Float, t: Float, r: Float, b: Float, col: Int, rad: Float) {
        val q = RectF(l, t, r, b); p.shader = null; p.color = col; c.drawRoundRect(q, rad, rad, p)
        s.color = ToonCharacter.shade(col, 0.45f); s.strokeWidth = 4f; c.drawRoundRect(q, rad, rad, s)
    }
}
