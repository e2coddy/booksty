package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.BookEntity
import java.io.File

/** Read-only metadata plus the existing live reading controls. Editing opens the existing editor. */
@Composable
fun BookDetailsDialog(
    book: BookEntity,
    coverFile: File?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddPages: ((String, Int, String, String) -> Unit)? = null,
    onSetPosition: ((String, Int, String, String) -> Unit)? = null,
    hasFb2: Boolean = false,
    onOpenFb2: (() -> Unit)? = null,
    onAttachFb2: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("book_details_${book.id}"),
        title = { Text("О книге") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BookCoverThumbnail(coverFile, book.title,
                    Modifier.align(Alignment.CenterHorizontally).size(width = 116.dp, height = 174.dp), ContentScale.Fit)
                Text(book.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(book.author.ifBlank { "Автор не указан" }, style = MaterialTheme.typography.bodyMedium)
                Text(book.bookStatus.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                BookProgressSummary(book)
                OutlinedButton(onClick = onToggleFavorite, modifier = Modifier.fillMaxWidth()) {
                    Icon(if (book.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (book.favorite) "Убрать из избранного" else "В избранное")
                }
                if (onAttachFb2 != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasFb2 && onOpenFb2 != null) {
                            Button(onClick = onOpenFb2, modifier = Modifier.weight(1f)) { Text("📖 Читать FB2") }
                        }
                        OutlinedButton(onClick = onAttachFb2, modifier = Modifier.weight(1f)) {
                            Text(if (hasFb2) "Заменить FB2" else "Прикрепить FB2")
                        }
                    }
                    Text("Файл останется на этом устройстве. Для начатой книги можно выбрать место продолжения. Прогресс и XP сохранятся.",
                        style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
                DailyBookReading(book, onAddPages, onSetPosition)
                HorizontalDivider()
                Text("Информация о книге", style = MaterialTheme.typography.titleMedium)
                if (book.genre.isNotBlank()) Text("Жанр: ${book.genre}")
                if (book.series.isNotBlank()) Text("Цикл: ${book.series}")
                if (book.isbn.isNotBlank()) Text("ISBN: ${book.isbn}")
                book.rating?.let { Text("Оценка: $it") }
                if (book.notes.isNotBlank()) { Text("Заметки", style = MaterialTheme.typography.titleSmall); Text(book.notes) }
                if (book.quotes.isNotBlank()) { Text("Цитаты", style = MaterialTheme.typography.titleSmall); Text(book.quotes) }
                if (book.review.isNotBlank()) { Text("Отзыв", style = MaterialTheme.typography.titleSmall); Text(book.review) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
        dismissButton = { TextButton(onClick = onEdit) { Text("Редактировать") } }
    )
}
