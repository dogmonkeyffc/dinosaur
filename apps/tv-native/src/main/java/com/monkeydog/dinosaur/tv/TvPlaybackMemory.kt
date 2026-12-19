package com.monkeydog.dinosaur.tv

import android.app.ActivityManager
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.monkeydog.dinosaur.android.Api
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator

@androidx.media3.common.util.UnstableApi
internal class TvPlaybackMemory(private val activity: TvActivity) {
    val budget = TvBufferBudget()
    private var allocator: DefaultAllocator? = null

    fun createPlayer(api: Api): ExoPlayer {
        val http = OkHttpDataSource.Factory(Api.http).setDefaultRequestProperties(api.headers)
        return ExoPlayer.Builder(activity)
            .setLoadControl(loadControl())
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .build()
    }

    private fun loadControl(): DefaultLoadControl {
        val manager = activity.getSystemService(ActivityManager::class.java)
        val system = ActivityManager.MemoryInfo()
        manager?.getMemoryInfo(system)
        val runtime = Runtime.getRuntime()
        val heap = runtime.maxMemory()
        val free = heap - runtime.totalMemory() + runtime.freeMemory()
        val target = budget.start((heap shr 20).toInt(), (free shr 20).toInt(),
            manager?.isLowRamDevice == true || system.lowMemory)
        val pool = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)
        allocator = pool
        return DefaultLoadControl.Builder()
            .setAllocator(pool)
            .setTargetBufferBytes(target * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBufferDurationsMs(3000, if (target <= 8) 8000 else 15000, 750, 1500)
            .setBackBuffer(0, false)
            .build()
    }

    fun trim() {
        budget.pressure()
        allocator?.setTargetBufferSize(0)
        allocator?.trim()
        activity.artwork.clearCache()
    }

    fun released() {
        allocator?.reset()
        allocator = null
    }
}
