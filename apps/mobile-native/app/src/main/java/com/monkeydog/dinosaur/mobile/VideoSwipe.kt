package com.monkeydog.dinosaur.mobile

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs

internal fun Activity.videoSwipe(
    view: View, root: FrameLayout, levels: PlaybackLevels, fullscreen: () -> Boolean,
    videos: Boolean, switch: (Int) -> Unit,
) {
    val slop = ViewConfiguration.get(this).scaledTouchSlop
    val unit = resources.displayMetrics.density
    val pad = (12 * unit).toInt()
    val indicator = TextView(this).apply {
        visibility = View.GONE
        textSize = 17f
        setTextColor(Color.WHITE)
        setPadding(pad * 2, pad, pad * 2, pad)
        background = GradientDrawable().apply {
            cornerRadius = 16 * unit
            setColor(0xBB000000.toInt())
        }
    }
    val hide = Runnable { indicator.visibility = View.GONE }
    var x = 0f
    var y = 0f
    var active = false
    var vertical = false
    var start = 0f
    var mode = SwipeMode.NONE
    var full = false
    view.setOnTouchListener { v, event ->
        val dx = abs(event.x - x)
        val dy = y - event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x = event.x
                y = event.y
                full = fullscreen()
                mode = swipeMode(full, videos, x / v.width.coerceAtLeast(1))
                active = true
                vertical = false
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> active = false
            MotionEvent.ACTION_MOVE -> if (active && full == fullscreen()) {
                if (!vertical && maxOf(dx, abs(dy)) > slop) {
                    vertical = abs(dy) > dx * 1.4f
                    active = vertical
                    if (vertical && (mode == SwipeMode.BRIGHTNESS || mode == SwipeMode.VOLUME)) {
                        start = levels.current(mode)
                    }
                }
                if (vertical && (mode == SwipeMode.BRIGHTNESS || mode == SwipeMode.VOLUME)) {
                    if (indicator.parent == null) {
                        root.addView(indicator, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
                    }
                    indicator.text = levels.adjust(mode, swipeLevel(start, dy, v.height))
                    indicator.visibility = View.VISIBLE
                    indicator.removeCallbacks(hide)
                    indicator.postDelayed(hide, 850)
                }
            }
            MotionEvent.ACTION_UP -> if (active && full == fullscreen()) {
                active = false
                if (mode == SwipeMode.SWITCH && abs(dy) >= 64 * unit && abs(dy) > dx * 1.4f) {
                    switch(if (dy > 0) 1 else -1)
                } else if (!vertical && dx <= slop && abs(dy) <= slop) v.performClick()
            }
        }
        true
    }
}
