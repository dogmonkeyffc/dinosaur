package com.monkeydog.dinosaur.mobile

import com.monkeydog.dinosaur.android.*
import androidx.media3.common.C
import androidx.media3.common.Tracks
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import org.json.JSONObject

@androidx.media3.common.util.UnstableApi
internal class PlaybackScreen(
    private val activity: MainActivity, private val api: Api, private val startLandscape: Boolean,
    private val videos: List<Long>, private val close: () -> Unit,
) {
    internal var seriesHost: SeriesPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    internal var id = 0L
    private var next = 0L
    private val recovery = StreamRecovery()
    internal val options = PhonePlaybackOptions(activity, { style -> style.applyTo(caption); caption.textSize = 18f * style.scale }) {
        recovery.reset()
        open(id, position())
    }
    private var offset = 0L
    private var duration = 0L
    private var completed = false
    private val levels = PlaybackLevels(activity)
    private var fullscreen = startLandscape
    private val previousOrientation = activity.requestedOrientation
    internal var rate = 1f
    private var revision = 0
    internal var info = JSONObject()
    internal var received: (() -> Unit)? = null
    private val progress = PlaybackProgress(activity, api)
    private var chrome: PlaybackChrome? = null
    private lateinit var caption: TextView
    private val captions = PlaybackCaptions(activity, api)
    private val skips = SkipTimes(activity, api)
    private val tick = object : Runnable {
        override fun run() {
            val current = player ?: return
            val position = position()
            if (current.isPlaying) skips.apply(info, position, duration, ::seek)
            caption.updateText(captions.at(id, options.subtitle, info, position - options.style.delay))
            chrome?.tick(position, duration)
            if (current.isPlaying && progress.due()) save()
            handler.postDelayed(this, 500)
        }
    }

    fun open(mediaId: Long, start: Long? = null, nextEpisode: Boolean = false): Unit = with(activity) {
        val initial = id == 0L
        val load = ++revision
        detach()
        captions.reset()
        id = mediaId
        next = 0
        if (nextEpisode) options.reset()
        if (initial || nextEpisode) recovery.reset()
        completed = false
        val policy = options.policy(info)
        render()
        if (initial && fullscreen) setPlaybackFullscreen(true, previousOrientation)
        task({ api.nativeStream(mediaId, start, policy) }, {
            if (load == revision) chrome?.fail(it.message ?: "无法播放")
        }) { result ->
            if (load == revision) prepare(result, start)
        }
    }
    private fun prepare(stream: NativeStream, requested: Long?) {
        val result = stream.info
        options.loaded(result, stream.skippedBitmap)
        if (stream.skippedBitmap) activity.message("当前音轨需转换，已关闭图片字幕")
        info = result
        val plan = result.getJSONObject("plan")
        val item = result.getJSONObject("item")
        val start = requested ?: (result.optDouble("resume_position", 0.0) * 1000).toLong()
        val direct = plan.getString("mode") == "direct"
        offset = if (direct) 0 else start
        duration = (item.optDouble("duration", 0.0) * 1000).toLong().coerceIn(0, Int.MAX_VALUE.toLong())
        next = result.optJSONObject("next_episode")?.optLong("id") ?: 0L
        val source = MediaItem.Builder().setUri(api.stream(result.getString("stream_url"), offset))
        val http = OkHttpDataSource.Factory(Api.http).setDefaultRequestProperties(api.headers)
        val current = ExoPlayer.Builder(activity).setMediaSourceFactory(DefaultMediaSourceFactory(http)).build()
        player = current
        render()
        current.trackSelectionParameters = current.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, stream.nativeSubtitle < 0)
            .build()
        var checked = false
        fun recover(reason: StreamFailure, message: String, error: androidx.media3.common.PlaybackException? = null) {
            if (player !== current) return
            val resume = position().takeIf { it > 0 } ?: start
            val action = recovery.decide(reason, resume, stream.route, options.mode)
            ClientReports.playback(api, id, resume, result.getJSONObject("plan").getString("mode"), reason, action, error)
            android.util.Log.w("PhonePlayback", "$id $resume $reason $message $action")
            when (action) {
                RecoveryAction.RETRY -> activity.message("$message，正在重试")
                RecoveryAction.REMUX -> {
                    options.retryAudio()
                    activity.message("正在重新封装原画")
                }
                RecoveryAction.COMPATIBLE -> {
                    options.fallback()
                    activity.message("$message，正在切换到兼容模式")
                }
                RecoveryAction.STOP -> {
                    chrome?.fail(message)
                    return
                }
            }
            open(id, resume)
        }
        current.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                if (checked || tracks.groups.isEmpty() || stream.route != StreamRoute.DIRECT || player !== current) return
                checked = true
                if (!tracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) {
                    recover(StreamFailure.VIDEO, "设备无法解码该视频")
                } else if (result.rows("audio_tracks").isNotEmpty() && !tracks.isTypeSelected(C.TRACK_TYPE_AUDIO)) {
                    recover(StreamFailure.AUDIO, "音轨不支持")
                } else if (stream.nativeSubtitle >= 0 && !current.selectBitmap(tracks, stream.nativeSubtitle)) {
                    activity.message("无法显示此图片字幕，可切换兼容模式")
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (player !== current) return
                chrome?.setPlaying(isPlaying)
                if (isPlaying) received?.also { received = null }?.invoke()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state != Player.STATE_ENDED || completed || player !== current) return
                val observed = maxOf(current.currentPosition, current.duration.coerceAtLeast(0)) + offset
                if (duration > 0 && observed < duration - maxOf(5000L, duration / 100)) {
                    recover(StreamFailure.READ, "播放提前中断")
                    return
                }
                completed = true
                save(true)
                advance()
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                recover(error.failureType(), "播放错误 ${error.errorCode}", error)
            }
        })
        current.setMediaItem(source.build(), if (direct) start else 0)
        current.setPlaybackSpeed(rate)
        current.prepare()
        current.play()
        handler.post(tick)
    }
    private fun render(): Unit = with(activity) {
        generation++
        back = ::backFromPlayer
        chrome?.close()
        val root = seriesHost?.frame(id) ?: playbackRoot { fullscreen }
        root.addView((layoutInflater.inflate(R.layout.video_surface, root, false) as PlayerView).apply {
            useController = false
            player = this@PlaybackScreen.player
            contentDescription = "显示播放控制"
            setOnClickListener { chrome?.tap() }
            videoSwipe(this, root, levels, { fullscreen }, videos.isNotEmpty()) { direction ->
                adjacentVideo(direction)?.let { switchTo(it) }
            }
        }, FrameLayout.LayoutParams(-1, -1))
        caption = TextView(this).apply { gravity = Gravity.CENTER; textSize = 18f * options.style.scale; options.style.applyTo(this) }
        root.addView(caption, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { bottomMargin = dp(24) })
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val inset = chrome?.subtitleInset() ?: dp(24)
            val layout = caption.layoutParams as FrameLayout.LayoutParams
            if (layout.bottomMargin != inset) {
                layout.bottomMargin = inset
                caption.layoutParams = layout
            }
        }
        val item = info.optJSONObject("item")
        val title = listOf(item?.optString("series_title"), item?.optString("title"))
            .filterNotNull().filter(String::isNotBlank).joinToString(" · ")
        val advance = if (next > 0 || adjacentVideo(1) != null) ::advance else null
        val settings = options.settings(info, player != null, { rate }) {
            rate = it
            player?.setPlaybackSpeed(it)
        }
        chrome = PlaybackChrome(this, root, title, if (player == null) 0 else duration, advance,
            ::backFromPlayer, ::toggle, ::rotate, ::seek, settings, if (videos.isEmpty()) "下一集" else "下一个视频", seriesHost != null).apply {
            setFullscreen(fullscreen)
        }
        if (seriesHost == null) setContentView(root)
    }
    private fun adjacentVideo(direction: Int) =
        if (player == null) null else videos.neighbor(id, direction)

    private fun advance() {
        val target = adjacentVideo(1) ?: next.takeIf { it > 0 } ?: return
        switchTo(target)
    }

    internal fun switchTo(target: Long, start: Long? = if (videos.isEmpty()) 0L else null) {
        save()
        open(target, start, true)
    }

    private fun backFromPlayer() {
        if (fullscreen && !startLandscape) rotate() else exit()
    }

    private fun seek(position: Long) {
        if (duration <= 0 || player == null) return
        val target = position.coerceIn(0, duration)
        if (info.optJSONObject("plan")?.optString("mode") == "direct") player?.seekTo(target)
        else open(id, target)
    }

    private fun toggle() {
        val current = player ?: return
        if (completed) open(id, 0L)
        else if (current.isPlaying) pause()
        else current.play()
    }
    private fun rotate() {
        fullscreen = !fullscreen
        seriesHost?.resize(fullscreen)
        if (!fullscreen) levels.restore()
        activity.setPlaybackFullscreen(fullscreen, previousOrientation)
        chrome?.setFullscreen(fullscreen)
    }
    internal fun position() = offset + (player?.currentPosition ?: 0)
    private fun save(watched: Boolean = false) {
        if (player == null || completed && !watched) return
        progress.save(id, if (watched && duration > 0) duration else position(), watched)
    }
    fun pause() { player?.pause(); save() }
    private fun detach() { handler.removeCallbacks(tick); player?.release(); player = null }
    fun release() { revision++; pause(); detach(); chrome?.close(); if (fullscreen) rotate() }
    internal fun exit() { release(); activity.playback = null; close() }
}
