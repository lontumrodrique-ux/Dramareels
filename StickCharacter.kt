package com.lontum.dramareels

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Pose for one frame of a stick-comedy character. */
class StickPose {
    var facing = 1f
    var stance = "stand"      // stand, sit, lie
    var mouth = 0f
    var mouthRound = 0f
    var blink = 0f
    var lookX = 0.6f
    var lookY = 0f
    var emotion = "neutral"
    var action = "idle"
    var actionAmt = 0f
    var time = 0f
    var talking = false
    var walkPhase = -1f
    var jump = 0f
    var seatColor = 0xFF6E9A5A.toInt()
}

/**
 * Comedy cartoon character in the popular "stick body, big round head" style:
 * a big expressive face, thin black arms and legs, a shirt or coat, and lots of reactions
 * (dizzy spiral eyes, steam when angry, sweat, tears, hearts). Drawn with vectors on the phone.
 */
class StickCharacter(val look: ToonLook) {

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ln = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val r = RectF()
    private val ink = 0xFF1E1A1A.toInt()
    // The popular reel style: plain white people unless a skin colour is written
    private val skin = if (look.skinGiven) look.skin else 0xFFFFFFFF.toInt()
    private val noHair = !look.hairGiven && look.male && !look.headwrap
    private val kid = look.age == Age.CHILD
    private val size = if (kid) 0.72f else 1f
    private val headR = if (kid) 92f else 80f
    private val wide = when (look.build) { Build.SLIM -> 0.86f; Build.HEAVY -> 1.35f; else -> 1f }

    // skeleton (standing, character units; feet at y = 0)
    private val hipY = -195f
    private val shY = -335f
    private val upper = 82f
    private val fore = 80f
    private val headY = -335f - 22f - (if (kid) 95f else 82f)

    val headCenterY: Float get() = headY * size
    val height: Float get() = (-headY + headR + 40f) * size

    fun draw(c: Canvas, x: Float, y: Float, scale: Float, pose: StickPose) {
        val t = pose.time
        c.save()
        c.translate(x, y)
        // shadow
        p.shader = null
        p.color = Color.argb(55, 0, 0, 0)
        val sw = if (pose.stance == "lie") 150f else 70f
        c.drawOval(-sw * scale, -12f * scale, sw * scale, 12f * scale, p)
        c.scale(scale * size * pose.facing, scale * size)

        when (pose.stance) {
            "sit" -> { drawArmchair(c, pose, back = true) }
            "lie" -> { drawCouch(c, pose) }
        }
        c.translate(0f, -pose.jump * 140f)

        when (pose.stance) {
            "sit" -> {
                // hips on the seat
                c.save(); c.translate(-6f, 50f)
                drawLegsSitting(c)
                drawUpper(c, pose, t)
                c.restore()
            }
            "lie" -> {
                c.save()
                c.translate(10f, 26f)
                drawLegsLying(c)
                c.rotate(-46f, 0f, hipY)
                drawUpper(c, pose, t)
                c.restore()
            }
            else -> {
                drawLegsStanding(c, pose)
                drawUpper(c, pose, t)
            }
        }
        c.restore()
    }

    // ------------------------------------------------------------ upper body
    private fun drawUpper(c: Canvas, pose: StickPose, t: Float) {
        val em = pose.emotion
        var lean = when (em) { "sad" -> 4f; "angry" -> 5f; "shocked", "scared" -> -6f; else -> 0f } +
            (if (look.age == Age.OLD) 4f else 0f) + (if (pose.talking) sin(t * 2.6f) * 1.6f else 0f)
        if (pose.action == "dance") lean += sin(t * 6f) * 9f
        if (pose.action == "laugh" || em == "laugh") lean += -4f + sin(t * 24f) * 2f
        val breathe = sin(t * 2.0f) * 1.5f
        val shake = if (em == "angry" && pose.talking) sin(t * 33f) * 2f else 0f

        c.save()
        c.translate(shake, breathe * 0.5f)
        c.rotate(lean, 0f, hipY)
        val arms = armTargets(pose)
        if (!arms.backInFront) drawArm(c, -32f * wide, shY + 8f, arms.bx, arms.by, arms.bEl, back = true, prop = arms.backProp)
        drawTorso(c)
        if (arms.backInFront && !arms.backOverHead) drawArm(c, -32f * wide, shY + 8f, arms.bx, arms.by, arms.bEl, back = true, prop = arms.backProp)
        c.save()
        headTransform(c, pose)
        drawHead(c, pose)
        c.restore()
        if (arms.backOverHead) drawArm(c, -32f * wide, shY + 8f, arms.bx, arms.by, arms.bEl, back = true, prop = arms.backProp)
        drawArm(c, 30f * wide, shY + 6f - arms.shrug, arms.fx, arms.fy, arms.fEl, back = false, prop = arms.frontProp)
        c.restore()
    }

    private fun headTransform(c: Canvas, pose: StickPose) {
        val t = pose.time
        var tilt = when (pose.emotion) { "sad" -> 8f; "shocked", "scared" -> -6f; "love" -> -7f; "smug" -> -5f; "angry" -> 5f; "dizzy" -> sin(t * 2.2f) * 9f; else -> 0f }
        if (pose.talking) tilt += sin(t * 3.1f) * 3f + pose.mouth * 3f
        if (pose.action == "think") tilt -= 8f
        if (pose.action == "dance") tilt += sin(t * 6f) * 7f
        c.rotate(tilt, 0f, shY - 14f)
        if (pose.talking) c.translate(0f, -pose.mouth * 4f)
    }

    // ------------------------------------------------------------ arms
    private class Arms(
        val fx: Float, val fy: Float, val fEl: Float, val bx: Float, val by: Float, val bEl: Float,
        val backInFront: Boolean, val backOverHead: Boolean, val shrug: Float, val frontProp: String, val backProp: String
    )

    private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k

