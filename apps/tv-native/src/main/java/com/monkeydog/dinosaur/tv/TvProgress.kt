package com.monkeydog.dinosaur.tv

import com.monkeydog.dinosaur.android.Api
import com.monkeydog.dinosaur.android.savePlaybackProgress

internal class TvProgress(private val activity: TvActivity, private val api: Api) {
    private var lastSave = 0L

    fun due() = System.currentTimeMillis() - lastSave >= 10000

    fun save(id: Long, position: Long, duration: Double, completed: Boolean) {
        val seconds = if (completed && duration > 0) duration else position / 1000.0
        if (!completed && seconds <= 0) return
        lastSave = System.currentTimeMillis()
        activity.worker.execute { runCatching { api.savePlaybackProgress(id, seconds, completed) } }
    }
}
