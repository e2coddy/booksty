package com.example.ui.screens

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.reader.Fb2Document
import com.example.data.reader.Fb2RichLayout
import com.example.data.reader.Fb2Chapter
import com.example.data.reader.Fb2Contents
import com.example.data.reader.Fb2JumpCredit
import com.example.data.reader.Fb2TextStyle
import com.example.data.reader.Fb2ImageAsset
import com.example.data.reader.Fb2LocalLibrary
import com.example.data.reader.Fb2Pagination
import com.example.data.reader.Fb2ReadingCredit
import com.example.data.reader.Fb2BoundaryNavigation
import com.example.data.reader.Fb2InkStore
import com.example.data.reader.Fb2Page
import com.example.data.reader.InkStroke
import com.example.data.reader.InkPoint
import com.example.data.reader.eraseInkStrokes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.BitmapFactory
import kotlin.math.roundToInt

/** Reader appearance is separate from the application theme and remains on the device. */
private data class Fb2Appearance(
    val mode: String = "phone", // phone or eink
    val readingMode: String = "pages", // pages or continuous
    val showPageNumbers: Boolean = true,
    val showFastNavigation: Boolean = true,
    val theme: String = "app",   // app, light or dark
    val lightBackground: String = "#E9E7E2",
    val lightText: String = "#262422",
    val darkBackground: String = "#242424",
    val darkText: String = "#F1EFEB",
    val paperTexture: Boolean = true,
    val fontSize: Float = 21f,
    val serif: Boolean = true
) {
    fun isDark(appDark: Boolean) = when (theme) { "dark" -> true; "light" -> false; else -> appDark }
    fun background(appDark: Boolean): Color = if (mode == "eink") {
        if (isDark(appDark)) Color.Black else Color.White
    } else parseColor(if (isDark(appDark)) darkBackground else lightBackground,
        if (isDark(appDark)) Color(0xFF242424) else Color(0xFFE9E7E2))
    fun ink(appDark: Boolean): Color = if (mode == "eink") {
        if (isDark(appDark)) Color.White else Color.Black
    } else parseColor(if (isDark(appDark)) darkText else lightText,
        if (isDark(appDark)) Color.White else Color(0xFF262422))
}

private fun parseColor(raw: String, fallback: Color): Color =
    runCatching { if (Regex("#[0-9a-fA-F]{6}").matches(raw)) Color(android.graphics.Color.parseColor(raw)) else fallback }
        .getOrDefault(fallback)

private fun validColor(value: String) = Regex("#[0-9a-fA-F]{6}").matches(value)

private fun loadAppearance(library: Fb2LocalLibrary): Fb2Appearance {
    val prefs = library.appearanceStore()
    return Fb2Appearance(
        mode = prefs.getString("mode", "phone")?.takeIf { it == "phone" || it == "eink" } ?: "phone",
        readingMode = prefs.getString("reading_mode", "pages")?.takeIf { it == "pages" || it == "continuous" } ?: "pages",
        showPageNumbers = prefs.getBoolean("show_page_numbers", true),
        showFastNavigation = prefs.getBoolean("show_fast_navigation", true),
        theme = prefs.getString("theme", "app")?.takeIf { it in listOf("app", "light", "dark") } ?: "app",
        lightBackground = prefs.getString("light_bg", "#E9E7E2") ?: "#E9E7E2",
        lightText = prefs.getString("light_fg", "#262422") ?: "#262422",
        darkBackground = prefs.getString("dark_bg", "#242424") ?: "#242424",
        darkText = prefs.getString("dark_fg", "#F1EFEB") ?: "#F1EFEB",
        paperTexture = prefs.getBoolean("paper_texture", true),
        fontSize = prefs.getFloat("font_size", 21f).coerceIn(16f, 34f),
        serif = prefs.getBoolean("serif", true)
    )
}
private fun saveAppearance(library: Fb2LocalLibrary, value: Fb2Appearance) {
    library.appearanceStore().edit().putString("mode", value.mode).putString("theme", value.theme)
        .putString("reading_mode", value.readingMode)
        .putBoolean("show_page_numbers", value.showPageNumbers)
        .putBoolean("show_fast_navigation", value.showFastNavigation)
        .putString("light_bg", value.lightBackground).putString("light_fg", value.lightText)
        .putString("dark_bg", value.darkBackground).putString("dark_fg", value.darkText)
        .putBoolean("paper_texture", value.paperTexture).putFloat("font_size", value.fontSize)
        .putBoolean("serif", value.serif).apply()
}

