package com.monkeydog.dinosaur.tv

import android.content.res.ColorStateList
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import org.json.JSONObject

internal class TvEpisodeCard(
    private val a: TvActivity, private val episode: JSONObject, play: (Long) -> Unit,
) : LinearLayout(a) {
    private val title = episode.getString("title")
    private val status = a.label("", 12f, muted)
    private val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal)
    private val missing = episode.optBoolean("missing")

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        background = a.focusSurface()
        setPadding(a.dp(12), 0, a.dp(12), 0)
        val number = episode.optInt("episode_number")
        val short = title.substringAfter(" · ", "")
        addView(a.label(if (number > 0 && short.isNotBlank()) "$number  $short" else title, 15f, bold = true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        status.maxLines = 1
        addView(status)
        bar.progressTintList = ColorStateList.valueOf(accent)
        bar.progressBackgroundTintList = ColorStateList.valueOf(0xff465451.toInt())
        bar.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(bar, LayoutParams(-1, a.dp(2)).apply { topMargin = a.dp(2) })
        if (!missing) {
            isFocusableInTouchMode = true
            isFocusable = true
            setOnClickListener { play(episode.getLong("id")) }
        }
        refresh()
    }

    fun refresh() {
        val position = episode.optDouble("position", 0.0)
        val duration = episode.optDouble("duration", 0.0)
        val watched = episode.optBoolean("watched")
        val partial = !missing && !watched && position > 0
        status.text = when {
            missing -> "文件不可用"
            watched -> "已看"
            partial -> "看到 " + clock(position.toInt())
            duration > 0 -> clock(duration.toInt())
            else -> ""
        }
        contentDescription = "$title，${status.text}"
        bar.visibility = if (partial && duration > 0) VISIBLE else INVISIBLE
        if (duration > 0) bar.progress = (position * 100 / duration).toInt().coerceIn(0, 100)
    }

    private fun clock(s: Int) = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
        else "%02d:%02d".format(s / 60, s % 60)
}

internal fun TvActivity.episodeGrid(
    content: LinearLayout, episodes: List<JSONObject>, play: (Long) -> Unit,
): Map<Long, TvEpisodeCard> {
    val columns = (resources.configuration.screenWidthDp / 148).coerceIn(3, 8)
    val buttons = linkedMapOf<Long, TvEpisodeCard>()
    episodes.chunked(columns).forEach { items ->
        val line = row()
        repeat(columns) { index ->
            val episode = items.getOrNull(index)
            val card = if (episode == null) View(this) else TvEpisodeCard(this, episode, play).also {
                buttons[episode.getLong("id")] = it
            }
            line.addView(card, LinearLayout.LayoutParams(0, dp(56), 1f).apply {
                if (index > 0) marginStart = dp(8)
                bottomMargin = dp(8)
            })
        }
        content.addView(line)
    }
    return buttons
}
