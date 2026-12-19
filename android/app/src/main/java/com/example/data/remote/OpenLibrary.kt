package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/** User-initiated lookup only. No Booksty credentials or private notes leave the device. */
internal object OpenLibrary {
    data class Match(val title:String, val author:String, val coverId:Int, val isbn:String="", val pages:Int=0)
    private fun read(url:String, max:Int):ByteArray {
        val c=URL(url).openConnection() as HttpsURLConnection
        try {
            c.connectTimeout=12000;c.readTimeout=12000;c.instanceFollowRedirects=false
            c.setRequestProperty("User-Agent","Booksty/1.7 (Android; manual book lookup)")
            check(c.responseCode in 200..299) { "Open Library: HTTP ${c.responseCode}" }
            return c.inputStream.use { input -> val out=ByteArrayOutputStream();val buf=ByteArray(8192);var n=input.read(buf)
                while(n>0) { check(out.size()+n<=max) { "Ответ слишком большой" };out.write(buf,0,n);n=input.read(buf) };out.toByteArray() }
        } finally { c.disconnect() }
    }
    suspend fun search(query:String):List<Match> = withContext(Dispatchers.IO) {
        val clean=query.trim().take(200); require(clean.isNotBlank())
        val isbn=clean.replace("-","").replace(" ","").uppercase()
        val exact=isbn.matches(Regex("[0-9]{9}[0-9X]|[0-9]{13}"))
        val q=URLEncoder.encode(if(exact) "isbn:$isbn" else clean,"UTF-8")
        val obj=JSONObject(String(read("https://openlibrary.org/search.json?q=$q&fields=title,author_name,cover_i&limit=15",2*1024*1024),Charsets.UTF_8))
        val docs=obj.getJSONArray("docs")
        List(docs.length()) { i -> val d=docs.getJSONObject(i); val authors=d.optJSONArray("author_name")
            Match(d.optString("title"), if(authors==null) "" else (0 until minOf(authors.length(),4)).joinToString(", "){authors.optString(it)},d.optInt("cover_i"),if(exact) isbn else "")
        }.filter { it.title.isNotBlank() }
    }
    suspend fun cover(id:Int):ByteArray = withContext(Dispatchers.IO) {
        require(id>0)
        val bytes=read("https://covers.openlibrary.org/b/id/$id-M.jpg?default=false",2*1024*1024)
        check(bytes.size>4 && (bytes[0].toInt() and 255)==255 && (bytes[1].toInt() and 255)==216) { "Обложка недоступна в JPEG" }
        bytes
    }
}
