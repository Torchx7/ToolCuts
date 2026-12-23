package com.example.core

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

data class LanguageOption(
    val code: String,
    val displayName: String,
    val isDownloaded: Boolean = false
)

data class TranslationOutput(
    val translatedText: String,
    val detectedSourceCode: String,
    val detectedSourceName: String
)

class MlKitTranslatorManager {

    private val languageIdentifier by lazy { LanguageIdentification.getClient() }
    private val modelManager by lazy { RemoteModelManager.getInstance() }

    val supportedLanguages: List<LanguageOption> by lazy {
        TranslateLanguage.getAllLanguages()
            .map { code ->
                LanguageOption(
                    code = code,
                    displayName = displayNameFor(code)
                )
            }
            .sortedBy { it.displayName }
    }

    fun displayNameFor(code: String): String {
        if (code == "auto") return "Auto-Detect"
        val mlTag = TranslateLanguage.fromLanguageTag(code) ?: code
        val locale = Locale.forLanguageTag(mlTag)
        return locale.getDisplayLanguage(Locale.ENGLISH)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
            .ifBlank { code.uppercase(Locale.ENGLISH) }
    }

    suspend fun getDownloadedLanguageCodes(): Set<String> {
        return runCatching {
            val models = modelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            models.map { it.language }.toSet()
        }.getOrDefault(emptySet())
    }

    suspend fun downloadLanguageModel(code: String): Result<Unit> = runCatching {
        val normalized = TranslateLanguage.fromLanguageTag(code)
            ?: error("Unsupported language code: $code")
        val model = TranslateRemoteModel.Builder(normalized).build()
        val conditions = DownloadConditions.Builder().build()
        @Suppress("UNUSED_EXPRESSION")
        modelManager.download(model, conditions).await()
    }.map { }

    suspend fun deleteLanguageModel(code: String): Result<Unit> = runCatching {
        val normalized = TranslateLanguage.fromLanguageTag(code) ?: return@runCatching
        val model = TranslateRemoteModel.Builder(normalized).build()
        @Suppress("UNUSED_EXPRESSION")
        modelManager.deleteDownloadedModel(model).await()
    }.map { }

    suspend fun translateText(
        text: String,
        sourceCode: String,
        targetCode: String
    ): Result<TranslationOutput> = runCatching {
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "Enter text to translate" }

        val resolvedSource = if (sourceCode == "auto") {
            val detected = languageIdentifier.identifyLanguage(trimmed).await()
            if (detected == "und") {
                TranslateLanguage.ENGLISH
            } else {
                TranslateLanguage.fromLanguageTag(detected) ?: TranslateLanguage.ENGLISH
            }
        } else {
            TranslateLanguage.fromLanguageTag(sourceCode) ?: TranslateLanguage.ENGLISH
        }

        val resolvedTarget = TranslateLanguage.fromLanguageTag(targetCode) ?: TranslateLanguage.SPANISH

        if (resolvedSource == resolvedTarget) {
            return@runCatching TranslationOutput(
                translatedText = trimmed,
                detectedSourceCode = resolvedSource,
                detectedSourceName = displayNameFor(resolvedSource)
            )
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(resolvedSource)
            .setTargetLanguage(resolvedTarget)
            .build()

        val translator = Translation.getClient(options)
        try {
            val conditions = DownloadConditions.Builder().build()
            translator.downloadModelIfNeeded(conditions).await()
            val translated = translator.translate(trimmed).await()
            TranslationOutput(
                translatedText = translated,
                detectedSourceCode = resolvedSource,
                detectedSourceName = displayNameFor(resolvedSource)
            )
        } finally {
            translator.close()
        }
    }
}
