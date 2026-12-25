package com.monkeydog.dinosaur.tv

import com.monkeydog.dinosaur.android.bindSaved
import android.app.AlertDialog
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.monkeydog.dinosaur.android.rows
import org.json.JSONObject

internal fun firstPlayable(data: JSONObject): Long? {
    val resume = data.optJSONObject("resume")?.optLong("id")
    val available = data.rows("seasons").sortedBy { it.optInt("number").takeIf { n -> n > 0 } ?: Int.MAX_VALUE }
        .flatMap { it.rows("episodes") }.filterNot { it.optBoolean("missing") }.map { it.getLong("id") }
    return resume?.takeIf { it in available } ?: available.firstOrNull()
}

@androidx.media3.common.util.UnstableApi
internal class TvSeriesPlayer(
    private val a: TvActivity, private val root: FrameLayout, data: JSONObject, private val client: com.monkeydog.dinosaur.android.Api,
) {
    private val seasons = data.rows("seasons")
    private val entries = seasons.flatMap { season ->
        season.rows("episodes").map { it.getLong("id") to (season to it) }
    }.toMap()
    private val item = data.getJSONObject("series")
    private val title = item.getString("title")
    private val grid = a.column()
    private val tabs = a.row()
    private val list = a.scroll(grid)
    private val currentLabel = a.label("", 16f, accent)
    private val toggle = a.control("播放") { a.player?.toggle() }
    private val body = a.column()
    private val gap = a.dp(20)
    private val height = a.resources.displayMetrics.heightPixels * 42 / 100
    private val width = height * 16 / 9
    private lateinit var controls: TvTransport
    private lateinit var switch: (Long) -> Unit
    private var selected: JSONObject? = null
    private var buttons = emptyMap<Long, TvEpisodeCard>()
    private var current = 0L
    var inline = true
        private set

    fun bind(transport: TvTransport, change: (Long) -> Unit) {
        controls = transport
        controls.series = this
        switch = change
        body.setPadding(gap, gap, gap, 0)
        val header = a.column().apply {
            setPadding(this@TvSeriesPlayer.width + gap, 0, 0, 0)
            addView(a.label(title, 24f, bold = true).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            currentLabel.maxLines = 1
            currentLabel.ellipsize = TextUtils.TruncateAt.END
            addView(currentLabel)
            val overview = item.optJSONObject("metadata")?.optString("overview").orEmpty()
            if (overview.isNotBlank()) addView(a.label(overview, 15f, muted).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, a.dp(6), 0, a.dp(6))
            })
            addView(a.row().apply {
                addControl(a.control("全屏", ::expand), true)
                addControl(toggle, true)
                addControl(a.control("收藏") {}.apply { bindSaved(client, "tv", item.getLong("id")) }, true)
                addControl(a.control("追剧") {}.apply { bindSaved(client, "tv", item.getLong("id"), "following", "追剧") }, true)
                if (overview.isNotBlank()) addControl(a.control("展开简介") {
                    AlertDialog.Builder(a).setTitle(title).setMessage(overview).setPositiveButton("关闭", null).show()
                }, true)
            })
        }
        body.addView(header, LinearLayout.LayoutParams(-1, height + a.dp(12)))
        if (seasons.size > 1) {
            seasons.forEach { season ->
                val number = season.getInt("number")
                tabs.addControl(a.control(if (number == 0) "特别篇" else "第 $number 季") {
                    render(season)
                }, true)
            }
            body.addView(HorizontalScrollView(a).apply { addView(tabs) })
        }
        body.addView(list, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = a.dp(8) })
        root.addView(body)
        root.addView(controls.root)
        preview()
    }

    private fun preview() {
        inline = true
        controls.root.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        controls.view.isFocusable = false
        controls.root.layoutParams = FrameLayout.LayoutParams(width, height, Gravity.START or Gravity.TOP).apply {
            leftMargin = gap
            topMargin = gap
        }
        controls.subtitle.preview(true)
        controls.floating(true)
        body.visibility = View.VISIBLE
    }

    fun handlesNavigation(code: Int) = inline &&
        (code == KeyEvent.KEYCODE_ENTER || code in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER)

    fun expand() {
        if (!inline) return
        inline = false
        body.visibility = View.GONE
        controls.root.layoutParams = FrameLayout.LayoutParams(-1, -1)
        controls.root.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        controls.view.isFocusable = true
        controls.subtitle.preview(false)
        controls.view.requestFocus()
        controls.reveal()
    }

    fun collapse(): Boolean {
        if (inline) return false
        preview()
        focusEpisode()
        return true
    }

    fun playing(value: Boolean, ended: Boolean) {
        toggle.text = if (ended) "重播" else if (value) "暂停" else "播放"
    }

    private fun render(season: JSONObject) {
        selected = season
        grid.removeAllViews()
        seasons.forEachIndexed { i, entry -> tabs.getChildAt(i)?.isSelected = entry === season }
        buttons = a.episodeGrid(grid, season.rows("episodes")) { id ->
            if (id == current) expand() else switch(id)
        }
        buttons[current]?.isSelected = true
        list.scrollTo(0, 0)
    }

    private fun focusEpisode() {
        val button = buttons[current] ?: return
        button.post {
            if (inline && buttons[current] === button) {
                button.requestFocus()
                val row = button.parent as View
                list.scrollTo(0, row.top - row.height)
            }
        }
    }

    fun progress(id: Long, time: Long, completed: Boolean) {
        val item = entries[id]?.second ?: return
        if (time <= 0 && !completed) return
        item.put("position", time / 1000.0).put("watched", completed)
        buttons[id]?.refresh()
    }

    fun select(id: Long) {
        if (id == current) return
        val follow = current == 0L || buttons[current]?.hasFocus() == true
        buttons[current]?.isSelected = false
        current = id
        val (season, episode) = entries[id] ?: return
        currentLabel.text = episode.optString("title")
        if (season !== selected) render(season)
        buttons[id]?.isSelected = true
        if (follow && inline) focusEpisode()
    }
}
