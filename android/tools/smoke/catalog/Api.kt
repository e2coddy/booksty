package com.example.data.remote

import org.json.JSONObject

// JVM-only stand-in. The actual Android client is not compiled by this smoke test.
internal class BookstyApi(val uid: String = "") {
    suspend fun searchGoogleBooks(query: String, language: String, account: String): JSONObject = error("Network not available in model smoke test")
}
internal class GoogleBooksHttpError(val status: Int) : Exception()
