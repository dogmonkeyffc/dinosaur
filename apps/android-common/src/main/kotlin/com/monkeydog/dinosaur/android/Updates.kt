package com.monkeydog.dinosaur.android

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

@Suppress("DEPRECATION")
internal object Updates {
    private val busy = AtomicBoolean()
    private const val limit = 128L * 1024 * 1024

    private fun Activity.notice(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun path(activity: Activity) = "/api/apks/" + activity.packageName.substringAfterLast('.')

    fun check(
        activity: Activity,
        api: Api,
        automatic: Boolean = false,
        accept: () -> Boolean = { true },
    ) = with(activity) {
        if (!busy.compareAndSet(false, true)) {
            if (!automatic) notice("正在检查或下载更新")
            return@with
        }
        thread {
            val result = runCatching {
                val latest = api.request(path(activity))
                val current = packageManager.getPackageInfo(packageName, 0)
                latest.takeIf { it.optInt("code") > current.versionCode }
            }
            runOnUiThread {
                busy.set(false)
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (automatic && (result.isFailure || !accept())) return@runOnUiThread
                val update = result.getOrNull()
                if (update != null) {
                    AlertDialog.Builder(activity)
                        .setTitle("发现新版本 " + update.optString("version"))
                        .setNegativeButton("稍后", null)
                        .setPositiveButton("下载更新") { _, _ -> download(activity, api, update) }
                        .show()
                } else if (!automatic) {
                    notice(if (result.isFailure) "检查更新失败，请稍后重试" else "暂无可用更新")
                }
            }
        }
    }

    private fun download(activity: Activity, api: Api, update: JSONObject) = with(activity) {
        if (!busy.compareAndSet(false, true)) return@with
        notice("正在下载更新")
        thread {
            val result = runCatching {
                val dir = File(cacheDir, "updates").apply { mkdirs() }
                val file = File(dir, "update.apk")
                val request = Request.Builder().url(api.resource(path(activity) + "/download").toString())
                api.headers.forEach { (key, value) -> request.header(key, value) }
                val digest = MessageDigest.getInstance("SHA-256")
                Api.http.newCall(request.build()).execute().use { response ->
                    check(response.isSuccessful)
                    val input = requireNotNull(response.body).byteStream()
                    file.outputStream().use { out ->
                        val buffer = ByteArray(65536)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            check(total <= limit)
                            digest.update(buffer, 0, count)
                            out.write(buffer, 0, count)
                        }
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it) } == update.getString("sha256"))
                val flags = PackageManager.GET_SIGNATURES
                val apk = requireNotNull(packageManager.getPackageArchiveInfo(file.path, flags))
                val installed = packageManager.getPackageInfo(packageName, flags)
                check(apk.packageName == packageName && apk.versionCode == update.getInt("code"))
                check(apk.versionCode > installed.versionCode && !apk.signatures.isNullOrEmpty())
                check(apk.signatures.contentEquals(installed.signatures))
                file
            }
            runOnUiThread {
                busy.set(false)
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { install(activity, it) }.onFailure {
                    notice("下载或校验失败，请重新检查更新")
                }
            }
        }
    }

    private fun install(activity: Activity, file: File): Unit = with(activity) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
                AlertDialog.Builder(activity)
                    .setTitle("请允许安装应用，授权后返回继续")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("去授权") { _, _ ->
                        runCatching {
                            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                            AlertDialog.Builder(activity).setTitle("安装更新")
                                .setNegativeButton("取消", null)
                                .setPositiveButton("继续") { _, _ -> install(activity, file) }.show()
                        }.onFailure { notice("请在系统设置中允许安装应用") }
                    }.show()
            } else {
                val uri = FileProvider.getUriForFile(activity, "$packageName.updates", file)
                startActivity(Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
        }.onFailure { notice("无法启动系统安装器") }
        Unit
    }
}
