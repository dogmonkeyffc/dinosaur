package com.monkeydog.dinosaur.tv

import android.content.res.ColorStateList
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import org.json.JSONObject

internal fun TvActivity.cardPoster(item: JSONObject, image: ImageView) = FrameLayout(this).apply {
    val movie = item.has("duration")
    if (item.optBoolean("folder") || item.optString("poster_url").isBlank()) {
        image.scaleType = ImageView.ScaleType.CENTER
        image.setImageResource(if (item.optBoolean("folder")) R.drawable.ic_tv_folder else android.R.drawable.ic_media_play)
    }
    addView(image, FrameLayout.LayoutParams(-1, -1))
    fun badge(text: String, position: Int) {
        addView(label(text, 12f).apply {
            setBackgroundColor(0xe1223437.toInt())
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }, FrameLayout.LayoutParams(-2, -2, position))
    }
    when (item.optJSONObject("metadata")?.optString("status")) {
        "failed" -> badge("刮削失败", Gravity.TOP or Gravity.START)
        "needs_review" -> badge("待确认匹配", Gravity.TOP or Gravity.START)
    }
    if (movie) {
        val w = item.optInt("width")
        val h = item.optInt("height")
        val quality = when {
            w >= 3800 || h >= 2100 -> "4K"
            w >= 1900 || h >= 1000 -> "1080p"
            w >= 1260 || h >= 700 -> "720p"
            w > 0 -> "$w × $h"
            else -> "待识别"
        }
        badge(quality, Gravity.BOTTOM or Gravity.END)
        val length = item.optDouble("duration", 0.0)
        val position = item.optDouble("position", 0.0)
        if (item.optBoolean("watched")) badge("已看", Gravity.TOP or Gravity.END)
        else if (length > 0 && position > 0) {
            addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                progressTintList = ColorStateList.valueOf(accent)
                progress = (position * 100 / length).toInt().coerceIn(0, 100)
            }, FrameLayout.LayoutParams(-1, dp(6), Gravity.BOTTOM))
        }
    }
}

internal fun LinearLayout.cardDetails(item: JSONObject) {
    val series = item.has("episode_count")
    val parts = mutableListOf<String>()
    item.optInt("year").takeIf { it > 0 }?.let { parts.add(it.toString()) }
    if (series) {
        if (item.optLong("work_id") > 0) parts.add("${item.optInt("member_count")} 个篇章")
        parts.add("${item.optInt("season_count")} 季")
        parts.add("${item.optInt("episode_count")} 个文件")
    } else if (item.optInt("duration") > 0) {
        val seconds = item.optInt("duration")
        parts.add("%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60))
    }
    if (parts.isNotEmpty()) addView(context.label(parts.joinToString(" · "), 12f, muted))
    if (series) addView(context.label("已看 ${item.optInt("watched_count")} / ${item.optInt("episode_count")}", 12f, muted))
}