    private fun armTargets(pose: StickPose): Arms {
        val t = pose.time
        val k = pose.actionAmt.coerceIn(0f, 1f)
        val sitting = pose.stance == "sit"
        // resting: hanging, or on the lap when sitting
        var fx = 30f; var fy = shY + 158f; var bx = -36f * wide; var by = shY + 158f
        if (sitting) { fx = 70f; fy = hipY - 6f; bx = 40f; by = hipY - 2f }
        if (pose.stance == "lie") { fx = 46f; fy = shY + 96f; bx = 20f; by = shY + 104f }
        var bInFront = sitting || pose.stance == "lie"
        if (pose.walkPhase >= 0f) {
            val s = sin(pose.walkPhase * Math.PI.toFloat() * 2f)
            fx = 30f + s * 60f; fy = shY + 150f; bx = -36f - s * 60f; by = shY + 150f; bInFront = false
        }
        if (pose.talking && pose.stance != "lie" && pose.action in listOf("talk", "idle", "walk_in", "walk_out")) {
            val g = (0.5f + 0.5f * sin(t * 3.0f)) * (0.35f + pose.mouth)
            fx = 88f + 25f * g; fy = shY + 50f - 45f * g
        }
        var tfx = fx; var tfy = fy; var tbx = bx; var tby = by
        var inFront = bInFront; var overHead = false; var shrug = 0f
        var fEl = 1f; var bEl = -1f
        var fProp = ""; var bProp = ""
        val hy = headY
        when (pose.action) {
            "wave" -> { tfx = 150f + sin(t * 11f) * 20f; tfy = shY - 110f; fEl = 1f }
            "point" -> { tfx = 190f; tfy = shY - 4f }
            "cross_arms" -> { tfx = -14f; tfy = shY + 52f; tbx = 36f; tby = shY + 46f; inFront = true; fEl = -1f; bEl = 1f }
            "hands_on_hips" -> { tfx = 40f * wide; tfy = hipY - 18f; tbx = -42f * wide; tby = hipY - 18f; fEl = -1f; bEl = 1f; inFront = false }
            "shrug" -> { tfx = 100f; tfy = shY + 40f; tbx = -95f; tby = shY + 40f; shrug = 10f * k; inFront = false }
            "facepalm" -> { tfx = 40f; tfy = hy + 6f }
            "phone_call" -> { tbx = -50f; tby = hy + 20f; inFront = true; overHead = true; bEl = 1f; bProp = "phone" }
            "cry" -> { tfx = 40f; tfy = hy + 8f; tbx = 2f; tby = hy + 10f; inFront = true; overHead = true; bEl = 1f }
            "laugh" -> { tfx = 34f; tfy = shY + 78f; tbx = -4f; tby = shY + 82f; inFront = true; bEl = 1f }
            "shocked", "scared" -> { tfx = 110f; tfy = hy + 60f; tbx = -88f; tby = hy + 62f; inFront = false; bEl = -1f }
            "think" -> { tfx = 48f; tfy = hy + 62f }
            "scratch_head" -> { tfx = 40f; tfy = hy - 70f; fEl = 1f }
            "pray" -> { tfx = 40f; tfy = shY + 20f; tbx = 34f; tby = shY + 22f; inFront = true; bEl = 1f }
            "dance" -> { tfx = 120f; tfy = hy - 30f + sin(t * 6f) * 60f; tbx = -110f; tby = hy - 30f - sin(t * 6f) * 60f; inFront = false }
            "angry" -> { tfx = 55f; tfy = shY + 120f + sin(t * 20f) * 4f; tbx = -55f; tby = shY + 120f; inFront = false }
            "jump" -> { tfx = 120f; tfy = hy - 70f; tbx = -110f; tby = hy - 70f; inFront = false }
            "write" -> {
                tbx = 50f; tby = shY + 90f; inFront = true; bEl = 1f; bProp = "notepad"
                tfx = 58f + sin(t * 9f) * 8f; tfy = shY + 72f + sin(t * 13f) * 4f; fProp = "pen"
            }
            "clap" -> { val o = abs(sin(t * 12f)) * 26f; tfx = 70f + o; tfy = shY + 40f; tbx = 62f - o; tby = shY + 42f; inFront = true; bEl = 1f }
        }
        if (pose.emotion == "angry" && pose.talking && pose.action == "talk") { tfx = 190f; tfy = shY }
        return Arms(
            lerp(fx, tfx, k), lerp(fy, tfy, k), fEl, lerp(bx, tbx, k), lerp(by, tby, k), bEl,
            if (k > 0.35f) inFront else bInFront, overHead && k > 0.35f, shrug,
            if (k > 0.5f) fProp else "", if (k > 0.5f) bProp else ""
        )
    }

    private fun sleeveColor(): Int = if (look.coat) 0xFFF5F5F2.toInt() else when (look.outfit) {
        Outfit.UNIFORM -> 0xFFF4F4F0.toInt()
        else -> look.color1
    }

    private fun longSleeve(): Boolean = look.coat || look.outfit == Outfit.SUIT || look.outfit == Outfit.TRADITIONAL || look.outfit == Outfit.SHIRT

    private fun drawArm(c: Canvas, sx: Float, sy: Float, tx: Float, ty: Float, side: Float, back: Boolean, prop: String) {
        var dx = tx - sx; var dy = ty - sy
        var d = sqrt(dx * dx + dy * dy)
        val maxD = upper + fore - 1f
        if (d > maxD) { dx *= maxD / d; dy *= maxD / d; d = maxD }
        if (d < 24f) d = 24f
        val a = atan2(dy, dx)
        val cosA = ((upper * upper + d * d - fore * fore) / (2f * upper * d)).coerceIn(-1f, 1f)
        val ang = a + side * acos(cosA)
        val ex = sx + cos(ang) * upper
        val ey = sy + sin(ang) * upper
        val hx = sx + dx
        val hy = sy + dy
        val sleeve = sleeveColor()
        val dim = if (back) 0.86f else 1f
        val long = longSleeve()
        // the stick arm
        ln.shader = null; ln.color = ink; ln.strokeWidth = 6f
        c.drawLine(sx, sy, ex, ey, ln); c.drawLine(ex, ey, hx, hy, ln)
        if (look.bare || (look.swimsuit) || (!look.outfitGiven && false)) { handOnly(c, hx, hy, dim); return }
        // sleeve
        val sw = if (look.coat) 30f else 24f
        ln.color = ink; ln.strokeWidth = sw + 6f
        val sEndX = if (long) ex + (hx - ex) * 0.78f else sx + (ex - sx) * 0.55f
        val sEndY = if (long) ey + (hy - ey) * 0.78f else sy + (ey - sy) * 0.55f
        c.drawLine(sx, sy, ex, ey, ln)
        if (long) c.drawLine(ex, ey, sEndX, sEndY, ln) else c.drawLine(sx, sy, sEndX, sEndY, ln)
        ln.color = ToonCharacter.shade(sleeve, dim); ln.strokeWidth = sw
        if (long) { c.drawLine(sx, sy, ex, ey, ln); c.drawLine(ex, ey, sEndX, sEndY, ln) } else c.drawLine(sx, sy, sEndX, sEndY, ln)
        // hand
        if (prop == "phone") {
            p.shader = null; p.color = ink
            c.drawRoundRect(hx - 9f, hy - 36f, hx + 13f, hy + 10f, 6f, 6f, p)
            p.color = 0xFF4A7FB5.toInt(); c.drawRoundRect(hx - 6f, hy - 33f, hx + 10f, hy + 7f, 4f, 4f, p)
        }
        if (prop == "notepad") {
            c.save(); c.rotate(-12f, hx, hy)
            p.shader = null; p.color = ink; c.drawRect(hx - 30f, hy - 52f, hx + 34f, hy + 26f, p)
            p.color = 0xFFF3E2A9.toInt(); c.drawRect(hx - 27f, hy - 49f, hx + 31f, hy + 23f, p)
            ln.color = 0xFF9AA6B8.toInt(); ln.strokeWidth = 2f
            var yy = hy - 36f; while (yy < hy + 20f) { c.drawLine(hx - 22f, yy, hx + 26f, yy, ln); yy += 10f }
            ln.color = ink; ln.strokeWidth = 3f
            for (i in 0 until 5) c.drawCircle(hx - 20f + i * 12f, hy - 50f, 3f, ln)
            c.restore()
        }
        if (prop == "pen") {
            ln.color = ink; ln.strokeWidth = 6f; c.drawLine(hx - 4f, hy + 6f, hx + 22f, hy - 24f, ln)
        }
        handOnly(c, hx, hy, dim)
    }

