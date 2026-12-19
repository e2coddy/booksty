package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class PetMood(val label: String, val symbol: String) {
    HAPPY("Радуется", "♡"), SAD("Грустит", "…"), LONELY("Скучает", "…"), CRYING("Плачет", ""), SLEEPING("Спит", "Zz"), WAITING("Ждёт тебя", "…"), SURPRISED("Удивлён", "!"), ANGRY("Возмущён", "!"), LOVED("Доволен", "♡")
}
object PetEmotions {
    fun mood(lastDay: String?, now: Long = System.currentTimeMillis()): PetMood {
        if(lastDay == null) return PetMood.HAPPY
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val date = runCatching { format.parse(lastDay) }.getOrNull() ?: return PetMood.HAPPY
        val day = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0) }
        var days = 0
        while(day.time.after(date) && days < 7) { day.add(Calendar.DAY_OF_YEAR,-1); days++ }
        return when(days) { 0 -> PetMood.HAPPY; 1 -> PetMood.SAD; 2 -> PetMood.LONELY; 3,4 -> PetMood.CRYING; 5,6 -> PetMood.SLEEPING; else -> PetMood.WAITING }
    }
    fun phrase(id: String): String = when(id) {
        "lavender" -> "Ещё одну главу?"; "rose" -> "Обнимашки!"; "phoenix" -> "Вперёд к приключениям!"; "unicorn" -> "Какое волшебство!"; "griffin" -> "Горжусь тобой!"; "ice" -> "Лёд растаял!"; "chimera" -> "Какая добыча историй!"; "kitsune" -> "Хитрая история!"; "leviathan" -> "Ныряем в сюжет!"; "wyvern" -> "Я на страже!"; "pegasus" -> "Полетели за мечтой!"; else -> "Почитаем?"
    }
}
