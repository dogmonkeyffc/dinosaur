package com.monkeydog.dinosaur.mobile

import com.monkeydog.dinosaur.android.bindSaved
import android.graphics.Rect
import android.text.TextUtils
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.monkeydog.dinosaur.android.rows
import org.json.JSONObject

internal fun List<Long>.neighbor(id: Long, direction: Int): Long? {
    val index = indexOf(id)
    return if (index < 0) null else getOrNull(index + direction)
}

@androidx.media3.common.util.UnstableApi
internal fun MainActivity.showSeriesPlayer(data: JSONObject, title: String, back: () -> Unit) {
    val seasons = data.rows("seasons").filter { it.optInt("number", -1) >= 0 }
        .sortedBy { if (it.optInt("number") == 0) Int.MAX_VALUE else it.optInt("number") }
    val resumeId = data.optJSONObject("resume")?.optLong("id")
    val available = seasons.flatMap { season ->
        season.rows("episodes").filterNot { it.optBoolean("missing") }.map { season.getInt("number") to it }
    }
    val episode = available.firstOrNull { it.second.optLong("id") == resumeId } ?: available.firstOrNull()
    if (episode == null) {
        label("暂无可播放分集")
        return
    }
    playback?.release()
    val screen = PlaybackScreen(this, api, false, emptyList(), back)
    playback = screen
    screen.seriesHost = SeriesPlayer(this, screen, title, data, seasons, episode.first)
    screen.open(episode.second.getLong("id"))
}

@androidx.media3.common.util.UnstableApi
internal class SeriesPlayer(
    private val a: MainActivity, private val screen: PlaybackScreen, title: String,
    data: JSONObject, private val seasons: List<JSONObject>, initial: Int,
) {
    private var full = false
    private val video = FrameLayout(a)
    private val details = a.column()
    private val scroll = ScrollView(a)
    private val grid = a.column()
    private var season = initial
    private var current = 0L

    init {
        val page = a.column().apply {
            setBackgroundColor(PHONE_BG)
            addView(video)
            addView(details, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        details.setPadding(a.ui(16), 0, a.ui(16), 0)
        val heading = a.phoneRow()
        details.addView(heading)
        heading.addView(a.phoneText(title.trimEnd('：', ':'), 21, bold = true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = android.view.Gravity.CENTER_VERTICAL
            minimumHeight = a.ui(54)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        val seriesId = data.getJSONObject("series").getLong("id")
        heading.addView(a.phoneAction("收藏", {}).apply { bindSaved(a.api, "tv", seriesId) })
        heading.addView(a.phoneAction("追剧", {}).apply { bindSaved(a.api, "tv", seriesId, "following", "追剧") })
        heading.addView(a.phoneAction("下载", {
            val item = screen.info.optJSONObject("item")
            if (item != null && item.optLong("id") == screen.id) a.account?.let { Offline(a, it).enqueue(a, item) }
            else a.message("请等待分集加载")
        }))
        val overview = data.optJSONObject("series")?.optJSONObject("metadata")?.optString("overview").orEmpty()
        if (overview.isNotBlank()) description(overview)
        details.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        scroll.addView(grid)
        grid.setPadding(0, a.ui(8), 0, a.ui(36))
        renderGrid()
        page.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (!full) fit((r - l) * 9 / 16, (b - t) / 2)
        }
        resize(false)
        a.setContentView(a.playbackRoot { full }.apply { addView(page, FrameLayout.LayoutParams(-1, -1)) })
    }

    private fun description(value: String) {
        val text = a.phoneText(value, 16, PHONE_MUTED).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        val action = a.phoneText("展开", 15, PHONE_ACCENT, true).apply {
            gravity = android.view.Gravity.CENTER
            minimumWidth = a.ui(54)
            minimumHeight = a.ui(52)
        }
        val area = object : ScrollView(a) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val limit = (details.height.takeIf { it > 0 } ?: a.resources.displayMetrics.heightPixels) / 2
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST))
            }
        }
        area.addView(text)
        val row = a.phoneRow().apply {
            gravity = android.view.Gravity.TOP
            addView(area, LinearLayout.LayoutParams(0, -2, 1f))
            addView(action)
        }
        details.addView(row)
        var expanded = false
        val toggle = {
            expanded = !expanded
            text.maxLines = if (expanded) Int.MAX_VALUE else 2
            action.text = if (expanded) "收起" else "展开"
            area.scrollTo(0, 0)
        }
        action.onTap(toggle)
        text.onTap(toggle)
        text.post {
            val layout = text.layout ?: return@post
            if (layout.lineCount > 0 && layout.getEllipsisCount(layout.lineCount - 1) == 0) {
                action.visibility = View.GONE
                text.isClickable = false
                text.isFocusable = false
            }
        }
    }

    private fun renderGrid() {
        grid.removeAllViews()
        grid.addView(a.seriesEpisodes(seasons, season, {
            season = it
            scroll.scrollTo(0, 0)
            grid.post { highlight() }
        }) { item ->
            val id = item.getLong("id")
            if (id != current) screen.switchTo(id, null)
        })
    }

    private var active: View? = null
    private fun highlight() {
        active?.background = a.panel(PHONE_SURFACE, 12)
        active = grid.findViewWithTag<View>(current)
        active?.background = a.panel(PHONE_SELECTED, 12, PHONE_ACCENT)
    }

    fun frame(id: Long): FrameLayout {
        if (current != id) {
            val opening = current == 0L
            current = id
            val number = seasons.find { group -> group.rows("episodes").any { it.optLong("id") == id } }
                ?.optInt("number")
            if (number != null && season != number) {
                season = number
                renderGrid()
            }
            highlight()
            if (opening) scroll.post {
                val card = active ?: return@post
                val bounds = Rect()
                card.getDrawingRect(bounds)
                grid.offsetDescendantRectToMyCoords(card, bounds)
                if (bounds.bottom > scroll.height) scroll.scrollTo(0, bounds.centerY() - scroll.height / 2)
            }
        }
        video.removeAllViews()
        return video
    }

    private fun fit(widthHeight: Int, limit: Int) {
        val size = minOf(widthHeight, limit)
        if (video.layoutParams.height != size) video.layoutParams = LinearLayout.LayoutParams(-1, size)
    }

    fun resize(value: Boolean) {
        full = value
        details.visibility = if (full) View.GONE else View.VISIBLE
        val metrics = a.resources.displayMetrics
        if (full) video.layoutParams = LinearLayout.LayoutParams(-1, -1)
        else fit(metrics.widthPixels * 9 / 16, metrics.heightPixels / 2)
    }
}