    private fun handOnly(c: Canvas, hx: Float, hy: Float, dim: Float) {
        p.shader = null; p.color = ink
        c.drawCircle(hx, hy, 11f, p)
        p.color = ToonCharacter.shade(skin, dim)
        c.drawCircle(hx, hy, 8f, p)
    }

    // ------------------------------------------------------------ legs
    private fun shoe(c: Canvas, x: Float, y: Float) {
        p.shader = null; p.color = ink
        c.drawOval(x - 6f, y - 9f, x + 20f, y + 2f, p)
    }

    private fun skirt(c: Canvas, top: Float, bottom: Float) {
        if (look.male || look.swimsuit || !(look.outfit == Outfit.DRESS || look.outfit == Outfit.TRADITIONAL || look.outfit == Outfit.UNIFORM)) return
        val col = if (look.outfit == Outfit.UNIFORM) look.color2 else look.color1
        val sp = Path()
        val fl = 70f * wide
        sp.moveTo(-36f * wide, top); sp.lineTo(36f * wide, top)
        sp.quadTo(fl - 6f, (top + bottom) / 2f, fl, bottom)
        sp.quadTo(0f, bottom + 10f, -fl, bottom)
        sp.quadTo(-fl + 6f, (top + bottom) / 2f, -36f * wide, top); sp.close()
        fill(c, sp, col)
    }

    private fun drawLegsStanding(c: Canvas, pose: StickPose) {
        val walking = pose.walkPhase >= 0f
        for (i in 0..1) {
            val front = i == 1
            val hx = (if (front) 14f else -14f) * wide
            var swing = 0f
            var knee = 0f
            if (walking) {
                val ph = pose.walkPhase * Math.PI.toFloat() * 2f + (if (front) 0f else Math.PI.toFloat())
                swing = sin(ph) * 28f; knee = max(0f, -sin(ph)) * 30f
            }
            if (pose.jump > 0.02f) { swing = if (front) 35f else -20f; knee = if (front) 70f else 50f }
            if (pose.action == "dance") swing = sin(pose.time * 6f + i * 3.1f) * 16f
            val a1 = Math.toRadians(swing.toDouble()).toFloat()
            val kx = hx + sin(a1) * 98f
            val ky = hipY + cos(a1) * 98f
            val a2 = Math.toRadians((swing - knee).toDouble()).toFloat()
            val fx = kx + sin(a2) * 97f
            val fy = min(0f, ky + cos(a2) * 97f)
            ln.shader = null; ln.color = ink; ln.strokeWidth = 6.5f
            c.drawLine(hx, hipY, kx, ky, ln); c.drawLine(kx, ky, fx, fy - 4f, ln)
            if (look.outfit == Outfit.SUIT || (look.male && look.outfit == Outfit.TRADITIONAL)) {
                ln.color = ink; ln.strokeWidth = 26f
                c.drawLine(hx, hipY, kx, ky, ln); c.drawLine(kx, ky, fx, fy - 16f, ln)
                ln.color = ToonCharacter.shade(if (look.outfit == Outfit.SUIT) look.color1 else look.color1, if (front) 1f else 0.86f); ln.strokeWidth = 20f
                c.drawLine(hx, hipY, kx, ky, ln); c.drawLine(kx, ky, fx, fy - 16f, ln)
            }
            shoe(c, fx, fy)
        }
        skirt(c, hipY - 6f, hipY + 95f)
        shorts(c, pose)
    }

    private fun shorts(c: Canvas, pose: StickPose) {
        if (!look.shorts && !look.bare) return
        val col = if (look.bare) look.color1 else look.color2
        val sp = Path()
        val wd = 40f * wide
        sp.moveTo(-wd, hipY - 14f); sp.lineTo(wd, hipY - 14f)
        sp.lineTo(wd + 8f, hipY + 78f); sp.lineTo(6f, hipY + 78f); sp.lineTo(2f, hipY + 26f)
        sp.lineTo(-4f, hipY + 78f); sp.lineTo(-wd - 8f, hipY + 78f); sp.close()
        fill(c, sp, col)
        ln.color = ToonCharacter.shade(col, 0.6f); ln.strokeWidth = 2.5f
        c.drawLine(-wd + 4f, hipY - 4f, wd - 4f, hipY - 4f, ln)
        c.drawLine(-2f, hipY - 2f, -8f, hipY + 14f, ln); c.drawLine(6f, hipY - 2f, 12f, hipY + 14f, ln)
    }

    private fun drawLegsSitting(c: Canvas) {
        for (i in 0..1) {
            val o = if (i == 1) 10f else -8f
            val kx = 92f + o; val ky = hipY + 4f
            val fx = 100f + o; val fy = -50f
            ln.shader = null; ln.color = ink; ln.strokeWidth = 9f
            c.drawLine(0f + o * 0.5f, hipY, kx, ky, ln); c.drawLine(kx, ky, fx, fy, ln)
            shoe(c, fx, fy)
        }
        if (!look.male && !look.swimsuit && (look.outfit == Outfit.DRESS || look.outfit == Outfit.TRADITIONAL || look.outfit == Outfit.UNIFORM)) {
            val col = if (look.outfit == Outfit.UNIFORM) look.color2 else look.color1
            val sp = Path()
            sp.moveTo(-34f, hipY - 14f); sp.lineTo(30f, hipY - 14f); sp.lineTo(108f, hipY - 8f); sp.quadTo(116f, hipY + 26f, 104f, hipY + 40f)
            sp.lineTo(-30f, hipY + 24f); sp.close()
            fill(c, sp, col)
        }
    }

