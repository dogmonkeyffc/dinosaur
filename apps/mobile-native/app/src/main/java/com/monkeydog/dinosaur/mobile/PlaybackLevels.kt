package com.monkeydog.dinosaur.mobile

import android.app.Activity
import android.media.AudioManager
import android.provider.Settings
import kotlin.math.roundToInt

internal class PlaybackLevels(private val activity: Activity) {
    private val window = activity.window
    private val original = window.attributes.screenBrightness
    private val audio = activity.getSystemService(AudioManager::class.java)
    private val stream = AudioManager.STREAM_MUSIC
    private val maxVolume get() = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
    private var changed = false

    fun restore() {
        if (changed) window.attributes = window.attributes.apply { screenBrightness = original }
        changed = false
    }

    fun current(mode: SwipeMode): Float {
        if (mode == SwipeMode.VOLUME) return audio.getStreamVolume(stream).toFloat() / maxVolume
        return window.attributes.screenBrightness.takeIf { it >= 0f }
            ?: (Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f)
                .coerceIn(0f, 1f)
    }

    fun adjust(mode: SwipeMode, value: Float): String {
        if (mode == SwipeMode.BRIGHTNESS) {
            val brightness = value.coerceAtLeast(0.02f)
            window.attributes = window.attributes.apply { screenBrightness = brightness }
            changed = true
            return "亮度 ${(brightness * 100).roundToInt()}%"
        }
        if (audio.isVolumeFixed) return "音量固定"
        val volume = (value * maxVolume).roundToInt()
        if (volume != audio.getStreamVolume(stream)) {
            try {
                audio.setStreamVolume(stream, volume, 0)
            } catch (_: SecurityException) {
                return "系统限制音量调节"
            }
        }
        return "音量 ${(current(mode) * 100).roundToInt()}%"
    }
}