/** An unobtrusive fine horizontal paper texture, not an image containing book text. */
@Composable
private fun PaperTexture(color: Color, dark: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRect(color)
        val line = if (dark) Color.White.copy(alpha = 0.024f) else Color.Black.copy(alpha = 0.032f)
        val total = (size.height / 3.2f).toInt()
        for (i in 0..total) {
            val y = i * 3.2f
            val leftMargin = ((i * 13) % 17).toFloat()
            drawLine(line, androidx.compose.ui.geometry.Offset(leftMargin, y),
                androidx.compose.ui.geometry.Offset(size.width - ((i * 7) % 19), y),
                strokeWidth = if (i % 5 == 0) 0.8f else 0.42f)
        }
    }
}

@Composable
private fun ReaderOption(text: String, selected: Boolean, ink: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Text(
        text, color = ink, fontSize = 13.sp,
        modifier = Modifier.border(if (selected) 1.8.dp else 1.dp,
            ink.copy(alpha = if (selected) 0.9f else 0.28f), shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp)
    )
}

private data class ReaderPreset(val name: String, val background: String, val ink: String)
private val lightPresets = listOf(
    ReaderPreset("Бумага", "#E9E7E2", "#262422"),
    ReaderPreset("Крем", "#F4E9D7", "#382E27"),
    ReaderPreset("Белый", "#FFFFFF", "#202020"),
    ReaderPreset("Лаванда", "#EEE9F5", "#31263D"),
    ReaderPreset("Шалфей", "#E3ECE4", "#26392D"),
    ReaderPreset("Голубой", "#E4EEF3", "#243B48")
)
private val darkPresets = listOf(
    ReaderPreset("Графит", "#242424", "#F1EFEB"),
    ReaderPreset("Ночь", "#171E29", "#EEF2F7"),
    ReaderPreset("Слива", "#2A2330", "#F3E9F4"),
    ReaderPreset("Какао", "#302724", "#F5EBDD")
)

