package com.monkeydog.dinosaur.android

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.media3.common.PlaybackException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

internal object ClientReports {
    private val worker = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean()
    @Volatile private var active: Account? = null
    private lateinit var prefs: SharedPreferences
    private lateinit var client: String
    private lateinit var version: String

    @Synchronized fun install(context: Context) {
        if (::prefs.isInitialized) return
        client = context.packageName.substringAfterLast('.')
        version = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
        prefs = context.getSharedPreferences("client-errors", Context.MODE_PRIVATE)
        val previous = Thread.getDefaultUncaughtExceptionHandler() ?: return
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                runCatching {
                    active?.let { save(it, event("crash", error), true) }
                }
            } finally {
                previous.uncaughtException(thread, error)
            }
        }
    }

    private fun event(kind: String, error: Throwable?): JSONObject {
        val chain = generateSequence(error) { it.cause }.take(6).toList()
        val frame = chain.asReversed().firstNotNullOfOrNull { e ->
            e.stackTrace.firstOrNull { it.className.startsWith("com.monkeydog.dinosaur.") }
        }
        val location = frame?.let { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber }
        return json("id" to UUID.randomUUID().toString(), "client" to client, "version" to version,
            "occurred" to System.currentTimeMillis() / 1000, "sdk" to Build.VERSION.SDK_INT,
            "kind" to kind, "cause" to chain.joinToString(">") { it.javaClass.simpleName }.take(220),
            "frame" to location.orEmpty().take(160))
    }

    private fun key(account: Account): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest((account.origin + "|" + account.key).toByteArray())
        return bytes.joinToString("") { "%02x".format(it) } + "."
    }

    @Synchronized private fun save(account: Account, report: JSONObject, sync: Boolean) {
        val edit = prefs.edit()
        prefs.all.keys.sortedBy { it.substringAfter('.') }.dropLast(19).forEach { edit.remove(it) }
        edit.putString(key(account) + report.getLong("occurred") + "." + report.getString("id"), report.toString())
        if (sync) edit.commit() else edit.apply()
    }

    fun poll(account: Account?) {
        active = account
        if (account == null || prefs.all.isEmpty() || !busy.compareAndSet(false, true)) return
        worker.execute {
            try {
                val prefix = key(account)
                for ((name, value) in prefs.all.filterKeys { it.startsWith(prefix) }.entries.take(4)) {
                    if (active?.token != account.token) break
                    try {
                        account.api.request("/api/client-errors", "POST", JSONObject(value as String))
                    } catch (failure: Exception) {
                        if ((failure as? ApiFailure)?.status != 400) break
                    }
                    prefs.edit().remove(name).apply()
                }
            } finally {
                busy.set(false)
            }
        }
    }

    fun playback(api: Api, id: Long, pos: Long, mode: String, reason: StreamFailure,
                 action: RecoveryAction, error: PlaybackException?) {
        val account = active ?: return
        if (api.headers != account.api.headers || api.origin != account.origin) return
        runCatching {
            val report = event("playback", error).put("media", id).put("position", pos)
                .put("mode", mode).put("reason", reason.name).put("action", action.name)
                .put("code", error?.errorCode ?: 0)
            save(account, report, false)
            poll(account)
        }
    }
}
