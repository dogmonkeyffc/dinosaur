package com.monkeydog.dinosaur.tv
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.media3.ui.PlayerView
import org.json.JSONObject

@androidx.media3.common.util.UnstableApi
internal class TvTransport(private val activity: TvActivity) {
    var series: TvSeriesPlayer? = null
    val view = PlayerView(activity).apply {
        useController = false
        isFocusable = true
        isFocusableInTouchMode = true
        contentDescription = "播放画面"
    }
    private val heading = activity.label("", 22f, bold = true).apply {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
    }
    val subtitle = TvSubtitleView(activity)
    private val timeline = TvTimeline(activity, ::postpone)
    private val actions = activity.row()
    private val status = activity.label("", 15f, accent)
    private val focusedLabel = activity.label("", 15f)
    private val top = activity.row().apply {
        background = shade(GradientDrawable.Orientation.TOP_BOTTOM)
        setPadding(activity.dp(30), activity.dp(16), activity.dp(30), activity.dp(32))
        addView(TvPlayerButton(activity, "返回", R.drawable.player_back, activity::onBackPressed),
            LinearLayout.LayoutParams(activity.dp(54), activity.dp(46)).apply { marginEnd = activity.dp(10) })
        addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
    }
    private val overlay = activity.column().apply {
        background = shade(GradientDrawable.Orientation.BOTTOM_TOP)
        setPadding(activity.dp(30), activity.dp(38), activity.dp(30), activity.dp(22))
        addView(activity.row().apply {
            addView(status, LinearLayout.LayoutParams(0, -2, 1f))
            addView(focusedLabel)
        })
        addView(timeline.row)
        addView(actions)
    }
    private fun shade(direction: GradientDrawable.Orientation) =
        GradientDrawable(direction, intArrayOf(0xf5080d11.toInt(), 0xc4080d11.toInt(), Color.TRANSPARENT))

