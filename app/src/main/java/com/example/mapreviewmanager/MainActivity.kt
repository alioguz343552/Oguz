package com.example.mapreviewmanager

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val viewModel: ReviewViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val reviews by viewModel.reviews.collectAsStateWithLifecycle()
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) {
                    darkColorScheme(primary = Color(0xFF80CBC4))
                } else {
                    lightColorScheme(primary = Color(0xFF00695C))
                },
            ) {
                ReviewManagerApp(
                    reviews = reviews,
                    onSave = viewModel::save,
                    onDelete = viewModel::delete,
                    onOpenMap = ::openMap,
                )
            }
        }
    }

    private fun openMap(placeName: String) {
        val uri = Uri.parse("geo:0,0?q=${Uri.encode(placeName)}")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Harita uygulaması bulunamadı", Toast.LENGTH_SHORT).show()
        }
    }
}
