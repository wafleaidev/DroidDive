package com.droiddive

import android.app.Application
import com.droiddive.stt.WhisperStt
import com.droiddive.tts.LocalTts

class DroidDiveApp : Application() {

    val stt: WhisperStt by lazy { WhisperStt(this) }
    val tts: LocalTts by lazy { LocalTts(this) }

    override fun onCreate() {
        super.onCreate()
    }
}
