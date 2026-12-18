package com.monkeydog.dinosaur.android

internal enum class StreamRoute { SERVER, DIRECT, REMUX }

internal data class StreamPolicy(
    val mode: String,
    val quality: String,
    val audio: Int?,
    val subtitle: Int?,
    val autoSubtitle: Boolean,
    val remux: Boolean,
) {
    fun choose(codec: String, hardware: Boolean, bitmap: Boolean, nativePgs: Boolean): StreamRoute {
        if (mode != "auto" || quality !in listOf("auto", "original")) return StreamRoute.SERVER
        if (codec != "hevc" || !hardware) return StreamRoute.SERVER
        if (bitmap && !nativePgs) return StreamRoute.SERVER
        if (remux || audio != null) {
            if (bitmap && !autoSubtitle) return StreamRoute.SERVER
            return StreamRoute.REMUX
        }
        return StreamRoute.DIRECT
    }

    fun query(start: Long?, route: StreamRoute = StreamRoute.SERVER) = buildString {
        val requested = if (route == StreamRoute.DIRECT) "original" else mode
        append("mode=$requested&quality=$quality&start=${(start ?: 0L) / 1000.0}")
        if (route == StreamRoute.REMUX) append("&hevc=1")
        audio?.let { append("&audio=$it") }
        if (route == StreamRoute.SERVER) {
            if (autoSubtitle) append("&subtitle=auto")
            else subtitle?.let { append("&subtitle=$it") }
        }
    }
}
