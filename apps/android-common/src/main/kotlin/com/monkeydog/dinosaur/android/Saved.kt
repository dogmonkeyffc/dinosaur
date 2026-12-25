package com.monkeydog.dinosaur.android

import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

private val savedWorker = Executors.newSingleThreadExecutor()

internal fun TextView.bindSaved(api: Api, kind: String, id: Long, list: String = "favorites", label: String = "收藏") {
    val path = "/api/me/$list/$kind/$id"
    var enabled: Boolean? = null
    var busy = false
    fun load(value: Boolean?) {
        if (busy) return
        busy = true
        savedWorker.execute {
            val result = runCatching {
                val response = if (value == null) api.request(path)
                    else api.request(path, "PUT", json("enabled" to value))
                response.getBoolean("enabled")
            }
            post {
                busy = false
                result.onSuccess {
                    enabled = it
                    text = if (it) "已$label" else label
                    isSelected = it
                }.onFailure {
                    if (value != null) Toast.makeText(context, "操作失败，请重试", Toast.LENGTH_SHORT).show()
                    else text = "重试$label"
                }
            }
        }
    }
    setOnClickListener { load(enabled?.not()) }
    load(null)
}

internal fun org.json.JSONObject.followLabel(): String {
    val episode = optJSONObject("resume") ?: return "已看完"
    val next = "S%02dE%02d".format(episode.optInt("season_number"), episode.optInt("episode_number"))
    val fresh = optInt("fresh")
    val updates = if (fresh > 0) " · 新增 $fresh 集" else ""
    return "$next · 未看 ${optInt("unseen")} 集$updates"
}
