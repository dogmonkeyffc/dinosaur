package com.monkeydog.dinosaur.mobile

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

internal fun MainActivity.remoteKey(label: String, action: () -> Unit) =
    phoneText(label, 16, PHONE_TEXT, true).apply {
        gravity = Gravity.CENTER
        minHeight = ui(57)
        onTap(action)
    }

internal fun MainActivity.remoteStrip(vararg items: Pair<String, () -> Unit>) = phoneRow().apply {
    background = panel(0xff202126.toInt(), 18)
    items.forEachIndexed { i, (label, action) ->
        if (i > 0) addView(View(context).apply { setBackgroundColor(PHONE_BORDER) }, ui(1), ui(18))
        addView(remoteKey(label, action), LinearLayout.LayoutParams(0, -2, 1f))
    }
}

internal fun MainActivity.remoteTransport(toggle: PlayerAction, skip: (Long) -> Unit) = phoneRow().apply {
    fun jump(delta: Long, label: String, icon: PlayerIcon) {
        val cell = phoneRow().apply {
            gravity = Gravity.CENTER
            contentDescription = label
            val image = android.widget.ImageView(context).apply { setImageResource(icon.drawable) }
            val seconds = phoneText("10", 16, PHONE_MUTED, true)
            if (delta < 0) addView(image)
            addView(seconds, LinearLayout.LayoutParams(-2, -2).apply { setMargins(ui(6), 0, ui(6), 0) })
            if (delta > 0) addView(image)
            onTap { skip(delta) }
        }
        addView(cell, LinearLayout.LayoutParams(0, ui(64), 1f))
    }
    jump(-10000, "后退 10 秒", PlayerIcon.BACKWARD)
    toggle.background = panel(PHONE_ACCENT, 42)
    toggle.setColorFilter(PHONE_BG)
    addView(toggle, ui(76), ui(76))
    jump(10000, "前进 10 秒", PlayerIcon.FORWARD)
}

internal fun MainActivity.remotePad(send: (String) -> Unit) = FrameLayout(this).apply {
    val size = ui(208)
    background = panel(0xff22242a.toInt(), 110, 0xff33363e.toInt())
    val center = Gravity.CENTER
    fun arrow(label: String, key: String, angle: Float, gravity: Int) {
        val button = PlayerAction(this@remotePad, PlayerIcon.BACK, label) { send(key) }
        button.rotation = angle
        button.setColorFilter(0xffccd4e3.toInt())
        addView(button, FrameLayout.LayoutParams(ui(68), ui(68), gravity))
    }
    arrow("上", "up", 90f, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
    arrow("下", "down", 270f, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
    arrow("左", "left", 0f, Gravity.START or Gravity.CENTER_VERTICAL)
    arrow("右", "right", 180f, Gravity.END or Gravity.CENTER_VERTICAL)
    val ok = remoteKey("确认") { send("ok") }.apply {
        background = panel(PHONE_SELECTED, 40)
        setTextColor(PHONE_ACCENT)
    }
    addView(ok, FrameLayout.LayoutParams(ui(72), ui(72), center))
    layoutParams = LinearLayout.LayoutParams(size, size).apply { this.gravity = center }
}
