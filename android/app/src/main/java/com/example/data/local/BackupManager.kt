package com.example.data.local

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.data.model.BackupBookDto
import com.example.data.model.BackupPetDto
import com.example.data.model.BookStatus
import com.example.data.model.EquippedAccessories
import com.example.data.model.EquippedAccessoriesAdapter
import com.example.data.model.JsonExportPayload
import com.example.data.model.PetCatalog
import com.example.data.model.PetState
import com.example.data.model.ZipBackupPayload
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupManager(
    private val context: Context,
    private val coverStorage: CoverStorageManager
) {
    private val moshi: Moshi = Moshi.Builder()
        .add(EquippedAccessoriesAdapter())
        .build()

    private val zipPayloadAdapter = moshi.adapter(ZipBackupPayload::class.java).indent("  ")
    private val jsonExportAdapter = moshi.adapter(JsonExportPayload::class.java).indent("  ")
    private val petAdapter = moshi.adapter(BackupPetDto::class.java)
    private val cloudCovers = CloudCoverCache(context)

    data class ImportedBackup(
        val books: List<BookEntity>,
        val pet: PetState?
    )

    fun serializePet(pet: PetState): String =
        petAdapter.toJson(
            BackupPetDto(
                name = pet.name,
                xp = pet.xp,
                accessories = pet.accessories,
                equipped = EquippedAccessories(pet.equipped),
                pageLedger = pet.pageLedger,
                createdAt = pet.createdAt,
                speciesId = pet.speciesId,
                collection = pet.collection, archivedXp = pet.archivedXp, completionOwners = pet.completionOwners, xpOverflow = pet.xpOverflow
            )
        )

    fun deserializePet(raw: String?): PetState? {
        if (raw.isNullOrBlank()) return null
        val dto = runCatching { petAdapter.fromJson(raw) }.getOrNull() ?: return null
        return PetState(
            name = dto.name.ifBlank { "Луми" },
            xp = dto.xp.coerceIn(0, PetCatalog.MAX_XP),
            accessories = dto.accessories,
            equipped = dto.equipped.items,
            pageLedger = dto.pageLedger,
            createdAt = dto.createdAt,
                speciesId = dto.speciesId,
                collection = dto.collection, archivedXp = dto.archivedXp, completionOwners = dto.completionOwners, xpOverflow = dto.xpOverflow
        )
    }

    suspend fun exportZip(
        destinationUri: Uri,
        books: List<BookEntity>,
        pet: PetState
    ) = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(destinationUri) ?: error("Не удалось открыть файл для записи")
        out.use { writeZip(it, books, pet) }
    }

    /** Metadata and immutable cover references, never a library-wide ZIP for live sync. */
    suspend fun exportCloud(books: List<BookEntity>, pet: PetState): CloudDocument.Records = withContext(Dispatchers.IO) {
        val objects=mutableMapOf<String,String>()
        val backupBooks=books.map { book ->
            val file=coverStorage.resolveFile(book.coverPath)
            val name=if(book.coverPath.isNotBlank()) {
                checkNotNull(file) { "Не найден локальный файл обложки: ${book.title}" }
                cloudCovers.remember(file,book.coverMime).also { objects[book.id]=it }
            } else null
            book.toBackupDto(name?.let { "covers/${book.id.replace(Regex("[^a-zA-Z0-9_-]"),"_")}.${it.substringAfterLast('.')}" })
        }
        val payload=ZipBackupPayload(format="booknest-backup",version=5,createdAt=System.currentTimeMillis(),books=backupBooks,
            pet=BackupPetDto(name=pet.name,xp=pet.xp,accessories=pet.accessories,equipped=EquippedAccessories(pet.equipped),pageLedger=pet.pageLedger,
                createdAt=pet.createdAt,speciesId=pet.speciesId,collection=pet.collection,archivedXp=pet.archivedXp,completionOwners=pet.completionOwners,xpOverflow=pet.xpOverflow))
        val json=org.json.JSONObject(zipPayloadAdapter.toJson(payload)); val arr=json.getJSONArray("books")
        for(i in 0 until arr.length()) { val b=arr.getJSONObject(i); objects[b.getString("id")]?.let { b.put("coverObject",it) } }
        CloudDocument.Records(json.toString())
    }

    suspend fun importCloud(document: CloudDocument): ImportedBackup = withContext(Dispatchers.IO) {
        when(document) {
            is CloudDocument.LegacyZip -> importBytes(document.bytes)
            is CloudDocument.Records -> {
                val json=org.json.JSONObject(document.json); val arr=json.getJSONArray("books")
                val refs=mutableMapOf<String,String>()
                CloudCoverCache.references(document.json).forEach { check(cloudCovers.has(it)) { "Обложка ещё не загружена" } }
                for(i in 0 until arr.length()) { val b=arr.getJSONObject(i); if(!b.isNull("coverObject")) refs[b.getString("coverFile")]=b.getString("coverObject") }
                val payload=zipPayloadAdapter.fromJson(document.json) ?: error("Некорректная облачная библиотека")
                importPayload(payload) { name -> refs[name]?.let { obj -> coverStorage.copyCloudFile(cloudCovers.file(obj),obj.substringAfterLast('.')) } }
            }
        }
    }

    private suspend fun writeZip(outStream: OutputStream, books: List<BookEntity>, pet: PetState) {
        val backupBooks = mutableListOf<BackupBookDto>()
        val coverEntries = mutableListOf<Pair<String, java.io.File>>()

        for (book in books) {
            var coverFileRef: String? = null
            if (book.coverPath.isNotBlank()) {
                val file = coverStorage.resolveFile(book.coverPath)
                if (file != null && file.length() > 0L) {
                    val ext = (book.coverMime.substringAfter('/', "jpeg"))
                        .replace("jpeg", "jpg")
                        .filter { it.isLetterOrDigit() }
                        .ifEmpty { "jpg" }
                    val safeId = book.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    val zipPath = "covers/$safeId.$ext"
                    coverFileRef = zipPath
                    coverEntries.add(zipPath to file)
                }
            }
            backupBooks.add(book.toBackupDto(coverFile = coverFileRef))
        }

        val payload = ZipBackupPayload(
            format = "booknest-backup",
            version = 5,
            createdAt = System.currentTimeMillis(),
            books = backupBooks,
            pet = BackupPetDto(
                name = pet.name,
                xp = pet.xp,
                accessories = pet.accessories,
                equipped = EquippedAccessories(pet.equipped),
                pageLedger = pet.pageLedger,
                createdAt = pet.createdAt,
                speciesId = pet.speciesId,
                collection = pet.collection, archivedXp = pet.archivedXp, completionOwners = pet.completionOwners, xpOverflow = pet.xpOverflow
            )
        )

        val jsonBytes = zipPayloadAdapter.toJson(payload).toByteArray(Charsets.UTF_8)

        outStream.use { rawOut ->
            ZipOutputStream(rawOut).use { zip ->
                for ((path, file) in coverEntries) {
                    zip.putNextEntry(ZipEntry(path))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                zip.putNextEntry(ZipEntry("library.json"))
                zip.write(jsonBytes)
                zip.closeEntry()
            }
        }
    }

    suspend fun importZip(sourceUri: Uri): ImportedBackup = withContext(Dispatchers.IO) {
        val inStream = context.contentResolver.openInputStream(sourceUri)
            ?: error("Не удалось открыть выбранный ZIP-файл")
        readZip(inStream)
    }

    suspend fun importBytes(bytes: ByteArray): ImportedBackup = withContext(Dispatchers.IO) {
        readZip(ByteArrayInputStream(bytes))
    }

    private suspend fun readZip(inStream: InputStream): ImportedBackup {
        val entries = mutableMapOf<String, ByteArray>()
        var allBytes = 0L
        var entryCount = 0
        inStream.use { rawIn ->
            ZipInputStream(rawIn).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    check(++entryCount <= 10000) { "Слишком много файлов в архиве" }
                    if (!entry.isDirectory && !entry.name.contains("..")) {
                        val buffer = ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val read = zip.read(chunk)
                            if (read <= 0) break
                            total += read
                            allBytes += read
                            check(allBytes <= 128L * 1024 * 1024) { "Распакованный архив превышает 128 МБ" }
                            if (total > 25 * 1024 * 1024) {
                                error("Слишком большой файл в архиве: ${entry.name}")
                            }
                            buffer.write(chunk, 0, read)
                        }
                        entries[entry.name] = buffer.toByteArray()
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }

        val libraryJsonBytes = entries["library.json"]
            ?: error("В архиве нет library.json")
        val payload = zipPayloadAdapter.fromJson(libraryJsonBytes.toString(Charsets.UTF_8))
            ?: error("Некорректный архив Booksty")

        return importPayload(payload) { name -> entries[name]?.takeIf { it.isNotEmpty() }?.let { coverStorage.writeBytes(it,extHint=name.substringAfterLast('.',"jpg")) } }
    }

    private suspend fun importPayload(payload: ZipBackupPayload, lookup: suspend (String) -> CoverStorageManager.SavedCover?): ImportedBackup {
        check(payload.format == "booknest-backup" && payload.version in 1..5) { "Неподдерживаемый формат резервной копии" }
        check(payload.books.map { it.id }.distinct().size == payload.books.size) { "В архиве повторяются идентификаторы книг" }
        val importedBooks = mutableListOf<BookEntity>()
        for (dto in payload.books) {
            var localCoverPath = ""
            var localCoverMime = "image/jpeg"

            val savedFile = dto.coverFile?.let { lookup(it) }
            if (savedFile != null) {
                val saved = savedFile
                localCoverPath = saved.relativePath
                localCoverMime = saved.mimeType
            } else if (!dto.cover.isNullOrBlank() && dto.cover.startsWith("data:")) {
                val commaIdx = dto.cover.indexOf(',')
                if (commaIdx > 0) {
                    val meta = dto.cover.substring(5, commaIdx)
                    val mime = meta.substringBefore(';').ifBlank { "image/jpeg" }
                    val rawBase64 = dto.cover.substring(commaIdx + 1)
                    val decoded = runCatching { Base64.decode(rawBase64, Base64.DEFAULT) }.getOrNull()
                    if (decoded != null && decoded.isNotEmpty()) {
                        val ext = mime.substringAfter('/', "jpg")
                        val saved = coverStorage.writeBytes(decoded, extHint = ext)
                        localCoverPath = saved.relativePath
                        localCoverMime = saved.mimeType
                    }
                }
            }

            importedBooks.add(
                BookEntity(
                    id = dto.id,
                    title = dto.title,
                    author = dto.author,
                    pages = dto.pages.coerceAtLeast(0),
                    paperPages = dto.paperPages.coerceAtLeast(0),
                    readerPages = dto.readerPages, phonePages = dto.phonePages, readingHistory = dto.readingHistory, baseFraction = dto.baseFraction,
                    progress = dto.progress.coerceAtLeast(0),
                    status = BookStatus.fromKey(dto.status).key,
                    genre = dto.genre,
                    rating = dto.rating?.coerceIn(1.0, 5.0),
                    notes = dto.notes,
                    coverPath = localCoverPath,
                    coverMime = localCoverMime,
                    favorite = dto.favorite,
                    createdAt = dto.createdAt,
                    updatedAt = dto.updatedAt,
                    deleted = dto.deleted,
                    completionRewarded = dto.completionRewarded,
                    shelf = dto.shelf, series = dto.series, isbn = dto.isbn, quotes = dto.quotes, review = dto.review
                )
            )
        }

        val importedPet = payload.pet?.let { dto ->
            PetState(
                name = dto.name.ifBlank { "Луми" },
                xp = dto.xp.coerceIn(0, PetCatalog.MAX_XP),
                accessories = dto.accessories,
                equipped = dto.equipped.items,
                pageLedger = dto.pageLedger,
                createdAt = dto.createdAt,
                speciesId = dto.speciesId,
                collection = dto.collection, archivedXp = dto.archivedXp, completionOwners = dto.completionOwners, xpOverflow = dto.xpOverflow
            )
        }

        return ImportedBackup(books = importedBooks, pet = importedPet)
    }

    suspend fun exportJson(destinationUri: Uri, books: List<BookEntity>) = withContext(Dispatchers.IO) {
        val payload = JsonExportPayload(
            format = "booknest-json",
            version = 3,
            books = books.map { it.toBackupDto(coverFile = null) }
        )
        val json = jsonExportAdapter.toJson(payload)
        val outStream = context.contentResolver.openOutputStream(destinationUri)
            ?: error("Не удалось открыть файл для записи")
        outStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
    }

    private fun BookEntity.toBackupDto(coverFile: String?) = BackupBookDto(
        id = id,
        title = title,
        author = author,
        pages = pages,
        paperPages = paperPages,
        readerPages = readerPages, phonePages = phonePages, readingHistory = readingHistory, baseFraction = baseFraction,
        progress = progress,
        status = status,
        genre = genre,
        rating = rating,
        notes = notes,
        favorite = favorite,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deleted = deleted,
        completionRewarded = completionRewarded,
        coverFile = coverFile,
        cover = null,
        shelf = shelf, series = series, isbn = isbn, quotes = quotes, review = review
    )
}
