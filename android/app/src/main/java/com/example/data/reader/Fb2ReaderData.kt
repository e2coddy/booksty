package com.example.data.reader

import android.content.Context
import android.util.Base64
import android.net.Uri
import android.provider.OpenableColumns
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.FilterInputStream
import java.io.InputStream
import java.io.File
import java.util.zip.ZipInputStream

private class CappedInputStream(source: InputStream, private val maxBytes: Long) : FilterInputStream(source) {
    private var bytesRead = 0L
    override fun read(): Int {
        val value = super.read()
        if (value >= 0 && ++bytesRead > maxBytes) error("Слишком большой файл FB2")
        return value
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val n = super.read(buffer, offset, length)
        if (n > 0) { bytesRead += n; if (bytesRead > maxBytes) error("Слишком большой файл FB2") }
        return n
    }
}

object Fb2Parser {
    private const val MAX_TEXT_CHARS = 12_000_000

    fun parse(source: InputStream, zipped: Boolean): Fb2Document {
        if (!zipped) return parseXml(CappedInputStream(source, 60L * 1024 * 1024))
        // ZIPs from e-book collections may contain metadata or covers alongside an FB2 file.
        ZipInputStream(source).use { zip ->
            var entry = zip.nextEntry
            var entries = 0
            while (entry != null && entries++ < 64) {
                if (!entry.isDirectory && entry.name.endsWith(".fb2", ignoreCase = true)) {
                    return parseXml(CappedInputStream(zip, 60L * 1024 * 1024))
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        error("В архиве нет файла .fb2")
    }

    private const val MAX_IMAGE_BYTES = 6 * 1024 * 1024
    private const val MAX_IMAGES_TOTAL = 24 * 1024 * 1024
    private const val MAX_IMAGES = 180
    private const val MAX_STYLES = 100_000

    /** Images live in <binary> elements (often after </body>); <image l:href="#id"/>
     * marks a position in the main body. No new characters are inserted into
     * the plain text: existing pagination, bookmarks, XP and fingerprints stay stable.
     */
    private fun parseXml(source: InputStream): Fb2Document {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(source, null) // Honours Windows-1251 and other XML declarations.
        val path = ArrayList<String>()
        val body = StringBuilder()
        val bookTitle = StringBuilder()
        val firstName = StringBuilder()
        val middleName = StringBuilder()
        val lastName = StringBuilder()
        val styles = ArrayList<Fb2StyleRange>()
        val anchors = ArrayList<Fb2ImageAnchor>()
        val chapterBreaks = ArrayList<Int>()
        val assets = LinkedHashMap<String, Fb2ImageAsset>()
        val openStyles = ArrayList<Triple<Int, Int, Fb2TextStyle>>()
        var mainBodyDepth = -1
        var bodySeen = false
        var binaryId: String? = null
        var binaryMime = ""
        var binaryData: StringBuilder? = null
        var totalImageBytes = 0
        var event = parser.eventType

        fun attr(name: String): String? {
            for (index in 0 until parser.attributeCount) {
                // The XLink attribute is namespaced, but its local name is "href".
                if (parser.getAttributeName(index).substringAfter(':') == name)
                    return parser.getAttributeValue(index)
            }
            return null
        }
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.substringAfter(':').lowercase()
                    path.add(name)
                    if (name == "body" && !bodySeen && attr("name")?.lowercase() !in listOf("notes", "comments")) {
                        mainBodyDepth = path.size
                        bodySeen = true
                    }
                    val inBody = mainBodyDepth > 0 && path.size > mainBodyDepth
                    if (inBody && name == "empty-line") body.append('\n')
                    if (inBody && name == "section" && body.any { !it.isWhitespace() } &&
                        chapterBreaks.lastOrNull() != body.length) chapterBreaks.add(body.length)
                    if (inBody && name == "image" && anchors.size < MAX_IMAGES) {
                        val ref = attr("href")?.trim()?.takeIf { it.startsWith('#') }?.removePrefix("#")
                        if (!ref.isNullOrBlank()) anchors.add(Fb2ImageAnchor(body.length, ref, attr("alt").orEmpty()))
                    }
                    if (inBody && openStyles.size < MAX_STYLES) {
                        val kind = when (name) {
                            "strong" -> Fb2TextStyle.BOLD
                            "emphasis" -> Fb2TextStyle.ITALIC
                            "title" -> Fb2TextStyle.TITLE
                            "subtitle" -> Fb2TextStyle.SUBTITLE
                            "epigraph" -> Fb2TextStyle.EPIGRAPH
                            "code" -> Fb2TextStyle.CODE
                            else -> null
                        }
                        if (kind != null) openStyles.add(Triple(path.size, body.length, kind))
                    }
                    if (name == "binary" && path.size == 2 && assets.size < MAX_IMAGES) {
                        binaryId = attr("id")?.trim()
                        binaryMime = attr("content-type")?.trim()?.lowercase().orEmpty()
                        binaryData = if (!binaryId.isNullOrBlank() && binaryMime in setOf(
                                "image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif") &&
                            totalImageBytes < MAX_IMAGES_TOTAL) StringBuilder() else null
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    val text = parser.text.orEmpty()
                    if (binaryData != null && path.lastOrNull() == "binary") {
                        // Base64 is around 4/3 the file size. Oversized images are
                        // omitted without discarding the rest of the readable book.
                        val target = binaryData
                        if (target.length + text.length <= (MAX_IMAGE_BYTES * 4 / 3 + 4096)) target.append(text)
                        else binaryData = null
                    } else if (mainBodyDepth > 0 && path.size > mainBodyDepth &&
                        path.any { it in setOf("p", "v", "subtitle", "text-author") }) {
                        body.append(text)
                        check(body.length <= MAX_TEXT_CHARS) { "Книга слишком большая для чтения на устройстве" }
                    } else if (path.size >= 3 && path.takeLast(2) == listOf("title-info", "book-title")) bookTitle.append(text)
                    else if (path.size >= 4 && path.takeLast(3) == listOf("title-info", "author", "first-name")) firstName.append(text)
                    else if (path.size >= 4 && path.takeLast(3) == listOf("title-info", "author", "middle-name")) middleName.append(text)
                    else if (path.size >= 4 && path.takeLast(3) == listOf("title-info", "author", "last-name")) lastName.append(text)
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.substringAfter(':').lowercase()
                    // Finish the text span before paragraph/chapter separators are added.
                    if (mainBodyDepth > 0 && path.size > mainBodyDepth && openStyles.isNotEmpty()) {
                        val last = openStyles.last()
                        if (last.first == path.size) {
                            openStyles.removeAt(openStyles.lastIndex)
                            if (body.length > last.second && styles.size < MAX_STYLES)
                                styles.add(Fb2StyleRange(last.second, body.length, last.third))
                        }
                    }
                    if (name == "binary" && path.size == 2) {
                        val id = binaryId
                        val encoded = binaryData
                        if (id != null && encoded != null && id !in assets) {
                            val data = runCatching { Base64.decode(encoded.toString(), Base64.DEFAULT) }.getOrNull()
                            if (data != null && data.isNotEmpty() && data.size <= MAX_IMAGE_BYTES &&
                                totalImageBytes + data.size <= MAX_IMAGES_TOTAL) {
                                assets[id] = Fb2ImageAsset(binaryMime, data)
                                totalImageBytes += data.size
                            }
                        }
                        binaryId = null
                        binaryData = null
                    }
                    if (mainBodyDepth > 0 && path.size >= mainBodyDepth && name in setOf("p", "v", "subtitle", "title", "stanza", "section", "epigraph")) {
                        if (body.isNotEmpty() && body.last() != '\n') body.append('\n')
                        if (name in setOf("title", "section") && body.isNotEmpty()) body.append('\n')
                    }
                    if (name == "body" && path.size == mainBodyDepth) mainBodyDepth = -1
                    if (path.isNotEmpty()) path.removeAt(path.lastIndex)
                }
            }
            event = parser.next()
        }
        // Important: trim exactly as the previous text-only parser did.
        val rawText = body.toString()
        val trimStart = rawText.indexOfFirst { !it.isWhitespace() }.takeIf { it >= 0 } ?: 0
        val plainText = rawText.trim()
        require(plainText.isNotEmpty() || anchors.isNotEmpty()) { "В FB2 не найден текст книги" }
        val stableText = plainText.ifEmpty { "\u200B" } // Invisible content anchor for image-only FB2 books.
        val clippedStyles = styles.mapNotNull { span ->
            val start = (span.start - trimStart).coerceIn(0, stableText.length)
            val end = (span.endExclusive - trimStart).coerceIn(0, stableText.length)
            if (start < end) Fb2StyleRange(start, end, span.kind) else null
        }
        val clippedAnchors = anchors.map { anchor ->
            anchor.copy(offset = (anchor.offset - trimStart).coerceIn(0, stableText.length))
        }
        return Fb2Document(bookTitle.toString().trim().ifBlank { "Без названия" },
            listOf(firstName.toString().trim(), middleName.toString().trim(), lastName.toString().trim())
                .filter { it.isNotBlank() }.joinToString(" "), stableText, clippedStyles, clippedAnchors,
            // Do not retain unused cover art or other binaries after parsing.
            assets.filterKeys { id -> clippedAnchors.any { it.imageId == id } },
            chapterBreaks.map { (it - trimStart).coerceIn(0, stableText.length) }.distinct())
    }
}

/** Private per-device FB2 storage plus independent reader bookmarks and preferences. */
class Fb2LocalLibrary(context: Context) {
    private val appContext = context.applicationContext
    private val files = File(appContext.filesDir, "fb2_library").apply { mkdirs() }
    private val store = appContext.getSharedPreferences("booksty_fb2_reader", Context.MODE_PRIVATE)

