package com.monkeydog.dinosaur.mobile

import android.content.res.ColorStateList
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.monkeydog.dinosaur.android.rows
import org.json.JSONObject
import kotlin.math.roundToInt

private val episodeCode = Regex("S\\d+E\\d+(?:\\s*[-–]\\s*E?\\d+)?", RegexOption.IGNORE_CASE)

internal fun MainActivity.seriesEpisodes(
    seasons: List<JSONObject>, initial: Int?, select: (Int) -> Unit, play: (JSONObject) -> Unit,
) = column().apply {
    val byNumber = seasons.filter { it.optInt("number", -1) >= 0 }.associateBy { it.getInt("number") }
    val first = initial?.takeIf(byNumber::containsKey) ?: byNumber.keys.firstOrNull { it > 0 } ?: byNumber.keys.firstOrNull()
    if (first == null) {
        addView(phoneText("暂无分集", 16, PHONE_MUTED))
        return@apply
    }
    val tabs = byNumber.keys.map { number ->
        JSONObject().put("id", number).put("name", if (number == 0) "特别篇" else "第 $number 季")
    }
    fun render(number: Int) {
        select(number)
        removeAllViews()
        if (tabs.size > 1) addView(libraryTabs(tabs, number.toLong(), { render(it.toInt()) }))
        val columns = (resources.configuration.screenWidthDp / 120).coerceIn(2, 6)
        byNumber.getValue(number).rows("episodes").chunked(columns).forEach { episodes ->
            addWithGap(phoneRow().apply {
                gravity = Gravity.TOP
                episodes.forEach { item ->
                    addView(episodeRow(item) { play(item) }, LinearLayout.LayoutParams(0, -1, 1f).apply {
                        marginEnd = ui(8)
                    })
                }
                repeat(columns - episodes.size) {
                    addView(View(this@seriesEpisodes), LinearLayout.LayoutParams(0, -1, 1f))
                }
            }, ui(7))
        }
    }
    render(first)
}

internal fun MainActivity.episodeRow(item: JSONObject, play: () -> Unit) = column().apply {
    val sourceTitle = item.optString("title")
    val number = item.optInt("episode_number")
    val end = item.optInt("episode_end")
    val numberLabel = when {
        number <= 0 -> ""
        end > number -> "第 $number–$end 集"
        else -> "第 $number 集"
    }
    val generatedTitle = sourceTitle.isBlank() || episodeCode.matches(sourceTitle)
    val title = if (generatedTitle && numberLabel.isNotBlank()) numberLabel else sourceTitle.ifBlank { item.optString("filename") }
    val watched = item.optBoolean("watched")
    val missing = item.optBoolean("missing")
    val position = item.optDouble("position", 0.0)
    val duration = item.optDouble("duration", 0.0)
    val resume = !watched && !missing && position > 0
    val facts = listOfNotNull(
        numberLabel.takeIf { it.isNotBlank() && it != title },
        duration.takeIf { it.isFinite() && it > 0 }?.let { clock((it * 1000).toLong()) },
        when {
            missing -> "文件不可用"
            watched -> "已看"
            resume -> "看到 ${clock((position * 1000).toLong())}"
            else -> null
        },
    ).joinToString(" · ")

    tag = item.optLong("id")
    background = panel(PHONE_SURFACE, 12)
    clipToOutline = true
    minimumHeight = ui(62)
    val showProgress = resume && duration.isFinite() && duration > 0
    val barHeight = ui(3)
    val barGap = ui(3)
    val bottom = if (showProgress) ui(10) - barHeight - barGap else ui(10)
    setPadding(ui(10), ui(8), ui(10), bottom)
    val short = title.replace(Regex("^S[0-9]+E[0-9]+ *· *", RegexOption.IGNORE_CASE), "")
    addView(phoneText(if (short == title) title else "$number  $short", 16, bold = true).apply {
        maxLines = 1
        if (android.os.Build.VERSION.SDK_INT >= 28) isFallbackLineSpacing = false
        ellipsize = TextUtils.TruncateAt.END
    })
    val status = when {
        missing -> "文件不可用"
        watched -> "已看"
        resume -> "看到 " + clock((position * 1000).toLong())
        duration > 0 -> clock((duration * 1000).toLong())
        else -> numberLabel
    }
    addWithGap(phoneText(status, 13, if (resume) PHONE_ACCENT else PHONE_MUTED).apply {
        maxLines = 1
        if (android.os.Build.VERSION.SDK_INT >= 28) isFallbackLineSpacing = false
        ellipsize = TextUtils.TruncateAt.END
    }, ui(4))
    if (showProgress) {
        addWithGap(ProgressBar(this@episodeRow, null, android.R.attr.progressBarStyleHorizontal).apply {
            progress = (position / duration * 100).coerceIn(0.0, 100.0).roundToInt()
            progressTintList = ColorStateList.valueOf(PHONE_ACCENT)
            progressBackgroundTintList = ColorStateList.valueOf(0xff445b7c.toInt())
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, barGap, -1, barHeight)
    }
    contentDescription = listOf(title, facts).filter(String::isNotBlank).joinToString("，")
    if (missing) isEnabled = false else onTap(play)
}
