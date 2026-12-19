package com.example.ui.viewmodel

import android.net.Uri
import android.content.Context
import com.example.data.reader.Fb2LocalLibrary
import com.example.data.reader.Fb2ImportPosition
import com.example.data.local.ReadingHistory
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.BookEntity
import com.example.data.local.ReadingTime
import com.example.data.model.BookStatus
import com.example.data.model.BookDetails
import com.example.data.model.FriendBookOffer
import com.example.data.model.PetState
import com.example.data.repository.BooknestRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.math.min

data class BookStatsSummary(
    val totalBooks: Int = 0,
    val readBooks: Int = 0,
    val readingBooks: Int = 0,
    val wantBooks: Int = 0,
    val pagesRead: Int = 0,
    val readingSeconds: Long = 0L,
    val readingEstimatedSeconds: Long = 0L
)

data class BooknestUiState(
    val loaded: Boolean = false,
    val allVisibleBooks: List<BookEntity> = emptyList(),
    val recentBooks: List<BookEntity> = emptyList(),
    val filteredBooks: List<BookEntity> = emptyList(),
    val favoriteBooks: List<BookEntity> = emptyList(),
    val activeReadingBooks: List<BookEntity> = emptyList(),
    val searchQuery: String = "",
    val statusFilter: BookStatus? = null,
    val stats: BookStatsSummary = BookStatsSummary(),
    val pet: PetState = PetState(name = "Луми"),
    val isDarkTheme: Boolean = false
)

