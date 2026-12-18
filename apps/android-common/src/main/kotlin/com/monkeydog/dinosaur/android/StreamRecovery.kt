package com.monkeydog.dinosaur.android

internal enum class StreamFailure { READ, AUDIO, VIDEO, CONTAINER, UNKNOWN }
internal enum class RecoveryAction { RETRY, REMUX, COMPATIBLE, STOP }

internal class StreamRecovery {
    private var lastRetry: Long? = null

    fun reset() {
        lastRetry = null
    }

    fun decide(failure: StreamFailure, position: Long, route: StreamRoute, mode: String): RecoveryAction {
        val canRetry = lastRetry?.let { position - it >= 60_000 } ?: true
        val retryable = failure == StreamFailure.READ || failure == StreamFailure.UNKNOWN ||
            (failure == StreamFailure.VIDEO && position > 0)
        if (retryable && canRetry) {
            lastRetry = position
            return RecoveryAction.RETRY
        }
        if (mode != "auto" || failure == StreamFailure.READ) return RecoveryAction.STOP
        if (route == StreamRoute.DIRECT && failure != StreamFailure.VIDEO) return RecoveryAction.REMUX
        if (failure == StreamFailure.VIDEO || failure == StreamFailure.CONTAINER) return RecoveryAction.COMPATIBLE
        return RecoveryAction.STOP
    }
}
