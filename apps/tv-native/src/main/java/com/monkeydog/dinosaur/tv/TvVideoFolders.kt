package com.monkeydog.dinosaur.tv

import android.widget.LinearLayout
import com.monkeydog.dinosaur.android.Api
import com.monkeydog.dinosaur.android.VideoFolder
import com.monkeydog.dinosaur.android.videoFolder
import org.json.JSONObject

internal class TvVideoFolders(private val activity: TvActivity, private val api: Api) {
    fun library(library: JSONObject) = show(library, "")

    fun play(page: TvPage, item: JSONObject) = with(activity) {
        val id = item.getLong("id")
        task(page, { api.videoFolder(item.getLong("library_id"), mediaId = id) }) { folder ->
            play(folder, id)
        }
    }

    private fun play(folder: VideoFolder, id: Long) {
        TvPlayback(activity, api, folder.videos.map { it.id }).show(id)
    }

    private fun show(library: JSONObject, path: String): Unit = with(activity) {
        val title = if (path.isEmpty()) library.getString("name") else path.substringAfterLast('/')
        val (page, content) = panelPage(title)
        val back = control("返回", ::back)
        val listing = column()
        content.addControl(back)
        content.addView(listing)
        page.focus = back
        show(page)

        fun load() {
            listing.removeAllViews()
            val status = label("正在加载", color = muted)
            listing.addView(status)
            task(page, { api.videoFolder(library.getLong("id"), path) }, {
                status.text = it.message ?: "无法加载目录"
                listing.addControl(control("重试", ::load))
            }) { render(library, listing, it, 1) }
        }
        load()
    }

    fun render(library: JSONObject, listing: LinearLayout, folder: VideoFolder, page: Int): Unit = with(activity) {
        listing.removeAllViews()
        if (folder.total == 0) listing.addView(label("此目录为空", color = muted))
        val first = (page - 1) * 24
        val items = (first until minOf(first + 24, folder.total)).map { index ->
            if (index < folder.folders.size) {
                JSONObject().put("title", folder.folders[index]).put("folder", true)
            } else {
                val video = folder.videos[index - folder.folders.size]
                JSONObject().put("title", video.name).put("id", video.id).put("poster_url", video.preview)
            }
        }
        tvGrid(listing, items, api) { item ->
            if (item.optBoolean("folder")) {
                val name = item.getString("title")
                show(library, if (folder.path.isEmpty()) name else "${folder.path}/$name")
            } else play(folder, item.getLong("id"))
        }
        val pages = (folder.total + 23) / 24
        if (pages > 1) listing.addView(row().apply {
            fun go(number: Int) {
                render(library, listing, folder, number)
                listing.getChildAt(0)?.focusSearch(android.view.View.FOCUS_FORWARD)?.requestFocus()
            }
            addControl(control("上一页") { go(page - 1) }.apply { isEnabled = page > 1 }, horizontal = true)
            addControl(control("下一页") { go(page + 1) }.apply { isEnabled = page < pages }, horizontal = true)
            addView(label("$page / $pages", color = muted))
        })
    }
}
