package com.example.data.dao

import androidx.room.*
import com.example.data.entity.HistoryItem
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_items WHERE isBookmark = 0 ORDER BY timestamp DESC LIMIT 50")
    fun getRecentHistory(): Flow<List<HistoryItem>>

    @Query("SELECT * FROM history_items WHERE isBookmark = 1 ORDER BY timestamp DESC")
    fun getBookmarks(): Flow<List<HistoryItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: HistoryItem)

    @Delete
    suspend fun deleteItem(item: HistoryItem)

    @Query("DELETE FROM history_items WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("SELECT EXISTS(SELECT 1 FROM history_items WHERE url = :url AND isBookmark = 1)")
    suspend fun isBookmarked(url: String): Boolean
}
