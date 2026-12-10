package com.example.data.local

import kotlinx.coroutines.flow.Flow

class ToolCutsRepository(private val dao: ToolCutsDao) {

    val qrHistory: Flow<List<QrHistoryEntity>> = dao.observeQrHistory()
    val translationHistory: Flow<List<TranslationHistoryEntity>> = dao.observeTranslationHistory()
    val transferLogs: Flow<List<TransferLogEntity>> = dao.observeTransferLogs()

    suspend fun addQrRecord(content: String, formatLabel: String, isGenerated: Boolean = false) {
        if (content.isBlank()) return
        dao.insertQrHistory(
            QrHistoryEntity(
                content = content.trim(),
                formatLabel = formatLabel,
                isGenerated = isGenerated
            )
        )
    }

    suspend fun deleteQrRecord(id: Long) = dao.deleteQrHistory(id)

    suspend fun clearQrHistory() = dao.clearQrHistory()

    suspend fun addTranslation(
        sourceLangCode: String,
        sourceLangName: String,
        targetLangCode: String,
        targetLangName: String,
        sourceText: String,
        translatedText: String
    ) {
        dao.insertTranslation(
            TranslationHistoryEntity(
                sourceLangCode = sourceLangCode,
                sourceLangName = sourceLangName,
                targetLangCode = targetLangCode,
                targetLangName = targetLangName,
                sourceText = sourceText,
                translatedText = translatedText
            )
        )
    }

    suspend fun toggleTranslationFavorite(id: Long, currentFavorite: Boolean) {
        dao.setTranslationFavorite(id, !currentFavorite)
    }

    suspend fun deleteTranslation(id: Long) = dao.deleteTranslation(id)

    suspend fun logTransfer(
        fileName: String,
        fileSizeBytes: Long,
        direction: String,
        channel: String
    ) {
        dao.insertTransferLog(
            TransferLogEntity(
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                direction = direction,
                channel = channel
            )
        )
    }

    suspend fun clearTransferLogs() = dao.clearTransferLogs()
}