    val root = FrameLayout(activity).apply {
        setBackgroundColor(Color.BLACK)
        addView(view, FrameLayout.LayoutParams(-1, -1))
        addView(subtitle, FrameLayout.LayoutParams(-1, -1, Gravity.BOTTOM).apply {
            leftMargin = activity.dp(36)
            rightMargin = activity.dp(36)
        })
        addView(this@TvTransport.top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        addView(this@TvTransport.overlay, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
    }
    private var playButton: TvPlayerButton? = null
    private var isPlaying = false
    private var dialog: AlertDialog? = null
    private var plan = ""
    private val hide = Runnable {
        if (isPlaying && dialog == null && !timeline.scrubbing) conceal()
    }

    private fun conceal() {
        if (series?.inline != true) view.requestFocus()
        overlay.visibility = View.GONE
        top.visibility = View.GONE
        subtitleMargin(false)
    }

    fun loading() {
        dialog?.dismiss()
        timeline.bind(null)
        isPlaying = false
        playButton = null
        view.keepScreenOn = false
        focusedLabel.text = ""
        heading.text = "正在加载视频…"
        status.text = ""
        subtitle.text = ""
        actions.removeAllViews()
        reveal()
        top.getChildAt(0).requestFocus()
    }

    fun ready(
        info: JSONObject, nextLabel: String, next: (() -> Unit)?, previous: (() -> Unit)?,
        toggle: () -> Unit, seek: (Long) -> Unit, seekTo: (Long) -> Unit, options: TvOptions, episodes: () -> Unit,
    ) {
        val item = info.getJSONObject("item")
        heading.text = listOf(item.optString("series_title"), item.getString("title"))
            .filter { it.isNotBlank() }.joinToString(" · ")
        val source = info.getJSONObject("plan")
        plan = when (source.getString("mode")) {
            "direct" -> "直接播放 · 原画"
            "remux" -> "兼容封装 · 原画"
            else -> "兼容转码"
        }
        timeline.bind(seekTo)
        actions.removeAllViews()
        playButton = option("播放", R.drawable.player_play, action = toggle)
        option("−10秒") { seek(-10000) }
        option("+10秒") { seek(10000) }
        if (previous != null) option("上一个", R.drawable.player_next, action = previous)
        if (item.optLong("series_id") > 0) option("选集", action = episodes)
        if (next != null) option(nextLabel, R.drawable.player_next, action = next)
        actions.addView(View(activity), LinearLayout.LayoutParams(0, 1, 1f))
        options.bind()
        if (activity.canFloat()) option("画中画") { activity.floatPlayer() }
        reveal()
        playButton?.requestFocus()
    }

    fun option(title: String, icon: Int? = null, enabled: Boolean = true, action: () -> Unit): TvPlayerButton {
        val button = TvPlayerButton(activity, title, icon) {
            postpone()
            action()
        }
        button.isEnabled = enabled
        button.isFocusable = enabled
        if (!enabled) button.alpha = .35f
        button.setOnFocusChangeListener { v, focused ->
            focusedLabel.text = if (focused && icon != null) v.contentDescription else ""
        }
        val size = if (icon == null) 75 else 60
        actions.addView(button, LinearLayout.LayoutParams(activity.dp(size), activity.dp(46)))
        return button
    }

    fun failure(message: String, retry: () -> Unit) {
        series?.expand()
        loading()
        heading.text = message
        option("重试", action = retry).requestFocus()
    }

    fun update(time: Long, duration: Long, buffered: Long, height: Int, buffering: Boolean) {
        timeline.update(time, duration, buffered)
        val resolution = if (height > 0) " · ${height}p" else ""
        val notice = if (buffering) "正在缓冲…   " else ""
        status.text = "$notice$plan$resolution"
    }

    fun caption(text: String) {
        if (subtitle.text != text) subtitle.text = text
    }

    fun playing(value: Boolean, ended: Boolean) {
        series?.playing(value, ended)
        isPlaying = value
        view.keepScreenOn = value
        val title = if (ended) "重播" else if (value) "暂停" else "播放"
        playButton?.display(title, if (value) R.drawable.player_pause else R.drawable.player_play)
        if (playButton?.isFocused == true) focusedLabel.text = title
        if (value) postpone() else reveal()
    }

    fun reveal() {
        if (activity.isInPictureInPictureMode || series?.inline == true) return
        val wasHidden = overlay.visibility != View.VISIBLE
        overlay.visibility = View.VISIBLE
        top.visibility = View.VISIBLE
        subtitleMargin(true)
        if (wasHidden) playButton?.requestFocus()
        postpone()
    }

    fun floating(active: Boolean) {
        if (active) conceal() else reveal()
    }

    private fun subtitleMargin(raised: Boolean) {
        val params = subtitle.layoutParams as FrameLayout.LayoutParams
        val margin = activity.dp(if (raised) 156 else 30)
        if (params.bottomMargin != margin) {
            params.bottomMargin = margin
            subtitle.layoutParams = params
        }
    }

    private fun postpone() {
        activity.main.removeCallbacks(hide)
        if (isPlaying && dialog == null) activity.main.postDelayed(hide, 5000)
    }

    fun pick(title: String, choices: List<String>, current: Int, selected: (Int) -> Unit) {
        val menu = AlertDialog.Builder(activity).setTitle(title)
            .setSingleChoiceItems(choices.toTypedArray(), current) { target, index ->
                target.dismiss()
                if (index != current) selected(index)
            }.create()
        dialog = menu
        menu.setOnDismissListener {
            if (dialog === menu) dialog = null
            postpone()
        }
        menu.show()
        menu.listView.setSelection(current.coerceAtLeast(0))
        postpone()
    }

    fun key(
        event: KeyEvent, toggle: () -> Unit, seek: (Long) -> Unit, next: () -> Unit, previous: () -> Unit,
    ): Boolean {
        if (dialog != null || playButton == null) return false
        if (series?.handlesNavigation(event.keyCode) == true) return false
        val hidden = overlay.visibility == View.GONE
        val code = event.keyCode
        val action: (() -> Unit)? = when (code) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> toggle
            KeyEvent.KEYCODE_MEDIA_PLAY -> ({ if (view.player?.playWhenReady != true) toggle() })
            KeyEvent.KEYCODE_MEDIA_PAUSE -> ({ if (view.player?.playWhenReady == true) toggle() })
            KeyEvent.KEYCODE_MEDIA_NEXT -> next
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> previous
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> ({ seek(10000) })
            KeyEvent.KEYCODE_MEDIA_REWIND -> ({ seek(-10000) })
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (hidden) toggle else null
            else -> null
        }
        if (action != null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                reveal()
                action()
            }
            return true
        }
        if (event.action != KeyEvent.ACTION_DOWN) return false
        postpone()
        if (hidden && code in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT) {
            reveal()
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (timeline.bar.isEnabled && timeline.bar.requestFocus()) return timeline.bar.dispatchKeyEvent(event)
            }
            return true
        }
        return false
    }

    fun close() {
        dialog?.dismiss()
        timeline.bind(null)
        activity.main.removeCallbacks(hide)
    }
}
