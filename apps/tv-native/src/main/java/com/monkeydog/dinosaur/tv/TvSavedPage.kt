package com.monkeydog.dinosaur.tv

import com.monkeydog.dinosaur.android.followLabel
import com.monkeydog.dinosaur.android.Api
import com.monkeydog.dinosaur.android.rows

internal fun TvActivity.savedPage(api: Api, details: TvDetails, list: String, title: String) {
    val body = column().apply { setPadding(dp(32), dp(20), dp(32), dp(20)) }
    val page = TvPage(scroll(body))
    fun load() {
        task(page, { api.request("/api/me/$list").rows("items") }) { items ->
            body.removeAllViews()
            body.addView(label(title, 24f, accent, true))
            if (items.isEmpty()) body.addView(label("暂无内容"))
            val cards = tvGrid(body, items, api) {
                if (it.optString("type") == "tv") details.series(it.getLong("id")) else details.movie(it.getLong("id"))
            }
            if (list == "following") cards.forEach { (item, card) ->
                card.addView(label(item.followLabel(), 13f, accent))
            }
            cards.values.firstOrNull()?.requestFocus()
        }
    }
    page.resume = ::load
    show(page)
    load()
}
