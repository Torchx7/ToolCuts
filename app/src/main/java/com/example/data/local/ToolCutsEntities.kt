package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "qr_history")
data class QrHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val formatLabel: String,
    val isGenerated: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceLangCode: String,
    val sourceLangName: String,
    val targetLangCode: String,
    val targetLangName: String,
    val sourceText: String,
    val translatedText: String,
    val isFavorite: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "transfer_logs")
data class TransferLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val fileSizeBytes: Long,
    val direction: String, // "SENT", "RECEIVED", "CAST"
    val channel: String,   // "Wi-Fi HTTP", "Bluetooth", "DLNA Cast"
    val timestamp: Long = System.currentTimeMillis()
)
