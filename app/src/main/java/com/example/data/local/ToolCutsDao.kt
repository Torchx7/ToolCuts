package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ToolCutsDao {

    @Query("SELECT * FROM qr_history ORDER BY timestamp DESC LIMIT 50")
    fun observeQrHistory(): Flow<List<QrHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQrHistory(item: QrHistoryEntity)

    @Query("DELETE FROM qr_history WHERE id = :id")
    suspend fun deleteQrHistory(id: Long)

    @Query("DELETE FROM qr_history")
    suspend fun clearQrHistory()

    @Query("SELECT * FROM translation_history ORDER BY isFavorite DESC, timestamp DESC LIMIT 60")
    fun observeTranslationHistory(): Flow<List<TranslationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTranslation(item: TranslationHistoryEntity)

    @Query("UPDATE translation_history SET isFavorite = :favorite WHERE id = :id")
    suspend fun setTranslationFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM translation_history WHERE id = :id")
    suspend fun deleteTranslation(id: Long)

    @Query("SELECT * FROM transfer_logs ORDER BY timestamp DESC LIMIT 40")
    fun observeTransferLogs(): Flow<List<TransferLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransferLog(item: TransferLogEntity)

    @Query("DELETE FROM transfer_logs")
    suspend fun clearTransferLogs()
}
