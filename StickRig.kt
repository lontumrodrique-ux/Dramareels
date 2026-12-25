package com.lontum.dramareels

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A value that glides to its target instead of snapping there. [w] = speed, [z] = 1 no overshoot. */
class Glide(private val w: Float, private val z: Float = 1f) {
    var x = 0f
    private var v = 0f
    fun snap(t: Float) { x = t; v = 0f }
    fun step(t: Float, dt: Float) {
        if (dt <= 0f) return
        val n = max(1, ceil(dt / 0.004f).toInt())
        val h = dt / n
        for (i in 0 until n) { v += (w * w * (t - x) - 2f * z * w * v) * h; x += v * h }
    }
}

/** What the director wants from a character at this moment. */
class StickGoal {
    var turn = 0.85f            // -1 looks left .. 0 at the camera .. 1 looks right
    var stance = "stand"        // stand, sit, lie
    var seatDir = 1f            // which way the chair or couch faces
    var emotion = "neutral"
    var action = "idle"
    var talking = false
    var mouth = 0f
    var blink = 0f
    var lookX = 0.6f
    var lookY = 0f
    var time = 0f
    var lineTime = 0f           // seconds since this line started
    var seed = 0
    var walkDist = -1f          // distance walked so far in body units, -1 = not walking
    var walkDir = 1f
    var walkEnd = 0f            // 0 walking .. 1 stopped
    var hop = -1f               // seconds since a jump started, -1 = none
    var active = true           // reaction effects (steam, tears) are showing
    var closed = 0f             // 1 = eyes kept shut
    var wink = false
    var roll = false            // rolling the eyes
    var shape = 'a'             // mouth: a open, e teeth, o round, m closed
    var desk = false            // sitting at a desk: hands rest on it
    var limp = false            // no longer breathing (dead, joking)
}

enum class Hand { RELAX, OPEN, POINT, FIST }

/**
 * The skeleton. Poses are joint angles; every joint glides to its new angle, so
 * movements are smooth, poses are held, and nothing jumps from one frame to the next.
 * Arm angles: 0 = hanging down, 90 = straight out to the side, 180 = up, negative = across the body.
 */
class StickRig(private val old: Boolean) {
    companion object {
        const val HIP = -212f
        const val TORSO = 156f
        const val SHX = 42f
        const val UP = 84f
        const val FO = 78f
        const val TH = 106f
        const val SH = 103f
        const val R = 84f
        const val HEAD = -(TORSO + 70f)   // head centre above the hip
        const val STRIDE = 92f
        const val GAVEL = 0.56f            // seconds for one knock of the gavel
    }

    class ArmG { var a = 12f; var f = -4f; var h = 0f; var hand = Hand.RELAX; var prop = "" }

    // smoothed values (index 0 = left side of the screen, 1 = right side)
    val hipX = Glide(8f); val hipY = Glide(8f); val lean = Glide(6.5f); val tilt = Glide(6f, 0.85f)
    val turn = Glide(8.5f); val shrug = Glide(10f)
    val armA = arrayOf(Glide(8.2f, 0.92f), Glide(8.2f, 0.92f))
    val armF = arrayOf(Glide(7.4f, 0.86f), Glide(7.4f, 0.86f))   // the forearm follows a little later
    val armH = arrayOf(Glide(7.5f, 0.75f), Glide(7.5f, 0.75f))
    val footX = arrayOf(Glide(11f), Glide(11f)); val footY = arrayOf(Glide(11f), Glide(11f))
    val brow = Glide(14f); val browTilt = Glide(14f); val lid = Glide(14f); val smile = Glide(12f)
    val open = Glide(38f); val shut = Glide(9f); val eye = Glide(16f); val lookX = Glide(16f); val lookY = Glide(16f)
    val hand = arrayOf(Hand.RELAX, Hand.RELAX)
    val prop = arrayOf("", "")
    var air = 0f; var crouch = 0f; var headBob = 0f; var breathe = 0f
    var blink = 0f; var emotion = "neutral"; var action = "idle"; var time = 0f; var active = true
    var shape = 'a'; var wink = false
    var talking = false; var stance = "stand"; var kneeDir = 1f; var walking = false
    private var ready = false

    private val L = ArmG(); private val T = ArmG()       // leading arm (side it faces) and trailing arm

    private fun set(g: ArmG, a: Float, f: Float, hand: Hand = Hand.RELAX, h: Float = 0f) { g.a = a; g.f = f; g.hand = hand; g.h = h }

