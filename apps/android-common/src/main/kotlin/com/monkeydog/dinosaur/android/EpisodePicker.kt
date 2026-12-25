package com.monkeydog.dinosaur.android

import android.app.Activity
import android.app.AlertDialog
import android.widget.ArrayAdapter
import android.widget.GridView
import android.widget.Toast
import org.json.JSONObject

internal fun Activity.pickEpisode(api: Api, item: JSONObject, choose: (Long) -> Unit) {
    val series = item.optLong("series_id")
    val current = item.optLong("id")
    if (series <= 0) return
    Thread {
        val result = runCatching {
            api.request("/api/series/$series").rows("seasons").flatMap { season ->
                season.rows("episodes").filterNot { it.optBoolean("missing") }.map { episode ->
                    val seasonNumber = season.optInt("number")
                    val number = episode.optInt("episode_number")
                    episode.getLong("id") to "S%02dE%02d".format(seasonNumber, number)
                }
            }
        }
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            val episodes = result.getOrNull().orEmpty()
            if (episodes.isEmpty()) {
                Toast.makeText(this, "无法读取剧集", Toast.LENGTH_SHORT).show()
                return@runOnUiThread
            }
            val grid = GridView(this).apply {
                numColumns = GridView.AUTO_FIT
                columnWidth = (128 * resources.displayMetrics.density).toInt()
                choiceMode = GridView.CHOICE_MODE_SINGLE
                adapter = ArrayAdapter(this@pickEpisode, android.R.layout.simple_list_item_activated_1,
                    episodes.map { it.second })
            }
            val dialog = AlertDialog.Builder(this).setTitle(item.optString("series_title"))
                .setNeutralButton("跳过片头片尾") { _, _ -> SkipTimes(this, api).edit(series) }
                .setView(grid).create()
            grid.setOnItemClickListener { _, _, index, _ ->
                dialog.dismiss()
                val id = episodes[index].first
                if (id != current) choose(id)
            }
            dialog.show()
            val index = episodes.indexOfFirst { it.first == current }
            grid.requestFocus()
            if (index >= 0) {
                grid.setItemChecked(index, true)
                grid.setSelection(index)
            }
        }
    }.start()
}