    private fun drawLegsLying(c: Canvas) {
        for (i in 0..1) {
            val o = if (i == 1) 8f else -8f
            val fx = 170f + o; val fy = hipY + 20f + o * 0.5f
            ln.shader = null; ln.color = ink; ln.strokeWidth = 9f
            c.drawLine(0f, hipY + o * 0.3f, 88f, hipY + 4f + o * 0.4f, ln); c.drawLine(88f, hipY + 4f + o * 0.4f, fx, fy, ln)
            c.save(); c.rotate(-80f, fx, fy); shoe(c, fx, fy); c.restore()
        }
    }

    // ------------------------------------------------------------ torso
    private fun drawTorso(c: Canvas) {
        val top = shY - 6f
        val wTop = 46f * wide
        val wBot = (if (look.male) 40f else 36f) * wide
        val belly = if (look.build == Build.HEAVY) 18f else 0f
        // neck
        ln.shader = null; ln.color = ink; ln.strokeWidth = 9f
        c.drawLine(4f, top, 4f, headY + headR - 6f, ln)
        val tp = Path()
        tp.moveTo(-wTop, top + 14f)
        tp.quadTo(-wTop, top, -wTop + 18f, top)
        tp.lineTo(wTop - 18f, top)
        tp.quadTo(wTop, top, wTop, top + 14f)
        tp.cubicTo(wTop + belly, top + 70f, wBot + belly, hipY - 30f, wBot, hipY + 4f)
        tp.lineTo(-wBot, hipY + 4f)
        tp.cubicTo(-wBot - belly * 0.5f, hipY - 30f, -wTop, top + 70f, -wTop, top + 14f)
        tp.close()
        val body = when {
            look.bare -> skin
            look.swimsuit -> look.color1
            look.outfit == Outfit.UNIFORM -> 0xFFF4F4F0.toInt()
            look.coat && look.outfit == Outfit.SUIT -> look.color2
            else -> look.color1
        }
        fill(c, tp, body)
        c.save(); c.clipPath(tp)
        if (look.bare || look.swimsuit) {
            if (look.swimsuit) { p.shader = null; p.color = skin; r.set(-26f, top - 26f, 30f, top + 30f); c.drawOval(r, p) }
        } else when (look.outfit) {
            Outfit.SUIT -> {
                val v = Path(); v.moveTo(-16f, top); v.lineTo(20f, top); v.lineTo(2f, top + 78f); v.close()
                p.shader = null; p.color = 0xFFF3F1EC.toInt(); c.drawPath(v, p)
                tie(c, top, look.color2)
            }
            Outfit.SHIRT, Outfit.UNIFORM -> {
                collar(c, top, ToonCharacter.shade(body, 1.12f))
                if (look.outfit == Outfit.UNIFORM) tie(c, top, look.color2) else buttons(c, top, ToonCharacter.shade(body, 0.6f))
                pocket(c, top, ToonCharacter.shade(body, 0.75f))
            }
            Outfit.TSHIRT -> {
                ln.color = ToonCharacter.shade(body, 0.62f); ln.strokeWidth = 5f
                r.set(-18f, top - 20f, 24f, top + 14f); c.drawArc(r, 10f, 160f, false, ln)
            }
            Outfit.DRESS -> {
                p.shader = null; p.color = ToonCharacter.shade(look.color1, 0.72f); c.drawRect(-wBot - 10f, hipY - 34f, wBot + 10f, hipY - 24f, p)
            }
            Outfit.TRADITIONAL -> {
                p.shader = null; p.color = Color.argb(160, Color.red(look.color2), Color.green(look.color2), Color.blue(look.color2))
                var yy = top + 14f
                var row = 0
                while (yy < hipY) {
                    var xx = -wTop + (if (row % 2 == 0) 0f else 16f)
                    while (xx < wTop) { val d = Path(); d.moveTo(xx, yy - 8f); d.lineTo(xx + 8f, yy); d.lineTo(xx, yy + 8f); d.lineTo(xx - 8f, yy); d.close(); c.drawPath(d, p); xx += 32f }
                    yy += 24f; row++
                }
            }
        }
        c.restore()
        outline(c, tp, 3.5f)
        if (look.swimsuit) { ln.color = ink; ln.strokeWidth = 3f; r.set(-26f, top - 26f, 30f, top + 30f); c.drawArc(r, 0f, 180f, false, ln) }
        if (look.coat && !look.bare) {
            // open white coat over the clothes
            val coat = 0xFFF5F5F2.toInt()
            for (s in listOf(-1f, 1f)) {
                val cp = Path()
                cp.moveTo(s * 6f, top); cp.lineTo(s * (wTop + 4f), top + 4f)
                cp.cubicTo(s * (wTop + 8f), top + 80f, s * (wBot + 14f + belly), hipY - 20f, s * (wBot + 18f), hipY + 70f)
                cp.lineTo(s * 14f, hipY + 70f)
                cp.lineTo(s * 14f, top + 90f); cp.close()
                fill(c, cp, coat)
                ln.color = 0xFFB9BCC2.toInt(); ln.strokeWidth = 3f
                c.drawLine(s * 14f, top + 2f, s * 26f, top + 70f, ln)
            }
            p.shader = null; p.color = 0xFF2F6FB5.toInt()
            c.drawRect(-wTop + 10f, top + 44f, -wTop + 18f, top + 66f, p) // pen in pocket
        }
    }

    private fun collar(c: Canvas, top: Float, col: Int) {
        val cp = Path()
        cp.moveTo(-20f, top - 2f); cp.lineTo(4f, top + 26f); cp.lineTo(28f, top - 2f); cp.lineTo(18f, top + 22f); cp.lineTo(4f, top + 34f); cp.lineTo(-10f, top + 20f); cp.close()
        p.shader = null; p.color = col; c.drawPath(cp, p); outline(c, cp, 2.5f)
    }

    private fun buttons(c: Canvas, top: Float, col: Int) {
        p.shader = null; p.color = col
        var yy = top + 46f
        while (yy < hipY - 6f) { c.drawCircle(4f, yy, 3.5f, p); yy += 26f }
        ln.color = ToonCharacter.shade(col, 1.1f); ln.strokeWidth = 2.5f; c.drawLine(4f, top + 34f, 4f, hipY, ln)
    }

    private fun pocket(c: Canvas, top: Float, col: Int) {
        ln.color = col; ln.strokeWidth = 3f
        c.drawRect(14f, top + 40f, 34f, top + 60f, ln)
    }

    private fun tie(c: Canvas, top: Float, col: Int) {
        val tp = Path()
        tp.moveTo(0f, top + 6f); tp.lineTo(10f, top + 6f); tp.lineTo(13f, top + 64f); tp.lineTo(5f, top + 76f); tp.lineTo(-3f, top + 64f); tp.close()
        p.shader = null; p.color = col; c.drawPath(tp, p); outline(c, tp, 2f)
    }