class BooknestViewModel(
    private val repository: BooknestRepository
) : ViewModel() {

    private val cloudGate = Mutex()
    private val cloudWake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    fun requestLiveSync() { cloudWake.trySend(Unit) }
    private var protectedConflict: String? = null
    private fun synchronizedStatus(api:com.example.data.remote.BookstyApi,account:String) = "Синхронизация: актуально · " + api.lastLibrarySync(account)
    private val _searchQuery = MutableStateFlow("")
    private val _statusFilter = MutableStateFlow<BookStatus?>(null)

    /** A friend-book draft is not owned until Save is pressed. Keep its temporary cover
     * separate so Cancel can delete it without touching any existing library image. */
    private data class FriendDraft(
        val bookId: String, val account: String, val api: com.example.data.remote.BookstyApi,
        val friendId: String, val sourceBookId: String, val spinePath: String, val coverPath: String
    )
    private var friendDraft: FriendDraft? = null
    private fun abandonFriendDraft() {
        val draft = friendDraft ?: return
        friendDraft = null
        if(draft.coverPath.isNotBlank()) viewModelScope.launch { repository.deleteCoverFile(draft.coverPath) }
    }

    private val _editingBook = MutableStateFlow<BookEntity?>(null)
    val editingBook: StateFlow<BookEntity?> = _editingBook.asStateFlow()

    private val _isEditorOpen = MutableStateFlow(false)
    val isEditorOpen: StateFlow<Boolean> = _isEditorOpen.asStateFlow()

    private val _isSettingsOpen = MutableStateFlow(false)
    val isSettingsOpen: StateFlow<Boolean> = _isSettingsOpen.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    val uiState: StateFlow<BooknestUiState> = combine(
        repository.visibleBooks,
        repository.petState,
        repository.isDarkTheme,
        _searchQuery,
        _statusFilter
    ) { books, pet, isDark, query, filter ->
        val sorted = books.sortedWith(compareBy<BookEntity> { when (it.bookStatus) {
            BookStatus.READING -> 0; BookStatus.WANT -> 1; BookStatus.PAUSED -> 2; BookStatus.DROPPED -> 3; BookStatus.READ -> 4
        } }.thenByDescending { it.updatedAt })
        val trimmedQuery = query.trim().lowercase()

        val filtered = sorted.filter { book ->
            val matchesStatus = filter == null || book.status == filter.key
            val matchesQuery = trimmedQuery.isEmpty() ||
                book.title.lowercase().contains(trimmedQuery) ||
                book.author.lowercase().contains(trimmedQuery) ||
                book.genre.lowercase().contains(trimmedQuery) || book.shelf.lowercase().contains(trimmedQuery) || book.series.lowercase().contains(trimmedQuery) || book.isbn.contains(trimmedQuery)
            matchesStatus && matchesQuery
        }

        val pagesRead = sorted.sumOf { book ->
            if (book.baseFraction >= 0) com.example.data.local.ReadingHistory.parse(book.readingHistory).sumOf { it.pages } + (book.baseFraction*book.pages).toInt() else book.progress
        }
        val readCount = sorted.count { it.status == BookStatus.READ.key }
        val readingCount = sorted.count { it.status == BookStatus.READING.key }
        val wantCount = sorted.count { it.status == BookStatus.WANT.key }

        val activeReading = sorted.filter {
            it.status == BookStatus.READING.key && it.pages > it.progress
        }

        val readingTime = sorted.fold(ReadingTime()) { time, book -> time + book.lifetimeReadingTime() }

        BooknestUiState(
            loaded = true,
            allVisibleBooks = sorted,
            recentBooks = sorted.take(4),
            filteredBooks = filtered,
            favoriteBooks = sorted.filter { it.favorite },
            activeReadingBooks = activeReading,
            searchQuery = query,
            statusFilter = filter,
            stats = BookStatsSummary(
                totalBooks = sorted.size,
                readBooks = readCount,
                readingBooks = readingCount,
                wantBooks = wantCount,
                pagesRead = pagesRead,
                readingSeconds = readingTime.totalSeconds,
                readingEstimatedSeconds = readingTime.estimatedSeconds
            ),
            pet = pet,
            isDarkTheme = isDark
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BooknestUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensurePetInitialized()
        }
    }

    fun resolveCoverFile(path: String?): File? = repository.resolveCoverFile(path)

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateStatusFilter(status: BookStatus?) {
        _statusFilter.value = status
    }

    fun toggleTheme() {
        val next = !uiState.value.isDarkTheme
        viewModelScope.launch {
            repository.setDarkTheme(next)
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDarkTheme(enabled)
        }
    }

    fun openNewBookEditor() {
        abandonFriendDraft()
        _editingBook.value = null
        _isEditorOpen.value = true
    }

    fun openEditBookEditor(book: BookEntity) {
        abandonFriendDraft()
        _editingBook.value = book
        _isEditorOpen.value = true
    }

    fun closeBookEditor() {
        abandonFriendDraft()
        _isEditorOpen.value = false
        _editingBook.value = null
    }

    fun openSettings() {
        _isSettingsOpen.value = true
    }

    fun closeSettings() {
        _isSettingsOpen.value = false
    }

    suspend fun importCoverFromGallery(uri: Uri): Pair<String, String>? {
        return runCatching {
            repository.copyCoverFromUri(uri)?.let { it.relativePath to it.mimeType }
        }.onFailure {
            _messages.tryEmit("Не удалось сохранить фото: ${it.localizedMessage ?: "ошибка"}")
        }.getOrNull()
    }

    suspend fun importOnlineCover(coverUrl: String): Pair<String,String> {
        val bytes = com.example.data.remote.BookCatalog.cover(coverUrl)
        val saved = repository.saveOnlineCover(bytes)
        return saved.relativePath to saved.mimeType
    }

    fun discardUnsavedCover(path: String) {
        if (path.isBlank()) return
        viewModelScope.launch {
            repository.deleteCoverFile(path)
        }
    }

    fun saveBook(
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
    ) {
        if (title.isBlank()) return
        val pendingFriend = friendDraft?.takeIf { it.bookId==id }
        // Claim this draft before launching the asynchronous save. Cancel must not delete
        // the imported cover while Room or cloud staging is still writing it.
        if(pendingFriend!=null) friendDraft=null
        viewModelScope.launch {
            runCatching {
                repository.saveBook(
                    id = id,
                    title = title,
                    author = author,
                    pages = pages,
                    progress = progress,
                    status = status,
                    genre = genre,
                    rating = rating,
                    notes = notes,
                    coverPath = coverPath,
                    coverMime = coverMime,
                    paperPages = paperPages, readerPages = readerPages, phonePages = phonePages, details = details
                )
                if(pendingFriend!=null) {
                    if(pendingFriend.coverPath.isNotBlank() && pendingFriend.coverPath!=coverPath)
                        repository.deleteCoverFile(pendingFriend.coverPath)
                    if(pendingFriend.spinePath.isNotBlank() && pendingFriend.api.uid==pendingFriend.account) {
                        pendingFriend.api.stageFriendSpine(pendingFriend.account, pendingFriend.bookId,
                            pendingFriend.friendId, pendingFriend.sourceBookId, pendingFriend.spinePath)
                    }
                }
            }.onSuccess {
                closeBookEditor()
                if(pendingFriend!=null) requestLiveSync()
                _messages.tryEmit("Книга сохранена")
            }.onFailure {
                if(pendingFriend!=null) {
                    if(_isEditorOpen.value) friendDraft=pendingFriend
                    else if(pendingFriend.coverPath.isNotBlank()) repository.deleteCoverFile(pendingFriend.coverPath)
                }
                _messages.tryEmit("Ошибка сохранения: ${it.localizedMessage ?: "неизвестная"}")
            }
        }
    }

    /** Import an FB2 file from Android's document picker. The FB2 bytes stay private on this phone. */
    fun importFb2(
        uri: Uri, context: Context, existingBookId: String? = null,
        startPosition: Fb2ImportPosition = Fb2ImportPosition.FROM_START,
        onReady: (String) -> Unit
    ) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val bookId = existingBookId ?: UUID.randomUUID().toString()
            try {
                // Read the same combined fraction shown on Home before attaching.
                // No XP or past reading entries are modified by this import.
                val existingFraction = if (existingBookId != null) repository.fb2ExistingProgress(bookId) else 0.0
                val document = withContext(Dispatchers.IO) {
                    Fb2LocalLibrary(appContext).importFile(bookId, uri, existingFraction, startPosition)
                }
                if (existingBookId != null) {
                    repository.attachFb2Edition(bookId, document.estimatedPages)
                } else {
                    repository.saveBook(
                        id = bookId, title = document.title, author = document.author,
                        pages = document.estimatedPages, progress = 0, status = BookStatus.READING,
                        genre = "", rating = null, notes = "", coverPath = "", coverMime = "image/jpeg",
                        paperPages = 0, readerPages = document.estimatedPages, phonePages = document.estimatedPages
                    )
                }
                requestLiveSync()
                _messages.tryEmit(if (existingBookId != null && existingFraction > 0.0) {
                    if (startPosition == Fb2ImportPosition.CONTINUE_PROGRESS) "FB2 прикреплён: открываем с текущего прогресса"
                    else "FB2 прикреплён: перечитывание не добавляет повторный XP"
                } else "FB2 добавлен. Можно читать без интернета")
                onReady(bookId)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
              catch (e: Exception) {
                _messages.tryEmit("Не удалось импортировать FB2: ${e.localizedMessage ?: "ошибка файла"}")
              }
        }
    }

    /** FB2 reading position is confirmed by sequential page turns, not by a timer.
     * Writes through the same Room reading-history and XP ledger as manual progress.
     * Since the book-flow is observable, the home-screen progress updates immediately.
     */
    suspend fun recordFb2Page(bookId: String, device: String, position: Int): Boolean {
        if (device !in listOf("phone", "reader") || position <= 0) return false
        return try {
            val result = repository.setReadingPosition(bookId, position, device, ReadingHistory.today())
            if (result.completed) _messages.tryEmit("Книга завершена! +25 XP")
            if (result.changed) requestLiveSync()
            result.changed || repository.isReaderPositionAlreadyRead(bookId, device, position)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) {
            _messages.tryEmit("Не удалось записать FB2: ${e.localizedMessage ?: "ошибка"}")
            false
        }
    }

    fun deleteBook(bookId: String) {
        viewModelScope.launch {
            repository.deleteBook(bookId)
            closeBookEditor()
            _messages.tryEmit("Книга удалена")
        }
    }

    fun toggleFavorite(bookId: String) {
        viewModelScope.launch {
            repository.toggleFavorite(bookId)
        }
    }

    fun addPagesToBook(bookId: String, delta: Int, device: String, day: String) {
        viewModelScope.launch {
            val completed = repository.addPagesToBook(bookId, delta, device, day)
            if (completed) {
                _messages.tryEmit("Книга завершена! +25 XP")
            }
        }
    }

    fun setReadingPosition(bookId: String, position: Int, device: String, day: String) {
        viewModelScope.launch {
            try {
                val result = repository.setReadingPosition(bookId, position, device, day)
                if (result.completed) _messages.tryEmit("Книга завершена! +25 XP")
                else if (!result.changed) _messages.tryEmit("Прогресс не изменён. Проверь текущую страницу или историю чтения.")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { _messages.tryEmit("Не удалось записать чтение: ${e.localizedMessage ?: "ошибка"}") }
        }
    }

    suspend fun recordTimedReading(bookId: String, pages: Int, device: String, day: String, seconds: Long, sessionId: String): Boolean {
        return try {
            val result = repository.setReadingPosition(bookId, pages, device, day, seconds, sessionId)
            if (result.completed) _messages.tryEmit("Книга завершена! +25 XP")
            result.changed
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { _messages.tryEmit("Не удалось записать чтение: ${e.localizedMessage ?: "ошибка"}"); false }
    }

    suspend fun syncLive(api: com.example.data.remote.BookstyApi) {
        repository.ensurePetInitialized()
        while (true) {
            val account=api.uid
            if(account.isBlank()) { api.setLiveStatus("Синхронизация: войдите в аккаунт"); api.setSyncStatus("Войдите в аккаунт") }
            else try { cloudGate.withLock {
                val writer=repository.liveWriter(account)
                val info=api.liveInfo(account)
                val revision=info.optLong("revision",0)
                val remoteDigest=info.optString("digest", "").takeUnless { it=="null" }.orEmpty()
                val baseline=repository.cloudBaseline()
                val local=repository.liveSnapshot(remoteDigest,baseline?.localDigest)
                val pristine=repository.cloudIsPristine()
                val legacy=info.optInt("engine",2)==1 && info.optString("device_id")==writer
                check(api.uid==account) { "Аккаунт изменился" }
                var downloadedCloudLibrary=false
                when(com.example.data.model.CloudSyncPlan.decide(revision,remoteDigest,local.digest,baseline?.revision,baseline?.localDigest,baseline?.remoteDigest,pristine,legacy)) {
                    com.example.data.model.CloudSyncPlan.Action.ACK -> {
                        if(info.optInt("engine",3)<3) {
                            // Same acknowledged library: migrate its records and covers, not a divergent local copy.
                            val migration=repository.liveSnapshot("")
                            check(migration.digest==local.digest) { "Данные изменились во время миграции, повторяем" }
                            val next=api.publishLive(account,writer,revision,migration)
                            check(api.uid==account)
                            repository.acknowledgeCloud(next,migration,migration.digest)
                        } else repository.acknowledgeCloud(revision,local,remoteDigest)
                    }
                    com.example.data.model.CloudSyncPlan.Action.UPLOAD -> {
                        val next=api.publishLive(account,writer,revision,local)
                        check(api.uid==account)
                        repository.acknowledgeCloud(next,local,local.digest)
                    }
                    com.example.data.model.CloudSyncPlan.Action.DOWNLOAD -> {
                        val cloud=api.getLive(account)
                        check(cloud.revision==revision && cloud.digest==remoteDigest) { "Облако обновилось, повторяем синхронизацию" }
                        check(api.uid==account)
                        repository.applyCloudSnapshot(cloud.document,cloud.revision,cloud.digest,local.digest,baseline==null)
                        downloadedCloudLibrary=true
                    }
                    com.example.data.model.CloudSyncPlan.Action.CONFLICT -> {
                        check(revision>0 && (baseline==null || revision>=baseline.revision)) { "Конфликт: нет общей версии библиотеки. Обе версии сохранены." }
                        val cloud=api.getLive(account)
                        check(cloud.revision==revision && cloud.digest==remoteDigest) { "Облако обновилось, повторяем синхронизацию" }
                        val ancestor=baseline?.let { repository.savedCloudBase(it) ?: api.getPreviousLive(account,it.revision) }
                        check(api.uid==account) { "Аккаунт изменился" }
                        try {
                            repository.mergeCloudSnapshot(cloud.document,ancestor,local.digest,baseline!=null) { merged,original ->
                                check(api.uid==account) { "Аккаунт изменился" }
                                api.saveConflictCopy(account,revision,original)
                                check(api.uid==account) { "Аккаунт изменился" }
                                api.publishLive(account,writer,revision,merged).also { check(api.uid==account) }
                            }
                        } catch(e:com.example.data.model.CloudRecordMerge.Conflict) {
                            // Preserve the actual unresolved source versions once per revision/digest, even without a manual choice.
                            val marker="$account:$revision:${local.digest}"
                            if(protectedConflict!=marker && local.document!=null) {
                                api.saveConflictCopy(account,revision,local.document)
                                protectedConflict=marker
                            }
                            throw e
                        }
                    }
                }
                api.markLibrarySynced(account)
                protectedConflict=null
                // Once the new book exists in the cloud, persist any queued independent spine copy.
                val pendingMedia=api.finishPendingFriendSpines(account)
                if(downloadedCloudLibrary) viewModelScope.launch {
                    runCatching { api.prefetchOwnSpines(account) }
                }
                try {
                    api.syncPreferences(account)
                    api.setLiveStatus(synchronizedStatus(api,account) +
                        if(pendingMedia.second>0) " \u00b7 \u041a\u043e\u0440\u0435\u0448\u043a\u0438 \u043e\u0436\u0438\u0434\u0430\u044e\u0442 \u0441\u0438\u043d\u0445\u0440\u043e\u043d\u0438\u0437\u0430\u0446\u0438\u0438: ${pendingMedia.second}" else "")
                    api.setSyncStatus(if(pendingMedia.second>0) "\u041e\u0436\u0438\u0434\u0430\u0435\u0442 \u0437\u0430\u0433\u0440\u0443\u0437\u043a\u0438 \u043a\u043e\u0440\u0435\u0448\u043a\u043e\u0432: ${pendingMedia.second}" else "Прогресс синхронизирован")
                } catch(e:kotlinx.coroutines.CancellationException) { throw e } catch(e:Exception) {
                    api.setLiveStatus("Библиотека синхронизирована · ${api.lastLibrarySync(account)}. Настройки ожидают повторной синхронизации: ${e.message?.take(100) ?: "ошибка"}")
                    api.setSyncStatus("Библиотека актуальна")
                }
            } } catch(e:kotlinx.coroutines.CancellationException) { throw e }
              catch(e:Exception) {
                  val last=api.lastLibrarySync(account)
                  val msg="Синхронизация: ${e.message?.take(180) ?: "ошибка"}" + if(last.isNotEmpty()) " · Последняя успешная: $last" else ""
                  api.setLiveStatus(msg);api.setSyncStatus(msg)
              }
            kotlinx.coroutines.withTimeoutOrNull(15000) { cloudWake.receive() }
        }
    }

    suspend fun resolveCloudConflict(api: com.example.data.remote.BookstyApi, preferCloud: Boolean): String = cloudGate.withLock {
        val account=api.uid
        check(account.isNotBlank()) { "Войдите в аккаунт" }
        val writer=repository.liveWriter(account)
        val remote=api.getLive(account)
        val local=repository.liveSnapshot("")
        val baseline=repository.cloudBaseline()
        check(baseline==null || remote.revision>=baseline.revision) { "Нельзя объединить более старую облачную версию" }
        val ancestor=baseline?.let { repository.savedCloudBase(it) ?: api.getPreviousLive(account,it.revision) }
        // A manual preference applies only to actual overlapping fields. Independent records are retained.
        repository.mergeCloudSnapshot(remote.document,ancestor,local.digest,baseline!=null,preferCloud) { merged,original ->
            check(api.uid==account) { "Аккаунт изменился" }
            api.saveConflictCopy(account,remote.revision,original)
            api.publishLive(account,writer,remote.revision,merged).also { check(api.uid==account) }
        }
        api.markLibrarySynced(account);protectedConflict=null;api.setLiveStatus(synchronizedStatus(api,account));api.setSyncStatus("Прогресс синхронизирован")
        "Спорные поля объединены. Независимые книги сохранены. Обе исходные версии сохранены в облаке."
    }

    suspend fun cloudBackupDocument() = repository.cloudBackupDocument()
    suspend fun restoreCloud(document: com.example.data.local.CloudDocument) = repository.restoreCloud(document)

    /** Create an independent copy. Images are never linked to the friend's account:
     * their private original bytes are downloaded only after the owner opted in. */
    suspend fun openFriendBook(offer: FriendBookOffer, api: com.example.data.remote.BookstyApi) {
        val existing = uiState.value.allVisibleBooks.firstOrNull { b ->
            (b.title.trim().equals(offer.title.trim(),true) && b.author.trim().equals(offer.author.trim(),true)) ||
            (offer.isbn.isNotBlank() && b.isbn.isNotBlank() &&
                b.isbn.replace("-","")==offer.isbn.replace("-",""))
        }
        if(existing!=null) {
            openEditBookEditor(existing)
            _messages.tryEmit("\u041a\u043d\u0438\u0433\u0430 \u0443\u0436\u0435 \u0435\u0441\u0442\u044c \u0432 \u0431\u0438\u0431\u043b\u0438\u043e\u0442\u0435\u043a\u0435")
            return
        }
        val account=api.uid
        require(account.isNotBlank() && offer.friendId!=account) { "\u0412\u043e\u0439\u0434\u0438 \u0432 \u0441\u0432\u043e\u0439 \u0430\u043a\u043a\u0430\u0443\u043d\u0442" }
        // Metadata copying works even if the friend has NOT allowed copying their images.
        val media=try { api.friendMediaForCopy(offer.friendId,offer.sourceBookId) }
            catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(e:Exception) {
                _messages.tryEmit("\u041e\u0431\u043b\u043e\u0436\u043a\u0438 \u0438 \u043a\u043e\u0440\u0435\u0448\u043a\u0438 \u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u043d\u044b: \u043f\u0440\u043e\u0432\u0435\u0440\u044c \u043c\u0438\u0433\u0440\u0430\u0446\u0438\u044e 3.3.1")
                org.json.JSONObject().put("allowed",false)
            }
        val allowed=media.optBoolean("allowed",false)
        var savedCover: com.example.data.local.CoverStorageManager.SavedCover?=null
        if(allowed) {
            val name=media.optString("coverObject")
            if(com.example.data.local.CloudCoverCache.valid(name)) {
                try {
                    val original=api.friendCoverForCopy(offer.friendId,name)
                    check(api.uid==account) { "Account changed" }
                    savedCover=repository.copyFriendCover(original,name.substringAfterLast('.'))
                } catch(e:kotlinx.coroutines.CancellationException) { throw e }
                  catch(e:Exception) { _messages.tryEmit("\u041e\u0431\u043b\u043e\u0436\u043a\u0443 \u043d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u0441\u043a\u043e\u043f\u0438\u0440\u043e\u0432\u0430\u0442\u044c: ${e.message?.take(100)}") }
            }
        } else {
            _messages.tryEmit("\u0414\u0440\u0443\u0433 \u043f\u043e\u043a\u0430 \u043d\u0435 \u0440\u0430\u0437\u0440\u0435\u0448\u0438\u043b \u043a\u043e\u043f\u0438\u0440\u043e\u0432\u0430\u0442\u044c \u0444\u043e\u0442\u043e. \u041a\u043d\u0438\u0433\u0443 \u043c\u043e\u0436\u043d\u043e \u0434\u043e\u0431\u0430\u0432\u0438\u0442\u044c \u0431\u0435\u0437 \u043d\u0438\u0445")
        }
        check(api.uid==account) { "Account changed" }
        val id=java.util.UUID.randomUUID().toString()
        abandonFriendDraft()
        val coverPath=savedCover?.relativePath.orEmpty()
        friendDraft=FriendDraft(id,account,api,offer.friendId,offer.sourceBookId,
            if(allowed) media.optString("spineObject") else "",coverPath)
        _editingBook.value=BookEntity(id=id,title=offer.title,author=offer.author,
            isbn=offer.isbn,pages=offer.pages.coerceAtLeast(0),
            coverPath=coverPath,coverMime=savedCover?.mimeType ?: "image/jpeg",
            notes="\u041f\u043e\u0434\u0441\u043c\u043e\u0442\u0440\u0435\u043d\u043e \u043d\u0430 \u043f\u043e\u043b\u043a\u0435 \u0443 ${offer.from}")
        _isEditorOpen.value=true
    }

    fun chooseEgg(id: String) {
        viewModelScope.launch { repository.chooseEgg(id) }
    }

    fun renamePet(newName: String) {
        viewModelScope.launch {
            repository.renamePet(newName)
        }
    }

    fun grantAccessories(ids: Set<String>) { viewModelScope.launch { repository.grantAccessories(ids) } }

    fun toggleAccessory(accessoryId: String) {
        viewModelScope.launch {
            val result = repository.toggleAccessory(accessoryId)
            when (result) {
                true -> _messages.tryEmit("Аксессуар надет")
                false -> _messages.tryEmit("Аксессуар снят")
                null -> Unit
            }
        }
    }

    fun exportZip(destinationUri: Uri) {
        viewModelScope.launch {
            runCatching {
                repository.exportZip(destinationUri)
            }.onSuccess {
                _messages.tryEmit("ZIP-резервная копия создана")
            }.onFailure {
                _messages.tryEmit("Не удалось создать ZIP: ${it.localizedMessage ?: "ошибка"}")
            }
        }
    }

    fun importZip(sourceUri: Uri) {
        viewModelScope.launch {
            runCatching {
                repository.importZip(sourceUri)
            }.onSuccess { result ->
                _messages.tryEmit("Добавлено: ${result.added}, пропущено: ${result.skipped}. " + if (result.restoredPet) "Питомец восстановлен" else "Текущий питомец сохранён")
            }.onFailure {
                _messages.tryEmit("Не удалось импортировать ZIP: ${it.localizedMessage ?: "ошибка"}")
            }
        }
    }

    fun exportJson(destinationUri: Uri) {
        viewModelScope.launch {
            runCatching {
                repository.exportJson(destinationUri)
            }.onSuccess {
                _messages.tryEmit("JSON-файл сохранён")
            }.onFailure {
                _messages.tryEmit("Не удалось сохранить JSON: ${it.localizedMessage ?: "ошибка"}")
            }
        }
    }
}

class BooknestViewModelFactory(
    private val repository: BooknestRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BooknestViewModel::class.java)) {
            return BooknestViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
