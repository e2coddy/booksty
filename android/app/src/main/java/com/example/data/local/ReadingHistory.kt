package com.example.data.local

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReadingEntry(val day: String, val device: String, val pages: Int, val fraction: Double, val xp: Double, val petId: String = "", val seconds: Long = 0L, val sessionId: String = "")
object ReadingHistory {
    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    fun parse(raw: String): List<ReadingEntry> = raw.lineSequence().mapNotNull { line ->
        val p = line.split('|')
        if (p.size !in 5..8) null else runCatching { ReadingEntry(p[0],p[1],p[2].toInt(),p[3].toDouble(),p[4].toDouble(),p.getOrElse(5){""}, p.getOrNull(6)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L, p.getOrElse(7){""}) }.getOrNull()?.takeIf { it.pages > 0 && it.fraction.isFinite() && it.fraction >= 0 && it.xp.isFinite() && it.xp >= 0 }
    }.toList()
    fun encode(entries: List<ReadingEntry>): String = entries.joinToString("\n") { "${it.day}|${it.device}|${it.pages}|${it.fraction}|${it.xp}|${it.petId}|${it.seconds}|${it.sessionId}" }
    fun label(device: String) = when(device) { "reader" -> "Ридер"; "phone" -> "Телефон"; else -> "Бумага" }
}

/** Actual timer durations replace the estimate for that entry, never supplement it. */
data class ReadingTime(val measuredSeconds: Long = 0L, val estimatedSeconds: Long = 0L) {
    val totalSeconds: Long get() = measuredSeconds + estimatedSeconds
    val approximate: Boolean get() = estimatedSeconds > 0L
    operator fun plus(other: ReadingTime) = ReadingTime(measuredSeconds + other.measuredSeconds, estimatedSeconds + other.estimatedSeconds)
    fun minutesLabel(): String = "${if (approximate) "≈ " else ""}${totalSeconds / 60} мин"
    fun hoursLabel(): String = "${if (approximate) "≈ " else ""}${totalSeconds / 3600} ч ${totalSeconds / 60 % 60} мин"

    companion object {
        fun estimate(pages: Int, device: String): Long = pages.coerceAtLeast(0).toLong() * if (device == "reader" || device == "phone") 60L else 120L
        fun from(entries: Iterable<ReadingEntry>): ReadingTime {
            var measured = 0L
            var estimated = 0L
            entries.forEach { entry ->
                if (entry.seconds > 0L || entry.sessionId.isNotBlank()) measured += entry.seconds.coerceAtLeast(0L)
                else estimated += estimate(entry.pages, entry.device)
            }
            return ReadingTime(measured, estimated)
        }
    }
}