    /** Bend the arm so the wrist lands on a point. [ox] = distance outwards from the body's middle. */
    private fun reach(g: ArmG, ox: Float, y: Float, hand: Hand = Hand.RELAX, h: Float = 0f) {
        val dx = ox - SHX; val dy = y + TORSO - 8f
        val d = sqrt(dx * dx + dy * dy).coerceIn(14f, UP + FO - 2f)
        val base = atan2(dx, dy)
        val k = acos(((UP * UP + d * d - FO * FO) / (2f * UP * d)).coerceIn(-1f, 1f))
        val k2 = acos(((FO * FO + d * d - UP * UP) / (2f * FO * d)).coerceIn(-1f, 1f))
        // elbow points away from the body; keep angles continuous over the top
        var b = base; if (b < -2.4f) b += 2f * PI.toFloat()
        val outside = b <= 1.9f
        val a = if (outside) b + k else b - k
        val f = if (outside) b - k2 else b + k2
        set(g, Math.toDegrees(a.toDouble()).toFloat(), Math.toDegrees(f.toDouble()).toFloat(), hand, h)
    }

    private fun rnd(a: Int, b: Int): Int { var n = a * 374761393 + b * 668265263; n = (n xor (n ushr 13)) * 1274126177; return (n xor (n ushr 16)) and 0x7fffffff }

    /** Gestures while speaking: pick one, hold it for a beat, move to the next. */
    private fun talkGesture(g: StickGoal) {
        val beat = 2.1f
        val n = (g.lineTime / beat).toInt()
        val list = when (g.emotion) {
            "angry" -> intArrayOf(4, 5, 4, 7)
            "sad", "scared" -> intArrayOf(2, 0, 3, 2)
            "smug" -> intArrayOf(7, 1, 2, 5)
            "happy", "love" -> intArrayOf(1, 3, 2, 6)
            else -> intArrayOf(1, 2, 6, 3, 5)
        }
        when (list[(rnd(g.seed, 7) + n) % list.size]) {
            0 -> { }
            1 -> set(L, 24f, 96f, Hand.OPEN, 8f)
            2 -> set(L, 27f, -80f, Hand.RELAX, 14f)
            3 -> { set(L, 26f, 84f, Hand.OPEN, 10f); set(T, 26f, 84f, Hand.OPEN, 10f) }
            4 -> set(L, 40f, 84f, Hand.POINT)
            5 -> set(L, 34f, 158f, Hand.POINT)
            6 -> { set(L, 30f, 118f, Hand.OPEN, -10f); set(T, 24f, -76f, Hand.RELAX, 14f) }
            7 -> { set(L, 24f, 70f, Hand.OPEN, 12f); set(T, 50f, -52f, Hand.FIST) }
        }
    }

