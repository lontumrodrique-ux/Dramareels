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

/** Your channel: the name on the shirt and the laughing card at the end. */
data class Brand(val shirt: String, val channel: String, val card: Boolean) {
    /** Puts the name on one person's T-shirt: the character with that name, or the first man in ordinary clothes. */
    fun dress(looks: Map<String, ToonLook>): Map<String, ToonLook> {
        if (shirt.isBlank()) return looks
        fun plain(l: ToonLook) = !l.coat && !l.robe && !l.bare && !l.swimsuit && l.outfit in listOf(Outfit.SHIRT, Outfit.TSHIRT)
        val who = looks.keys.firstOrNull { shirt.lowercase().startsWith(it) && plain(looks.getValue(it)) }
            ?: looks.keys.firstOrNull { val l = looks.getValue(it); !Regex("thief|robber|criminal|killer|drunk").containsMatchIn(it) && l.male && l.age != Age.OLD && plain(l) } ?: return looks
        return looks.mapValues { (k, l) -> if (k == who) l.copy(outfit = Outfit.TSHIRT, print = shirt) else l }
    }
}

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
    private val laughStart: Long,                      // -1 when there is no laughing ending
    private val brand: Brand? = null,
    private val titleMode: Int = 1,                    // 0 first seconds, 1 whole video, 2 never
    private val captions: Boolean = true
) {
    private val rate = AudioUtil.RATE.toFloat()
    private val chars = cast.mapValues { StickCharacter(it.value) }
    val frame: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val c = Canvas(frame)
    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val bgCache = LinkedHashMap<Int, Bitmap>()
    private val goal = StickGoal()

    /** [seat] is the chair or couch that stays in the room for this person ("" = none). */
    private class Actor(val key: String, val ch: StickCharacter, val baseX: Float, val id: Int, val firstStance: String, val seat: String, val seatDir: Float, val rig: StickRig, val shift: Glide = Glide(6f), val raise: Float = 0f, val size: Float = 1f, val desk: Boolean = false) { val judge get() = raise > 0f }
    /** A slow push towards one person's face; the camera is still at all other times. */
    private class Shot(val from: Long, val to: Long, val who: Int, val zoom: Float)
    private class Staging(val actors: List<Actor>, val segs: List<Segment>, val place: String, val night: Boolean, val scale: Float) {
        var last = -1L                       // moment last animated, so movement continues smoothly from it
        var camX = 0f; var camY = 0f; var camZ = 1f
        var shots: List<Shot> = emptyList()
    }

    private val floorY = h * 0.845f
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
        val court = places.getOrNull(si)?.first == "court"
        val judge = if (court) shown.indexOfFirst { chars.getValue(it).look.judge } else -1
        val sits = shown.indices.filter { i -> segs.any { keyOf(it.speaker) == shown[i] && it.stance == "sit" } }
        val place = places.getOrNull(si)?.first ?: "living_room"
        val lying = shown.indices.filter { firsts[it] == "lie" }.take(1)
        val deskOwner = if (place !in listOf("office", "hospital", "police_station", "classroom") || lying.isNotEmpty() || sits.isEmpty()) -1
            else sits.firstOrNull { i -> val l = chars.getValue(shown[i]).look; l.coat || Regex("doctor|officer|police|boss|teacher|principal|manager|director|nurse|banker|judge").containsMatchIn(shown[i]) } ?: sits.firstOrNull { chars.getValue(shown[it]).look.outfit in listOf(Outfit.SUIT, Outfit.UNIFORM) } ?: if (sits.size == 1) sits[0] else -1
        val xs = FloatArray(shown.size)
        if (court) {
            // the judge sits high in the middle, everyone else stands on the two sides
            val spots = floatArrayOf(0.16f, 0.85f, 0.5f)
            shown.indices.filter { it != judge }.forEachIndexed { j, i -> xs[i] = spots[j] }
            if (judge >= 0) xs[judge] = 0.5f
        } else if (deskOwner >= 0) {
            // behind the desk on the right, visitors on the left
            xs[deskOwner] = 0.765f
            val others = shown.indices.filter { it != deskOwner }
            others.forEachIndexed { j, i -> xs[i] = if (others.size == 1) 0.235f else if (j == 0) 0.14f else 0.42f }
        } else if (lying.isNotEmpty()) {
            // the couch needs room: put it on the right and everyone else on the left
            xs[lying[0]] = 0.525f
            val others = shown.indices.filter { it != lying[0] }
            val spots = if (others.size == 1) listOf(0.17f) else listOf(0.13f, 0.89f)
            others.forEachIndexed { j, i -> xs[i] = spots[j] }
        } else {
            val spots = when (shown.size) { 1 -> listOf(0.5f); 2 -> listOf(0.25f, 0.75f); else -> listOf(0.18f, 0.5f, 0.82f) }
            shown.indices.forEach { xs[it] = spots[it] }
        }
        val mid = if (xs.isEmpty()) 0.5f else xs.average().toFloat()
        val actors = shown.mapIndexed { i, k ->
            val st = segs.filter { keyOf(it.speaker) == k }.mapNotNull { it.stance }
            val seat = if (court) "" else if ("lie" in st) (if (place == "bedroom" || place == "hospital") "bed" else "lie") else if (i == deskOwner) "desk" else if ("sit" in st) "sit" else ""
            val dir = if (seat == "lie" || seat == "bed" || seat == "desk") (if (xs[i] > 0.5f) -1f else 1f) else if (xs[i] <= mid) 1f else -1f
            val ch = chars.getValue(k)
            Actor(k, ch, xs[i] * w, abs(k.hashCode()) % 997, if (court) "stand" else firsts[i], seat, dir, ch.newRig(), raise = if (i == judge) h * 0.186f else 0f, size = if (i == judge) 0.88f else 1f, desk = i == deskOwner)
        }
        val pl = places.getOrNull(si) ?: Pair("living_room", false)
        val sc = h / 1280f * (if (shown.size >= 3 || court) 1.08f else 1.25f)
        val out = Staging(actors, segs, pl.first, pl.second, sc)
        out.shots = shots(out, si)
        return out
    }

    /** Picks the moments worth a close-up: a big reaction now and then, and always the punchline. */
    private fun shots(st: Staging, si: Int): List<Shot> {
        val out = ArrayList<Shot>()
        val big = listOf("shocked", "angry", "scared", "dizzy", "dead")
        val span = tl.scenes[si]
        fun who(s: Segment) = st.actors.indexOfFirst { it.key == keyOf(s.speaker) }
        fun ok(s: Segment) = who(s) >= 0 && "walk" !in s.action && "jump" !in s.action
        val last = if (si == tl.scenes.size - 1) (st.segs.takeLast(2).lastOrNull { it.emotion in big && ok(it) } ?: st.segs.lastOrNull()?.takeIf { ok(it) }) else null
        var free = span.start + (5f * rate).toLong()
        for (s in st.segs) {
            if (s === last) out.add(Shot(s.start, if (s === st.segs.last()) (if (laughStart > 0) laughStart else span.end) else s.holdEnd, who(s), 1.55f))
            else if (s.emotion in big && ok(s) && s.start > free && (last == null || last.start - s.holdEnd > 2.5f * rate) && (s.end - s.start) > 0.9f * rate) {
                out.add(Shot(s.start, s.holdEnd, who(s), 1.3f)); free = s.holdEnd + (7f * rate).toLong()
            }
        }
        return out
    }

    private fun background(si: Int): Bitmap {
        bgCache[si]?.let { return it }
        val st = stagings[si]
        val b = ToonSets.render(st.place, st.night, w * 3 / 2, h * 3 / 2, seed + si)      // larger, so close-ups stay sharp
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

    // ---------------- mouth shapes that follow the words
    private val spoken = HashMap<Segment, Pair<IntArray, String>>()

    private fun shapeOf(ch: Char) = when (ch) {
        'a', 'à', 'â', 'h', 'r', 'l', 'k', 'g' -> 'a'
        'o', 'u', 'w', 'q', 'ô', 'ù', 'û' -> 'o'
        'm', 'b', 'p' -> 'm'
        else -> 'e'
    }

    /** Letters are spread over the parts of the recording where there really is a voice. */
    private fun shapeAt(s: Segment, sample: Long): Char {
        val (cum, letters) = spoken.getOrPut(s) {
            val a = (s.start * 100 / rate).toInt(); val b = (s.end * 100 / rate).toInt()
            var k = 0
            val c = IntArray(max(1, b - a)) { i -> if (a + i < env.size && env[a + i] > 450f) k++; k }
            Pair(c, ScriptParser.spoken(s.text).lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "a" })
        }
        // hold each shape for a moment, like hand-drawn lip sync
        val i = ((sample - s.start) * 100 / rate / 8).toInt() * 8 + 4
        val done = cum[i.coerceIn(0, cum.size - 1)].toFloat() / max(1, cum.last())
        return shapeOf(letters[(done * letters.length).toInt().coerceIn(0, letters.length - 1)])
    }

    private fun seatColor(place: String, seat: String) = if (seat == "bed") 0xFF7FA9D6.toInt() else if (seat == "lie") 0xFFE6CDB0.toInt() else when (place) {
        "beach" -> 0xFFE8D9BC.toInt()
        "office", "hospital" -> 0xFF6E9A5A.toInt()
        "living_room" -> 0xFF3D6E8C.toInt()
        "church", "classroom" -> 0xFF8A5A3A.toInt()
        else -> 0xFFB5542B.toInt()
    }

    /** Draws the whole frame for this moment. */
    fun draw(sample: Long): Bitmap {
        if (brand?.card == true && laughStart in 0..sample) { drawCard(sample); return frame }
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
        drawTitle(sample)
        if (captions) drawCaption(sample)
        return frame
    }

    /** Steady pace, slowing down over the last steps. */
    private fun travel(u: Float): Float {
        val q = u.coerceIn(0f, 1f)
        return if (q < 0.8f) q / 0.9f else { val d = q - 0.8f; (0.8f + d - d * d / 0.4f) / 0.9f }
    }

    private fun renderScene(si: Int, sample: Long) {
        val st = stagings[si]
        val span = tl.scenes[si]
        // Move everyone in small, even steps from the last drawn moment, so motion is always smooth
        if (st.last < 0 || sample < st.last) { animate(st, span, sample, 0f); st.last = sample }
        val step = (rate / 60f).toLong()
        while (st.last < sample) {
            val nx = min(sample, st.last + step)
            animate(st, span, nx, (nx - st.last) / rate)
            st.last = nx
        }
        val z = st.camZ
        val anchorY = h * 0.5f
        val halfW = w / (2f * z)
        val fx = st.camX.coerceIn(halfW, max(halfW, w - halfW))
        val fy = st.camY.coerceIn(anchorY / z, h - (h - anchorY) / z)
        c.save()
        c.translate(w / 2f, anchorY)
        c.scale(z, z)
        c.translate(-fx, -fy)
        c.save(); c.scale(2f / 3f, 2f / 3f); c.drawBitmap(background(si), 0f, 0f, bgPaint); c.restore()
        val sc = st.scale
        val court = st.place == "court"
        if (court) {
            val t = sample / rate
            val cur = st.segs.lastOrNull { it.start <= sample }
            val mood = if (laughStart in 0..sample) "laugh" else when {
                cur == null -> ""
                cur.emotion == "laugh" -> "laugh"
                cur.emotion == "shocked" || cur.action.contains("jump") -> "gasp"
                else -> ""
            }
            val at = cur?.let { s -> st.actors.indexOfFirst { it.key == keyOf(s.speaker) } } ?: -1
            crowdAt.let { courtScene.crowd(c, w, t, if (it < 0 || sample <= it) 0f else ((sample - it) / rate).coerceAtMost(0.1f), mood, if (at >= 0) xsNow[at] / w * 2f - 1f else 0f) }
            crowdAt = sample
            courtScene.chair(c, w)
            val j = st.actors.indexOfFirst { it.judge }
            if (j >= 0) { val a = st.actors[j]; a.ch.draw(c, xsNow[j], floorY - a.raise, sc * a.size, a.rig) }
            courtScene.bench(c, w, j >= 0 && st.actors[j].rig.prop.any { it == "gavel" })
        }
        fun kind(a: Actor) = if (a.seat == "sit" && st.place == "beach") "lounge" else a.seat
        for (a in st.actors) if (a.seat.isNotEmpty()) a.ch.furniture(c, a.baseX, floorY, sc, kind(a), a.seatDir, seatColor(st.place, a.seat), false)
        val order = st.actors.indices.sortedBy { if (st.actors[it].rig.stance == "lie" || st.actors[it].desk) 0 else 1 }
        for (i in order) {
            if (!shownNow[i]) continue
            val a = st.actors[i]
            if (a.judge) continue
            // a desk stands in front of its owner, but behind the visitors
            a.ch.draw(c, xsNow[i], floorY + (if (a.seat.isNotEmpty() && a.seat != "desk" && a.rig.stance == "stand") 16f * sc else 0f), sc, a.rig)
            if (a.desk) a.ch.furniture(c, a.baseX, floorY, sc, "desk", a.seatDir, 0, true)
            if (a.seat == "sit" && a.rig.stance == "sit" || a.seat == "bed" && a.rig.stance == "lie") a.ch.furniture(c, a.baseX, floorY, sc, kind(a), a.seatDir, seatColor(st.place, a.seat), true)
        }
        c.restore()
    }

    private val courtScene by lazy { CourtScene() }
    private var crowdAt = -1L
    private val xsNow = FloatArray(3)
    private val shownNow = BooleanArray(3)
    private val face = setOf("eyes_closed", "wink", "roll_eyes")
    private val walkPx = 285f        // walking speed in body units per second

    /** Works out what everyone wants to do at this moment and glides them towards it. */
    private fun animate(st: Staging, span: SceneSpan, sample: Long, dt: Float) {
        val t = sample / rate
        val laughing = laughStart in 0..sample
        val seg = st.segs.lastOrNull { it.start <= sample }
        val speakerKey = if (seg != null && sample < seg.end && !laughing) keyOf(seg.speaker) else null
        val n = st.actors.size
        val dist = FloatArray(n) { -1f }; val end = FloatArray(n); val dir = FloatArray(n) { 1f }

        for ((i, a) in st.actors.withIndex()) {
            var x = a.baseX; var vis = true
            val off = if (a.baseX < w / 2f) -0.22f * w else 1.22f * w
            val units = abs(a.baseX - off) / st.scale
            val inSeg = if (a.judge) null else st.segs.firstOrNull { keyOf(it.speaker) == a.key && "walk_in" in it.action }
            if (inSeg != null) {
                val angry = if (inSeg.emotion == "angry") 1.35f else 1f
                val len = (units / (walkPx * angry) * rate).toLong()
                val ws = max(span.start, inSeg.start - (0.9f * rate).toLong())
                if (sample < ws) vis = false
                else if (sample < ws + len) {
                    val u = (sample - ws).toFloat() / len; val q = travel(u)
                    x = off + (a.baseX - off) * q; dist[i] = units * q; end[i] = ease((u - 0.82f) / 0.18f); dir[i] = if (a.baseX > off) 1f else -1f
                }
            }
            val outSeg = if (a.judge) null else st.segs.lastOrNull { keyOf(it.speaker) == a.key && "walk_out" in it.action }
            if (outSeg != null) {
                val len = (units / walkPx * rate).toLong()
                val ws = max(outSeg.start + (0.3f * rate).toLong(), outSeg.end - len / 3)
                if (sample >= ws + len) vis = false
                else if (sample >= ws) {
                    val u = (sample - ws).toFloat() / len; val q = 1f - travel(1f - u)
                    x = a.baseX + (off - a.baseX) * q; dist[i] = units * q; end[i] = 1f - ease(u / 0.12f); dir[i] = if (off > a.baseX) 1f else -1f
                }
            }
            // someone who gets up from the couch stands a little to the outside, so people do not overlap
            val sh = if ((a.seat == "lie" || a.seat == "bed") && currentStance(st, i, sample) == "stand") -a.seatDir * 0.11f * w else 0f
            if (dt == 0f) a.shift.snap(sh) else a.shift.step(sh, dt)
            xsNow[i] = x + (if (dist[i] < 0f) a.shift.x else 0f); shownNow[i] = vis
        }

        // ---------------- camera: still, except for a slow push in on the big reactions
        val shot = st.shots.firstOrNull { sample >= it.from && sample < it.to }
        if (shot != null && shownNow[shot.who]) {
            val a = st.actors[shot.who]
            val q = ease((sample - shot.from) / rate / 1.7f)
            val lie = a.rig.stance == "lie"
            val low = when { lie -> 90f; a.rig.stance == "sit" -> 76f; else -> 0f }
            val hx = xsNow[shot.who] - (if (lie) a.seatDir * 170f * st.scale else 0f)
            val hy = floorY - a.raise + (a.ch.headCenterY + low) * st.scale * a.size
            st.camZ = 1f + (shot.zoom - 1f) * q
            st.camX = w / 2f + ((hx * 0.85f + w * 0.075f) - w / 2f) * q
            st.camY = h * 0.5f + (hy + h * 0.10f - h * 0.5f) * q
        } else { st.camZ = 1f; st.camX = w / 2f; st.camY = h * 0.5f }

        // ---------------- people
        for ((i, a) in st.actors.withIndex()) {
            val g = goal
            val mine = st.segs.lastOrNull { keyOf(it.speaker) == a.key && it.start <= sample }
            val since = if (mine != null) (sample - mine.end) / rate else 99f       // seconds after my own line
            g.time = t + (a.id % 100) * 0.1f
            g.seed = a.id + (if (mine != null) st.segs.indexOf(mine) * 31 else 0)
            g.lineTime = if (mine != null) (sample - mine.start) / rate else 0f
            g.talking = speakerKey == a.key
            g.mouth = if (g.talking) mouthAt(sample) else 0f
            g.shape = if (g.talking && mine != null) shapeAt(mine, sample) else 'a'
            g.desk = a.desk
            g.stance = if (dist[i] >= 0f) "stand" else currentStance(st, i, sample)
            g.seatDir = a.seatDir

            // feelings last through the line, then calm down
            val feel = mine?.emotion ?: "neutral"
            g.emotion = when {
                feel == "asleep" -> "asleep"
                feel == "dead" -> if (since > -0.12f) "dead" else "sad"
                laughing -> "laugh"
                since < 1.3f -> feel
                feel == "laugh" -> "happy"
                feel == "shocked" || feel == "scared" -> "worry"
                else -> feel
            }
            val out = g.emotion == "dead" || g.emotion == "asleep"
            g.active = laughing || since < 1.3f
            g.limp = g.emotion == "dead"
            if (!laughing && !g.talking && since > 1.3f && seg?.emotion == "angry" && speakerKey != null && g.emotion == "neutral") g.emotion = "worry"

            // actions: strike the pose, hold it through the line, relax afterwards
            val parts = mine?.action?.split("+") ?: emptyList()
            val act = parts.firstOrNull { it !in face && it != "jump" && it != "talk" && !it.startsWith("walk") }
            g.closed = if (out || "eyes_closed" in parts && !laughing) 1f else 0f
            g.wink = "wink" in parts && g.lineTime > 0.5f && since < 0.5f
            g.roll = "roll_eyes" in parts && since < 0.8f
            val hold = act == "write" || act == "cross_arms" || act == "hands_on_hips" || act == "phone_call"
            g.action = when {
                out && !(g.talking && !g.limp) -> "idle"
                laughing -> "laugh"
                mine != null && act != null && (since < 0.55f || (hold && since < 3.5f)) && !(act == "point" && g.lineTime > 2.6f) -> act
                g.talking -> if (g.emotion == "laugh") "laugh" else "talk"
                else -> "idle"
            }
            // a jump is one single hop at the start of the line, and never twice within 6 seconds
            g.hop = -1f
            if (mine != null && "jump" in parts && !laughing) {
                val prev = st.segs.lastOrNull { it.start < mine.start && keyOf(it.speaker) == a.key && "jump" in it.action }
                val rose = if (currentStance(st, i, mine.start - 1) != "stand") 0.55f else 0.05f      // get up first, then hop
                val q = g.lineTime - rose
                if (q in 0f..0.95f && (prev == null || (mine.start - prev.start) / rate > 6f)) g.hop = q
            }

            g.walkDist = dist[i]; g.walkEnd = end[i]; g.walkDir = dir[i]
            val target = when {
                speakerKey != null && speakerKey != a.key -> st.actors.indexOfFirst { it.key == speakerKey }.let { if (it >= 0 && shownNow[it]) xsNow[it] else w / 2f }
                n > 1 -> (0 until n).filter { it != i && shownNow[it] }.minByOrNull { abs(xsNow[it] - xsNow[i]) }?.let { xsNow[it] } ?: (w / 2f)
                else -> w / 2f
            }
            val side = if (abs(target - xsNow[i]) < 2f) (if (seed % 2 == 0) 1f else -1f) else if (target > xsNow[i]) 1f else -1f
            g.turn = when {
                dist[i] >= 0f && end[i] < 0.6f -> 0.95f * dir[i]
                laughing && !out -> 0.35f * side
                n == 1 -> 0.4f * side
                a.judge -> if (g.action == "gavel") 0.45f else 0.6f * side
                g.stance == "lie" -> 0.55f * a.seatDir
                else -> 0.85f * side
            }
            // eyes: look at the other person, with a quick glance away now and then
            val gl = (t * 0.37f + a.id * 0.13f) % 1f
            g.lookX = (if (gl > 0.90f && !g.talking) 0.1f else 0.62f) * (if (g.turn >= 0f) 1f else -1f)
            g.lookY = when { g.action == "write" -> 0.55f; g.action == "think" -> -0.6f; g.emotion == "sad" -> 0.45f; st.place == "court" && !a.judge && abs(target - w / 2f) < 2f -> -0.35f; a.judge -> 0.4f; else -> 0.12f }
            val period = 2.9f + (a.id % 17) * 0.1f
            val bl = ((t + a.id * 0.07f) % period) / 0.2f
            g.blink = if (bl < 1f) 1f - abs(bl * 2f - 1f) * abs(bl * 2f - 1f) else 0f
            if (out) g.blink = 0f
            a.rig.update(g, dt)
        }
    }

    private fun currentStance(st: Staging, i: Int, sample: Long): String {
        val a = st.actors[i]
        if (st.place == "court") return "stand"
        return st.segs.lastOrNull { keyOf(it.speaker) == a.key && it.stance != null && it.start <= sample }?.stance ?: a.firstStance
    }

    // ------------------------------------------------------------ text
    /** The last seconds: your own character laughing, with the name of your channel. */
    private val host by lazy { StickCharacter(ToonLook.from("Lontum", "male", "short black hair, orange t-shirt").copy(outfit = Outfit.TSHIRT, print = brand?.shirt ?: "")) }
    private val hostRig by lazy { host.newRig() }
    private var cardAt = -1L

    private fun drawCard(sample: Long) {
        if (cardAt < 0 || sample < cardAt) cardAt = sample
        val t = (sample - laughStart) / rate
        val g = StickGoal()
        g.time = t; g.emotion = "laugh"; g.action = "laugh"; g.turn = 0.4f; g.mouth = mouthAt(sample); g.lookX = 0.3f
        hostRig.update(g, (sample - cardAt) / rate)
        cardAt = sample
        c.drawColor(0xFF17606B.toInt())
        banner.shader = null
        // slow sunburst
        banner.color = 0xFF1D7480.toInt()
        val cx = w * 0.5f; val cy = h * 0.44f
        for (i in 0 until 12) { val a = i * 0.5236f + t * 0.12f; val q = Path(); q.moveTo(cx, cy); q.lineTo(cx + kotlin.math.cos(a) * h, cy + kotlin.math.sin(a) * h); q.lineTo(cx + kotlin.math.cos(a + 0.26f) * h, cy + kotlin.math.sin(a + 0.26f) * h); q.close(); c.drawPath(q, banner) }
        val pop = 0.94f + 0.06f * ease(t / 0.18f)
        host.draw(c, cx - w * 0.02f, h * 1.36f, h / 1280f * 2.5f * pop, hostRig)
        val name = brand?.channel ?: return
        if (name.isBlank()) return
        var size = 54f; capFill.textSize = size
        while (capFill.measureText("Follow $name") > w * 0.88f && size > 26f) { size -= 2f; capFill.textSize = size }
        capStroke.textSize = size; capStroke.strokeWidth = size * 0.22f
        c.drawText("Follow $name", w / 2f, h * 0.115f, capStroke); c.drawText("Follow $name", w / 2f, h * 0.115f, capFill)
        capFill.textSize = size * 0.62f; capStroke.textSize = size * 0.62f; capStroke.strokeWidth = size * 0.15f
        c.drawText("for more laughs 😂", w / 2f, h * 0.115f + size * 0.95f, capStroke); c.drawText("for more laughs 😂", w / 2f, h * 0.115f + size * 0.95f, capFill)
    }

    private fun drawTitle(sample: Long) {
        if (title.isBlank() || titleMode == 2) return
        val away = if (titleMode == 0) ease((sample / rate - 3.6f) / 0.5f) else 0f        // slides up and out
        if (away >= 1f) return
        var size = 40f
        bannerText.textSize = size
        var tw = bannerText.measureText(title)
        while (tw > w * 0.84f && size > 24f) { size -= 2f; bannerText.textSize = size; tw = bannerText.measureText(title) }
        val bw = tw + 44f
        val top = h * 0.035f - away * h * 0.13f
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
        val centerY = h * 0.80f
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
