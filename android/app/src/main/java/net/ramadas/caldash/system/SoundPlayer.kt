package net.ramadas.caldash.system

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import net.ramadas.caldash.R
import net.ramadas.caldash.data.settings.ReminderSound

class SoundPlayer(private val context: Context) {
    private var player: MediaPlayer? = null

    fun play(sound: ReminderSound) {
        stop()
        val res = when (sound) {
            ReminderSound.CHIME -> R.raw.sound_chime
            ReminderSound.MARIMBA -> R.raw.sound_marimba
            ReminderSound.BELL -> R.raw.sound_bell
            ReminderSound.BUBBLE -> R.raw.sound_bubble
            ReminderSound.HARP -> R.raw.sound_harp
            ReminderSound.KALIMBA -> R.raw.sound_kalimba
            ReminderSound.DOORBELL -> R.raw.sound_doorbell
            ReminderSound.TWINKLE -> R.raw.sound_twinkle
            ReminderSound.BOWL -> R.raw.sound_bowl
            ReminderSound.PIZZICATO -> R.raw.sound_pizzicato
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        player = MediaPlayer.create(context, res, attrs, 0)?.apply {
            setOnCompletionListener { it.release(); if (player === it) player = null }
            start()
        }
    }

    fun stop() {
        player?.runCatching { stop(); release() }
        player = null
    }
}
