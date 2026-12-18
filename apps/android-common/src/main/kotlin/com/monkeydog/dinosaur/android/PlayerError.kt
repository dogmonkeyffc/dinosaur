package com.monkeydog.dinosaur.android

import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlaybackException

@androidx.media3.common.util.UnstableApi
internal fun PlaybackException.failureType(): StreamFailure {
    val mime = (this as? ExoPlaybackException)?.rendererFormat?.sampleMimeType.orEmpty()
    return when {
        errorCode in 2000..2999 -> StreamFailure.READ
        errorCode in 3000..3999 -> StreamFailure.CONTAINER
        mime.startsWith("audio/") || errorCode in 5000..5999 -> StreamFailure.AUDIO
        mime.startsWith("video/") && errorCode in 4000..4999 -> StreamFailure.VIDEO
        else -> StreamFailure.UNKNOWN
    }
}
