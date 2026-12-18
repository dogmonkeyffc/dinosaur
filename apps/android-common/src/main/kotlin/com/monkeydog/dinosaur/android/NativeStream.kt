package com.monkeydog.dinosaur.android

import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import org.json.JSONObject

private fun hardwareHevc(item: JSONObject): Boolean {
    val width = item.optInt("width")
    val height = item.optInt("height")
    val mime = MediaFormat.MIMETYPE_VIDEO_HEVC
    return runCatching {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codec ->
            val hardware = if (Build.VERSION.SDK_INT >= 29) codec.isHardwareAccelerated
                else !codec.name.startsWith("OMX.google.", true) && !codec.name.startsWith("c2.android.", true)
            !codec.isEncoder && hardware && codec.supportedTypes.contains(mime) && runCatching {
                codec.getCapabilitiesForType(mime).videoCapabilities?.isSizeSupported(width, height) == true
            }.getOrDefault(false)
        }
    }.getOrDefault(false)
}

internal data class NativeStream(
    val info: JSONObject,
    val route: StreamRoute,
    val nativeSubtitle: Int = -1,
    val skippedBitmap: Boolean = false,
)

// Playback metadata alone never starts FFmpeg. Only open the chosen stream.
internal fun Api.nativeStream(id: Long, start: Long?, policy: StreamPolicy): NativeStream {
    val first = playback(id, policy.query(start))
    val item = first.getJSONObject("item")
    val codec = item.optString("video_codec")
    if (codec != "hevc" || policy.mode != "auto") return NativeStream(first, StreamRoute.SERVER)
    val bitmap = !first.getJSONObject("plan").isNull("subtitle")
    val selected = policy.subtitle ?: first.optInt("selected_subtitle", 0)
    val text = first.rows("subtitles").filter { it.optString("kind") == "embedded" }
    val index = text.indexOfFirst { it.getInt("id") == selected && it.optString("codec") == "hdmv_pgs_subtitle" }
    val route = policy.choose(codec, hardwareHevc(item), bitmap, index >= 0)
    if (route == StreamRoute.SERVER) return NativeStream(first, route)
    val result = playback(id, policy.query(start, route))
    val skip = bitmap && route == StreamRoute.REMUX
    if (!skip && !first.isNull("selected_subtitle")) {
        result.put("selected_subtitle", first.getInt("selected_subtitle"))
    }
    return NativeStream(result, route, if (skip) -1 else index, skip)
}

internal fun ExoPlayer.selectBitmap(tracks: Tracks, index: Int): Boolean {
    val subtitles = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    val group = subtitles.getOrNull(index) ?: return false
    if (!group.isTrackSupported(0)) return false
    if (!group.isTrackSelected(0)) {
        trackSelectionParameters = trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
    }
    return true
}