@Composable
private fun ReaderAppearancePanel(
    appearance: Fb2Appearance,
    appDark: Boolean,
    onChange: (Fb2Appearance) -> Unit,
    onClose: () -> Unit,
    pagePreview: String = ""
) {
    val dark = appearance.isDark(appDark)
    val bg = appearance.background(appDark)
    val ink = appearance.ink(appDark)
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxWidth().fillMaxHeight(0.86f).background(bg).verticalScroll(scroll).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Настройки чтения", color = ink, fontSize = 20.sp, modifier = Modifier.weight(1f))
            Text("Готово", color = ink, modifier = Modifier.clickable(onClick = onClose).padding(8.dp))
        }
        Text("Экран", color = ink, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReaderOption("Телефон", appearance.mode == "phone", ink) { onChange(appearance.copy(mode = "phone")) }
            ReaderOption("Электронная книга", appearance.mode == "eink", ink) { onChange(appearance.copy(mode = "eink")) }
        }
        if (appearance.mode == "eink") {
            Text("Чёрно-белый режим: без цвета и текстуры, подходит для Android-устройств с E-Ink экраном.",
                color = ink.copy(alpha = .8f), fontSize = 13.sp)
        }
        Text("Тема читалки", color = ink, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            ReaderOption("Как в Booksty", appearance.theme == "app", ink) { onChange(appearance.copy(theme = "app")) }
            ReaderOption("Светлая", appearance.theme == "light", ink) { onChange(appearance.copy(theme = "light")) }
            ReaderOption("Тёмная", appearance.theme == "dark", ink) { onChange(appearance.copy(theme = "dark")) }
        }
        Text("Размер шрифта: ${appearance.fontSize.roundToInt()}", color = ink)
        Slider(value = appearance.fontSize, onValueChange = { onChange(appearance.copy(fontSize = it)) },
            valueRange = 16f..34f,
            colors = SliderDefaults.colors(thumbColor = ink, activeTrackColor = ink.copy(alpha = .8f),
                inactiveTrackColor = ink.copy(alpha = .3f)))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReaderOption("С засечками", appearance.serif, ink) { onChange(appearance.copy(serif = true)) }
            ReaderOption("Без засечек", !appearance.serif, ink) { onChange(appearance.copy(serif = false)) }
        }
        HorizontalDivider(color = ink.copy(alpha = .16f))
        Text("\u0420\u0435\u0436\u0438\u043c \u0447\u0442\u0435\u043d\u0438\u044f", color = ink, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReaderOption("\u0421\u0442\u0440\u0430\u043d\u0438\u0446\u044b", appearance.readingMode == "pages", ink) {
                onChange(appearance.copy(readingMode = "pages"))
            }
            ReaderOption("\u041b\u0435\u043d\u0442\u0430 \u2193", appearance.readingMode == "continuous", ink) {
                onChange(appearance.copy(readingMode = "continuous"))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Показывать номер страницы", color = ink, fontSize = 14.sp)
                Text("Внизу экрана: текущая / всего страниц FB2", color = ink.copy(alpha = .72f), fontSize = 12.sp)
            }
            Switch(checked = appearance.showPageNumbers,
                onCheckedChange = { onChange(appearance.copy(showPageNumbers = it)) },
                colors = SwitchDefaults.colors(checkedThumbColor = bg,
                    checkedTrackColor = ink, uncheckedThumbColor = ink,
                    uncheckedTrackColor = bg, uncheckedBorderColor = ink))
        }
        if (pagePreview.isNotBlank() && appearance.showPageNumbers) {
            Text("\u0421\u0435\u0439\u0447\u0430\u0441: $pagePreview", color = ink.copy(alpha = .78f), fontSize = 13.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("\u041f\u043e\u043b\u0437\u0443\u043d\u043e\u043a \u0431\u044b\u0441\u0442\u0440\u043e\u0433\u043e \u043f\u0435\u0440\u0435\u0445\u043e\u0434\u0430", color = ink, fontSize = 14.sp)
                Text("\u041f\u0435\u0440\u0435\u0445\u043e\u0434 \u043a \u043b\u044e\u0431\u043e\u0439 \u0441\u0442\u0440\u0430\u043d\u0438\u0446\u0435 \u0431\u0435\u0437 \u043a\u043d\u043e\u043f\u043e\u043a", color = ink.copy(alpha = .72f), fontSize = 12.sp)
            }
            Switch(checked = appearance.showFastNavigation,
                onCheckedChange = { onChange(appearance.copy(showFastNavigation = it)) },
                colors = SwitchDefaults.colors(checkedThumbColor = bg,
                    checkedTrackColor = ink, uncheckedThumbColor = ink,
                    uncheckedTrackColor = bg, uncheckedBorderColor = ink))
        }
        if (appearance.mode == "phone") {
            HorizontalDivider(color = ink.copy(alpha = .16f))
            Text("Цвета фона и текста", color = ink, fontSize = 15.sp)
            val presets = if (dark) darkPresets else lightPresets
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                presets.chunked(3).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.forEach { preset ->
                            val currentBg = if (dark) appearance.darkBackground else appearance.lightBackground
                            ReaderOption(preset.name, currentBg.equals(preset.background, true), ink) {
                                onChange(if (dark) appearance.copy(darkBackground = preset.background, darkText = preset.ink)
                                else appearance.copy(lightBackground = preset.background, lightText = preset.ink))
                            }
                        }
                    }
                }
            }
            val currentBackground = if (dark) appearance.darkBackground else appearance.lightBackground
            val currentText = if (dark) appearance.darkText else appearance.lightText
            var backgroundInput by remember(dark, currentBackground) { mutableStateOf(currentBackground) }
            var textInput by remember(dark, currentText) { mutableStateOf(currentText) }
            OutlinedTextField(
                value = backgroundInput, onValueChange = { value ->
                    backgroundInput = value.take(7)
                    if (validColor(backgroundInput)) onChange(if (dark) appearance.copy(darkBackground = backgroundInput) else appearance.copy(lightBackground = backgroundInput))
                }, label = { Text("Свой цвет фона: #RRGGBB") }, singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = ink, unfocusedTextColor = ink,
                    focusedBorderColor = ink, unfocusedBorderColor = ink.copy(alpha = .5f),
                    focusedLabelColor = ink, unfocusedLabelColor = ink), modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = textInput, onValueChange = { value ->
                    textInput = value.take(7)
                    if (validColor(textInput)) onChange(if (dark) appearance.copy(darkText = textInput) else appearance.copy(lightText = textInput))
                }, label = { Text("Свой цвет текста: #RRGGBB") }, singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = ink, unfocusedTextColor = ink,
                    focusedBorderColor = ink, unfocusedBorderColor = ink.copy(alpha = .5f),
                    focusedLabelColor = ink, unfocusedLabelColor = ink), modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Фактура бумаги", color = ink, modifier = Modifier.weight(1f))
                Switch(checked = appearance.paperTexture,
                    onCheckedChange = { onChange(appearance.copy(paperTexture = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = bg, checkedTrackColor = ink,
                        uncheckedThumbColor = ink, uncheckedTrackColor = bg, uncheckedBorderColor = ink))
            }
        }
    }
}

