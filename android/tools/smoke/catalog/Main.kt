package com.example.data.remote
fun main() {
    var checks = 0
    fun test(condition:Boolean) { check(condition); checks++ }
    test(canonicalIsbn("0-306-40615-2") == "9780306406157")
    test(canonicalIsbn("9780306406157") == "9780306406157")
    test(canonicalIsbn("0-8044-2957-X") == "9780804429573")
    test(canonicalIsbn("9780306406158").isBlank())
    test(canonicalIsbn("Not ISBN").isBlank())
    val a=CatalogMatch("Книга","", "0306406152",sources=setOf("Open Library"),editionId="ol:1")
    val b=CatalogMatch("Книга","Автор", "9780306406157",pages=200,coverUrl="https://books.google.com/books/content",sources=setOf("Google Books"),editionId="gb:1")
    val merged=mergeCatalogMatches(listOf(a,b))
    test(merged.size==1); test(merged.single().sources.size==2);test(merged.single().pages==200); test(merged.single().author=="Автор");test(merged.single().coverUrl==b.coverUrl)
    test(mergeCatalogMatches(listOf(a,b.copy(isbn="9780804429573"))).size==2)
    test(mergeCatalogMatches(listOf(a.copy(isbn=""),b.copy(isbn=""))).size==2)
    test(mergeCatalogMatches(listOf(a.copy(isbn=""),a.copy(isbn=""))).size==1)
    test(mergeCatalogMatches(listOf(a.copy(title=""))).isEmpty())
    println("Catalog models: $checks checks passed")
}
