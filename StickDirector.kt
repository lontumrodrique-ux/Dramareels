package com.lontum.dramareels

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Animates a single comedy video: places the cast (standing, sitting or lying),
 * moves lips with the voice, plays each line's emotion and action, and draws the
 * red title banner and the big captions with emoji.
 */
class StickDirector(
    private val w: Int,
    private val h: Int,
    cast: Map<String, ToonLook>,
    private val places: List<Pair<String, Boolean>>,   // place + night, one per scene
    private val tl: Timeline,
    private val env: FloatArray,
    private val seed: Int,
    private val title: String,
    private val laughStart: Long                       // -1 when there is no laughing ending
) {
    private val rate = AudioUtil.RATE.toFloat()
    private val chars = cast.mapValues { StickCharacter(it.value) }
    val frame: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val c = Canvas(frame)
    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val bgCache = LinkedHashMap<Int, Bitmap>()
    private val pose = StickPose()

    private class Actor(val key: String, val ch: StickCharacter, val baseX: Float, val phase: Float, val firstStance: String)
    private class Staging(val actors: List<Actor>, val segs: List<Segment>, val place: String, val night: Boolean)

    private val floorY = h * 0.82f
    private val charScale = h * 0.52f / 600f
    private val stagings: List<Staging> = tl.scenes.indices.map { stage(it) }

    // text
    private val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    private val capFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = bold; textAlign = Paint.Align.CENTER }
    private val capStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF111111.toInt(); typeface = bold; textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND
    }
    private val banner = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bannerText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = bold; textAlign = Paint.Align.CENTER }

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
        val names = ArrayList<String>()
        for (s in segs) keyOf(s.speaker)?.let { if (it !in names) names.add(it) }
        val shown = names.take(3)
        val firsts = shown.map { k -> segs.firstOrNull { keyOf(it.speaker) == k && it.stance != null }?.stance ?: "stand" }
        val lying = shown.indices.filter { firsts[it] == "lie" }.take(1)
        val xs = FloatArray(shown.size)
        if (lying.isNotEmpty()) {
            // the couch needs room: put it on the right and everyone else on the left
            xs[lying[0]] = 0.58f
            val others = shown.indices.filter { it != lying[0] }
            val spots = if (others.size == 1) listOf(0.14f) else listOf(0.13f, 0.9f)
            others.forEachIndexed { j, i -> xs[i] = spots[j] }
        } else {
            val spots = when (shown.size) { 1 -> listOf(0.5f); 2 -> listOf(0.3f, 0.7f); else -> listOf(0.2f, 0.5f, 0.8f) }
            shown.indices.forEach { xs[it] = spots[it] }
        }
        val actors = shown.mapIndexed { i, k -> Actor(k, chars.getValue(k), xs[i] * w, (abs(k.hashCode()) % 1000) / 1000f, firsts[i]) }
        val pl = places.getOrNull(si) ?: Pair("living_room", false)
        return Staging(actors, segs, pl.first, pl.second)
    }

    private fun background(si: Int): Bitmap {
        bgCache[si]?.let { return it }
        val st = stagings[si]
        val b = ToonSets.render(st.place, st.night, w, h, seed + si)
        bgCache[si] = b
        while (bgCache.size > 2) bgCache.remove(bgCache.keys.first())?.recycle()
        return b
    }

    fun release() {
        bgCache.values.forEach { it.recycle() }
        bgCache.clear()
        frame.recycle()
    }

    private fun ease(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

    private fun mouthAt(sample: Long): Float {
        if (env.isEmpty()) return 0f
        val i = (sample * 100 / rate).toInt()
        fun e(k: Int) = env[k.coerceIn(0, env.size - 1)]
        val v = (e(i - 1) + 2f * e(i) + e(i + 1)) / 4f
        return ((ln(v + 1f) - ln(250f)) / (ln(7000f) - ln(250f))).coerceIn(0f, 1f)
    }

    private fun seatColor(place: String) = when (place) {
        "beach" -> 0xFFE8D9BC.toInt()
        "office", "hospital" -> 0xFF6E9A5A.toInt()
        "living_room" -> 0xFF3D6E8C.toInt()
        "church", "classroom" -> 0xFF8A5A3A.toInt()
        else -> 0xFFB5542B.toInt()
    }

    /** Draws the whole frame for this moment. */
    fun draw(sample: Long): Bitmap {
        val si = tl.sceneAt(sample).coerceIn(0, stagings.size - 1)
        val span = tl.scenes[si]
        val fade = (0.3f * rate).toLong()
        if (si > 0 && sample - span.start < fade) {
            // quick dip through black between scenes
            val a = ((sample - span.start).toFloat() / fade).coerceIn(0f, 1f)
            if (a < 0.5f) {
                renderScene(si - 1, tl.scenes[si - 1].end - 1)
                c.drawColor(Color.argb((510 * a).toInt().coerceIn(0, 255), 0, 0, 0))
            } else {
                renderScene(si, sample)
                c.drawColor(Color.argb((510 * (1f - a)).toInt().coerceIn(0, 255), 0, 0, 0))
            }
        } else renderScene(si, sample)
        drawTitle()
        drawCaption(sample)
        return frame
    }

    private fun renderScene(si: Int, sample: Long) {
        val st = stagings[si]
        val t = sample / rate
        val walkLen = (1.2f * rate).toLong()
        val laughing = laughStart in 0..sample

        var k = -1
        for (i in st.segs.indices) if (st.segs[i].start <= sample) k = i
        val seg = st.segs.getOrNull(k)
        val speakerKey = if (seg != null && sample < seg.end && !laughing) keyOf(seg.speaker) else null

        val xs = FloatArray(st.actors.size)
        val visible = BooleanArray(st.actors.size)
        val walking = FloatArray(st.actors.size) { -1f }
        for ((i, a) in st.actors.withIndex()) {
            var x = a.baseX
            var vis = true
            val offX = if (a.baseX < w / 2f) -0.3f * w else 1.3f * w
            val inSeg = st.segs.firstOrNull { keyOf(it.speaker) == a.key && it.action == "walk_in" }
            if (inSeg != null) {
                val ws = inSeg.start - (0.2f * rate).toLong()
                if (sample < ws) vis = false
                else if (sample < ws + walkLen) {
                    x = offX + (a.baseX - offX) * ease((sample - ws).toFloat() / walkLen)
                    walking[i] = (sample - ws) / rate * 1.7f
                }
            }
            val outSeg = st.segs.lastOrNull { keyOf(it.speaker) == a.key && it.action == "walk_out" }
            if (outSeg != null) {
                val ws = max(outSeg.start, outSeg.end - walkLen + (0.3f * rate).toLong())
                if (sample >= ws + walkLen) vis = false
                else if (sample >= ws) {
                    x = a.baseX + (offX - a.baseX) * ease((sample - ws).toFloat() / walkLen)
                    walking[i] = (sample - ws) / rate * 1.7f
                }
            }
            xs[i] = x; visible[i] = vis
        }

        // camera: mostly a steady wide shot, with a punch-in on big reactions
        val idx = st.actors.indexOfFirst { it.key == speakerKey }
        var z = 1.02f
        var fx = w / 2f
        var fy = h * 0.5f
        val big = seg != null && (seg.emotion in listOf("angry", "shocked", "scared", "dizzy") || seg.action in listOf("point", "facepalm", "cry"))
        if (idx >= 0 && visible[idx] && big && walking[idx] < 0f && st.actors.size > 1) {
            val a = st.actors[idx]
            z = 1.32f
            fx = xs[idx]
            fy = floorY + a.ch.headCenterY * charScale + h * 0.16f
        }
        if (laughing) { z = 1.06f; fx = w / 2f; fy = h * 0.5f }
        val segLen = if (seg != null) max(1L, seg.holdEnd - seg.start) else 1L
        val prog = if (seg != null) ((sample - seg.start).toFloat() / segLen).coerceIn(0f, 1f) else 0f
        z *= 1f + 0.03f * prog
        val anchorY = h * 0.5f
        val halfW = w / (2f * z)
        fx = fx.coerceIn(halfW, w - halfW)
        fy = fy.coerceIn(anchorY / z, h - (h - anchorY) / z)

        c.save()
        c.translate(w / 2f, anchorY)
        c.scale(z, z)
        c.translate(-fx, -fy)
        c.drawBitmap(background(si), 0f, 0f, bgPaint)

        // lying actors first (their couch is big), then the rest
        val order = st.actors.indices.sortedBy { if (currentStance(st, it, sample) == "lie") 0 else 1 }
        for (i in order) {
            if (!visible[i]) continue
            val a = st.actors[i]
            val mine = st.segs.lastOrNull { keyOf(it.speaker) == a.key && it.start <= sample }
            pose.stance = currentStance(st, i, sample)
            pose.emotion = mine?.emotion ?: "neutral"
            pose.time = t + a.phase * 10f
            pose.talking = speakerKey == a.key
            pose.mouth = if (pose.talking) mouthAt(sample) else 0f
            pose.mouthRound = 0.5f + 0.5f * sin(t * 9f + a.phase * 6f)
            val period = 2.6f + a.phase * 1.8f
            val bl = ((t + a.phase * 7f) % period) / 0.16f
            pose.blink = if (bl < 1f) 1f - abs(bl * 2f - 1f) else 0f
            pose.action = "idle"; pose.actionAmt = 0f
            if (mine != null && mine.action != "talk" && mine.action != "walk_in" && mine.action != "walk_out") {
                val a0 = mine.start - (0.15f * rate).toLong()
                val a1 = mine.end + (0.6f * rate).toLong()
                if (sample in a0 until a1) {
                    pose.action = mine.action
                    pose.actionAmt = min(ease((sample - a0) / (0.3f * rate)), ease((a1 - sample) / (0.35f * rate)))
                }
            }
            if (laughing) { pose.emotion = "laugh"; pose.action = "laugh"; pose.actionAmt = 1f }
            if (pose.talking && pose.action == "idle") pose.action = "talk"
            pose.jump = if (pose.action == "jump") abs(sin((t - (mine?.start ?: 0L) / rate) * 5f)) * 0.55f * pose.actionAmt else 0f
            pose.walkPhase = walking[i]
            pose.seatColor = seatColor(st.place)
            val target = when {
                speakerKey != null && speakerKey != a.key -> st.actors.indexOfFirst { it.key == speakerKey }.let { if (it >= 0) xs[it] else w / 2f }
                st.actors.size > 1 -> st.actors.indices.filter { it != i && visible[it] }.map { xs[it] }.ifEmpty { listOf(w / 2f) }.average().toFloat()
                else -> w / 2f
            }
            pose.facing = if (walking[i] >= 0f) (if (a.baseX > xs[i]) 1f else -1f) else if (target >= xs[i]) 1f else -1f
            if (abs(target - xs[i]) < 1f) pose.facing = if ((seed + si) % 2 == 0) 1f else -1f
            if (pose.stance == "lie") pose.facing = if (xs[i] > w / 2f) -1f else 1f // head towards the near edge
            pose.lookX = if (pose.stance == "lie") 0.2f else 0.6f
            pose.lookY = if (pose.emotion == "sad") 0.5f else if (pose.action == "think") -0.7f else if (pose.stance == "lie") -0.6f else 0f
            a.ch.draw(c, xs[i], floorY, charScale, pose)
        }
        c.restore()
    }

    private fun currentStance(st: Staging, i: Int, sample: Long): String {
        val a = st.actors[i]
        return st.segs.lastOrNull { keyOf(it.speaker) == a.key && it.stance != null && it.start <= sample }?.stance ?: a.firstStance
    }

    // ------------------------------------------------------------ text
    private fun drawTitle() {
        if (title.isBlank()) return
        var size = 40f
        bannerText.textSize = size
        var tw = bannerText.measureText(title)
        while (tw > w * 0.84f && size > 24f) { size -= 2f; bannerText.textSize = size; tw = bannerText.measureText(title) }
        val bw = tw + 44f
        val top = h * 0.035f
        val r = RectF(w / 2f - bw / 2f, top, w / 2f + bw / 2f, top + size + 30f)
        banner.shader = null
        banner.color = Color.argb(90, 0, 0, 0)
        c.drawRoundRect(RectF(r.left + 4f, r.top + 6f, r.right + 4f, r.bottom + 6f), 14f, 14f, banner)
        banner.color = Color.BLACK
        banner.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0xFFF0453A.toInt(), 0xFFC62828.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(r, 14f, 14f, banner)
        banner.shader = null
        c.drawText(title, w / 2f, r.top + size + 6f, bannerText)
    }

    private fun wrap(text: String, p: Paint, maxW: Float): List<String> {
        val words = text.split(" ").filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        var line = ""
        for (wd in words) {
            val cand = if (line.isEmpty()) wd else "$line $wd"
            if (p.measureText(cand) <= maxW || line.isEmpty()) line = cand else { out.add(line); line = wd }
        }
        if (line.isNotEmpty()) out.add(line)
        return out
    }

    private fun drawCaption(sample: Long) {
        val laughing = laughStart in 0..sample
        val seg = tl.segments.lastOrNull { it.start <= sample && sample < it.holdEnd }
        val text = when {
            laughing -> "😂😂😂"
            seg != null -> seg.text
            else -> return
        }
        val since = if (laughing) (sample - laughStart) / rate else (sample - seg!!.start) / rate
        val pop = if (since < 0.15f) 0.82f + 0.18f * ease(since / 0.15f) else 1f
        var size = 48f
        capFill.textSize = size; capStroke.textSize = size
        var lines = wrap(text, capFill, w * 0.86f)
        while (lines.size > 4 && size > 32f) { size -= 3f; capFill.textSize = size; capStroke.textSize = size; lines = wrap(text, capFill, w * 0.86f) }
        capStroke.strokeWidth = size * 0.2f
        val lineH = size * 1.18f
        val centerY = h * 0.69f
        var y = centerY - (lines.size - 1) * lineH / 2f + size * 0.35f
        c.save()
        c.scale(pop, pop, w / 2f, centerY)
        for (l in lines) {
            c.drawText(l, w / 2f, y, capStroke)
            c.drawText(l, w / 2f, y, capFill)
            y += lineH
        }
        c.restore()
    }
}
