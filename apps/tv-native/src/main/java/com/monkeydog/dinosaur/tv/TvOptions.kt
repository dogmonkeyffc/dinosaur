package com.monkeydog.dinosaur.tv

import com.monkeydog.dinosaur.android.rows
import org.json.JSONObject

private val languages = mapOf(
    "chi" to "中文", "zho" to "中文", "eng" to "英语", "jpn" to "日语",
    "fra" to "法语", "fre" to "法语", "kor" to "韩语", "yue" to "粤语",
)

private fun audioName(track: JSONObject): String {
    val lang = track.optString("language")
    val name = track.optString("title").ifBlank { languages[lang] ?: lang }
        .ifBlank { "音轨 ${track.getInt("index")}" }
    val channels = track.optInt("channels")
    return if (channels > 0) "$name · $channels 声道" else name
}

@androidx.media3.common.util.UnstableApi
internal class TvOptions(
    private val activity: TvActivity,
    private val controls: TvTransport,
    private val reopen: () -> Unit,
    private val captionsChanged: () -> Unit,
    private val setSpeed: (Float) -> Unit,
) {
    private var info = JSONObject()
    private var mode = "auto"
    private var quality = "auto"
    private var audio: Int? = null
    private var automatic = true
    private var explicitSubtitle = false
    private var remux = false
    private var recovered = false
    var subtitle: Int? = null
        private set
    var speed = 1f
        private set
    private val tracks get() = info.rows("subtitles")
    private val audioTracks get() = info.rows("audio_tracks")
    private val burn get() = tracks.any { it.optInt("id") == subtitle && it.optString("delivery") == "burn" }

    fun resetTracks() {
        audio = null
        subtitle = null
        automatic = true
        explicitSubtitle = false
        remux = false
        if (recovered) mode = "auto"
        recovered = false
    }

    fun policy() = TvStreamPolicy(
        mode, quality, audio, subtitle.takeIf { burn }, automatic, remux,
    )

    fun retryAudio() {
        remux = true
        if (burn && !explicitSubtitle) automatic = true
        activity.message("正在转换音频，保留原画")
    }

    fun fallback(): Boolean {
        if (mode == "compatible") return false
        recovered = true
        mode = "compatible"
        activity.message("正在切换到兼容模式")
        return true
    }

    fun loaded(result: JSONObject) {
        info = result
        if (automatic) {
            subtitle = if (result.isNull("selected_subtitle")) null else result.getInt("selected_subtitle")
            automatic = false
        }
    }

    fun bind() {
        val plan = info.getJSONObject("plan")
        val currentAudio = plan.optInt("audio", -1)
        val item = info.getJSONObject("item")
        val height = item.optInt("height")
        val width = item.optInt("width")
        val sizes = listOf(1080, 720, 480).filter { height == 0 || height >= it || width >= it * 16 / 9 }
        val qualities = listOf("auto", "original") + sizes.map { it.toString() }
        val rates = listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f)
        val modes = listOf("auto", "original", "compatible")
        val labels = listOf("自动选择", "原片直放", "兼容模式")
        controls.option("音轨", R.drawable.player_audio, audioTracks.isNotEmpty()) {
            val choices = audioTracks
            controls.pick("音轨", choices.map(::audioName), choices.indexOfFirst { it.optInt("index") == currentAudio }) {
                val index = choices[it].getInt("index")
                if (index != currentAudio) {
                    audio = index
                    if (burn && !explicitSubtitle) automatic = true
                    if (mode == "original") mode = "auto"
                    reopen()
                }
            }
        }
        controls.option("字幕", R.drawable.player_subtitle, tracks.isNotEmpty()) {
            val choices = tracks
            val selected = choices.indexOfFirst { it.optInt("id") == subtitle } + 1
            controls.pick("字幕", listOf("关闭字幕") + choices.map { it.getString("label") }, selected) {
                val wasBurn = burn
                subtitle = choices.getOrNull(it - 1)?.getInt("id")
                explicitSubtitle = true
                if (wasBurn || burn) reopen() else captionsChanged()
            }
        }
        controls.option("播放方式", R.drawable.player_mode) {
            controls.pick("播放方式", labels, modes.indexOf(mode)) {
                mode = modes[it]
                recovered = false
                remux = false
                if (mode == "original") {
                    audio = null
                    quality = "auto"
                    if (burn) subtitle = null
                }
                reopen()
            }
        }
        controls.option("分辨率", R.drawable.player_quality) {
            val names = listOf("自动", "原分辨率") + sizes.map { "${it}p" }
            controls.pick("分辨率", names, qualities.indexOf(quality)) {
                quality = qualities[it]
                if (it >= 2 && mode == "original") mode = "auto"
                reopen()
            }
        }
        val button = controls.option(rateText(speed)) {}
        button.contentDescription = "倍速"
        button.setOnClickListener {
            controls.pick("倍速", rates.map(::rateText), rates.indexOf(speed)) {
                speed = rates[it]
                setSpeed(speed)
                button.display(rateText(speed))
                button.contentDescription = "倍速 " + rateText(speed)
            }
        }
    }

    private fun rateText(value: Float) = value.toString().removeSuffix(".0") + "×"
}
