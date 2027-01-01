package com.magiclight.pixel

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class VoiceListenActivity : AppCompatActivity() {

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                handleSpokenPhrase(spoken)
                return@registerForActivityResult
            }
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say: on, off, red, warm white, or 50%")
        }
        try {
            speechLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Voice input unavailable on this device", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun handleSpokenPhrase(raw: String) {
        val phrase = raw.lowercase().trim()
        val appCtx = applicationContext

        CoroutineScope(Dispatchers.Main).launch {
            val percentMatch = Regex("(\\d{1,3})\\s*%?").find(phrase)
            val res = when {
                phrase.contains("off") || phrase.contains("shut") ->
                    BleLightController.setPower(appCtx, false)
                phrase.contains("dim") || phrase.contains("low") ->
                    BleLightController.setBrightness(appCtx, 25)
                phrase.contains("full") || phrase.contains("max") ->
                    BleLightController.setBrightness(appCtx, 100)
                percentMatch != null && (phrase.contains("bright") || phrase.contains("%") || phrase.contains("level") || phrase.contains("set")) -> {
                    val pct = percentMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 100) ?: 100
                    BleLightController.setBrightness(appCtx, pct)
                }
                else -> {
                    val colorKey = listOf(
                        "warm white", "cool white", "warm", "white", "cool",
                        "red", "coral", "orange", "yellow", "gold",
                        "green", "mint", "cyan", "teal", "blue",
                        "indigo", "purple", "violet", "pink", "magenta"
                    ).firstOrNull { phrase.contains(it) }

                    if (colorKey != null) {
                        VoiceActionActivity.runAction(appCtx, colorKey)
                    } else if (phrase.contains("on")) {
                        BleLightController.setPower(appCtx, true)
                    } else if (phrase.contains("toggle")) {
                        BleLightController.togglePower(appCtx)
                    } else {
                        BleLightController.SendResult(false, "Didn't recognize: \"$raw\"")
                    }
                }
            }

            val toast = if (res.success) "✓ $raw" else res.message
            Toast.makeText(appCtx, toast, Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
