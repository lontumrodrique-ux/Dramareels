package com.lontum.dramareels

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.IOException
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Turns a video into a cartoon. Frames are read one batch at a time, redrawn by [CartoonFilter]
 * on the phone's processor, and written with the same video writer the cartoon maker uses.
 * The sound is decoded and put back. No internet and no paid service.
 */
class CartoonVideoConverter(private val ctx: Context) {

    class Cancelled : Exception("Stopped")

    companion object {
        val styles = listOf("Flat cartoon (like animations)", "Cartoon", "Anime", "Comic book", "Pencil sketch")
        const val MAX_SECONDS = 180
    }

    /** Video length in seconds (0 if unknown). */
    fun durationSeconds(src: Uri): Int = try {
        val r = MediaMetadataRetriever()
        r.setDataSource(ctx, src)
        val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        r.release()
        (d / 1000).toInt()
    } catch (e: Exception) { 0 }

    fun convert(
        src: Uri, out: File, style: Int, keepSound: Boolean, title: String, caption: String,
        progress: (Float) -> Unit, cancelled: () -> Boolean
    ): Boolean {
        val mmr = MediaMetadataRetriever()
        mmr.setDataSource(ctx, src)
        try {
            val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (durMs <= 0) throw IOException("Could not read this video.")
            val vw = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
            val vh = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
            val rot = ((mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0) % 360 + 360) % 360
            val dispW = if (rot == 90 || rot == 270) vh else vw
            val dispH = if (rot == 90 || rot == 270) vw else vh
            val useMs = min(durMs, MAX_SECONDS * 1000L)

            // output size: long side 1280, multiples of 16
            val portrait = dispH >= dispW
            val longSide = 1280
            val shortSide = max(16, (longSide * min(dispW, dispH).toFloat() / max(dispW, dispH) / 16f).roundToInt() * 16)
            val outW = if (portrait) shortSide else longSide
            val outH = if (portrait) longSide else shortSide
            // the filter works at 3/4 size (fast, still sharp after scaling)
            val fw = outW * 3 / 4
            val fh = outH * 3 / 4

            // frames: read in batches on Android 9+, or one by one on older phones
            val frameCount = if (Build.VERSION.SDK_INT >= 28) mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0 else 0
            val batchMode = frameCount > 0
            val srcFps = if (batchMode) frameCount * 1000f / durMs else 12f
            val fps = if (batchMode) min(30, max(10, srcFps.roundToInt())) else 12
            val frames = max(1, (useMs * fps / 1000L).toInt())

            // sound
            val samples = (useMs * AudioUtil.RATE / 1000L).toInt()
            var audio = if (keepSound) decodeAudio(src, useMs * 1000L) else ShortArray(0)
            audio = when {
                audio.size > samples -> audio.copyOf(samples)
                audio.size < samples -> audio + ShortArray(samples - audio.size)
                else -> audio
            }

            val filter = CartoonFilter(fw, fh)
            val srcPx = IntArray(fw * fh)
            val dstPx = IntArray(fw * fh)
            val small = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888)
            val smallCanvas = Canvas(small)
            val frame = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frame)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            val overlay = if (title.isNotBlank() || caption.isNotBlank()) Overlay.make(outW, outH, title.trim(), caption.trim()) else null
            val mode = intArrayOf(0, 1, 2, 3, 4)[style.coerceIn(0, 4)]

            var batchStart = -1
            var batch: List<Bitmap> = emptyList()
            var last: Bitmap? = null
            val B = 8

