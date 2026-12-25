package com.monkeydog.dinosaur.tv

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView

internal class TvSubtitleView(context: Context) : TextView(context) {
    val style = com.monkeydog.dinosaur.android.CaptionStyle(context)
    fun refreshStyle() {
        style.applyTo(this)
        preview(small)
    }

    private var scale = 0
    private var small = false

    fun preview(value: Boolean) {
        small = value
        val percent = scale
        scale = 0
        setScalePercent(percent)
    }

    init {
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        style.applyTo(this)
        setShadowLayer(context.dp(3).toFloat(), 1f, 2f, Color.BLACK)
        setScalePercent(200)
    }

    fun setScalePercent(percent: Int) {
        if (percent !in 75..250 || percent == scale) return
        scale = percent
        val size = (if (small) 10f else 23f) * percent / 100 * style.scale
        if (Build.VERSION.SDK_INT >= 26) {
            // Keep unusually long multiline cues inside the space above the controls.
            val maxPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, resources.displayMetrics).toInt().coerceAtLeast(3)
            setAutoSizeTextTypeUniformWithConfiguration(maxPx / 3, maxPx, 1, TypedValue.COMPLEX_UNIT_PX)
        } else {
            textSize = size
        }
    }
}
