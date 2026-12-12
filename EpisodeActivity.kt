package com.lontum.dramareels

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

class EpisodeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = Store.load(this, intent.getStringExtra("id") ?: "") ?: run { finish(); return }
        val ep = s.episodes.firstOrNull { it.number == intent.getIntExtra("ep", -1) } ?: run { finish(); return }
        val file = File(ep.videoPath)
        supportActionBar?.title = "${s.title} • Ep ${ep.number}"

        val (root, col) = Ui.page(this)
        setContentView(root)
        col.addView(Ui.title(this, "Ep ${ep.number}: ${ep.title}"))

        // 9:16 player
        val vw = (resources.displayMetrics.widthPixels * 0.62f).toInt()
        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(vw, vw * 16 / 9).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = Ui.dp(this@EpisodeActivity, 8) }
        }
        val video = VideoView(this)
        frame.addView(video, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        col.addView(frame)
        val mc = MediaController(this)
        mc.setAnchorView(video)
        video.setMediaController(mc)
        video.setVideoURI(Uri.fromFile(file))
        video.setOnPreparedListener { it.isLooping = false; video.start() }

        col.addView(Ui.heading(this, "Post helper"))
        col.addView(Ui.text(this, "Caption and hashtags (edit if you like):", 13f))
        val caption = Ui.input(this, "Caption", "${ep.caption}\n\n${ep.hashtags}".trim(), multiLine = true)
        col.addView(caption)

        col.addView(Ui.button(this, "Copy caption") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("caption", caption.text.toString()))
            Toast.makeText(this, "Caption copied", Toast.LENGTH_SHORT).show()
        })
        col.addView(Ui.button(this, "Share video (TikTok, Facebook, WhatsApp...)") {
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption.text.toString())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            // copy caption too, because some apps ignore the text
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("caption", caption.text.toString()))
            startActivity(Intent.createChooser(share, "Post Episode ${ep.number}"))
        })
        col.addView(Ui.button(this, "Save to Gallery", outlined = true) {
            val ok = saveToGallery(file)
            if (ok) Toast.makeText(this, "Saved in Movies/DramaReels", Toast.LENGTH_LONG).show()
        })

        col.addView(Ui.heading(this, "Posting tips"))
        col.addView(Ui.text(this,
            "• Turn on the \"AI-generated\" label when you post (TikTok and Facebook ask for it).\n" +
            "• Post episodes in order and write \"Part ${ep.number}\" in the title.\n" +
            "• Pin a comment: \"Part ${ep.number + 1} drops tomorrow — follow!\"\n" +
            "• Post at the same time every day so followers come back.\n" +
            "• You can add trending music in CapCut before posting.", 14f))
    }

    private fun saveToGallery(file: File): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/DramaReels")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
                contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
                true
            } else {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 7)
                    Toast.makeText(this, "Allow storage, then tap Save again", Toast.LENGTH_LONG).show()
                    return false
                }
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "DramaReels").apply { mkdirs() }
                val dest = File(dir, file.name)
                file.copyTo(dest, overwrite = true)
                MediaScannerConnection.scanFile(this, arrayOf(dest.absolutePath), arrayOf("video/mp4"), null)
                true
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
            false
        }
    }
}
