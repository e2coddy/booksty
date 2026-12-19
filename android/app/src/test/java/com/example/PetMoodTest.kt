package com.example

import com.example.data.model.PetEmotions
import com.example.data.model.PetMood
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class PetMoodTest {
    @Test fun moodChangesWithCalendarDays() {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse("2026-11-30 12:00")!!.time
        val cases = mapOf("2026-11-30" to PetMood.HAPPY, "2026-11-29" to PetMood.SAD, "2026-11-28" to PetMood.LONELY, "2026-11-27" to PetMood.CRYING, "2026-11-26" to PetMood.CRYING, "2026-11-25" to PetMood.SLEEPING, "2026-11-24" to PetMood.SLEEPING, "2026-11-23" to PetMood.WAITING, "2026-12-01" to PetMood.HAPPY)
        cases.forEach { (day, expected) -> assertEquals(day, expected, PetEmotions.mood(day, now)) }
        assertEquals(PetMood.HAPPY, PetEmotions.mood(null, now))
        assertEquals(PetMood.HAPPY, PetEmotions.mood("bad", now))
    }
}
