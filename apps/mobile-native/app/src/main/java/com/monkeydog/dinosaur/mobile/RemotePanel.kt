package com.monkeydog.dinosaur.mobile

import android.app.AlertDialog
import android.app.Dialog
import android.view.Gravity
import android.view.View
import android.widget.*
import com.monkeydog.dinosaur.android.*
import org.json.JSONObject

@androidx.media3.common.util.UnstableApi
internal class RemotePanel(private val remote: PhoneRemote) {
    private val a = remote.activity
    private val dialog = Dialog(a, android.R.style.Theme_Material_NoActionBar)
    private val body = a.column()
    private val name = a.phoneText("", 17, PHONE_ACCENT, true)
    private val nowTitle = a.phoneText("", 22, bold = true)
    private val time = a.phoneText("", 14, PHONE_MUTED)
    private val seek = SeekBar(a)
    private var dragging = false
    private val playing get() = remote.state.optBoolean("playing")
    private val toggle = PlayerAction(a, PlayerIcon.PLAY, "播放") {
        remote.command(if (playing) "pause" else "play")
    }
    private val episode = a.phoneText("", 16, PHONE_MUTED)
    private val endTime = a.phoneText("", 14, PHONE_MUTED)
    private val volume = a.remoteStrip(
        "音量 −" to { remote.command("volume_down") },
        "静音" to { remote.command(if (remote.state.optBoolean("muted")) "unmute" else "mute") },
        "音量 +" to { remote.command("volume_up") },
    )
    private val handoff = a.phoneAction("在手机继续播放", { remote.takeBack() }, 17, PHONE_ACCENT, PHONE_SELECTED)
    private val transport = a.column()
    private val series = a.column()
    private var lastMedia = -1L

