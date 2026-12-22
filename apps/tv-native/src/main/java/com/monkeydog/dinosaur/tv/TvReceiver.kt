package com.monkeydog.dinosaur.tv

import android.os.Build
import android.media.AudioManager
import android.view.KeyEvent
import com.monkeydog.dinosaur.android.Account
import com.monkeydog.dinosaur.android.json
import org.json.JSONObject
import java.util.concurrent.Executors

@androidx.media3.common.util.UnstableApi
internal class TvReceiver(private val activity: TvActivity, private val session: () -> Account?) {
    private val sound by lazy { activity.getSystemService(AudioManager::class.java) }
    private val music = AudioManager.STREAM_MUSIC
    private var restricted = false
    private val worker = Executors.newSingleThreadExecutor()
    private val poll = Runnable { exchange() }
    private var generation = 0
    private var pending = java.lang.ref.WeakReference<TvPlayback>(null)
    private var ack = ""

    fun start() = schedule(300)
    fun stop() {
        generation++
        activity.main.removeCallbacks(poll)
    }
    fun close() = worker.shutdownNow()

    private fun schedule(delay: Long) {
        activity.main.removeCallbacks(poll)
        if (activity.started) activity.main.postDelayed(poll, delay)
    }

    private fun exchange() {
        val account = session() ?: return schedule(1000)
        val stamp = generation
        val player = activity.player
        val state = player?.snapshot() ?: JSONObject()
        state.put("name", Build.MODEL.take(60))
        runCatching {
            val max = sound.getStreamMaxVolume(music)
            if (max > 0) state.put("volume", (sound.getStreamVolume(music) * 100 + max / 2) / max)
            state.put("muted", sound.isStreamMute(music))
            state.put("fixed_volume", restricted || sound.isVolumeFixed)
        }
        if (player != null && player === pending.get() && state.optBoolean("playing")) state.put("ack", ack)
        worker.execute {
            val result = runCatching { account.api.request("/api/remote/poll", "POST", state) }
            activity.main.post {
                if (stamp != generation || !activity.started) return@post
                val cmd = result.getOrNull()?.optJSONObject("command")
                if (cmd != null && session()?.token == account.token) apply(account, cmd)
                schedule(if (result.isFailure) 3000 else if (cmd != null) 150 else 1000)
            }
        }
    }

    private fun apply(account: Account, cmd: JSONObject) = with(activity) {
        val kind = cmd.getString("kind")
        val target = cmd.optLong("media")
        val currentPlayer = player
        if (kind != "open" && target != 0L && currentPlayer?.id != target) return@with
        when (kind) {
            "open" -> {
                if (currentPlayer != null) back()
                val fresh = TvPlayback(activity, account.api)
                pending = java.lang.ref.WeakReference(fresh)
                ack = cmd.getString("id")
                fresh.show(target, cmd)
            }
            "pause" -> currentPlayer?.pause()
            "play" -> currentPlayer?.media?.play()
            "seek" -> currentPlayer?.seekTo(cmd.optLong("position"))
            "next" -> currentPlayer?.next()
            "audio", "subtitle", "quality", "speed" -> currentPlayer?.options?.remote(cmd)
            "back" -> if (currentPlayer != null || current != null) onBackPressed()
            "home" -> TvCatalog(activity, account).home()
            "volume_up", "volume_down", "mute", "unmute" -> {
                val direction = when (kind) {
                    "volume_up" -> AudioManager.ADJUST_RAISE
                    "volume_down" -> AudioManager.ADJUST_LOWER
                    "mute" -> AudioManager.ADJUST_MUTE
                    else -> AudioManager.ADJUST_UNMUTE
                }
                try {
                    sound.adjustStreamVolume(music, direction, AudioManager.FLAG_SHOW_UI)
                } catch (_: SecurityException) {
                    restricted = true
                }
            }
            else -> {
                val key = when (kind) {
                    "up" -> KeyEvent.KEYCODE_DPAD_UP
                    "down" -> KeyEvent.KEYCODE_DPAD_DOWN
                    "left" -> KeyEvent.KEYCODE_DPAD_LEFT
                    "right" -> KeyEvent.KEYCODE_DPAD_RIGHT
                    else -> KeyEvent.KEYCODE_DPAD_CENTER
                }
                dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
                dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            }
        }
        if (player !== pending.get()) pending.clear()
    }
}

@androidx.media3.common.util.UnstableApi
private fun TvPlayback.snapshot(): JSONObject {
    val item = info.optJSONObject("item")
    val title = listOfNotNull(item?.optString("series_title"), item?.optString("title"))
        .filter { it.isNotBlank() }.joinToString(" · ")
    val policy = options.policy()
    return json("media" to id, "title" to title.take(400), "position" to position().coerceAtLeast(0),
        "duration" to duration, "playing" to (media?.isPlaying == true), "next" to next,
        "series" to item?.optLong("series_id"), "speed" to options.speed, "quality" to policy.quality,
        "burn" to (policy.subtitle != null), "audio" to policy.audio, "subtitle" to options.subtitle)
}
