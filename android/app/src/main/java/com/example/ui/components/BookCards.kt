package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import com.example.data.local.ReadingHistory
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.BookEntity
import com.example.data.model.BookStatus
import java.io.File
import java.util.Locale

@Composable
fun BookCoverThumbnail(
    coverFile: File?,
    title: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val placeholderBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.secondaryContainer
        )
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(placeholderBrush),
        contentAlignment = Alignment.Center
    ) {
        if (coverFile != null) {
            AsyncImage(
                model = coverFile,
                contentDescription = "Обложка книги $title",
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.AutoStories,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f),
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

@Composable
fun RecentBookCard(
    book: BookEntity,
    coverFile: File?,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    onAddPages: ((String, Int, String, String) -> Unit)? = null,
    onSetPosition: ((String, Int, String, String) -> Unit)? = null,
    onReadFb2: (() -> Unit)? = null
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("recent_book_card_${book.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCoverThumbnail(
                coverFile = coverFile,
                title = book.title,
                modifier = Modifier.size(width = 76.dp, height = 96.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        lineHeight = 20.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = book.author.ifBlank { "Автор не указан" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = formatRating(book.rating),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    if (book.pages > 0) {
                        Text(
                            text = "• ${minOf(book.progress, book.pages)}/${book.pages} стр.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("favorite_toggle_${book.id}")
            ) {
                Icon(
                    imageVector = if (book.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (book.favorite) "Убрать из избранного" else "В избранное",
                    tint = if (book.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Открыть книгу",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(24.dp)
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            BookProgressSummary(book)
            if (onReadFb2 != null) {
                androidx.compose.material3.OutlinedButton(onClick = onReadFb2,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("📖 Продолжить FB2") }
            }
            DailyBookReading(book, onAddPages, onSetPosition)
        }
    }
}

private fun statusIcon(status: BookStatus): ImageVector = when (status) {
    BookStatus.READ -> Icons.Rounded.Check
    BookStatus.READING -> Icons.Outlined.AutoStories
    BookStatus.WANT -> Icons.Rounded.Schedule
    BookStatus.PAUSED -> Icons.Rounded.Pause
    BookStatus.DROPPED -> Icons.Rounded.Close
}

@Composable
fun LibraryBookCard(
    book: BookEntity,
    coverFile: File?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().testTag("library_book_card_${book.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(8.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                BookCoverThumbnail(coverFile, book.title, Modifier.fillMaxSize(), ContentScale.Fit)
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(34.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shadowElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(statusIcon(book.bookStatus), contentDescription = book.bookStatus.label, modifier = Modifier.size(19.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(book.title, style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface, minLines = 2, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            Text(book.author.ifBlank { "Автор не указан" }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            BookProgressSummary(book)
        }
    }
}

@Composable
fun BookProgressSummary(book: BookEntity) {
    val fraction = book.fraction.toFloat().coerceIn(0f, 1f)
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(8.dp)),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round
    )
    Text("%.1f%%".format(book.fraction * 100), style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
}

@Composable
fun DailyBookReading(book: BookEntity, onAddPages: ((String, Int, String, String) -> Unit)? = null, onSetPosition: ((String, Int, String, String) -> Unit)? = null) {
    var today by remember { mutableStateOf(ReadingHistory.today()) }
    LaunchedEffect(Unit) { while (true) { today = ReadingHistory.today(); delay(30000) } }
    val entries = remember(book.readingHistory) { ReadingHistory.parse(book.readingHistory) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Прогресс чтения", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        book.devices.forEach { device ->
            val total = book.totalFor(device)
            val daily = book.pagesOn(device,today)
            val current = book.positionFor(device)
            val yesterday = book.positionFor(device,today)
            if (book.devices.size > 1 || device != "paper") Text(ReadingHistory.label(device), style = MaterialTheme.typography.titleSmall)
            Text("Всего страниц: $total", style = MaterialTheme.typography.bodySmall)
            Text("На конец вчерашнего дня: $yesterday", style = MaterialTheme.typography.bodySmall)
            Text("Прочитано на текущий момент: $current", style = MaterialTheme.typography.bodySmall)
            Text("Прочитано сегодня: $daily стр.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            if (book.devices.size > 1) Text("Всего записано на устройстве: ${entries.filter { it.device == device }.sumOf { it.pages }} стр.", style = MaterialTheme.typography.bodySmall)
            if (onSetPosition != null && total > 0 && (book.bookStatus == BookStatus.READING || (book.bookStatus == BookStatus.READ && daily > 0))) {
                var input by remember(book.id, device, today, current, daily) { mutableStateOf(current.toString()) }
                val target = input.toIntOrNull()
                val valid = target != null && book.canSetPosition(device,today,target)
                androidx.compose.material3.OutlinedTextField(input, { input = it.filter(Char::isDigit).take(9) }, modifier = Modifier.fillMaxWidth(), label = { Text("Текущая страница") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number), isError = target != null && target != current && !valid)
                if (target != null && target != current) Text(if(valid) "Сегодня: ${daily+target-current} стр. (после сохранения)" else "Проверь число страниц. Чтение за другие дни или устройства исправляется в истории.", style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.OutlinedButton(onClick = { target?.let { onSetPosition(book.id, it, device, today) } }, modifier = Modifier.fillMaxWidth(), enabled = valid) { Text("Записать прогресс") }
                if(onAddPages != null && book.bookStatus == BookStatus.READING) listOf(listOf(1,5),listOf(10,50)).forEach { steps ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        steps.forEach { step -> androidx.compose.material3.OutlinedButton(onClick = { onAddPages(book.id,step,device,today) }, modifier = Modifier.weight(1f), enabled = current < total) { Text("+$step") } }
                    }
                }
            }
        }
        if (book.devices.size > 1) Text("Текущая страница пересчитывается между устройствами; сегодня — фактически записанные страницы на каждом.",style=MaterialTheme.typography.bodySmall)
        Text("Общий прогресс: %.2f%%".format(book.fraction*100),style=MaterialTheme.typography.bodySmall)
        Text("XP за страницы сегодня: %.2f".format(entries.filter { it.day == today }.sumOf { it.xp }),style=MaterialTheme.typography.bodySmall)
        if(onAddPages!=null && entries.isNotEmpty()) {
            var history by remember(book.id) { mutableStateOf(false) }
            androidx.compose.material3.TextButton(onClick={history=!history}) { Text(if(history) "Скрыть историю" else "История чтения") }
            if(history) entries.groupBy { it.day to it.device }.toList().asReversed().forEach { (key,records) ->
                val count=records.sumOf { it.pages }
                var corrected by remember(book.id,key,count) { mutableStateOf(count.toString()) }
                Text("${key.first} · ${ReadingHistory.label(key.second)} · $count стр.",style=MaterialTheme.typography.bodySmall)
                androidx.compose.material3.OutlinedTextField(corrected,{corrected=it.filter(Char::isDigit).take(6)},label={Text("Страниц")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                androidx.compose.material3.OutlinedButton(enabled=(corrected.toIntOrNull() ?: -1) in 0 until count,onClick={onAddPages(book.id,corrected.toInt()-count,key.second,key.first)},modifier=Modifier.fillMaxWidth()) { Text("Исправить запись") }
                androidx.compose.material3.TextButton(onClick={onAddPages(book.id,-count,key.second,key.first)},modifier=Modifier.fillMaxWidth()) { Text("Удалить запись") }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("empty_state_action_button")
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

private fun formatRating(rating: Double?): String {
    if (rating == null) return "—"
    return if (rating % 1.0 == 0.0) {
        rating.toInt().toString()
    } else {
        String.format(Locale("ru"), "%.1f", rating)
    }
}
