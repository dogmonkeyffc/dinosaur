package com.monkeydog.dinosaur.mobile

import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import com.monkeydog.dinosaur.android.*
import org.json.JSONObject
import java.util.concurrent.Executors

@androidx.media3.common.util.UnstableApi
internal class PhoneRemote(val activity: MainActivity) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val poll = Runnable { refresh() }
    private var active = false
    private var target = ""
    private var pending = ""
    private var deadline = 0L
    private var source: PlaybackScreen? = null
    private var panel: RemotePanel? = null
    private var mini: LinearLayout? = null
    private var busy = false
    private var generation = 0
    var state = JSONObject()
        private set

    fun start() {
        active = true
        schedule(0)
    }

    fun stop() {
        active = false
        main.removeCallbacks(poll)
    }

    fun release() {
        stop()
        disconnect()
        worker.shutdownNow()
    }

    fun disconnect() {
        generation++
        target = ""
        pending = ""
        busy = false
        source = null
        panel?.dismiss()
        state = JSONObject()
        mini?.visibility = View.GONE
        main.removeCallbacks(poll)
    }

    private fun schedule(delay: Long) {
        main.removeCallbacks(poll)
        if (active && target.isNotEmpty()) main.postDelayed(poll, delay)
    }

    private fun request(job: (Api) -> JSONObject, done: (JSONObject) -> Unit) {
        val account = activity.account ?: return
        val stamp = generation
        worker.execute {
            val result = runCatching { job(account.api) }
            main.post {
                if (generation != stamp || activity.account !== account || activity.isDestroyed) return@post
                result.fold(done) {
                    activity.message("电视连接失败，请重新选择")
                    disconnect()
                }
            }
        }
    }

    fun pick(media: Long = 0, position: Long = 0, local: PlaybackScreen? = null) {
        request({ it.request("/api/remote") }) { result ->
            if (!active) return@request
            val items = result.rows("items")
            if (items.isEmpty()) {
                activity.message("没有在线电视，请在电视上打开 Dinosaur")
                return@request
            }
            AlertDialog.Builder(activity).setTitle("选择电视")
                .setItems(items.map { it.optString("name") + " · " + it.getString("id").takeLast(5) }.toTypedArray()) { _, i ->
                    disconnect()
                    state = items[i]
                    target = state.getString("id")
                    if (local != null) {
                        if (activity.playback === local) cast(local.castState(), local)
                    } else if (media > 0) cast(json("media" to media, "position" to position))
                    else show()
                    schedule(0)
                }.show()
        }
    }

    fun cast(body: JSONObject, local: PlaybackScreen? = null) {
        if (busy || pending.isNotEmpty()) return
        busy = true
        source = local
        activity.message("正在连接电视")
        send(body.put("kind", "open")) {
            busy = false
            pending = it.getString("id")
            deadline = SystemClock.elapsedRealtime() + 18000
            schedule(250)
        }
    }

    private fun send(body: JSONObject, done: (JSONObject) -> Unit = {}) {
        val path = "/api/remote/$target"
        if (target.isEmpty()) return
        request({ it.request(path, "POST", body) }, done)
    }

    fun command(kind: String, body: JSONObject = JSONObject()) {
        if (kind in listOf("play","pause","next","seek","subtitle","audio","speed","quality")) {
            body.put("media", state.optLong("media"))
        }
        send(body.put("kind", kind))
    }

    private fun refresh() {
        if (!active || target.isEmpty()) return
        request({ it.request("/api/remote") }) { result ->
            val current = result.rows("items").find { it.getString("id") == target }
            if (current == null) {
                activity.message("电视已离线")
                disconnect()
                return@request
            }
            state = current
            if (pending.isNotEmpty()) {
                if (state.optString("ack") == pending && state.optBoolean("playing")) {
                    pending = ""
                    val local = source
                    source = null
                    if (local != null && activity.playback === local && local.id == state.optLong("media")) {
                        local.exit()
                    }
                    if (active && activity.playback == null) show()
                } else if (SystemClock.elapsedRealtime() >= deadline) {
                    pending = ""
                    source = null
                    activity.message("电视未确认播放，请检查电视")
                }
            }
            panel?.update()
            mini?.let { updateMini(it) }
            schedule(if (pending.isNotEmpty()) 600 else 1500)
        }
    }

    fun show() {
        if (panel != null) return
        val view = RemotePanel(this)
        panel = view
        view.show { panel = null }
    }

    fun miniBar(): LinearLayout = activity.phoneRow().also {
        mini = it
        updateMini(it)
    }

    private fun updateMini(row: LinearLayout) = with(activity) {
        row.removeAllViews()
        row.visibility = if (target.isEmpty()) View.GONE else View.VISIBLE
        if (target.isEmpty()) return@with
        val name = state.optString("title").ifBlank { state.optString("name") }
        val playing = state.optBoolean("playing")
        row.addView(phoneText("$name · " + clock(state.optLong("position")), 14, PHONE_ACCENT).apply {
            maxLines = 1
            setPadding(ui(16), 0, 0, 0)
            onTap { show() }
        }, LinearLayout.LayoutParams(0, ui(48), 1f))
        if (state.optLong("media") > 0) {
            row.addView(phoneAction(if (playing) "暂停" else "播放", { command(if (playing) "pause" else "play") }))
            if (state.optLong("next") > 0) row.addView(phoneAction("下一集", { command("next") }))
        }
    }

    fun takeBack() {
        val snapshot = state
        val media = snapshot.optLong("media")
        if (media <= 0 || activity.playback != null) return
        panel?.dismiss()
        val selected = target
        val screen = PlaybackScreen(activity, activity.api, true, emptyList()) { activity.catalog.show() }
        activity.playback = screen
        screen.receive(snapshot) {
            if (target == selected && state.optLong("media") == media) command("pause")
        }
    }
}

@androidx.media3.common.util.UnstableApi
internal fun PlaybackScreen.castState() = options.outgoing(info).put("media", id)
    .put("position", position()).put("speed", rate.toDouble())

@androidx.media3.common.util.UnstableApi
internal fun PlaybackScreen.receive(remote: JSONObject, ready: () -> Unit) {
    options.transfer(remote)
    rate = remote.optDouble("speed", 1.0).toFloat()
    received = ready
    open(remote.getLong("media"), remote.getLong("position"))
}
