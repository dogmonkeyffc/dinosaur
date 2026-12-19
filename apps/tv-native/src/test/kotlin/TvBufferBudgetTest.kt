package com.monkeydog.dinosaur.tv

fun main() {
    val loader = RuntimeException("UnexpectedLoaderException", OutOfMemoryError())
    check(RuntimeException("ExoPlaybackException", loader).hasMemoryCause())
    check(!RuntimeException(java.io.IOException()).hasMemoryCause())
    val budget = TvBufferBudget()
    check(budget.start(512, 400, false) == 32)
    check(budget.start(96, 60, false) == 16)
    check(budget.start(128, 18, false) == 6)
    check(budget.start(128, 90, true) == 8)
    check(budget.retryAfterOom())
    check(budget.start(128, 100, true) == 4)
    check(budget.retryAfterOom())
    check(budget.start(128, 100, true) == 2)
    check(!budget.retryAfterOom())
    budget.resetRetries()
    check(budget.start(128, 100, true) == 2)
    check(!budget.retryAfterOom())
    val pressured = TvBufferBudget()
    pressured.pressure()
    check(pressured.start(512, 400, false) == 8)
    println("TV buffer and nested OOM checks passed")
}
