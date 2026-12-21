package com.lontum.dramareels

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File

/** Watch, share, save or delete one finished cartoon video. */
class VideoActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val file = File(intent.getStringExtra("path") ?: "")
        if (!file.exists()) { finish(); return }
        val title = ComicMaker.titleOf(file)
        supportActionBar?.title = "My video"
        val (root, col) = Ui.page(this)
        setContentView(root)
        col.addView(Ui.title(this, title))

        val vw = (resources.displayMetrics.widthPixels * 0.66f).toInt()
        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(vw, vw * 16 / 9).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = Ui.dp(this@VideoActivity, 8) }
        }
        val video = VideoView(this)
        frame.addView(video, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        col.addView(frame)
        val mc = MediaController(this)
        mc.setAnchorView(video)
        video.setMediaController(mc)
        video.setVideoURI(Uri.fromFile(file))
        video.setOnPreparedListener { video.start() }

        val caption = "$title\n\n#funny #comedy #cartoon #animation #fyp #viral #cameroon #reels"
        col.addView(Ui.heading(this, "Post it"))
        col.addView(Ui.input(this, "Caption", caption, multiLine = true).also { box ->
            col.addView(Ui.button(this, "Copy caption and hashtags", outlined = true) {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("caption", box.text.toString()))
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
            })
        })
        col.addView(Ui.button(this, "Share (TikTok, Facebook, WhatsApp...)") {
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, "Share video"))
        })
        col.addView(Ui.button(this, "Save to Gallery", outlined = true) {
            if (saveToGallery(this, file)) Toast.makeText(this, "Saved in Movies/DramaReels", Toast.LENGTH_LONG).show()
        })
        col.addView(Ui.button(this, "Delete", outlined = true) {
            AlertDialog.Builder(this).setMessage("Delete this video?").setPositiveButton("Delete") { _, _ ->
                file.delete(); File(file.path.removeSuffix(".mp4") + ".json").delete(); finish()
            }.setNegativeButton("Cancel", null).show()
        })
    }

    companion object {
        fun saveToGallery(ctx: Context, file: File): Boolean = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/DramaReels")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: throw Exception("no gallery")
                ctx.contentResolver.openOutputStream(uri)?.use { o -> file.inputStream().use { it.copyTo(o) } }
                values.clear(); values.put(MediaStore.Video.Media.IS_PENDING, 0)
                ctx.contentResolver.update(uri, values, null, null)
                true
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "DramaReels").apply { mkdirs() }
                val dest = File(dir, file.name)
                file.copyTo(dest, overwrite = true)
                android.media.MediaScannerConnection.scanFile(ctx, arrayOf(dest.absolutePath), arrayOf("video/mp4"), null)
                true
            }
        } catch (e: Exception) {
            Toast.makeText(ctx, "Save failed: ${e.message}", Toast.LENGTH_LONG).show(); false
        }
    }
}