    // ------------------------------------------------------------ head
    private fun drawHead(c: Canvas, pose: StickPose) {
        val em = pose.emotion
        val cx = 4f; val cy = headY; val R = headR
        drawBackHair(c, cx, cy, R)
        // head circle
        p.color = Color.BLACK
        p.shader = RadialGradient(cx + R * 0.25f, cy - R * 0.35f, R * 1.3f, ToonCharacter.shade(skin, 1.12f), ToonCharacter.shade(skin, if (look.skinGiven) 0.86f else 0.93f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, R, p)
        p.shader = null
        if (em == "angry") {
            p.color = Color.BLACK
            p.shader = LinearGradient(0f, cy - R, 0f, cy + R * 0.4f, Color.argb(170, 220, 30, 30), Color.argb(0, 220, 30, 30), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, R, p); p.shader = null
        }
        ln.color = ink; ln.strokeWidth = 4f; c.drawCircle(cx, cy, R, ln)
        if (em == "love" || (look.skinGiven && (em == "happy" || em == "laugh"))) {
            p.color = Color.argb(if (em == "love") 120 else 70, 240, 90, 100)
            c.drawOval(cx + 46f, cy + 18f, cx + 76f, cy + 34f, p); c.drawOval(cx - 30f, cy + 18f, cx - 4f, cy + 34f, p)
        }
        // stubble for scruffy men
        if (look.male && look.hair == Hair.WILD && !look.beard && look.hairGiven) {
            p.color = Color.argb(120, 40, 30, 30)
            for (i in 0 until 16) c.drawCircle(cx + 2f + (i % 8) * 8f + (i / 8) * 4f, cy + 48f + (i / 8) * 9f + (i % 3) * 2f, 1.6f, p)
        }
        // big oval eyes side by side, turned towards where the character faces
        val e1 = cx + 50f; val e2 = cx + 16f; val ey = cy - 6f
        eye(c, e2, ey, 0.95f, pose); eye(c, e1, ey, 1f, pose)
        brows(c, e1, e2, ey, em, pose)
        mouth(c, cx + 36f, cy + 40f, pose)
        if (look.mustache || (look.beard && look.age == Age.OLD)) mustache(c, cx + 40f, cy + 34f)
        if (look.beard) beard(c, cx, cy, R)
        drawFrontHair(c, cx, cy, R)
        if (look.glasses) glasses(c, e1, e2, ey)
        effects(c, cx, cy, R, pose)
    }

    private fun eye(c: Canvas, x: Float, y: Float, s: Float, pose: StickPose) {
        val em = pose.emotion
        val er = (if (em == "shocked" || em == "scared") 20f else 17f) * s
        if (em == "laugh" || pose.action == "laugh") {
            ln.color = ink; ln.strokeWidth = 5f
            r.set(x - er, y - 6f, x + er, y + 22f); c.drawArc(r, 200f, 140f, false, ln)
            return
        }
        val ew = er * 0.82f
        val eh = er * 1.12f
        r.set(x - ew, y - eh, x + ew, y + eh)
        p.shader = null; p.color = 0xFFFFFFFF.toInt(); c.drawOval(r, p)
        ln.color = ink; ln.strokeWidth = 3.2f; c.drawOval(r, ln)
        if (em == "dizzy") {
            // spiral
            val sp = Path()
            var first = true
            var a = 0f
            while (a < 6.28f * 2.6f) {
                val rr = 1.5f + a * er / (6.28f * 2.9f)
                val px = x + cos(a + pose.time * 8f) * rr; val py = y + sin(a + pose.time * 8f) * rr
                if (first) { sp.moveTo(px, py); first = false } else sp.lineTo(px, py)
                a += 0.25f
            }
            ln.strokeWidth = 2.8f; c.drawPath(sp, ln)
            return
        }
        val pr = (if (em == "shocked" || em == "scared") 5f else 8.5f) * s
        val px = x + pose.lookX * er * 0.38f
        val py = y + pose.lookY * er * 0.45f + 2f
        p.color = ink; c.drawCircle(px, py, pr, p)
        if (em == "love") {
            p.color = 0xFFE23A5A.toInt()
            val hp = Path(); hp.moveTo(px, py + 7f); hp.cubicTo(px - 13f, py - 3f, px - 5f, py - 13f, px, py - 5f); hp.cubicTo(px + 5f, py - 13f, px + 13f, py - 3f, px, py + 7f); hp.close()
            c.drawPath(hp, p)
        }
        p.color = Color.WHITE; c.drawCircle(px - pr * 0.35f, py - pr * 0.4f, 2.2f * s, p)
        // lids: blink and moods
        var lid = pose.blink
        lid = when (em) { "smug" -> max(lid, 0.5f); "sad" -> max(lid, 0.3f); "angry" -> max(lid, 0.28f); "dizzy" -> lid; else -> lid }
        if (lid > 0.02f) {
            c.save()
            val clip = Path(); clip.addOval(RectF(x - er * 0.82f, y - er * 1.12f, x + er * 0.82f, y + er * 1.12f), Path.Direction.CW); c.clipPath(clip)
            p.color = skin
            val ly = y - er * 1.12f + 2.24f * er * lid
            val tilt = if (em == "angry") 9f else if (em == "sad") -9f else 0f
            val lp = Path(); lp.moveTo(x - er - 2f, y - er - 2f); lp.lineTo(x + er + 2f, y - er - 2f)
            lp.lineTo(x + er + 2f, ly - tilt); lp.lineTo(x - er - 2f, ly + tilt); lp.close()
            c.drawPath(lp, p)
            c.restore()
            ln.color = ink; ln.strokeWidth = 3.5f; c.drawLine(x - er, ly + tilt, x + er, ly - tilt, ln)
        }
        // tired bags (scruffy look)
        if ((look.hair == Hair.WILD && look.hairGiven) || em == "sad" || em == "dizzy") {
            ln.color = Color.argb(140, 60, 40, 40); ln.strokeWidth = 2.2f
            r.set(x - er * 0.8f, y + er * 0.5f, x + er * 0.8f, y + er * 1.25f); c.drawArc(r, 20f, 140f, false, ln)
        }
    }

    private fun brows(c: Canvas, e1: Float, e2: Float, ey: Float, em: String, pose: StickPose) {
        ln.color = if (look.hairColor == 0xFFB9B6B0.toInt()) 0xFF6E6B66.toInt() else ink
        ln.strokeWidth = if (look.male) 4.5f else 3.5f
        var lift = when (em) { "shocked", "scared" -> 12f; "sad" -> 4f; "happy", "love" -> 4f; else -> 0f }
        if (pose.talking) lift += pose.mouth * 5f
        val inner = when (em) { "angry" -> 12f; "sad", "scared" -> -9f; else -> 0f }
        val by = ey - 34f - lift
        c.drawLine(e1 - 16f, by + inner, e1 + 18f, by - 4f - (if (em == "smug") 9f else 0f), ln)
        c.drawLine(e2 - 15f, by - 4f, e2 + 14f, by + inner, ln)
    }

    private fun mouth(c: Canvas, mx: Float, my: Float, pose: StickPose) {
        val em = pose.emotion
        val smile = when (em) { "happy", "love", "laugh" -> 1f; "smug" -> 0.6f; "sad" -> -0.9f; "angry" -> -0.6f; "scared" -> -0.5f; "dizzy" -> 0.35f; else -> 0.3f }
        var open = pose.mouth
        if (em == "shocked" || em == "scared") open = max(open, 0.55f)
        if (em == "laugh" || pose.action == "laugh") open = max(open, 0.6f + 0.25f * sin(pose.time * 24f))
        if (em == "angry" && pose.talking) open = max(open, 0.35f)
        val w = (22f + max(0f, smile) * 6f) * (1f - pose.mouthRound * 0.35f)
        if (open < 0.08f) {
            if (em == "dizzy") {
                ln.color = ink; ln.strokeWidth = 4f
                path.reset(); path.moveTo(mx - w, my); path.quadTo(mx - w / 2f, my - 8f, mx, my); path.quadTo(mx + w / 2f, my + 8f, mx + w, my - 2f)
                c.drawPath(path, ln); return
            }
            ln.color = ink; ln.strokeWidth = 4.5f
            path.reset(); path.moveTo(mx - w, my - smile * 5f)
            path.quadTo(mx, my + smile * 13f, mx + w, my - smile * 5f - (if (em == "smug") 7f else 0f))
            c.drawPath(path, ln)
            return
        }
        val h = 8f + open * 32f
        val mp = Path()
        mp.moveTo(mx - w, my - smile * 4f)
        mp.quadTo(mx, my - 5f + smile * 4f, mx + w, my - smile * 4f)
        mp.quadTo(mx + w * 0.9f, my + h, mx, my + h + smile * 3f)
        mp.quadTo(mx - w * 0.9f, my + h, mx - w, my - smile * 4f)
        mp.close()
        p.shader = null; p.color = 0xFF3A1214.toInt(); c.drawPath(mp, p)
        c.save(); c.clipPath(mp)
        p.color = 0xFFFFFFFF.toInt(); c.drawRect(mx - w, my - 12f, mx + w, my + 3f + open * 2f, p)
        p.color = 0xFFE0606A.toInt(); c.drawOval(mx - w * 0.6f, my + h - 10f, mx + w * 0.6f, my + h + 12f, p)
        c.restore()
        outline(c, mp, 4f)
    }

    private fun mustache(c: Canvas, x: Float, y: Float) {
        val col = if (look.hairColor == 0xFFB9B6B0.toInt()) 0xFF8E8A84.toInt() else look.hairColor
        val mp = Path()
        mp.moveTo(x - 26f, y + 4f); mp.quadTo(x - 18f, y - 12f, x, y - 6f); mp.quadTo(x + 18f, y - 12f, x + 28f, y + 4f)
        mp.quadTo(x + 12f, y, x, y + 2f); mp.quadTo(x - 12f, y, x - 26f, y + 4f); mp.close()
        p.shader = null; p.color = col; c.drawPath(mp, p); outline(c, mp, 2f)
    }

    private fun beard(c: Canvas, cx: Float, cy: Float, R: Float) {
        val bp = Path()
        bp.moveTo(cx - R * 0.7f, cy + 20f)
        bp.cubicTo(cx - R * 0.6f, cy + R + 10f, cx + R * 0.9f, cy + R + 14f, cx + R * 0.95f, cy + 16f)
        bp.cubicTo(cx + R * 0.7f, cy + 64f, cx - R * 0.2f, cy + 70f, cx - R * 0.7f, cy + 20f)
        bp.close()
        p.shader = null; p.color = look.hairColor; c.drawPath(bp, p); outline(c, bp, 2.5f)
    }

    private fun glasses(c: Canvas, e1: Float, e2: Float, ey: Float) {
        ln.color = 0xFF2A2A30.toInt(); ln.strokeWidth = 4f
        c.drawCircle(e1, ey, 24f, ln); c.drawCircle(e2, ey, 22f, ln)
        c.drawLine(e2 + 22f, ey - 3f, e1 - 24f, ey - 3f, ln)
        c.drawLine(e2 - 22f, ey - 4f, e2 - 50f, ey - 8f, ln)
        p.shader = null; p.color = Color.argb(45, 255, 255, 255)
        c.drawCircle(e1 - 6f, ey - 8f, 9f, p)
    }

    private fun drawBackHair(c: Canvas, cx: Float, cy: Float, R: Float) {
        val hc = look.hairColor
        if (look.headwrap || noHair) return
        when (look.hair) {
            Hair.AFRO -> {
                val ap = Path()
                for (i in 0 until 20) { val a = i / 20f * 6.283f; ap.addCircle(cx - 6f + cos(a) * R * 1.05f, cy - 18f + sin(a) * R * 0.95f, 26f, Path.Direction.CW) }
                ap.addCircle(cx - 6f, cy - 18f, R * 1.05f, Path.Direction.CW)
                p.shader = null; p.color = ink; c.save(); c.scale(1.04f, 1.04f, cx, cy - 18f); c.drawPath(ap, p); c.restore()
                fill(c, ap, hc, false)
            }
            Hair.LONG -> {
                val lp = Path()
                lp.moveTo(cx - R * 0.95f, cy - 20f); lp.cubicTo(cx - R * 1.25f, cy + 60f, cx - R * 1.1f, cy + 140f, cx - R * 0.8f, cy + 170f)
                lp.lineTo(cx + R * 0.4f, cy + 150f); lp.cubicTo(cx + R * 0.9f, cy + 80f, cx + R, cy, cx + R * 0.8f, cy - 30f); lp.close()
                fill(c, lp, hc)
            }
            Hair.BRAIDS, Hair.LOCS -> {
                val n = if (look.hair == Hair.BRAIDS) 9 else 7
                val w = if (look.hair == Hair.BRAIDS) 11f else 16f
                for (i in 0 until n) {
                    val x0 = cx - R * 0.95f + i * (R * 1.4f / (n - 1)); val x1 = x0 - 16f
                    ln.color = ink; ln.strokeWidth = w + 5f; c.drawLine(x0, cy - 20f, x1, cy + 150f - (i % 2) * 16f, ln)
                    ln.color = ToonCharacter.shade(hc, if (i % 2 == 0) 1.25f else 1f); ln.strokeWidth = w; c.drawLine(x0, cy - 20f, x1, cy + 150f - (i % 2) * 16f, ln)
                }
            }
            Hair.PONYTAIL -> {
                val pp = Path(); pp.moveTo(cx - R * 0.8f, cy - R * 0.6f); pp.cubicTo(cx - R * 1.9f, cy - R * 0.4f, cx - R * 1.8f, cy + R * 0.9f, cx - R * 1.4f, cy + R * 1.6f)
                pp.cubicTo(cx - R * 1.3f, cy + R * 0.8f, cx - R * 1.2f, cy, cx - R * 0.7f, cy - R * 0.3f); pp.close(); fill(c, pp, hc)
            }
            Hair.BUN -> { p.shader = null; p.color = ink; c.drawCircle(cx - R * 0.35f, cy - R * 1.08f, 36f, p); p.color = hc; c.drawCircle(cx - R * 0.35f, cy - R * 1.08f, 32f, p) }
            else -> {}
        }
    }

    private fun drawFrontHair(c: Canvas, cx: Float, cy: Float, R: Float) {
        val hc = look.hairColor
        if (noHair) return
        if (look.headwrap) {
            val hp = Path()
            hp.moveTo(cx - R * 1.02f, cy - 6f)
            hp.cubicTo(cx - R * 1.3f, cy - R * 1.6f, cx + R * 1.2f, cy - R * 1.9f, cx + R * 1.04f, cy - 14f)
            hp.cubicTo(cx + R * 0.6f, cy - R * 0.62f, cx - R * 0.6f, cy - R * 0.6f, cx - R * 1.02f, cy - 6f); hp.close()
            fill(c, hp, look.color2)
            ln.color = ToonCharacter.shade(look.color2, 0.6f); ln.strokeWidth = 4f
            path.reset(); path.moveTo(cx - R * 0.8f, cy - R * 0.7f); path.quadTo(cx, cy - R * 1.4f, cx + R * 0.9f, cy - R * 0.7f); c.drawPath(path, ln)
            val kp = Path(); kp.moveTo(cx - R * 0.2f, cy - R * 1.45f); kp.cubicTo(cx - R * 1.2f, cy - R * 2.2f, cx - R * 1.4f, cy - R * 1.2f, cx - R * 0.7f, cy - R * 1.2f); kp.close()
            fill(c, kp, look.color2)
            return
        }
        when (look.hair) {
            Hair.WILD -> {
                // lots of messy strands sticking out
                ln.color = hc; ln.strokeWidth = 3.2f
                for (i in 0 until 34) {
                    val a = (-3.0f + i * (2.9f / 33f))
                    val bx = cx + cos(a) * R * 0.96f; val by = cy + sin(a) * R * 0.96f
                    val len = 26f + ((i * 37) % 23)
                    val ex = cx + cos(a) * (R + len); val ey = cy + sin(a) * (R + len)
                    path.reset(); path.moveTo(bx, by)
                    path.quadTo((bx + ex) / 2f + ((i % 3) - 1) * 10f, (by + ey) / 2f + ((i % 2) * 2 - 1) * 8f, ex, ey)
                    c.drawPath(path, ln)
                }
                p.shader = null; p.color = Color.argb(200, Color.red(hc), Color.green(hc), Color.blue(hc))
                val cap = Path(); cap.moveTo(cx - R * 0.9f, cy - R * 0.35f); cap.quadTo(cx, cy - R * 1.25f, cx + R * 0.95f, cy - R * 0.3f)
                cap.quadTo(cx, cy - R * 0.8f, cx - R * 0.9f, cy - R * 0.35f); cap.close(); c.drawPath(cap, p)
            }
            Hair.SIDES -> {
                // balding top, big puffs at the sides (professor look)
                for (s in listOf(-1f, 1f)) {
                    val sp = Path()
                    for (i in 0 until 6) sp.addCircle(cx + s * (R * 0.82f + (i % 3) * 10f), cy - R * 0.55f + i * 13f, 20f - i, Path.Direction.CW)
                    p.shader = null; p.color = ink; c.save(); c.scale(1.06f, 1.06f, cx + s * R * 0.9f, cy - R * 0.3f); c.drawPath(sp, p); c.restore()
                    p.color = hc; c.drawPath(sp, p)
                }
                ln.color = hc; ln.strokeWidth = 3f
                for (i in 0 until 8) { val a = -2.4f + i * 0.25f; path.reset(); path.moveTo(cx + cos(a) * R * 0.95f, cy + sin(a) * R * 0.95f); path.quadTo(cx + cos(a) * (R + 22f) - 6f, cy + sin(a) * (R + 26f), cx + cos(a + 0.12f) * (R + 34f), cy + sin(a + 0.12f) * (R + 30f)); c.drawPath(path, ln) }
                p.color = Color.argb(70, 255, 255, 255); c.drawOval(cx - 10f, cy - R * 0.9f, cx + 34f, cy - R * 0.65f, p)
            }
            Hair.BALD -> {}
            else -> {
                val cap = Path()
                val low = if (look.hair == Hair.LONG) 0.1f else -0.25f
                cap.moveTo(cx - R * 1.02f, cy + R * low)
                cap.cubicTo(cx - R * 1.1f, cy - R * 1.25f, cx + R * 1.1f, cy - R * 1.3f, cx + R * 1.02f, cy - R * 0.3f)
                cap.cubicTo(cx + R * 0.6f, cy - R * 0.68f, cx - R * 0.2f, cy - R * 0.72f, cx - R * 0.72f, cy - R * 0.36f)
                cap.lineTo(cx - R * 0.8f, cy + R * low); cap.close()
                fill(c, cap, hc)
                if (look.hair == Hair.CURLY || look.hair == Hair.AFRO) {
                    ln.color = Color.argb(90, 255, 255, 255); ln.strokeWidth = 2.5f
                    for (i in 0 until 7) { r.set(cx - R * 0.8f + i * 22f, cy - R * 1.05f + abs(i - 3) * 5f, cx - R * 0.8f + i * 22f + 18f, cy - R * 0.85f + abs(i - 3) * 5f); c.drawArc(r, 180f, 200f, false, ln) }
                }
            }
        }
    }

    // ------------------------------------------------------------ reactions
    private fun effects(c: Canvas, cx: Float, cy: Float, R: Float, pose: StickPose) {
        val t = pose.time
        when (pose.emotion) {
            "angry" -> {
                // steam puffs from both sides of the head
                for (s in listOf(-1f, 1f)) {
                    for (k in 0 until 3) {
                        val ph = (t * 1.6f + k * 0.33f) % 1f
                        val x = cx + s * (R + 12f + ph * 70f); val y = cy - 10f - ph * 30f
                        p.shader = null; p.color = Color.argb((210 * (1f - ph)).toInt(), 240, 240, 240)
                        c.drawCircle(x, y, 12f + ph * 22f, p)
                    }
                }
            }
            "shocked" -> {
                ln.color = 0xFFE53935.toInt(); ln.strokeWidth = 7f
                val x = cx + R * 0.5f; val y = cy - R - 60f
                c.drawLine(x, y, x, y + 34f, ln); p.shader = null; p.color = 0xFFE53935.toInt(); c.drawCircle(x, y + 50f, 4.5f, p)
            }
            "scared" -> drop(c, cx + R * 0.9f, cy - R * 0.6f, t)
            "sad" -> {
                val k = (t * 1.3f) % 1f
                p.shader = null; p.color = 0xCC7FC8F8.toInt()
                c.drawCircle(cx + 46f, cy + 14f + k * 60f, 6f, p)
                if (pose.action == "cry") c.drawCircle(cx + 6f, cy + 14f + ((k + 0.5f) % 1f) * 60f, 5f, p)
            }
            "love" -> {
                for (k in 0 until 3) {
                    val ph = (t * 0.7f + k / 3f) % 1f
                    heart(c, cx + 40f + sin(ph * 6f + k) * 30f, cy - R - 10f - ph * 90f, 12f + k * 2f, (230 * (1f - ph)).toInt())
                }
            }
            "dizzy" -> {
                for (k in 0 until 3) {
                    val a = t * 3f + k * 2.09f
                    star(c, cx + cos(a) * R * 0.9f, cy - R - 8f + sin(a) * 14f)
                }
            }
        }
        if (pose.action == "think") {
            // thought bubble
            p.shader = null; p.color = 0xEEFFFFFF.toInt(); ln.color = ink; ln.strokeWidth = 3f
            for ((i, rr) in listOf(8f, 12f).withIndex()) { val bx = cx + R + 6f + i * 20f; val by = cy - R + 4f - i * 26f; c.drawCircle(bx, by, rr, p); c.drawCircle(bx, by, rr, ln) }
            r.set(cx + R + 20f, cy - R - 110f, cx + R + 110f, cy - R - 46f)
            c.drawOval(r, p); c.drawOval(r, ln)
            p.color = ink
            for (i in 0 until 3) c.drawCircle(cx + R + 46f + i * 16f, cy - R - 78f, 4f, p)
        }
    }

    private fun drop(c: Canvas, x: Float, y: Float, t: Float) {
        val dy = (t * 40f) % 30f
        p.shader = null; p.color = 0xDD9AD8FF.toInt()
        val sp = Path(); sp.moveTo(x, y + dy); sp.quadTo(x + 14f, y + 22f + dy, x + 6f, y + 30f + dy); sp.quadTo(x - 8f, y + 26f + dy, x, y + dy); sp.close()
        c.drawPath(sp, p); outline(c, sp, 2f)
    }

    private fun heart(c: Canvas, x: Float, y: Float, s: Float, a: Int) {
        p.shader = null; p.color = Color.argb(a.coerceIn(0, 255), 230, 50, 80)
        val hp = Path(); hp.moveTo(x, y + s); hp.cubicTo(x - s * 1.8f, y - s * 0.4f, x - s * 0.7f, y - s * 1.8f, x, y - s * 0.6f)
        hp.cubicTo(x + s * 0.7f, y - s * 1.8f, x + s * 1.8f, y - s * 0.4f, x, y + s); hp.close(); c.drawPath(hp, p)
    }

    private fun star(c: Canvas, x: Float, y: Float) {
        val sp = Path()
        for (i in 0 until 10) { val a = -1.5708f + i * 0.6283f; val rr = if (i % 2 == 0) 14f else 6f; if (i == 0) sp.moveTo(x + cos(a) * rr, y + sin(a) * rr) else sp.lineTo(x + cos(a) * rr, y + sin(a) * rr) }
        sp.close(); p.shader = null; p.color = 0xFFF7C948.toInt(); c.drawPath(sp, p); outline(c, sp, 2f)
    }

    // ------------------------------------------------------------ furniture
    private fun drawArmchair(c: Canvas, pose: StickPose, back: Boolean) {
        val col = pose.seatColor
        if (back) {
            val bp = Path(); r.set(-96f, -360f, 46f, -96f); bp.addRoundRect(r, 46f, 46f, Path.Direction.CW)
            fill(c, bp, ToonCharacter.shade(col, 0.88f))
            val sp = Path(); r.set(-96f, -170f, 130f, -96f); sp.addRoundRect(r, 24f, 24f, Path.Direction.CW)
            fill(c, sp, col)
            // legs
            p.shader = null; p.color = 0xFF5A3A26.toInt()
            c.drawRect(-84f, -96f, -70f, -40f, p); c.drawRect(108f, -96f, 122f, -40f, p)
        }
    }

    private fun drawCouch(c: Canvas, pose: StickPose) {
        val col = 0xFFE3CFAE.toInt()
        val head = Path(); r.set(-232f, -320f, -150f, -100f); head.addRoundRect(r, 36f, 36f, Path.Direction.CW)
        fill(c, head, ToonCharacter.shade(col, 0.9f))
        val seat = Path(); r.set(-232f, -190f, 160f, -100f); seat.addRoundRect(r, 30f, 30f, Path.Direction.CW)
        fill(c, seat, col)
        val pil = Path(); r.set(-220f, -262f, -146f, -186f); pil.addRoundRect(r, 30f, 30f, Path.Direction.CW)
        fill(c, pil, ToonCharacter.shade(col, 1.12f))
        p.shader = null; p.color = 0xFF5A3A26.toInt()
        c.drawRect(-214f, -100f, -198f, -50f, p); c.drawRect(126f, -100f, 142f, -50f, p)
    }

    // ------------------------------------------------------------ helpers
    private fun fill(c: Canvas, pp: Path, col: Int, withOutline: Boolean = true) {
        p.color = Color.BLACK
        p.shader = LinearGradient(0f, -600f, 0f, 0f, ToonCharacter.shade(col, 1.1f), ToonCharacter.shade(col, 0.84f), Shader.TileMode.CLAMP)
        c.drawPath(pp, p)
        p.shader = null
        if (withOutline) outline(c, pp, 4f)
    }

    private fun outline(c: Canvas, pp: Path, w: Float) {
        ln.shader = null; ln.color = ink; ln.strokeWidth = w
        c.drawPath(pp, ln)
    }
}
