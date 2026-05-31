package com.example.data.repository

import com.example.data.dao.HistoryDao
import com.example.data.entity.HistoryItem
import kotlinx.coroutines.flow.Flow

class HistoryRepository(private val historyDao: HistoryDao) {
    val recentHistory: Flow<List<HistoryItem>> = historyDao.getRecentHistory()
    val bookmarks: Flow<List<HistoryItem>> = historyDao.getBookmarks()

    suspend fun insertItem(item: HistoryItem) = historyDao.insertItem(item)

    suspend fun deleteItem(item: HistoryItem) = historyDao.deleteItem(item)

    suspend fun deleteByUrl(url: String) = historyDao.deleteByUrl(url)

    suspend fun isBookmarked(url: String): Boolean = historyDao.isBookmarked(url)
}
