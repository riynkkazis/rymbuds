package com.rymbuds.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.SystemClock
import android.view.KeyEvent
import com.rymbuds.app.data.FindTarget
import kotlinx.coroutines.*
import kotlin.math.PI
import kotlin.math.sin

class RymAudioEngine(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    private var beepJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    init {
        runCatching {
            equalizer = Equalizer(0, 0).apply { enabled = true }
            bassBoost = BassBoost(0, 0).apply { enabled = true }
            virtualizer = Virtualizer(0, 0).apply { enabled = true }
        }
    }

    fun getNormalizedVolume(): Float {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return current.toFloat() / max.toFloat()
    }

    fun setNormalizedVolume(fraction: Float) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (fraction.coerceIn(0f, 1f) * max).toInt()
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
    }

    fun dispatchMediaKey(keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        runCatching {
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        }
    }

    fun applyEqualizerBands(bandsDb: List<Float>) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val minLevel = range[0].toInt()
            val maxLevel = range[1].toInt()
            val count = eq.numberOfBands.toInt()
            for (i in 0 until count) {
                val mappedIndex = i.coerceAtMost(bandsDb.lastIndex)
                val millibels = (bandsDb[mappedIndex] * 100f).toInt().coerceIn(minLevel, maxLevel)
                eq.setBandLevel(i.toShort(), millibels.toShort())
            }
        }
    }

    fun applyBassBoost(fraction: Float) {
        runCatching {
            val strength = (fraction.coerceIn(0f, 1f) * 1000f).toInt().toShort()
            bassBoost?.setStrength(strength)
        }
    }

    fun applyVirtualizer(fraction: Float) {
        runCatching {
            val strength = (fraction.coerceIn(0f, 1f) * 1000f).toInt().toShort()
            virtualizer?.setStrength(strength)
        }
    }

    fun startFindBeep(target: FindTarget) {
        stopFindBeep()
        beepJob = scope.launch {
            val sampleRate = 44100
            val durationSamples = sampleRate / 4
            val buffer = ShortArray(durationSamples * 2) // Stereo PCM16
            val freq = 2600.0
            val leftGain = if (target == FindTarget.RIGHT) 0.0 else 1.0
            val rightGain = if (target == FindTarget.LEFT) 0.0 else 1.0

            for (i in 0 until durationSamples) {
                val env = if (i < 600) i / 600.0 else if (i > durationSamples - 600) (durationSamples - i) / 600.0 else 1.0
                val sample = sin(2.0 * PI * freq * i / sampleRate) * 28000.0 * env
                buffer[i * 2] = (sample * leftGain).toInt().toShort()
                buffer[i * 2 + 1] = (sample * rightGain).toInt().toShort()
            }

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(buffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            try {
                while (isActive) {
                    track.write(buffer, 0, buffer.size)
                    track.stop()
                    track.reloadStaticData()
                    track.play()
                    delay(650)
                }
            } finally {
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }
    }

    fun stopFindBeep() {
        beepJob?.cancel()
        beepJob = null
    }

    fun release() {
        stopFindBeep()
        scope.cancel()
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
    }
}