            fun sourceFrame(i: Int): Bitmap? {
                val tUs = i * 1_000_000L / fps
                if (batchMode) {
                    val idx = min(frameCount - 1, (tUs / 1_000_000f * srcFps).toInt())
                    if (batchStart < 0 || idx < batchStart || idx >= batchStart + batch.size) {
                        batch.forEach { if (it !== last) it.recycle() }
                        batchStart = idx
                        batch = try { mmr.getFramesAtIndex(idx, min(B, frameCount - idx)) } catch (e: Exception) { emptyList() }
                    }
                    return batch.getOrNull(idx - batchStart)
                }
                return mmr.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST)
            }

            VideoEncoder(outW, outH, fps).encode(frames, audio, out, { i ->
                if (cancelled()) throw Cancelled()
                val bmp = sourceFrame(i) ?: last
                if (bmp != null) {
                    // put the picture the right way up, fill the frame
                    smallCanvas.save()
                    val bw = bmp.width.toFloat(); val bh = bmp.height.toFloat()
                    val needsRotate = (rot == 90 || rot == 270) && bmp.width == vw && bmp.height == vh && vw != vh
                    val m = Matrix()
                    if (needsRotate) {
                        m.postRotate(rot.toFloat())
                        m.postTranslate(if (rot == 90) bh else 0f, if (rot == 270) bw else 0f)
                        val s = max(fw / bh, fh / bw)
                        m.postScale(s, s)
                        m.postTranslate((fw - bh * s) / 2f, (fh - bw * s) / 2f)
                    } else {
                        val s = max(fw / bw, fh / bh)
                        m.postScale(s, s)
                        m.postTranslate((fw - bw * s) / 2f, (fh - bh * s) / 2f)
                    }
                    smallCanvas.drawColor(android.graphics.Color.BLACK)
                    smallCanvas.drawBitmap(bmp, m, paint)
                    smallCanvas.restore()
                    if (bmp !== last && !batchMode) last?.recycle()
                    last = bmp
                    small.getPixels(srcPx, 0, fw, 0, 0, fw, fh)
                    filter.apply(srcPx, dstPx, mode)
                    small.setPixels(dstPx, 0, fw, 0, 0, fw, fh)
                }
                canvas.drawBitmap(small, Rect(0, 0, fw, fh), RectF(0f, 0f, outW.toFloat(), outH.toFloat()), paint)
                overlay?.let { canvas.drawBitmap(it, 0f, 0f, null) }
                progress((i + 1f) / frames)
                frame
            }) { }
            batch.forEach { it.recycle() }
            overlay?.recycle()
            small.recycle()
            frame.recycle()
            return out.exists() && out.length() > 10_000
        } finally {
            try { mmr.release() } catch (ignored: Exception) {}
        }
    }

    /** Decodes the video's sound to mono 16-bit samples at the app's rate. */
    private fun decodeAudio(src: Uri, maxUs: Long): ShortArray {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(ctx, src, null)
            var track = -1
            for (i in 0 until ex.trackCount) {
                if (ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { track = i; break }
            }
            if (track < 0) return ShortArray(0)
            ex.selectTrack(track)
            val fmt = ex.getTrackFormat(track)
            val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            dec.configure(fmt, null, null, 0)
            dec.start()
            var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var isFloat = false
            val pcm = PcmBuilder()
            val info = MediaCodec.BufferInfo()
            var inDone = false
            var outDone = false
            try {
                while (!outDone) {
                    if (!inDone) {
                        val ii = dec.dequeueInputBuffer(10_000)
                        if (ii >= 0) {
                            val buf = dec.getInputBuffer(ii)!!
                            val n = ex.readSampleData(buf, 0)
                            if (n < 0 || ex.sampleTime > maxUs) { dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                            else { dec.queueInputBuffer(ii, 0, n, ex.sampleTime, 0); ex.advance() }
                        }
                    }
                    val oi = dec.dequeueOutputBuffer(info, 10_000)
                    if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val of = dec.outputFormat
                        rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        isFloat = Build.VERSION.SDK_INT >= 24 && of.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    } else if (oi >= 0) {
                        val buf = dec.getOutputBuffer(oi)
                        if (buf != null && info.size > 0) {
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            buf.order(ByteOrder.LITTLE_ENDIAN)
                            val chn = max(1, ch)
                            if (isFloat) {
                                val fb = buf.asFloatBuffer()
                                val frames = fb.remaining() / chn
                                val mono = ShortArray(frames)
                                for (f in 0 until frames) { var s = 0f; for (c in 0 until chn) s += fb.get(); mono[f] = (s / chn * 32767f).toInt().coerceIn(-32768, 32767).toShort() }
                                pcm.add(mono)
                            } else {
                                val sb = buf.asShortBuffer()
                                val frames = sb.remaining() / chn
                                val mono = ShortArray(frames)
                                for (f in 0 until frames) { var s = 0; for (c in 0 until chn) s += sb.get(); mono[f] = (s / chn).toShort() }
                                pcm.add(mono)
                            }
                        }
                        dec.releaseOutputBuffer(oi, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true
                    }
                }
            } finally {
                try { dec.stop() } catch (ignored: Exception) {}
                dec.release()
            }
            val mono = pcm.toArray()
            return if (rate == AudioUtil.RATE) mono else AudioUtil.resample(mono, rate, AudioUtil.RATE)
        } catch (e: Exception) {
            return ShortArray(0) // a video with unreadable sound still gets converted, silently
        } finally {
            ex.release()
        }
    }
}

/** Red title banner and a caption, drawn once and laid over every frame (like popular cartoon reels). */
object Overlay {
    fun make(w: Int, h: Int, title: String, caption: String): android.graphics.Bitmap {
        val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        val unit = w / 720f
        val bold = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        if (title.isNotEmpty()) {
            val tp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; typeface = bold; textAlign = android.graphics.Paint.Align.CENTER; textSize = 42f * unit }
            while (tp.measureText(title) > w * 0.86f && tp.textSize > 20f * unit) tp.textSize -= 2f * unit
            val tw = tp.measureText(title) + 46f * unit
            val top = h * 0.04f
            val r = android.graphics.RectF(w / 2f - tw / 2f, top, w / 2f + tw / 2f, top + tp.textSize + 32f * unit)
            val bp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            bp.color = android.graphics.Color.argb(90, 0, 0, 0)
            c.drawRoundRect(android.graphics.RectF(r.left + 4 * unit, r.top + 6 * unit, r.right + 4 * unit, r.bottom + 6 * unit), 14f * unit, 14f * unit, bp)
            bp.color = 0xFFE53935.toInt()
            c.drawRoundRect(r, 14f * unit, 14f * unit, bp)
            c.drawText(title, w / 2f, r.top + tp.textSize + 8f * unit, tp)
        }
        if (caption.isNotEmpty()) {
            val fp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; typeface = bold; textAlign = android.graphics.Paint.Align.CENTER; textSize = 46f * unit }
            val sp = android.graphics.Paint(fp).apply { color = 0xFF111111.toInt(); style = android.graphics.Paint.Style.STROKE; strokeWidth = 9f * unit; strokeJoin = android.graphics.Paint.Join.ROUND }
            val words = caption.split(" ").filter { it.isNotEmpty() }
            val lines = ArrayList<String>(); var line = ""
            for (wd in words) { val t = if (line.isEmpty()) wd else "$line $wd"; if (fp.measureText(t) <= w * 0.86f || line.isEmpty()) line = t else { lines.add(line); line = wd } }
            if (line.isNotEmpty()) lines.add(line)
            var y = h * 0.80f - (lines.size - 1) * fp.textSize * 1.15f / 2f
            for (l in lines) { c.drawText(l, w / 2f, y, sp); c.drawText(l, w / 2f, y, fp); y += fp.textSize * 1.15f }
        }
        return b
    }
}