    fun show(closed: () -> Unit) = with(a) {
        body.setPadding(ui(18), ui(6), ui(18), ui(22))
        body.addView(phoneRow().apply {
            addView(PlayerAction(a, PlayerIcon.BACK, "收起") { dismiss() }.apply {
                rotation = 270f
            }, ui(54), ui(57))
            name.maxLines = 1
            name.ellipsize = android.text.TextUtils.TruncateAt.END
            addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            addView(remoteKey("断开控制") { remote.disconnect() }.apply { setTextColor(PHONE_MUTED) })
        })
        body.addWithGap(nowTitle, ui(18))
        body.addWithGap(episode, ui(6))
        body.addView(transport)
        val tint = android.content.res.ColorStateList.valueOf(PHONE_ACCENT)
        seek.thumbTintList = tint
        seek.progressTintList = tint
        seek.setPadding(ui(10), 0, ui(10), 0)
        seek.contentDescription = "电视播放进度"
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar) { dragging = true }
            override fun onStopTrackingTouch(bar: SeekBar) {
                dragging = false
                seekTo(bar.progress.toLong())
            }
            override fun onProgressChanged(bar: SeekBar, progress: Int, user: Boolean) {
                if (user) time.text = clock(progress.toLong())
            }
        })
        transport.addView(seek, LinearLayout.LayoutParams(-1, ui(48)))
        transport.addView(phoneRow().apply {
            addView(time, LinearLayout.LayoutParams(0, -2, 1f))
            addView(endTime)
        })
        transport.addWithGap(remoteTransport(toggle, ::skip), ui(4))
        transport.addWithGap(series, ui(16))
        series.addView(remoteStrip("上一集" to { episodes(-1) }, "选集" to { episodes(0) },
            "下一集" to { episodes(1) }))
        transport.addWithGap(remoteStrip("字幕" to { tracks(true) }, "音轨" to { tracks(false) },
            "倍速" to { rates() }, "清晰度" to { quality() }), ui(10))
        body.addWithGap(volume, ui(10))
        body.addWithGap(View(a).apply { setBackgroundColor(PHONE_BORDER) }, ui(22), -1, ui(1))
        body.addView(phoneRow().apply {
            addView(remoteKey("电视返回") { remote.command("back") }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(remoteKey("电视主页") { remote.command("home") }, LinearLayout.LayoutParams(0, -2, 1f))
        })
        body.addView(remotePad { remote.command(it) })
        body.addWithGap(handoff, ui(18))
        dialog.setContentView(ScrollView(a).apply {
            setBackgroundColor(PHONE_BG)
            fitsSystemWindows = true
            addView(body)
        })
        dialog.setOnDismissListener { closed() }
        dialog.show()
        update()
    }

    fun dismiss() = dialog.dismiss()

    fun update() {
        val s = remote.state
        name.text = s.optString("name") + " · " + s.optString("id").takeLast(5)
        val title = s.optString("title").ifBlank { "电视未播放" }
        nowTitle.text = title.substringBefore(" · ").trimEnd('：', ':')
        episode.text = title.substringAfter(" · ", "")
        episode.visibility = if (episode.text.isBlank()) View.GONE else View.VISIBLE
        transport.visibility = if (s.optLong("media") > 0) View.VISIBLE else View.GONE
        series.visibility = if (s.optLong("series") > 0) View.VISIBLE else View.GONE
        volume.visibility = if (s.isNull("volume")) View.GONE else View.VISIBLE
        val fixed = s.optBoolean("fixed_volume")
        val muted = s.optBoolean("muted")
        for (i in 0 until volume.childCount) volume.getChildAt(i).isEnabled = !fixed
        volume.alpha = if (fixed) 0.65f else 1f
        (volume.getChildAt(2) as TextView).apply {
            text = when {
                fixed -> "固定音量"
                muted -> "取消静音"
                else -> "静音 · ${s.optInt("volume")}%"
            }
            setTextColor(if (muted) PHONE_ACCENT else PHONE_TEXT)
        }
        handoff.visibility = transport.visibility
        if (playing) toggle.update(PlayerIcon.PAUSE, "暂停") else toggle.update(PlayerIcon.PLAY, "播放")
        if (lastMedia != s.optLong("media")) dragging = false
        lastMedia = s.optLong("media")
        if (!dragging) {
            seek.max = s.optInt("duration")
            seek.progress = s.optInt("position")
            time.text = clock(s.optLong("position"))
            endTime.text = clock(s.optLong("duration"))
        }
    }

    private fun skip(delta: Long) = seekTo(remote.state.optLong("position") + delta)
    private fun seekTo(pos: Long) = remote.command("seek", json("position" to pos.coerceIn(0, seek.max.toLong())))

    private fun pick(name: String, values: List<String>, choose: (Int) -> Unit) {
        if (!dialog.isShowing) return
        if (values.isEmpty()) return a.message("暂无可选项")
        val media = lastMedia
        AlertDialog.Builder(a).setTitle(name).setItems(values.toTypedArray()) { _, i ->
            if (lastMedia == media && dialog.isShowing) choose(i)
        }.show()
    }

    private fun rates() {
        val values = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0)
        pick("倍速", values.map { "$it×" }) { remote.command("speed", json("speed" to values[it])) }
    }

    private fun quality() {
        val values = listOf("auto", "original", "1080", "720", "480")
        pick("清晰度", listOf("自动", "原分辨率", "1080p", "720p", "480p")) {
            remote.command("quality", json("quality" to values[it]))
        }
    }

    private fun tracks(subtitles: Boolean) {
        val media = lastMedia
        val client = a.api
        a.task({ client.playback(media) }) { result ->
            if (lastMedia != media) return@task
            if (subtitles) {
                val tracks = result.rows("subtitles")
                pick("字幕", listOf("关闭字幕") + tracks.map { it.optString("label") }) {
                    remote.command("subtitle", json("subtitle" to tracks.getOrNull(it - 1)?.getInt("id")))
                }
            } else {
                val tracks = result.rows("audio_tracks")
                pick("音轨", tracks.map { it.optString("title").ifBlank {
                    it.optString("language") + " · " + it.optString("codec") + " #" + it.optInt("index")
                } }) { remote.command("audio", json("audio" to tracks[it].getInt("index"))) }
            }
        }
    }

    private fun episodes(delta: Int) {
        val id = remote.state.optLong("series")
        val media = lastMedia
        val client = a.api
        a.task({ client.request("/api/series/$id") }) { result ->
            if (lastMedia != media || !dialog.isShowing) return@task
            val episodes = result.rows("seasons").flatMap { it.rows("episodes") }.filterNot { it.optBoolean("missing") }
            val index = episodes.indexOfFirst { it.optLong("id") == media }
            fun open(i: Int) {
                val episode = episodes.getOrNull(i) ?: return a.message("没有更多分集")
                remote.cast(json("media" to episode.getLong("id"), "position" to 0))
            }
            if (delta == 0) pick("选集", episodes.map { it.optString("title") }, ::open)
            else if (index >= 0) open(index + delta)
        }
    }
}