    private fun key(bookId: String) = bookId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    private fun file(bookId: String) = File(files, "${key(bookId)}.fb2file")
    private fun backupFile(bookId: String) = File(files, "${key(bookId)}.old")
    private fun recoverInterruptedImport(bookId: String) {
        val current = file(bookId)
        val old = backupFile(bookId)
        if (!current.isFile && old.isFile) old.renameTo(current)
    }
    fun hasBook(bookId: String): Boolean {
        recoverInterruptedImport(bookId)
        return file(bookId).isFile
    }
    /** Disconnect the private FB2 file without removing the book, its reading history or XP. */
    fun removeFile(bookId: String): Boolean {
        recoverInterruptedImport(bookId)
        val current = file(bookId)
        if (current.isFile && !current.delete()) return false
        val obsolete = backupFile(bookId)
        if (obsolete.isFile) obsolete.delete()
        // The text bookmark is no longer relevant; the history/credit baseline
        // remains in Room so importing it again cannot earn the same XP twice.
        store.edit().remove("bookmark_${key(bookId)}").apply()
        return true
    }
    fun bookmark(bookId: String): Int = store.getInt("bookmark_${key(bookId)}", 0).coerceAtLeast(0)
    fun creditThrough(bookId: String): Int = store.getInt("credited_${key(bookId)}", 0).coerceAtLeast(0)
    fun saveBookmark(bookId: String, offset: Int) { store.edit().putInt("bookmark_${key(bookId)}", offset.coerceAtLeast(0)).apply() }
    fun saveCreditThrough(bookId: String, pageCount: Int) { store.edit().putInt("credited_${key(bookId)}", pageCount.coerceAtLeast(0)).apply() }
    fun appearanceStore() = store

