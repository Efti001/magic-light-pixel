package com.magiclight.pixel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class LightMode(val label: String, val usesMic: Boolean = false) {
    WAVY("Wavy", false),
    RAINBOW("Rainbow", false),
    JUMP_7("Color Jump", false),
    SUNSET("Sunset Wave", false),
    CANDLE("Candle", false),
    STROBE("Party Strobe", false),
    MUSIC_BEAT_JUMP("Beat Jump", true),
    MUSIC_WAVE("Music Wave", true)
}

object LightEffectsEngine {
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var activeMode: LightMode? = null
        private set

    @Volatile
    var speed: Int = 55 // 1..100

    @Volatile
    var sensitivity: Int = 60 // 1..100

    private var activeJob: Job? = null
    private var activeSession: BleLightController.StreamSession? = null

    var onStateChanged: ((mode: LightMode?, status: String, color: Int?) -> Unit)? = null

    private val vividPalette = intArrayOf(
        Color.rgb(255, 0, 0),     // Red
        Color.rgb(255, 110, 0),   // Orange
        Color.rgb(255, 220, 0),   // Yellow
        Color.rgb(0, 255, 0),     // Green
        Color.rgb(0, 255, 255),   // Cyan
        Color.rgb(0, 40, 255),    // Blue
        Color.rgb(170, 0, 255),   // Purple
        Color.rgb(255, 0, 170)    // Magenta
    )

    fun start(context: Context, mode: LightMode) {
        stop()
        activeMode = mode
        notifyUi(mode, "Connecting for ${mode.label}...", null)

        val appCtx = context.applicationContext
        activeJob = engineScope.launch {
            val (session, errMsg) = BleLightController.openStreamSession(appCtx)
            if (session == null) {
                activeMode = null
                notifyUi(null, "✗ $errMsg", null)
                return@launch
            }
            activeSession = session
            notifyUi(mode, "♪ Running: ${mode.label}", null)

            try {
                if (mode.usesMic) {
                    runMusicLoop(session, mode)
                } else {
                    runAnimationLoop(session, mode)
                }
            } finally {
                session.close()
                if (activeSession === session) {
                    activeSession = null
                }
                if (activeMode == mode) {
                    activeMode = null
                    notifyUi(null, "Mode stopped", null)
                }
            }
        }
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        activeSession?.close()
        activeSession = null
        if (activeMode != null) {
            activeMode = null
            notifyUi(null, "Mode stopped", null)
        }
    }

    private fun notifyUi(mode: LightMode?, status: String, color: Int?) {
        val cb = onStateChanged ?: return
        engineScope.launch(Dispatchers.Main) {
            cb(mode, status, color)
        }
    }

