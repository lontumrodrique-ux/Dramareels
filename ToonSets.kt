package com.lontum.dramareels

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** Cartoon locations drawn on the phone. Each has a day and a night version. */
object ToonSets {

    val places = listOf(
        "living_room", "bedroom", "office", "street", "market", "classroom",
        "restaurant", "hospital", "village", "church", "beach", "court", "court_outside"
    )

    /** Maps whatever the AI wrote to one of our places. */
    fun normalise(raw: String, visual: String = ""): String {
        val t = (raw + " " + visual).lowercase()
        fun has(vararg w: String) = w.any { t.contains(it) }
        if (Regex("\\b(court|courtroom|courthouse|court_outside|tribunal)\\b").containsMatchIn(t))
            return if (Regex("outside|_outside|front|steps|courthouse|street|compound").containsMatchIn(t)) "court_outside" else "court"
        if (raw.lowercase().trim() in places) return raw.lowercase().trim()
        return when {
            has("beach", "sea", "ocean", "pool", "island", "holiday", "vacation", "seaside", "limbe", "kribi") -> "beach"
            has("bedroom", "bed ") -> "bedroom"
            has("hospital", "clinic", "ward", "doctor") -> "hospital"
            has("office", "boardroom", "company", "bank", "desk") -> "office"
            has("class", "school", "campus", "lecture") -> "classroom"
            has("restaurant", "cafe", "café", "bar ", "hotel", "dinner", "eatery") -> "restaurant"
            has("church", "wedding", "altar") -> "church"
            has("market", "shop", "stall", "store") -> "market"
            has("village", "compound", "farm", "bush", "hut", "palace", "park", "garden", "forest", "river") -> "village"
            has("street", "road", "car", "taxi", "outside", "junction", "city", "gate") -> "street"
            else -> "living_room"
        }
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val ink = 0xFF5A4636.toInt()

    @Synchronized
    fun render(place: String, night: Boolean, w: Int, h: Int, seed: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val W = w.toFloat(); val H = h.toFloat()
        // all sets are designed on a 720 x 1280 canvas
        c.scale(W / 720f, H / 1280f)
        when (place) {
            "bedroom" -> bedroom(c, night)
            "office" -> office(c, night)
            "street" -> street(c, night, seed)
            "market" -> market(c, night, seed)
            "classroom" -> classroom(c, night)
            "restaurant" -> restaurant(c, night)
            "hospital" -> hospital(c, night)
            "village" -> village(c, night, seed)
            "church" -> church(c, night)
            "beach" -> beach(c, night)
            "court" -> court(c, night)
            "court_outside" -> courtOutside(c, night)
            else -> livingRoom(c, night)
        }
        // soft light + vignette
        p.shader = RadialGradient(360f, 560f, 900f, intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(0, 0, 0, 0), Color.argb(if (night) 150 else 90, 10, 5, 20)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 720f, 1280f, p)
        p.shader = null
        // soft, out-of-focus look so the characters stand out (like popular cartoon reels)
        val soft = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b, w / 3, h / 3, true), w, h, true)
        return soft
    }

    // ---------------------------------------------------------------- helpers
    /** Day colours are softened (pastel); night colours are darker and bluer. */
    private fun dark(col: Int, night: Boolean, k: Float = 0.55f): Int = if (!night) Color.rgb(
        Color.red(col) + ((255 - Color.red(col)) * 0.16f).toInt(), Color.green(col) + ((255 - Color.green(col)) * 0.16f).toInt(),
        Color.blue(col) + ((255 - Color.blue(col)) * 0.16f).toInt()
    ) else Color.rgb(
        (Color.red(col) * k * 0.85f).toInt(), (Color.green(col) * k * 0.9f).toInt(), (Color.blue(col) * k * 1.15f).toInt().coerceAtMost(255)
    )

    private fun grad(c: Canvas, l: Float, t: Float, r: Float, b: Float, top: Int, bottom: Int) {
        p.shader = LinearGradient(0f, t, 0f, b, top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(l, t, r, b, p)
        p.shader = null
    }

    private fun box(c: Canvas, l: Float, t: Float, r: Float, b: Float, col: Int, night: Boolean, rad: Float = 8f, outline: Boolean = true) {
        val cc = dark(col, night)
        p.shader = LinearGradient(0f, t, 0f, b, ToonCharacter.shade(cc, 1.12f), ToonCharacter.shade(cc, 0.82f), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(l, t, r, b), rad, rad, p)
        p.shader = null
        if (outline) { s.color = ink; s.strokeWidth = 2.5f; c.drawRoundRect(RectF(l, t, r, b), rad, rad, s) }
    }

    private fun wall(c: Canvas, night: Boolean, col: Int, floorY: Float = 820f, floor: Int = 0xFFB07A4A.toInt(), planks: Boolean = true) {
        grad(c, 0f, 0f, 720f, floorY, ToonCharacter.shade(dark(col, night), 1.08f), ToonCharacter.shade(dark(col, night), 0.88f))
        // skirting
        box(c, -10f, floorY - 26f, 730f, floorY + 4f, ToonCharacter.shade(col, 0.7f), night, 0f)
        grad(c, 0f, floorY, 720f, 1280f, ToonCharacter.shade(dark(floor, night), 1.05f), ToonCharacter.shade(dark(floor, night), 0.7f))
        if (planks) {
            s.color = Color.argb(60, 0, 0, 0); s.strokeWidth = 3f
            for (i in -8..8) c.drawLine(360f + i * 40f, floorY, 360f + i * 170f, 1280f, s)
            var y = floorY + 40f; var gap = 40f
            while (y < 1280f) { c.drawLine(0f, y, 720f, y, s); gap *= 1.35f; y += gap }
        }
    }

    private fun window(c: Canvas, l: Float, t: Float, r: Float, b: Float, night: Boolean, curtains: Int?, city: Boolean = false) {
        box(c, l - 14f, t - 14f, r + 14f, b + 14f, 0xFFF2EEE6.toInt(), night, 6f)
        if (night) {
            grad(c, l, t, r, b, 0xFF0B1636.toInt(), 0xFF243B6E.toInt())
            p.color = 0xFFF5F0C8.toInt(); c.drawCircle(r - 50f, t + 50f, 26f, p)
            p.color = 0xFF0B1636.toInt(); c.drawCircle(r - 40f, t + 44f, 22f, p)
            p.color = Color.WHITE
            for (i in 0 until 9) c.drawCircle(l + 20f + (i * 53f) % (r - l - 40f), t + 20f + (i * 37f) % ((b - t) * 0.5f), 2.2f, p)
        } else {
            grad(c, l, t, r, b, 0xFF7EC8F2.toInt(), 0xFFD6EEF8.toInt())
            p.color = Color.argb(220, 255, 255, 255)
            c.drawOval(l + 20f, t + 40f, l + 120f, t + 80f, p); c.drawOval(l + 70f, t + 26f, l + 160f, t + 76f, p)
        }
        if (city) {
            val cols = intArrayOf(0xFF5B6E8C.toInt(), 0xFF46587A.toInt(), 0xFF6D7F9C.toInt())
            var x = l
            var i = 0
            while (x < r) {
                val bw = 40f + (i * 23 % 30); val bh = (b - t) * (0.3f + (i * 37 % 40) / 100f)
                p.color = dark(cols[i % 3], night, 0.6f); c.drawRect(x, b - bh, x + bw, b, p)
                p.color = if (night) 0xFFFFD970.toInt() else Color.argb(90, 255, 255, 255)
                var wy = b - bh + 10f
                while (wy < b - 10f) { var wx = x + 6f; while (wx < x + bw - 8f) { if ((wx + wy).toInt() % 3 != 0) c.drawRect(wx, wy, wx + 6f, wy + 8f, p); wx += 12f }; wy += 16f }
                x += bw + 4f; i++
            }
        }
        // frame bars
        p.color = dark(0xFFF2EEE6.toInt(), night); c.drawRect((l + r) / 2f - 5f, t, (l + r) / 2f + 5f, b, p); c.drawRect(l, (t + b) / 2f - 5f, r, (t + b) / 2f + 5f, p)
        s.color = ink; s.strokeWidth = 2.5f; c.drawRect(l, t, r, b, s)
        if (curtains != null) {
            for (side in 0..1) {
                val cx = if (side == 0) l - 30f else r + 30f
                val pth = Path()
                pth.moveTo(cx - 40f, t - 40f); pth.lineTo(cx + 40f, t - 40f)
                pth.quadTo(cx + (if (side == 0) 60f else -20f), (t + b) / 2f, cx + 30f, b + 40f)
                pth.lineTo(cx - 30f, b + 40f)
                pth.quadTo(cx - (if (side == 0) 20f else 60f), (t + b) / 2f, cx - 40f, t - 40f); pth.close()
                p.shader = LinearGradient(cx - 40f, 0f, cx + 40f, 0f, intArrayOf(dark(curtains, night), ToonCharacter.shade(dark(curtains, night), 1.2f), dark(curtains, night)), null, Shader.TileMode.MIRROR)
                c.drawPath(pth, p); p.shader = null
                s.color = ink; s.strokeWidth = 3.5f; c.drawPath(pth, s)
            }
            box(c, l - 90f, t - 52f, r + 90f, t - 36f, 0xFF6B4A2E.toInt(), night, 6f)
        }
    }

    private fun plant(c: Canvas, x: Float, y: Float, night: Boolean, size: Float = 1f) {
        box(c, x - 34f * size, y - 70f * size, x + 34f * size, y, 0xFFB5542B.toInt(), night, 10f)
        val g = dark(0xFF2E933C.toInt(), night)
        for (i in 0 until 7) {
            val a = -2.6f + i * 0.35f
            val lp = Path()
            val ex = x + cos(a) * 120f * size; val ey = y - 70f * size + sin(a) * 140f * size
            lp.moveTo(x, y - 70f * size)
            lp.quadTo((x + ex) / 2f - 30f * size, (y - 70f * size + ey) / 2f, ex, ey)
            lp.quadTo((x + ex) / 2f + 30f * size, (y - 70f * size + ey) / 2f, x, y - 70f * size)
            p.color = if (i % 2 == 0) g else ToonCharacter.shade(g, 1.2f); c.drawPath(lp, p)
            s.color = ink; s.strokeWidth = 3f; c.drawPath(lp, s)
        }
    }

    private fun lampGlow(c: Canvas, x: Float, y: Float, r: Float, col: Int = 0xFFFFD58A.toInt()) {
        p.shader = RadialGradient(x, y, r, Color.argb(150, Color.red(col), Color.green(col), Color.blue(col)), Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p); p.shader = null
    }

    private fun frame(c: Canvas, l: Float, t: Float, r: Float, b: Float, night: Boolean, seed: Int) {
        box(c, l, t, r, b, 0xFF8A5A2B.toInt(), night, 4f)
        grad(c, l + 12f, t + 12f, r - 12f, b - 12f, dark(0xFFF2B35A.toInt(), night), dark(0xFFE0663A.toInt(), night))
        p.color = dark(0xFF2E5E3A.toInt(), night)
        val hp = Path(); hp.moveTo(l + 12f, b - 12f); hp.lineTo((l + r) / 2f, t + (b - t) * 0.45f); hp.lineTo(r - 12f, b - 12f); hp.close(); c.drawPath(hp, p)
        p.color = dark(0xFFFFF0B0.toInt(), night); c.drawCircle(l + (r - l) * 0.72f, t + (b - t) * 0.35f, (r - l) * 0.1f, p)
    }

    // ---------------------------------------------------------------- sets
    private fun livingRoom(c: Canvas, night: Boolean) {
        wall(c, night, 0xFFE9C98F.toInt())
        // wallpaper stripes
        p.color = Color.argb(28, 120, 60, 20)
        var x = 0f; while (x < 720f) { c.drawRect(x, 0f, x + 26f, 795f, p); x += 70f }
        window(c, 410f, 210f, 640f, 520f, night, 0xFFB0303E.toInt())
        frame(c, 80f, 250f, 280f, 410f, night, 1)
        // rug
        p.color = dark(0xFF8E2C3A.toInt(), night); c.drawOval(40f, 930f, 680f, 1130f, p)
        p.color = dark(0xFFD9A441.toInt(), night); s.color = dark(0xFFD9A441.toInt(), night); s.strokeWidth = 8f; c.drawOval(80f, 955f, 640f, 1105f, s)
        // sofa
        box(c, 40f, 600f, 560f, 700f, 0xFF3D6E8C.toInt(), night, 30f)
        box(c, 20f, 660f, 100f, 820f, 0xFF335E78.toInt(), night, 24f)
        box(c, 500f, 660f, 580f, 820f, 0xFF335E78.toInt(), night, 24f)
        box(c, 80f, 690f, 520f, 790f, 0xFF4A80A0.toInt(), night, 18f)
        box(c, 110f, 620f, 200f, 690f, 0xFFF2C230.toInt(), night, 16f)
        box(c, 410f, 620f, 490f, 690f, 0xFFE36397.toInt(), night, 16f)
        plant(c, 650f, 800f, night)
        // lamp
        box(c, 610f, 470f, 690f, 540f, 0xFFF6E3B4.toInt(), night, 10f)
        box(c, 645f, 540f, 655f, 790f, 0xFF4A3A30.toInt(), night, 2f)
        if (night) { lampGlow(c, 650f, 520f, 260f); lampGlow(c, 360f, 700f, 520f, 0xFFFFB760.toInt()) }
    }

    private fun bedroom(c: Canvas, night: Boolean) {
        wall(c, night, 0xFFB7C7E6.toInt(), floor = 0xFF9C6B45.toInt())
        window(c, 90f, 200f, 300f, 480f, night, 0xFFF2F2F2.toInt())
        frame(c, 420f, 230f, 600f, 380f, night, 2)
        // bed
        box(c, 300f, 520f, 700f, 640f, 0xFF6B4A2E.toInt(), night, 14f)
        box(c, 300f, 640f, 720f, 800f, 0xFFF4EFE6.toInt(), night, 14f)
        box(c, 330f, 600f, 470f, 660f, 0xFFFFFFFF.toInt(), night, 20f)
        box(c, 470f, 680f, 730f, 810f, 0xFFD7263D.toInt(), night, 12f)
        // wardrobe
        box(c, 20f, 520f, 200f, 800f, 0xFF8A5A3A.toInt(), night, 6f)
        s.color = ink; s.strokeWidth = 2.5f; c.drawLine(110f, 530f, 110f, 790f, s)
        p.color = dark(0xFFD4A22B.toInt(), night); c.drawCircle(98f, 660f, 6f, p); c.drawCircle(122f, 660f, 6f, p)
        if (night) lampGlow(c, 600f, 560f, 340f)
    }

    private fun office(c: Canvas, night: Boolean) {
        wall(c, night, 0xFFF1E3C4.toInt(), floor = 0xFFC9A27A.toInt())
        // bookshelf
        box(c, 0f, 200f, 170f, 600f, 0xFF8A5A3A.toInt(), night, 4f)
        val cols = intArrayOf(0xFFD7263D.toInt(), 0xFF1B4F9C.toInt(), 0xFF2E933C.toInt(), 0xFFF2A541.toInt(), 0xFF6A3FA0.toInt())
        for (row in 0..2) {
            box(c, 10f, 300f + row * 100f, 160f, 310f + row * 100f, 0xFF6B4A2E.toInt(), night, 2f, false)
            for (i in 0 until 6) box(c, 18f + i * 23f, 230f + row * 100f + (i % 3) * 6f, 38f + i * 23f, 300f + row * 100f, cols[(i + row) % 5], night, 2f)
        }
        // wall clock
        p.color = dark(0xFFFFFFFF.toInt(), night); c.drawCircle(360f, 170f, 52f, p)
        s.color = ink; s.strokeWidth = 7f; c.drawCircle(360f, 170f, 52f, s)
        s.strokeWidth = 5f; c.drawLine(360f, 170f, 360f, 136f, s); c.drawLine(360f, 170f, 386f, 182f, s)
        s.strokeWidth = 3f
        for (i in 0 until 12) { val a = i * 0.5236f; c.drawLine(360f + cos(a) * 42f, 170f + sin(a) * 42f, 360f + cos(a) * 48f, 170f + sin(a) * 48f, s) }
        // window with curtains
        window(c, 500f, 220f, 680f, 500f, night, 0xFFE8C77A.toInt())
        // framed certificates
        box(c, 220f, 300f, 320f, 380f, 0xFF8A6A48.toInt(), night, 3f); box(c, 230f, 310f, 310f, 370f, 0xFFF8F4EA.toInt(), night, 2f, false)
        box(c, 340f, 300f, 440f, 380f, 0xFF8A6A48.toInt(), night, 3f); box(c, 350f, 310f, 430f, 370f, 0xFFF8F4EA.toInt(), night, 2f, false)
        // rug
        p.color = dark(0xFFE9D6B4.toInt(), night); c.drawOval(20f, 900f, 700f, 1110f, p)
        s.color = dark(0xFFC9A27A.toInt(), night); s.strokeWidth = 6f; c.drawOval(50f, 920f, 670f, 1090f, s)
        plant(c, 470f, 790f, night, 0.75f)
        if (night) lampGlow(c, 360f, 600f, 520f)
    }

    private fun court(c: Canvas, night: Boolean) {
        wall(c, night, 0xFFF0E2C6.toInt(), floor = 0xFFB98A5C.toInt())
        // wood panels
        box(c, -10f, 330f, 730f, 820f, 0xFFA9713F.toInt(), night, 0f)
        for (i in 0 until 6) box(c, 12f + i * 118f, 356f, 112f + i * 118f, 790f, 0xFF98622F.toInt(), night, 5f)
        box(c, -10f, 318f, 730f, 342f, 0xFFC08A52.toInt(), night, 0f)
        for (x in listOf(228f, 456f)) { box(c, x, 120f, x + 36f, 330f, 0xFFF8F0DE.toInt(), night, 4f); box(c, x - 8f, 112f, x + 44f, 134f, 0xFFE8D8B4.toInt(), night, 4f) }
        // scales of justice in a gold ring above the judge
        p.color = dark(0xFFFFF7E4.toInt(), night); c.drawCircle(360f, 226f, 72f, p)
        s.color = dark(0xFFC9962E.toInt(), night); s.strokeWidth = 9f; c.drawCircle(360f, 226f, 72f, s)
        s.strokeWidth = 6f; c.drawLine(360f, 182f, 360f, 266f, s); c.drawLine(318f, 198f, 402f, 198f, s); c.drawLine(336f, 268f, 384f, 268f, s)
        for (x in listOf(318f, 402f)) { s.strokeWidth = 3f; c.drawLine(x, 198f, x - 15f, 232f, s); c.drawLine(x, 198f, x + 15f, 232f, s); s.strokeWidth = 6f; c.drawArc(RectF(x - 17f, 218f, x + 17f, 246f), 0f, 180f, false, s) }
        // flag of Cameroon
        box(c, 40f, 150f, 50f, 322f, 0xFFC9A24A.toInt(), night, 3f)
        val fl = intArrayOf(0xFF007A5E.toInt(), 0xFFCE1126.toInt(), 0xFFFCD116.toInt())
        for (k in 0..2) { p.color = dark(fl[k], night); c.drawRect(50f + k * 46f, 158f, 96f + k * 46f, 252f, p) }
        val st = Path(); for (k in 0 until 10) { val a = -1.5708f + k * 0.62832f; val r = if (k % 2 == 0) 19f else 8f; val x = 119f + cos(a) * r; val y = 205f + sin(a) * r; if (k == 0) st.moveTo(x, y) else st.lineTo(x, y) }; st.close()
        p.color = dark(0xFFFCD116.toInt(), night); c.drawPath(st, p)
        s.color = ink; s.strokeWidth = 2.5f; c.drawRect(50f, 158f, 188f, 252f, s)
        window(c, 556f, 150f, 676f, 290f, night, null)
        // red carpet
        p.color = dark(0xFFB23A48.toInt(), night); val q = Path(); q.moveTo(250f, 822f); q.lineTo(470f, 822f); q.lineTo(640f, 1280f); q.lineTo(80f, 1280f); q.close(); c.drawPath(q, p)
        if (night) lampGlow(c, 360f, 500f, 560f)
    }

    private fun courtOutside(c: Canvas, night: Boolean) {
        sky(c, night, 800f)
        // trees on both sides
        for (x in listOf(20f, 700f)) {
            box(c, x - 13f, 560f, x + 13f, 830f, 0xFF7A5232.toInt(), night, 4f)
            p.color = dark(0xFF3F9150.toInt(), night); c.drawCircle(x, 500f, 92f, p); c.drawCircle(x - 50f, 560f, 66f, p); c.drawCircle(x + 50f, 560f, 66f, p)
        }
        // courthouse
        box(c, 110f, 430f, 610f, 800f, 0xFFF1E4C8.toInt(), night, 0f)
        val roof = Path(); roof.moveTo(80f, 390f); roof.lineTo(360f, 240f); roof.lineTo(640f, 390f); roof.close()
        p.color = dark(0xFFEAD7AE.toInt(), night); c.drawPath(roof, p); s.color = ink; s.strokeWidth = 4f; c.drawPath(roof, s)
        s.color = dark(0xFFB98A2E.toInt(), night); s.strokeWidth = 5f; c.drawLine(360f, 292f, 360f, 366f, s); c.drawLine(324f, 306f, 396f, 306f, s)
        for (x in listOf(324f, 396f)) c.drawArc(RectF(x - 15f, 318f, x + 15f, 346f), 0f, 180f, false, s)
        box(c, 84f, 388f, 636f, 440f, 0xFFFAF2DE.toInt(), night, 3f)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 38f; textAlign = Paint.Align.CENTER; color = dark(0xFF5A3A1E.toInt(), night); typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD) }
        c.drawText("COURT OF JUSTICE", 360f, 428f, tp)
        box(c, 304f, 560f, 416f, 800f, 0xFF7E4A28.toInt(), night, 4f); s.color = ink; s.strokeWidth = 3f; c.drawLine(360f, 560f, 360f, 800f, s)
        for (x in listOf(205f, 470f)) box(c, x, 540f, x + 46f, 640f, if (night) 0xFFFFE08A.toInt() else 0xFF9CC9E8.toInt(), false, 3f)
        for (x in listOf(130f, 256f, 426f, 552f)) { box(c, x, 440f, x + 38f, 800f, 0xFFFFFAEC.toInt(), night, 4f); box(c, x - 8f, 440f, x + 46f, 460f, 0xFFE6D6B2.toInt(), night, 3f); box(c, x - 8f, 782f, x + 46f, 802f, 0xFFE6D6B2.toInt(), night, 3f) }
        // steps and paved yard
        grad(c, 0f, 800f, 720f, 1280f, dark(0xFFD9CDB4.toInt(), night), dark(0xFFB3A588.toInt(), night))
        for (k in 0..3) box(c, 96f - k * 22f, 800f + k * 24f, 624f + k * 22f, 826f + k * 24f, 0xFFF0E7D2.toInt(), night, 2f)
        s.color = Color.argb(45, 0, 0, 0); s.strokeWidth = 3f
        for (y in listOf(960f, 1050f, 1165f)) c.drawLine(0f, y, 720f, y, s)
        for (i in -4..4) c.drawLine(360f + i * 90f, 900f, 360f + i * 190f, 1280f, s)
    }

    private fun sky(c: Canvas, night: Boolean, bottom: Float) {
        if (night) {
            grad(c, 0f, 0f, 720f, bottom, 0xFF070C24.toInt(), 0xFF2B2A5E.toInt())
            p.color = Color.WHITE
            for (i in 0 until 40) c.drawCircle((i * 97f) % 720f, (i * 53f) % (bottom * 0.7f), if (i % 5 == 0) 2.6f else 1.5f, p)
            p.color = 0xFFF8F1C4.toInt(); c.drawCircle(560f, 160f, 50f, p)
            lampGlow(c, 560f, 160f, 160f, 0xFFF8F1C4.toInt())
        } else {
            grad(c, 0f, 0f, 720f, bottom, 0xFF4FB0EC.toInt(), 0xFFCDEBF7.toInt())
            p.color = 0xFFFFF2B0.toInt(); c.drawCircle(600f, 140f, 56f, p)
            lampGlow(c, 600f, 140f, 200f, 0xFFFFF2B0.toInt())
            p.color = Color.argb(230, 255, 255, 255)
            for (k in 0..1) { val cx = 140f + k * 250f; val cy = 180f + k * 70f
                c.drawOval(cx - 70f, cy - 24f, cx + 70f, cy + 24f, p); c.drawOval(cx - 30f, cy - 50f, cx + 40f, cy + 10f, p) }
        }
    }

    private fun street(c: Canvas, night: Boolean, seed: Int) {
        sky(c, night, 760f)
        val cols = intArrayOf(0xFFE8B04A.toInt(), 0xFF5A9BD4.toInt(), 0xFFE07A5F.toInt(), 0xFF81B29A.toInt(), 0xFFF2CC8F.toInt())
        var x = -20f
        var i = seed
        while (x < 720f) {
            val bw = 160f + (i * 37 % 60)
            val bt = 300f + (i * 53 % 160)
            box(c, x, bt, x + bw, 780f, cols[Math.floorMod(i, cols.size)], night, 2f)
            // windows
            var wy = bt + 30f
            while (wy < 620f) {
                var wx = x + 20f
                while (wx < x + bw - 40f) {
                    box(c, wx, wy, wx + 34f, wy + 46f, if (night && (wx + wy).toInt() % 3 == 0) 0xFFFFE08A.toInt() else 0xFF9CC9E8.toInt(), night && (wx + wy).toInt() % 3 != 0, 3f)
                    wx += 56f
                }
                wy += 76f
            }
            // shop front + sign
            box(c, x + 14f, 650f, x + bw - 14f, 690f, cols[Math.floorMod(i + 2, cols.size)], night, 4f)
            box(c, x + 30f, 700f, x + bw - 30f, 780f, 0xFF3A3A44.toInt(), night, 3f)
            x += bw + 6f; i++
        }
        // pavement + road
        grad(c, 0f, 780f, 720f, 860f, dark(0xFFBDB6AA.toInt(), night), dark(0xFF9E978C.toInt(), night))
        grad(c, 0f, 860f, 720f, 1280f, dark(0xFF55565C.toInt(), night), dark(0xFF35363B.toInt(), night))
        p.color = dark(0xFFF2F2F2.toInt(), night)
        for (k in 0 until 5) { val y = 980f + k * 80f; c.drawRect(40f + k * 150f, y, 140f + k * 150f, y + 10f, p) }
        // street light
        box(c, 640f, 420f, 652f, 860f, 0xFF2E3138.toInt(), night, 2f)
        box(c, 590f, 410f, 660f, 432f, 0xFF2E3138.toInt(), night, 6f)
        if (night) { lampGlow(c, 600f, 440f, 300f, 0xFFFFD27A.toInt()) }
    }

    private fun market(c: Canvas, night: Boolean, seed: Int) {
        sky(c, night, 700f)
        // back stalls row
        grad(c, 0f, 560f, 720f, 720f, dark(0xFFB89A74.toInt(), night), dark(0xFF9E7F5A.toInt(), night))
        val aw = intArrayOf(0xFFD7263D.toInt(), 0xFF1B4F9C.toInt(), 0xFF2E933C.toInt(), 0xFFF2A541.toInt(), 0xFF6A3FA0.toInt())
        for (k in 0 until 4) {
            val l = -40f + k * 200f
            box(c, l + 10f, 480f, l + 190f, 720f, 0xFF8A6A48.toInt(), night, 4f)
            // striped awning
            for (sI in 0 until 6) {
                val sx = l + sI * 33f
                val ap = Path(); ap.moveTo(sx, 430f); ap.lineTo(sx + 33f, 430f); ap.lineTo(sx + 36f, 490f); ap.quadTo(sx + 18f, 510f, sx - 2f, 490f); ap.close()
                p.color = dark(if (sI % 2 == 0) aw[Math.floorMod(k + seed, 5)] else 0xFFF6F1E6.toInt(), night); c.drawPath(ap, p)
                s.color = ink; s.strokeWidth = 3f; c.drawPath(ap, s)
            }
            // goods: fruit piles
            val fc = intArrayOf(0xFFF28C28.toInt(), 0xFFE84A3C.toInt(), 0xFF7DBA3A.toInt(), 0xFFF5D547.toInt())
            for (f in 0 until 9) {
                p.color = dark(fc[(k + f / 3) % 4], night)
                val fx = l + 40f + (f % 3) * 46f + (f / 3) * 10f; val fy = 660f - (f / 3) * 26f
                c.drawCircle(fx, fy, 19f, p); s.color = ink; s.strokeWidth = 2.5f; c.drawCircle(fx, fy, 19f, s)
            }
            box(c, l + 10f, 680f, l + 190f, 720f, 0xFF6B4A2E.toInt(), night, 3f)
        }
        // dusty ground
        grad(c, 0f, 720f, 720f, 1280f, dark(0xFFD2A877.toInt(), night), dark(0xFFB88A57.toInt(), night))
        p.color = Color.argb(40, 90, 60, 30)
        for (k in 0 until 30) c.drawOval((k * 131f) % 720f, 760f + (k * 71f) % 500f, (k * 131f) % 720f + 40f, 768f + (k * 71f) % 500f, p)
        if (night) for (k in 0 until 4) lampGlow(c, 60f + k * 200f, 470f, 180f)
    }

    private fun classroom(c: Canvas, night: Boolean) {
        wall(c, night, 0xFFF0DFA8.toInt(), floor = 0xFFB88A57.toInt())
        // chalkboard
        box(c, 60f, 220f, 560f, 520f, 0xFF6B4A2E.toInt(), night, 6f)
        grad(c, 76f, 236f, 544f, 504f, dark(0xFF2F5D45.toInt(), night), dark(0xFF244A37.toInt(), night))
        s.color = Color.argb(200, 240, 240, 230); s.strokeWidth = 4f
        // chalk: a benzene-like hexagon and some lines
        val hp = Path()
        for (i in 0..6) { val a = i * 1.0472f + 0.5236f; val px = 170f + cos(a) * 44f; val py = 330f + sin(a) * 44f; if (i == 0) hp.moveTo(px, py) else hp.lineTo(px, py) }
        c.drawPath(hp, s); c.drawCircle(170f, 330f, 24f, s)
        c.drawLine(260f, 300f, 480f, 300f, s); c.drawLine(260f, 340f, 440f, 340f, s); c.drawLine(260f, 380f, 500f, 380f, s)
        c.drawLine(120f, 450f, 300f, 450f, s); c.drawLine(330f, 440f, 360f, 460f, s); c.drawLine(330f, 460f, 360f, 440f, s)
        window(c, 590f, 230f, 700f, 500f, night, null)
        // desks
        for (k in 0 until 3) {
            val l = 30f + k * 240f
            box(c, l, 820f, l + 200f, 860f, 0xFF8A5A3A.toInt(), night, 4f)
            box(c, l + 14f, 860f, l + 30f, 980f, 0xFF6B4A2E.toInt(), night, 2f)
            box(c, l + 170f, 860f, l + 186f, 980f, 0xFF6B4A2E.toInt(), night, 2f)
            box(c, l + 30f, 800f, l + 90f, 822f, 0xFFF4F1EA.toInt(), night, 3f)
        }
        if (night) lampGlow(c, 360f, 120f, 500f, 0xFFFFF4D0.toInt())
    }

    private fun restaurant(c: Canvas, night: Boolean) {
        wall(c, night, 0xFF9E3B3B.toInt(), floor = 0xFF5A3A2A.toInt())
        // tiles on lower wall
        grad(c, 0f, 560f, 720f, 795f, dark(0xFF6E2A2A.toInt(), night), dark(0xFF5A2020.toInt(), night))
        window(c, 210f, 170f, 510f, 470f, night, 0xFFD9A441.toInt(), city = true)
        // hanging lamps
        for (k in 0 until 3) {
            val x = 120f + k * 240f
            s.color = ink; s.strokeWidth = 3f; c.drawLine(x, 0f, x, 110f, s)
            val lp = Path(); lp.moveTo(x - 46f, 160f); lp.quadTo(x, 70f, x + 46f, 160f); lp.close()
            p.color = dark(0xFFE8B04A.toInt(), night, 0.8f); c.drawPath(lp, p); s.strokeWidth = 4f; c.drawPath(lp, s)
            lampGlow(c, x, 170f, if (night) 260f else 140f)
        }
        // tables with cloths
        for (k in 0 until 2) {
            val l = 40f + k * 420f
            val tp = Path(); tp.moveTo(l, 730f); tp.lineTo(l + 220f, 730f); tp.lineTo(l + 240f, 860f); tp.lineTo(l - 20f, 860f); tp.close()
            p.color = dark(0xFFF6F1E6.toInt(), night); c.drawPath(tp, p); s.color = ink; s.strokeWidth = 2.5f; c.drawPath(tp, s)
            box(c, l + 30f, 690f, l + 60f, 730f, 0xFFE8B04A.toInt(), night, 4f)
            p.color = dark(0xFFD7263D.toInt(), night); c.drawCircle(l + 150f, 710f, 18f, p)
            box(c, l + 100f, 700f, l + 200f, 726f, 0xFFFFFFFF.toInt(), night, 12f)
        }
    }

    private fun hospital(c: Canvas, night: Boolean) {
        wall(c, night, 0xFFDDEFF0.toInt(), floor = 0xFFC9D3D6.toInt(), planks = false)
        p.color = Color.argb(50, 0, 0, 0)
        for (i in 0 until 9) c.drawRect(0f, 840f + i * 50f, 720f, 843f + i * 50f, p)
        for (i in 0 until 9) c.drawRect(i * 90f, 820f, i * 90f + 3f, 1280f, p)
        window(c, 420f, 190f, 640f, 450f, night, null)
        // green stripe
        box(c, -10f, 560f, 730f, 590f, 0xFF7CC4A8.toInt(), night, 0f, false)
        // bed
        box(c, 30f, 640f, 70f, 820f, 0xFFB8BCC4.toInt(), night, 6f)
        box(c, 30f, 700f, 400f, 760f, 0xFFF4F7FA.toInt(), night, 10f)
        box(c, 60f, 670f, 160f, 712f, 0xFFFFFFFF.toInt(), night, 18f)
        box(c, 170f, 690f, 400f, 740f, 0xFF7FB3D5.toInt(), night, 8f)
        box(c, 60f, 760f, 380f, 780f, 0xFF8A8F99.toInt(), night, 4f)
        // drip stand
        box(c, 460f, 470f, 468f, 820f, 0xFF8A8F99.toInt(), night, 2f)
        box(c, 440f, 470f, 488f, 540f, 0xFFE8F4FA.toInt(), night, 10f)
        // red cross sign
        box(c, 100f, 230f, 260f, 390f, 0xFFFFFFFF.toInt(), night, 10f)
        p.color = dark(0xFFD7263D.toInt(), night); c.drawRect(162f, 252f, 198f, 368f, p); c.drawRect(122f, 292f, 238f, 328f, p)
    }

    private fun village(c: Canvas, night: Boolean, seed: Int) {
        sky(c, night, 760f)
        // hills
        p.color = dark(0xFF5E9E4A.toInt(), night)
        val hp = Path(); hp.moveTo(0f, 620f); hp.quadTo(180f, 470f, 380f, 600f); hp.quadTo(560f, 480f, 720f, 580f); hp.lineTo(720f, 780f); hp.lineTo(0f, 780f); hp.close(); c.drawPath(hp, p)
        p.color = dark(0xFF4A8A3A.toInt(), night)
        val hp2 = Path(); hp2.moveTo(0f, 700f); hp2.quadTo(300f, 600f, 720f, 690f); hp2.lineTo(720f, 800f); hp2.lineTo(0f, 800f); hp2.close(); c.drawPath(hp2, p)
        // huts
        for (k in 0 until 2) {
            val cx = if (k == 0) 150f else 560f; val base = 790f; val sc = if (k == 0) 1f else 0.8f
            box(c, cx - 110f * sc, base - 160f * sc, cx + 110f * sc, base, 0xFFC28A52.toInt(), night, 6f)
            box(c, cx - 30f * sc, base - 100f * sc, cx + 30f * sc, base, 0xFF4A3426.toInt(), night, 4f)
            val roof = Path(); roof.moveTo(cx - 150f * sc, base - 150f * sc); roof.lineTo(cx, base - 320f * sc); roof.lineTo(cx + 150f * sc, base - 150f * sc); roof.close()
            p.shader = LinearGradient(0f, base - 320f * sc, 0f, base - 150f * sc, dark(0xFFE0B860.toInt(), night), dark(0xFFB08838.toInt(), night), Shader.TileMode.CLAMP)
            c.drawPath(roof, p); p.shader = null
            s.color = ink; s.strokeWidth = 2.5f; c.drawPath(roof, s)
            s.color = Color.argb(80, 80, 50, 10); s.strokeWidth = 3f
            for (j in 1..5) c.drawLine(cx, base - 320f * sc, cx - 150f * sc + j * 50f * sc, base - 150f * sc, s)
        }
        // palm tree
        val tx = 380f
        s.color = dark(0xFF7A5230.toInt(), night); s.strokeWidth = 26f
        val tp = Path(); tp.moveTo(tx, 800f); tp.quadTo(tx - 30f, 600f, tx + 20f, 420f); c.drawPath(tp, s)
        for (i in 0 until 7) {
            val a = -3.0f + i * 0.5f
            val lp = Path(); lp.moveTo(tx + 20f, 420f)
            lp.quadTo(tx + 20f + cos(a) * 90f, 400f + sin(a) * 60f - 40f, tx + 20f + cos(a) * 170f, 430f + sin(a) * 70f + 40f)
            s.color = dark(0xFF2E7D32.toInt(), night); s.strokeWidth = 22f; c.drawPath(lp, s)
        }
        // ground
        grad(c, 0f, 790f, 720f, 1280f, dark(0xFFC98E55.toInt(), night), dark(0xFFA8703F.toInt(), night))
        p.color = dark(0xFF6FA34A.toInt(), night)
        for (k in 0 until 18) { val gx = (k * 173f + seed) % 720f; val gy = 820f + (k * 97f) % 420f; c.drawOval(gx, gy, gx + 30f, gy + 10f, p) }
        if (night) {
            // fire glow
            lampGlow(c, 260f, 1000f, 300f, 0xFFFF9A40.toInt())
        }
    }

    private fun beach(c: Canvas, night: Boolean) {
        sky(c, night, 640f)
        // sea
        grad(c, 0f, 560f, 720f, 690f, dark(0xFF5FB8C9.toInt(), night), dark(0xFF9ED7DA.toInt(), night))
        p.color = Color.argb(150, 255, 255, 255)
        for (k in 0 until 6) c.drawOval(20f + k * 120f, 600f + (k % 2) * 20f, 110f + k * 120f, 606f + (k % 2) * 20f, p)
        // sand
        grad(c, 0f, 680f, 720f, 1280f, dark(0xFFF1E2C2.toInt(), night), dark(0xFFE2C99C.toInt(), night))
        p.color = Color.argb(45, 150, 110, 60)
        for (k in 0 until 60) { val x = (k * 157f) % 720f; val y = 700f + (k * 89f) % 560f; c.drawOval(x, y, x + 14f, y + 5f, p) }
        // foam on the left shore
        p.color = Color.argb(190, 255, 255, 255)
        val fp = Path(); fp.moveTo(0f, 900f); fp.quadTo(120f, 960f, 60f, 1280f); fp.lineTo(0f, 1280f); fp.close(); c.drawPath(fp, p)
        p.color = dark(0xFF7FC6CF.toInt(), night)
        val wp = Path(); wp.moveTo(0f, 960f); wp.quadTo(70f, 1030f, 20f, 1280f); wp.lineTo(0f, 1280f); wp.close(); c.drawPath(wp, p)
        // palm trees far away
        for (k in 0 until 3) {
            val tx = 120f + k * 230f; val base = 690f; val hgt = 200f + (k % 2) * 60f
            s.color = dark(0xFF8A6A48.toInt(), night); s.strokeWidth = 12f
            val tp = Path(); tp.moveTo(tx, base); tp.quadTo(tx - 20f, base - hgt * 0.5f, tx + 14f, base - hgt); c.drawPath(tp, s)
            for (i in 0 until 6) {
                val a = -2.9f + i * 0.5f
                val lp = Path(); lp.moveTo(tx + 14f, base - hgt)
                lp.quadTo(tx + 14f + cos(a) * 60f, base - hgt - 20f + sin(a) * 40f, tx + 14f + cos(a) * 110f, base - hgt + 30f + sin(a) * 40f)
                s.color = dark(0xFF5E8F4E.toInt(), night); s.strokeWidth = 14f; c.drawPath(lp, s)
            }
        }
        // sun umbrellas and loungers
        for (k in 0 until 3) {
            val ux = 90f + k * 270f; val uy = 760f + (k % 2) * 40f; val sc = 0.8f + k * 0.1f
            s.color = dark(0xFFB08A60.toInt(), night); s.strokeWidth = 8f * sc; c.drawLine(ux, uy - 160f * sc, ux, uy + 40f * sc, s)
            val up = Path(); up.moveTo(ux - 130f * sc, uy - 120f * sc); up.quadTo(ux, uy - 230f * sc, ux + 130f * sc, uy - 120f * sc)
            up.quadTo(ux, uy - 140f * sc, ux - 130f * sc, uy - 120f * sc); up.close()
            p.shader = LinearGradient(0f, uy - 230f * sc, 0f, uy - 120f * sc, dark(0xFFF2E6CF.toInt(), night), dark(0xFFD8C3A0.toInt(), night), Shader.TileMode.CLAMP)
            c.drawPath(up, p); p.shader = null
            box(c, ux - 70f * sc, uy + 20f * sc, ux + 80f * sc, uy + 40f * sc, 0xFFF4EBDA.toInt(), night, 8f, false)
            box(c, ux - 70f * sc, uy - 10f * sc, ux - 40f * sc, uy + 25f * sc, 0xFFF4EBDA.toInt(), night, 8f, false)
        }
    }

    private fun church(c: Canvas, night: Boolean) {
        wall(c, night, 0xFFF4EBDD.toInt(), floor = 0xFFB89A74.toInt())
        // stained glass windows
        for (k in 0 until 2) {
            val l = if (k == 0) 60f else 520f
            val wp = Path(); wp.moveTo(l, 520f); wp.lineTo(l, 260f); wp.quadTo(l + 70f, 170f, l + 140f, 260f); wp.lineTo(l + 140f, 520f); wp.close()
            val cols = intArrayOf(0xFFD7263D.toInt(), 0xFF1B4F9C.toInt(), 0xFFF2C230.toInt(), 0xFF2E933C.toInt())
            c.save(); c.clipPath(wp)
            for (i in 0 until 4) for (j in 0 until 6) { p.color = dark(cols[(i + j) % 4], night, 0.7f); c.drawRect(l + i * 35f, 170f + j * 60f, l + i * 35f + 35f, 230f + j * 60f, p) }
            c.restore()
            s.color = ink; s.strokeWidth = 6f; c.drawPath(wp, s)
            s.strokeWidth = 3f; c.drawLine(l + 70f, 200f, l + 70f, 520f, s); c.drawLine(l, 390f, l + 140f, 390f, s)
        }
        // flower arch
        s.color = dark(0xFFF6F1E6.toInt(), night); s.strokeWidth = 22f
        val ap = Path(); ap.moveTo(200f, 800f); ap.lineTo(200f, 380f); ap.quadTo(360f, 200f, 520f, 380f); ap.lineTo(520f, 800f); c.drawPath(ap, s)
        val fc = intArrayOf(0xFFF7A1C4.toInt(), 0xFFFFFFFF.toInt(), 0xFFF2C230.toInt(), 0xFFE36397.toInt())
        for (i in 0 until 30) {
            val k = i / 29f
            val x: Float; val y: Float
            if (k < 0.3f) { x = 200f; y = 800f - k / 0.3f * 420f } else if (k > 0.7f) { x = 520f; y = 380f + (k - 0.7f) / 0.3f * 420f } else { val a = 3.1416f * (k - 0.3f) / 0.4f; x = 360f - cos(a) * 160f; y = 380f - sin(a) * 150f }
            p.color = dark(fc[i % 4], night); c.drawCircle(x, y, 20f, p); p.color = dark(0xFF2E933C.toInt(), night); c.drawCircle(x + 14f, y + 10f, 8f, p)
        }
        // aisle carpet + pews
        p.color = dark(0xFFB0203A.toInt(), night)
        val cp = Path(); cp.moveTo(300f, 800f); cp.lineTo(420f, 800f); cp.lineTo(560f, 1280f); cp.lineTo(160f, 1280f); cp.close(); c.drawPath(cp, p)
        for (k in 0 until 2) {
            box(c, 0f, 860f + k * 170f, 210f - k * 30f, 930f + k * 170f, 0xFF7A4A2A.toInt(), night, 6f)
            box(c, 510f + k * 30f, 860f + k * 170f, 720f, 930f + k * 170f, 0xFF7A4A2A.toInt(), night, 6f)
        }
        if (night) for (k in 0..1) lampGlow(c, 130f + k * 460f, 380f, 220f, 0xFFFFE0A0.toInt())
    }
}
