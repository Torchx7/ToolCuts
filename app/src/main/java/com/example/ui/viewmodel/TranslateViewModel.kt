package com.example.ui.viewmodel

import android.app.Application
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.LanguageOption
import com.example.core.ToolCutsContainer
import com.example.data.local.TranslationHistoryEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

data class TranslateUiState(
    val sourceText: String = "",
    val translatedText: String = "",
    val sourceCode: String = "auto",
    val targetCode: String = "es",
    val detectedSourceName: String? = null,
    val isTranslating: Boolean = false,
    val modelDownloadingCode: String? = null,
    val errorMessage: String? = null,
    val languages: List<LanguageOption> = emptyList(),
    val downloadedCodes: Set<String> = emptySet(),
    val ttsReady: Boolean = false
)

class TranslateViewModel(application: Application) : AndroidViewModel(application) {

    private val container = ToolCutsContainer.get(application)
    private val translatorManager = container.translatorManager
    private val repository = container.repository
    private val preferences = container.preferences

    private val _uiState = MutableStateFlow(
        TranslateUiState(languages = translatorManager.supportedLanguages)
    )
    val uiState: StateFlow<TranslateUiState> = _uiState.asStateFlow()

    val history: StateFlow<List<TranslationHistoryEntity>> = repository.translationHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(application) { status ->
            _uiState.value = _uiState.value.copy(ttsReady = status == TextToSpeech.SUCCESS)
        }
        viewModelScope.launch {
            val savedSource = preferences.sourceLanguageCode.first()
            val savedTarget = preferences.targetLanguageCode.first()
            _uiState.value = _uiState.value.copy(sourceCode = savedSource, targetCode = savedTarget)
            refreshDownloadedModels()
        }
    }

    fun refreshDownloadedModels() {
        viewModelScope.launch {
            val downloaded = translatorManager.getDownloadedLanguageCodes()
            val updated = translatorManager.supportedLanguages.map {
                it.copy(isDownloaded = it.code in downloaded)
            }
            _uiState.value = _uiState.value.copy(
                downloadedCodes = downloaded,
                languages = updated
            )
        }
    }

    fun updateSourceText(text: String) {
        _uiState.value = _uiState.value.copy(sourceText = text, errorMessage = null)
    }

    fun setSourceLanguage(code: String) {
        _uiState.value = _uiState.value.copy(sourceCode = code, detectedSourceName = null)
        viewModelScope.launch { preferences.setSourceLanguage(code) }
    }

    fun setTargetLanguage(code: String) {
        _uiState.value = _uiState.value.copy(targetCode = code)
        viewModelScope.launch { preferences.setTargetLanguage(code) }
        if (_uiState.value.sourceText.isNotBlank()) {
            translate()
        }
    }

    fun swapLanguages() {
        val current = _uiState.value
        if (current.sourceCode == "auto") return
        val newSource = current.targetCode
        val newTarget = current.sourceCode
        val newSourceText = current.translatedText.ifBlank { current.sourceText }
        _uiState.value = current.copy(
            sourceCode = newSource,
            targetCode = newTarget,
            sourceText = newSourceText,
            translatedText = if (current.translatedText.isNotBlank()) current.sourceText else ""
        )
        viewModelScope.launch {
            preferences.setSourceLanguage(newSource)
            preferences.setTargetLanguage(newTarget)
        }
    }

    fun translate() {
        val st = _uiState.value
        if (st.sourceText.isBlank()) {
            _uiState.value = st.copy(errorMessage = "Enter or dictate text to translate.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isTranslating = true, errorMessage = null)
            val result = translatorManager.translateText(
                text = st.sourceText,
                sourceCode = st.sourceCode,
                targetCode = st.targetCode
            )
            result.onSuccess { out ->
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    translatedText = out.translatedText,
                    detectedSourceName = out.detectedSourceName,
                    errorMessage = null
                )
                refreshDownloadedModels()
                repository.addTranslation(
                    sourceLangCode = out.detectedSourceCode,
                    sourceLangName = out.detectedSourceName,
                    targetLangCode = st.targetCode,
                    targetLangName = translatorManager.displayNameFor(st.targetCode),
                    sourceText = st.sourceText.trim(),
                    translatedText = out.translatedText
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    errorMessage = err.localizedMessage ?: "Translation failed. Check network for first-time language model download."
                )
            }
        }
    }

    fun downloadModel(code: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(modelDownloadingCode = code, errorMessage = null)
            translatorManager.downloadLanguageModel(code)
                .onSuccess { refreshDownloadedModels() }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = err.localizedMessage ?: "Model download failed"
                    )
                }
            _uiState.value = _uiState.value.copy(modelDownloadingCode = null)
        }
    }

    fun deleteModel(code: String) {
        viewModelScope.launch {
            translatorManager.deleteLanguageModel(code)
            refreshDownloadedModels()
        }
    }

    fun speakTranslated() {
        val text = _uiState.value.translatedText
        if (text.isBlank()) return
        val engine = tts
        if (engine == null || !_uiState.value.ttsReady) {
            _uiState.value = _uiState.value.copy(errorMessage = "Text-to-speech engine is not ready.")
            return
        }
        val locale = Locale.forLanguageTag(_uiState.value.targetCode)
        val result = engine.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Voice playback isn't installed for ${displayNameFor(_uiState.value.targetCode)}."
            )
            return
        }
        _uiState.value = _uiState.value.copy(errorMessage = null)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "toolcuts_tts")
    }

    fun toggleFavorite(id: Long, currentFavorite: Boolean) {
        viewModelScope.launch { repository.toggleTranslationFavorite(id, currentFavorite) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteTranslation(id) }
    }

    fun loadFromHistory(item: TranslationHistoryEntity) {
        _uiState.value = _uiState.value.copy(
            sourceText = item.sourceText,
            translatedText = item.translatedText,
            sourceCode = item.sourceLangCode,
            targetCode = item.targetLangCode,
            detectedSourceName = item.sourceLangName
        )
    }

    fun displayNameFor(code: String): String = translatorManager.displayNameFor(code)

    override fun onCleared() {
        super.onCleared()
        tts?.stop()
        tts?.shutdown()
    }
}
