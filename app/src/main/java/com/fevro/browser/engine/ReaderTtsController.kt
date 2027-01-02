package com.fevro.browser.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.fevro.browser.viewmodel.ReaderArticle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class ReaderTtsUiState(
    val isBarVisible: Boolean = false,
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val activeBlockIndex: Int = -1, // -1 = none/title, 0..N-1 = article.blocks index
    val totalBlocks: Int = 0,
    val speechRate: Float = 1.0f,
    val errorMessage: String? = null
)

/**
 * On-device Android TextToSpeech controller for Reader Mode.
 * Supports Play/Pause, Next/Previous paragraph skip, speech rate cycling (0.75x..2.0x),
 * and live paragraph-index tracking for synchronized highlighting and auto-scrolling.
 */
class ReaderTtsController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var currentArticleUrl: String = ""
    private var currentArticleTitle: String = "Fevro Reader"
    private var currentArticleSubtitle: String = "Read Aloud"
    private var speechSegments: List<Pair<Int, String>> = emptyList() // Pair(blockIndex or -1 for title, text)
    private var currentSegmentPos: Int = 0
    private var pendingAutoPlay: Boolean = false
    private val audioManager: AudioManager? =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: Any? = null
    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                mainHandler.post { pause() }
            }
        }
    }

    private val _state = MutableStateFlow(ReaderTtsUiState())
    val state: StateFlow<ReaderTtsUiState> = _state.asStateFlow()

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val (granted, req) = Api26AudioFocus.request(am, audioFocusRequest, audioFocusChangeListener)
            audioFocusRequest = req
            granted
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                audioFocusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Api26AudioFocus.abandon(am, audioFocusRequest)
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(audioFocusChangeListener)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private object Api26AudioFocus {
        fun request(
            am: AudioManager,
            existing: Any?,
            listener: AudioManager.OnAudioFocusChangeListener
        ): Pair<Boolean, AudioFocusRequest> {
            val req = (existing as? AudioFocusRequest) ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(listener)
                .build()
            return (am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) to req
        }

        fun abandon(am: AudioManager, existing: Any?) {
            val req = existing as? AudioFocusRequest ?: return
            am.abandonAudioFocusRequest(req)
        }
    }

    private fun syncLockScreenMedia(isPlaying: Boolean) {
        BrowserMediaHub.updateMedia(
            context = context,
            source = BrowserMediaSource.TTS,
            tabId = "reader_tts",
            title = currentArticleTitle,
            subtitle = currentArticleSubtitle,
            isPlaying = isPlaying,
            supportsSkip = true
        )
    }

    private fun ensureInitialized() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    val langResult = engine?.setLanguage(Locale.getDefault())
                    if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine?.setLanguage(Locale.US)
                    }
                    engine?.setSpeechRate(_state.value.speechRate)
                    engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            val pos = utteranceId?.removePrefix("seg_")?.toIntOrNull() ?: return
                            mainHandler.post {
                                currentSegmentPos = pos
                                val blockIdx = speechSegments.getOrNull(pos)?.first ?: -1
                                _state.update {
                                    it.copy(
                                        isSpeaking = true,
                                        isPaused = false,
                                        activeBlockIndex = blockIdx
                                    )
                                }
                                syncLockScreenMedia(isPlaying = true)
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            val pos = utteranceId?.removePrefix("seg_")?.toIntOrNull() ?: return
                            mainHandler.post {
                                if (!_state.value.isSpeaking) return@post
                                val nextPos = pos + 1
                                if (nextPos < speechSegments.size) {
                                    speakFromPosition(nextPos)
                                } else {
                                    currentSegmentPos = 0
                                    _state.update {
                                        it.copy(
                                            isSpeaking = false,
                                            isPaused = false,
                                            activeBlockIndex = -1
                                        )
                                    }
                                    BrowserMediaHub.stopMedia(context, BrowserMediaSource.TTS)
                                    abandonAudioFocus()
                                }
                            }
                        }

                        private fun handleUtteranceError() {
                            mainHandler.post {
                                _state.update {
                                    it.copy(
                                        isSpeaking = false,
                                        isPaused = false,
                                        errorMessage = "Audio playback interrupted"
                                    )
                                }
                                BrowserMediaHub.stopMedia(context, BrowserMediaSource.TTS)
                                abandonAudioFocus()
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            handleUtteranceError()
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            handleUtteranceError()
                        }
                    })
                    _state.update { it.copy(isReady = true, errorMessage = null) }
                    if (pendingAutoPlay && speechSegments.isNotEmpty()) {
                        pendingAutoPlay = false
                        speakFromPosition(currentSegmentPos.coerceIn(0, speechSegments.lastIndex))
                    }
                } else {
                    _state.update {
                        it.copy(
                            isReady = false,
                            isSpeaking = false,
                            errorMessage = "Text-to-speech engine unavailable on this device"
                        )
                    }
                }
            }
        }
    }

    fun prepareArticle(article: ReaderArticle?) {
        if (article == null) {
            stopAndHide()
            return
        }
        if (currentArticleUrl != article.url) {
            tts?.stop()
            currentArticleUrl = article.url
            currentArticleTitle = article.title.trim().ifBlank { "Fevro Reader" }
            currentArticleSubtitle = article.siteName.trim()
                .ifBlank { SwiftShieldEngine.normalizeHost(article.url) }
                .ifBlank { "Read Aloud" }
            val segments = mutableListOf<Pair<Int, String>>()
            if (article.title.isNotBlank()) {
                segments.add(-1 to article.title)
            }
            article.blocks.forEachIndexed { index, block ->
                val clean = block.text.trim()
                if (clean.isNotEmpty()) {
                    segments.add(index to clean)
                }
            }
            speechSegments = segments
            currentSegmentPos = 0
            _state.update {
                it.copy(
                    isSpeaking = false,
                    isPaused = false,
                    activeBlockIndex = -1,
                    totalBlocks = article.blocks.size,
                    errorMessage = null
                )
            }
        }
    }

    fun toggleBarVisibility(article: ReaderArticle?) {
        if (article == null) return
        prepareArticle(article)
        val willShow = !_state.value.isBarVisible
        if (willShow) {
            _state.update { it.copy(isBarVisible = true, errorMessage = null) }
            ensureInitialized()
            if (_state.value.isReady) {
                if (!_state.value.isSpeaking) {
                    speakFromPosition(currentSegmentPos.coerceIn(0, (speechSegments.size - 1).coerceAtLeast(0)))
                }
            } else {
                pendingAutoPlay = true
            }
        } else {
            stopAndHide()
        }
    }

    fun play(article: ReaderArticle?) {
        if (article != null) {
            prepareArticle(article)
        }
        if (speechSegments.isEmpty()) return
        if (_state.value.isSpeaking) return
        _state.update { it.copy(isBarVisible = true, errorMessage = null) }
        ensureInitialized()
        if (_state.value.isReady) {
            speakFromPosition(currentSegmentPos.coerceIn(0, (speechSegments.size - 1).coerceAtLeast(0)))
        } else {
            pendingAutoPlay = true
        }
    }

    fun pause() {
        if (!_state.value.isSpeaking) return
        tts?.stop()
        abandonAudioFocus()
        _state.update { it.copy(isSpeaking = false, isPaused = true) }
        syncLockScreenMedia(isPlaying = false)
    }

    fun togglePlayPause(article: ReaderArticle?) {
        if (article == null) return
        prepareArticle(article)
        if (_state.value.isSpeaking) {
            pause()
        } else {
            play(article)
        }
    }

    fun skipNext() {
        if (speechSegments.isEmpty()) return
        val next = (currentSegmentPos + 1).coerceAtMost(speechSegments.lastIndex)
        currentSegmentPos = next
        if (_state.value.isReady) {
            speakFromPosition(next)
        }
    }

    fun skipPrevious() {
        if (speechSegments.isEmpty()) return
        val prev = (currentSegmentPos - 1).coerceAtLeast(0)
        currentSegmentPos = prev
        if (_state.value.isReady) {
            speakFromPosition(prev)
        }
    }

    fun cycleSpeechRate() {
        val current = _state.value.speechRate
        val idx = SPEED_PRESETS.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
        val nextRate = SPEED_PRESETS[(idx + 1) % SPEED_PRESETS.size]
        tts?.setSpeechRate(nextRate)
        _state.update { it.copy(speechRate = nextRate) }
        if (_state.value.isSpeaking && speechSegments.isNotEmpty()) {
            speakFromPosition(currentSegmentPos.coerceIn(0, speechSegments.lastIndex))
        }
    }

    fun stopAndHide() {
        pendingAutoPlay = false
        tts?.stop()
        abandonAudioFocus()
        currentSegmentPos = 0
        _state.update {
            it.copy(
                isBarVisible = false,
                isSpeaking = false,
                isPaused = false,
                activeBlockIndex = -1,
                errorMessage = null
            )
        }
        BrowserMediaHub.stopMedia(context, BrowserMediaSource.TTS)
    }

    fun release() {
        pendingAutoPlay = false
        tts?.stop()
        tts?.shutdown()
        tts = null
        abandonAudioFocus()
        BrowserMediaHub.stopMedia(context, BrowserMediaSource.TTS)
    }

    private fun speakFromPosition(pos: Int) {
        val engine = tts ?: return
        val segment = speechSegments.getOrNull(pos) ?: return
        requestAudioFocus()
        currentSegmentPos = pos
        engine.setSpeechRate(_state.value.speechRate)
        val params = Bundle()
        val textChunk = segment.second.take(3500)
        _state.update {
            it.copy(
                isSpeaking = true,
                isPaused = false,
                activeBlockIndex = segment.first,
                errorMessage = null
            )
        }
        syncLockScreenMedia(isPlaying = true)
        engine.speak(textChunk, TextToSpeech.QUEUE_FLUSH, params, "seg_$pos")
    }

    companion object {
        val SPEED_PRESETS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    }
}
