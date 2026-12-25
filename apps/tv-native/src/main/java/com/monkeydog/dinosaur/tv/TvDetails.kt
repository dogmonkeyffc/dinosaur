package com.monkeydog.dinosaur.tv

import com.monkeydog.dinosaur.android.bindSaved
import android.widget.LinearLayout
import com.monkeydog.dinosaur.android.Api
import com.monkeydog.dinosaur.android.playback
import com.monkeydog.dinosaur.android.rows
import org.json.JSONObject

internal class TvDetails(private val activity: TvActivity, private val api: Api) {
    fun play(id: Long) {
        TvPlayback(activity, api).show(id)
    }

    fun movie(id: Long) = detail("/api/media/$id") { content, page, data ->
        val item = data.getJSONObject("item")
        heading(content, item)
        val label = if (item.optDouble("position", 0.0) > 0 && !item.optBoolean("watched")) "继续观看" else "播放"
        val play = activity.control(label) { play(id) }
        content.addControl(play)
        content.addControl(activity.control("收藏") {}.apply { bindSaved(api, item.optString("type", "movie"), id) })
        play.requestFocus()
        page.resume = {
            activity.task(page, { api.playback(id) }, {}) {
                play.text = if (it.optDouble("resume_position", 0.0) > 0) "继续观看" else "播放"
            }
        }
    }

    fun work(id: Long) = detail("/api/works/$id") { content, _, data ->
        heading(content, data.getJSONObject("work"))
        val members = data.rows("members")
        activity.tvGrid(content, members, api) { series(it.getLong("id")) }
        if (members.isEmpty()) content.addView(activity.label("暂无篇章", color = muted))
    }

    fun series(id: Long) = with(activity) {
        val root = android.widget.FrameLayout(activity)
        val status = label("正在加载", color = muted)
        root.addView(status, android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER))
        val page = TvPage(root)
        show(page)
        task(page, { api.request("/api/series/$id") }, { status.text = it.message ?: "无法加载详情" }) {
            val start = firstPlayable(it)
            if (start == null) status.text = "暂无可播放分集"
            else {
                root.removeAllViews()
                val series = TvSeriesPlayer(activity, root, it, api)
                TvPlayback(activity, api, series = series).show(start, existing = page)
            }
        }
    }

    private fun detail(path: String, render: (LinearLayout, TvPage, JSONObject) -> Unit) = with(activity) {
        val content = column().apply { setPadding(dp(48), dp(22), dp(48), dp(28)) }
        val page = TvPage(scroll(content))
        val toolbar = row()
        val back = control("返回", ::back)
        toolbar.addControl(back, horizontal = true)
        content.addView(toolbar)
        val status = label("正在加载", color = muted)
        content.addView(status)
        page.focus = back
        show(page)
        task(page, { api.request(path) }, { status.text = it.message ?: "无法加载详情" }) {
            content.removeView(status)
            render(content, page, it)
        }
    }

    private fun heading(content: LinearLayout, item: JSONObject) = with(activity) {
        content.addView(label(item.getString("title"), 31f, bold = true).apply { setPadding(0, dp(12), 0, dp(14)) })
        item.optJSONObject("metadata")?.optString("overview")?.takeIf(String::isNotBlank)?.let {
            content.addView(label(it, 17f, muted).apply { setPadding(0, 0, 0, dp(14)) })
        }
    }

}
