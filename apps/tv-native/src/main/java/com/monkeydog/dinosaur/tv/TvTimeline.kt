package com.monkeydog.dinosaur.tv

import android.graphics.Color
import android.widget.LinearLayout
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.TimeBar

@androidx.media3.common.util.UnstableApi
internal class TvTimeline(activity: TvActivity, private val postpone: () -> Unit) {
    private val elapsed = activity.label("", 15f)
    private val total = activity.label("", 15f, muted)
    private var duration = 0L
    private var position = 0L
    private var seek: ((Long) -> Unit)? = null
    var scrubbing = false
        private set
    val bar = DefaultTimeBar(activity).apply {
        contentDescription = "播放进度"
        setPlayedColor(accent)
        setBufferedColor(0x99ffffff.toInt())
        setUnplayedColor(0x44ffffff)
        setScrubberColor(Color.WHITE)
        setKeyTimeIncrement(10000)
        addListener(object : TimeBar.OnScrubListener {
            override fun onScrubStart(timeBar: TimeBar, value: Long) {
                scrubbing = true
                onScrubMove(timeBar, value)
            }

            override fun onScrubMove(timeBar: TimeBar, value: Long) {
                elapsed.text = clock(value)
                elapsed.setTextColor(accent)
                postpone()
            }

            override fun onScrubStop(timeBar: TimeBar, value: Long, canceled: Boolean) {
                scrubbing = false
                elapsed.setTextColor(Color.WHITE)
                elapsed.text = clock(if (canceled) position else value)
                postpone()
                if (!canceled) seek?.invoke(value)
            }
        })
    }
    val row = activity.row().apply {
        addView(elapsed)
        addView(bar, LinearLayout.LayoutParams(0, activity.dp(40), 1f).apply {
            marginStart = activity.dp(12)
            marginEnd = activity.dp(12)
        })
        addView(total)
    }

    fun bind(action: ((Long) -> Unit)?) {
        seek = action
        if (action == null) update(0, 0, 0)
    }

    fun update(time: Long, length: Long, buffered: Long) {
        position = time
        if (!scrubbing) elapsed.text = clock(time)
        if (duration != length || total.text.isEmpty()) {
            duration = length
            total.text = if (length > 0) clock(length) else "--:--"
            bar.setDuration(length)
            bar.isEnabled = length > 0
        }
        bar.setPosition(time)
        bar.setBufferedPosition(buffered)
    }

    private fun clock(value: Long): String {
        val s = value.coerceAtLeast(0) / 1000
        return if (duration >= 3600000 || s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
        else "%02d:%02d".format(s / 60, s % 60)
    }
}
