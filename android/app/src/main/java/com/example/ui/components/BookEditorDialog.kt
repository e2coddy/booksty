package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.BookEntity
import com.example.data.model.BookStatus
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.ui.platform.LocalContext
import com.example.data.remote.BookstyApi
import com.example.data.reader.Fb2LocalLibrary
import com.example.data.reader.Fb2ImportPosition

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookEditorDialog(
    existingBook: BookEntity?,
    resolveCoverFile: (String?) -> File?,
    onImportCover: suspend (Uri) -> Pair<String, String>?,
    onDiscardUnsavedCover: (String) -> Unit,
    onSave: (
        id: String?,
        title: String,
        author: String,
        pages: Int,
        progress: Int,
        status: BookStatus,
        genre: String,
        rating: Double?,
        notes: String,
        coverPath: String,
        coverMime: String,
        paperPages: Int,
        readerPages: Int,
        phonePages: Int,
        details: com.example.data.model.BookDetails
    ) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
    onImportOnlineCover: (suspend (String) -> Pair<String,String>)? = null,
    onOpenFb2: ((String) -> Unit)? = null,
    onImportFb2: ((Uri, String?, Fb2ImportPosition, (String) -> Unit) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val spineApi = remember(context) { BookstyApi.get(context.applicationContext) }
    var spineInfo by remember(existingBook) { mutableStateOf("") }
    var spineBusy by remember { mutableStateOf(false) }
    var spineScannerOpen by remember { mutableStateOf(false) }
    var spineSelectedPhoto by remember { mutableStateOf<Uri?>(null) }
    fun saveSpine(uri:Uri) {
        val id=existingBook?.id ?:return
        if(spineBusy)return
        spineBusy=true;spineInfo="Сохраняем реальный корешок на полке…"
        scope.launch {
            try {
                spineApi.saveSpinePhoto(id,uri)
                spineInfo="Корешок сохранён. Полки на телефоне и сайте покажут твоё фото."
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
              catch(e:Exception){spineInfo="Не удалось сохранить корешок: "+(e.message?:"нет связи")}
            finally {removeBookCropCache(context,uri);spineBusy=false}
        }
    }
    val spinePickerLauncher=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if(uri!=null) spineSelectedPhoto=uri
    }
    val fb2Library = remember(context) { Fb2LocalLibrary(context) }
    var hasFb2 by remember(existingBook?.id) { mutableStateOf(existingBook?.id?.let(fb2Library::hasBook) == true) }
    var pendingFb2 by remember(existingBook?.id) { mutableStateOf<Uri?>(null) }
    var confirmRemoveFb2 by remember(existingBook?.id) { mutableStateOf(false) }
    var fb2Error by remember(existingBook?.id) { mutableStateOf("") }

    fun attachFb2(uri: Uri, startPosition: Fb2ImportPosition) {
        val id = existingBook?.id ?: return
        pendingFb2 = null
        fb2Error = ""
        onImportFb2?.invoke(uri, id, startPosition) { readyId ->
            // The import succeeded; leave the editor before opening the full-screen reader.
            hasFb2 = true
            onOpenFb2?.invoke(readyId)
        }
    }
    val fb2Picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && existingBook != null) {
            if (existingBook.fraction > 0.0) pendingFb2 = uri
            else attachFb2(uri, Fb2ImportPosition.FROM_START)
        }
    }

    val originalCoverPath = existingBook?.coverPath.orEmpty()

    var title by remember(existingBook) { mutableStateOf(existingBook?.title.orEmpty()) }
    var author by remember(existingBook) { mutableStateOf(existingBook?.author.orEmpty()) }
    var electronic by remember(existingBook) { mutableStateOf(existingBook?.devices?.any { it != "paper" } == true) }
    var reader by remember(existingBook) { mutableStateOf((existingBook?.readerPages ?: 0)>0) }
    var phone by remember(existingBook) { mutableStateOf(existingBook?.devices?.contains("phone") == true) }
    var readerText by remember(existingBook) { mutableStateOf(existingBook?.readerPages?.takeIf { it>0 }?.toString().orEmpty()) }
    var phoneText by remember(existingBook) { mutableStateOf(existingBook?.takeIf { it.devices.contains("phone") }?.totalFor("phone")?.toString().orEmpty()) }
    var pagesText by remember(existingBook) { mutableStateOf(existingBook?.pages?.toString().orEmpty()) }
    var status by remember(existingBook) {
        mutableStateOf(existingBook?.bookStatus ?: BookStatus.WANT)
    }
    var genre by remember(existingBook) { mutableStateOf(existingBook?.genre.orEmpty()) }
    var ratingText by remember(existingBook) {
        mutableStateOf(existingBook?.rating?.toString().orEmpty())
    }
    var lookupOpen by remember { mutableStateOf(false) }
    var coverError by remember { mutableStateOf("") }
    var onlineCoverUrl by remember { mutableStateOf("") }
    var onlineCoverSource by remember { mutableStateOf("") }
    var downloadingCover by remember { mutableStateOf(false) }
    var shelf by remember(existingBook) { mutableStateOf(existingBook?.shelf.orEmpty()) }
    var series by remember(existingBook) { mutableStateOf(existingBook?.series.orEmpty()) }
    var isbn by remember(existingBook) { mutableStateOf(existingBook?.isbn.orEmpty()) }
    var quotes by remember(existingBook) { mutableStateOf(existingBook?.quotes.orEmpty()) }
    var review by remember(existingBook) { mutableStateOf(existingBook?.review.orEmpty()) }
    var notes by remember(existingBook) { mutableStateOf(existingBook?.notes.orEmpty()) }
    var coverPath by remember(existingBook) { mutableStateOf(originalCoverPath) }
    var coverMime by remember(existingBook) {
        mutableStateOf(existingBook?.coverMime ?: "image/jpeg")
    }
    var statusExpanded by remember { mutableStateOf(false) }
    var showTitleError by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = onImportCover(uri)
                if (imported != null) {
                    if (coverPath.isNotBlank() && coverPath != originalCoverPath) {
                        onDiscardUnsavedCover(coverPath)
                    }
                    coverPath = imported.first
                    coverMime = imported.second
                }
            }
        }
    }

    val cancelAndCleanup = {
        if (coverPath.isNotBlank() && coverPath != originalCoverPath) {
            onDiscardUnsavedCover(coverPath)
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = cancelAndCleanup,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 540.dp)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "ТВОЯ БИБЛИОТЕКА",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (existingBook == null) "Новая книга" else "Редактировать книгу",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = cancelAndCleanup,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_book_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        BookCoverThumbnail(
                            coverFile = resolveCoverFile(coverPath),
                            title = title.ifBlank { "Обложка" },
                            modifier = Modifier.size(width = 66.dp, height = 88.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Обложка",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Выбери фотографию из галереи телефона.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("pick_cover_button")
                                ) {
                                    Text("Выбрать фото", style = MaterialTheme.typography.labelMedium)
                                }
                                if (coverPath.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            if (coverPath != originalCoverPath) {
                                                onDiscardUnsavedCover(coverPath)
                                            }
                                            coverPath = ""
                                        },
                                        modifier = Modifier.testTag("remove_cover_button")
                                    ) {
                                        Text("Убрать", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(enabled=!downloadingCover,onClick={lookupOpen=true},modifier=Modifier.fillMaxWidth()) { Text("Найти книгу по названию, автору или ISBN") }
                if(onlineCoverUrl.isNotBlank() && onImportOnlineCover!=null) OutlinedButton(enabled=!downloadingCover,modifier=Modifier.fillMaxWidth(),onClick={
                    downloadingCover=true
                    scope.launch { try {
                        val imported=onImportOnlineCover(onlineCoverUrl)
                        if(coverPath.isNotBlank() && coverPath!=originalCoverPath) onDiscardUnsavedCover(coverPath)
                        coverPath=imported.first;coverMime=imported.second;onlineCoverUrl="";coverError=""
                    } catch(e:kotlinx.coroutines.CancellationException) { throw e } catch(e:Exception) { coverError="Не удалось скачать обложку" } finally { downloadingCover=false } }
                }) { Text(if(downloadingCover) "Загрузка…" else "Скачать обложку: $onlineCoverSource") }
                if(coverError.isNotBlank()) Text(coverError,color=MaterialTheme.colorScheme.error)
                // FB2 belongs to this exact saved book. The picker shares the same
                // resume-vs-restart flow as "Мои книги", without a second Android dialog.
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Файл книги · FB2", style = MaterialTheme.typography.titleMedium)
                        if (existingBook == null) {
                            Text("Сначала сохрани новую книгу, затем открой её снова и прикрепи FB2.",
                                style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = {}, enabled = false,
                                modifier = Modifier.fillMaxWidth()) { Text("Прикрепить FB2") }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()) {
                                if (hasFb2 && onOpenFb2 != null) {
                                    Button(onClick = { onOpenFb2(existingBook.id) },
                                        modifier = Modifier.weight(1f).testTag("edit_read_fb2")) {
                                        Text("Читать FB2")
                                    }
                                }
                                OutlinedButton(onClick = { fb2Picker.launch(arrayOf("*/*")) },
                                    enabled = onImportFb2 != null,
                                    modifier = Modifier.weight(1f).testTag("edit_attach_fb2")) {
                                    Text(if (hasFb2) "Заменить FB2" else "Прикрепить FB2")
                                }
                            }
                            if (pendingFb2 != null) {
                                val selected = pendingFb2!!
                                val percent = (existingBook.fraction * 100).toInt()
                                Text("Уже прочитано около $percent%. С какого места открыть FB2? " +
                                    "История и XP останутся прежними.",
                                    style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { attachFb2(selected, Fb2ImportPosition.CONTINUE_PROGRESS) }) {
                                        Text("Продолжить с $percent%")
                                    }
                                    TextButton(onClick = { attachFb2(selected, Fb2ImportPosition.FROM_START) }) {
                                        Text("С начала")
                                    }
                                    TextButton(onClick = { pendingFb2 = null }) { Text("Отмена") }
                                }
                            }
                            if (hasFb2 && !confirmRemoveFb2) {
                                TextButton(onClick = { confirmRemoveFb2 = true },
                                    modifier = Modifier.testTag("edit_remove_fb2")) { Text("Убрать FB2") }
                            }
                            if (confirmRemoveFb2) {
                                Text("Удалить FB2 только с этого телефона? Книга, страницы и XP сохранятся.",
                                    style = MaterialTheme.typography.bodySmall)
                                Row {
                                    TextButton(onClick = {
                                        if (fb2Library.removeFile(existingBook.id)) {
                                            hasFb2 = false
                                            confirmRemoveFb2 = false
                                            fb2Error = ""
                                        } else fb2Error = "Не удалось удалить локальный FB2"
                                    }) { Text("Удалить файл") }
                                    TextButton(onClick = { confirmRemoveFb2 = false }) { Text("Отмена") }
                                }
                            }
                            if (fb2Error.isNotEmpty()) Text(fb2Error,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall)
                            Text("FB2 хранится только на этом устройстве. При замене книги " +
                                "прогресс чтения не обнуляется.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if(existingBook!=null && spineApi.uid.isNotBlank()) {
                    Surface(shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.65f)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text("Реальный корешок на полке",style=MaterialTheme.typography.titleMedium)
                            Text("Помести корешок по центру кадра. Фото сохранится отдельно от обложки и будет видно на твоих полках.",style=MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(enabled=!spineBusy,onClick={spineScannerOpen=true}) {Text("Сфотографировать")}
                                TextButton(enabled=!spineBusy,onClick={spinePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))}) {Text("Из галереи")}
                            }
                            if(spineInfo.isNotBlank())Text(spineInfo,style=MaterialTheme.typography.bodySmall)
                        }
                    }
                } else if(existingBook==null) {
                    Text("Фото корешка: сначала сохрани книгу, затем открой её снова и нажми «Сфотографировать».",style=MaterialTheme.typography.bodySmall)
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        if (it.length <= 120) {
                            title = it
                            if (showTitleError && it.isNotBlank()) showTitleError = false
                        }
                    },
                    label = { Text("Название книги *") },
                    placeholder = { Text("Например, Маленький принц") },
                    singleLine = true,
                    isError = showTitleError,
                    supportingText = if (showTitleError) {
                        { Text("Введите название книги") }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("book_title_input")
                )

                OutlinedTextField(
                    value = author,
                    onValueChange = { if (it.length <= 100) author = it },
                    label = { Text("Автор") },
                    placeholder = { Text("Имя автора") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("book_author_input")
                )

                Row(verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.Checkbox(electronic, { electronic = it }); Text("Читаю в электронном формате") }
                if (electronic) {
                    Row(verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.Checkbox(reader, { reader = it }); Text("Ридер") }
                    if (reader) OutlinedTextField(readerText, { readerText = it.filter(Char::isDigit).take(6) }, label = { Text("Всего страниц на ридере") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.Checkbox(phone, { phone = it }); Text("Телефон") }
                    if (phone) OutlinedTextField(phoneText, { phoneText = it.filter(Char::isDigit).take(6) }, label = { Text("Всего страниц на телефоне") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                } else OutlinedTextField(pagesText, { pagesText = it.filter(Char::isDigit).take(6) }, label = { Text("Всего страниц") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                if (existingBook != null) Text("Общий прогресс: %.1f%%".format(existingBook.fraction*100))

                ExposedDropdownMenuBox(
                    expanded = statusExpanded,
                    onExpandedChange = { statusExpanded = !statusExpanded }
                ) {
                    OutlinedTextField(
                        value = status.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Статус") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("book_status_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = statusExpanded,
                        onDismissRequest = { statusExpanded = false }
                    ) {
                        BookStatus.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    status = option
                                    statusExpanded = false
                                }
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { if (it.length <= 60) genre = it },
                        label = { Text("Жанр") },
                        placeholder = { Text("Например, фэнтези") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("book_genre_input")
                    )

                    OutlinedTextField(
                        value = ratingText,
                        onValueChange = { input ->
                            val normalized = input.replace(',', '.')
                            if (normalized.matches(Regex("^\\d?(\\.\\d?)?$"))) {
                                ratingText = normalized
                            }
                        },
                        label = { Text("Оценка") },
                        placeholder = { Text("1–5") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("book_rating_input")
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 5000) notes = it },
                    label = { Text("Заметки и цитаты") },
                    placeholder = { Text("Впечатления, мысли, любимые цитаты…") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("book_notes_input")
                )

                OutlinedTextField(series,{series=it.take(120)},label={Text("Цикл или серия")},singleLine=true,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(isbn,{isbn=it.take(25)},label={Text("ISBN")},singleLine=true,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(quotes,{quotes=it.take(10000)},label={Text("Любимые цитаты")},minLines=2,maxLines=6,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(review,{review=it.take(10000)},label={Text("Отзыв о книге")},minLines=2,maxLines=6,modifier=Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(4.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (existingBook != null) {
                        TextButton(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("delete_book_button")
                        ) {
                            Text("Удалить", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    OutlinedButton(
                        onClick = cancelAndCleanup,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("cancel_book_button")
                    ) {
                        Text("Отмена")
                    }
                    Button(
                        enabled = !downloadingCover,
                        onClick = {
                            if (title.isBlank()) {
                                showTitleError = true
                                return@Button
                            }
                            val r = if (electronic && reader) readerText.toIntOrNull() ?: 0 else 0
                            val p = if (electronic && phone) phoneText.toIntOrNull() ?: 0 else 0
                            if (electronic && ((!reader && !phone) || (reader && r<=0) || (phone && p<=0))) return@Button
                            val parsedPages = if (electronic) listOf(r,p).filter { it>0 }.minOrNull() ?: 0 else pagesText.toIntOrNull() ?: 0
                            if (parsedPages<=0) return@Button
                            val parsedProgress = ((existingBook?.fraction ?: 0.0)*parsedPages).toInt()
                            val parsedRating = ratingText.toDoubleOrNull()?.coerceIn(1.0, 5.0)
                            onSave(
                                existingBook?.id,
                                title,
                                author,
                                parsedPages,
                                parsedProgress,
                                status,
                                genre,
                                parsedRating,
                                notes,
                                coverPath,
                                coverMime,
                                0, r, p, com.example.data.model.BookDetails(shelf,series,isbn,quotes,review)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("save_book_button")
                    ) {
                        Text("Сохранить")
                    }
                }
            }
        }
    }

    if(lookupOpen) BookLookupDialog(onDismiss={lookupOpen=false},onSelect={ result ->
        title=result.title.take(120); author=result.author.take(100); if(result.isbn.isNotBlank()) isbn=result.isbn
        if(!electronic && pagesText.toIntOrNull()?.let { it>0 } != true && result.pages>0) pagesText=result.pages.toString()
        onlineCoverUrl=result.coverUrl; onlineCoverSource=result.sources.joinToString(" + "); coverError=""; lookupOpen=false
    })
    if (showDeleteConfirm && existingBook != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Удалить книгу?") },
            text = { Text("Удалить «${existingBook.title}» из библиотеки?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingBook.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_book_button")
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Отмена")
                }
            }
        )
    }
    if (spineScannerOpen) BookPhotoScanner(
        mode = BookPhotoMode.SPINE,
        onDismiss = {spineScannerOpen = false},
        onResult = { photo ->
            spineScannerOpen = false
            saveSpine(photo)
        }
    )
    spineSelectedPhoto?.let { photo ->
        BookPhotoCropDialog(
            uri = photo,
            mode = BookPhotoMode.SPINE,
            onDismiss = { spineSelectedPhoto = null },
            onResult = { cropped ->
                spineSelectedPhoto = null
                saveSpine(cropped)
            }
        )
    }

}
