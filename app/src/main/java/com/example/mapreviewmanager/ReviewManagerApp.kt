package com.example.mapreviewmanager

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.mapreviewmanager.database.ReviewEntity

private val StarColor = Color(0xFFFFA000)

fun filterReviews(reviews: List<ReviewEntity>, query: String): List<ReviewEntity> {
    val q = query.trim()
    return reviews.filter {
        it.placeName.contains(q, ignoreCase = true) || it.text.contains(q, ignoreCase = true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewManagerApp(
    reviews: List<ReviewEntity>,
    onSave: (ReviewEntity) -> Unit,
    onDelete: (ReviewEntity) -> Unit,
    onOpenMap: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    // Ids rather than entities, so an open form or dialog survives screen rotation.
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()
    val filtered = filterReviews(reviews, query)

    val editing = reviews.find { it.id == editingId }
    if (adding || editing != null) {
        val close = {
            adding = false
            editingId = null
        }
        ReviewForm(
            initial = editing,
            onClose = close,
            onSave = {
                onSave(it)
                close()
            },
        )
        return
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Yorum Yöneticisi") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) {
                Icon(Icons.Default.Add, contentDescription = "Yorum ekle")
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Yorum ara") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            if (filtered.isEmpty()) {
                Text(
                    if (reviews.isEmpty()) {
                        "Henüz yorum yok. Eklemek için + düğmesine dokunun."
                    } else {
                        "Aramayla eşleşen yorum yok."
                    },
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(
                state = listState,
                // Bottom space keeps the last card clear of the add button.
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { it.id }) { review ->
                    ReviewCard(
                        review = review,
                        onOpenMap = { onOpenMap(review.placeName) },
                        onEdit = { editingId = review.id },
                        onDelete = { deletingId = review.id },
                    )
                }
            }
        }
    }

    reviews.find { it.id == deletingId }?.let { review ->
        AlertDialog(
            onDismissRequest = { deletingId = null },
            title = { Text("Yorum silinsin mi?") },
            text = { Text("${review.placeName} yorumu kalıcı olarak silinecek.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(review)
                    deletingId = null
                }) { Text("Sil") }
            },
            dismissButton = {
                TextButton(onClick = { deletingId = null }) { Text("Vazgeç") }
            },
        )
    }
}

@Composable
private fun ReviewCard(
    review: ReviewEntity,
    onOpenMap: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp)) {
            Text(review.placeName, style = MaterialTheme.typography.titleMedium)
            Row {
                repeat(5) { index ->
                    Icon(
                        Icons.Default.Star,
                        contentDescription = if (index == 0) "${review.rating} / 5 yıldız" else null,
                        tint = starTint(index < review.rating),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (review.text.isNotEmpty()) {
                Text(review.text, modifier = Modifier.padding(top = 8.dp, end = 8.dp))
            }
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onOpenMap) {
                    Icon(Icons.Default.Place, contentDescription = "Haritada aç")
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Düzenle")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Sil")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewForm(
    initial: ReviewEntity?,
    onClose: () -> Unit,
    onSave: (ReviewEntity) -> Unit,
) {
    var placeName by rememberSaveable { mutableStateOf(initial?.placeName ?: "") }
    var text by rememberSaveable { mutableStateOf(initial?.text ?: "") }
    var rating by rememberSaveable { mutableIntStateOf(initial?.rating ?: 5) }

    BackHandler(onBack = onClose)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initial == null) "Yeni yorum" else "Yorumu düzenle") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Vazgeç")
                    }
                },
                actions = {
                    TextButton(
                        enabled = placeName.isNotBlank(),
                        onClick = {
                            val base = initial ?: ReviewEntity(placeName = "", rating = 5, text = "")
                            onSave(
                                base.copy(
                                    placeName = placeName.trim(),
                                    rating = rating,
                                    text = text.trim(),
                                ),
                            )
                        },
                    ) { Text("Kaydet") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            OutlinedTextField(
                value = placeName,
                onValueChange = { placeName = it },
                label = { Text("Mekân adı") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.padding(vertical = 8.dp)) {
                for (star in 1..5) {
                    IconButton(onClick = { rating = star }) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = "$star yıldız ver",
                            tint = starTint(star <= rating),
                        )
                    }
                }
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Yorumunuz") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun starTint(filled: Boolean) =
    if (filled) StarColor else MaterialTheme.colorScheme.outlineVariant
