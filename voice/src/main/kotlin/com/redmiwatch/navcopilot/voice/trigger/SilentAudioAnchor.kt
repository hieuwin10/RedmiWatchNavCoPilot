package com.redmiwatch.navcopilot.voice.trigger

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * Keeps an ultra-low-volume silent static AudioTrack alive (8000 Hz, volume 0.0001f)
 * so Xiaomi HyperOS does not evict MediaSessionCompat while the screen is locked.
 */
class SilentAudioAnchor {
    private var track: AudioTrack? = null

    fun start() {
        if (track != null) return
        runCatching {
            val sampleRate = 8_000
            val frames = sampleRate / 2 // 500ms loop buffer
            val silentPcm = ByteArray(frames * 2)
            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(silentPcm.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            audioTrack.write(silentPcm, 0, silentPcm.size)
            audioTrack.setLoopPoints(0, frames, -1)
            audioTrack.setVolume(0.0001f)
            audioTrack.play()
            track = audioTrack
        }
    }

    fun stop() {
        val current = track ?: return
        track = null
        runCatching { current.pause() }
        runCatching { current.stop() }
        runCatching { current.release() }
    }
}
