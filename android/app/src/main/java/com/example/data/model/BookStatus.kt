package com.example.data.model

enum class BookStatus(val key: String, val label: String) {
    WANT("want", "Хочу прочитать"),
    READING("reading", "Читаю"),
    READ("read", "Прочитано"),
    PAUSED("paused", "Отложено"),
    DROPPED("dropped", "Брошено");

    companion object {
        fun fromKey(key: String?): BookStatus =
            entries.firstOrNull { it.key == key } ?: WANT
    }
}
