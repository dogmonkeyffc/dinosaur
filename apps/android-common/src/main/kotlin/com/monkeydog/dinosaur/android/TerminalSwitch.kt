package com.monkeydog.dinosaur.android

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.util.concurrent.ExecutorService

internal class TerminalSwitch(
    private val activity: Activity,
    private val worker: ExecutorService,
    private val current: () -> Account?,
    private val vault: () -> Accounts,
) {
    private val main = Handler(Looper.getMainLooper())
    private var active = false
    private var pending = false
    private val poll = Runnable { checkAccount() }

    fun start() {
        active = true
        if (!pending) schedule(500)
    }

    fun stop() {
        active = false
        main.removeCallbacks(poll)
    }

    private fun schedule(delay: Long = 8000) {
        main.removeCallbacks(poll)
        if (active) main.postDelayed(poll, delay)
    }

    private fun checkAccount() {
        val previous = current()
        if (previous == null) {
            schedule()
            return
        }
        pending = true
        worker.execute {
            val result = runCatching {
                val response = previous.api.request("/api/devices/switch", "POST")
                if (!response.has("token")) return@runCatching null
                val id = response.getJSONObject("user").getLong("id")
                val key = previous.server.getString("id") + "_" + id
                val next = Account(response.put("key", key).put("server", previous.server))
                val storage = vault()
                val saved = storage.load()
                if (saved.none { it.token == previous.token }) return@runCatching null
                val remaining = saved.filterNot { it.token == previous.token || it.key == next.key }
                storage.save(listOf(next) + remaining)
                next
            }
            main.post {
                pending = false
                if (activity.isDestroyed || activity.isFinishing) return@post
                val next = result.getOrNull()
                if (next != null && current()?.token == previous.token) {
                    stop()
                    vault().active = next.key
                    Toast.makeText(activity, "已切换到 " + next.user.getString("username"), Toast.LENGTH_SHORT).show()
                    activity.recreate()
                } else {
                    schedule()
                }
            }
        }
    }
}
