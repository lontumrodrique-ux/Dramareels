package com.lontum.dramareels

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

class Segment(val start: Long, val end: Long, var holdEnd: Long, val speaker: String?, val colorIndex: Int, val text: String)
class SceneSpan(val start: Long, var end: Long)

class Timeline(val segments: List<Segment>, val scenes: List<SceneSpan>, val endCardStart: Long, val total: Long) {
    fun sceneAt(s: Long): Int {
        for (i in scenes.indices.reversed()) if (s >= scenes[i].start) return i
        return 0
    }
}

/** Draws each video frame: moving picture (zoom/pan), crossfades, captions, title card and end card. */
class FrameRenderer(
    private val w: Int,
    private val h: Int,
    private val tl: Timeline,
    private val images: List<Bitmap>,
    private val seriesTitle: String,
    private val epNumber: Int,
    private val cliffhanger: String,
    scale: Float,
    private val aiLabel: Boolean
) {
    val frame: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val c = Canvas(frame)
    private val m = Matrix()
    private val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val bottomGrad = Paint().apply {
        shader = LinearGradient(0f, h * 0.45f, 0f, h.toFloat(), Color.TRANSPARENT, Color.argb(225, 0, 0, 0), Shader.TileMode.CLAMP)
    }
    private val topGrad = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, h * 0.3f, Color.argb(200, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP)
    }
    private val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    private val fill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 46f * scale; typeface = bold }
    private val stroke = TextPaint(fill).apply {
        style = Paint.Style.STROKE; strokeWidth = 9f * scale; color = Color.BLACK; strokeJoin = Paint.Join.ROUND
    }
    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 28f * scale; typeface = bold; textAlign = Paint.Align.CENTER; letterSpacing = 0.08f
    }
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 54f; typeface = bold }
    private val epPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC93C"); textSize = 34f; typeface = bold; textAlign = Paint.Align.CENTER; letterSpacing = 0.25f
    }
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 255, 255, 255); textSize = 22f; textAlign = Paint.Align.RIGHT
    }
    private val endFill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 64f; typeface = bold }
    private val endStroke = TextPaint(endFill).apply { style = Paint.Style.STROKE; strokeWidth = 10f; color = Color.BLACK }
    private val nextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC93C"); textSize = 44f; typeface = bold; textAlign = Paint.Align.CENTER
    }
    private val followPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 34f; textAlign = Paint.Align.CENTER
    }
    private val colors = intArrayOf(
        Color.parseColor("#E53950"), Color.parseColor("#2F80ED"), Color.parseColor("#27AE60"),
        Color.parseColor("#9B51E0"), Color.parseColor("#F2994A")
    )
    private val cache = HashMap<Int, Pair<StaticLayout, StaticLayout>>()
    private val titleLayout = layout(seriesTitle.uppercase(), titlePaint, w - 80)
    private val endLayouts = layout(cliffhanger, endStroke, w - 100) to layout(cliffhanger, endFill, w - 100)
    private val fadeLen = (0.35 * AudioUtil.RATE).toLong()

    private fun layout(text: String, p: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, p, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(4f, 1f).setIncludePad(false).build()

    fun draw(sample: Long): Bitmap {
        c.drawColor(Color.BLACK)
        if (sample >= tl.endCardStart) {
            drawEndCard(sample)
            return frame
        }
        val si = tl.sceneAt(sample)
        val sc = tl.scenes[si]
        val p = ((sample - sc.start).toFloat() / maxOf(1L, sc.end - sc.start)).coerceIn(0f, 1f)
        val since = sample - sc.start
        if (si > 0 && since < fadeLen) {
            drawImage(si - 1, 1f, 255)
            drawImage(si, p, (255 * since / fadeLen).toInt())
        } else {
            drawImage(si, p, 255)
        }
        if (si == 0 && since < fadeLen) {
            c.drawColor(Color.argb((255 * (1f - since.toFloat() / fadeLen)).toInt().coerceIn(0, 255), 0, 0, 0))
        }
        c.drawRect(0f, h * 0.45f, w.toFloat(), h.toFloat(), bottomGrad)
        drawTitle(sample)
        drawCaption(sample)
        if (aiLabel) c.drawText("AI-generated story", w - 24f, 44f, smallPaint)
        return frame
    }

    private fun drawImage(i: Int, p: Float, alpha: Int) {
        if (images.isEmpty()) return
        val b = images[i.coerceIn(0, images.size - 1)]
        val cover = maxOf(w.toFloat() / b.width, h.toFloat() / b.height)
        val z = if (i % 2 == 0) 1f + 0.12f * p else 1.12f - 0.12f * p
        val s = cover * z
        val dw = b.width * s
        val dh = b.height * s
        val dir = if (i % 4 < 2) 1f else -1f
        val px = dir * ((dw - w) / 2f) * 0.6f * (p - 0.5f)
        m.reset()
        m.postScale(s, s)
        m.postTranslate((w - dw) / 2f + px, (h - dh) / 2f)
        imgPaint.alpha = alpha
        c.drawBitmap(b, m, imgPaint)
    }

    private fun drawTitle(sample: Long) {
        val t = sample.toFloat() / AudioUtil.RATE
        if (t > 3.2f) return
        val a = if (t < 2.4f) 1f else (1f - (t - 2.4f) / 0.8f).coerceIn(0f, 1f)
        val alpha = (a * 255).toInt()
        topGrad.alpha = alpha
        c.drawRect(0f, 0f, w.toFloat(), h * 0.3f, topGrad)
        titlePaint.alpha = alpha
        epPaint.alpha = alpha
        c.save(); c.translate(40f, 90f); titleLayout.draw(c); c.restore()
        c.drawText("EPISODE $epNumber", w / 2f, 90f + titleLayout.height + 50f, epPaint)
    }

    private fun drawCaption(sample: Long) {
        var idx = -1
        for (i in tl.segments.indices) {
            val s = tl.segments[i]
            if (sample >= s.start && sample < s.holdEnd) { idx = i; break }
        }
        if (idx < 0) return
        val seg = tl.segments[idx]
        val (st, fl) = cache.getOrPut(idx) { layout(seg.text, stroke, w - 80) to layout(seg.text, fill, w - 80) }
        val y = minOf(h * 0.68f, h - 150f - st.height)
        if (seg.speaker != null) {
            val label = seg.speaker.uppercase()
            val tw = namePaint.measureText(label)
            val bh = namePaint.textSize * 1.6f
            val top = y - bh - 16f
            pill.color = colors[seg.colorIndex % colors.size]
            c.drawRoundRect(RectF(w / 2f - tw / 2 - 24f, top, w / 2f + tw / 2 + 24f, top + bh), bh / 2, bh / 2, pill)
            c.drawText(label, w / 2f, top + bh * 0.68f, namePaint)
        }
        c.save(); c.translate(40f, y); st.draw(c); fl.draw(c); c.restore()
    }

    private fun drawEndCard(sample: Long) {
        drawImage(images.size - 1, 1f, 255)
        val since = (sample - tl.endCardStart).toFloat() / AudioUtil.RATE
        val dim = (120 + 60 * (since / 0.5f).coerceAtMost(1f)).toInt()
        c.drawColor(Color.argb(dim, 0, 0, 0))
        val (st, fl) = endLayouts
        val y = h * 0.36f
        c.save(); c.translate(50f, y); st.draw(c); fl.draw(c); c.restore()
        val y2 = y + st.height + 110f
        c.drawText("Part ${epNumber + 1} coming soon...", w / 2f, y2, nextPaint)
        c.drawText("Follow so you don't miss it", w / 2f, y2 + 60f, followPaint)
        if (aiLabel) c.drawText("AI-generated story", w - 24f, 44f, smallPaint)
    }
}
