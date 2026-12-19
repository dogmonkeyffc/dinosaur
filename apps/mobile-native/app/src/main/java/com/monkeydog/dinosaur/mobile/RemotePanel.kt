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
    private val name = a.phoneText("", 20, PHONE_ACCENT, true)
    private val nowTitle = a.phoneText("", 23, bold = true)
    private val time = a.phoneText("", 14, PHONE_MUTED)
    private val seek = SeekBar(a)
    private var dragging = false
    private val playing get() = remote.state.optBoolean("playing")
    private val toggle = a.phoneAction("播放", { remote.command(if (playing) "pause" else "play") })
    private val transport = a.column()
    private val series = a.column()
    private var lastMedia = -1L

    private fun row(parent: LinearLayout, vararg actions: Pair<String, () -> Unit>) {
        val line = a.phoneRow()
        actions.forEach { (label, run) ->
            val button = if (label == "播放") toggle else a.phoneAction(label, run, 15)
            button.setPadding(a.ui(3), 0, a.ui(3), 0)
            line.addView(button, LinearLayout.LayoutParams(0, a.ui(50), 1f).apply { marginEnd = a.ui(5) })
        }
        parent.addWithGap(line, a.ui(10))
    }

    fun show(closed: () -> Unit) = with(a) {
        body.setPadding(ui(18), ui(20), ui(14), ui(30))
        body.addView(name)
        body.addWithGap(nowTitle, ui(20))
        body.addView(transport)
        transport.addView(time)
        seek.contentDescription = "电视播放进度"
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar) { dragging = true }
            override fun onStopTrackingTouch(bar: SeekBar) {
                dragging = false
                seekTo(bar.progress.toLong())
            }
            override fun onProgressChanged(bar: SeekBar, progress: Int, user: Boolean) {
                if (user) time.text = clock(progress.toLong()) + " / " + clock(bar.max.toLong())
            }
        })
        transport.addView(seek, LinearLayout.LayoutParams(-1, ui(48)))
        row(transport, "−10 秒" to { skip(-10000) }, "播放" to {}, "+10 秒" to { skip(10000) })
        transport.addView(series)
        row(series, "上一集" to { episodes(-1) }, "选集" to { episodes(0) }, "下一集" to { episodes(1) })
        row(transport, "字幕" to { tracks(true) }, "音轨" to { tracks(false) },
            "倍速" to { rates() }, "清晰度" to { quality() })
        row(transport, "在手机继续播放" to { remote.takeBack() })
        body.addWithGap(phoneText("遥控器", 18, bold = true), ui(24))
        row(body, "▲" to { remote.command("up") })
        row(body, "◀" to { remote.command("left") }, "确认" to { remote.command("ok") },
            "▶" to { remote.command("right") })
        row(body, "▼" to { remote.command("down") })
        row(body, "电视返回" to { remote.command("back") }, "电视主页" to { remote.command("home") })
        row(body, "收起" to { dismiss() }, "断开控制" to { remote.disconnect() })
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
        nowTitle.text = s.optString("title").ifBlank { "电视未播放" }
        transport.visibility = if (s.optLong("media") > 0) View.VISIBLE else View.GONE
        series.visibility = if (s.optLong("series") > 0) View.VISIBLE else View.GONE
        toggle.text = if (playing) "暂停" else "播放"
        if (lastMedia != s.optLong("media")) dragging = false
        lastMedia = s.optLong("media")
        if (!dragging) {
            seek.max = s.optInt("duration")
            seek.progress = s.optInt("position")
            time.text = clock(s.optLong("position")) + " / " + clock(s.optLong("duration"))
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
