package com.monkeydog.dinosaur.tv

internal enum class TvStream { SERVER, DIRECT, REMUX }

internal data class TvStreamPolicy(
    val mode: String,
    val quality: String,
    val audio: Int?,
    val subtitle: Int?,
    val autoSubtitle: Boolean,
    val remux: Boolean,
) {
    fun choose(codec: String, hardware: Boolean, bitmap: Boolean, nativePgs: Boolean): TvStream {
        if (mode != "auto" || quality !in listOf("auto", "original")) return TvStream.SERVER
        if (codec != "hevc" || !hardware) return TvStream.SERVER
        if (bitmap && !nativePgs) return TvStream.SERVER
        if (remux || audio != null) {
            if (bitmap && !autoSubtitle) return TvStream.SERVER
            return TvStream.REMUX
        }
        return TvStream.DIRECT
    }

    fun query(start: Long?, route: TvStream = TvStream.SERVER) = buildString {
        val requested = if (route == TvStream.DIRECT) "original" else mode
        append("mode=$requested&quality=$quality&start=${(start ?: 0L) / 1000.0}")
        if (route == TvStream.REMUX) append("&hevc=1")
        audio?.let { append("&audio=$it") }
        if (route == TvStream.SERVER) {
            if (autoSubtitle) append("&subtitle=auto")
            else subtitle?.let { append("&subtitle=$it") }
        }
    }
}
