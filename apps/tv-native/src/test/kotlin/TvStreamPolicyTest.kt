package com.monkeydog.dinosaur.tv

// Standalone JVM regression checks: compile with TvStreamPolicy.kt and run main.
fun main() {
    val auto = TvStreamPolicy("auto", "auto", null, null, autoSubtitle = true, remux = false)
    fun TvStreamPolicy.route(pgs: Boolean = false) = choose("hevc", true, pgs, pgs)

    check(auto.route() == TvStream.DIRECT)
    check(auto.route(pgs = true) == TvStream.DIRECT)
    check(auto.query(12300, auto.route()) == "mode=original&quality=auto&start=12.3")
    check(auto.choose("hevc", false, false, false) == TvStream.SERVER)
    check(auto.choose("h264", true, false, false) == TvStream.SERVER)
    check(auto.choose("hevc", true, true, false) == TvStream.SERVER)

    val retry = auto.copy(remux = true)
    check(retry.route(pgs = true) == TvStream.REMUX)
    check(retry.query(null, TvStream.REMUX) == "mode=auto&quality=auto&start=0.0&hevc=1")
    val alternate = auto.copy(audio = 2)
    check(alternate.route() == TvStream.REMUX)
    check(alternate.query(45000, alternate.route()).contains("audio=2"))
    val forced = retry.copy(autoSubtitle = false, subtitle = -5)
    check(forced.route(pgs = true) == TvStream.SERVER)
    check(forced.query(null).endsWith("&subtitle=-5"))
    for (quality in listOf("1080", "720", "480")) {
        check(auto.copy(quality = quality).route() == TvStream.SERVER)
    }
    check(auto.copy(mode = "compatible").route() == TvStream.SERVER)
    check(auto.copy(mode = "original").route() == TvStream.SERVER)
    checkRecovery()
    println("TV stream policy checks passed")
}

private fun checkRecovery() {
    val recovery = TvRecovery()
    fun attempt(error: TvFailure, position: Long = 40208, route: TvStream = TvStream.DIRECT,
                mode: String = "auto") = recovery.decide(error, position, route, mode)

    check(attempt(TvFailure.READ) == TvAction.RETRY)
    check(attempt(TvFailure.READ) == TvAction.STOP)
    check(attempt(TvFailure.READ, 100208) == TvAction.RETRY)
    recovery.reset()
    check(attempt(TvFailure.AUDIO) == TvAction.REMUX)
    check(attempt(TvFailure.AUDIO, route = TvStream.REMUX) == TvAction.STOP)
    check(attempt(TvFailure.CONTAINER) == TvAction.REMUX)
    check(attempt(TvFailure.CONTAINER, mode = "original") == TvAction.STOP)
    check(attempt(TvFailure.UNKNOWN) == TvAction.RETRY)
    check(attempt(TvFailure.UNKNOWN) == TvAction.REMUX)
    check(attempt(TvFailure.UNKNOWN, route = TvStream.REMUX) == TvAction.STOP)
    recovery.reset()
    check(attempt(TvFailure.VIDEO) == TvAction.RETRY)
    check(attempt(TvFailure.VIDEO) == TvAction.COMPATIBLE)
    check(attempt(TvFailure.VIDEO, mode = "original") == TvAction.STOP)
    check(attempt(TvFailure.VIDEO, mode = "compatible") == TvAction.STOP)
}
