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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import com.example.data.reader.Fb2LocalLibrary
import com.example.data.reader.Fb2ImportPosition
import androidx.compose.material3.AlertDialog
import kotlin.math.roundToInt
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.BookEntity
import com.example.data.model.BookStatus
import com.example.data.model.BookShelfLayout
import com.example.data.remote.BookstyApi
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LibraryBookCard
import com.example.ui.components.BookDetailsDialog
import com.example.ui.viewmodel.BooknestUiState
import java.io.File

@Composable
fun LibraryScreen(
    uiState: BooknestUiState,
    resolveCoverFile: (String?) -> File?,
    onBack: () -> Unit,
    onAddBook: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onStatusFilterChange: (BookStatus?) -> Unit,
    onOpenBook: (BookEntity) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddPages: ((String, Int, String, String) -> Unit)? = null,
    onSetPosition: ((String, Int, String, String) -> Unit)? = null,
    onImportFb2: ((Uri, String?, Fb2ImportPosition, (String) -> Unit) -> Unit)? = null,
    onOpenFb2: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedBookId by rememberSaveable { mutableStateOf<String?>(null) }
    var bookshelfView by rememberSaveable { mutableStateOf(true) }
    val context=LocalContext.current
    val fb2Library=remember(context){ Fb2LocalLibrary(context) }
    var attachingFb2To by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingFb2Uri by remember { mutableStateOf<Uri?>(null) }
    var pendingFb2BookId by remember { mutableStateOf<String?>(null) }
    fun finishFb2Import(uri: Uri, bookId: String?, startPosition: Fb2ImportPosition) {
        onImportFb2?.invoke(uri, bookId, startPosition) { importedBookId ->
            selectedBookId = null
            onOpenFb2?.invoke(importedBookId)
        }
    }
    val fb2Picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val bookId = attachingFb2To
        attachingFb2To = null
        if (uri != null) {
            // Dismiss the book-details dialog before showing the position choice.
            // Otherwise two Android dialog windows can overlap and hide the choice.
            selectedBookId = null
            val existing = uiState.allVisibleBooks.firstOrNull { it.id == bookId }
            if (existing != null && existing.fraction > 0.0) {
                pendingFb2Uri = uri
                pendingFb2BookId = bookId
            } else {
                finishFb2Import(uri, bookId, Fb2ImportPosition.FROM_START)
            }
        }
    }
    fun pickFb2(bookId: String?) {
        attachingFb2To = bookId
        fb2Picker.launch(arrayOf("*/*")) // Validate the .fb2 / .fb2.zip extension after selection.
    }
    val pendingBook = uiState.allVisibleBooks.firstOrNull { it.id == pendingFb2BookId }
    val pendingUri = pendingFb2Uri
    if (pendingUri != null && pendingBook != null) {
        val percent = (pendingBook.fraction * 100).roundToInt()
        val recordedPages = if (pendingBook.pages > 0) {
            " (${pendingBook.progress} из ${pendingBook.pages} стр.)"
        } else ""
        AlertDialog(
            onDismissRequest = { pendingFb2Uri = null; pendingFb2BookId = null },
            title = { Text("С какого места читать FB2?") },
            text = { Text("У «${pendingBook.title}» уже прочитано примерно $percent%$recordedPages. " +
                "Можно открыть FB2 с этого места или перечитать с начала. " +
                "Прежний прогресс, история и XP сохранятся в обоих случаях. " +
                "Позиция в FB2 приблизительная: в разных изданиях страницы отличаются.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = pendingFb2BookId
                    pendingFb2Uri = null; pendingFb2BookId = null
                    finishFb2Import(pendingUri, id, Fb2ImportPosition.CONTINUE_PROGRESS)
                }) { Text("Продолжить с $percent%") }
            },
            dismissButton = {
                TextButton(onClick = {
                    val id = pendingFb2BookId
                    pendingFb2Uri = null; pendingFb2BookId = null
                    finishFb2Import(pendingUri, id, Fb2ImportPosition.FROM_START)
                }) { Text("С начала") }
            }
        )
    }
    val api=remember(context){BookstyApi.get(context)}
    val store=remember(context){context.getSharedPreferences("booksty_shelves",0)}
    val account=api.uid
    var shelvesRaw by remember(account){mutableStateOf(api.getShelfLayoutJson())}
    var spineTick by remember(account){mutableLongStateOf(0L)}
    val spineFiles=remember(account){mutableStateMapOf<String,File>()}
    DisposableEffect(store,account) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
            if(key=="layout_$account")shelvesRaw=api.getShelfLayoutJson()
            if(key=="spine_refresh_$account")spineTick++
        }
        store.registerOnSharedPreferenceChangeListener(listener)
        onDispose {store.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    val scope=rememberCoroutineScope()
    val layout=remember(shelvesRaw,uiState.allVisibleBooks){BookShelfLayout.normalize(shelvesRaw,uiState.allVisibleBooks)}
    fun updateShelves(value:BookShelfLayout){
        val raw=value.asJson().toString()
        shelvesRaw=raw
        api.saveShelfLayoutJson(raw)
        if(account.isNotBlank())scope.launch {try {api.syncPreferences(account)} catch(_:Exception) { /* next sync retries */ }}
    }
    // On a replacement phone, cloud books arrive AFTER the first composition.
    // Re-fetch their saved spine links when the library finishes downloading.
    val knownSpineBookIds=uiState.allVisibleBooks.map { it.id }
    LaunchedEffect(account,spineTick,bookshelfView,knownSpineBookIds) {
        if(account.isNotBlank() && bookshelfView){
            try {
                val names=api.mySpines()
                for((id,path) in names){
                    if(uiState.allVisibleBooks.none {it.id==id})continue
                    val file=api.cachedSpineFile(path) ?: runCatching {api.ensureSpineFile(path)}.getOrNull()
                    if(file!=null)spineFiles[id]=file
                }
                spineFiles.keys.filterNot {it in names}.forEach {spineFiles.remove(it)}
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
              catch(_:Exception){/* keep usable synthetic spines offline */}
        }
    }
    val visible=uiState.filteredBooks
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
                        .testTag("library_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад на главную",
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.library_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.nav_library),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Button(
                    onClick = onAddBook,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("library_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.add_short))
                }
            }

            if (onImportFb2 != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { pickFb2(null) }, modifier = Modifier.testTag("library_import_fb2")) {
                        Text("＋ Импорт FB2")
                    }
                    Text("Читать прямо в Booksty", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text(stringResource(R.string.search_title_author_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Очистить"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = uiState.statusFilter == null,
                        onClick = { onStatusFilterChange(null) },
                        label = { Text("Все книги") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("filter_chip_all")
                    )
                }
                items(BookStatus.entries) { status ->
                    FilterChip(
                        selected = uiState.statusFilter == status,
                        onClick = {
                            onStatusFilterChange(if (uiState.statusFilter == status) null else status)
                        },
                        label = { Text(status.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("filter_chip_${status.key}")
                    )
                }
            }

            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(selected=!bookshelfView,onClick={bookshelfView=false},label={Text("Сетка")})
                FilterChip(selected=bookshelfView,onClick={bookshelfView=true},label={Text("Книжные полки")})
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (uiState.allVisibleBooks.isEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                EmptyStateCard(
                    icon = Icons.Outlined.MenuBook,
                    title = stringResource(R.string.library_empty_title),
                    subtitle = stringResource(R.string.library_empty_subtitle),
                    actionLabel = stringResource(R.string.add_book),
                    onAction = onAddBook
                )
            } else if (visible.isEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                EmptyStateCard(
                    icon = Icons.Rounded.Search,
                    title = stringResource(R.string.library_filter_empty),
                    subtitle = "Попробуйте изменить строку поиска или фильтр статуса.",
                    actionLabel = "Сбросить фильтры",
                    onAction = {
                        onSearchQueryChange("")
                        onStatusFilterChange(null)
                    }
                )
            } else if (bookshelfView) {
                PhysicalBookcase(layout,visible,resolveCoverFile,::updateShelves,{selectedBookId=it.id},spineFiles=spineFiles)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) 240.dp else 148.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = visible,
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
    if (selectedBook != null && pendingFb2Uri == null) {
        BookDetailsDialog(
            book = selectedBook,
            coverFile = resolveCoverFile(selectedBook.coverPath),
            onDismiss = { selectedBookId = null },
            onEdit = { selectedBookId = null; onOpenBook(selectedBook) },
            onToggleFavorite = { onToggleFavorite(selectedBook.id) },
            onAddPages = onAddPages,
            onSetPosition = onSetPosition,
            hasFb2 = fb2Library.hasBook(selectedBook.id),
            onOpenFb2 = { selectedBookId = null; onOpenFb2?.invoke(selectedBook.id) },
            onAttachFb2 = { pickFb2(selectedBook.id) }
        )
    }
}
