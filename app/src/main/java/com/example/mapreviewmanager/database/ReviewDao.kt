package com.example.mapreviewmanager.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ReviewDao {
    @Query("SELECT * FROM reviews ORDER BY createdAt DESC, id DESC")
    fun getAllReviews(): Flow<List<ReviewEntity>>

    @Upsert
    suspend fun save(review: ReviewEntity)

    @Delete
    suspend fun delete(review: ReviewEntity)
}