    private suspend fun runAnimationLoop(session: BleLightController.StreamSession, mode: LightMode) {
        var phase = 0.0
        var stepIndex = 0
        var strobeOn = true

        while (engineScope.isActive && session.isConnected && activeMode == mode) {
            val spd = speed.coerceIn(1, 100)
            val color: Int
            val frameDelayMs: Long

            when (mode) {
                LightMode.RAINBOW -> {
                    val hue = ((phase * 360.0) % 360.0).toFloat()
                    color = Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
                    phase += 0.004 + (spd / 100.0) * 0.028
                    frameDelayMs = 80L
                }
                LightMode.WAVY -> {
                    // Smooth breathing ocean/aurora sine wave
                    val wave = 0.35 + 0.65 * (0.5 + 0.5 * sin(phase * 2.0 * PI))
                    val hue = (180.0 + 95.0 * sin(phase * 0.45 * PI)).toFloat().let { (it + 360f) % 360f }
                    color = Color.HSVToColor(floatArrayOf(hue, 0.95f, wave.toFloat()))
                    phase += 0.012 + (spd / 100.0) * 0.045
                    frameDelayMs = 85L
                }
                LightMode.SUNSET -> {
                    // Warm wave drifting between crimson (0°), orange (28°), gold (45°), and magenta (325°)
                    val wave = 0.45 + 0.55 * (0.5 + 0.5 * sin(phase * 2.0 * PI))
                    val offset = 40.0 * sin(phase * 0.6 * PI)
                    val hue = ((15.0 + offset + 360.0) % 360.0).toFloat()
                    color = Color.HSVToColor(floatArrayOf(hue, 1f, wave.toFloat()))
                    phase += 0.01 + (spd / 100.0) * 0.035
                    frameDelayMs = 85L
                }
                LightMode.JUMP_7 -> {
                    color = vividPalette[stepIndex % vividPalette.size]
                    stepIndex++
                    frameDelayMs = (1400L - (spd * 12L)).coerceIn(140L, 1400L)
                }
                LightMode.CANDLE -> {
                    val flicker = (0.55f + Random.nextFloat() * 0.45f)
                    val hue = 22f + Random.nextFloat() * 14f
                    color = Color.HSVToColor(floatArrayOf(hue, 0.92f, flicker))
                    frameDelayMs = (170L - spd).coerceIn(65L, 170L)
                }
                LightMode.STROBE -> {
                    color = if (strobeOn) {
                        vividPalette[stepIndex++ % vividPalette.size]
                    } else {
                        Color.rgb(0, 0, 0)
                    }
                    strobeOn = !strobeOn
                    frameDelayMs = (420L - (spd * 3L)).coerceIn(85L, 420L)
                }
                else -> {
                    color = Color.WHITE
                    frameDelayMs = 100L
                }
            }

            if (!session.sendColorFrame(color)) break
            notifyUi(mode, "♪ Running: ${mode.label}", color)
            delay(frameDelayMs)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runMusicLoop(session: BleLightController.StreamSession, mode: LightMode) {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(1024)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (e: Exception) {
            notifyUi(null, "✗ Mic error: ${e.message}", null)
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            notifyUi(null, "✗ Could not initialize microphone", null)
            return
        }

        val buffer = ShortArray(1024)
        var rollingAvg = 400.0
        var colorIdx = 0
        var currentHue = 0f
        var lastBeatMs = 0L

        try {
            recorder.startRecording()
            while (engineScope.isActive && session.isConnected && activeMode == mode) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read <= 0) {
                    delay(40L)
                    continue
                }

                // Compute RMS energy for this audio window (~64ms)
                var sumSq = 0.0
                for (i in 0 until read) {
                    val s = buffer[i].toDouble()
                    sumSq += s * s
                }
                val rms = sqrt(sumSq / read)

                // Sensitivity 1..100 maps to beat multiplier 1.85 (less sensitive) down to 1.15 (very sensitive)
                val sens = sensitivity.coerceIn(1, 100)
                val beatMultiplier = 1.85 - (sens / 100.0) * 0.70
                val noiseFloor = (420.0 - sens * 3.0).coerceAtLeast(80.0)

                val now = System.currentTimeMillis()
                val isBeat = rms > noiseFloor && rms > rollingAvg * beatMultiplier && (now - lastBeatMs) >= 160L

                // Update slow rolling average
                rollingAvg = rollingAvg * 0.88 + rms * 0.12

                val outColor: Int = when (mode) {
                    LightMode.MUSIC_BEAT_JUMP -> {
                        if (isBeat) {
                            lastBeatMs = now
                            colorIdx = (colorIdx + 1 + Random.nextInt(2)) % vividPalette.size
                            vividPalette[colorIdx]
                        } else {
                            // Keep current vivid color, gently dimmed between beats
                            val base = vividPalette[colorIdx]
                            val level = ((rms / (rollingAvg * 1.8)).coerceIn(0.28, 1.0)).toFloat()
                            val hsv = FloatArray(3)
                            Color.colorToHSV(base, hsv)
                            Color.HSVToColor(floatArrayOf(hsv[0], 1f, level))
                        }
                    }
                    LightMode.MUSIC_WAVE -> {
                        val energyNorm = ((rms - noiseFloor * 0.5) / (rollingAvg * 2.2 + 200.0)).coerceIn(0.18, 1.0)
                        currentHue = (currentHue + (if (isBeat) 35f else 4f)) % 360f
                        if (isBeat) lastBeatMs = now
                        Color.HSVToColor(floatArrayOf(currentHue, 1f, energyNorm.toFloat()))
                    }
                    else -> Color.WHITE
                }

                if (!session.sendColorFrame(outColor)) break
                val statusLabel = if (isBeat) "♫ BEAT! (${mode.label})" else "♪ Listening (${mode.label})"
                notifyUi(mode, statusLabel, outColor)
                delay(75L)
            }
        } finally {
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            recorder.release()
        }
    }
}
