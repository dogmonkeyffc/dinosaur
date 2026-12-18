package com.monkeydog.dinosaur.tv

import com.monkeydog.dinosaur.android.*

// Standalone JVM regression checks: compile with StreamPolicy.kt and run main.
fun main() {
    val auto = StreamPolicy("auto", "auto", null, null, autoSubtitle = true, remux = false)
    fun StreamPolicy.route(pgs: Boolean = false) = choose("hevc", true, pgs, pgs)

    check(auto.route() == StreamRoute.DIRECT)
    check(auto.route(pgs = true) == StreamRoute.DIRECT)
    check(auto.query(12300, auto.route()) == "mode=original&quality=auto&start=12.3")
    check(auto.choose("hevc", false, false, false) == StreamRoute.SERVER)
    check(auto.choose("h264", true, false, false) == StreamRoute.SERVER)
    check(auto.choose("hevc", true, true, false) == StreamRoute.SERVER)

    val retry = auto.copy(remux = true)
    check(retry.route(pgs = true) == StreamRoute.REMUX)
    check(retry.query(null, StreamRoute.REMUX) == "mode=auto&quality=auto&start=0.0&hevc=1")
    val alternate = auto.copy(audio = 2)
    check(alternate.route() == StreamRoute.REMUX)
    check(alternate.query(45000, alternate.route()).contains("audio=2"))
    val forced = retry.copy(autoSubtitle = false, subtitle = -5)
    check(forced.route(pgs = true) == StreamRoute.SERVER)
    check(forced.query(null).endsWith("&subtitle=-5"))
    for (quality in listOf("1080", "720", "480")) {
        check(auto.copy(quality = quality).route() == StreamRoute.SERVER)
    }
    check(auto.copy(mode = "compatible").route() == StreamRoute.SERVER)
    check(auto.copy(mode = "original").route() == StreamRoute.SERVER)
    checkRecovery()
    println("TV stream policy checks passed")
}

private fun checkRecovery() {
    val recovery = StreamRecovery()
    fun attempt(error: StreamFailure, position: Long = 40208, route: StreamRoute = StreamRoute.DIRECT,
                mode: String = "auto") = recovery.decide(error, position, route, mode)

    check(attempt(StreamFailure.READ) == RecoveryAction.RETRY)
    check(attempt(StreamFailure.READ) == RecoveryAction.STOP)
    check(attempt(StreamFailure.READ, 100208) == RecoveryAction.RETRY)
    recovery.reset()
    check(attempt(StreamFailure.AUDIO) == RecoveryAction.REMUX)
    check(attempt(StreamFailure.AUDIO, route = StreamRoute.REMUX) == RecoveryAction.STOP)
    check(attempt(StreamFailure.CONTAINER) == RecoveryAction.REMUX)
    check(attempt(StreamFailure.CONTAINER, mode = "original") == RecoveryAction.STOP)
    check(attempt(StreamFailure.UNKNOWN) == RecoveryAction.RETRY)
    check(attempt(StreamFailure.UNKNOWN) == RecoveryAction.REMUX)
    check(attempt(StreamFailure.UNKNOWN, route = StreamRoute.REMUX) == RecoveryAction.STOP)
    recovery.reset()
    check(attempt(StreamFailure.VIDEO) == RecoveryAction.RETRY)
    check(attempt(StreamFailure.VIDEO) == RecoveryAction.COMPATIBLE)
    check(attempt(StreamFailure.VIDEO, mode = "original") == RecoveryAction.STOP)
    check(attempt(StreamFailure.VIDEO, mode = "compatible") == RecoveryAction.STOP)
}
