package com.droiddive.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession

/** Local TTS: Piper/Kokoro ONNX preferred, Android TTS fallback. */
class LocalTts private constructor(context: Context) {

    private val androidTts: TextToSpeech? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
        TextToSpeech(context) {}
    } else {
        null
    }

    private val ortEnv: OrtEnvironment? = OrtEnvironment.getEnvironment().takeIf { /* ONNX model bundled */ false }

    companion object {
        @Volatile private var instance: LocalTts? = null

        fun create(context: Context): LocalTts {
            return instance ?: synchronized(this) {
                instance ?: LocalTts(context.applicationContext).also { instance = it }
            }
        }
    }

    constructor(context: Context) : this(context.applicationContext)

    /** Speak text immediately. Blocks briefly until queued. */
    fun speak(text: String) {
        androidTts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "DroidDive")
        // If using ONNX: generate waveform -> AudioTrack.play()
    }

    fun shutdown() {
        androidTts?.shutdown()
        ortEnv?.close()
    }
}
