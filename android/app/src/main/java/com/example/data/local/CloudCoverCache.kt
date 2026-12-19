package com.example.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** Private, content-addressed cover cache. No aggregate size cap; one bounded image at a time. */
class CloudCoverCache(context: Context) {
    private val dir = File(context.noBackupFilesDir, "booksty-cover-objects").apply { mkdirs() }
    companion object {
        const val MAX_IMAGE = 25L * 1024 * 1024
        private val pattern = Regex("[0-9a-f]{64}\\.(jpg|png|webp|gif)")
        fun valid(name: String) = pattern.matches(name)
        fun extension(hint: String) = when(hint.lowercase().substringAfterLast('/').substringAfterLast('.')) {
            "png" -> "png"; "webp" -> "webp"; "gif" -> "gif"; else -> "jpg"
        }
        fun mime(name: String) = when(extension(name)) {
            "png" -> "image/png"; "webp" -> "image/webp"; "gif" -> "image/gif"; else -> "image/jpeg"
        }
        fun references(json: String): Set<String> {
            val books=JSONObject(json).getJSONArray("books")
            check(books.length()<=10000) { "Слишком много книг в библиотеке" }
            return (0 until books.length()).mapNotNull { i ->
                val b=books.getJSONObject(i)
                val name=b.optString("coverObject", "").takeUnless { it=="null" }.orEmpty()
                if(name.isEmpty()) { check(b.isNull("coverFile") || b.optString("coverFile").isBlank()) { "Не найдена ссылка на обложку" }; null }
                else { check(valid(name)) { "Некорректная ссылка на обложку" }; name }
            }.toSet()
        }
    }
    fun file(name: String): File {
        require(valid(name)) { "Некорректный идентификатор обложки" }
        return File(dir,name)
    }
    fun has(name: String): Boolean = file(name).let { it.isFile && it.length() in 1..MAX_IMAGE }
    private fun hex(md: MessageDigest) = md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    /** Store only complete objects, verifying the expected hash for remote data. */
    fun store(input: InputStream, ext: String, expected: String? = null): String {
        if(expected!=null) require(valid(expected))
        val temp=File.createTempFile("cover-", ".tmp", dir)
        try {
            val md=MessageDigest.getInstance("SHA-256");var total=0L
            temp.outputStream().use { out ->
                val buffer=ByteArray(32768)
                while(true) { val n=input.read(buffer); if(n<0)break;if(n==0)continue
                    total+=n;check(total<=MAX_IMAGE) { "Отдельная обложка превышает 25 МБ" };md.update(buffer,0,n);out.write(buffer,0,n) }
                out.fd.sync()
            }
            check(total>0) { "Обложка пуста" }
            val name=hex(md)+"."+extension(ext)
            check(expected==null || expected==name) { "Контрольная сумма обложки не совпадает" }
            val target=file(name)
            synchronized(CloudCoverCache::class.java) {
                if(!has(name)) { check(temp.renameTo(target)) { "Не удалось сохранить обложку" } }
            }
            return name
        } finally { temp.delete() }
    }
    suspend fun remember(source: File, ext: String): String = withContext(Dispatchers.IO) {
        source.inputStream().use { store(it,ext) }
    }
}
