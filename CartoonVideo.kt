package com.lontum.dramareels

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Turns a video into a cartoon on the phone's graphics chip: the video is decoded,
 * every frame goes through a cartoon filter, and the result is encoded to MP4 with the
 * original sound. No internet and no paid service.
 */
class CartoonVideoConverter(private val ctx: Context) {

    class Cancelled : Exception("Stopped")

    companion object {
        val styles = listOf("Cartoon", "Anime", "Comic book", "Pencil sketch")
        const val MAX_SECONDS = 180

        private const val FRAG = """#extension GL_OES_EGL_image_external : require
precision mediump float;
#define TEX(p) texture2D(sTex, p)
uniform samplerExternalOES sTex;
uniform vec2 uPx;
uniform int uMode;
varying vec2 vTex;
vec3 tx(vec2 o){ return TEX(vTex + o * uPx).rgb; }
float lum(vec3 c){ return dot(c, vec3(0.299, 0.587, 0.114)); }
vec4 quad(vec2 d, float r){
  vec3 sum = vec3(0.0); vec3 sq = vec3(0.0);
  for (int i = 0; i < 4; i++) { for (int j = 0; j < 4; j++) {
    vec3 c = tx(vec2(float(i) * d.x, float(j) * d.y) * r); sum += c; sq += c * c; } }
  sum /= 16.0; sq = sq / 16.0 - sum * sum;
  return vec4(sum, sq.r + sq.g + sq.b);
}
void main(){
  float r = uMode == 1 ? 2.2 : (uMode == 2 ? 1.3 : 1.6);
  vec4 a = quad(vec2(-1.0,-1.0), r); vec4 b = quad(vec2(1.0,-1.0), r);
  vec4 c = quad(vec2(-1.0,1.0), r);  vec4 d = quad(vec2(1.0,1.0), r);
  vec4 m = a; if (b.w < m.w) m = b; if (c.w < m.w) m = c; if (d.w < m.w) m = d;
  vec3 col = m.rgb;
  // edges from the original picture (Sobel)
  float e = 1.5;
  float tl = lum(tx(vec2(-e,-e))), t = lum(tx(vec2(0.0,-e))), tr = lum(tx(vec2(e,-e)));
  float l = lum(tx(vec2(-e,0.0))), rr = lum(tx(vec2(e,0.0)));
  float bl = lum(tx(vec2(-e,e))), bo = lum(tx(vec2(0.0,e))), br = lum(tx(vec2(e,e)));
  float gx = -tl - 2.0*l - bl + tr + 2.0*rr + br;
  float gy = -tl - 2.0*t - tr + bl + 2.0*bo + br;
  float mag = sqrt(gx*gx + gy*gy);
  float L = lum(col);
  float levels = uMode == 1 ? 7.0 : (uMode == 2 ? 3.0 : 5.0);
  float q = L * levels; float Lq = (floor(q) + smoothstep(0.3, 0.7, fract(q))) / levels;
  Lq = mix(L, Lq, uMode == 1 ? 0.6 : 0.85);
  col = col * (Lq / max(L, 0.02));
  float sat = uMode == 1 ? 1.5 : (uMode == 2 ? 1.6 : 1.35);
  float L2 = lum(col);
  col = clamp(mix(vec3(L2), col, sat), 0.0, 1.0);
  if (uMode == 3) {
    float pencil = 1.0 - smoothstep(0.10, 0.45, mag) * 0.9;
    vec3 paper = vec3(0.97, 0.95, 0.90);
    vec3 wash = mix(paper, col, 0.35);
    float hatch = (L < 0.45 && fract((gl_FragCoord.x + gl_FragCoord.y) / 6.0) < 0.3) ? 0.82 : 1.0;
    if (L < 0.25 && fract((gl_FragCoord.x - gl_FragCoord.y) / 6.0) < 0.3) hatch *= 0.82;
    gl_FragColor = vec4(wash * pencil * hatch, 1.0);
    return;
  }
  if (uMode == 1) { col = pow(col, vec3(0.88)); col += 0.12 * smoothstep(0.7, 1.0, L2); }
  if (uMode == 2) {
    vec2 g = fract(gl_FragCoord.xy / 6.0) - 0.5;
    float dots = 1.0 - L;
    if (dots > 0.45 && length(g) < dots * 0.55) col *= 0.55;
  }
  float t0 = uMode == 2 ? 0.12 : (uMode == 1 ? 0.22 : 0.19);
  float ink = smoothstep(t0, t0 + 0.22, mag) * (uMode == 1 ? 0.65 : 0.9);
  col = mix(col, vec3(0.06, 0.04, 0.05), ink);
  gl_FragColor = vec4(col, 1.0);
}
"""

        private const val VERT = """attribute vec4 aPos; attribute vec4 aTex; uniform mat4 uTexM; varying vec2 vTex;
void main(){ gl_Position = aPos; vTex = (uTexM * aTex).xy; }"""
    }

