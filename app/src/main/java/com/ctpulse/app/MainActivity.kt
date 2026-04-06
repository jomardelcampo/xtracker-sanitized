package com.X.tracker

import android.content.Context
import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private lateinit var activityResultSender: ActivityResultSender
    private var backgroundPlayer: MediaPlayer? = null
    private var isMusicEnabled by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        isMusicEnabled = prefs.getBoolean(KEY_MUSIC_ENABLED, true)
        activityResultSender = ActivityResultSender(this)
        backgroundPlayer = MediaPlayer.create(this, R.raw.background_music)?.apply {
            isLooping = true
            setVolume(0.35f, 0.35f)
        }
        setContent {
            CtPulseRoot(
                activityResultSender = activityResultSender,
                isMusicEnabled = isMusicEnabled,
                onToggleMusic = {
                    isMusicEnabled = !isMusicEnabled
                    prefs.edit().putBoolean(KEY_MUSIC_ENABLED, isMusicEnabled).apply()
                    syncMusicPlayback()
                },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        syncMusicPlayback()
    }

    override fun onStop() {
        runCatching {
            if (backgroundPlayer?.isPlaying == true) {
                backgroundPlayer?.pause()
            }
        }
        super.onStop()
    }

    override fun onDestroy() {
        backgroundPlayer?.release()
        backgroundPlayer = null
        super.onDestroy()
    }

    private fun syncMusicPlayback() {
        runCatching {
            if (isMusicEnabled) {
                if (backgroundPlayer?.isPlaying != true) {
                    backgroundPlayer?.start()
                }
            } else if (backgroundPlayer?.isPlaying == true) {
                backgroundPlayer?.pause()
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "xtracker_prefs"
        private const val KEY_MUSIC_ENABLED = "music_enabled"
    }
}
