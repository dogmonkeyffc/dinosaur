package com.monkeydog.dinosaur.android

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import org.json.JSONObject

internal class CaptionStyle(context: Context) {
    private val prefs = context.getSharedPreferences("text-captions", 0)
    private val sizes = listOf(75, 100, 125, 150, 200)
    private val lifts = listOf(0, 8, 16, 32, 48)
    private val delays = (-10..10).map { it * 250 }
    private val colors = listOf(Color.WHITE, Color.YELLOW, Color.CYAN)
    private fun index(key: String, default: Int = 0) = prefs.getInt(key, default)
    val scale get() = sizes[index("size", 1)] / 100f
    val delay get() = delays[index("delay", 10)]

    fun applyTo(view: TextView) {
        view.setTextColor(colors[index("color")])
        view.translationY = -lifts[index("lift")] * view.resources.displayMetrics.density
    }

    fun preferred(info: JSONObject, fallback: Int?): Int? {
        val lang = index("lang")
        if (lang == 0 || info.rows("subtitles").any { it.optInt("id") == fallback && it.optString("delivery") == "burn" }) {
            return fallback
        }
        val codes = listOf("", "zh|zho|chi|chs|cht", "en|eng", "ja|jpn", "ko|kor")[lang].split('|')
        return info.rows("subtitles").firstOrNull {
            it.optString("delivery") == "text" && it.optString("language").lowercase().substringBefore('-') in codes
        }?.optInt("id") ?: fallback
    }

    fun edit(activity: Activity, saved: () -> Unit) {
        val form = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val fields = mutableMapOf<String, Spinner>()
        fun field(key: String, values: List<String>, default: Int = 0) {
            val control = Spinner(activity)
            control.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, values)
            control.setSelection(index(key, default))
            form.addView(control)
            fields[key] = control
        }
        field("size", sizes.map { "字号 $it%" }, 1)
        field("lift", lifts.map { "上移 $it dp" })
        field("color", listOf("白色", "黄色", "青色"))
        field("delay", delays.map { "延迟 $it ms" }, 10)
        field("lang", listOf("自动选择", "优先中文", "优先英语", "优先日语", "优先韩语"))
        AlertDialog.Builder(activity).setTitle("文本字幕").setView(form)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                val change = prefs.edit()
                fields.forEach { (key, view) -> change.putInt(key, view.selectedItemPosition) }
                change.apply()
                saved()
            }.show()
    }
}