    fun update(g: StickGoal, dtIn: Float) {
        val first = !ready
        ready = true
        val dt = dtIn.coerceIn(0f, 1.5f)
        val t = g.time
        val s = if (g.turn >= 0f) 1f else -1f
        val em = g.emotion
        time = t; emotion = em; action = g.action; active = g.active; talking = g.talking; stance = g.stance; blink = g.blink; shape = g.shape; wink = g.wink
        walking = g.walkDist >= 0f

        // ---------------- body
        var hx = 0f; var hy = HIP; var ln = 0f
        val fx = floatArrayOf(-25f, 25f); val fy = floatArrayOf(0f, 0f)
        kneeDir = s
        when (g.stance) {
            "sit" -> { val d = g.seatDir; kneeDir = d; hx = -14f * d; hy = -136f; ln = -4f * d
                fx[0] = 88f * d; fx[1] = 88f * d; fx[if (d > 0) 1 else 0] = 122f * d }
            "lie" -> { val d = g.seatDir; kneeDir = d; hx = 4f * d; hy = -150f; ln = -50f * d
                fx[0] = 188f * d; fx[1] = 188f * d; fx[if (d > 0) 0 else 1] = 146f * d; fy[0] = -124f; fy[1] = -124f }
        }
        val up = g.stance != "lie"
        if (up) ln += s * when (em) { "sad" -> 2.5f; "angry" -> 3f; "shocked", "scared" -> -3.5f; "smug" -> -1.5f; "laugh" -> -3f; else -> 0f }
        if (old && up) ln += 3f * s
        if (g.talking && up) ln += s * 0.8f * sin(t * 1.3f + g.seed)
        else if (up) ln += 0.35f * sin(t * 0.8f + g.seed)              // slow weight shift

        // ---------------- arms: resting pose first
        set(L, 13f, -5f); set(T, 13f, -5f); L.prop = ""; T.prop = ""
        if (g.stance == "sit") { reach(L, 46f, 2f, Hand.RELAX, -20f); reach(T, -20f, -4f, Hand.RELAX, 10f) }
        if (g.stance == "sit" && g.desk) { set(L, 27f, -97f, Hand.RELAX, 4f); set(T, 27f, -101f, Hand.RELAX, 4f) }
        if (g.stance == "lie") { reach(L, 0f, -46f, Hand.RELAX, 12f); reach(T, 4f, -34f, Hand.RELAX, 12f) }
        var sh = 0f
        val act = g.action
        if (walking) {
            val c = sin(g.walkDist / STRIDE * PI.toFloat()) * (1f - g.walkEnd)
            // each arm swings opposite to the leg on its side (outwards for one is inwards for the other)
            set(L, 10f + 24f * c, 4f + 34f * c); set(T, 10f - 24f * c * -1f, 4f + 30f * c)
        } else when (act) {
            "idle" -> { }
            "talk" -> if (g.stance != "lie") talkGesture(g)
                else if ((g.lineTime / 1.6f).toInt() % 2 == 0) set(L, 30f, 120f, Hand.OPEN, 0f)
            "wave" -> set(L, 74f, 162f + 17f * sin(t * 7.5f), Hand.OPEN)
            "point" -> set(L, 44f, 82f, Hand.POINT)
            "gavel" -> { // three knocks, then the gavel rests on the block
                val q = g.lineTime / GAVEL
                val up = if (q < 3f) (0.5f + 0.5f * kotlin.math.cos((q % 1f) * 2f * PI.toFloat())) else 0f
                reach(L, 62f + 26f * up, -100f - 125f * up, Hand.FIST, 75f * up); L.prop = "gavel" }
            "cross_arms" -> { set(L, 22f, -84f, Hand.RELAX, 6f); set(T, 22f, -96f, Hand.RELAX, 6f) }
            "hands_on_hips" -> { set(L, 50f, -50f, Hand.FIST); set(T, 50f, -50f, Hand.FIST) }
            "shrug" -> { set(L, 32f, 118f, Hand.OPEN, 16f); set(T, 32f, 118f, Hand.OPEN, 16f); sh = 11f }
            "facepalm" -> reach(L, 34f, HEAD - 14f, Hand.OPEN, 10f)
            "phone_call" -> { reach(T, 74f, HEAD + 24f, Hand.FIST); T.prop = "phone" }
            "cry" -> { reach(L, 44f, HEAD + 12f, Hand.FIST); reach(T, 44f, HEAD + 12f, Hand.FIST) }
            "laugh" -> { reach(L, 6f, -52f, Hand.RELAX, 10f); reach(T, 2f, -34f, Hand.RELAX, 10f) }
            "shocked" -> { set(L, 62f, 172f, Hand.OPEN, 0f); set(T, 62f, 172f, Hand.OPEN, 0f) }
            "think" -> { reach(L, 24f, HEAD + R + 6f, Hand.FIST); set(T, 20f, -88f, Hand.RELAX) }
            "scratch_head" -> set(L, 98f, 200f + 5f * sin(t * 8f), Hand.OPEN, 0f)
            "pray" -> { reach(L, 6f, -96f, Hand.RELAX, 60f); reach(T, 4f, -94f, Hand.RELAX, 60f) }
            "dance" -> { val k = sin(t * 4.2f); set(L, 72f + 26f * k, 150f + 24f * k, Hand.FIST); set(T, 72f - 26f * k, 150f - 24f * k, Hand.FIST) }
            "write" -> { val up = if (g.desk && g.stance == "sit") -44f else 0f
                reach(T, 6f, -48f + up, Hand.FIST); T.prop = "notepad"
                reach(L, -2f + 5f * sin(t * 5f), -62f + up + 2f * sin(t * 9f), Hand.FIST); L.prop = "pen" }
            "clap" -> { val o = 14f + 14f * sin(t * 9f); reach(L, o, -84f, Hand.OPEN, 50f); reach(T, o, -84f, Hand.OPEN, 50f) }
        }
        if (act == "dance" && up) { hx += 12f * sin(t * 4.2f); ln += 5f * sin(t * 4.2f) }

        // ---------------- feet: planted on the ground, stepping only when walking
        if (walking) {
            val amp = 1f - g.walkEnd
            for (i in 0..1) {
                val u = ((g.walkDist / (2f * STRIDE) + i * 0.5f) % 1f + 1f) % 1f
                val px: Float; val py: Float
                if (u < 0.5f) { px = STRIDE * (0.5f - 2f * u); py = 0f }
                else { val q = (u - 0.5f) * 2f; val e = q * q * (3f - 2f * q); px = STRIDE * (e - 0.5f); py = -34f * sin(q * PI.toFloat()) }
                fx[i] = g.walkDir * px * amp + fx[i] * g.walkEnd
                fy[i] = py * amp
            }
            kneeDir = g.walkDir
            hy += 7f * amp
            ln += 5f * g.walkDir * amp
        }

        // ---------------- one single jump: bend, fly, land
        air = 0f; crouch = 0f
        if (g.hop >= 0f && up) {
            val h = g.hop
            when {
                h < 0.20f -> crouch = 26f * sin(h / 0.20f * PI.toFloat() / 2f)
                h < 0.62f -> { val q = (h - 0.20f) / 0.42f; air = 62f * 4f * q * (1f - q); crouch = 26f * max(0f, 1f - q * 5f) }
                h < 0.95f -> { val q = (h - 0.62f) / 0.33f; crouch = 24f * sin(q * PI.toFloat()) * (1f - q * 0.4f) }
            }
            if (h < 0.62f) { set(L, 105f, 140f, Hand.OPEN); set(T, 105f, 140f, Hand.OPEN) }
        }

        // ---------------- head and face
        var tl = when (em) { "sad" -> 6f; "shocked", "scared" -> -3f; "love" -> -5f; "smug" -> -4f; "angry" -> 3f; "laugh" -> -5f; "asleep" -> 12f; "dead" -> 15f; else -> 0f } * s
        if (em == "dizzy") tl += 6f * sin(t * 1.6f)
        if (act == "think") tl -= 7f * s
        if (g.limp) { } else if (g.talking) tl += 1.3f * sin(t * 1.9f + g.seed) else tl += 0.5f * sin(t * 0.7f + g.seed * 2)
        if (act == "facepalm" || act == "cry") tl += 7f * s
        // laughing: small soft shakes, listeners: a little nod now and then
        val lau = if (act == "laugh") 3f * abs(sin(t * 9f)) else 0f
        val np = (t + (g.seed % 7) * 0.6f) % 3.7f
        val nod = if (!g.talking && np < 0.5f && act == "idle") 5f * sin(np / 0.5f * PI.toFloat()) else 0f
        headBob = nod - lau
        breathe = if (g.limp) 0f else sin(t * (if (em == "asleep") 1.2f else 1.9f) + g.seed) * (if (em == "asleep") 2f else 1f)
        if (g.limp || em == "asleep") headBob = 0f
        val bl = when (em) { "shocked", "scared" -> 11f; "sad" -> 4f; "happy", "love", "laugh" -> 6f; "angry" -> -4f; "worry" -> 6f; else -> 0f }
        val bt = when (em) { "angry" -> 1f; "sad", "scared", "worry" -> -0.8f; "smug" -> 0.25f; else -> 0f }
        val ld = when (em) { "smug" -> 0.42f; "sad" -> 0.22f; "angry" -> 0.25f; else -> 0f }
        val sm = when (em) { "happy", "love", "laugh" -> 1f; "smug" -> 0.6f; "sad" -> -0.9f; "angry" -> -0.7f; "scared", "worry" -> -0.4f; "shocked" -> -0.1f; "dizzy" -> 0.4f; else -> 0.15f }
        var op = if (g.shape == 'm' && g.talking) 0f else g.mouth
        if (g.limp) op = 0f
        if (g.active && (em == "shocked" || em == "scared")) op = max(op, 0.42f)
        if (act == "laugh") op = max(op, 0.55f + 0.12f * sin(t * 9f))

        val order = if (s > 0f) arrayOf(T, L) else arrayOf(L, T)
        fun go(q: Glide, v: Float, d: Float) { if (first) q.snap(v) else q.step(v, d) }
        go(hipX, hx, dt); go(hipY, hy, dt); go(lean, ln, dt); go(tilt, tl, dt)
        // these poses play to the camera so the hands do not cover the face
        val face = when (act) { "cry", "shocked", "shrug" -> 0.25f; "facepalm", "pray" -> 0.6f; else -> 1f }
        go(turn, g.turn * face, dt); go(shrug, sh, dt)
        for (i in 0..1) {
            go(armA[i], order[i].a, dt); go(armF[i], order[i].f, dt); go(armH[i], order[i].h, dt)
            hand[i] = order[i].hand; prop[i] = order[i].prop
            if (walking) { footX[i].snap(fx[i]); footY[i].snap(fy[i]) } else { go(footX[i], fx[i], dt); go(footY[i], fy[i], dt) }
        }
        go(brow, bl + g.mouth * 4f, dt); go(browTilt, bt, dt); go(lid, ld, dt); go(smile, sm, dt); go(open, op, dt)
        go(eye, if (em == "shocked" || em == "scared") 1.14f else 1f, dt)
        go(shut, g.closed, dt)
        go(lookX, if (g.roll) 0.25f * s else g.lookX, dt); go(lookY, if (g.roll) -0.95f else g.lookY, dt)
    }
}