/** Decode embedded FB2 illustrations downsampled to screen-size to avoid large bitmaps.
 * The encoded data stays private in the book file; never fetch external images.
 */
private fun decodeIllustration(image: Fb2ImageAsset): android.graphics.Bitmap? {
    val bytes = image.data
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 1400 || bounds.outHeight / sample > 1900) sample *= 2
    return try {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (_: Exception) { null }
}

private fun annotatedText(
    document: Fb2Document, start: Int, end: Int, fontSize: Float
): AnnotatedString = buildAnnotatedString {
    append(document.text.substring(start, end))
    for (range in document.styles) {
        val a = maxOf(start, range.start)
        val b = minOf(end, range.endExclusive)
        if (a >= b) continue
        val style = when (range.kind) {
            Fb2TextStyle.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
            Fb2TextStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
            Fb2TextStyle.TITLE -> SpanStyle(fontWeight = FontWeight.Bold, fontSize = (fontSize * 1.18f).sp)
            Fb2TextStyle.SUBTITLE -> SpanStyle(fontWeight = FontWeight.SemiBold,
                fontSize = (fontSize * 1.07f).sp)
            Fb2TextStyle.EPIGRAPH -> SpanStyle(fontStyle = FontStyle.Italic)
            Fb2TextStyle.CODE -> SpanStyle(fontFamily = FontFamily.Monospace)
        }
        addStyle(style, a - start, b - start)
    }
}

@Composable
private fun Fb2Illustration(asset: Fb2ImageAsset?, description: String, ink: Color, monochrome: Boolean) {
    if (asset == null) {
        Text(description.ifBlank { "Иллюстрация недоступна" },
            color = ink.copy(alpha = 0.65f), fontSize = 12.sp)
        return
    }
    val loading by produceState<Pair<Boolean, android.graphics.Bitmap?>>(false to null, asset) {
        value = true to withContext(Dispatchers.Default) { decodeIllustration(asset) }
    }
    if (!loading.first) {
        Text("Загрузка иллюстрации…", color = ink.copy(alpha = 0.55f), fontSize = 12.sp)
    } else if (loading.second != null) {
        val picture = loading.second!!
        val maxImageHeight = (LocalConfiguration.current.screenHeightDp * 0.75f).dp
        BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 5.dp),
            contentAlignment = Alignment.Center) {
            val ratio = picture.width.toFloat() / picture.height.coerceAtLeast(1)
            val imageHeight = (maxWidth / ratio).coerceAtMost(maxImageHeight).coerceAtLeast(28.dp)
            Image(bitmap = picture.asImageBitmap(), contentDescription = description.ifBlank { "Иллюстрация книги" },
                modifier = Modifier.fillMaxWidth().height(imageHeight),
                contentScale = ContentScale.Fit,
                colorFilter = if (monochrome) ColorFilter.colorMatrix(
                    ColorMatrix().apply { setToSaturation(0f) }) else null)
        }
    } else {
        Text(description.ifBlank { "Не удалось открыть иллюстрацию" },
            color = ink.copy(alpha = 0.65f), fontSize = 12.sp)
    }
}

/** A page has a stable text anchor; illustrations and rich typography only alter presentation.
 * Strokes remain associated with the same virtual page and are never deleted.
 */
@Composable
private fun Fb2TextWithInk(
    index: Int, page: Fb2Page, document: Fb2Document, appearance: Fb2Appearance, ink: Color,
    strokes: List<InkStroke>, drawing: Boolean, erasing: Boolean, penColor: Int,
    onStroke: (Int, InkStroke) -> Unit, onErase: (Int, List<InkPoint>) -> Unit
) {
    val elements = remember(document, page.start, page.endExclusive) {
        Fb2RichLayout.elements(document, page)
    }
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            for (element in elements) {
                val illustration = element.image
                if (element.chapterDivider) {
                    HorizontalDivider(color = ink.copy(alpha = .27f), modifier = Modifier.padding(vertical = 9.dp))
                } else if (illustration != null) {
                    Fb2Illustration(document.images[illustration.imageId], illustration.description, ink,
                        monochrome = appearance.mode == "eink")
                } else if (element.endExclusive > element.start) {
                    val richText = remember(document, element.start, element.endExclusive, appearance.fontSize) {
                        annotatedText(document, element.start, element.endExclusive, appearance.fontSize)
                    }
                    Text(richText, color = ink, fontSize = appearance.fontSize.sp,
                        lineHeight = (appearance.fontSize * 1.53f).sp,
                        fontFamily = if (appearance.serif) FontFamily.Serif else FontFamily.SansSerif,
                        modifier = Modifier.fillMaxWidth())
                }
            }
        }
        Fb2InkLayer(index, strokes, drawing, erasing, penColor,
            modifier = Modifier.matchParentSize(),
            onStroke = { onStroke(index, it) }, onErase = { onErase(index, it) })
    }
}

