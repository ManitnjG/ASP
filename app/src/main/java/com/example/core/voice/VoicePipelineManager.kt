package com.example.core.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.core.model.SupportedLanguage
import com.example.core.protocol.FreefallEventBus
import com.example.core.security.EndpointSecurityValidator
import com.example.core.security.UrlValidationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "VoicePipeline"

object StopPhraseDetector {
    private val stopPhrases = listOf(
        "emergency stop",
        "stop freefall",
        "stop now",
        "cancel task",
        "halt",
        "stop",
        "cancel",
        "நிறுத்து", // Tamil
        "रुको",     // Hindi
        "ఆపు",      // Telugu
        "നിർത്തുക", // Malayalam
        "ನಿಲ್ಲಿಸು"   // Kannada
    )

    fun isStopCommand(transcript: String): Boolean {
        val clean = transcript.trim().lowercase().trimEnd('.', '!', '?')
        if (clean.isEmpty()) return false
        return stopPhrases.any { phrase ->
            clean == phrase || clean.startsWith("$phrase ") || clean.endsWith(" $phrase")
        }
    }
}

class VoicePipelineManager(
    private val context: Context,
    private val eventBus: FreefallEventBus
) {
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _finalTranscript = MutableStateFlow("")
    val finalTranscript: StateFlow<String> = _finalTranscript.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _isSpeechDetected = MutableStateFlow(false)
    val isSpeechDetected: StateFlow<Boolean> = _isSpeechDetected.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<String>>(emptyList())
    val availableVoices: StateFlow<List<String>> = _availableVoices.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var onFinalCallback: ((String) -> Unit)? = null
    private var onStopCallback: (() -> Unit)? = null

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    fun initTts() {
        if (tts != null) return
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    val voices = tts?.voices
                        ?.map { it.name }
                        ?.sorted()
                        ?.take(24)
                        .orEmpty()
                    _availableVoices.value = voices
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                        }
                    })
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "TTS initialization failed", e)
        }
    }

    fun isRecognizerAvailable(): Boolean =
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)

    fun startListening(
        language: SupportedLanguage,
        onFinal: (String) -> Unit,
        onStopDetected: () -> Unit
    ) {
        stopSpeaking()
        onFinalCallback = onFinal
        onStopCallback = onStopDetected
        _lastError.value = null
        _partialTranscript.value = ""

        if (!isRecognizerAvailable()) {
            _lastError.value = "Speech recognition service is unavailable on this device. Use text input or configure Local Whisper."
            return
        }

        try {
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(createListener())
                }
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.bcp47)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.bcp47)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }
            speechRecognizer?.startListening(intent)
            _isListening.value = true
            eventBus.emit("audio.vad", "listening:${language.bcp47}")
        } catch (e: Exception) {
            _isListening.value = false
            _lastError.value = e.localizedMessage ?: "Failed to start microphone."
            Log.e(TAG, "startListening failed", e)
        }
    }

    fun stopListening() {
        runCatching { speechRecognizer?.stopListening() }
        _isListening.value = false
        _isSpeechDetected.value = false
        _audioLevel.value = 0f
    }

    fun cancelListening() {
        runCatching { speechRecognizer?.cancel() }
        _isListening.value = false
        _isSpeechDetected.value = false
        _audioLevel.value = 0f
        _partialTranscript.value = ""
    }

    fun speak(text: String, language: SupportedLanguage, rate: Float, voiceName: String) {
        if (!ttsReady || text.isBlank()) return
        try {
            tts?.language = Locale.forLanguageTag(language.bcp47)
            tts?.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
            if (voiceName.isNotBlank()) {
                tts?.voices?.firstOrNull { it.name == voiceName }?.let { tts?.voice = it }
            }
            val clean = text.take(450)
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
            _isSpeaking.value = true
        } catch (e: Exception) {
            Log.e(TAG, "TTS speak failed", e)
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    suspend fun probeWhisperEndpoint(rawUrl: String, allowLocalHttp: Boolean): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val check = EndpointSecurityValidator.validateBaseUrl(rawUrl, allowLocalHttp)
            if (check is UrlValidationResult.Invalid) return@withContext false to check.reason
            val url = (check as UrlValidationResult.Valid).normalizedUrl
            runCatching {
                val req = Request.Builder().url(url).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful || resp.code == 405) {
                        true to "Whisper server reachable (HTTP ${resp.code})"
                    } else {
                        false to "Whisper server returned HTTP ${resp.code}"
                    }
                }
            }.getOrElse { e ->
                false to (e.localizedMessage ?: "Whisper server unreachable.")
            }
        }

    private fun createListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
            _lastError.value = null
        }

        override fun onBeginningOfSpeech() {
            _isSpeechDetected.value = true
        }

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _audioLevel.value = normalized
            _isSpeechDetected.value = normalized > 0.25f
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _isSpeechDetected.value = false
            _audioLevel.value = 0f
        }

        override fun onError(error: Int) {
            _isListening.value = false
            _isSpeechDetected.value = false
            _audioLevel.value = 0f
            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition."
                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Try speaking again."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                else -> "Speech recognition error ($error)."
            }
            _lastError.value = message
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _isSpeechDetected.value = false
            _audioLevel.value = 0f
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (text.isNotEmpty()) {
                _finalTranscript.value = text
                _partialTranscript.value = text
                eventBus.emit("audio.final", text)
                if (StopPhraseDetector.isStopCommand(text)) {
                    onStopCallback?.invoke()
                } else {
                    onFinalCallback?.invoke(text)
                }
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (text.isNotEmpty()) {
                _partialTranscript.value = text
                eventBus.emit("audio.partial", text)
                if (StopPhraseDetector.isStopCommand(text)) {
                    cancelListening()
                    onStopCallback?.invoke()
                }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    fun release() {
        cancelListening()
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        ttsReady = false
    }
}
