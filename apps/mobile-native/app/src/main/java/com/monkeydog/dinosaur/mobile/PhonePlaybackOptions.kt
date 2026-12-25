package com.monkeydog.dinosaur.mobile

import com.monkeydog.dinosaur.android.StreamPolicy
import com.monkeydog.dinosaur.android.rows
import org.json.JSONObject
import com.monkeydog.dinosaur.android.CaptionStyle

internal class PhonePlaybackOptions(
    private val activity: MainActivity,
    private val refresh: (CaptionStyle) -> Unit,
    private val reopen: () -> Unit,
) {
    val style = CaptionStyle(activity)
    var mode = "auto"
        private set
    private var quality = "auto"
    private var audio: Int? = null
    var subtitle: Int? = null
        private set
    private var autoSubtitle = true
    private var explicitSubtitle = false
    private var remux = false
    private var recovered = false

    private var transferredBurn = false
    private fun burn(info: JSONObject) = (info.length() == 0 && transferredBurn) || info.rows("subtitles").any {
        it.optInt("id") == subtitle && it.optString("delivery") == "burn"
    }

    fun policy(info: JSONObject) = StreamPolicy(
        mode, quality, audio, subtitle.takeIf { burn(info) },
        autoSubtitle || (!explicitSubtitle && burn(info) && (remux || audio != null)), remux,
    )

    fun loaded(info: JSONObject, skipped: Boolean) {
        if (autoSubtitle || skipped) {
            subtitle = if (skipped || info.isNull("selected_subtitle")) null else info.getInt("selected_subtitle")
            if (!skipped) subtitle = style.preferred(info, subtitle)
            autoSubtitle = false
        }
    }

    fun transfer(target: JSONObject) {
        transferredBurn = target.optBoolean("burn")
        quality = target.optString("quality").ifBlank { "auto" }
        audio = if (target.isNull("audio")) null else target.optInt("audio")
        subtitle = if (target.isNull("subtitle")) null else target.optInt("subtitle")
        autoSubtitle = false
        explicitSubtitle = true
    }

    fun outgoing(info: JSONObject) = JSONObject().put("explicit", true)
        .put("burn", burn(info)).put("audio", audio).put("subtitle", subtitle).put("quality", quality)

    fun reset() {
        audio = null
        subtitle = null
        autoSubtitle = true
        explicitSubtitle = false
        remux = false
        if (recovered) mode = "auto"
        recovered = false
    }

    fun retryAudio() {
        remux = true
    }

    fun fallback() {
        recovered = true
        mode = "compatible"
    }

    fun settings(info: JSONObject, available: Boolean, rate: () -> Float, speed: (Float) -> Unit): List<PlayerSetting> {
        val tracks = info.rows("audio_tracks")
        val subtitles = info.rows("subtitles")
        return listOf(
            PlayerSetting(PlayerIcon.AUDIO, "音轨", available && tracks.isNotEmpty()) {
                val selected = audio ?: info.getJSONObject("plan").optInt("audio", -1).takeIf { it >= 0 }
                    ?: tracks.firstOrNull()?.optInt("index")
                tracks.map { track ->
                    val index = track.getInt("index")
                    val name = track.optString("title").ifBlank { track.optString("language").ifBlank { "音轨 $index" } }
                    PlayerOption(name, index == selected) {
                        if (index != selected) {
                            audio = index
                            if (mode == "original") mode = "auto"
                            reopen()
                        }
                    }
                }
            },
            PlayerSetting(PlayerIcon.SUBTITLE, "字幕", available && subtitles.isNotEmpty()) {
                listOf(PlayerOption("文本字幕设置", false) { style.edit(activity) { refresh(style) } },
                    PlayerOption("关闭字幕", subtitle == null) { changeSubtitle(null) }) +
                    subtitles.map { track ->
                        val key = track.getInt("id")
                        PlayerOption(track.optString("label"), subtitle == key) { changeSubtitle(key) }
                    }
            },
            PlayerSetting(PlayerIcon.MODE, "播放方式", available) {
                listOf("auto" to "自动选择", "original" to "原片直放", "compatible" to "兼容模式")
                    .map { (value, label) ->
                        PlayerOption(label, value == mode) {
                            mode = value
                            remux = false
                            recovered = false
                            if (mode == "original") {
                                audio = null
                                quality = "auto"
                                if (burn(info)) subtitle = null
                            }
                            reopen()
                        }
                    }
            },
            PlayerSetting(PlayerIcon.QUALITY, "分辨率", available) {
                qualityOptions(quality) {
                    quality = it
                    if (it != "auto" && it != "original" && mode == "original") mode = "auto"
                    reopen()
                }
            },
            PlayerSetting(PlayerIcon.RATE, "倍速", available) {
                speedOptions(rate(), speed)
            },
        )
    }
    private fun changeSubtitle(track: Int?) {
        subtitle = track
        explicitSubtitle = true
        autoSubtitle = false
        reopen()
    }
}
