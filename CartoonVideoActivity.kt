package com.lontum.dramareels

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.switchmaterial.SwitchMaterial
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Pick a short video and turn it into a cartoon, anime, comic or pencil-sketch video. */
class CartoonVideoActivity : AppCompatActivity() {

    private var source: Uri? = null
    private var sourceName = ""
    private var working = false
    @Volatile private var stop = false

    private lateinit var col: LinearLayout
    private lateinit var picked: TextView
    private lateinit var status: TextView
    private lateinit var bar: ProgressBar
    private lateinit var styleSpinner: android.widget.Spinner
    private lateinit var sound: SwitchMaterial
    private lateinit var titleBox: android.widget.EditText
    private lateinit var captionBox: android.widget.EditText
    private lateinit var go: View
    private lateinit var cancelBtn: View
    private lateinit var resultBox: LinearLayout

    private val outDir get() = File(getExternalFilesDir(null) ?: filesDir, "cartoons").apply { mkdirs() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Video to cartoon"
        val (root, c) = Ui.page(this)
        col = c
        setContentView(root)

        col.addView(Ui.title(this, "Turn a video into a cartoon"))
        col.addView(Ui.text(this, "Pick a short funny video (up to 3 minutes). The app redraws every frame as a cartoon on your phone and keeps the sound. Free, and no internet needed."))
        col.addView(Ui.text(this, "Use your own videos, or ones you have permission to use. Reposting other people's videos can get your account blocked or demonetised.", 13f))

        col.addView(Ui.button(this, "Choose a video") { choose() })
        picked = Ui.text(this, "No video chosen yet.", 14f)
        col.addView(picked)

        col.addView(Ui.heading(this, "Cartoon style"))
        styleSpinner = Ui.spinner(this, CartoonVideoConverter.styles)
        col.addView(styleSpinner)
        sound = SwitchMaterial(this).apply { text = "Keep the original sound"; isChecked = true }
        col.addView(sound)
        col.addView(Ui.heading(this, "Title banner (optional)"))
        col.addView(Ui.text(this, "A red banner at the top, like popular cartoon reels. Emoji work too.", 13f))
        titleBox = Ui.input(this, "e.g. When mama sees my report card 😱")
        col.addView(titleBox)
        col.addView(Ui.heading(this, "Caption at the bottom (optional)"))
        captionBox = Ui.input(this, "e.g. Wait for the end 😂", multiLine = true)
        col.addView(captionBox)

        go = Ui.button(this, "Make cartoon video") { start() }
        col.addView(go)
        status = Ui.text(this, "", 14f)
        col.addView(status)
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; visibility = View.GONE }
        col.addView(bar)
        cancelBtn = Ui.button(this, "Stop", outlined = true) { stop = true }.apply { visibility = View.GONE }
        col.addView(cancelBtn)

        resultBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(resultBox)
        showList()
    }

    private fun choose() {
        if (working) return
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(i, PICK)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        source = uri
        sourceName = nameOf(uri)
        val secs = CartoonVideoConverter(this).durationSeconds(uri)
        picked.text = "Chosen: $sourceName" + if (secs > 0) "  (${secs / 60}:${String.format(Locale.US, "%02d", secs % 60)})" else ""
        if (secs > CartoonVideoConverter.MAX_SECONDS) {
            picked.text = picked.text.toString() + "\nOnly the first 3 minutes will be converted."
        }
    }

    private fun nameOf(uri: Uri): String = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "video"
    } catch (e: Exception) { "video" }

    private fun start() {
        val src = source ?: run { Toast.makeText(this, "Choose a video first.", Toast.LENGTH_LONG).show(); return }
        if (working) return
        working = true
        stop = false
        val style = styleSpinner.selectedItemPosition
        val keep = sound.isChecked
        val title = titleBox.text.toString()
        val caption = captionBox.text.toString()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val out = File(outDir, "${CartoonVideoConverter.styles[style].substringBefore(" (").replace(" ", "")}_$stamp.mp4")
        go.isEnabled = false
        bar.visibility = View.VISIBLE
        bar.progress = 0
        cancelBtn.visibility = View.VISIBLE
        status.text = "Drawing your cartoon... keep the app open."
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Thread {
            var error: String? = null
            var ok = false
            try {
                ok = CartoonVideoConverter(applicationContext).convert(src, out, style, keep, title, caption, { p ->
                    runOnUiThread { bar.progress = (p * 100).toInt(); status.text = "Drawing your cartoon... ${(p * 100).toInt()}%" }
                }, { stop || isFinishing })
            } catch (e: CartoonVideoConverter.Cancelled) {
                error = "Stopped."
            } catch (e: Throwable) {
                error = e.message ?: e.javaClass.simpleName
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                working = false
                go.isEnabled = true
                bar.visibility = View.GONE
                cancelBtn.visibility = View.GONE
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (ok && out.exists()) {
                    status.text = "Done! Your cartoon video is ready."
                    showResult(out)
                } else {
                    status.text = if (error == "Stopped.") "Stopped." else
                        "Sorry, this video could not be converted on this phone." + (error?.let { "\n($it)" } ?: "") +
                            "\nTry a shorter video, or one recorded with your phone camera."
                    out.delete()
                }
            }
        }.start()
    }

    private fun showResult(file: File) {
        resultBox.removeAllViews()
        resultBox.addView(Ui.heading(this, file.nameWithoutExtension))
        val vw = (resources.displayMetrics.widthPixels * 0.8f).toInt()
        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(vw, vw).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }
        val video = VideoView(this)
        frame.addView(video, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        resultBox.addView(frame)
        val mc = MediaController(this)
        mc.setAnchorView(video)
        video.setMediaController(mc)
        video.setVideoURI(Uri.fromFile(file))
        video.setOnPreparedListener { mp ->
            // keep the video's shape inside the square box
            val ratio = mp.videoWidth.toFloat() / maxOf(1, mp.videoHeight)
            video.layoutParams = FrameLayout.LayoutParams(
                if (ratio >= 1f) vw else (vw * ratio).toInt(), if (ratio >= 1f) (vw / ratio).toInt() else vw, Gravity.CENTER
            )
            video.start()
        }
        resultBox.addView(Ui.button(this, "Share (TikTok, Facebook, WhatsApp...)") {
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(share, "Share cartoon video"))
        })
        resultBox.addView(Ui.button(this, "Save to Gallery", outlined = true) {
            if (saveToGallery(file)) Toast.makeText(this, "Saved in Movies/DramaReels", Toast.LENGTH_LONG).show()
        })
        resultBox.addView(Ui.button(this, "Delete", outlined = true) {
            file.delete(); resultBox.removeAllViews(); showList()
        })
        showList(skip = file)
    }

    private fun showList(skip: File? = null) {
        val files = (outDir.listFiles { f -> f.extension == "mp4" } ?: emptyArray()).filter { it != skip }.sortedByDescending { it.lastModified() }
        if (files.isEmpty()) return
        resultBox.addView(Ui.heading(this, "My cartoon videos"))
        for (f in files.take(15)) {
            resultBox.addView(Ui.card(this, f.nameWithoutExtension, "%.1f MB".format(f.length() / 1048576.0), {
                resultBox.removeAllViews(); showResult(f)
            }))
        }
    }

    private fun saveToGallery(file: File): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/DramaReels")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: throw Exception("no gallery")
            contentResolver.openOutputStream(uri)?.use { o -> file.inputStream().use { it.copyTo(o) } }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
            true
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "DramaReels").apply { mkdirs() }
            file.copyTo(File(dir, file.name), overwrite = true)
            android.media.MediaScannerConnection.scanFile(this, arrayOf(File(dir, file.name).absolutePath), arrayOf("video/mp4"), null)
            true
        }
    } catch (e: Exception) {
        Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
        false
    }

    override fun onDestroy() {
        stop = true
        super.onDestroy()
    }

    companion object { private const val PICK = 41 }
}
