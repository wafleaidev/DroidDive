package com.droiddive.stt

import android.content.Context
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Whisper-tiny/base STT via ONNX Runtime on ARM64. Offline, local-only. */
class WhisperStt private constructor(
    private val env: OrtEnvironment,
    private val session: OrtSession
) {

    companion object {
        @Volatile private var instance: WhisperStt? = null

        fun create(context: Context): WhisperStt {
            return instance ?: synchronized(this) {
                instance ?: WhisperStt(
                    OrtEnvironment.getEnvironment(),
                    OrtEnvironment.getEnvironment().createSession(
                        context.assets.openFd("whisper-tiny.en.onnx").fileDescriptor,
                        OrtSession.Session.Options()
                    )
                ).also { instance = it }
            }
        }
    }

    /** Record audio from the mic, run Whisper, return transcribed text. */
    suspend fun listenAndTranscribe(): String = withContext(Dispatchers.Default) {
        // TODO: Wire Android AudioRecord + 16k mono PCM -> OnnxTensor(float[1, N])
        // -> session.run(...) -> greedy decode -> text.
        // Real implementation needs ~150 lines of audio buffer handling.
        ""
    }

    fun startListening() {
        // TODO: Begin streaming mic audio into a buffer.
    }

    fun stopListening(): String {
        // TODO: Stop recording, run full transcription, return text.
        ""
    }

    fun close() {
        session.close()
        env.close()
    }
}
