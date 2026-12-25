package com.monkeydog.dinosaur.mobile

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import com.monkeydog.dinosaur.android.Account
import com.monkeydog.dinosaur.android.playback
import com.monkeydog.dinosaur.android.savePlaybackProgress
import org.json.JSONObject
import java.util.UUID

internal class Offline(context: Context, private val account: Account) {
    private val owner = UUID.nameUUIDFromBytes((account.origin + "/" + account.user.getLong("id")).toByteArray())
    private val data = context.getSharedPreferences("offline-$owner", Context.MODE_PRIVATE)
    private val downloads = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    fun enqueue(a: MainActivity, item: JSONObject) {
        val id = item.getLong("id")
        val key = "file-$id"
        if (data.contains(key)) {
            a.message("请在离线下载中查看")
            return
        }
        val title = listOf(item.optString("series_title"), item.getString("title"))
            .filter { it.isNotBlank() }.joinToString(" · ")
        val request = DownloadManager.Request(account.api.resource("/api/playback/$id/stream?mode=original"))
            .setTitle(title)
            .setAllowedOverMetered(false)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(a, null, "offline/${UUID.randomUUID()}.media")
        account.api.headers.forEach { (name, value) -> request.addRequestHeader(name, value) }
        runCatching {
            val entry = JSONObject().put("task", downloads.enqueue(request)).put("title", title)
            data.edit().putString(key, entry.toString()).apply()
            a.message("已加入下载，使用非计费网络")
        }.onFailure { a.message("无法启动下载") }
    }

    private fun task(id: Long) = JSONObject(data.getString("file-$id", "{}")!!).optLong("task")
    fun uri(id: Long) = downloads.getUriForDownloadedFile(task(id))
    fun position(id: Long) = data.getLong("position-$id", 0L)

    fun save(id: Long, position: Long, done: Boolean) {
        data.edit().putLong("position-$id", if (done) 0 else position)
            .putString("pending-$id", "${System.currentTimeMillis() / 1000}:$position:$done").apply()
    }

    fun sync() {
        for ((key, value) in data.all) {
            if (!key.startsWith("pending-")) continue
            val id = key.substringAfter('-').toLong()
            val (time, position, done) = value.toString().split(':')
            runCatching {
                val remote = account.api.playback(id).optJSONObject("progress")?.optLong("updated_at") ?: 0L
                if (remote <= time.toLong()) account.api.savePlaybackProgress(id, position.toLong() / 1000.0, done.toBoolean())
                if (data.getString(key, null) == value) data.edit().remove(key).apply()
            }.onFailure { return }
        }
    }

    private fun status(task: Long): String {
        downloads.query(DownloadManager.Query().setFilterById(task))?.use {
            if (!it.moveToFirst()) return "已失效"
            fun number(name: String) = it.getLong(it.getColumnIndexOrThrow(name))
            val size = number(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            return when (number(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_SUCCESSFUL -> "已下载"
                DownloadManager.STATUS_FAILED -> "下载失败"
                DownloadManager.STATUS_RUNNING -> if (size > 0)
                    "下载中 ${100 * number(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR) / size}%" else "下载中"
                else -> "等待下载"
            }
        }
        return "不可用"
    }

    fun show(a: MainActivity, close: () -> Unit): Unit = with(a) {
        page("离线下载", close)
        val files = data.all.filterKeys { it.startsWith("file-") }
        if (files.isEmpty()) label("暂无下载") else button("刷新") { show(a, close) }
        files.forEach { (key, value) ->
            val id = key.substringAfter('-').toLong()
            val entry = JSONObject(value.toString())
            val job = entry.getLong("task")
            val state = status(job)
            label(entry.getString("title") + " · " + state)
            if (state == "已下载") button("离线播放") {
                startActivity(Intent(a, OfflinePlayer::class.java).putExtra("media", id))
            }
            button("移除下载") {
                AlertDialog.Builder(a).setTitle("移除本地下载？").setNegativeButton("取消", null)
                    .setPositiveButton("移除") { _, _ ->
                        downloads.remove(job)
                        data.edit().remove(key).remove("position-$id").apply()
                        show(a, close)
                    }.show()
            }
        }
    }
}
