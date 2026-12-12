package com.lontum.dramareels

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.switchmaterial.SwitchMaterial

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val (root, col) = Ui.page(this)
        setContentView(root)

        col.addView(Ui.title(this, "Settings"))

        col.addView(Ui.heading(this, "Gemini API key (free)"))
        col.addView(Ui.text(this, "1. Tap the button below and sign in with Google.\n2. Tap \"Create API key\" and copy it.\n3. Paste it here and tap Save.", 14f))
        col.addView(Ui.button(this, "Get free key (Google AI Studio)", outlined = true) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
        })
        val key = Ui.input(this, "Paste key here", prefs.apiKey).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        }
        col.addView(key)

        col.addView(Ui.heading(this, "AI model"))
        col.addView(Ui.text(this, "Leave as it is unless Google changes model names.", 13f))
        val model = Ui.input(this, Prefs.DEFAULT_MODEL, prefs.model)
        col.addView(model)

        col.addView(Ui.heading(this, "Caption size"))
        val size = Ui.spinner(this, Options.captionSizes, prefs.captionSize)
        col.addView(size)

        val music = SwitchMaterial(this).apply { text = "Soft background music"; isChecked = prefs.music }
        col.addView(music)
        val label = SwitchMaterial(this).apply { text = "Show small \"AI-generated story\" label on video"; isChecked = prefs.aiLabel }
        col.addView(label)

        col.addView(Ui.heading(this, "Picture server (advanced)"))
        col.addView(Ui.text(this, "Free AI pictures come from Pollinations. Only change this if it stops working. Use {prompt} and {seed}.", 13f))
        val img = Ui.input(this, Prefs.DEFAULT_IMAGE_URL, prefs.imageUrl, multiLine = true)
        col.addView(img)
        col.addView(Ui.button(this, "Reset picture server", outlined = true) { img.setText(Prefs.DEFAULT_IMAGE_URL) })

        col.addView(Ui.button(this, "Save") {
            prefs.apiKey = key.text.toString()
            prefs.model = model.text.toString()
            prefs.captionSize = size.selectedItemPosition
            prefs.music = music.isChecked
            prefs.aiLabel = label.isChecked
            prefs.imageUrl = img.text.toString()
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
            finish()
        })
    }
}