    /** Video length in seconds (0 if unknown). */
    fun durationSeconds(src: Uri): Int = try {
        val r = MediaMetadataRetriever()
        r.setDataSource(ctx, src)
        val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        r.release()
        (d / 1000).toInt()
    } catch (e: Exception) { 0 }

    fun convert(src: Uri, out: File, style: Int, keepSound: Boolean, progress: (Float) -> Unit, cancelled: () -> Boolean): Boolean {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, src, null)
        var vTrack = -1; var aTrack = -1
        for (i in 0 until ex.trackCount) {
            val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (vTrack < 0 && mime.startsWith("video/")) vTrack = i
            if (aTrack < 0 && mime.startsWith("audio/")) aTrack = i
        }
        if (vTrack < 0) { ex.release(); throw IOException("This file has no video.") }
        ex.selectTrack(vTrack)
        val inFormat = ex.getTrackFormat(vTrack)
        val inW = inFormat.getInteger(MediaFormat.KEY_WIDTH)
        val inH = inFormat.getInteger(MediaFormat.KEY_HEIGHT)
        val durUs = if (inFormat.containsKey(MediaFormat.KEY_DURATION)) inFormat.getLong(MediaFormat.KEY_DURATION) else 0L
        val maxUs = MAX_SECONDS * 1_000_000L
        var rotation = 0
        try {
            val r = MediaMetadataRetriever(); r.setDataSource(ctx, src)
            rotation = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            r.release()
        } catch (ignored: Exception) {}

        // Output size: at most 1280 x 720 (or 720 x 1280), multiples of 16
        val s = min(1f, min(1280f / max(inW, inH), 720f / min(inW, inH)))
        val outW = max(16, ((inW * s) / 16f).roundToInt() * 16)
        val outH = max(16, ((inH * s) / 16f).roundToInt() * 16)

