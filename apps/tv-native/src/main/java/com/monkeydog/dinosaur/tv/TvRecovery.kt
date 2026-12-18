package com.monkeydog.dinosaur.tv

internal enum class TvFailure { READ, AUDIO, VIDEO, CONTAINER, UNKNOWN }
internal enum class TvAction { RETRY, REMUX, COMPATIBLE, STOP }

internal class TvRecovery {
    private var lastRetry: Long? = null

    fun reset() {
        lastRetry = null
    }

    fun decide(failure: TvFailure, position: Long, route: TvStream, mode: String): TvAction {
        val canRetry = lastRetry?.let { position - it >= 60_000 } ?: true
        val retryable = failure == TvFailure.READ || failure == TvFailure.UNKNOWN ||
            (failure == TvFailure.VIDEO && position > 0)
        if (retryable && canRetry) {
            lastRetry = position
            return TvAction.RETRY
        }
        if (mode != "auto" || failure == TvFailure.READ) return TvAction.STOP
        if (route == TvStream.DIRECT && failure != TvFailure.VIDEO) return TvAction.REMUX
        if (failure == TvFailure.VIDEO || failure == TvFailure.CONTAINER) return TvAction.COMPATIBLE
        return TvAction.STOP
    }
}
