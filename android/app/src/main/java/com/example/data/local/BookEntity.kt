package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.BookStatus

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String = "",
    val pages: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val paperPages: Int = 0,
    val progress: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val readerPages: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val phonePages: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "''") val readingHistory: String = "",
    @androidx.room.ColumnInfo(defaultValue = "-1") val baseFraction: Double = -1.0,
    val status: String = BookStatus.WANT.key,
    val genre: String = "",
    val rating: Double? = null,
    val notes: String = "",
    val coverPath: String = "",
    val coverMime: String = "image/jpeg",
    val favorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val completionRewarded: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "''") val shelf: String = "",
    @androidx.room.ColumnInfo(defaultValue = "''") val series: String = "",
    @androidx.room.ColumnInfo(defaultValue = "''") val isbn: String = "",
    @androidx.room.ColumnInfo(defaultValue = "''") val quotes: String = "",
    @androidx.room.ColumnInfo(defaultValue = "''") val review: String = ""
) {
    @get:androidx.room.Ignore
    val normalizedProgress: Int get() = if (paperPages > 0 && pages > 0) (progress.coerceIn(0, pages).toLong() * paperPages / pages).toInt() else progress.coerceAtLeast(0)
    @get:androidx.room.Ignore
    val fraction: Double get() = if (status == BookStatus.READ.key) 1.0 else ((if (baseFraction >= 0) baseFraction else if (pages > 0) progress.toDouble()/pages else 0.0) + if (baseFraction >= 0) ReadingHistory.parse(readingHistory).sumOf { it.fraction } else 0.0).coerceIn(0.0,1.0)
    @get:androidx.room.Ignore
    val devices: List<String> get() = if (readerPages > 0 || phonePages > 0) listOfNotNull("reader".takeIf { readerPages > 0 }, "phone".takeIf { phonePages > 0 }) else listOf(if (paperPages > 0) "phone" else "paper")
    fun totalFor(device: String): Int = when(device) { "reader" -> readerPages; "phone" -> if (phonePages > 0) phonePages else pages; else -> pages }
    fun rateFor(device: String): Double = if (device == "paper") 3.0 else devices.minOf { totalFor(it) }.toDouble()/totalFor(device).coerceAtLeast(1)
    // Position is the shared book progress expressed in the selected edition.
    // The pre-history baseline is retained when upgrading old books/backups.
    fun positionFor(device: String, beforeDay: String? = null): Int {
        val total = totalFor(device).coerceAtLeast(0)
        if (total == 0) return 0
        val entries = ReadingHistory.parse(readingHistory)
        val baseline = if (baseFraction >= 0) baseFraction else if (pages > 0) progress.toDouble()/pages else 0.0
        val value = if (beforeDay == null) fraction else
            (baseline + if (baseFraction >= 0) entries.filter { it.day < beforeDay }.sumOf { it.fraction } else 0.0).coerceIn(0.0, 1.0)
        return if (value >= 1.0-1e-9) total else kotlin.math.floor(value*total+1e-8).toInt().coerceIn(0,total-1)
    }
    fun pagesOn(device: String, day: String): Int = ReadingHistory.parse(readingHistory).filter { it.device == device && it.day == day }.sumOf { it.pages }
    fun canSetPosition(device: String, day: String, target: Int): Boolean {
        if (device !in devices || totalFor(device) <= 0 || target !in 0..totalFor(device)) return false
        val current = positionFor(device)
        val recordedFraction = if (baseFraction >= 0) baseFraction + ReadingHistory.parse(readingHistory).sumOf { it.fraction } else if (pages > 0) progress.toDouble()/pages else 0.0
        if (bookStatus != BookStatus.READING && !(bookStatus == BookStatus.READ && recordedFraction >= 1.0-1e-9 && pagesOn(device,day)>0)) return false
        // A correction cannot erase yesterday or today's reading on another device.
        return target >= positionFor(device,day) && target >= current-pagesOn(device,day) && target != current
    }
    // Legacy progress without dated history contributes only to lifetime time, never to a particular day.
    fun lifetimeReadingTime(): ReadingTime {
        val entries = ReadingHistory.parse(readingHistory)
        val baselinePages = if (baseFraction >= 0.0) (baseFraction.coerceIn(0.0, 1.0) * pages.coerceAtLeast(0)).toInt()
            else (progress - entries.sumOf { it.pages }).coerceAtLeast(0)
        val baselineDevice = devices.firstOrNull() ?: "paper"
        return ReadingTime.from(entries) + ReadingTime(estimatedSeconds = ReadingTime.estimate(baselinePages, baselineDevice))
    }
    val bookStatus: BookStatus
        get() = BookStatus.fromKey(status)
}
