package com.monkeydog.dinosaur.tv

import com.monkeydog.dinosaur.android.Api
import com.monkeydog.dinosaur.android.Cue
import com.monkeydog.dinosaur.android.rows
import com.monkeydog.dinosaur.android.vttCues
import org.json.JSONObject

internal class TvCaptions(private val activity: TvActivity, private val api: Api, private val page: TvPage,
                          private val applyScale: (Int) -> Unit) {
    private var cues = emptyList<Cue>()
    private var segment = -1L
    private var request = 0

    private var nextCheck = 0L

    private fun refreshScale() {
        if (!activity.started || android.os.SystemClock.elapsedRealtime() < nextCheck) return
        nextCheck = Long.MAX_VALUE
        activity.task(page, {
            api.request("/api/playback/tv-subtitles").getInt("scale_percent")
        }, {
            nextCheck = android.os.SystemClock.elapsedRealtime() + 30000
        }) {
            nextCheck = android.os.SystemClock.elapsedRealtime() + 8000
            applyScale(it)
        }
    }

    fun reset() {
        request++
        cues = emptyList()
        segment = -1L
    }

    fun at(mediaId: Long, selected: Int?, info: JSONObject, milliseconds: Long): String {
        val track = info.rows("subtitles").firstOrNull {
            it.optInt("id") == selected && it.optString("delivery") != "burn"
        } ?: return ""
        val index = if (track.optString("kind") == "embedded") milliseconds / 60000 else 0L
        if (segment != index) {
            segment = index
            val load = ++request
            val path = "/api/playback/$mediaId/subtitles/${track.getInt("id")}?start=${index * 60}"
            activity.task(page, { vttCues(api.text(path)) }, {
                if (load == request) activity.message("字幕加载失败，请切换字幕或重试")
            }) { if (load == request) cues = it }
        }
        refreshScale()
        return cues.asSequence().filter { milliseconds >= it.start && milliseconds < it.end }.joinToString("\n") { it.text }
    }
}
