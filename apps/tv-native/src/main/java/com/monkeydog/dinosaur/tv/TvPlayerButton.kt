package com.monkeydog.dinosaur.tv

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout

internal class TvPlayerButton(
    context: Context,
    title: String,
    icon: Int?,
    action: () -> Unit,
) : LinearLayout(context) {
    private val image = ImageView(context)
    private val label = context.label("", 16f, bold = true)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        gravity = Gravity.CENTER
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), context.shape(0xff354c48.toInt(), true))
            addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
        }
        addView(image, LayoutParams(context.dp(25), context.dp(25)))
        addView(label)
        display(title, icon)
        setOnClickListener { action() }
    }

    fun display(title: String, icon: Int? = null) {
        contentDescription = title
        label.text = title
        label.visibility = if (icon == null) VISIBLE else GONE
        image.visibility = if (icon == null) GONE else VISIBLE
        if (icon != null) image.setImageResource(icon)
        image.scaleX = if (title == "上一个") -1f else 1f
    }
}
