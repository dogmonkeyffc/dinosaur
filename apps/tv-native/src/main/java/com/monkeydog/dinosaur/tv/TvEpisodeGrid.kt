package com.monkeydog.dinosaur.tv

import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import org.json.JSONObject

internal fun TvActivity.episodeGrid(
    content: LinearLayout, episodes: List<JSONObject>, play: (Long) -> Unit,
): Map<Long, Button> {
    val columns = (resources.configuration.screenWidthDp / 180).coerceIn(3, 8)
    val buttons = linkedMapOf<Long, Button>()
    episodes.chunked(columns).forEach { items ->
        val line = row().apply { gravity = Gravity.TOP }
        items.forEach { episode ->
            val id = episode.getLong("id")
            val watched = if (episode.optBoolean("watched")) "✓ " else ""
            val button = control(watched + episode.getString("title")) { play(id) }.apply {
                minHeight = dp(64)
                maxLines = 3
            }
            buttons[id] = button
            line.addView(button, LinearLayout.LayoutParams(0, dp(80), 1f).apply {
                marginEnd = dp(10)
                bottomMargin = dp(12)
            })
        }
        repeat(columns - items.size) {
            line.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        }
        content.addView(line)
    }
    return buttons
}