        val encFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, (outW * outH * 5.5f).toInt().coerceIn(1_500_000, 6_000_000))
            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val encSurface = encoder.createInputSurface()
        encoder.start()

        if (out.exists()) out.delete()
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        muxer.setOrientationHint(rotation)
        var videoOut = -1
        var audioOut = -1
        var muxing = false
        var audioFormat: MediaFormat? = if (keepSound && aTrack >= 0) ex.getTrackFormat(aTrack) else null

        val egl = EglWindow(encSurface)
        val gl = FilterDrawer(style, outW, outH)
        val thread = HandlerThread("cartoon-frames").apply { start() }
        val lock = Object()
        var frameReady = false
        val st = SurfaceTexture(gl.texId)
        st.setOnFrameAvailableListener({ synchronized(lock) { frameReady = true; lock.notifyAll() } }, Handler(thread.looper))
        val decSurface = Surface(st)
        // Let the muxer handle rotation (so the decoder must not rotate the frames as well)
        if (inFormat.containsKey(MediaFormat.KEY_ROTATION)) inFormat.setInteger(MediaFormat.KEY_ROTATION, 0)
        val decoder = MediaCodec.createDecoderByType(inFormat.getString(MediaFormat.KEY_MIME)!!)
        decoder.configure(inFormat, decSurface, null, 0)
        decoder.start()

        val info = MediaCodec.BufferInfo()
        val encInfo = MediaCodec.BufferInfo()
        val texM = FloatArray(16)

        fun drainEncoder(end: Boolean) {
            if (end) encoder.signalEndOfInputStream()
            var idle = 0
            while (true) {
                val idx = encoder.dequeueOutputBuffer(encInfo, 10_000)
                when {
                    idx == MediaCodec.INFO_TRY_AGAIN_LATER -> { if (!end || ++idle > 300) return }
                    idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        videoOut = muxer.addTrack(encoder.outputFormat)
                        if (audioFormat != null) {
                            audioOut = try { muxer.addTrack(audioFormat!!) } catch (e: Exception) { audioFormat = null; -1 }
                        }
                        muxer.start(); muxing = true
                    }
                    idx >= 0 -> {
                        val b = encoder.getOutputBuffer(idx)
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) encInfo.size = 0
                        if (b != null && encInfo.size > 0 && muxing) {
                            b.position(encInfo.offset); b.limit(encInfo.offset + encInfo.size)
                            muxer.writeSampleData(videoOut, b, encInfo)
                        }
                        encoder.releaseOutputBuffer(idx, false)
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                    }
                }
            }
        }

        var ok = false
        try {
            var inDone = false
            var decDone = false
            var lastPts = -1L
            while (!decDone) {
                if (cancelled()) throw Cancelled()
                if (!inDone) {
                    val ii = decoder.dequeueInputBuffer(10_000)
                    if (ii >= 0) {
                        val buf = decoder.getInputBuffer(ii)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0 || ex.sampleTime > maxUs) {
                            decoder.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            decoder.queueInputBuffer(ii, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                drainEncoder(false)
                val oi = decoder.dequeueOutputBuffer(info, 10_000)
                if (oi >= 0) {
                    val eos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    val render = info.size != 0 && info.presentationTimeUs > lastPts
                    decoder.releaseOutputBuffer(oi, render)
                    if (render) {
                        var got: Boolean
                        synchronized(lock) {
                            val until = System.currentTimeMillis() + 2500
                            while (!frameReady && System.currentTimeMillis() < until) lock.wait(500)
                            got = frameReady
                            frameReady = false
                        }
                        if (got) {
                            st.updateTexImage()
                            st.getTransformMatrix(texM)
                            gl.draw(texM)
                            egl.setPresentationTime(info.presentationTimeUs * 1000L)
                            egl.swap()
                            lastPts = info.presentationTimeUs
                            val total = if (durUs > 0) min(durUs, maxUs) else maxUs
                            progress((info.presentationTimeUs.toFloat() / total).coerceIn(0f, 0.97f))
                        }
                    }
                    if (eos) decDone = true
                }
            }
            drainEncoder(true)

            // copy the original sound as it is (no quality loss)
            if (audioOut >= 0 && muxing) {
                val ax = MediaExtractor()
                ax.setDataSource(ctx, src, null)
                ax.selectTrack(aTrack)
                val fmt = ax.getTrackFormat(aTrack)
                val size = if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 512 * 1024
                val buf = ByteBuffer.allocate(max(size, 64 * 1024))
                val ai = MediaCodec.BufferInfo()
                val endUs = if (lastPts > 0) lastPts + 100_000 else maxUs
                while (true) {
                    val n = ax.readSampleData(buf, 0)
                    if (n < 0 || ax.sampleTime > endUs) break
                    if (ax.sampleTime < 0) { ax.advance(); continue }
                    ai.set(0, n, ax.sampleTime, if ((ax.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(audioOut, buf, ai)
                    ax.advance()
                }
                ax.release()
            }
            progress(1f)
            ok = lastPts >= 0
        } finally {
            try { decoder.stop() } catch (ignored: Exception) {}
            decoder.release()
            decSurface.release()
            st.release()
            thread.quitSafely()
            gl.release()
            egl.release()
            try { encoder.stop() } catch (ignored: Exception) {}
            encoder.release()
            encSurface.release()
            try { if (muxing) muxer.stop() } catch (ignored: Exception) { ok = false }
            muxer.release()
            ex.release()
            if (!ok) out.delete()
        }
        return ok
    }

    /** Draws the decoded frame through the cartoon filter. */
    private class FilterDrawer(private val style: Int, private val w: Int, private val h: Int) {
        val texId: Int
        private val program: Int
        private val quad: FloatBuffer

        init {
            program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, VERT))
            GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, FRAG))
            GLES20.glLinkProgram(program)
            val status = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) throw IOException("Cartoon filter failed on this phone: " + GLES20.glGetProgramInfoLog(program))
            val data = floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f)
            quad = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(data); position(0) }
            val t = IntArray(1)
            GLES20.glGenTextures(1, t, 0)
            texId = t[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        private fun shader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) throw IOException("Cartoon filter failed on this phone: " + GLES20.glGetShaderInfoLog(s))
            return s
        }

        fun draw(texM: FloatArray) {
            GLES20.glViewport(0, 0, w, h)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "sTex"), 0)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uTexM"), 1, false, texM, 0)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uPx"), 1f / w, 1f / h)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uMode"), style)
            val aPos = GLES20.glGetAttribLocation(program, "aPos")
            val aTex = GLES20.glGetAttribLocation(program, "aTex")
            quad.position(0)
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(aPos)
            quad.position(2)
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(aTex)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        fun release() {
            GLES20.glDeleteTextures(1, intArrayOf(texId), 0)
            GLES20.glDeleteProgram(program)
        }
    }
}
