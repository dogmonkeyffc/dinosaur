package com.monkeydog.dinosaur.tv

import android.widget.LinearLayout
import com.monkeydog.dinosaur.android.Api
import com.monkeydog.dinosaur.android.followLabel
import com.monkeydog.dinosaur.android.rows

internal fun TvActivity.dashboardRows(
    page: TvPage, body: LinearLayout, api: Api, details: TvDetails,
    videos: TvVideoFolders, current: () -> Boolean,
) {
    val sections = listOf(
        "继续观看" to "/api/playback/continue?type=all",
        "追剧中心" to "/api/me/following",
        "我的收藏" to "/api/me/favorites",
        "猜你喜欢" to "/api/me/recommendations",
        "电影" to "/api/media?page_size=6",
        "剧集" to "/api/series?page_size=6",
    )
    sections.forEachIndexed { index, (title, path) ->
        val pane = column()
        body.addView(pane)
        task(page, { api.request(path).rows("items").take(6) }, {
            if (current()) pane.addView(label("$title 加载失败"))
        }) { items ->
            if (!current() || items.isEmpty()) return@task
            pane.addView(label(title, 21f, accent, true).apply { setPadding(0, dp(12), 0, dp(10)) })
            val cards = tvGrid(pane, items, api) {
                val id = it.getLong("id")
                when {
                    it.optString("type") == "video" -> videos.play(page, it)
                    index == 0 -> details.play(id)
                    path.startsWith("/api/series") || it.optString("type") == "tv" -> details.series(id)
                    else -> details.movie(id)
                }
            }
            if (index == 1) cards.forEach { (item, card) ->
                card.addView(label(item.followLabel(), 13f, accent))
            }
        }
    }
}
