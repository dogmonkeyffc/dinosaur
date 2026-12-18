package com.monkeydog.dinosaur.tv

import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlaybackException

@androidx.media3.common.util.UnstableApi
internal fun PlaybackException.failureType(): TvFailure {
    val mime = (this as? ExoPlaybackException)?.rendererFormat?.sampleMimeType.orEmpty()
    return when {
        errorCode in 2000..2999 -> TvFailure.READ
        errorCode in 3000..3999 -> TvFailure.CONTAINER
        mime.startsWith("audio/") || errorCode in 5000..5999 -> TvFailure.AUDIO
        mime.startsWith("video/") && errorCode in 4000..4999 -> TvFailure.VIDEO
        else -> TvFailure.UNKNOWN
    }
}
