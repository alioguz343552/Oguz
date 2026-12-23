package com.example.mapreviewmanager

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mapreviewmanager.database.AppDatabase
import com.example.mapreviewmanager.database.ReviewEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReviewViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.get(application).reviewDao()

    val reviews = dao.getAllReviews()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(review: ReviewEntity) {
        viewModelScope.launch { dao.save(review) }
    }

    fun delete(review: ReviewEntity) {
        viewModelScope.launch { dao.delete(review) }
    }
}
