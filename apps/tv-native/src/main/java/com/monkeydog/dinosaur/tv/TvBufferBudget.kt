package com.monkeydog.dinosaur.tv

internal class TvBufferBudget {
    private var ceiling = 32
    private var retries = 0
    var targetMiB = 0
        private set

    fun start(heapMiB: Int, freeMiB: Int, lowRam: Boolean): Int {
        val deviceLimit = if (lowRam) 8 else 32
        targetMiB = minOf(ceiling, deviceLimit, minOf(heapMiB / 6, freeMiB / 3).coerceAtLeast(4))
        return targetMiB
    }

    fun pressure() {
        ceiling = minOf(ceiling, 8)
    }

    fun retryAfterOom(): Boolean {
        if (retries >= 2 || targetMiB <= 2) return false
        retries++
        ceiling = minOf(ceiling, targetMiB / 2)
        return true
    }

    fun resetRetries() {
        retries = 0
    }
}

internal fun Throwable.hasMemoryCause(): Boolean {
    var current: Throwable? = this
    repeat(12) {
        val cause = current ?: return false
        if (cause is OutOfMemoryError) return true
        current = cause.cause
    }
    return false
}
