package com.example.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vocabulary_items")
data class VocabularyEntity(
    @PrimaryKey val word: String,
    val translation: String,
    val timestamp: Long = System.currentTimeMillis()
)
