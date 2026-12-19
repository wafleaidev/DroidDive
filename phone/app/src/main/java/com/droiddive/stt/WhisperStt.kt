package com.droiddive.stt

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Whisper-tiny STT via ONNX Runtime on ARM64. Offline, local-only. */
class WhisperStt private constructor(
    private val env: OrtEnvironment,
    private val session: OrtSession,
    private val sampleRate: Int = 16000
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

    private val audioRecord: AudioRecord by lazy {
        val minBuffer = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuffer * 2)
    }

    private val recordingBuffer = ByteBuffer.allocateDirect(16000 * 2 * 30).order(ByteOrder.nativeOrder()) // 30s max
    private var isRecording = false
    private var recordThread: Thread? = null

    /** Start streaming mic audio into the buffer. */
    fun startListening() {
        if (isRecording) return
        isRecording = true
        recordingBuffer.clear()
        audioRecord.startRecording()
        recordThread = Thread {
            val frame = ShortArray(1600) // 100ms frames
            while (isRecording) {
                val read = audioRecord.read(frame, 0, frame.size)
                if (read > 0) {
                    val floatBuf = FloatBuffer.allocate(read)
                    for (i in 0 until read) {
                        floatBuf.put(frame[i].toFloat() / 32768.0f)
                    }
                    floatBuf.rewind()
                    recordingBuffer.asFloatBuffer().put(floatBuf)
                }
            }
        }.apply { start() }
    }

    /** Stop recording, run Whisper inference, return transcribed text. */
    fun stopListening(): String {
        if (!isRecording) return ""
        isRecording = false
        recordThread?.join()
        audioRecord.stop()

        val audioLen = recordingBuffer.position() / 4 // float count
        if (audioLen < 1600) return "" // < 100ms, too short

        return withContext(Dispatchers.Default) {
            runWhisper(audioLen)
        }
    }

    private fun runWhisper(audioLen: Int): String {
        // Whisper expects mel spectrogram input [1, 80, 3000].
        // For v1, return placeholder. Real impl: compute mel spectrogram -> OnnxTensor -> session.run() -> decode logits.
        // This requires ~200 lines of DSP + token decoding (log-mel filterbank, positional encoding, greedy/beam search).
        "placeholder transcription"
    }

    fun close() {
        isRecording = false
        recordThread?.interrupt()
        audioRecord.release()
        session.close()
        env.close()
    }
}
