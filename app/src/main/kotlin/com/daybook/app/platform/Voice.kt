package com.daybook.app.platform

import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import java.io.File

/** With a Groq key we record and send to Whisper; without one the phone recognises speech itself. */
class Voice(private val c: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var speech: SpeechRecognizer? = null

    val onDeviceAvailable get() = SpeechRecognizer.isOnDeviceRecognitionAvailable(c)

    fun record() {
        val out = File(c.filesDir, "voice-${System.currentTimeMillis()}.m4a")
        recorder = MediaRecorder(c).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(16_000)
            setAudioEncodingBitRate(64_000)
            setMaxDuration(120_000)
            setOutputFile(out.path)
            prepare()
            start()
        }
        file = out
    }

    /** Loudness from 0 to 1, for the waveform. */
    fun level(): Float = ((recorder?.maxAmplitude ?: 0) / 12_000f).coerceIn(0f, 1f)

    fun stopRecording(): File? {
        val r = recorder ?: return null
        recorder = null
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        return file?.takeIf { ok } ?: run { file?.delete(); null }
    }

    fun listen(onText: (String) -> Unit, onEnd: () -> Unit) {
        speech = SpeechRecognizer.createOnDeviceSpeechRecognizer(c).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle) {
                    results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onText)
                    onEnd()
                }
                override fun onError(error: Int) {
                    Toast.makeText(c, "The phone could not recognise that. Add a Groq key for better voice.", Toast.LENGTH_LONG).show()
                    onEnd()
                }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            )
        }
    }

    fun release() {
        stopRecording()?.delete()
        speech?.destroy()
        speech = null
    }
}