/** Book-local table of contents. Rendered inside the reader Dialog to avoid overlay conflicts. */
@Composable
private fun Fb2ContentsPanel(
    chapters: List<Fb2Chapter>, currentPage: Int, pageCount: Int,
    background: Color, ink: Color, onSelect: (Int) -> Unit, onClose: () -> Unit
) {
    Column(Modifier.fillMaxWidth().fillMaxHeight(.84f)
        .background(background, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
        .padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("\u041e\u0433\u043b\u0430\u0432\u043b\u0435\u043d\u0438\u0435", color = ink,
                fontSize = 21.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("\u0417\u0430\u043a\u0440\u044b\u0442\u044c", color = ink) }
        }
        Text("\u0421\u0442\u0440\u0430\u043d\u0438\u0446\u0430 $currentPage \u0438\u0437 $pageCount", color = ink.copy(alpha = .7f),
            fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
        HorizontalDivider(color = ink.copy(alpha = .18f))
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(count = chapters.size, key = { it }) { index ->
                val chapter = chapters[index]
                Row(Modifier.fillMaxWidth().clickable { onSelect(chapter.pageIndex) }
                    .padding(vertical = 13.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(chapter.title, color = ink,
                        fontWeight = if (chapter.pageIndex == currentPage - 1) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f), fontSize = 15.sp)
                    Spacer(Modifier.width(10.dp))
                    Text("${chapter.pageIndex + 1}", color = ink.copy(alpha = .66f), fontSize = 13.sp)
                }
                HorizontalDivider(color = ink.copy(alpha = .11f))
            }
        }
    }
}

