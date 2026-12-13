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
    println("TV stream policy checks passed")
}
