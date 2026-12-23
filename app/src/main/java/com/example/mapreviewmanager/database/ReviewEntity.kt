package com.example.mapreviewmanager.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reviews")
data class ReviewEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val placeName: String,
    val rating: Int,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)
