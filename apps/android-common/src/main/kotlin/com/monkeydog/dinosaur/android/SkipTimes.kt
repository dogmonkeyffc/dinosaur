package com.monkeydog.dinosaur.android

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject

internal class SkipTimes(private val a: Activity, api: Api) {
    private val store = a.getSharedPreferences("skip-" + api.origin, 0)
    private var last = 0L
    private var introDone = false
    private var outroDone = false

    fun apply(info: JSONObject, time: Long, duration: Long, seek: (Long) -> Unit) {
        val item = info.optJSONObject("item") ?: return
        val series = item.optLong("series_id")
        if (series <= 0 || duration <= 0) return
        if (item.optLong("id") != last) {
            last = item.optLong("id")
            introDone = false
            outroDone = false
        }
        val intro = store.getInt("$series-in", 0) * 1000L
        val outro = store.getInt("$series-out", 0) * 1000L
        if (intro + outro >= duration) return
        if (!introDone) {
            introDone = true
            if (time < intro) seek(intro)
        }
        if (!outroDone && outro > 1000 && time >= duration - outro && time < duration - 1000) {
            outroDone = true
            seek(duration - 1000)
        }
    }

    fun edit(series: Long) {
        val fields = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        fun field(title: String, key: String): EditText {
            fields.addView(TextView(a).apply { text = title })
            return EditText(a).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(store.getInt("$series-$key", 0).toString())
                selectAll()
                fields.addView(this)
            }
        }
        val intro = field("片头（秒）", "in")
        val outro = field("片尾（秒）", "out")
        AlertDialog.Builder(a).setTitle("跳过片头片尾").setView(fields)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                store.edit().putInt("$series-in", intro.text.toString().toIntOrNull()?.coerceIn(0, 3600) ?: 0)
                    .putInt("$series-out", outro.text.toString().toIntOrNull()?.coerceIn(0, 3600) ?: 0).apply()
            }.show()
    }
}
