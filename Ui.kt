package com.lontum.dramareels

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import com.google.android.material.button.MaterialButton

object Ui {
    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    /** Returns (scrollRoot, column) — add views to the column, set scrollRoot as content view. */
    fun page(ctx: Context): Pair<ScrollView, LinearLayout> {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(ctx, 18)
            setPadding(p, p, p, p * 2)
        }
        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        return scroll to col
    }

    fun title(ctx: Context, text: String) = TextView(ctx).apply {
        this.text = text
        textSize = 24f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.WHITE)
        setPadding(0, 0, 0, dp(ctx, 6))
    }

    fun heading(ctx: Context, text: String) = TextView(ctx).apply {
        this.text = text
        textSize = 17f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.parseColor("#FFC93C"))
        setPadding(0, dp(ctx, 18), 0, dp(ctx, 6))
    }

    fun text(ctx: Context, text: String, size: Float = 15f) = TextView(ctx).apply {
        this.text = text
        textSize = size
        setTextColor(Color.parseColor("#DDD6E8"))
        setPadding(0, dp(ctx, 2), 0, dp(ctx, 2))
    }

    fun button(ctx: Context, text: String, outlined: Boolean = false, onClick: () -> Unit): MaterialButton {
        val b = if (outlined)
            MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        else MaterialButton(ctx)
        b.text = text
        b.isAllCaps = false
        b.textSize = 16f
        b.setOnClickListener { onClick() }
        b.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(ctx, 6) }
        return b
    }

    fun input(ctx: Context, hint: String, value: String = "", multiLine: Boolean = false) = EditText(ctx).apply {
        this.hint = hint
        setText(value)
        setTextColor(Color.WHITE)
        setHintTextColor(Color.parseColor("#8A8296"))
        inputType = if (multiLine)
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        else InputType.TYPE_CLASS_TEXT
        if (multiLine) { minLines = 3; gravity = Gravity.TOP or Gravity.START }
    }

    fun spinner(ctx: Context, items: List<String>, selected: Int = 0) = Spinner(ctx).apply {
        adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, items)
        setSelection(selected.coerceIn(0, items.size - 1))
    }

    /** A rounded tappable card with a title and a subtitle. */
    fun card(ctx: Context, title: String, sub: String, onClick: () -> Unit, onLong: (() -> Unit)? = null): View {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(ctx, 14)
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 14).toFloat()
                setColor(Color.parseColor("#251D33"))
                setStroke(dp(ctx, 1), Color.parseColor("#3A2E4D"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
            isClickable = true
            setOnClickListener { onClick() }
            if (onLong != null) setOnLongClickListener { onLong(); true }
        }
        box.addView(TextView(ctx).apply {
            text = title; textSize = 17f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD)
        })
        if (sub.isNotBlank()) box.addView(TextView(ctx).apply {
            text = sub; textSize = 14f; setTextColor(Color.parseColor("#BDB4CC"))
        })
        return box
    }
}
