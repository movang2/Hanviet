package com.example.data.dao

import androidx.room.*
import com.example.data.entity.VocabularyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VocabularyDao {
    @Query("SELECT * FROM vocabulary_items ORDER BY timestamp DESC")
    fun getAllVocabularyFlow(): Flow<List<VocabularyEntity>>

    @Query("SELECT * FROM vocabulary_items ORDER BY timestamp DESC")
    suspend fun getAllVocabularyList(): List<VocabularyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVocabulary(item: VocabularyEntity)

    @Delete
    suspend fun deleteVocabulary(item: VocabularyEntity)

    @Query("DELETE FROM vocabulary_items WHERE word = :word")
    suspend fun deleteByWord(word: String)

    @Query("SELECT EXISTS(SELECT 1 FROM vocabulary_items WHERE word = :word)")
    suspend fun exists(word: String): Boolean
}
