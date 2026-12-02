package com.example.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Plays a warm welcoming musical fanfare during the Splash screen, and if the store owner
 * has imported a real human-recorded commercial voice clip (MP3/WAV/M4A) in Settings, plays
 * that real recording directly without any synthetic AI TTS voice.
 */
class SplashAudioPlayer(
    private val scope: CoroutineScope
) {
    @Volatile
    var isMuted: Boolean = false
        private set

    private var musicJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activeTrack: AudioTrack? = null

    fun setMuted(muted: Boolean) {
        isMuted = muted
        if (muted) {
            stopAll()
        }
    }

    fun playWelcomeSequence(
        context: Context,
        customHumanAudioPathOrUri: String?,
        muted: Boolean
    ) {
        isMuted = muted
        stopAll()
        if (muted) return

        val hasCustomAudio = !customHumanAudioPathOrUri.isNullOrBlank()
        musicJob = scope.launch(Dispatchers.IO) {
            if (hasCustomAudio) {
                playCustomAudioFile(context, customHumanAudioPathOrUri!!)
            }
            if (isActive && !isMuted) {
                playWarmWelcomeMelodyPcm(softDuck = hasCustomAudio)
            }
        }
    }

    private fun playCustomAudioFile(context: Context, pathOrUri: String) {
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                val file = File(pathOrUri)
                if (file.exists()) {
                    setDataSource(file.absolutePath)
                } else {
                    setDataSource(context, Uri.parse(pathOrUri))
                }
                setVolume(0.95f, 0.95f)
                prepare()
                start()
            }
            mediaPlayer = mp
        }
    }

    private suspend fun playWarmWelcomeMelodyPcm(softDuck: Boolean) {
        runCatching {
            val sampleRate = 22050
            val durationSec = 2.95
            val count = (sampleRate * durationSec).toInt()
            val samples = ShortArray(count)

            // Warm ascending welcoming chord progression: C4 - E4 - G4 - B4 - D5 - G5
            val noteFreqs = doubleArrayOf(261.63, 329.63, 392.00, 493.88, 587.33, 783.99)
            val noteStarts = doubleArrayOf(0.05, 0.24, 0.44, 0.66, 0.90, 1.18)
            val volumeGain = if (softDuck) 0.22 else 0.46

            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                var mix = 0.0

                // Soft warm ambient chord pad underneath
                val padEnv = (sin(PI * (t / durationSec).coerceIn(0.0, 1.0))).let { it * it }
                mix += (0.28 * sin(2.0 * PI * 130.81 * t) +
                    0.20 * sin(2.0 * PI * 196.00 * t) +
                    0.16 * sin(2.0 * PI * 261.63 * t)) * padEnv

                // Warm bell-piano welcoming arpeggio notes
                for (n in noteFreqs.indices) {
                    val dt = t - noteStarts[n]
                    if (dt >= 0.0) {
                        val f = noteFreqs[n]
                        val attack = (dt / 0.018).coerceIn(0.0, 1.0)
                        val decay = exp(-dt * 2.1)
                        val env = attack * decay
                        val harmonicTone = 0.65 * sin(2.0 * PI * f * dt) +
                            0.24 * sin(2.0 * PI * (f * 2.0) * dt) * exp(-dt * 3.5) +
                            0.11 * sin(2.0 * PI * (f * 3.0) * dt) * exp(-dt * 5.0)
                        mix += harmonicTone * env * 0.44
                    }
                }

                // Gentle final fade-out tail
                val tailFade = if (t > durationSec - 0.35) {
                    ((durationSec - t) / 0.35).coerceIn(0.0, 1.0)
                } else 1.0

                val scaled = (mix * volumeGain * tailFade).coerceIn(-0.95, 0.95)
                samples[i] = (scaled * Short.MAX_VALUE).toInt().toShort()
            }

            val byteCount = samples.size * 2
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(byteCount)

            val track = AudioTrack.Builder()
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
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            activeTrack = track
            track.write(samples, 0, samples.size)
            track.play()
            delay((durationSec * 1000.0).toLong() + 80L)
        }.also {
            runCatching { activeTrack?.stop() }
            runCatching { activeTrack?.release() }
            activeTrack = null
        }
    }

    fun stopAll() {
        musicJob?.cancel()
        musicJob = null
        runCatching { activeTrack?.stop() }
        runCatching { activeTrack?.release() }
        activeTrack = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }
}
