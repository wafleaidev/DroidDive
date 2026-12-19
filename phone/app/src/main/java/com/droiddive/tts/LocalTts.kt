package com.droiddive.tts

import android.content.Context
import android.speech.tts.TextToSpeech

/** Local TTS: Android TextToSpeech as the v1 implementation. */
class LocalTts private constructor(context: Context) {

    private val androidTts: TextToSpeech? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
        TextToSpeech(context) {}
    } else {
        null
    }

    companion object {
        @Volatile private var instance: LocalTts? = null

        fun create(context: Context): LocalTts {
            return instance ?: synchronized(this) {
                instance ?: LocalTts(context.applicationContext).also { instance = it }
            }
        }
    }

    constructor(context: Context) : this(context.applicationContext)

    /** Speak text immediately, flushing any queued speech. */
    fun speak(text: String) {
        androidTts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "DroidDive")
    }

    fun shutdown() {
        androidTts?.shutdown()
    }
}
