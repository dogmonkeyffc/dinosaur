package com.monkeydog.dinosaur.mobile

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.monkeydog.dinosaur.android.Accounts

@androidx.media3.common.util.UnstableApi
class OfflinePlayer : Activity() {
    private var player: ExoPlayer? = null
    private var save: (() -> Unit)? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onStart() {
        super.onStart()
        val vault = Accounts(this)
        val account = runCatching { vault.load().firstOrNull { it.key == vault.active } }.getOrNull()
            ?: return finish()
        val store = Offline(this, account)
        val id = intent.getLongExtra("media", 0)
        val uri = store.uri(id) ?: return finish()
        val engine = ExoPlayer.Builder(this).build()
        player = engine
        setContentView(PlayerView(this).apply { player = engine })
        engine.setMediaItem(MediaItem.fromUri(uri), store.position(id))
        engine.addListener(object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                Toast.makeText(this@OfflinePlayer, "离线播放失败 · ${error.errorCode}", Toast.LENGTH_LONG).show()
            }
        })
        save = {
            if (engine.duration > 0) {
                store.save(id, engine.currentPosition, engine.playbackState == Player.STATE_ENDED)
                Thread { store.sync() }.start()
            }
        }
        engine.prepare()
        engine.play()
    }

    override fun onStop() {
        save?.invoke()
        save = null
        player?.release()
        player = null
        super.onStop()
    }
}
