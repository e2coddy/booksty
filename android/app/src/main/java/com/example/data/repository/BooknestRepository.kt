package com.example.data.repository

import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.BooknestDatabase
import com.example.data.local.ReadingHistory
import com.example.data.local.ReadingEntry
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.example.data.local.AppStateDao
import com.example.data.local.AppStateEntity
import com.example.data.local.BackupManager
import com.example.data.local.CloudDocument
import com.example.data.local.BookDao
import com.example.data.local.BookEntity
import com.example.data.local.CoverStorageManager
import com.example.data.local.ThemePreferences
import com.example.data.model.BookStatus
import com.example.data.model.BookDetails
import com.example.data.model.PetCatalog
import com.example.data.model.PetState
import com.example.data.model.PetXpLedger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

class BooknestRepository(
    private val bookDao: BookDao,
    private val appStateDao: AppStateDao,
    private val coverStorage: CoverStorageManager,
    private val backupManager: BackupManager,
    private val themePreferences: ThemePreferences,
    private val onPetChanged: () -> Unit = {},
    private val database: BooknestDatabase? = null,
    private val isChildMode: () -> Boolean = { false }
) {
    private val readingMutex = Mutex()
    private fun nextVersion(old: BookEntity?) = maxOf(System.currentTimeMillis(),(old?.updatedAt ?: 0L)+1L)
    companion object {
        private const val KEY_PET = "pet"
    }

    val visibleBooks: Flow<List<BookEntity>> = bookDao.observeVisibleBooks()

    val isDarkTheme: Flow<Boolean> = themePreferences.isDarkTheme

    val petState: Flow<PetState> = appStateDao.observeValue(KEY_PET).map { raw ->
        backupManager.deserializePet(raw) ?: PetState(
            name = PetCatalog.defaultNames.first(),
            xp = 0
        )
    }

    suspend fun ensurePetInitialized() = readingMutex.withLock { initializePetIfMissing() }

    private suspend fun initializePetIfMissing() {
        val existing = appStateDao.getValue(KEY_PET)
        if (existing == null) {
            val existingBooks = bookDao.getAllBooksIncludingDeleted()
            val initialLedger = existingBooks.associate { it.id to it.normalizedProgress }
            val initialPet = PetState(
                name = PetCatalog.defaultNames.random(),
                xp = 0,
                accessories = emptyList(),
                equipped = emptyList(),
                pageLedger = initialLedger,
                createdAt = System.currentTimeMillis()
            )
            savePet(initialPet)
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        themePreferences.setDarkTheme(enabled)
    }

    fun resolveCoverFile(relativePath: String?): File? = coverStorage.resolveFile(relativePath)

    suspend fun copyCoverFromUri(uri: Uri): CoverStorageManager.SavedCover? =
        coverStorage.copyFromUri(uri)

    /** Imported friend media becomes an independent local cover, eligible for V3 cloud sync. */
    suspend fun copyFriendCover(source: File, extension: String): CoverStorageManager.SavedCover =
        coverStorage.copyCloudFile(source, extension)

    suspend fun deleteCoverFile(relativePath: String?) {
        coverStorage.deleteCover(relativePath)
    }

    suspend fun saveBook(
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
        details: BookDetails = BookDetails()
    ) = readingMutex.withLock {
        val bookId = id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val old = bookDao.getBookById(bookId)
        val cleanPages = max(0, pages)
        val actualFraction = old?.let { if (it.baseFraction >= 0) (it.baseFraction + ReadingHistory.parse(it.readingHistory).sumOf { e -> e.fraction }).coerceIn(0.0,1.0) else it.fraction } ?: 0.0
        val cleanProgress = if (status == BookStatus.READ && cleanPages > 0) cleanPages else if (cleanPages > 0) (actualFraction * cleanPages).toInt().coerceIn(0, cleanPages) else max(0, progress)
        val now = nextVersion(old)

        val wasRead = old?.status == BookStatus.READ.key
        var completionRewarded = old?.completionRewarded == true || wasRead
        var bonusXp = 0

        if (status == BookStatus.READ && !completionRewarded) {
            if (!wasRead) {
                bonusXp = 25
            }
            completionRewarded = true
        }

        if (status != BookStatus.READ && completionRewarded) { bonusXp = -25; completionRewarded = false }
        val entity = BookEntity(
            id = bookId,
            title = title.trim(),
            author = author.trim(),
            pages = cleanPages,
            paperPages = 0,
            readerPages = readerPages,
            phonePages = phonePages,
            readingHistory = old?.readingHistory.orEmpty(),
            baseFraction = if ((old?.baseFraction ?: -1.0) >= 0.0) old!!.baseFraction else old?.fraction ?: 0.0,
            progress = cleanProgress,
            status = status.key,
            genre = genre.trim(),
            rating = rating?.coerceIn(1.0, 5.0),
            notes = notes.trim(),
            coverPath = coverPath,
            coverMime = coverMime.ifBlank { "image/jpeg" },
            favorite = old?.favorite ?: false,
            createdAt = old?.createdAt ?: now,
            updatedAt = now,
            deleted = false,
            completionRewarded = completionRewarded,
            shelf = details.shelf.trim(), series = details.series.trim(), isbn = details.isbn.trim(), quotes = details.quotes.trim(), review = details.review.trim()
        )

        bookDao.upsertBook(entity)

        if (old != null && old.coverPath.isNotBlank() && old.coverPath != entity.coverPath) {
            coverStorage.deleteCover(old.coverPath)
        }

        val pet = getOrCreatePet()
        val credited = pet.pageLedger[bookId] ?: 0
        val updatedLedger = pet.pageLedger.toMutableMap().apply {
            this[bookId] = credited
        }
        savePet(
            PetXpLedger.completion(pet, bookId, bonusXp).copy(pageLedger = updatedLedger)
        )
        onPetChanged() // Updates the current-book widgets after title/cover/status changes.
    }

    /** Enable the phone-reading edition without disturbing the book's history or metadata.
     * For an existing phone edition, keep its original page scale so XP never gets remapped.
     */
    suspend fun isReaderPositionAlreadyRead(bookId: String, device: String, position: Int): Boolean = readingMutex.withLock {
        val book = bookDao.getBookById(bookId) ?: return@withLock false
        !book.deleted && device in book.devices && book.positionFor(device) >= position
    }

    /** Return the existing book's reading fraction for the new FB2 text bookmark.
     * This intentionally does NOT add a dated reading entry or touch the XP ledger.
     */
    suspend fun fb2ExistingProgress(bookId: String): Double = readingMutex.withLock {
        val book = bookDao.getBookById(bookId) ?: error("Книга не найдена")
        require(!book.deleted) { "Нельзя прикрепить файл к удалённой книге" }
        book.fraction
    }

    suspend fun attachFb2Edition(bookId: String, estimatedPhonePages: Int) = readingMutex.withLock {
        val old = bookDao.getBookById(bookId) ?: error("Книга не найдена")
        require(!old.deleted) { "Нельзя прикрепить файл к удалённой книге" }
        val pages = estimatedPhonePages.coerceAtLeast(1)
        val effectivePhonePages = when {
            old.phonePages > 0 -> old.phonePages
            old.readerPages == 0 && old.pages > 0 -> old.pages // preserve the legacy scale
            else -> pages
        }
        bookDao.upsertBook(old.copy(
            pages = old.pages.takeIf { it > 0 } ?: pages,
            phonePages = effectivePhonePages,
            readerPages = old.readerPages.takeIf { it > 0 } ?: pages,
            status = if (old.bookStatus in listOf(BookStatus.WANT, BookStatus.PAUSED, BookStatus.DROPPED))
                BookStatus.READING.key else old.status,
            updatedAt = nextVersion(old)
        ))
        onPetChanged()
    }

    suspend fun deleteBook(bookId: String) = readingMutex.withLock {
        val existing = bookDao.getBookById(bookId) ?: return@withLock
        val oldCover = existing.coverPath
        bookDao.upsertBook(
            existing.copy(
                deleted = true,
                coverPath = "",
                updatedAt = nextVersion(existing)
            )
        )
        if (oldCover.isNotBlank()) {
            coverStorage.deleteCover(oldCover)
        }
        onPetChanged()
    }

    suspend fun toggleFavorite(bookId: String) = readingMutex.withLock {
        val existing = bookDao.getBookById(bookId) ?: return@withLock
        bookDao.upsertBook(
            existing.copy(
                favorite = !existing.favorite,
                updatedAt = nextVersion(existing)
            )
        )
    }

    data class PageChange(val changed: Boolean, val completed: Boolean = false)
    suspend fun addPagesToBook(bookId: String, delta: Int, device: String, day: String): Boolean =
        recordPages(bookId, delta, device, day).completed

    suspend fun recordPages(bookId: String, delta: Int, device: String, day: String, seconds: Long = 0L, sessionId: String = ""): PageChange = readingMutex.withLock {
        val result = if(database!=null) database.withTransaction { applyPages(bookId,delta,device,day,seconds,sessionId) } else applyPages(bookId,delta,device,day,seconds,sessionId)
        onPetChanged()
        result
    }
    // Recompute the delta from the persisted position while holding the same mutex
    // as the daily history and XP update. Retrying an absolute position cannot double-credit XP.
    suspend fun setReadingPosition(bookId: String, position: Int, device: String, day: String, seconds: Long = 0L, sessionId: String = ""): PageChange = readingMutex.withLock {
        suspend fun apply(): PageChange {
            val book = bookDao.getBookById(bookId) ?: return PageChange(false)
            if (book.deleted) return PageChange(false)
            if (sessionId.isNotBlank() && ReadingHistory.parse(book.readingHistory).any { it.sessionId == sessionId }) return PageChange(true)
            if (!book.canSetPosition(device, day, position)) return PageChange(false)
            val delta = position-book.positionFor(device)
            if (seconds > 0 && delta <= 0) return PageChange(false)
            return applyPages(bookId,delta,device,day,seconds,sessionId)
        }
        val result = if (database != null) database.withTransaction { apply() } else apply()
        if (result.changed) onPetChanged()
        result
    }
    private suspend fun applyPages(bookId: String, delta: Int, device: String, day: String, seconds: Long, sessionId: String): PageChange {
        val book = bookDao.getBookById(bookId) ?: return PageChange(false)
        val entries = ReadingHistory.parse(book.readingHistory).toMutableList()
        val original = entries.toList()
        if (sessionId.isNotBlank() && entries.any { it.sessionId == sessionId }) return PageChange(true)
        if (book.deleted || delta == 0) return PageChange(false)
        val pet = getOrCreatePet()
        val before = PetXpLedger.totals(pet, entries)
        val baseline = if (book.baseFraction >= 0) book.baseFraction else book.fraction
        if (delta > 0) {
            if (device !in book.devices) return PageChange(false)
            val total = book.totalFor(device)
            if (total <= 0 || book.fraction >= 1.0) return PageChange(false)
            val fraction = min(delta.toDouble()/total, 1.0-book.fraction)
            val actual = min(delta, kotlin.math.ceil(fraction*total-1e-8).toInt())
            if (actual <= 0) return PageChange(false)
            entries.add(ReadingEntry(day, device, actual, fraction, fraction*total*book.rateFor(device)*(if (isChildMode()) 2.0 else 1.0), pet.speciesId, seconds.coerceIn(0L, 7L*24*3600), sessionId))
        } else if (delta < 0) {
            var remaining = -delta
            for (i in entries.indices.reversed()) {
                val entry = entries[i]
                if (entry.device != device || entry.day != day || remaining <= 0) continue
                val removed = min(remaining, entry.pages)
                remaining -= removed
                if (removed == entry.pages) entries.removeAt(i) else {
                    val ratio = (entry.pages-removed).toDouble()/entry.pages
                    entries[i] = entry.copy(pages=entry.pages-removed, fraction=entry.fraction*ratio, xp=entry.xp*ratio, seconds=(entry.seconds*ratio).toLong())
                }
            }
        }
        if (entries == original) return PageChange(false)
        val fraction = (baseline + entries.sumOf { it.fraction }).coerceIn(0.0,1.0)
        val completed = fraction >= 1.0-1e-9
        val bonus = (if (completed) 25 else 0) - (if (book.completionRewarded) 25 else 0)
        val after = PetXpLedger.totals(pet, entries)
        var adjusted = pet
        for (owner in before.keys + after.keys) adjusted = PetXpLedger.adjust(adjusted, owner, (after[owner] ?: 0) - (before[owner] ?: 0))
        bookDao.upsertBook(book.copy(baseFraction=baseline, readingHistory=ReadingHistory.encode(entries), progress=if(completed) book.pages else kotlin.math.floor(fraction*book.pages+1e-8).toInt().coerceIn(0,book.pages), status=if(completed) BookStatus.READ.key else BookStatus.READING.key, completionRewarded=completed, updatedAt=nextVersion(book)))
        savePet(PetXpLedger.completion(adjusted,bookId,bonus))
        return PageChange(true, completed && !book.completionRewarded)
    }

    suspend fun chooseEgg(id: String) = readingMutex.withLock {
        if(database!=null) database.withTransaction { applyEgg(id) } else applyEgg(id)
        onPetChanged()
    }
    private suspend fun applyEgg(id:String) {
        val pet = getOrCreatePet()
        val next = PetCatalog.hatchNext(pet, id) ?: return
        // First switch: all untagged history and existing bonuses belong to this pet.
        if (pet.collection.isEmpty()) {
            val books = bookDao.getAllBooksIncludingDeleted()
            val tagged = books.map { b -> b.copy(readingHistory = ReadingHistory.encode(ReadingHistory.parse(b.readingHistory).map { e -> if(e.petId.isBlank()) e.copy(petId=pet.speciesId) else e })) }
            bookDao.upsertBooks(tagged)
            savePet(next.copy(completionOwners = books.filter { it.completionRewarded }.associate { it.id to pet.speciesId } + next.completionOwners))
        } else savePet(next)
    }

    suspend fun renamePet(newName: String) = readingMutex.withLock {
        val clean = newName.trim().take(24)
        if (clean.isEmpty()) return@withLock
        val pet = getOrCreatePet()
        savePet(pet.copy(name = clean))
    }

    suspend fun grantAccessories(ids: Set<String>) = readingMutex.withLock {
        val pet = getOrCreatePet()
        val owned = (pet.accessories + ids.filter { it in PetCatalog.giftIds }).distinct()
        if (owned != pet.accessories) savePet(pet.copy(accessories = owned))
        Unit
    }

    suspend fun toggleAccessory(accessoryId: String): Boolean? = readingMutex.withLock {
        val accessory = PetCatalog.accessories.firstOrNull { it.id == accessoryId } ?: return@withLock null
        val pet = getOrCreatePet()
        if (pet.xp < accessory.minXp || (accessoryId in PetCatalog.giftIds && accessoryId !in pet.accessories)) return@withLock null

        val updatedOwned = if (pet.accessories.contains(accessoryId)) {
            pet.accessories
        } else {
            pet.accessories + accessoryId
        }

        val nowEquipped = !pet.equipped.contains(accessoryId)
        val updatedEquipped = if (nowEquipped) {
            pet.equipped + accessoryId
        } else {
            pet.equipped.filter { it != accessoryId }
        }

        savePet(
            pet.copy(
                accessories = updatedOwned,
                equipped = updatedEquipped
            )
        )
        nowEquipped
    }

    suspend fun exportZip(destinationUri: Uri) = readingMutex.withLock {
        val snapshot = if (database != null) database.withTransaction { bookDao.getAllBooksIncludingDeleted() to getOrCreatePet() }
            else bookDao.getAllBooksIncludingDeleted() to getOrCreatePet()
        backupManager.exportZip(destinationUri, snapshot.first, snapshot.second)
    }
    suspend fun saveOnlineCover(bytes: ByteArray): CoverStorageManager.SavedCover = coverStorage.writeBytes(bytes,"jpg")

    data class ImportResult(val added: Int, val skipped: Int, val restoredPet: Boolean)

    suspend fun importZip(sourceUri: Uri): ImportResult = readingMutex.withLock {
        applyImported(backupManager.importZip(sourceUri), requireEmpty = false)
    }

    // Bind this local library to its first live-sync account, not to whichever account logs in next.
    suspend fun liveWriter(account: String): String = readingMutex.withLock {
        require(account.isNotBlank())
        val owner = appStateDao.getValue("live_owner")
        check(owner == null || owner == account) { "Локальная библиотека привязана к другому аккаунту" }
        if (owner == null) appStateDao.putValue(AppStateEntity("live_owner", account))
        appStateDao.getValue("live_writer") ?: UUID.randomUUID().toString().also {
            appStateDao.putValue(AppStateEntity("live_writer", it))
        }
    }

    data class LiveSnapshot(val digest: String, val document: CloudDocument.Records?, val books: List<BookEntity>, val pet: PetState)
    data class CloudBaseline(val revision: Long, val localDigest: String, val remoteDigest: String)

    private suspend fun liveFingerprint(books: List<BookEntity>, pet: PetState): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        // Keep local fingerprints compatible with 1.8: a cloud import establishes a fresh local baseline.
        for (book in books.sortedBy { it.id }) {
            md.update(book.toString().toByteArray(Charsets.UTF_8)); md.update(0.toByte())
            coverStorage.resolveFile(book.coverPath)?.let { f -> md.update((f.length().toString()+":"+f.lastModified()).toByteArray(Charsets.UTF_8)) }
        }
        md.update(pet.toString().toByteArray(Charsets.UTF_8))
        return md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    private suspend fun captureLocal(): Pair<List<BookEntity>, PetState> =
        if (database != null) database.withTransaction { bookDao.getAllBooksIncludingDeleted().sortedBy { it.id } to getOrCreatePet() }
        else bookDao.getAllBooksIncludingDeleted().sortedBy { it.id } to getOrCreatePet()

    suspend fun liveSnapshot(remoteDigest: String, baselineDigest: String? = null): LiveSnapshot = readingMutex.withLock {
        val (books,pet) = captureLocal()
        val digest = liveFingerprint(books,pet)
        LiveSnapshot(digest, if (digest == remoteDigest || digest == baselineDigest) null else backupManager.exportCloud(books,pet),books,pet)
    }
    suspend fun cloudBaseline(): CloudBaseline? = readingMutex.withLock {
        val parts=appStateDao.getValue("cloud_v2_baseline")?.split('|') ?: return@withLock null
        if(parts.size!=3) return@withLock null
        val revision=parts[0].toLongOrNull() ?: return@withLock null
        CloudBaseline(revision,parts[1],parts[2])
    }
    private suspend fun storeBaseline(revision: Long, localDigest: String, remoteDigest: String) {
        appStateDao.putValue(AppStateEntity("cloud_v2_baseline", "$revision|$localDigest|$remoteDigest"))
    }
    suspend fun acknowledgeCloud(revision: Long, snapshot: LiveSnapshot, remoteDigest: String) = readingMutex.withLock {
        // The ancestor must be the exact acknowledged snapshot, not an edit made during the request.
        if(!coverStorage.hasCloudBase(revision,remoteDigest)) {
            val document=snapshot.document ?: run {
                val (books,pet)=captureLocal()
                check(liveFingerprint(books,pet)==snapshot.digest) { "Данные изменились во время синхронизации, повторяем" }
                backupManager.exportCloud(books,pet)
            }
            coverStorage.writeCloudBase(revision,remoteDigest,document)
        }
        storeBaseline(revision,snapshot.digest,remoteDigest)
        coverStorage.pruneCloudBases(revision,remoteDigest)
    }
    suspend fun savedCloudBase(baseline: CloudBaseline): CloudDocument? = readingMutex.withLock {
        coverStorage.readCloudBase(baseline.revision,baseline.remoteDigest)
    }
    private suspend fun installSnapshot(books: List<BookEntity>, pet: PetState, document: CloudDocument, revision: Long, remoteDigest: String) {
        coverStorage.writeCloudBase(revision,remoteDigest,document)
        checkNotNull(database) { "Для облачного восстановления нужна транзакция Room" }.withTransaction {
            bookDao.clearAll()
            bookDao.upsertBooks(books)
            savePet(pet)
            val digest=liveFingerprint(bookDao.getAllBooksIncludingDeleted(),getOrCreatePet())
            storeBaseline(revision,digest,remoteDigest)
        }
        coverStorage.pruneCloudBases(revision,remoteDigest)
    }
    private suspend fun cleanUnusedCovers(candidates: List<BookEntity>, retained: List<BookEntity>) {
        val paths=retained.map { it.coverPath }.toSet()
        for(path in candidates.map { it.coverPath }.distinct()) if(path.isNotBlank() && path !in paths)
            runCatching { coverStorage.deleteCover(path) }
    }
    suspend fun applyCloudSnapshot(document: CloudDocument, revision: Long, remoteDigest: String, expectedLocalDigest: String, onlyIfPristine: Boolean) = readingMutex.withLock {
        val (oldBooks,oldPet)=captureLocal()
        check(liveFingerprint(oldBooks,oldPet)==expectedLocalDigest) { "Данные изменились во время загрузки. Повторяем синхронизацию" }
        check(!onlyIfPristine || isPristine()) { "На телефоне есть собственные данные. Объединение остановлено" }
        val imported=backupManager.importCloud(document)
        val incomingPet=checkNotNull(imported.pet) { "В облачной библиотеке нет питомца" }
        try {
            installSnapshot(imported.books,incomingPet,document,revision,remoteDigest)
            cleanUnusedCovers(oldBooks,imported.books)
            onPetChanged()
        } finally { cleanUnusedCovers(imported.books,bookDao.getAllBooksIncludingDeleted()) }
    }
    /** Merge independent records while holding the same lock as reading/XP edits.
     * Server compare-and-swap is performed by commit; both source versions are backed up first.
     */
    suspend fun mergeCloudSnapshot(remoteDocument: CloudDocument, ancestorDocument: CloudDocument?, expectedLocalDigest: String,
        hasPriorBaseline: Boolean, preferCloud: Boolean? = null, commit: suspend (LiveSnapshot, CloudDocument.Records) -> Long): Long = readingMutex.withLock {
        val (localBooks,localPet)=captureLocal()
        check(liveFingerprint(localBooks,localPet)==expectedLocalDigest) { "Данные изменились во время загрузки. Повторяем синхронизацию" }
        val temp=mutableListOf<BookEntity>()
        try {
            val remote=backupManager.importCloud(remoteDocument).also { temp.addAll(it.books) }
            val base=ancestorDocument?.let { backupManager.importCloud(it).also { b->temp.addAll(b.books) } }
            if(!hasPriorBaseline && localBooks.none { local->remote.books.any { it.id==local.id } }) throw com.example.data.model.CloudRecordMerge.Conflict("нет подтверждённой общей библиотеки. Обе версии сохранены.")
            val local=com.example.data.model.CloudRecordMerge.Snapshot(localBooks,localPet)
            val cloud=com.example.data.model.CloudRecordMerge.Snapshot(remote.books,checkNotNull(remote.pet))
            val ancestor=base?.let { com.example.data.model.CloudRecordMerge.Snapshot(it.books,checkNotNull(it.pet)) }
            // Hash image bytes, not randomized import paths or modification dates.
            val coverHashes=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                (localBooks+temp).map { it.coverPath }.distinct().associateWith { path ->
                    coverStorage.resolveFile(path)?.let { f ->
                        val md=java.security.MessageDigest.getInstance("SHA-256")
                        f.inputStream().use { input -> val buf=ByteArray(8192); while(true) { val n=input.read(buf); if(n<0) break; md.update(buf,0,n) } }
                        md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                    } ?: ""
                }
            }
            val merged=com.example.data.model.CloudRecordMerge.merge(ancestor,local,cloud,{ coverHashes[it.coverPath].orEmpty() },preferCloud)
            val document=backupManager.exportCloud(merged.books,merged.pet)
            val digest=liveFingerprint(merged.books,merged.pet)
            val original=backupManager.exportCloud(localBooks,localPet)
            val revision=commit(LiveSnapshot(digest,document,merged.books,merged.pet),original)
            installSnapshot(merged.books,merged.pet,document,revision,digest)
            cleanUnusedCovers(localBooks,merged.books)
            onPetChanged()
            revision
        } finally {
            // Only remove temporary imports no longer referenced by the committed local database.
            // If cancellation interrupts cleanup the files remain, rather than deleting a live cover.
            cleanUnusedCovers(temp,bookDao.getAllBooksIncludingDeleted())
        }
    }
    suspend fun cloudIsPristine(): Boolean = readingMutex.withLock { isPristine() }

    // Durable receipt and XP update share the Room transaction: a lost network response cannot replay XP.
    suspend fun applyWebPosition(id: String, bookId: String, version: Long, device: String,
        expected: Int, target: Int, day: String, species: String): String = readingMutex.withLock {
        require(runCatching { UUID.fromString(id) }.isSuccess)
        val receipt = "live_receipt_$id"
        suspend fun apply(): String {
            appStateDao.getValue(receipt)?.let { return it }
            val book = bookDao.getBookById(bookId)
            val validDay = runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).apply { isLenient = false }.parse(day) != null }.getOrDefault(false) && day.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
            val valid = book != null && !book.deleted && book.updatedAt == version && validDay &&
                book.positionFor(device) == expected && target > expected &&
                book.canSetPosition(device, day, target) && getOrCreatePet().speciesId == species
            val outcome = if (valid && applyPages(bookId, target-expected, device, day, 0L, "").changed) "applied" else "conflict"
            appStateDao.putValue(AppStateEntity(receipt, outcome))
            return outcome
        }
        val result = if (database != null) database.withTransaction { apply() } else apply()
        if (result == "applied") onPetChanged()
        result
    }

    data class WebBookEdit(val action: String, val title: String = "", val author: String = "", val pages: Int = 0,
        val readerPages: Int = 0, val phonePages: Int = 0, val status: String = "want", val genre: String = "",
        val notes: String = "", val rating: Double? = null, val favorite: Boolean = false, val details: BookDetails = BookDetails(), val cover: ByteArray? = null)

    suspend fun applyWebBook(id: String, bookId: String, version: Long, edit: WebBookEdit): String = readingMutex.withLock {
        require(runCatching { UUID.fromString(id) }.isSuccess)
        val receipt = "live_receipt_$id"
        suspend fun apply(): String {
            appStateDao.getValue(receipt)?.let { return it }
            val old = bookDao.getBookById(bookId)
            val matching = runCatching { UUID.fromString(bookId) }.isSuccess &&
                (if (version == 0L) old == null && edit.action == "save" else old != null && !old.deleted && old.updatedAt == version)
            val validSave = edit.title.isNotBlank() && edit.title.length <= 300 && edit.author.length <= 300 &&
                edit.pages in 0..10000000 && edit.readerPages in 0..10000000 && edit.phonePages in 0..10000000 &&
                BookStatus.entries.any { it.key == edit.status } && (edit.rating == null || edit.rating in 1.0..5.0) &&
                (if (edit.readerPages > 0 || edit.phonePages > 0) edit.pages == listOf(edit.readerPages, edit.phonePages).filter { it > 0 }.minOrNull() else true)
            val outcome = if (!matching) "conflict" else when (edit.action) {
                "favorite" -> { bookDao.upsertBook(old!!.copy(favorite=edit.favorite, updatedAt=nextVersion(old))); "applied" }
                "delete" -> { bookDao.upsertBook(old!!.copy(deleted=true, updatedAt=nextVersion(old))); "applied" }
                "save" -> if (!validSave) "conflict" else {
                    val previous = old ?: BookEntity(id=bookId,title=edit.title)
                    val actual = if (previous.baseFraction >= 0) (previous.baseFraction + ReadingHistory.parse(previous.readingHistory).sumOf { it.fraction }).coerceIn(0.0,1.0) else previous.fraction
                    val complete = edit.status == BookStatus.READ.key
                    val wasComplete = previous.completionRewarded || previous.status == BookStatus.READ.key
                    val bonus = if (complete && !wasComplete) 25 else if (!complete && wasComplete) -25 else 0
                    val downloadedCover=edit.cover?.takeIf { it.size in 4..1048576 && it[0]==0xff.toByte() && it[1]==0xd8.toByte() }?.let { coverStorage.writeBytes(it,"jpg") }
                    val updated = previous.copy(coverPath=downloadedCover?.relativePath ?: previous.coverPath, coverMime=downloadedCover?.mimeType ?: previous.coverMime,title=edit.title.trim(), author=edit.author.trim(), pages=edit.pages, paperPages=0,
                        readerPages=edit.readerPages, phonePages=edit.phonePages, status=edit.status, genre=edit.genre.trim(), notes=edit.notes,
                        rating=edit.rating, favorite=edit.favorite, baseFraction=if(previous.baseFraction>=0) previous.baseFraction else actual,
                        progress=if(complete) edit.pages else (actual*edit.pages).toInt(), completionRewarded=complete,
                        shelf=edit.details.shelf, series=edit.details.series, isbn=edit.details.isbn, quotes=edit.details.quotes, review=edit.details.review,
                        updatedAt=nextVersion(old))
                    bookDao.upsertBook(updated)
                    if (bonus != 0) savePet(PetXpLedger.completion(getOrCreatePet(),bookId,bonus))
                    "applied"
                }
                else -> "conflict"
            }
            appStateDao.putValue(AppStateEntity(receipt,outcome))
            return outcome
        }
        val result = if (database != null) database.withTransaction { apply() } else apply()
        if (result == "applied") onPetChanged()
        result
    }

    data class WebAction(val action: String, val species: String = "", val petCreatedAt: Long = 0,
        val expectedName: String = "", val value: String = "", val desired: Boolean = false,
        val device: String = "paper", val day: String = "", val expected: Int = 0, val target: Int = 0,
        val seconds: Long = 0, val cover: ByteArray? = null)

    suspend fun applyWebAction(id: String, bookId: String, version: Long, edit: WebAction): String = readingMutex.withLock {
        require(runCatching { UUID.fromString(id) }.isSuccess)
        val receipt = "live_receipt_$id"
        suspend fun apply(): String {
            appStateDao.getValue(receipt)?.let { return it }
            val book = bookDao.getBookById(bookId)
            val pet = getOrCreatePet()
            val samePet = pet.speciesId == edit.species && pet.createdAt == edit.petCreatedAt
            val sameBook = book != null && !book.deleted && book.updatedAt == version
            val validDay = edit.day.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) && runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).apply { isLenient=false }.parse(edit.day) != null }.getOrDefault(false)
            val changed = when(edit.action) {
                "rename_pet" -> if (samePet && pet.name == edit.expectedName && edit.value.trim().length in 1..24) { savePet(pet.copy(name=edit.value.trim())); true } else false
                "equip" -> {
                    val accessory = PetCatalog.accessories.firstOrNull { it.id == edit.value }
                    if (!samePet || accessory == null || (edit.desired && (pet.xp < accessory.minXp || (accessory.id in PetCatalog.giftIds && accessory.id !in pet.accessories)))) false
                    else { val owned = if(edit.desired) (pet.accessories+accessory.id).distinct() else pet.accessories; val equipped = if(edit.desired) (pet.equipped+accessory.id).distinct() else pet.equipped.filter { it != accessory.id }; savePet(pet.copy(accessories=owned,equipped=equipped)); true }
                }
                "egg" -> if (samePet && PetCatalog.hatchNext(pet,edit.value) != null) { applyEgg(edit.value); true } else false
                "position" -> if (sameBook && samePet && validDay && book!!.positionFor(edit.device)==edit.expected && book.canSetPosition(edit.device,edit.day,edit.target) && edit.seconds in 0L..604800L && (edit.seconds==0L || edit.target>edit.expected)) {
                    applyPages(bookId,edit.target-edit.expected,edit.device,edit.day,edit.seconds,if(edit.seconds>0) id else "").changed
                } else false
                "history" -> if (sameBook && validDay && edit.device in listOf("paper","phone","reader") && edit.target in 0 until edit.expected && book!!.pagesOn(edit.device,edit.day)==edit.expected) {
                    applyPages(bookId,edit.target-edit.expected,edit.device,edit.day,0L,"").changed
                } else false
                "cover" -> if (sameBook && edit.cover != null && edit.cover.size in 4..262144 && edit.cover[0]==0xff.toByte() && edit.cover[1]==0xd8.toByte()) {
                    val saved=coverStorage.writeBytes(edit.cover,"jpg")
                    bookDao.upsertBook(book!!.copy(coverPath=saved.relativePath,coverMime=saved.mimeType,updatedAt=nextVersion(book))); true
                } else false
                else -> false
            }
            val outcome=if(changed) "applied" else "conflict"
            appStateDao.putValue(AppStateEntity(receipt,outcome)); return outcome
        }
        val result=if(database!=null) database.withTransaction { apply() } else apply()
        if(result=="applied") onPetChanged()
        result
    }

    suspend fun cloudBackupDocument(): CloudDocument.Records = readingMutex.withLock {
        val snapshot = if (database != null) database.withTransaction { bookDao.getAllBooksIncludingDeleted() to getOrCreatePet() }
            else bookDao.getAllBooksIncludingDeleted() to getOrCreatePet()
        backupManager.exportCloud(snapshot.first, snapshot.second)
    }

    suspend fun restoreCloud(document: CloudDocument): ImportResult = readingMutex.withLock {
        check(isPristine()) { "Облачное восстановление доступно только в пустой библиотеке без накопленного XP" }
        applyImported(backupManager.importCloud(document), requireEmpty = true)
    }

    private suspend fun isPristine(): Boolean {
        val pet = getOrCreatePet()
        return bookDao.getAllBooksIncludingDeleted().isEmpty() && pet.xp == 0 && pet.collection.isEmpty() && pet.xpOverflow.isEmpty() && pet.completionOwners.isEmpty()
    }

    private suspend fun applyImported(imported: BackupManager.ImportedBackup, requireEmpty: Boolean): ImportResult {
        val unusedCovers = mutableListOf<String>()
        suspend fun apply(): ImportResult {
            val existing = bookDao.getAllBooksIncludingDeleted().associateBy { it.id }
            val pristine = isPristine()
            check(!requireEmpty || pristine) { "На устройстве уже есть данные. Восстановление отменено" }
            val restoring = pristine && imported.pet != null
            val newBooks = imported.books.filter { it.id !in existing }
            val added = if (restoring) newBooks else newBooks.map { book ->
                // Imported reading was not credited to the current pet. Never subtract its XP later.
                book.copy(readingHistory = ReadingHistory.encode(ReadingHistory.parse(book.readingHistory).map { it.copy(petId = "imported-uncredited") }))
            }
            imported.books.filter { it.id in existing }.mapTo(unusedCovers) { it.coverPath }
            bookDao.upsertBooks(added)
            if (restoring) savePet(imported.pet!!)
            else {
                val pet = getOrCreatePet()
                savePet(pet.copy(completionOwners = pet.completionOwners + added.filter { it.completionRewarded || it.status == BookStatus.READ.key }.associate { it.id to "imported-uncredited" }))
            }
            return ImportResult(added.size, imported.books.size - added.size, restoring)
        }
        val result = if (database != null) database.withTransaction { apply() } else apply()
        unusedCovers.filter { it.isNotBlank() }.forEach { coverStorage.deleteCover(it) }
        onPetChanged()
        return result
    }

    suspend fun exportJson(destinationUri: Uri) {
        val allBooks = bookDao.getAllBooksIncludingDeleted()
        backupManager.exportJson(destinationUri, allBooks)
    }

    private suspend fun getOrCreatePet(): PetState {
        val existing = backupManager.deserializePet(appStateDao.getValue(KEY_PET))
        if (existing != null) return existing
        initializePetIfMissing()
        return backupManager.deserializePet(appStateDao.getValue(KEY_PET))
            ?: PetState(name = PetCatalog.defaultNames.first())
    }

    private suspend fun savePet(pet: PetState) {
        val allowed = PetCatalog.accessories.filter { if (it.id in PetCatalog.giftIds) it.id in pet.accessories else pet.xp >= it.minXp }.map { it.id }.toSet()
        appStateDao.putValue(
            AppStateEntity(
                key = KEY_PET,
                value = backupManager.serializePet(pet.copy(equipped = pet.equipped.filter { it in allowed }, accessories = pet.accessories.filter { it in allowed }))
            )
        )
        onPetChanged()
    }
}
