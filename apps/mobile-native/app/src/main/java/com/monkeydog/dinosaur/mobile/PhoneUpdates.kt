package com.monkeydog.dinosaur.mobile

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.monkeydog.dinosaur.android.Updates

internal class PhoneUpdates(private val activity: MainActivity) {
    private val handler = Handler(Looper.getMainLooper())
    private val checked = mutableMapOf<String, Long>()
    private var foreground = false
    private val pending = Runnable {
        val current = activity.account ?: return@Runnable
        if (!foreground || activity.playback != null) return@Runnable
        val last = checked[current.key]
        if (last != null && SystemClock.elapsedRealtime() - last < 6 * 60 * 60_000L) return@Runnable
        Updates.check(activity, current.api, automatic = true) {
            val valid = foreground && activity.account === current && activity.playback == null
            if (valid) checked[current.key] = SystemClock.elapsedRealtime()
            valid
        }
    }

    fun start() {
        foreground = true
        check()
    }

    fun check() {
        handler.removeCallbacks(pending)
        if (foreground) handler.postDelayed(pending, 1000)
    }

    fun stop() {
        foreground = false
        handler.removeCallbacks(pending)
    }
}
