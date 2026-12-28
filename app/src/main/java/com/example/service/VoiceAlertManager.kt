package com.example.service

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import java.util.Locale

class VoiceAlertManager(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var toneGenerator: ToneGenerator? = null
    private var isReady = false
    private var lastAlertKey: String? = null
    private var lastSpokenTimeMs: Long = 0L
    private var lastBeepTimeMs: Long = 0L

    init {
        tts = TextToSpeech(context.applicationContext, this)
        toneGenerator = runCatching {
            ToneGenerator(AudioManager.STREAM_ALARM, 88)
        }.getOrNull()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val viLocale = Locale.forLanguageTag("vi-VN")
            val langResult = tts?.setLanguage(viLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                langResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                tts?.setLanguage(Locale.getDefault())
            }
            tts?.setSpeechRate(1.05f)
            isReady = true
        }
    }

    fun playDangerBeep() {
        val now = System.currentTimeMillis()
        if ((now - lastBeepTimeMs) < 3_000L) return
        lastBeepTimeMs = now
        runCatching {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 320)
        }
    }

    fun speakWithCooldown(
        alertKey: String,
        message: String,
        playBeep: Boolean = false,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS
    ) {
        val now = System.currentTimeMillis()
        if (alertKey == lastAlertKey && (now - lastSpokenTimeMs) < cooldownMs) return
        lastAlertKey = alertKey
        lastSpokenTimeMs = now

        if (playBeep) {
            playDangerBeep()
        }
        if (isReady) {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, alertKey)
        }
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        isReady = false
        tts?.stop()
        tts?.shutdown()
        tts = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 15_000L
    }
}
