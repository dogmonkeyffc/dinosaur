package com.monkeydog.dinosaur.mobile

import com.monkeydog.dinosaur.android.followLabel
import com.monkeydog.dinosaur.android.Api
import com.monkeydog.dinosaur.android.rows

internal fun MainActivity.savedPage(api: Api, details: MediaDetails, list: String, title: String, close: () -> Unit) {
    page(title, close)
    task({ api.request("/api/me/$list").rows("items") }) { items ->
        if (items.isEmpty()) label("暂无内容")
        items.forEach { item ->
            val suffix = if (list == "following") " · " + item.followLabel() else ""
            button(item.getString("title") + suffix) {
                details.open(item, item.getString("type")) { savedPage(api, details, list, title, close) }
            }
        }
    }
}
