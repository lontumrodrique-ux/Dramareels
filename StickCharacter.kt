package com.lontum.dramareels

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Draws a stick-comedy character from its [StickRig]: big round head, big round eyes, thin black
 * arms and legs, black mitten hands, simple flat clothes. The rig decides the pose; this only draws.
 */
class StickCharacter(val look: ToonLook) {

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ln = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val r = RectF()
    private val ink = 0xFF141212.toInt()
    private val OUT = 5.5f       // outline thickness
    private val LIMB = 12.5f     // arms
    private val LEG = 40f        // full trouser legs
    private val skin = if (look.skinGiven) look.skin else 0xFFFFFFFF.toInt()
    private val noHair = !look.hairGiven && look.male && !look.headwrap
    private val size = if (look.age == Age.CHILD) 0.74f else 1f
    private val R = StickRig.R * (if (look.age == Age.CHILD) 1.12f else 1f)
    private val wide = when (look.build) { Build.SLIM -> 0.9f; Build.HEAVY -> 1.3f; else -> 1f }
    private val sleeves = look.coat || (!look.bare && !look.swimsuit && (look.robe || look.outfit in listOf(Outfit.SUIT, Outfit.TRADITIONAL, Outfit.UNIFORM)))
    private val lady = !look.male
    private val shortSleeve = !sleeves && !look.bare && !look.swimsuit && look.outfit in listOf(Outfit.SHIRT, Outfit.TSHIRT)
    private val sleeveW = if (look.male) 1f else 0.85f
    private val strands = !look.hairGiven && look.male && !look.headwrap && !look.wig     // just a few hairs, like the popular stick cartoons
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD) }
    private val robe = look.robe
    private val gown = robe || lady && !look.swimsuit && look.outfit in listOf(Outfit.DRESS, Outfit.TRADITIONAL, Outfit.UNIFORM)

    val headCenterY: Float get() = (StickRig.HIP + StickRig.HEAD) * size
    fun newRig() = StickRig(look.age == Age.OLD)

    // ------------------------------------------------------------ whole figure
    fun draw(c: Canvas, x: Float, y: Float, scale: Float, g: StickRig) {
        c.save()
        c.translate(x, y)
        c.scale(scale * size, scale * size)
        if (g.stance != "lie" && g.stance != "sit") {
            p.shader = null; p.color = Color.argb((46 * (1f - g.air / 110f)).toInt().coerceIn(0, 60), 60, 40, 20)
            val sw = 74f * (1f - g.air / 200f)
            c.drawOval(g.hipX.x - sw, -7f, g.hipX.x + sw, 9f, p)
        }
        c.translate(0f, -g.air)
        val hx = g.hipX.x
        val hy = g.hipY.x + g.crouch
        legs(c, g, hx, hy)
        c.save()
        c.translate(hx, hy)
        c.rotate(g.lean.x)
        // hair that falls behind the body
        c.save(); headTurn(c, g); backHair(c, g); c.restore()
        torso(c, g)
        val high = BooleanArray(2) { handHigh(g, it) }
        for (i in armOrder(g)) if (!high[i]) arm(c, g, i)
        c.save(); headTurn(c, g); head(c, g); c.restore()
        for (i in armOrder(g)) if (high[i]) arm(c, g, i)
        c.restore()
        c.restore()
    }

    private fun armOrder(g: StickRig) = if (g.turn.x >= 0f) intArrayOf(0, 1) else intArrayOf(1, 0)

    private fun headTurn(c: Canvas, g: StickRig) {
        c.rotate(g.tilt.x, 0f, StickRig.HEAD + R * 0.8f)
        c.translate(0f, g.headBob - g.breathe * 0.9f + (StickRig.R - R))
    }

    // ------------------------------------------------------------ arms and hands
    private val rad = (Math.PI / 180.0).toFloat()

    private fun shoulder(i: Int) = (if (i == 0) -1f else 1f) * StickRig.SHX * wide
    private fun shoulderY(g: StickRig) = -StickRig.TORSO + 8f - g.shrug.x - g.breathe * 0.8f

    private fun handHigh(g: StickRig, i: Int): Boolean {
        val y = shoulderY(g) + cos(g.armA[i].x * rad) * StickRig.UP + cos(g.armF[i].x * rad) * StickRig.FO
        return y < -StickRig.TORSO + 4f
    }

    private fun arm(c: Canvas, g: StickRig, i: Int) {
        val s = if (i == 0) -1f else 1f
        val sx = shoulder(i); val sy = shoulderY(g)
        val a = g.armA[i].x * rad; val f = g.armF[i].x * rad
        val ex = sx + s * sin(a) * StickRig.UP; val ey = sy + cos(a) * StickRig.UP
        val wx = ex + s * sin(f) * StickRig.FO; val wy = ey + cos(f) * StickRig.FO
        val arm = Path(); arm.moveTo(sx, sy); arm.lineTo(ex, ey); arm.lineTo(wx, wy)
        ln.shader = null
        if (sleeves) {
            val col = when { look.coat -> 0xFFFAFAF8.toInt(); look.outfit == Outfit.UNIFORM -> 0xFFF6F6F2.toInt(); else -> look.color1 }
            val w = if (robe) 36f else if (look.outfit == Outfit.TRADITIONAL && !look.coat) 32f else 26f
            hand(c, g, i, wx, wy, f, s, false)
            ln.color = ink; ln.strokeWidth = w + OUT * 2f; c.drawPath(arm, ln)
            ln.color = col; ln.strokeWidth = w; c.drawPath(arm, ln)
            // elbow crease and cuff
            ln.color = ToonCharacter.shade(col, 0.72f); ln.strokeWidth = 2.5f
            c.drawLine(wx - s * sin(f) * 12f - cos(f) * w * 0.45f, wy - cos(f) * 12f + s * sin(f) * w * 0.45f,
                wx - s * sin(f) * 12f + cos(f) * w * 0.45f, wy - cos(f) * 12f - s * sin(f) * w * 0.45f, ln)
        } else {
            ln.color = ink; ln.strokeWidth = LIMB; c.drawPath(arm, ln)
            hand(c, g, i, wx, wy, f, s, true)
            if (shortSleeve) {
                // short sleeve over the upper arm, open at the bottom
                val qx = sx + (ex - sx) * 0.56f; val qy = sy + (ey - sy) * 0.56f
                val bx = sx - s * 6f; val by = sy + 8f
                p.shader = null; ln.strokeCap = Paint.Cap.BUTT
                ln.color = ink; ln.strokeWidth = 34f * sleeveW + OUT * 2f; c.drawLine(bx, by, qx, qy, ln)
                val ux = (qx - bx); val uy = (qy - by); val ul = max(1f, kotlin.math.sqrt(ux * ux + uy * uy))
                ln.color = look.color1; ln.strokeWidth = 34f * sleeveW; c.drawLine(bx, by, qx - ux / ul * OUT * 0.8f, qy - uy / ul * OUT * 0.8f, ln)
                p.color = look.color1; c.drawCircle(bx, by, 16f * sleeveW, p)
                ln.color = ToonCharacter.shade(look.color1, 0.7f); ln.strokeWidth = 2.4f
                val ox = qx - ux / ul * 9f; val oy = qy - uy / ul * 9f; c.drawLine(ox - uy / ul * 15f, oy + ux / ul * 15f, ox + uy / ul * 15f, oy - ux / ul * 15f, ln)
                ln.strokeCap = Paint.Cap.ROUND
            }
        }
    }

    /** A mitten hand with a thumb. Local x runs along the forearm, y towards the thumb side. */
    private fun hand(c: Canvas, g: StickRig, i: Int, wx: Float, wy: Float, f: Float, s: Float, black: Boolean) {
        c.save()
        c.translate(wx, wy)
        // forearm direction on screen, plus the wrist bend
        c.rotate(90f - s * g.armF[i].x)
        c.scale(1f, -s)
        c.rotate(-g.armH[i].x)
        if (!black) c.translate(9f, 0f)
        if (g.prop[i] == "phone") phone(c, s)
        // white cartoon glove: palm, fingers and thumb drawn as rounded strokes with one common outline
        c.scale(1.12f, 1.12f)
        val fw = 9.5f
        when (g.hand[i]) {
            Hand.RELAX -> glove(c, 13f, 0f, 12.5f, fw, floatArrayOf(17f, -6f, 37f, -11f, 19f, -1f, 41f, -4f, 19f, 4f, 38f, 4f, 9f, 7f, 25f, 15f))
            Hand.OPEN -> glove(c, 13f, 0f, 12.5f, fw, floatArrayOf(16f, -7f, 36f, -19f, 19f, -3f, 45f, -9f, 19f, 3f, 45f, 3f, 9f, 7f, 23f, 23f))
            Hand.POINT -> glove(c, 13f, 1f, 13f, fw, floatArrayOf(18f, 6f, 25f, 6f, 18f, 0f, 26f, 0f, 15f, -7f, 48f, -7f, 8f, 8f, 22f, 13f))
            Hand.FIST -> glove(c, 13f, 0f, 14f, fw, floatArrayOf(16f, -8f, 25f, -8f, 17f, -1f, 28f, -1f, 16f, 6f, 25f, 6f, 6f, 9f, 18f, 11f))
        }
        if (g.prop[i] == "pen") {
            ln.color = ink; ln.strokeWidth = 8f; c.drawLine(8f, 14f, 30f, -20f, ln)
            ln.color = 0xFF3F6FB0.toInt(); ln.strokeWidth = 4f; c.drawLine(8f, 14f, 30f, -20f, ln)
        }
        c.restore()
        if (g.prop[i] == "notepad") notepad(c, wx, wy, g)
        if (g.prop[i] == "gavel") {
            // held sideways; the wrist bend lifts it before each knock
            c.save(); c.translate(wx, wy); c.scale(s, 1f); c.rotate(-g.armH[i].x)
            ln.color = ink; ln.strokeWidth = 14f; c.drawLine(-6f, 0f, 54f, 0f, ln)
            ln.color = 0xFFD9A066.toInt(); ln.strokeWidth = 7f; c.drawLine(-6f, 0f, 54f, 0f, ln)
            p.shader = null; p.color = 0xFF8A5028.toInt(); r.set(42f, -26f, 74f, 26f); c.drawRoundRect(r, 6f, 6f, p)
            p.color = 0xFFD9A066.toInt(); c.drawRect(42f, -13f, 74f, -7f, p); c.drawRect(42f, 7f, 74f, 13f, p)
            ln.color = ink; ln.strokeWidth = 4.5f; c.drawRoundRect(r, 6f, 6f, ln)
            c.restore()
        }
    }

    /** [f] holds pairs of points, one finger each. */
    private fun glove(c: Canvas, px: Float, py: Float, pr: Float, w: Float, f: FloatArray) {
        p.shader = null; ln.shader = null
        for (pass in 0..1) {
            val col = if (pass == 0) ink else skin
            p.color = col; c.drawCircle(px, py, pr + (if (pass == 0) 3.4f else 0f), p)
            ln.color = col; ln.strokeWidth = w + (if (pass == 0) 6.8f else 0f)
            if (pass == 1) {
                // each finger over the one before it, keeping a thin line between them
                var q = 0
                while (q < f.size) { ln.color = ink; ln.strokeWidth = w + 3.6f; c.drawLine(f[q], f[q + 1], f[q + 2], f[q + 3], ln); ln.color = skin; ln.strokeWidth = w; c.drawLine(f[q], f[q + 1], f[q + 2], f[q + 3], ln); q += 4 }
                p.color = skin; c.drawCircle(px - 2f, py, pr - 2.5f, p)
            } else { var q = 0; while (q < f.size) { c.drawLine(f[q], f[q + 1], f[q + 2], f[q + 3], ln); q += 4 } }
        }
    }

    private fun phone(c: Canvas, s: Float) {
        p.shader = null; p.color = ink; c.drawRoundRect(RectF(-14f, -8f, 44f, 14f), 7f, 7f, p)
        p.color = 0xFF5E93C8.toInt(); c.drawRoundRect(RectF(-8f, -4f, 38f, 10f), 4f, 4f, p)
    }

    private fun notepad(c: Canvas, wx: Float, wy: Float, g: StickRig) {
        c.save(); c.translate(wx, wy); c.rotate(10f * g.turn.x)
        p.shader = null; p.color = 0xFFF1E3BF.toInt(); r.set(-30f, -46f, 32f, 30f); c.drawRoundRect(r, 4f, 4f, p)
        ln.color = ink; ln.strokeWidth = 4f; c.drawRoundRect(r, 4f, 4f, ln)
        ln.color = 0xFFB8A985.toInt(); ln.strokeWidth = 2.2f
        for (k in 0..4) c.drawLine(-20f, -28f + k * 11f, 22f, -28f + k * 11f, ln)
        ln.color = ink; ln.strokeWidth = 3f
        for (k in 0..5) c.drawLine(-23f + k * 9.5f, -52f, -23f + k * 9.5f, -41f, ln)
        c.restore()
    }

    // ------------------------------------------------------------ legs, feet, lower clothes
    private fun legs(c: Canvas, g: StickRig, hx: Float, hy: Float) {
        val kx = FloatArray(2); val ky = FloatArray(2); val ax = FloatArray(2); val ay = FloatArray(2); val sx = FloatArray(2)
        val th = StickRig.TH; val sh = StickRig.SH
        for (i in 0..1) {
            sx[i] = hx + (if (i == 0) -(if (lady) 17f else 23f) else (if (lady) 17f else 23f)) * wide * (if (g.stance == "stand") 1f else 0.5f)
            var dx = g.footX[i].x - sx[i]; var dy = (g.footY[i].x - 5f) - hy
            if (g.air > 1f) { dy -= 0f; }
            var d = kotlin.math.sqrt(dx * dx + dy * dy)
            val m = th + sh - 1f
            if (d > m) { dx *= m / d; dy *= m / d; d = m }
            d = max(d, 20f)
            val base = kotlin.math.atan2(dy, dx)
            val k = kotlin.math.acos(((th * th + d * d - sh * sh) / (2f * th * d)).coerceIn(-1f, 1f))
            val a = base - k * g.kneeDir
            kx[i] = sx[i] + cos(a) * th; ky[i] = hy + sin(a) * th
            ax[i] = sx[i] + dx; ay[i] = hy + dy
        }
        val far = if (g.turn.x >= 0f) 0 else 1
        val trousers = !look.bare && !look.shorts && !look.swimsuit && !(gown && !robe)
        for (i in intArrayOf(far, 1 - far)) {
            val cut = if (trousers) 0.90f else 1f     // trousers stop above the shoe
            val lp = Path(); lp.moveTo(sx[i], hy); lp.lineTo(kx[i], ky[i]); lp.lineTo(kx[i] + (ax[i] - kx[i]) * cut, ky[i] + (ay[i] - ky[i]) * cut)
            ln.shader = null
            if (trousers) {
                val col = when { look.coat || robe -> 0xFF1B1B20.toInt(); look.outfit == Outfit.UNIFORM -> look.color2; look.outfit == Outfit.SUIT || look.outfit == Outfit.TRADITIONAL -> look.color1; else -> 0xFF1B1B20.toInt() }
                val dark = ToonCharacter.lum(col) < 0.16f
                foot(c, g, ax[i], ay[i], i)
                ln.strokeCap = Paint.Cap.BUTT
                val lw = LEG * wide.coerceAtMost(1.15f)
                // dark trousers get a thin grey edge, so crossing legs can be told apart
                ln.color = if (dark && i != far) 0xFF55555E.toInt() else ink; ln.strokeWidth = lw + (if (dark) 5f else OUT * 2f); c.drawPath(lp, ln)
                ln.color = if (i == far && !dark) ToonCharacter.shade(col, 0.86f) else col; ln.strokeWidth = lw + (if (dark) 1f else 0f); c.drawPath(lp, ln)
                p.shader = null; p.color = ln.color; c.drawCircle(sx[i], hy + 2f, lw / 2f, p)
                ln.strokeCap = Paint.Cap.ROUND
                if (dark && g.stance == "stand" && !g.walking) { ln.color = 0xFF3A3A44.toInt(); ln.strokeWidth = 2.4f; c.drawLine(kx[i] - 6f, ky[i] - 6f, kx[i] + 8f, ky[i] - 2f, ln) }
            } else {
                ln.color = ink; ln.strokeWidth = LIMB; c.drawPath(lp, ln)
                foot(c, g, ax[i], ay[i], i)
            }
        }
        if (look.shorts || look.bare) {
            val col = if (look.bare) look.color1 else look.color2
            // two legs of cloth plus the waist, outlined together
            for (pass in 0..1) {
                ln.strokeCap = Paint.Cap.BUTT
                for (i in 0..1) {
                    val e = 0.74f + (if (pass == 0) 0.05f else 0f)
                    ln.color = if (pass == 0) ink else col
                    ln.strokeWidth = 42f * wide + (if (pass == 0) OUT * 2f else 0f)
                    c.drawLine(sx[i] + (if (i == 0) -7f else 7f) * wide, hy + 2f, sx[i] + (if (i == 0) -9f else 9f) * wide + (kx[i] - sx[i]) * e, hy + (ky[i] - hy) * e, ln)
                }
                ln.strokeCap = Paint.Cap.ROUND
            }
            ln.color = ink; ln.strokeWidth = 3.5f
            c.drawLine(hx, hy + 34f, hx + (kx[0] + kx[1] - sx[0] - sx[1]) * 0.36f, hy + (ky[0] + ky[1] - 2 * hy) * 0.38f, ln)
        } else if (gown) {
            val long = robe || look.outfit == Outfit.TRADITIONAL
            val col = if (look.outfit == Outfit.UNIFORM) look.color2 else look.color1
            val mx = (kx[0] + kx[1]) / 2f; val my = (ky[0] + ky[1]) / 2f
            val fx = (ax[0] + ax[1]) / 2f; val fy = (ay[0] + ay[1]) / 2f
            val e = if (long) 0.72f else 0.02f
            // the hem follows the knees (and the shins for a long gown)
            val ex = mx + (fx - mx) * e; val ey = my + (fy - my) * e
            var nx = -(ey - (if (long) my else hy)); var ny = ex - (if (long) mx else hx)
            val nl = max(1f, kotlin.math.sqrt(nx * nx + ny * ny)); nx /= nl; ny /= nl
            val half = (if (long) 56f else 58f) * wide + abs(kx[0] - kx[1]) * 0.18f
            val w0 = 40f * wide
            val sp = Path()
            sp.moveTo(hx - w0, hy - 10f)
            if (long) sp.quadTo(mx + nx * half * 0.9f, my + ny * half * 0.9f, ex + nx * half, ey + ny * half)
            else sp.quadTo(hx + (mx - hx) * 0.4f + nx * (w0 + 6f), hy + (my - hy) * 0.4f + ny * (w0 + 6f), ex + nx * half, ey + ny * half)
            sp.quadTo(ex + ny * 8f, ey - nx * 8f, ex - nx * half, ey - ny * half)
            if (long) sp.quadTo(mx - nx * half * 0.9f, my - ny * half * 0.9f, hx + w0, hy - 10f)
            else sp.quadTo(hx + (mx - hx) * 0.4f - nx * (w0 + 6f), hy + (my - hy) * 0.4f - ny * (w0 + 6f), hx + w0, hy - 10f)
            sp.close()
            p.shader = null; p.color = col; c.drawPath(sp, p)
            if (long && !robe) { c.save(); c.clipPath(sp); pattern(c, hx, hy, 190f); c.restore() }
            outline(c, sp, OUT)
            ln.color = ToonCharacter.shade(col, 0.72f); ln.strokeWidth = 3f
            c.drawLine(hx - 12f, hy + 30f, ex + nx * half * 0.35f, ey + ny * half * 0.35f - 8f, ln)
            c.drawLine(hx + 14f, hy + 36f, ex - nx * half * 0.4f, ey - ny * half * 0.4f - 8f, ln)
        } else if (lady && look.swimsuit) {
            // white upper legs like the sample's sitting lady
            p.shader = null; p.color = skin
        }
    }

    private fun foot(c: Canvas, g: StickRig, x: Float, y: Float, i: Int) {
        c.save(); c.translate(x, y)
        val d = when { g.stance != "stand" -> g.kneeDir; g.walking -> g.kneeDir; abs(g.turn.x) < 0.35f -> if (i == 0) -1f else 1f; else -> if (g.turn.x > 0) 1f else -1f }
        val big = if (!look.bare && !look.shorts && !look.swimsuit && !(gown && !robe)) 1.5f else 1.15f
        c.scale(d * big, big)
        if (g.stance == "lie") c.rotate(-62f)
        else if (g.footY[i].x < -2f) c.rotate(18f)
        val f = Path(); f.moveTo(-8f, -5f); f.cubicTo(-9f, 4f, -6f, 6f, 0f, 6f); f.lineTo(26f, 6f); f.cubicTo(34f, 5f, 32f, -4f, 24f, -5f); f.cubicTo(14f, -7f, 6f, -10f, 0f, -11f); f.close()
        p.shader = null; p.color = ink; c.drawPath(f, p)
        c.restore()
    }

    // ------------------------------------------------------------ body
    private fun torso(c: Canvas, g: StickRig) {
        val top = -StickRig.TORSO - g.breathe * 0.8f
        val wt = StickRig.SHX * wide; val wb = 48f * wide * (if (lady) 0.86f else 1f)
        val belly = if (look.build == Build.HEAVY) 16f else 0f
        val shirt = !look.bare && !look.swimsuit && !gown && look.outfit in listOf(Outfit.SHIRT, Outfit.TSHIRT)
        val bot = if (shirt && !look.shorts) 26f else 8f
        val tp = Path()
        tp.moveTo(-wt + 8f, top); tp.lineTo(wt - 8f, top); tp.quadTo(wt, top, wt + 1f, top + 10f)
        if (lady) {
            tp.cubicTo(wt + 12f, top + 52f, wt - 12f, top + 78f, wt - 8f, top + 92f); tp.quadTo(wb, -14f, wb, bot)
            tp.lineTo(-wb, bot); tp.quadTo(-wb, -14f, -wt + 8f, top + 92f)
            tp.cubicTo(-wt + 12f, top + 78f, -wt - 12f, top + 52f, -wt - 1f, top + 10f)
        } else {
            tp.cubicTo(wt + 3f + belly, top + 60f, wb + belly * 1.4f, -20f, wb, bot)
            tp.lineTo(-wb, bot); tp.cubicTo(-wb - belly * 1.4f, -20f, -wt - 3f - belly, top + 60f, -wt - 1f, top + 10f)
        }
        tp.quadTo(-wt, top, -wt + 8f, top); tp.close()
        val body = when {
            look.bare -> skin
            look.swimsuit -> look.color1
            look.outfit == Outfit.UNIFORM -> 0xFFF6F6F2.toInt()
            look.coat -> if (ToonCharacter.lum(look.color1) > 0.8f) 0xFF5FA3A3.toInt() else look.color1
            else -> look.color1
        }
        p.shader = null; p.color = body; c.drawPath(tp, p)
        val m = g.turn.x * 10f                      // the middle of the chest moves as the body turns
        c.save(); c.clipPath(tp)
        // shade under the head, like the sample
        p.color = Color.argb(34, 0, 0, 0); c.drawOval(-58f, top - 46f, 58f, top + 20f, p)
        when {
            look.bare -> {}
            look.swimsuit || (gown && look.outfit == Outfit.DRESS) -> {
                p.color = skin; r.set(m - 24f, top - 34f, m + 24f, top + 32f); c.drawOval(r, p)
                ln.color = ink; ln.strokeWidth = 4f; c.drawArc(r, 0f, 180f, false, ln)
                ln.color = ToonCharacter.shade(body, 0.62f); ln.strokeWidth = 3f
                r.set(m - 32f, top + 26f, m - 2f, top + 58f); c.drawArc(r, 30f, 110f, false, ln)
                r.set(m + 2f, top + 26f, m + 32f, top + 58f); c.drawArc(r, 40f, 110f, false, ln)
            }
            robe -> {
                // open gown over a white shirt, with the two white court bands
                val v = Path(); v.moveTo(m - 24f, top - 4f); v.lineTo(m + 24f, top - 4f); v.lineTo(m + 9f, bot); v.lineTo(m - 9f, bot); v.close()
                p.color = if (look.judge) 0xFF26262E.toInt() else 0xFFF8F6F1.toInt(); c.drawPath(v, p); outline(c, v, 3f)
                for (k in listOf(-1f, 1f)) {
                    ln.color = ToonCharacter.shade(body, if (look.judge) 0.7f else 1.9f); ln.strokeWidth = 3f
                    c.drawLine(m + k * 38f, top + 30f, m + k * 30f, bot, ln)
                    val b = Path(); b.moveTo(m + k * 1f, top + 6f); b.lineTo(m + k * 13f, top + 6f); b.lineTo(m + k * 19f, top + 58f); b.lineTo(m + k * 4f, top + 58f); b.close()
                    p.color = Color.WHITE; c.drawPath(b, p); outline(c, b, 3f)
                }
            }
            look.outfit == Outfit.SUIT && !look.coat -> {
                val v = Path(); v.moveTo(m - 20f, top); v.lineTo(m + 20f, top); v.lineTo(m, top + 84f); v.close()
                p.color = 0xFFF8F6F1.toInt(); c.drawPath(v, p); outline(c, v, 3f); tie(c, m, top)
                p.color = ink; c.drawCircle(m, top + 100f, 3.5f, p)
            }
            look.coat || look.outfit == Outfit.SHIRT || look.outfit == Outfit.UNIFORM -> {
                val dk = ToonCharacter.shade(body, 0.58f)
                ln.color = dk; ln.strokeWidth = 3f; c.drawLine(m, top + 24f, m + 1f, bot, ln)
                p.color = dk; var yy = top + 44f; while (yy < bot - 4f) { c.drawCircle(m + 6f, yy, 3f, p); yy += 27f }
                for (k in listOf(-1f, 1f)) {
                    val cl = Path(); cl.moveTo(m, top + 22f); cl.lineTo(m + k * 24f, top + 30f); cl.lineTo(m + k * 26f, top - 4f); cl.lineTo(m + k * 6f, top - 4f); cl.close()
                    p.color = ToonCharacter.shade(body, 1.18f); c.drawPath(cl, p); outline(c, cl, 3f)
                }
                if (look.outfit == Outfit.UNIFORM) tie(c, m, top + 14f)
            }
            look.outfit == Outfit.TSHIRT -> {
                p.color = ToonCharacter.shade(body, 0.82f); c.drawRect(-60f, top, -wt + 9f, bot, p)
                ln.color = ToonCharacter.shade(body, 0.62f); ln.strokeWidth = 7f; r.set(m - 24f, top - 28f, m + 24f, top + 14f); c.drawArc(r, 0f, 180f, false, ln)
                if (look.print.isNotBlank()) {
                    txt.color = if (ToonCharacter.lum(body) > 0.62f) 0xFF1D1D22.toInt() else if (ToonCharacter.lum(body) > 0.42f) 0xFFFFFFFF.toInt() else 0xFFFFE14D.toInt()
                    val rows = look.print.trim().split(" ").let { w -> if (w.size < 2) w else listOf(w[0], w.drop(1).joinToString(" ")) }
                    var ts = 30f; txt.textSize = ts
                    while (ts > 10f && rows.maxOf { txt.measureText(it) } > (wt + wb) * 0.84f) { ts -= 1f; txt.textSize = ts }
                    rows.forEachIndexed { q, w -> c.drawText(w, m * 0.7f, top + 70f + (q - (rows.size - 1) / 2f) * ts * 1.08f, txt) }
                }
            }
            look.outfit == Outfit.TRADITIONAL -> {
                pattern(c, 0f, top, 170f)
                ln.color = look.color2; ln.strokeWidth = 8f; r.set(m - 26f, top - 30f, m + 26f, top + 26f); c.drawArc(r, 0f, 180f, false, ln)
                if (look.male) c.drawLine(m, top + 26f, m, top + 74f, ln)
            }
        }
        c.restore()
        outline(c, tp, OUT)
        if (gown && look.outfit != Outfit.UNIFORM && !robe) { ln.strokeCap = Paint.Cap.BUTT; ln.color = body; ln.strokeWidth = 12f; c.drawLine(-wb + 3f, bot - 1f, wb - 3f, bot - 1f, ln); ln.strokeCap = Paint.Cap.ROUND }
        if (look.coat && !look.bare) coat(c, g, top, wt, wb, m)
    }

    private fun coat(c: Canvas, g: StickRig, top: Float, wt: Float, wb: Float, m: Float) {
        val low = if (g.stance == "stand") 62f else 30f
        for (k in listOf(-1f, 1f)) {
            val e = m + k * 12f
            val cp = Path()
            cp.moveTo(m + k * 18f, top - 2f); cp.lineTo(k * (wt + 2f), top + 6f)
            cp.cubicTo(k * (wt + 6f), top + 70f, k * (wb + 8f), -20f, k * (wb + 14f), low)
            cp.lineTo(e + k * 2f, low + 3f); cp.lineTo(e, top + 78f); cp.close()
            p.shader = null; p.color = 0xFFFCFCFA.toInt(); c.drawPath(cp, p); outline(c, cp, 4.5f)
            val lp = Path(); lp.moveTo(m + k * 18f, top - 2f); lp.lineTo(m + k * 34f, top + 28f); lp.lineTo(m + k * 26f, top + 34f); lp.lineTo(e, top + 78f); lp.close()
            p.color = 0xFFECECEA.toInt(); c.drawPath(lp, p); outline(c, lp, 3f)
        }
        ln.color = 0xFF9FA3AA.toInt(); ln.strokeWidth = 3f; c.drawLine(m + 24f, -34f, m + 40f, -34f, ln)
    }

    private fun tie(c: Canvas, m: Float, top: Float) {
        val t = Path(); t.moveTo(m - 6f, top + 4f); t.lineTo(m + 6f, top + 4f); t.lineTo(m + 9f, top + 58f); t.lineTo(m, top + 70f); t.lineTo(m - 9f, top + 58f); t.close()
        p.shader = null; p.color = look.color2; c.drawPath(t, p); outline(c, t, 3f)
    }

    private fun pattern(c: Canvas, cx: Float, top: Float, h: Float) {
        p.shader = null; p.color = look.color2
        var y = top + 14f; var row = 0
        while (y < top + h) {
            var x = cx - 160f + (if (row % 2 == 0) 0f else 17f)
            while (x < cx + 160f) { val d = Path(); d.moveTo(x, y - 9f); d.lineTo(x + 8f, y); d.lineTo(x, y + 9f); d.lineTo(x - 8f, y); d.close(); c.drawPath(d, p); x += 34f }
            y += 24f; row++
        }
    }

    // ------------------------------------------------------------ head
    private fun head(c: Canvas, g: StickRig) {
        val cy = StickRig.HEAD; val t = g.turn.x; val em = g.emotion
        // white ball with a soft grey edge on the side it turns away from
        p.shader = null; p.color = ToonCharacter.shade(skin, if (look.skinGiven) 0.84f else 0.88f); c.drawCircle(0f, cy, R, p)
        c.save()
        val cl = Path(); cl.addCircle(0f, cy, R, Path.Direction.CW); c.clipPath(cl)
        p.color = skin; c.drawCircle(t * 21f, cy - 4f, R, p)
        if (em == "angry" && g.active) {
            p.color = Color.BLACK
            p.shader = LinearGradient(0f, cy - R, 0f, cy + 10f, Color.argb(120, 225, 50, 40), Color.argb(0, 225, 50, 40), Shader.TileMode.CLAMP)
            c.drawCircle(0f, cy, R, p); p.shader = null
        }
        c.restore()
        ln.shader = null; ln.color = ink; ln.strokeWidth = OUT; c.drawCircle(0f, cy, R, ln)
        // the face slides around the ball as the head turns
        val fx = t * R * 0.36f
        val sep = R * 0.29f * (1f - 0.10f * abs(t))
        val ey = cy - R * 0.06f
        val mx = t * R * 0.30f; val my = cy + R * 0.50f
        if (em == "love") { p.color = Color.argb(95, 240, 90, 110); c.drawOval(fx - sep - 30f, cy + 22f, fx - sep - 6f, cy + 36f, p); c.drawOval(fx + sep + 4f, cy + 22f, fx + sep + 28f, cy + 36f, p) }
        if (look.beard) beard(c, cy, t)
        if (look.male && look.hair == Hair.WILD && look.hairGiven && !look.beard) {
            ln.color = Color.argb(150, 40, 34, 34); ln.strokeWidth = 2f
            for (k in 0 until 12) { val x = mx - 30f + k * 5.5f; val y = my + 20f + (k * 7 % 5) - abs(k - 6) * 1.4f; c.drawLine(x, y, x + 1f, y + 4f, ln) }
        }
        for (k in listOf(-1f, 1f)) {
            val near = 1f - 0.10f * max(0f, k * t)      // the far eye is a little smaller
            eye(c, fx + k * sep, ey, k, near, g)
            brow(c, fx + k * sep, ey, k, g)
        }
        mouth(c, mx, my, g)
        if (look.mustache || (look.beard && look.age == Age.OLD)) mustache(c, mx, my - 7f)
        frontHair(c, cy, t)
        if (look.glasses) glasses(c, fx, sep, ey, cy, t)
        effects(c, cy, fx, sep, ey, g)
    }

    private fun eye(c: Canvas, x: Float, y: Float, k: Float, s: Float, g: StickRig) {
        val em = g.emotion; val er = R * 0.292f * g.eye.x * s
        ln.shader = null
        if (em == "laugh" && g.action == "laugh" || (em == "laugh" && !g.talking)) {
            ln.color = ink; ln.strokeWidth = 5f; r.set(x - er * 0.8f, y - er * 0.45f, x + er * 0.8f, y + er); c.drawArc(r, 200f, 140f, false, ln); return
        }
        val shut = max(max(g.lid.x, g.blink), g.shut.x)
        if (g.shut.x > 0.86f || g.wink && k * g.turn.x < 0f) {
            // eyes kept shut: a soft curve, like sleeping
            p.shader = null; p.color = skin; c.drawCircle(x, y, er, p)
            ln.color = ink; ln.strokeWidth = 5f; r.set(x - er * 0.82f, y - er * 0.55f, x + er * 0.82f, y + er * 0.55f); c.drawArc(r, 12f, 156f, false, ln)
            lashes(c, x, y + 4f, k, er * 0.8f); return
        }
        if (g.blink > 0.86f) { ln.color = ink; ln.strokeWidth = 4f; c.drawLine(x - er * 0.8f, y + 3f, x + er * 0.8f, y + 3f, ln); lashes(c, x, y + 3f, k, er * 0.8f); return }
        p.shader = null; p.color = Color.WHITE; c.drawCircle(x, y, er, p)
        if (em == "dizzy") {
            val sp = Path(); var a = 0f; val spin = g.time * 3.2f * k
            while (a < 6.28f * 2.7f) { val q = 1f + a * er / (6.28f * 2.9f); val px = x + cos(a + spin) * q; val py = y + sin(a + spin) * q; if (a == 0f) sp.moveTo(px, py) else sp.lineTo(px, py); a += 0.22f }
            ln.color = ink; ln.strokeWidth = 2.8f; c.drawPath(sp, ln)
        } else {
            val pr = (if (em == "shocked" || em == "scared") 6.5f else 9f) * s
            p.color = ink; c.drawCircle(x + g.lookX.x * er * 0.5f, y + g.lookY.x * er * 0.5f, pr, p)
        }
        if (shut > 0.03f) {
            c.save()
            val cl = Path(); cl.addCircle(x, y, er, Path.Direction.CW); c.clipPath(cl)
            val ly = y - er + 2f * er * shut
            val ti = 8f * g.browTilt.x * k * (if (g.lid.x > 0.05f) 1f else 0f)
            val lp = Path(); lp.moveTo(x - er - 3f, y - er - 4f); lp.lineTo(x + er + 3f, y - er - 4f); lp.lineTo(x + er + 3f, ly - ti); lp.lineTo(x - er - 3f, ly + ti); lp.close()
            p.color = skin; c.drawPath(lp, p)
            ln.color = ink; ln.strokeWidth = 3.8f; c.drawLine(x - er, ly + ti, x + er, ly - ti, ln)
            c.restore()
        }
        ln.color = ink; ln.strokeWidth = 3.6f; c.drawCircle(x, y, er, ln)
        lashes(c, x, y - er * 0.55f, k, er * 0.86f)
        if (look.age == Age.OLD || (look.hair == Hair.WILD && look.hairGiven) || em == "dizzy") { ln.color = Color.argb(110, 60, 50, 50); ln.strokeWidth = 2.2f; r.set(x - er, y - er * 0.5f, x + er, y + er * 1.35f); c.drawArc(r, 45f, 90f, false, ln) }
    }

    private fun lashes(c: Canvas, x: Float, y: Float, k: Float, e: Float) {
        if (!lady) return
        ln.color = ink; ln.strokeWidth = 3f
        c.drawLine(x + k * e, y, x + k * (e + 10f), y - 7f, ln); c.drawLine(x + k * e * 0.8f, y - 7f, x + k * (e + 4f), y - 15f, ln)
    }

    private fun brow(c: Canvas, x: Float, ey: Float, k: Float, g: StickRig) {
        val y = ey - R * 0.42f - g.brow.x; val ti = 9f * g.browTilt.x
        ln.color = if (look.hairColor == 0xFFB9B6B0.toInt()) 0xFF77736D.toInt() else ink
        ln.strokeWidth = if (look.age == Age.OLD) 8f else if (lady) 4f else 7.5f
        path.reset(); path.moveTo(x - k * 13f, y + ti); path.quadTo(x + k * 2f, y - 6f + ti * 0.2f, x + k * 15f, y - ti * 0.6f + 1f)
        c.drawPath(path, ln)
    }

    private fun mouth(c: Canvas, x: Float, y: Float, g: StickRig) {
        val sm = g.smile.x; val o = g.open.x.coerceIn(0f, 1f); val w = R * (if (lady) 0.20f else 0.27f) * (1f + 0.2f * max(0f, sm)) * (1f - 0.18f * o) * (if (g.action == "laugh") 1.45f else 1f)
        if (o < 0.09f) {
            if (lady && g.emotion != "dizzy") {
                val lp = Path(); lp.moveTo(x - w, y - sm * 3f); lp.quadTo(x - w * 0.4f, y - 8f, x, y - 4f); lp.quadTo(x + w * 0.4f, y - 8f, x + w, y - sm * 3f)
                lp.quadTo(x, y + 9f + sm * 3f, x - w, y - sm * 3f); lp.close()
                p.shader = null; p.color = 0xFFC9506C.toInt(); c.drawPath(lp, p)
                ln.color = ink; ln.strokeWidth = 2.6f; path.reset(); path.moveTo(x - w - 2f, y - sm * 4f); path.quadTo(x, y + sm * 4f, x + w + 2f, y - sm * 4f); c.drawPath(path, ln)
                return
            }
            ln.color = ink; ln.strokeWidth = 4f; path.reset()
            if (g.emotion == "dizzy") { path.moveTo(x - w - 6f, y); path.quadTo(x - w * 0.6f, y - 10f, x - 2f, y); path.quadTo(x + w * 0.5f, y + 9f, x + w + 6f, y - 3f) }
            else { path.moveTo(x - w, y - sm * 6f); path.quadTo(x, y + sm * 11f, x + w, y - sm * 6f) }
            c.drawPath(path, ln); return
        }
        val loud = g.emotion in listOf("shocked", "angry", "scared") && o > 0.62f
        if (g.talking && !loud && g.action != "laugh") when (g.shape) {
            'o' -> {
                r.set(x - 8f - o * 3f, y - 7f, x + 8f + o * 3f, y + 7f + o * 11f); p.shader = null; p.color = 0xFF1C0C0E.toInt(); c.drawOval(r, p)
                ln.color = if (lady) 0xFFC9506C.toInt() else ink; ln.strokeWidth = if (lady) 5f else 4f; c.drawOval(r, ln); return
            }
            'e' -> {
                // teeth together
                val q = Path(); val hh = 5f + o * 7f; q.moveTo(x - w, y - 3f - sm * 4f); q.quadTo(x, y - 4f + sm * 3f, x + w, y - 3f - sm * 4f); q.quadTo(x + w * 1.02f, y + hh, x + w * 0.7f, y + hh + 1f)
                q.quadTo(x, y + hh + 3f + sm * 2f, x - w * 0.7f, y + hh + 1f); q.quadTo(x - w * 1.02f, y + hh, x - w, y - 3f - sm * 4f); q.close()
                p.shader = null; p.color = Color.WHITE; c.drawPath(q, p); ln.color = 0xFFB9B5B0.toInt(); ln.strokeWidth = 1.8f; c.drawLine(x - w * 0.85f, y + hh * 0.42f, x + w * 0.85f, y + hh * 0.42f, ln)
                if (lady) { ln.color = 0xFFC9506C.toInt(); ln.strokeWidth = 5.5f; c.drawPath(q, ln); ln.color = ink; ln.strokeWidth = 1.6f; c.drawPath(q, ln) } else outline(c, q, 3.8f); return
            }
        }
        val h = 7f + o * (if (g.action == "laugh") 46f else if (loud) 40f else 25f)
        val mp = Path(); mp.moveTo(x - w, y - 4f - sm * 3f); mp.quadTo(x, y - 6f + sm * 3f, x + w, y - 4f - sm * 3f)
        mp.cubicTo(x + w * 1.02f, y + h * 0.7f, x + w * 0.5f, y + h, x, y + h); mp.cubicTo(x - w * 0.5f, y + h, x - w * 1.02f, y + h * 0.7f, x - w, y - 4f - sm * 3f); mp.close()
        p.shader = null; p.color = 0xFF2A1012.toInt(); c.drawPath(mp, p)
        c.save(); c.clipPath(mp)
        p.color = Color.WHITE; c.drawRect(x - w, y - 14f, x + w, y + 1f + o * 4f, p)
        p.color = 0xFFD9606A.toInt(); c.drawOval(x - w * 0.62f, y + h - 9f, x + w * 0.62f, y + h + 12f, p)
        c.restore()
        if (lady) { ln.color = 0xFFC9506C.toInt(); ln.strokeWidth = 6.5f; c.drawPath(mp, ln); ln.color = ink; ln.strokeWidth = 1.8f; c.drawPath(mp, ln) } else outline(c, mp, 4f)
    }

    private fun greyed() = if (look.hairColor == 0xFFB9B6B0.toInt()) 0xFFA5A29D.toInt() else look.hairColor

    private fun mustache(c: Canvas, x: Float, y: Float) {
        val m = Path(); m.moveTo(x - 30f, y + 8f); m.cubicTo(x - 24f, y - 9f, x - 8f, y - 12f, x, y - 5f); m.cubicTo(x + 8f, y - 12f, x + 24f, y - 9f, x + 30f, y + 8f)
        m.quadTo(x + 12f, y + 2f, x, y + 5f); m.quadTo(x - 12f, y + 2f, x - 30f, y + 8f); m.close()
        p.shader = null; p.color = greyed(); c.drawPath(m, p); outline(c, m, 3f)
    }

    private fun beard(c: Canvas, cy: Float, t: Float) {
        val b = Path(); val k = t * 14f
        b.moveTo(-R * 0.96f, cy + R * 0.18f); b.cubicTo(-R * 0.95f, cy + R * 1.15f, R * 0.95f, cy + R * 1.15f, R * 0.96f, cy + R * 0.18f)
        b.cubicTo(R * 0.80f + k * 0.6f, cy + R * 0.95f, R * 0.35f + k, cy + R * 0.80f, k * 1.6f, cy + R * 0.80f); b.cubicTo(-R * 0.35f + k, cy + R * 0.80f, -R * 0.80f + k * 0.6f, cy + R * 0.95f, -R * 0.96f, cy + R * 0.18f); b.close()
        p.shader = null; p.color = greyed(); c.drawPath(b, p); outline(c, b, 4f)
    }

    private fun glasses(c: Canvas, fx: Float, sep: Float, ey: Float, cy: Float, t: Float) {
        val q = R * 0.345f
        for (k in listOf(-1f, 1f)) { p.shader = null; p.color = Color.argb(46, 120, 175, 205); c.drawCircle(fx + k * sep * 1.06f, ey, q, p); ln.color = 0xFF2C3440.toInt(); ln.strokeWidth = 4.5f; c.drawCircle(fx + k * sep * 1.06f, ey, q, ln) }
        if (t > -0.55f) c.drawLine(fx - sep * 1.06f - q, ey - 3f, -R * 0.97f, ey - 8f, ln)
        if (t < 0.55f) c.drawLine(fx + sep * 1.06f + q, ey - 3f, R * 0.97f, ey - 8f, ln)
    }

    // ------------------------------------------------------------ hair
    /** One rolled curl of a court wig. */
    private fun curl(c: Canvas, x: Float, y: Float, w: Float, h: Float) {
        r.set(x - w, y - h, x + w, y + h)
        p.shader = null; p.color = 0xFFF1EDE2.toInt(); c.drawRoundRect(r, h, h, p)
        ln.color = ink; ln.strokeWidth = 3f; c.drawRoundRect(r, h, h, ln)
        ln.color = 0xFFB9B2A2.toInt(); ln.strokeWidth = 2.4f; c.drawLine(x - w * 0.5f, y + h * 0.15f, x + w * 0.5f, y + h * 0.15f, ln)
    }

    private fun wigFront(c: Canvas, cy: Float, t: Float) {
        val k = t * R * 0.30f
        val h = Path(); h.moveTo(-R * 1.10f, cy + R * 0.05f); h.cubicTo(-R * 1.30f, cy - R * 1.62f, R * 1.30f, cy - R * 1.62f, R * 1.10f, cy + R * 0.05f)
        h.cubicTo(R * 0.94f, cy - R * 0.36f, k + R * 0.55f, cy - R * 0.56f, k, cy - R * 0.58f); h.cubicTo(k - R * 0.55f, cy - R * 0.56f, -R * 0.94f, cy - R * 0.36f, -R * 1.10f, cy + R * 0.05f); h.close()
        p.shader = null; p.color = 0xFFF7F4EA.toInt(); c.drawPath(h, p)
        // rows of waves over the top
        c.save(); c.clipPath(h); ln.color = 0xFFBDB6A6.toInt(); ln.strokeWidth = 3f
        for (q in 0..3) { path.reset(); val y = cy - R * (0.72f + q * 0.15f); var x = -R * 1.2f; path.moveTo(x, y + x * x / R * 0.26f)
            val base = y
            while (x < R * 1.2f) {
                val m = x + R * 0.11f
                val e = x + R * 0.22f
                path.quadTo(m, base + m * m / R * 0.26f - 11f, e, base + e * e / R * 0.26f)
                x = e
            }
            c.drawPath(path, ln) }
        c.restore()
        outline(c, h, OUT)
        // rolled curls at the sides (longer for the judge)
        val rows = if (look.judge) 6 else 3
        for (s in listOf(-1f, 1f)) for (q in 0 until rows) curl(c, s * R * (1.06f + (if (look.judge) 0.02f * q else 0f)) , cy - R * 0.12f + q * R * 0.25f, R * 0.20f, R * 0.125f)
    }

    private fun backHair(c: Canvas, g: StickRig) {
        if (look.wig) {
            val cy = StickRig.HEAD; val b = cy + R * (if (look.judge) 1.42f else 0.8f)
            p.shader = null; p.color = 0xFFE4DECF.toInt(); r.set(-R * 1.16f, cy - R * 0.7f, R * 1.16f, b); c.drawRoundRect(r, 40f, 40f, p)
            ln.color = ink; ln.strokeWidth = OUT; c.drawRoundRect(r, 40f, 40f, ln); return
        }
        if (look.headwrap || noHair) return
        val cy = StickRig.HEAD; val hc = greyed(); val t = g.turn.x; val sway = -g.tilt.x * 0.9f - g.lean.x * 0.6f
        when (look.hair) {
            Hair.LONG -> {
                val h = Path(); val b = cy + R * 1.55f
                h.moveTo(-R * 1.0f, cy - R * 0.4f); h.cubicTo(-R * 1.2f, cy + R * 0.4f, -R * 1.04f + sway, cy + R * 1.1f, -R * 1.10f + sway, b)
                h.quadTo(-R * 0.6f + sway, b + 12f, sway, b - 8f); h.quadTo(R * 0.6f + sway, b + 12f, R * 1.10f + sway, b)
                h.cubicTo(R * 1.04f + sway, cy + R * 1.1f, R * 1.2f, cy + R * 0.4f, R * 1.0f, cy - R * 0.4f); h.close()
                p.shader = null; p.color = ToonCharacter.shade(hc, 0.82f); c.drawPath(h, p); outline(c, h, OUT)
            }
            Hair.AFRO -> {
                val a = Path(); for (i in 0 until 18) { val q = i / 18f * 6.283f; a.addCircle(-t * 8f + cos(q) * R * 1.05f, cy - 20f + sin(q) * R * 0.98f, 27f, Path.Direction.CW) }
                p.shader = null; outline(c, a, OUT * 2f); p.color = hc; c.drawPath(a, p); c.drawCircle(-t * 8f, cy - 20f, R * 1.1f, p)
            }
            Hair.BRAIDS, Hair.LOCS -> for (i in 0 until 10) {
                val x = -R * 0.98f + i * R * 1.96f / 9f; val e = cy + R * (1.65f + 0.1f * (i % 2)); val w = if (look.hair == Hair.LOCS) 15f else 12f
                path.reset(); path.moveTo(x, cy - 10f); path.quadTo(x * 1.12f, cy + R * 0.8f, x * 1.1f + sway, e)
                ln.color = ink; ln.strokeWidth = w + 7f; c.drawPath(path, ln); ln.color = if (ToonCharacter.lum(hc) < 0.15f) 0xFF3A2C28.toInt() else hc; ln.strokeWidth = w; c.drawPath(path, ln)
            }
            Hair.PONYTAIL -> {
                val h = Path(); val k = -t
                h.moveTo(k * R * 0.5f, cy - R * 0.8f); h.cubicTo(k * R * 1.7f, cy - R * 0.9f, k * R * 1.9f + sway, cy + R * 0.3f, k * R * 1.5f + sway, cy + R * 1.3f)
                h.cubicTo(k * R * 1.35f + sway, cy + R * 0.6f, k * R * 1.2f, cy + R * 0.1f, k * R * 0.7f, cy - R * 0.2f); h.close()
                p.shader = null; p.color = hc; c.drawPath(h, p); outline(c, h, OUT)
            }
            Hair.BUN -> { p.shader = null; p.color = hc; c.drawCircle(-t * R * 0.3f, cy - R * 1.15f, 32f, p); ln.color = ink; ln.strokeWidth = OUT; c.drawCircle(-t * R * 0.3f, cy - R * 1.15f, 32f, ln) }
            else -> {}
        }
    }

    private fun frontHair(c: Canvas, cy: Float, t: Float) {
        if (look.wig) { wigFront(c, cy, t); return }
        if (strands) {
            ln.color = ink; ln.strokeWidth = 3.6f
            for (i in 0 until 8) {
                val a = -2.35f + i * 0.215f; val e = 17f + (i * 13) % 9; val b = 0.26f
                path.reset(); path.moveTo(cos(a) * R * 0.93f, cy + sin(a) * R * 0.93f); path.quadTo(cos(a) * (R + e * 0.7f), cy + sin(a) * (R + e * 0.8f), cos(a + b * (0.5f + 0.5f * t)) * (R + e), cy + sin(a + b * (0.5f + 0.5f * t)) * (R + e)); c.drawPath(path, ln)
            }
            return
        }
        if (noHair) return
        val hc = greyed(); val k = t * R * 0.30f
        p.shader = null
        if (look.headwrap) {
            val h = Path(); h.moveTo(-R * 1.03f, cy - R * 0.12f); h.cubicTo(-R * 1.4f, cy - R * 1.7f, R * 1.4f, cy - R * 1.7f, R * 1.03f, cy - R * 0.12f)
            h.quadTo(k, cy - R * 0.95f, -R * 1.03f, cy - R * 0.12f); h.close()
            p.color = look.color2; c.drawPath(h, p); outline(c, h, OUT)
            ln.color = ToonCharacter.shade(look.color2, 0.62f); ln.strokeWidth = 4f
            for (q in 0..1) { path.reset(); path.moveTo(-R * 0.9f, cy - R * (0.5f + q * 0.3f)); path.quadTo(0f, cy - R * (1.05f + q * 0.35f), R * 0.9f, cy - R * (0.5f + q * 0.3f)); c.drawPath(path, ln) }
            val kn = Path(); kn.addOval(RectF(-t * 26f - 24f, cy - R * 1.62f, -t * 26f + 24f, cy - R * 1.12f), Path.Direction.CW); p.color = look.color2; c.drawPath(kn, p); outline(c, kn, 4f)
            return
        }
        when (look.hair) {
            Hair.BALD -> {}
            Hair.WILD -> {
                ln.color = if (ToonCharacter.lum(hc) < 0.2f) 0xFF2B2220.toInt() else hc; ln.strokeWidth = 3.4f
                for (i in 0 until 30) {
                    val a = -2.95f + i * (2.75f / 29f); val e = 24f + ((i * 37) % 26); val b = 0.13f * sin(i * 0.8f)
                    path.reset(); path.moveTo(cos(a) * R * 0.95f, cy + sin(a) * R * 0.95f)
                    path.quadTo(cos(a + b) * (R + e * 0.5f), cy + sin(a + b) * (R + e * 0.5f), cos(a + b * 0.2f) * (R + e), cy + sin(a + b * 0.2f) * (R + e)); c.drawPath(path, ln)
                }
                ln.strokeWidth = 2.6f
                for (i in 0 until 9) { val x = -R * 0.55f + i * R * 0.14f; c.drawLine(x, cy - R * 0.82f + abs(i - 4) * 4f, x + ((i % 3) - 1) * 5f, cy - R * 0.62f + abs(i - 4) * 5f, ln) }
            }
            Hair.SIDES -> {
                // combed-back grey hair with sideburns, like the sample's doctor
                val h = Path(); h.moveTo(-R * 1.03f, cy + R * 0.22f); h.cubicTo(-R * 1.22f, cy - R * 0.9f, -R * 0.4f, cy - R * 1.32f, k + R * 0.28f, cy - R * 1.16f)
                h.cubicTo(R * 0.9f, cy - R * 1.05f, R * 1.16f, cy - R * 0.6f, R * 1.03f, cy + R * 0.22f)
                h.cubicTo(R * 0.9f, cy - R * 0.2f, R * 0.85f, cy - R * 0.55f, k + R * 0.42f, cy - R * 0.72f); h.cubicTo(k, cy - R * 0.62f, k - R * 0.5f, cy - R * 0.8f, -R * 0.82f, cy - R * 0.3f)
                h.quadTo(-R * 0.9f, cy, -R * 1.03f, cy + R * 0.22f); h.close()
                p.color = hc; c.drawPath(h, p); outline(c, h, 4.5f)
                ln.color = ToonCharacter.shade(hc, 0.72f); ln.strokeWidth = 3f
                for (q in 0..2) { path.reset(); path.moveTo(k + R * (0.3f - q * 0.1f), cy - R * (1.05f - q * 0.1f)); path.quadTo(-R * 0.5f, cy - R * (1.15f - q * 0.14f), -R * (0.92f - q * 0.05f), cy - R * (0.4f - q * 0.05f)); c.drawPath(path, ln) }
            }
            Hair.LONG -> {
                // parted hair flowing down both sides of the face
                for (q in listOf(-1f, 1f)) {
                    val h = Path(); val inner = q * R * 0.80f + k * 0.62f
                    h.moveTo(k * 0.7f, cy - R * 1.1f); h.cubicTo(q * R * 0.85f, cy - R * 1.28f, q * R * 1.22f, cy - R * 0.5f, q * R * 1.10f, cy + R * 0.95f)
                    h.quadTo(q * R * 0.98f, cy + R * 1.1f, q * R * 0.86f, cy + R * 0.82f)
                    h.cubicTo(q * max(R * 0.7f, abs(inner)), cy + R * 0.3f, inner, cy - R * 0.55f, k * 0.7f, cy - R * 0.78f); h.close()
                    p.color = hc; c.drawPath(h, p); outline(c, h, 4.5f)
                }
            }
            else -> {
                val low = if (look.hair == Hair.SHORT || look.hair == Hair.CURLY) -0.12f else -0.02f
                val h = Path(); h.moveTo(-R * 1.02f, cy + R * low); h.cubicTo(-R * 1.16f, cy - R * 1.42f, R * 1.16f, cy - R * 1.42f, R * 1.02f, cy + R * low)
                if (look.hair == Hair.SHORT && look.male) {
                    // short spiky cut: points along the top and an uneven hairline
                    h.reset(); h.moveTo(-R * 1.02f, cy + R * 0.02f)
                    for (i in 0..8) { val a = -2.86f + i * 0.31f; h.lineTo(cos(a) * R * 1.07f, cy + sin(a) * R * 1.05f); val b = a + 0.12f; h.lineTo(cos(b - 0.02f * t) * R * 1.22f, cy + sin(b) * R * 1.23f) }
                    h.lineTo(R * 1.02f, cy + R * 0.02f); h.lineTo(R * 0.93f, cy - R * 0.22f)
                    for (i in 1..6) { val q = 1f - i / 7f * 2f; val y = cy - R * (0.66f - 0.24f * q * q); h.lineTo(q * R * 0.86f + k * 0.4f, y - R * 0.07f); h.lineTo((q - 0.12f) * R * 0.86f + k * 0.4f, y + R * 0.05f) }
                    h.lineTo(-R * 0.93f, cy - R * 0.22f)
                } else h.cubicTo(R * 0.9f, cy - R * 0.42f, k + R * 0.55f, cy - R * 0.62f, k, cy - R * 0.64f); if (look.hair != Hair.SHORT || !look.male) h.cubicTo(k - R * 0.55f, cy - R * 0.62f, -R * 0.9f, cy - R * 0.42f, -R * 1.02f, cy + R * low); h.close()
                p.color = hc; c.drawPath(h, p); outline(c, h, 4.5f)
                ln.color = Color.argb(80, 255, 255, 255); ln.strokeWidth = 3f
                if (look.hair == Hair.CURLY || look.hair == Hair.AFRO) for (i in 0 until 7) { r.set(-R * 0.75f + i * 18f, cy - R * 1.0f + abs(i - 3) * 6f, -R * 0.75f + i * 18f + 16f, cy - R * 0.84f + abs(i - 3) * 6f); c.drawArc(r, 180f, 200f, false, ln) }
                else for (i in 0 until 5) { val x = -R * 0.6f + i * R * 0.3f; path.reset(); path.moveTo(x * 0.7f, cy - R * 1.02f + abs(i - 2) * 4f); path.quadTo(x, cy - R * 0.9f, x + k * 0.3f, cy - R * 0.7f + abs(i - 2) * 5f); c.drawPath(path, ln) }
            }
        }
        if (look.earrings && abs(t) < 2f) { val q = if (t > 0) -1f else 1f; ln.color = 0xFFE0AE36.toInt(); ln.strokeWidth = 4f; c.drawCircle(q * R * 1.0f, cy + R * 0.42f, 9f, ln) }
    }

    // ------------------------------------------------------------ reactions
    private fun effects(c: Canvas, cy: Float, fx: Float, sep: Float, ey: Float, g: StickRig) {
        val t = g.time
        if (g.action == "cry" || g.emotion == "sad") {
            val k = (t * 0.9f) % 1f; p.shader = null; p.color = Color.argb((210 * (1f - k)).toInt(), 110, 190, 240)
            c.drawCircle(fx + sep, ey + 24f + k * 46f, 6.5f, p); if (g.action == "cry") c.drawCircle(fx - sep, ey + 24f + ((k + 0.5f) % 1f) * 46f, 6f, p)
        }
        if (g.emotion == "asleep") {
            txt.color = 0xFF3E5FA8.toInt()
            for (k in 0..2) { val q = (t * 0.32f + k / 3f) % 1f; txt.textSize = 20f + q * 22f; txt.color = Color.argb((255 * (1f - q)).toInt(), 62, 95, 168); val d = if (g.turn.x >= 0f) 1f else -1f; c.drawText("Z", d * (R * 0.55f + q * 52f), cy - R - 4f - q * 74f, txt) }
        }
        if (!g.active) return
        when (g.emotion) {
            "angry" -> for (s in listOf(-1f, 1f)) for (k in 0 until 2) {
                val q = (t * 0.8f + k * 0.5f) % 1f; p.shader = null; p.color = Color.argb((170 * (1f - q)).toInt(), 235, 235, 235)
                c.drawCircle(s * (R + 14f + q * 46f), cy - 14f - q * 26f, 10f + q * 16f, p)
            }
            "shocked", "scared" -> {
                val s = if (g.turn.x >= 0) 1f else -1f; ln.color = ink; ln.strokeWidth = 4f
                for (k in 0..2) { val a = -0.95f + k * 0.32f; c.drawLine(s * cos(a) * (R + 14f), cy + sin(a) * (R + 14f), s * cos(a) * (R + 34f), cy + sin(a) * (R + 34f), ln) }
            }
            "love" -> for (k in 0 until 2) {
                val q = (t * 0.5f + k / 2f) % 1f; val x = 34f + sin(q * 5f + k) * 20f; val y = cy - R - 6f - q * 70f; val s = 13f
                p.shader = null; p.color = Color.argb((230 * (1f - q)).toInt(), 226, 50, 82)
                val h = Path(); h.moveTo(x, y + s); h.cubicTo(x - s * 1.8f, y - s * 0.4f, x - s * 0.7f, y - s * 1.8f, x, y - s * 0.6f); h.cubicTo(x + s * 0.7f, y - s * 1.8f, x + s * 1.8f, y - s * 0.4f, x, y + s); h.close(); c.drawPath(h, p)
            }
        }
    }

    // ------------------------------------------------------------ furniture (stays in the room, never moves with the body)
    fun furniture(c: Canvas, x: Float, y: Float, scale: Float, kind: String, dir: Float, col: Int, front: Boolean) {
        c.save(); c.translate(x, y); c.scale(scale * size * dir, scale * size)
        fun block(l: Float, t: Float, rr: Float, b: Float, rad: Float, cc: Int) { val q = Path(); q.addRoundRect(RectF(l, t, rr, b), rad, rad, Path.Direction.CW); p.shader = null; p.color = cc; c.drawPath(q, p); ln.shader = null; ln.color = ToonCharacter.shade(col, 0.42f); ln.strokeWidth = 4.5f; c.drawPath(q, ln) }
        val wood = 0xFF8A5A38.toInt()
        if (kind == "desk") {
            if (!front) {
                // office chair behind the desk
                p.shader = null; p.color = Color.argb(46, 30, 30, 40); c.drawOval(-120f, -10f, 190f, 14f, p)
                val cc = 0xFF41729F.toInt(); val mt = 0xFF6B737A.toInt()
                block(-20f, -112f, -8f, -20f, 3f, mt); block(-62f, -24f, 34f, -12f, 5f, mt)
                for (q in listOf(-58f, -14f, 30f)) { p.color = ink; c.drawCircle(q, -5f, 7f, p) }
                block(-98f, -330f, -44f, -132f, 24f, cc); block(-86f, -138f, 66f, -110f, 13f, ToonCharacter.shade(cc, 1.1f))
            } else {
                val wd = 0xFFC08A52.toInt()
                block(-172f, -196f, -72f, 4f, 3f, 0xFFA9743F.toInt()); block(152f, -196f, 170f, 4f, 3f, ToonCharacter.shade(wd, 0.86f)); block(120f, -196f, 132f, -22f, 2f, ToonCharacter.shade(wd, 0.66f))
                fun flat(vararg v: Float, cc: Int, lw: Float) { val q = Path(); q.moveTo(v[0], v[1]); var i = 2; while (i < v.size) { q.lineTo(v[i], v[i + 1]); i += 2 }; q.close(); p.shader = null; p.color = cc; c.drawPath(q, p); ln.shader = null; ln.color = 0xFF5B3C1E.toInt(); ln.strokeWidth = lw; c.drawPath(q, ln) }
                flat(-178f, -200f, -152f, -222f, 160f, -222f, 182f, -200f, cc = ToonCharacter.shade(wd, 1.16f), lw = 4.5f)
                block(-178f, -201f, 182f, -182f, 3f, wd)
                flat(-120f, -206f, -106f, -217f, -46f, -217f, -56f, -206f, cc = 0xFFFDFCF8.toInt(), lw = 2.4f)
                block(120f, -242f, 144f, -208f, 5f, 0xFFE0564E.toInt())
            }
        } else if (kind == "bed") {
            if (!front) {
                p.shader = null; p.color = Color.argb(50, 30, 30, 40); c.drawOval(-240f, -10f, 280f, 16f, p)
                block(-252f, -330f, -226f, 2f, 9f, wood); block(238f, -170f, 260f, 2f, 7f, wood)
                block(-232f, -72f, 244f, -34f, 5f, ToonCharacter.shade(wood, 1.15f)); block(-230f, -124f, 242f, -66f, 18f, 0xFFF7F4EE.toInt())
                // big pillow leaning on the headboard
                c.save(); c.rotate(-50f, -168f, -196f); block(-222f, -232f, -104f, -160f, 32f, Color.WHITE); c.restore()
            } else {
                val b = Path(); b.moveTo(-8f, -146f); b.cubicTo(30f, -214f, 92f, -236f, 136f, -206f); b.cubicTo(176f, -190f, 214f, -196f, 244f, -150f); b.lineTo(248f, -52f); b.lineTo(-24f, -52f); b.close()
                p.shader = null; p.color = col; c.drawPath(b, p); ln.shader = null; ln.color = ToonCharacter.shade(col, 0.42f); ln.strokeWidth = 4.5f; c.drawPath(b, ln)
                ln.color = ToonCharacter.shade(col, 0.78f); ln.strokeWidth = 3f; c.drawLine(40f, -168f, 26f, -62f, ln); c.drawLine(118f, -188f, 112f, -64f, ln); c.drawLine(196f, -168f, 204f, -64f, ln)
                val f = Path(); f.moveTo(-8f, -146f); f.quadTo(8f, -178f, 30f, -190f); f.lineTo(56f, -176f); f.quadTo(18f, -140f, 8f, -52f); f.lineTo(-24f, -52f); f.close(); p.color = 0xFFF7F4EE.toInt(); c.drawPath(f, p); ln.color = ToonCharacter.shade(col, 0.42f); ln.strokeWidth = 4f; c.drawPath(f, ln)
            }
        } else if (kind == "sit") {
            if (!front) {
                p.shader = null; p.color = Color.argb(50, 60, 40, 20); c.drawOval(-120f, -12f, 120f, 14f, p)
                block(-96f, -30f, -78f, 2f, 3f, wood); block(66f, -30f, 84f, 2f, 3f, wood)
                block(-112f, -300f, 34f, -40f, 44f, ToonCharacter.shade(col, 0.88f))
                block(-100f, -122f, 92f, -26f, 20f, col)
            } else block(-104f, -186f, -30f, -22f, 30f, ToonCharacter.shade(col, 1.12f))
        } else if (kind == "lounge") {
            if (!front) {
                p.shader = null; p.color = Color.argb(50, 60, 40, 20); c.drawOval(-130f, -12f, 140f, 14f, p)
                val wd = 0xFFB98552.toInt()
                block(-92f, -84f, -78f, 2f, 3f, wd); block(86f, -84f, 100f, 2f, 3f, wd)
                val h = Path(); h.moveTo(-62f, -122f); h.lineTo(-128f, -286f); h.quadTo(-140f, -296f, -148f, -280f); h.lineTo(-104f, -92f); h.close()
                p.color = 0xFFF4E8D2.toInt(); c.drawPath(h, p); ln.color = 0xFF6B4A2E.toInt(); ln.strokeWidth = 4.5f; c.drawPath(h, ln)
                block(-108f, -122f, 112f, -92f, 13f, 0xFFF8EEDB.toInt()); block(-108f, -94f, 112f, -78f, 4f, wd)
            }
        } else if (!front) {
            p.shader = null; p.color = Color.argb(50, 60, 40, 20); c.drawOval(-190f, -12f, 240f, 14f, p)
            block(-150f, -40f, -134f, 2f, 3f, wood); block(196f, -40f, 212f, 2f, 3f, wood)
            val h = Path(); h.moveTo(-70f, -112f); h.lineTo(-196f, -262f); h.quadTo(-216f, -270f, -222f, -246f); h.lineTo(-168f, -70f); h.close()
            p.color = ToonCharacter.shade(col, 0.92f); c.drawPath(h, p); ln.color = ToonCharacter.shade(col, 0.42f); ln.strokeWidth = 4.5f; c.drawPath(h, ln)
            block(-172f, -118f, 232f, -60f, 22f, col); block(-164f, -64f, 224f, -36f, 6f, wood)
        }
        c.restore()
    }

    private fun outline(c: Canvas, pp: Path, w: Float) { ln.shader = null; ln.color = ink; ln.strokeWidth = w; c.drawPath(pp, ln) }
}
