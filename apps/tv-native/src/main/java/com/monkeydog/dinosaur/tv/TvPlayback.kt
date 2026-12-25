package com.monkeydog.dinosaur.tv

import com.monkeydog.dinosaur.android.*

import android.view.KeyEvent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import org.json.JSONObject

@androidx.media3.common.util.UnstableApi
internal class TvPlayback(
    private val activity: TvActivity,
    private val api: Api,
    private val videos: List<Long> = emptyList(),
    internal val series: TvSeriesPlayer? = null,
) {
    private val controls = TvTransport(activity)
    private lateinit var page: TvPage
    private val captions by lazy { TvCaptions(activity, api, page, controls.subtitle::setScalePercent) }
    internal var media: ExoPlayer? = null
    internal var id = 0L
    internal var next = 0L
    private var previous = 0L
    private var revision = 0
    private var offset = 0L
    internal var duration = 0L
    private var sourceDuration = 0.0
    private var direct = false
    private var ended = false
    val memory = TvPlaybackMemory(activity)
    private val recovery = StreamRecovery()
    internal val options = TvOptions(activity, controls, {
        recovery.reset()
        open(id, position())
    }, {
        captions.reset()
        controls.caption("")
    }, { media?.setPlaybackSpeed(it) })
    internal var info = JSONObject()
    private val progress = TvProgress(activity, api)
    private val skips = SkipTimes(activity, api)
    private val tick = object : Runnable {
        override fun run() {
            val player = media ?: return
            val time = position()
            if (player.isPlaying) skips.apply(info, time, duration, ::seekTo)
            if (duration <= 0 && player.duration > 0) duration = offset + player.duration
            controls.update(time, duration, offset + player.bufferedPosition, player.videoSize.height,
                player.playbackState == Player.STATE_BUFFERING)
            controls.caption(captions.at(id, options.subtitle, info, time - controls.subtitle.style.delay))
            if (player.isPlaying && progress.due()) save()
            activity.main.postDelayed(this, 500)
        }
    }

    fun show(mediaId: Long, cast: JSONObject? = null, existing: TvPage? = null) {
        page = existing ?: TvPage(controls.root)
        page.leave = {
            revision++
            pause()
            detach()
            controls.close()
            activity.player = null
        }
        activity.player = this
        if (existing == null) activity.show(page)
        series?.bind(controls) { target -> advance(target, null) }
        if (cast != null) options.remote(cast)
        open(mediaId, cast?.optLong("position"))
    }
    private fun open(mediaId: Long, start: Long? = null, advance: Boolean = false,
                     autoplay: Boolean = advance || (media?.playWhenReady ?: true)) {
        val request = ++revision
        detach()
        captions.reset()
        id = mediaId
        series?.select(id)
        next = 0
        previous = 0
        ended = false
        if (advance) {
            recovery.reset()
            memory.budget.resetRetries()
            options.resetTracks()
        }
        val policy = options.policy()
        controls.loading()
        activity.task(page, { api.nativeStream(mediaId, start, policy) }, {
            if (request == revision) controls.failure(it.message ?: "无法播放") { open(id, start, autoplay = autoplay) }
        }) { result ->
            if (request == revision) {
                runCatching { prepare(result, start, autoplay) }.onFailure {
                    controls.failure(it.message ?: "无法播放") { open(id, start, autoplay = autoplay) }
                }
            }
        }
    }
    private fun prepare(stream: NativeStream, requested: Long?, autoplay: Boolean) {
        val result = stream.info
        if (stream.skippedBitmap) activity.message("当前音轨需转换，已关闭图片字幕，可在字幕菜单重新开启")
        info = result
        val item = result.getJSONObject("item")
        val start = requested ?: (result.optDouble("resume_position", 0.0) * 1000).toLong()
        direct = result.getJSONObject("plan").getString("mode") == "direct"
        offset = if (direct) 0 else start
        sourceDuration = item.optDouble("duration", 0.0).takeIf { it.isFinite() && it > 0 } ?: 0.0
        duration = (sourceDuration * 1000).toLong()
        next = if (videos.isEmpty()) result.optJSONObject("next_episode")?.optLong("id") ?: 0L else adjacent(1)
        previous = adjacent(-1)
        options.loaded(result)
        val source = MediaItem.fromUri(api.stream(result.getString("stream_url"), offset))
        val player = memory.createPlayer(api)
        media = player
        controls.view.player = player
        controls.ready(
            info, if (videos.isEmpty()) "下一集" else "下一个",
            if (next > 0) ::next else null, if (previous > 0) ::previous else null,
            ::toggle, ::seek, ::seekTo, options,
        ) { activity.pickEpisode(api, info.getJSONObject("item")) { advance(it, null) } }
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, stream.nativeSubtitle < 0)
            .build()
        var checkedTracks = false
        fun recover(failure: StreamFailure, message: String, error: androidx.media3.common.PlaybackException? = null) {
            val resume = position().takeIf { it > 0 } ?: start
            val oom = error?.hasMemoryCause() == true
            val autoplay = player.playWhenReady
            val action = if (oom) {
                memory.trim()
                detach()
                if (memory.budget.retryAfterOom()) RecoveryAction.RETRY else RecoveryAction.STOP
            } else recovery.decide(failure, resume, stream.route, options.policy().mode)
            ClientReports.playback(api, id, resume, result.getJSONObject("plan").getString("mode"), failure, action, error)
            android.util.Log.w("TvPlayback", "$id $resume $failure $message $action")
            when (action) {
                RecoveryAction.RETRY -> activity.message(if (oom) "内存不足，正在降低缓冲重试" else "$message，正在重试")
                RecoveryAction.REMUX -> options.retryAudio()
                RecoveryAction.COMPATIBLE -> options.fallback(message)
                RecoveryAction.STOP -> {
                    detach()
                    controls.failure(if (oom) "内存不足，播放已停止" else message) {
                        recovery.reset()
                        open(id, resume)
                    }
                    return
                }
            }
            open(id, resume, autoplay = autoplay)
        }
        player.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                if (media !== player || checkedTracks || tracks.groups.isEmpty() || stream.route != StreamRoute.DIRECT) return
                checkedTracks = true
                if (!tracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) {
                    recover(StreamFailure.VIDEO, "电视无法解码该视频")
                } else if (result.rows("audio_tracks").isNotEmpty() && !tracks.isTypeSelected(C.TRACK_TYPE_AUDIO)) {
                    recover(StreamFailure.AUDIO, "音轨不支持")
                } else if (stream.nativeSubtitle >= 0 && !player.selectBitmap(tracks, stream.nativeSubtitle)) {
                    activity.message("电视无法显示此图片字幕，可切换兼容模式")
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state != Player.STATE_ENDED || ended || media !== player) return
                val observed = offset + maxOf(player.currentPosition, player.duration.coerceAtLeast(0))
                if (duration > 0 && observed < duration - maxOf(5000L, duration / 100)) {
                    recover(StreamFailure.READ, "播放提前中断")
                    return
                }
                ended = true
                save(true)
                if (next > 0) next() else controls.playing(false, true)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (media === player) controls.playing(isPlaying, ended)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (media !== player) return
                recover(error.failureType(), "播放错误 ${error.errorCode}", error)
            }
        })
        player.setAudioAttributes(AudioAttributes.DEFAULT, true)
        player.setHandleAudioBecomingNoisy(true)
        player.setMediaItem(source, if (direct) start else 0)
        player.setPlaybackSpeed(options.speed)
        player.prepare()
        if (autoplay && activity.started) player.play()
        activity.main.post(tick)
    }

    internal fun position() = offset + (media?.currentPosition ?: 0)
    private fun save(completed: Boolean = false) {
        if (media == null || (ended && !completed)) return
        progress.save(id, position(), sourceDuration, completed)
        series?.progress(id, position(), completed)
    }

    private fun seek(delta: Long) = seekTo(position() + delta)

    internal fun seekTo(value: Long) {
        val player = media ?: return
        val upper = if (duration > 0) (duration - 1000).coerceAtLeast(0) else Long.MAX_VALUE
        val target = value.coerceIn(0, upper)
        ended = false
        if (direct) player.seekTo(target) else open(id, target)
    }

    private fun adjacent(step: Int) = videos.indexOf(id).takeIf { it >= 0 }?.let { videos.getOrNull(it + step) } ?: 0L
    internal fun next() = advance(next)
    private fun previous() = advance(previous)

    private fun advance(target: Long, start: Long? = if (videos.isEmpty()) 0L else null) {
        if (target <= 0) return
        save()
        open(target, start, advance = true)
    }

    internal fun toggle() {
        val player = media ?: return
        if (ended) open(id, 0L, autoplay = true)
        else if (player.playWhenReady) pause() else player.play()
    }

    fun floating(active: Boolean) = controls.floating(active)

    fun key(event: KeyEvent) = controls.key(event, ::toggle, ::seek, ::next, ::previous)

    fun pause() {
        media?.pause()
        save()
    }

    private fun detach() {
        activity.main.removeCallbacks(tick)
        val player = media
        media = null
        controls.view.player = null
        player?.release()
        memory.released()
    }
}
