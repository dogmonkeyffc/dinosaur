package com.monkeydog.dinosaur.tv

import android.widget.Button
import android.widget.LinearLayout
import com.monkeydog.dinosaur.android.Account
import com.monkeydog.dinosaur.android.Api
import com.monkeydog.dinosaur.android.videoFolder
import com.monkeydog.dinosaur.android.continueWatching
import com.monkeydog.dinosaur.android.rows
import java.net.URLEncoder
import org.json.JSONObject

internal class TvCatalog(private val activity: TvActivity, private val account: Account) {
    private val api = account.api
    private val details = TvDetails(activity, api)
    private val videos = TvVideoFolders(activity, api)
    private val history = TvHistory(activity, api)
    private var kind = "movie"
    private var query = ""
    private var library = 0L
    private var pageNumber = 1
    private var revision = 0
    private var selected = JSONObject()

    fun home() = with(activity) {
        val links = column()
        val body = column().apply { setPadding(dp(24), dp(20), dp(24), dp(20)) }
        val scroller = scroll(body)
        val nav = column().apply {
            setBackgroundColor(0xff172024.toInt())
            setPadding(dp(14), dp(18), dp(10), dp(14))
            addView(label("媒体库", 21f, accent, bold = true))
            addView(scroll(links), LinearLayout.LayoutParams(-1, 0, 1f))
        }
        val page = TvPage(row().apply {
            addView(nav, LinearLayout.LayoutParams(dp(180), -1))
            addView(scroller, LinearLayout.LayoutParams(0, -1, 1f))
        })
        val listings = column()
        val buttons = linkedMapOf<Long, Button>()
        val title = label("", 23f, bold = true).apply {
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        fun choose(item: JSONObject) {
            selected = item
            kind = item.getString("type")
            library = item.getLong("id")
            title.text = item.getString("name")
            pageNumber = 1
            query = ""
            buttons.forEach { (id, button) -> button.isSelected = id == library }
            scroller.scrollTo(0, 0)
            refresh(page, listings)
        }
        fun dashboard() {
            val request = ++revision
            library = 0L
            title.text = "首页"
            buttons.forEach { (id, button) -> button.isSelected = id == 0L }
            scroller.scrollTo(0, 0)
            listings.removeAllViews()
            page.resume = { if (library == 0L) dashboard() }
            dashboardRows(page, listings, api, details, videos) { request == revision }
        }
        fun load() {
            val request = ++revision
            task(page, { api.request("/api/libraries").rows("libraries") }, {
                if (request == revision) message(it.message ?: "无法加载媒体库")
            }) { items ->
                if (request != revision) return@task
                links.removeAllViews()
                buttons.clear()
                val homeButton = control("首页") { dashboard() }
                buttons[0L] = homeButton
                links.addControl(homeButton)
                items.forEach { item ->
                    val id = item.getLong("id")
                    val button = control(item.getString("name")) { choose(item) }.apply {
                        isSingleLine = true
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }
                    buttons[id] = button
                    links.addControl(button)
                }
                val item = items.find { it.getLong("id") == library }
                if (item == null) {
                    dashboard()
                    page.focus = homeButton
                    homeButton.requestFocus()
                } else {
                    choose(item)
                    page.focus = buttons[library]
                    page.focus?.requestFocus()
                }
            }
        }
        body.addView(row().apply {
            addView(title, LinearLayout.LayoutParams(0, -2, 1f))
            addControl(control("搜索") {
                if (library == 0L) message("请先选择媒体库") else input("在当前媒体库中搜索", query) {
                    query = it.trim()
                    pageNumber = 1
                    refresh(page, listings)
                }
            }, true)
            addControl(control("刷新", ::load), true)
        })
        body.addView(listings)
        nav.addControl(control("追剧中心") { savedPage(api, details, "following", "追剧中心") })
        nav.addControl(control("我的收藏") { savedPage(api, details, "favorites", "我的收藏") })
        nav.addControl(control("观看记录", history::show))
        nav.addControl(control("检查更新") { com.monkeydog.dinosaur.android.Updates.check(activity, api) })
        nav.addControl(control("退出 " + account.user.getString("username")) { logout(page, account) })
        show(page, reset = true)
        load()
    }

    private fun refresh(page: TvPage, listing: LinearLayout): Unit = with(activity) {
        val request = ++revision
        val type = kind
        val number = pageNumber
        val folders = type == "video" && query.isBlank()
        val path = if (type == "tv") "series" else "media"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val filter = "&library_id=$library"
        val recent = query.isBlank() && number == 1
        page.resume = {}
        listing.removeAllViews()
        val status = label("正在加载", color = muted)
        listing.addView(status)
        if (folders) {
            val item = selected
            task(page, { api.videoFolder(item.getLong("id")) }, {
                if (request == revision) status.text = it.message ?: "无法加载目录"
            }) { if (request == revision) videos.render(item, listing, it, 1) }
            return@with
        }
        task(page, {
            val catalog = api.request("/api/$path?type=$type&page=$number&page_size=24&q=$encoded$filter")
            val resume = if (recent) runCatching { recent(type) }.getOrDefault(emptyList()) else emptyList()
            catalog to resume
        }, {
            if (request == revision) status.text = it.message ?: "无法加载片库"
        }) { (catalog, resume) ->
            if (request == revision) {
                listing.removeAllViews()
                val recentPane = column()
                listing.addView(recentPane)
                renderRecent(page, recentPane, resume, type)
                val first = render(page, listing, catalog, type) {
                    pageNumber = it
                    refresh(page, listing)
                }
                if (number > 1) first?.requestFocus()
                page.resume = {
                    if (recent && request == revision) task(page, { recent(type) }, {}) { updates ->
                        val focus = page.view.findFocus()?.tag as? RecentFocus
                        val replacement = renderRecent(page, recentPane, updates, type)[focus?.mediaId]
                        if (focus != null) (replacement ?: first ?: page.focus)?.requestFocus()
                    }
                }
            }
        }
    }

    private data class RecentFocus(val mediaId: Long)

    private fun recent(type: String) = api.continueWatching(type)

    private fun renderRecent(page: TvPage, pane: LinearLayout, media: List<JSONObject>, type: String) = with(activity) {
        val items = media.filter { library == 0L || it.optLong("library_id") == library }
        pane.removeAllViews()
        if (items.isNotEmpty()) {
            pane.addView(label("继续观看", 22f, bold = true).apply { setPadding(0, dp(14), 0, dp(10)) })
        }
        tvGrid(pane, items, api) {
            if (type == "video") videos.play(page, it) else details.play(it.getLong("id"))
        }.mapKeys { it.key.getLong("id") }
            .also { views -> views.forEach { (id, view) -> view.tag = RecentFocus(id) } }
    }

    private fun render(
        page: TvPage,
        listing: LinearLayout,
        catalog: JSONObject,
        type: String,
        go: (Int) -> Unit,
    ) = with(activity) {
        val items = catalog.rows("items")
        val title = if (query.isBlank()) "全部 · ${catalog.optInt("total")}" else "搜索：$query"
        listing.addView(label(title, 25f, bold = true).apply { setPadding(0, dp(14), 0, dp(10)) })
        if (items.isEmpty()) listing.addView(label("暂无媒体", color = muted))
        val views = tvGrid(listing, items, api) { item ->
            val id = item.getLong("id")
            val work = item.optLong("work_id")
            when {
                type == "video" -> videos.play(page, item)
                type != "tv" -> details.movie(id)
                work > 0 -> details.work(work)
                else -> details.series(id)
            }
        }
        val pages = ((catalog.optInt("total") + 23) / 24).coerceAtLeast(1)
        if (pages > 1) listing.addView(row().apply {
            addControl(control("上一页") { go(pageNumber - 1) }.apply { isEnabled = pageNumber > 1 }, horizontal = true)
            addControl(control("下一页") { go(pageNumber + 1) }.apply { isEnabled = pageNumber < pages }, horizontal = true)
            addView(label("$pageNumber / $pages", color = muted))
        })
        views.values.firstOrNull()
    }
}

internal fun TvActivity.tvGrid(
    container: LinearLayout,
    items: List<JSONObject>,
    api: Api,
    select: (JSONObject) -> Unit,
): Map<JSONObject, LinearLayout> {
    val columns = ((resources.configuration.screenWidthDp - 210) / 125).coerceIn(3, 8)
    val views = linkedMapOf<JSONObject, LinearLayout>()
    items.chunked(columns).forEach { chunk ->
        val line = row().apply { gravity = android.view.Gravity.TOP }
        chunk.forEach { item ->
            val card = artwork.tile(item, api) { select(item) }
            views[item] = card
            line.addView(card, LinearLayout.LayoutParams(0, -2, 1f).apply {
                rightMargin = dp(10)
                bottomMargin = dp(12)
            })
        }
        if (chunk.size < columns) line.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, (columns - chunk.size).toFloat()))
        container.addView(line)
    }
    return views
}
