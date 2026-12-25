package com.monkeydog.dinosaur.android

import android.app.Activity
import android.app.AlertDialog

internal fun Activity.viewingStats(api: Api) {
    val dialog = AlertDialog.Builder(this).setTitle("观影统计").setMessage("加载中…")
        .setPositiveButton("关闭", null).show()
    Thread {
        val text = runCatching {
            api.request("/api/me/viewing-stats").rows("items").joinToString("\n\n") { item ->
                val seconds = item.getLong("seconds")
                val period = item.getString("period")
                val watched = "${item.getInt("finished")} / ${item.getInt("files")}"
                val duration = "${seconds / 3600} 小时 ${seconds / 60 % 60} 分钟"
                "$period · 看完 $watched\n估算 $duration · 最常看 ${item.getString("favorite")}"
            }.ifEmpty { "暂无播放进度" }
        }.getOrElse { "无法读取统计" }
        runOnUiThread { if (dialog.isShowing) dialog.setMessage(text) }
    }.start()
}
