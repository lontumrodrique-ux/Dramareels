package com.lontum.dramareels

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Downloads a free AI picture for each scene (Pollinations by default; the URL can be changed in Settings). */
object ImageFetcher {

    fun fetch(template: String, prompt: String, seed: Int, out: File): Boolean {
        val enc = URLEncoder.encode(prompt.take(1100), "UTF-8").replace("+", "%20")
        val url = template.replace("{prompt}", enc).replace("{seed}", seed.toString())
        for (attempt in 1..4) {
            var conn: HttpURLConnection? = null
            try {
                conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 30_000
                conn.readTimeout = 150_000
                conn.setRequestProperty("User-Agent", "DramaReels-Android/1.0")
                conn.instanceFollowRedirects = true
                if (conn.responseCode == 200) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        out.writeBytes(bytes)
                        return true
                    }
                }
            } catch (ignored: Exception) {
            } finally {
                conn?.disconnect()
            }
            Thread.sleep(attempt * 6_000L) // free servers rate-limit: wait longer each time
        }
        return false
    }

    /** Used when the free image server fails: a moody gradient card with the scene description. */
    fun fallback(text: String, out: File, w: Int = 720, h: Int = 1280) {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
                Color.parseColor("#3B1630"), Color.parseColor("#0E1A33"), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 255, 255, 255); textSize = 30f }
        val sl = StaticLayout.Builder.obtain(text.take(220), 0, text.take(220).length, tp, w - 120)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        c.save(); c.translate(60f, h * 0.25f); sl.draw(c); c.restore()
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
    }
}
