package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.BookEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LibraryBookCard
import com.example.ui.components.BookDetailsDialog
import com.example.ui.viewmodel.BooknestUiState
import java.io.File

@Composable
fun FavoritesScreen(
    uiState: BooknestUiState,
    resolveCoverFile: (String?) -> File?,
    onBack: () -> Unit,
    onOpenBook: (BookEntity) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddPages: ((String, Int, String, String) -> Unit)? = null,
    onSetPosition: ((String, Int, String, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedBookId by rememberSaveable { mutableStateOf<String?>(null) }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("favorites_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = stringResource(R.string.favorites_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.nav_favorites),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (uiState.favoriteBooks.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = stringResource(R.string.favorites_empty_title),
                    subtitle = stringResource(R.string.favorites_empty_subtitle)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) 240.dp else 148.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = uiState.favoriteBooks,
                        key = { it.id }
                    ) { book ->
                        LibraryBookCard(
                            book = book,
                            coverFile = resolveCoverFile(book.coverPath),
                            onClick = { selectedBookId = book.id }
                        )
                    }
                }
            }
        }
    }
    // Resolve by ID from the current repository snapshot: saving pages updates the open dialog.
    val selectedBook = uiState.allVisibleBooks.firstOrNull { it.id == selectedBookId }
    if (selectedBook != null) {
        BookDetailsDialog(
            book = selectedBook,
            coverFile = resolveCoverFile(selectedBook.coverPath),
            onDismiss = { selectedBookId = null },
            onEdit = { selectedBookId = null; onOpenBook(selectedBook) },
            onToggleFavorite = { onToggleFavorite(selectedBook.id) },
            onAddPages = onAddPages,
            onSetPosition = onSetPosition
        )
    }

}
