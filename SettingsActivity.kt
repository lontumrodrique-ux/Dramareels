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

        col.addView(Ui.heading(this, "Voices"))
        col.addView(Ui.text(this, "Natural voices act the words with feeling. They need internet and your free key above, and Google allows only a few videos a day for free. After that the phone's own voices are used.", 13f))
        val natural = SwitchMaterial(this).apply { text = "Natural actor voices"; isChecked = prefs.naturalVoices }
        col.addView(natural)
        val said = Ui.text(this, "", 13f)
        col.addView(Ui.button(this, "▶ Test the natural voice", outlined = true) {
            VoiceSample.play(this, key.text.toString().trim(), "Puck") { said.text = it }
        })
        col.addView(said)

        col.addView(Ui.heading(this, "Your channel"))
        col.addView(Ui.text(this, "Name on the main character's T-shirt (leave empty for none):", 13f))
        val shirt = Ui.input(this, "Lontum", prefs.shirtName)
        col.addView(shirt)
        col.addView(Ui.text(this, "Channel name on the laughing card at the end:", 13f))
        val channel = Ui.input(this, "Lontum Toons", prefs.channel)
        col.addView(channel)
        val card = SwitchMaterial(this).apply { text = "End with my laughing character"; isChecked = prefs.brandCard }
        col.addView(card)

        col.addView(Ui.heading(this, "Words on the video"))
        val banner = Ui.spinner(this, listOf("Title for the first seconds", "Title for the whole video", "No title"), prefs.titleMode)
        col.addView(banner)
        val caps = SwitchMaterial(this).apply { text = "Captions"; isChecked = prefs.captions }
        col.addView(caps)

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
            prefs.naturalVoices = natural.isChecked
            prefs.shirtName = shirt.text.toString()
            prefs.channel = channel.text.toString()
            prefs.brandCard = card.isChecked
            prefs.titleMode = banner.selectedItemPosition
            prefs.captions = caps.isChecked
            prefs.aiLabel = label.isChecked
            prefs.imageUrl = img.text.toString()
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
            finish()
        })
    }
}
