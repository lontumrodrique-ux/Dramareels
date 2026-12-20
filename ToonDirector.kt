package com.lontum.dramareels

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Stages the animated cartoon: puts the cast in the right place, picks camera shots,
 * moves lips with the voice, blinks, and plays each line's emotion and action.
 */
class ToonDirector(
    private val w: Int,
    private val h: Int,
    cast: Map<String, ToonLook>,          // lowercase name -> look
    private val scenes: List<SceneScript>,
    private val tl: Timeline,
    private val env: FloatArray,          // voice loudness, 100 values per second
    private val seed: Int
) {
    private val rate = AudioUtil.RATE.toFloat()
    private val chars = cast.mapValues { ToonCharacter(it.value) }
    private val buf = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val c = Canvas(buf)
    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val bgCache = LinkedHashMap<Int, Bitmap>()
    private val pose = ToonPose()

    private class Actor(val key: String, val ch: ToonCharacter, val baseX: Float, val phase: Float)
    private class Staging(val actors: List<Actor>, val segs: List<Segment>, val place: String, val night: Boolean)

    private val floorY = h * 0.865f
    private val charScale = h * 0.50f / 600f
    private val stagings: List<Staging> = tl.scenes.indices.map { stage(it) }

    private fun keyOf(name: String?): String? {
        if (name == null) return null
        val n = name.trim().lowercase()
        if (n.isEmpty() || n == "narrator") return null
        if (chars.containsKey(n)) return n
        return chars.keys.firstOrNull { n.contains(it) || it.contains(n) }
    }

    private fun stage(si: Int): Staging {
        val span = tl.scenes[si]
        val segs = tl.segments.filter { it.start >= span.start && it.start < span.end }
        val sc = scenes.getOrNull(si)
        val names = ArrayList<String>()
        for (s in segs) keyOf(s.speaker)?.let { if (it !in names) names.add(it) }
        sc?.characters?.forEach { n -> keyOf(n)?.let { if (it !in names) names.add(it) } }
        val shown = names.take(3)
        val xs = when (shown.size) {
            1 -> listOf(0.5f)
            2 -> listOf(0.3f, 0.7f)
            else -> listOf(0.2f, 0.5f, 0.8f)
        }
        val actors = shown.mapIndexed { i, k -> Actor(k, chars.getValue(k), xs[i] * w, (abs(k.hashCode()) % 1000) / 1000f) }
        val place = ToonSets.normalise(sc?.place ?: "", sc?.visual ?: "")
        val night = sc?.night ?: false
        return Staging(actors, segs, place, night)
    }

    private fun background(si: Int): Bitmap {
        bgCache[si]?.let { return it }
        val st = stagings[si]
        val b = ToonSets.render(st.place, st.night, w, h, seed + si)
        bgCache[si] = b
        while (bgCache.size > 2) {
            val first = bgCache.keys.first()
            bgCache.remove(first)?.recycle()
        }
        return b
    }

    fun release() {
        bgCache.values.forEach { it.recycle() }
        bgCache.clear()
        buf.recycle()
    }

    private fun ease(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

    private fun mouthAt(sample: Long): Float {
        if (env.isEmpty()) return 0f
        val i = (sample * 100 / rate).toInt()
        fun e(k: Int) = env[k.coerceIn(0, env.size - 1)]
        val v = (e(i - 1) + 2f * e(i) + e(i + 1)) / 4f
        return ((ln(v + 1f) - ln(250f)) / (ln(7000f) - ln(250f))).coerceIn(0f, 1f)
    }

    /** Draws the cartoon picture for this moment of scene [si] and returns it (reused bitmap). */
    fun render(sample: Long, si: Int): Bitmap {
        val st = stagings[si.coerceIn(0, stagings.size - 1)]
        val span = tl.scenes[si.coerceIn(0, tl.scenes.size - 1)]
        val t = sample / rate
        val walkLen = (1.3f * rate).toLong()

        // current line
        var k = -1
        for (i in st.segs.indices) if (st.segs[i].start <= sample) k = i
        val seg = st.segs.getOrNull(k)
        val speakerKey = if (seg != null && sample < seg.end) keyOf(seg.speaker) else null
        val shotKey = seg?.let { keyOf(it.speaker) }

        // where everyone is
        val xs = FloatArray(st.actors.size)
        val visible = BooleanArray(st.actors.size)
        val walking = FloatArray(st.actors.size) { -1f }
        for ((i, a) in st.actors.withIndex()) {
            var x = a.baseX
            var vis = true
            val offX = if (a.baseX < w / 2f) -0.25f * w else 1.25f * w
            val inSeg = st.segs.firstOrNull { keyOf(it.speaker) == a.key && it.action == "walk_in" }
            if (inSeg != null) {
                val ws = inSeg.start - (0.2f * rate).toLong()
                if (sample < ws) vis = false
                else if (sample < ws + walkLen) {
                    val p = (sample - ws).toFloat() / walkLen
                    x = offX + (a.baseX - offX) * ease(p)
                    walking[i] = (sample - ws) / rate * 1.6f
                }
            }
            val outSeg = st.segs.lastOrNull { keyOf(it.speaker) == a.key && it.action == "walk_out" }
            if (outSeg != null) {
                val ws = max(outSeg.start, outSeg.end - walkLen + (0.3f * rate).toLong())
                if (sample >= ws + walkLen) vis = false
                else if (sample >= ws) {
                    val p = (sample - ws).toFloat() / walkLen
                    x = a.baseX + (offX - a.baseX) * ease(p)
                    walking[i] = (sample - ws) / rate * 1.6f
                }
            }
            xs[i] = x; visible[i] = vis
        }

        // camera
        val segProgress = if (seg != null) ((sample - seg.start).toFloat() / max(1L, seg.holdEnd - seg.start)).coerceIn(0f, 1f)
        else ((sample - span.start).toFloat() / max(1L, span.end - span.start)).coerceIn(0f, 1f)
        val idx = st.actors.indexOfFirst { it.key == shotKey }
        val bigMove = seg != null && seg.action in listOf("walk_in", "walk_out", "dance", "jump")
        var z: Float
        var fx: Float
        var fy: Float
        val pattern = if (k < 0) -1 else (k + si + seed) % 3
        if (idx < 0 || !visible[idx] || bigMove || pattern == -1) {
            z = 1.04f; fx = w / 2f; fy = h * 0.5f
            if (st.actors.size >= 2 && !bigMove && idx >= 0) { z = 1.12f; fy = h * 0.52f }
        } else {
            val a = st.actors[idx]
            val headY = floorY + a.ch.headCenterY * charScale
            when {
                pattern == 1 || st.actors.size == 1 && pattern != 2 -> { z = 1.95f; fx = xs[idx]; fy = headY + h * 0.035f }
                pattern == 2 -> { z = 1.5f; fx = xs[idx]; fy = headY + h * 0.085f }
                else -> {
                    z = 1.18f
                    fx = st.actors.indices.filter { visible[it] }.map { xs[it] }.ifEmpty { listOf(w / 2f) }.average().toFloat()
                    fy = h * 0.53f
                }
            }
        }
        z *= 1f + 0.045f * segProgress
        fx += sin(t * 0.7f) * 3f
        fy += sin(t * 0.53f) * 2f
        val anchorY = h * 0.42f
        val halfW = w / (2f * z)
        fx = fx.coerceIn(halfW, w - halfW)
        fy = fy.coerceIn(anchorY / z, h - (h - anchorY) / z)

        c.save()
        c.translate(w / 2f, anchorY)
        c.scale(z, z)
        c.translate(-fx, -fy)
        c.drawBitmap(background(si), 0f, 0f, bgPaint)

        // draw back to front: further from camera centre first
        val order = st.actors.indices.sortedBy { -abs(xs[it] - fx) }
        for (i in order) {
            if (!visible[i]) continue
            val a = st.actors[i]
            // last emotion this actor had in this scene
            val mine = st.segs.lastOrNull { keyOf(it.speaker) == a.key && it.start <= sample }
            pose.emotion = mine?.emotion ?: "neutral"
            pose.time = t + a.phase * 10f
            pose.talking = speakerKey == a.key
            pose.mouth = if (pose.talking) mouthAt(sample) else 0f
            pose.mouthRound = 0.5f + 0.5f * sin(t * 9f + a.phase * 6f)
            // blink every few seconds
            val period = 2.6f + a.phase * 1.8f
            val bl = ((t + a.phase * 7f) % period) / 0.16f
            pose.blink = if (bl < 1f) 1f - abs(bl * 2f - 1f) else 0f
            // action: on the speaker's own line, with ease in and out
            pose.action = "idle"; pose.actionAmt = 0f
            if (mine != null && mine.action != "talk" && mine.action != "walk_in" && mine.action != "walk_out") {
                val a0 = mine.start - (0.15f * rate).toLong()
                val a1 = mine.end + (0.5f * rate).toLong()
                if (sample in a0 until a1) {
                    pose.action = mine.action
                    pose.actionAmt = min(ease((sample - a0) / (0.3f * rate)), ease((a1 - sample) / (0.35f * rate)))
                }
            }
            if (pose.talking && pose.action == "idle") pose.action = "talk"
            pose.jump = if (pose.action == "jump") abs(sin(t * 7f)) * 0.5f * pose.actionAmt else 0f
            pose.walkPhase = walking[i]
            // who to look at
            val target = when {
                speakerKey != null && speakerKey != a.key -> st.actors.indexOfFirst { it.key == speakerKey }.let { if (it >= 0) xs[it] else w / 2f }
                st.actors.size > 1 -> st.actors.indices.filter { it != i && visible[it] }.map { xs[it] }.ifEmpty { listOf(w / 2f) }.average().toFloat()
                else -> w / 2f
            }
            pose.facing = if (walking[i] >= 0f) (if (a.baseX > xs[i]) 1f else -1f) else if (target >= xs[i]) 1f else -1f
            if (abs(target - xs[i]) < 1f && st.actors.size == 1) pose.facing = if ((seed + si) % 2 == 0) 1f else -1f
            pose.lookX = 0.6f
            pose.lookY = if (pose.emotion == "sad") 0.5f else if (pose.action == "think") -0.7f else 0f
            a.ch.draw(c, xs[i], floorY, charScale, pose)
        }
        c.restore()
        return buf
    }

    companion object {
        val emotions = listOf("neutral", "happy", "sad", "angry", "shocked", "scared", "love", "smug", "laugh")
        val actions = listOf(
            "talk", "wave", "point", "cross_arms", "hands_on_hips", "shrug", "facepalm", "phone_call",
            "cry", "laugh", "shocked", "think", "pray", "dance", "jump", "walk_in", "walk_out"
        )

        fun emotion(raw: String): String {
            val e = raw.trim().lowercase().replace(' ', '_')
            if (e in emotions) return e
            return when {
                e.contains("surpris") || e.contains("shock") || e.contains("stun") -> "shocked"
                e.contains("fear") || e.contains("afraid") || e.contains("worr") || e.contains("nerv") || e.contains("scare") -> "scared"
                e.contains("ang") || e.contains("fur") || e.contains("mad") || e.contains("rage") || e.contains("annoy") -> "angry"
                e.contains("sad") || e.contains("cry") || e.contains("hurt") || e.contains("grief") || e.contains("upset") -> "sad"
                e.contains("love") || e.contains("roman") || e.contains("shy") || e.contains("blush") -> "love"
                e.contains("smug") || e.contains("sly") || e.contains("proud") || e.contains("arrog") || e.contains("evil") -> "smug"
                e.contains("laugh") || e.contains("funny") -> "laugh"
                e.contains("happ") || e.contains("joy") || e.contains("excit") || e.contains("glad") || e.contains("relie") -> "happy"
                else -> "neutral"
            }
        }

        fun action(raw: String): String {
            val a = raw.trim().lowercase().replace(' ', '_').replace('-', '_')
            if (a in actions) return a
            return when {
                a.contains("enter") || a.contains("arriv") || a.contains("walk_in") || a.contains("comes_in") -> "walk_in"
                a.contains("leave") || a.contains("exit") || a.contains("walk_out") || a.contains("storm") -> "walk_out"
                a.contains("wave") || a.contains("greet") -> "wave"
                a.contains("point") || a.contains("accus") -> "point"
                a.contains("cross") || a.contains("fold") -> "cross_arms"
                a.contains("hip") -> "hands_on_hips"
                a.contains("shrug") -> "shrug"
                a.contains("facepalm") || a.contains("head_in") -> "facepalm"
                a.contains("phone") || a.contains("call") -> "phone_call"
                a.contains("cry") || a.contains("weep") || a.contains("sob") -> "cry"
                a.contains("laugh") -> "laugh"
                a.contains("gasp") || a.contains("shock") -> "shocked"
                a.contains("think") || a.contains("wonder") || a.contains("chin") -> "think"
                a.contains("pray") || a.contains("beg") || a.contains("plead") -> "pray"
                a.contains("danc") || a.contains("celebr") -> "dance"
                a.contains("jump") -> "jump"
                else -> "talk"
            }
        }

        /** Loudness of the voice track, 100 values per second, for lip sync. */
        fun envelope(voice: ShortArray): FloatArray {
            val win = AudioUtil.RATE / 100
            val n = voice.size / win + 1
            val out = FloatArray(n)
            for (i in 0 until n) {
                var sum = 0.0
                val a = i * win
                val b = min(voice.size, a + win)
                for (j in a until b) { val v = voice[j].toDouble(); sum += v * v }
                out[i] = if (b > a) kotlin.math.sqrt(sum / (b - a)).toFloat() else 0f
            }
            return out
        }
    }
}
