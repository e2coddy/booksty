package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.local.ReadingHistory
import com.example.data.local.ReadingTime
import com.example.data.local.ReadingInsights
import com.example.ui.viewmodel.BooknestUiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.floor

@Composable
internal fun TodayReadingPanel(state:BooknestUiState,onStats:()->Unit, showNavigation: Boolean = true) {
    val context=LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while(true) { delay(30000);now=System.currentTimeMillis() } }
    val prefs=context.getSharedPreferences("booksty_diary",0)
    var goal by remember { mutableStateOf(prefs.getInt("daily_goal",30).coerceAtLeast(1)) }
    DisposableEffect(prefs) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,key -> if(key=="daily_goal") goal=prefs.getInt("daily_goal",30).coerceAtLeast(1) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val today=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(java.util.Date(now))
    val entries=remember(state.allVisibleBooks) { state.allVisibleBooks.flatMap { ReadingHistory.parse(it.readingHistory) } }
    val todays=entries.filter { it.day==today }; val pages=todays.sumOf { it.pages };val readingTime=ReadingTime.from(todays);val mins=readingTime.totalSeconds/60
    val streak=ReadingInsights.streak(entries.map { it.day },now)
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("Твой читательский день",style=MaterialTheme.typography.titleLarge)
        Text("$pages / $goal страниц · ${readingTime.minutesLabel()}")
        if (readingTime.approximate) Text("Время рассчитано по страницам и таймеру",style=MaterialTheme.typography.bodySmall)
        LinearProgressIndicator(progress={ (pages.toFloat()/goal).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
        Text("Серия: ${streak.current} дн. · Рекорд: ${streak.record} дн.")
        Text("Сегодня: +${floor(todays.sumOf { it.xp }).toLong()} XP за страницы",style=MaterialTheme.typography.bodyMedium)
        HorizontalDivider()
        Text("Задания на сегодня",style=MaterialTheme.typography.titleMedium)
        Text((if(pages>=goal) "✓ " else "○ ")+"Выполнить дневную цель")
        Text((if(mins>=20) "✓ " else "○ ")+"Читать 20 минут ($mins/20)")
        Text((if(pages>0) "✓ " else "○ ")+"Записать хотя бы одну страницу")
        if(showNavigation) TextButton(onClick=onStats) { Text("Календарь, цели и таймер") }
    } }
}

@Composable
internal fun ReadingAnalytics(state:BooknestUiState) {
    val entries=remember(state.allVisibleBooks) { state.allVisibleBooks.flatMap { ReadingHistory.parse(it.readingHistory) } }
    val months=ReadingInsights.monthKeys(6)
    val totals=months.map { key -> key to entries.filter { it.day.startsWith(key) }.sumOf { it.pages } }
    val max=totals.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val timed=entries.filter { it.seconds>0 };val time=timed.sumOf { it.seconds };val speed=if(time>0) (timed.sumOf { it.pages }.toDouble()*3600/time).toInt() else null
    val genres=state.allVisibleBooks.filter { it.bookStatus==com.example.data.model.BookStatus.READ }.groupingBy { it.genre.trim().ifBlank { "Не указан" } }.eachCount().entries.sortedByDescending { it.value }
    val streak=ReadingInsights.streak(entries.map { it.day })
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("Аналитика чтения",style=MaterialTheme.typography.titleLarge)
        Text("Серия: ${streak.current} дн. · Рекорд: ${streak.record} дн.")
        Text(if(speed!=null) "Средняя скорость по таймеру: $speed стр./ч (в текущих форматах)" else "Скорость появится после сохранения сессии таймера")
        Text("Страницы по месяцам",style=MaterialTheme.typography.titleMedium)
        totals.forEach { (month,pages) -> Text("$month · $pages стр.");LinearProgressIndicator(progress={ pages.toFloat()/max },modifier=Modifier.fillMaxWidth()) }
        if(genres.isNotEmpty()) { HorizontalDivider();Text("Жанры завершённых книг",style=MaterialTheme.typography.titleMedium);val n=genres.sumOf { it.value };genres.take(10).forEach { Text("${it.key} · ${it.value}");LinearProgressIndicator(progress={ it.value.toFloat()/n },modifier=Modifier.fillMaxWidth()) } }
        Text("Графики основаны на сохранённой истории. Страницы разных форматов не эквивалентны.",style=MaterialTheme.typography.bodySmall)
    } }
}