    fun importFile(
        bookId: String, uri: Uri,
        existingFraction: Double = 0.0,
        startPosition: Fb2ImportPosition = Fb2ImportPosition.FROM_START
    ): Fb2Document {
        val resolver = appContext.contentResolver
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }.orEmpty()
        val zipped = displayName.endsWith(".zip", true)
        require(displayName.endsWith(".fb2", true) || zipped) { "Выбери файл .fb2 или .fb2.zip" }
        recoverInterruptedImport(bookId)
        val destination = file(bookId)
        val temporary = File(files, "${key(bookId)}.new")
        val previous = backupFile(bookId)
        try {
            resolver.openInputStream(uri)?.use { input ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var size = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        check(size <= 40L * 1024 * 1024) { "Размер FB2 превышает 40 МБ" }
                        output.write(buffer, 0, count)
                    }
                }
            } ?: error("Не удалось открыть выбранный файл")
            val document = temporary.inputStream().use { Fb2Parser.parse(it, zipped) }
            val plan = Fb2ResumePlanner.plan(Fb2Pagination.pages(document.text), existingFraction, startPosition)
            // Prepare the XP-safe boundary and preserve any previous file in case
            // replacing this edition or persisting its bookmark fails.
            if (previous.exists()) check(previous.delete()) { "Не удалось подготовить замену FB2" }
            val hadOriginal = destination.exists()
            val oldZipped = store.getBoolean("zipped_${key(bookId)}", false)
            val oldBookmark = bookmark(bookId)
            val oldCredit = creditThrough(bookId)
            if (hadOriginal) check(destination.renameTo(previous)) { "Не удалось сохранить старый FB2" }
            try {
                check(temporary.renameTo(destination)) { "Не удалось сохранить файл книги" }
                check(store.edit().putBoolean("zipped_${key(bookId)}", zipped)
                    .putInt("bookmark_${key(bookId)}", plan.bookmarkOffset)
                    .putInt("credited_${key(bookId)}", plan.nextUncreditedIndex).commit()) {
                    "Не удалось сохранить место чтения"
                }
                if (hadOriginal) previous.delete()
            } catch (e: Exception) {
                destination.delete()
                if (hadOriginal) previous.renameTo(destination)
                store.edit().putBoolean("zipped_${key(bookId)}", oldZipped)
                    .putInt("bookmark_${key(bookId)}", oldBookmark)
                    .putInt("credited_${key(bookId)}", oldCredit).commit()
                throw e
            }
            return document
        } finally { temporary.delete() }
    }

    fun loadBook(bookId: String): Fb2Document {
        require(hasBook(bookId)) { "Файл FB2 не найден на устройстве — прикрепи его заново" }
        return file(bookId).inputStream().use { Fb2Parser.parse(it, store.getBoolean("zipped_${key(bookId)}", false)) }
    }
}