/** Full-screen offline FB2 reader with page taps, vertical feed and private stylus notes. */
@Composable
fun Fb2ReaderDialog(
    bookId: String,
    appDark: Boolean,
    phoneEditionPages: Int,
    einkEditionPages: Int,
    onDismiss: () -> Unit,
    onCreditedPosition: suspend (String, Int) -> Boolean
) {
    val context = LocalContext.current
    val library = remember(context) { Fb2LocalLibrary(context) }
    val inkStore = remember(context) { Fb2InkStore(context) }
    var appearance by remember { mutableStateOf(loadAppearance(library)) }
    var document by remember(bookId) { mutableStateOf<Fb2Document?>(null) }
    var error by remember(bookId) { mutableStateOf<String?>(null) }
    var settings by remember { mutableStateOf(false) }
    var contentsOpen by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var sliderPage by remember { mutableFloatStateOf(1f) }
    var drawing by remember { mutableStateOf(false) }
    var erasing by remember { mutableStateOf(false) }
    var redPen by remember { mutableStateOf(false) }
    val inkPages = remember(bookId) { mutableStateMapOf<Int, List<InkStroke>>() }
    var currentFingerprint by remember(bookId) { mutableStateOf("") }
    var inkError by remember(bookId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val continuousScroll = rememberLazyListState()
    var pageIndex by remember(bookId) { mutableIntStateOf(0) }
    var creditedThrough by remember(bookId) { mutableIntStateOf(library.creditThrough(bookId)) }
    var queuedThrough by remember(bookId) { mutableIntStateOf(library.creditThrough(bookId)) }
    var saveError by remember(bookId) { mutableStateOf<String?>(null) }
    var closing by remember(bookId) { mutableStateOf(false) }
    val saveMutex = remember(bookId) { Mutex() }
    val inkMutex = remember(bookId) { Mutex() }
    val pages = remember(document) { document?.let { Fb2Pagination.pages(it.text) }.orEmpty() }
    val chapters = remember(document, pages) { document?.let { Fb2Contents.chapters(it, pages) }.orEmpty() }
    val dark = appearance.isDark(appDark)
    val background = appearance.background(appDark)
    val ink = appearance.ink(appDark)
    val penColor = if (appearance.mode == "eink") {
        if (dark) android.graphics.Color.WHITE else android.graphics.Color.BLACK
    } else if (redPen) 0xFFB43A46.toInt() else if (dark) 0xFFDDD7FF.toInt() else 0xFF352982.toInt()

    LaunchedEffect(bookId) {
        error = null
        try {
            val result = withContext(Dispatchers.IO) { library.loadBook(bookId) }
            val fingerprint = Fb2InkStore.fingerprint(result.text)
            inkPages.clear()
            inkPages.putAll(withContext(Dispatchers.IO) { inkStore.read(bookId, fingerprint) })
            currentFingerprint = fingerprint
            document = result
            val computed = Fb2Pagination.pages(result.text)
            pageIndex = Fb2Pagination.indexForOffset(computed, library.bookmark(bookId))
        } catch (e: Exception) { error = e.localizedMessage ?: "FB2 could not be opened" }
    }
    LaunchedEffect(pageIndex, appearance.readingMode) {
        if (appearance.readingMode == "pages") scroll.scrollTo(0)
    }
    fun saveInk() {
        if (currentFingerprint.isBlank()) return
        val snapshot = inkPages.toMap()
        val fingerprint = currentFingerprint
        scope.launch {
            inkMutex.withLock {
                try { withContext(Dispatchers.IO) { inkStore.write(bookId, fingerprint, snapshot) }; inkError = null }
                catch (e: Exception) { inkError = e.localizedMessage ?: "Could not save handwriting" }
            }
        }
    }
    fun insertStroke(index: Int, stroke: InkStroke) {
        val current = inkPages[index].orEmpty()
        if (current.size < 800) { inkPages[index] = current + stroke; saveInk() }
    }
    fun erasePath(index: Int, path: List<InkPoint>) {
        val old = inkPages[index].orEmpty()
        val changed = eraseInkStrokes(old, path)
        if (changed.size != old.size) { inkPages[index] = changed; saveInk() }
    }
    fun closeReader() {
        if (closing) return
        closing = true
        scope.launch {
            saveMutex.withLock { /* page-turn writes completed */ }
            inkMutex.withLock { /* handwriting changes completed */ }
            onDismiss()
        }
    }
    BackHandler { if (contentsOpen) contentsOpen = false else if (settings) settings = false else if (drawing) drawing = false else closeReader() }

    /** All jumps are absolute: the repository only credits positions beyond its
     * saved high-water mark, while the local exclusive-index guard deduplicates
     * rapid turns and backwards/forward visits. Bookmarks are saved separately
     * even if cloud progress cannot be recorded immediately. */
    fun submitCreditThrough(exclusiveIndex: Int) {
        val loaded = document ?: return
        if (closing || pages.isEmpty()) return
        val targetIndex = Fb2JumpCredit.newCreditTarget(exclusiveIndex, queuedThrough, pages.size) ?: return
        val device = if (appearance.mode == "eink") "reader" else "phone"
        val editionPages = if (device == "reader") einkEditionPages else phoneEditionPages
        val physicalPosition = Fb2ReadingCredit.targetPages(
            pages[targetIndex - 1].endExclusive, loaded.text.length, editionPages
        )
        queuedThrough = targetIndex
        scope.launch {
            saveMutex.withLock {
                val savedThrough = library.creditThrough(bookId)
                if (targetIndex <= savedThrough) return@withLock
                val success = try { onCreditedPosition(device, physicalPosition) }
                    catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (_: Exception) { false }
                if (success) {
                    library.saveCreditThrough(bookId, targetIndex)
                    creditedThrough = maxOf(creditedThrough, targetIndex)
                    queuedThrough = maxOf(queuedThrough, targetIndex)
                    saveError = null
                } else {
                    queuedThrough = library.creditThrough(bookId)
                    saveError = "\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0441\u043e\u0445\u0440\u0430\u043d\u0438\u0442\u044c \u043f\u0440\u043e\u0433\u0440\u0435\u0441\u0441"
                }
            }
        }
    }
    fun moveTo(next: Int) {
        if (closing || next !in pages.indices || next == pageIndex) return
        val previous = pageIndex
        // The text between the previous highest credited page and this destination
        // is counted once, including table-of-contents and slider navigation.
        if (next > previous) submitCreditThrough(next)
        pageIndex = next
        library.saveBookmark(bookId, pages[next].start)
        if (appearance.readingMode == "continuous") {
            scope.launch { continuousScroll.scrollToItem(next) }
        }
    }

    // In the paged mode a page can be taller than the viewport. A further swipe
    // after reaching the bottom/top crosses into the next/previous virtual page;
    // no arrows and no second tap are required. The continuous mode instead
    // uses a single LazyColumn spanning *all* pages.
    val edgeSwipePx = with(LocalDensity.current) { 64.dp.toPx() }
    val pageEdgeScroll = remember(pageIndex, pages.size, appearance.readingMode, edgeSwipePx) {
        val boundary = Fb2BoundaryNavigation(edgeSwipePx)
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset, available: Offset, source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput) {
                    boundary.reset()
                    return Offset.Zero
                }
                val next = boundary.consume(
                    available.y, atTop = scroll.value <= 0,
                    atBottom = scroll.value >= scroll.maxValue,
                    pageIndex = pageIndex, pageCount = pages.size
                )
                if (next != null) moveTo(next)
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(appearance.readingMode, pages.size) {
        if (appearance.readingMode == "continuous" && pages.isNotEmpty()) {
            continuousScroll.scrollToItem(pageIndex)
            var previous = pageIndex
            snapshotFlow { continuousScroll.firstVisibleItemIndex }.collect { next ->
                if (next in pages.indices && next != previous) {
                    if (next > previous) submitCreditThrough(next)
                    pageIndex = next
                    library.saveBookmark(bookId, pages[next].start)
                    previous = next
                }
            }
        }
    }

    Dialog(onDismissRequest = { closeReader() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(background)) {
            if (appearance.mode == "phone" && appearance.paperTexture)
                PaperTexture(background, dark, Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("\u2190  \u041d\u0430\u0437\u0430\u0434", color = ink, fontSize = 14.sp,
                        modifier = Modifier.clickable(onClick = { closeReader() }).padding(end = 10.dp))
                    Text(document?.title ?: "FB2", color = ink, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { settings = false; contentsOpen = true },
                        modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.MenuBook,
                            contentDescription = "\u041e\u0433\u043b\u0430\u0432\u043b\u0435\u043d\u0438\u0435", tint = ink)
                    }
                    Text(if (drawing) "\u2713" else "\u270e", color = ink, fontSize = 21.sp,
                        modifier = Modifier.clickable { drawing = !drawing }.padding(9.dp))
                    Text("Aa", color = ink, fontSize = 18.sp,
                        modifier = Modifier.clickable { settings = !settings }.padding(8.dp))
                }
                if (document != null && pages.size > 1 && appearance.showFastNavigation) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("1", color = ink.copy(alpha = .65f), fontSize = 12.sp)
                        Slider(
                            value = if (scrubbing) sliderPage else (pageIndex + 1).toFloat(),
                            onValueChange = { sliderPage = it; scrubbing = true },
                            onValueChangeFinished = {
                                val target = sliderPage.roundToInt().coerceIn(1, pages.size) - 1
                                scrubbing = false
                                moveTo(target)
                            },
                            valueRange = 1f..pages.size.toFloat(),
                            modifier = Modifier.weight(1f).height(44.dp)
                                .semantics { contentDescription = "\u0411\u044b\u0441\u0442\u0440\u044b\u0439 \u043f\u0435\u0440\u0435\u0445\u043e\u0434 \u043f\u043e \u0441\u0442\u0440\u0430\u043d\u0438\u0446\u0430\u043c" },
                            colors = SliderDefaults.colors(
                                thumbColor = if (appearance.mode == "eink") ink else Color(0xFF009CA8),
                                activeTrackColor = if (appearance.mode == "eink") ink else Color(0xFF009CA8),
                                inactiveTrackColor = ink.copy(alpha = .24f))
                        )
                        Text("${pages.size}", color = ink.copy(alpha = .65f), fontSize = 12.sp)
                        if (scrubbing) Text("${sliderPage.roundToInt()}", color = ink, fontSize = 12.sp)
                    }
                }
                if (drawing) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReaderOption("\u270e", !erasing, ink) { erasing = false }
                        ReaderOption("\u232b", erasing, ink) { erasing = true }
                        if (appearance.mode == "phone") {
                            ReaderOption("\u25cf", redPen, if (redPen) Color(0xFFB43A46) else ink) { redPen = !redPen; erasing = false }
                        }
                        ReaderOption("\u21b6", false, ink) {
                            val old = inkPages[pageIndex].orEmpty()
                            if (old.isNotEmpty()) { inkPages[pageIndex] = old.dropLast(1); saveInk() }
                        }
                        Spacer(Modifier.weight(1f))
                        ReaderOption("\u2713", false, ink) { drawing = false }
                    }
                }
                HorizontalDivider(color = ink.copy(alpha = .2f))
                when {
                    error != null -> Text("\u041e\u0448\u0438\u0431\u043a\u0430: $error", color = ink, modifier = Modifier.padding(24.dp))
                    document == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ink)
                    }
                    else -> {
                        if (appearance.readingMode == "continuous") {
                            LazyColumn(state = continuousScroll,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                userScrollEnabled = !drawing,
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(count = pages.size, key = { index -> pages[index].start }) { index ->
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Fb2TextWithInk(index, pages[index], document!!, appearance, ink,
                                            inkPages[index].orEmpty(), drawing, erasing, penColor,
                                            ::insertStroke, ::erasePath)
                                        if (index < pages.lastIndex) {
                                            Box(Modifier.fillMaxWidth().height(1.dp).drawBehind {
                                                drawLine(ink.copy(alpha = .42f), Offset(0f, 0f),
                                                    Offset(size.width, 0f), strokeWidth = 1.5f,
                                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f)))
                                            })
                                        }
                                    }
                                }
                            }
                        } else {
                            var horizontalDrag by remember { mutableFloatStateOf(0f) }
                            Box(Modifier.weight(1f).fillMaxWidth()
                                .then(if (drawing) Modifier else Modifier.pointerInput(pageIndex, pages.size) {
                                    detectTapGestures(onTap = { position ->
                                        when {
                                            position.x <= size.width * 0.45f -> moveTo(pageIndex - 1)
                                            position.x >= size.width * 0.55f -> moveTo(pageIndex + 1)
                                        }
                                    })
                                })
                                .then(if (drawing) Modifier else Modifier.pointerInput(pageIndex, pages.size) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { horizontalDrag = 0f },
                                        onDragEnd = {
                                            if (horizontalDrag < -90f) moveTo(pageIndex + 1)
                                            else if (horizontalDrag > 90f) moveTo(pageIndex - 1)
                                        },
                                        onHorizontalDrag = { change, delta ->
                                            horizontalDrag += delta
                                            change.consume()
                                        })
                                })) {
                                Column(Modifier.fillMaxSize()
                                    .nestedScroll(pageEdgeScroll)
                                    .verticalScroll(scroll)
                                    .padding(horizontal = 24.dp, vertical = 20.dp)) {
                                    Fb2TextWithInk(pageIndex, pages[pageIndex], document!!, appearance, ink,
                                        inkPages[pageIndex].orEmpty(), drawing, erasing, penColor,
                                        ::insertStroke, ::erasePath)
                                }
                            }
                        }
                        // The reading screen shows page numbers only in the footer.
                        // Percentages are still used in the book's stats, not displayed here.
                        if (appearance.showPageNumbers || pageIndex == pages.lastIndex) {
                            HorizontalDivider(color = ink.copy(alpha = .2f))
                            Column(Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                // Keep the completion control available independently of page-number settings.
                                if (pageIndex == pages.lastIndex) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.End) {
                                        ReaderOption(if (creditedThrough >= pages.size) "\u0413\u043e\u0442\u043e\u0432\u043e \u2713" else "\u041f\u0440\u043e\u0447\u0438\u0442\u0430\u043d\u043e", false, ink) {
                                            submitCreditThrough(pages.size)
                                        }
                                    }
                                }
                                if (appearance.showPageNumbers) {
                                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                                        contentAlignment = Alignment.Center) {
                                        Text("${pageIndex + 1} / ${pages.size}",
                                            color = ink.copy(alpha = .82f), fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        if (saveError != null || inkError != null) {
                            Text(saveError ?: inkError.orEmpty(), color = ink, fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
                        }
                    }
                }
            }
            if (settings) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f))
                    .clickable { settings = false }, contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().clickable { }) {
                        ReaderAppearancePanel(appearance, appDark,
                            onChange = { new -> appearance = new; saveAppearance(library, new) },
                            onClose = { settings = false },
                            pagePreview = if (pages.isEmpty()) "" else "${pageIndex + 1} / ${pages.size}")
                    }
                }
            }
            if (contentsOpen) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f))
                    .clickable { contentsOpen = false }, contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().clickable { }) {
                        Fb2ContentsPanel(chapters, pageIndex + 1, pages.size, background, ink,
                            onSelect = { index ->
                                contentsOpen = false
                                moveTo(index)
                            }, onClose = { contentsOpen = false })
                    }
                }
            }
        }
    }
}
