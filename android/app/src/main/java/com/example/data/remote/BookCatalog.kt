package com.example.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/** Manual metadata lookup. Only the search query is shared with external catalogs; the session is sent only to Supabase. */
internal object BookCatalog {
    private const val OPEN = "Open Library"
    private const val GOOGLE = "Google Books"
    private val openLock = Mutex()
    private var lastOpen = 0L
    private data class CacheKey(val query: String, val language: CatalogLanguage, val source: String, val account: String)
    private data class Cached(val time: Long, val matches: List<CatalogMatch>)
    private val cache = linkedMapOf<CacheKey, Cached>()
    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
    private class HttpError(val code: Int) : Exception()
    private fun get(url: String, max: Int, headers: Map<String, String> = emptyMap(), allowed: (URL) -> Boolean): ByteArray {
        var target = URL(url)
        repeat(5) {
            check(target.protocol == "https" && target.userInfo == null && (target.port == -1 || target.port == 443) && allowed(target)) { "Недопустимый адрес каталога" }
            val c = target.openConnection() as HttpsURLConnection
            try {
                c.connectTimeout = 10000; c.readTimeout = 10000; c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", "Booksty/1.7.6 (Android; manual book lookup)")
                headers.forEach { (k,v) -> c.setRequestProperty(k,v) }
                val code = c.responseCode
                if (code in listOf(301,302,303,307,308)) {
                    check(headers.isEmpty()) { "Неожиданное перенаправление каталога" }
                    target = URL(target, c.getHeaderField("Location") ?: error("Нет адреса перенаправления"))
                } else {
                    if (code !in 200..299) throw HttpError(code)
                    return c.inputStream.use { input ->
                        val out = ByteArrayOutputStream(); val buf = ByteArray(8192)
                        var n = input.read(buf)
                        while (n != -1) { check(out.size() + n <= max) { "Ответ слишком большой" }; out.write(buf, 0, n); n = input.read(buf) }
                        out.toByteArray()
                    }
                }
            } finally { c.disconnect() }
        }
        error("Слишком много перенаправлений")
    }
    private fun json(url: String, host: String, headers: Map<String,String> = emptyMap()): JSONObject =
        JSONObject(String(get(url, 2*1024*1024, headers) { it.host.equals(host, true) }, Charsets.UTF_8))
    private fun JSONObject.str(name: String) = if (isNull(name)) "" else optString(name).trim()
    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { i -> optString(i).takeIf { it.isNotBlank() && it != "null" } }
    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    private fun isbnOf(values: List<String>) = values.map(::canonicalIsbn).firstOrNull { it.isNotEmpty() }.orEmpty()
    private fun coverAllowed(url: URL): Boolean {
        val h = url.host.lowercase(Locale.ROOT)
        return h == "covers.openlibrary.org" || h == "archive.org" || h.endsWith(".archive.org") ||
            h == "books.google.com" || h == "books.googleusercontent.com" || h.endsWith(".googleusercontent.com") || h == "books.google.co.uk"
    }
    private fun googleCover(raw: String): String = runCatching {
        val secure = if (raw.startsWith("http://")) "https://" + raw.removePrefix("http://") else raw
        val url = URL(secure)
        secure.takeIf { url.protocol == "https" && coverAllowed(url) && url.userInfo == null } ?: ""
    }.getOrDefault("")
    internal fun parseOpen(obj: JSONObject, exact: String, language: CatalogLanguage): List<CatalogMatch> = obj.optJSONArray("docs").objects().mapNotNull { work ->
        val edition = work.optJSONObject("editions")?.optJSONArray("docs").objects().firstOrNull()
        val langs = edition?.optJSONArray("language").strings()
        if (language != CatalogLanguage.ALL && langs.isNotEmpty() && langs.none { it == language.open || it == language.google || it.endsWith("/" + language.open) }) return@mapNotNull null
        val editionKey = edition?.str("key").orEmpty()
        val olid = editionKey.substringAfterLast('/').takeIf { it.matches(Regex("OL[0-9]+M")) }
        val editionCover = edition?.optInt("cover_i", 0) ?: 0
        val cover = when { editionCover > 0 -> "https://covers.openlibrary.org/b/id/$editionCover-M.jpg?default=false"
            olid != null -> "https://covers.openlibrary.org/b/olid/$olid-M.jpg?default=false"
            work.optInt("cover_i") > 0 -> "https://covers.openlibrary.org/b/id/${work.optInt("cover_i")}-M.jpg?default=false"
            else -> "" }
        val title = edition?.str("title").orEmpty().ifBlank { work.str("title") }
        val isbn = isbnOf(edition?.optJSONArray("isbn").strings() + edition?.optJSONArray("isbn_13").strings() + edition?.optJSONArray("isbn_10").strings())
        if (exact.isNotEmpty() && isbn.isNotEmpty() && isbn != exact) return@mapNotNull null
        val actualIsbn = isbn
        val pages = (edition?.optInt("number_of_pages") ?: 0).coerceIn(0, 100000)
        CatalogMatch(title, work.optJSONArray("author_name").strings().take(4).joinToString(", "), actualIsbn,
            pages, cover, langs.firstOrNull().orEmpty().substringAfterLast('/'), edition?.str("publish_date").orEmpty(),
            setOf(OPEN), editionKey.ifBlank { work.str("key") }.takeIf { it.isNotBlank() }?.let { "ol:$it" }.orEmpty(),
            editionKey.ifBlank { work.str("key") }.takeIf { it.matches(Regex("/(books/OL[0-9]+M|works/OL[0-9]+W)")) }?.let { mapOf(OPEN to "https://openlibrary.org$it") }.orEmpty()).takeIf { title.isNotBlank() }
    }
    internal fun parseGoogle(obj: JSONObject): List<CatalogMatch> = obj.optJSONArray("items").objects().mapNotNull { item ->
        val v = item.optJSONObject("volumeInfo") ?: return@mapNotNull null
        val ids = v.optJSONArray("industryIdentifiers").objects().filter { it.str("type") in listOf("ISBN_10", "ISBN_13") }.map { it.str("identifier") }
        val images = v.optJSONObject("imageLinks")
        val title = v.str("title")
        CatalogMatch(title, v.optJSONArray("authors").strings().take(4).joinToString(", "), isbnOf(ids),
            v.optInt("pageCount").coerceIn(0,100000), googleCover(images?.str("thumbnail").orEmpty().ifBlank { images?.str("smallThumbnail").orEmpty() }),
            v.str("language"), v.str("publishedDate"), setOf(GOOGLE), item.str("id").takeIf { it.isNotBlank() }?.let { "gb:$it" }.orEmpty(),
            item.str("id").takeIf { it.matches(Regex("[A-Za-z0-9_-]+")) }?.let { mapOf(GOOGLE to "https://books.google.com/books?id=$it") }.orEmpty()).takeIf { title.isNotBlank() }
    }
    private suspend fun cached(key: CacheKey, load: suspend () -> List<CatalogMatch>): List<CatalogMatch> {
        synchronized(cache) { cache[key]?.takeIf { System.currentTimeMillis() - it.time in 0L..300000L }?.let { return it.matches } }
        val value = load()
        synchronized(cache) { cache[key] = Cached(System.currentTimeMillis(),value); while (cache.size > 30) cache.remove(cache.keys.first()) }
        return value
    }
    private suspend fun open(query: String, exact: String, language: CatalogLanguage): List<CatalogMatch> = openLock.withLock {
        val wait = 1050 - (System.nanoTime()/1000000 - lastOpen)
        if (wait > 0) delay(wait)
        lastOpen = System.nanoTime()/1000000
        val q = (if (exact.isNotEmpty()) "isbn:$exact" else query) + if (language.open.isNotEmpty()) " language:${language.open}" else ""
        val fields = "key,title,author_name,cover_i,editions,editions.key,editions.title,editions.language,editions.isbn,editions.cover_i,editions.number_of_pages,editions.publish_date"
        parseOpen(json("https://openlibrary.org/search.json?q=${enc(q)}&fields=${enc(fields)}&limit=15" + if(language.google.isNotEmpty()) "&lang=${language.google}" else "", "openlibrary.org"),exact,language)
    }
    private suspend fun google(query: String, exact: String, language: CatalogLanguage, api: BookstyApi, account: String): List<CatalogMatch> {
        val q = if (exact.isNotEmpty()) "isbn:$exact" else query
        return parseGoogle(api.searchGoogleBooks(q, language.google, account)).filter { (language == CatalogLanguage.ALL || it.language == language.google) && (exact.isBlank() || it.isbn == exact) }
    }
    suspend fun search(query: String, language: CatalogLanguage, useOpen: Boolean, useGoogle: Boolean, api: BookstyApi): CatalogResult = supervisorScope {
        val account = api.uid
        val clean = query.trim().take(200); require(clean.isNotBlank())
        val exact = canonicalIsbn(clean)
        val jobs = mutableListOf<Deferred<CatalogResult>>()
        fun request(source: String, cacheKey: String, load: suspend () -> List<CatalogMatch>) = async(Dispatchers.IO) {
            try { CatalogResult(cached(CacheKey(clean,language,source,cacheKey),load)) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val reason = when ((e as? HttpError)?.code ?: (e as? GoogleBooksHttpError)?.status) {
                    400 -> "некорректный запрос"
                    401,403 -> "войдите заново в аккаунт Booksty"
                    404,503 -> "серверный поиск пока не настроен или недоступен"
                    429 -> "лимит запросов исчерпан, повторите позже"
                    else -> "каталог недоступен, повторите позже"
                }
                CatalogResult(emptyList(), listOf("$source: $reason"))
            }
        }
        if (useOpen) jobs += request(OPEN, "") { open(clean, exact, language) }
        if (useGoogle && account.isNotBlank()) jobs += request(GOOGLE, account) { google(clean,exact,language,api,account) }
        val responses = jobs.awaitAll()
        val notices = responses.flatMap { it.notices } + if (useGoogle && account.isBlank()) listOf("Google Books: войдите в аккаунт Booksty") else emptyList()
        // Interleave sources so both are visible near the top, then merge confirmed ISBNs.
        val lists = responses.map { it.matches }
        val ordered = (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
        CatalogResult(mergeCatalogMatches(ordered),notices)
    }
    suspend fun cover(url: String): ByteArray = withContext(Dispatchers.IO) {
        val bytes = get(url, 3*1024*1024, allowed = ::coverAllowed)
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
        require(opts.outWidth in 16..8192 && opts.outHeight in 16..8192) { "Обложка недоступна" }
        val sample = BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(opts.outWidth,opts.outHeight)/1000) }
        val bitmap = BitmapFactory.decodeByteArray(bytes,0,bytes.size,sample) ?: error("Обложка недоступна")
        try { ByteArrayOutputStream().use { out -> check(bitmap.compress(Bitmap.CompressFormat.JPEG,88,out)); out.toByteArray() } } finally { bitmap.recycle() }
    }
}
