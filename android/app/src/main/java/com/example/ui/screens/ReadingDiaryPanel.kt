package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.local.ReadingHistory
import com.example.data.local.ReadingTime
import com.example.ui.viewmodel.BooknestUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.floor

@Composable
internal fun ReadingDiaryPanel(state: BooknestUiState, onTimedReading:suspend (String,Int,String,String,Long,String)->Boolean) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var savingSession by remember { mutableStateOf(false) }
    var timerError by remember { mutableStateOf("") }
    val prefs=remember { context.getSharedPreferences("booksty_diary",0) }
    val entries=remember(state.allVisibleBooks) { state.allVisibleBooks.flatMap { b -> ReadingHistory.parse(b.readingHistory).map { b.title to it } } }
    var shareError by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf(ReadingHistory.today()) }
    var dateOpened by remember { mutableStateOf(false) }
    var monthOffset by remember { mutableStateOf(0) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var dailyGoal by remember { mutableStateOf(prefs.getInt("daily_goal",30).toString()) }
    var annualGoal by remember { mutableStateOf(prefs.getInt("annual_goal",20).toString()) }
    DisposableEffect(prefs) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
            if(key=="daily_goal") dailyGoal=prefs.getInt("daily_goal",30).toString()
            if(key=="annual_goal") annualGoal=prefs.getInt("annual_goal",20).toString()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    var sessionId by remember { mutableStateOf(prefs.getString("timer_id", "").orEmpty()) }
    var start by remember { mutableStateOf(prefs.getLong("timer_start",0L)) }
    var seconds by remember { mutableStateOf(prefs.getLong("timer_saved",0L)) }
    var sessionBook by remember { mutableStateOf(prefs.getString("timer_book", "").orEmpty()) }
    var bookPicker by remember { mutableStateOf(false) }
    var sessionPages by remember { mutableStateOf("") }
    var sessionDevice by remember(sessionBook) { mutableStateOf("") }
    LaunchedEffect(sessionBook,sessionDevice) { sessionPages="" }
    LaunchedEffect(start) { while(true) { now=System.currentTimeMillis(); delay(if(start>0) 1000 else 30000) } }
    val today=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(java.util.Date(now))
    val month=Calendar.getInstance().apply { timeInMillis=now; add(Calendar.MONTH,monthOffset); set(Calendar.DAY_OF_MONTH,1) }
    val monthKey=SimpleDateFormat("yyyy-MM",Locale.US).format(month.time)
    val daily=entries.groupBy { it.second.day }
    val todayPages=daily[today].orEmpty().sumOf { it.second.pages }
    val annualBooks=state.allVisibleBooks.count { it.status=="read" && it.readingHistory.isNotBlank() && ReadingHistory.parse(it.readingHistory).maxOfOrNull { e -> e.day }?.startsWith(today.take(4))==true }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("Читательский дневник",style=MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) { listOf("Календарь","Цели","Достижения","Таймер","Итоги").forEachIndexed { i,t -> FilterChip(tab==i,{tab=i},{Text(t)}) } }
            when(tab) {
                0 -> {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) { TextButton(onClick={monthOffset--;dateOpened=false}) { Text("‹") }; Text(SimpleDateFormat("LLLL yyyy",Locale("ru")).format(month.time),style=MaterialTheme.typography.titleMedium); TextButton(onClick={monthOffset++;dateOpened=false},enabled=monthOffset<0) { Text("›") } }
                    Row(Modifier.fillMaxWidth()) { listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach { Box(Modifier.weight(1f),contentAlignment=Alignment.Center) { Text(it,style=MaterialTheme.typography.labelSmall) } } }
                    val offset=(month.get(Calendar.DAY_OF_WEEK)+5)%7
                    val max=month.getActualMaximum(Calendar.DAY_OF_MONTH)
                    for(week in 0 until (offset+max+6)/7) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                        for(d in 0..6) { val day=week*7+d-offset+1
                            if(day !in 1..max) Spacer(Modifier.weight(1f).heightIn(min=44.dp)) else {
                                val key="$monthKey-${day.toString().padStart(2,'0')}"
                                val pages=daily[key].orEmpty().sumOf { it.second.pages }
                                val colors = MaterialTheme.colorScheme
                                Surface(
                                    onClick = { selected = key; dateOpened = true },
                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                    shape = MaterialTheme.shapes.small,
                                    color = when { selected == key -> colors.primary; pages > 0 -> colors.primaryContainer; else -> colors.surface },
                                    contentColor = when { selected == key -> colors.onPrimary; pages > 0 -> colors.onPrimaryContainer; else -> colors.onSurfaceVariant }
                                ) { Box(contentAlignment = Alignment.Center) { Text(day.toString(), style = MaterialTheme.typography.labelMedium) } }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CalendarLegend(MaterialTheme.colorScheme.primaryContainer, "Читали")
                        CalendarLegend(MaterialTheme.colorScheme.surface, "Нет записей")
                    }
                    if (dateOpened && selected == today) TodayReadingPanel(state, {}, showNavigation=false)
                    Text(selected,style=MaterialTheme.typography.titleMedium)
                    val records=daily[selected].orEmpty()
                    if(records.isEmpty()) Text("Нет записей за этот день") else {
                        records.groupBy { it.first to it.second.device }.forEach { (key, rows) -> Text("${key.first} · ${ReadingHistory.label(key.second)}: ${rows.sumOf { it.second.pages }} стр.") }
                        Text("Время: ${ReadingTime.from(records.map { it.second }).minutesLabel()}")
                        Text("Всего: ${records.sumOf { it.second.pages }} стр. · ${floor(records.sumOf { it.second.xp }).toInt()} XP за страницы (приблизительно)")
                    }
                }
                1 -> {
                    OutlinedTextField(dailyGoal,{dailyGoal=it.filter(Char::isDigit).take(5)},label={Text("Страниц в день")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(annualGoal,{annualGoal=it.filter(Char::isDigit).take(4)},label={Text("Книг в год")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    Button(onClick={prefs.edit().putInt("daily_goal",dailyGoal.toIntOrNull()?:30).putInt("annual_goal",annualGoal.toIntOrNull()?:20).apply()},enabled=(dailyGoal.toIntOrNull()?:0)>0 && (annualGoal.toIntOrNull()?:0)>0) { Text("Сохранить цели") }
                    GoalBar("Сегодня",todayPages,dailyGoal.toIntOrNull()?:30)
                    GoalBar("За год (по истории)",annualBooks,annualGoal.toIntOrNull()?:20)
                }
                2 -> {
                    var streak=0; val c=Calendar.getInstance().apply { timeInMillis=now }; val fmt=SimpleDateFormat("yyyy-MM-dd",Locale.US)
                    if(daily[today].isNullOrEmpty()) c.add(Calendar.DAY_OF_YEAR,-1)
                    while(!daily[fmt.format(c.time)].isNullOrEmpty()) { streak++; c.add(Calendar.DAY_OF_YEAR,-1) }
                    var best=0; var chain=0; var prev:String?=null
                    for(day in daily.keys.sorted()) { val cal=Calendar.getInstance().apply { time=fmt.parse(day) ?: java.util.Date(0); add(Calendar.DAY_OF_YEAR,-1) }; chain=if(prev==fmt.format(cal.time)) chain+1 else 1; best=maxOf(best,chain);prev=day }
                    listOf(Triple("Первая книга",state.stats.readBooks,1),Triple("Тысяча страниц",state.stats.pagesRead,1000),Triple("Неделя чтения подряд",best,7),Triple("Книжная полка",state.stats.readBooks,10),Triple("Первый выращенный питомец",state.pet.collection.size,1),Triple("Десять тысяч страниц",state.stats.pagesRead,10000),Triple("Месяц чтения подряд",best,30),Triple("Полная коллекция",state.pet.collection.size + if(state.pet.xp>=30000) 1 else 0,11)).forEachIndexed { index,(name,value,target) -> AchievementMedal(index,name,value,target) }
                    Text("Серия сейчас: $streak дн.",style=MaterialTheme.typography.bodySmall)
                }
                3 -> {
                    val total=seconds+if(start>0) ((now-start)/1000).coerceAtLeast(0) else 0
                    Text("%02d:%02d:%02d".format(total/3600,total/60%60,total%60),style=MaterialTheme.typography.headlineLarge)
                    val book=state.allVisibleBooks.firstOrNull { it.id==sessionBook }
                    Text(book?.title ?: "Книга не выбрана")
                    Box { OutlinedButton(onClick={bookPicker=true},enabled=start==0L && seconds==0L && !savingSession) { Text("Выбрать книгу") }; DropdownMenu(bookPicker,{bookPicker=false}) { state.activeReadingBooks.forEach { b -> DropdownMenuItem(text={Text(b.title)},onClick={sessionBook=b.id; prefs.edit().putString("timer_book",b.id).apply(); bookPicker=false}) } } }
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Button(enabled=!savingSession && book!=null && book.status=="reading",onClick={if(start==0L) { if(sessionId.isBlank()) sessionId=java.util.UUID.randomUUID().toString(); start=System.currentTimeMillis(); now=start } else { seconds+=((System.currentTimeMillis()-start)/1000).coerceAtLeast(0); start=0 }; prefs.edit().putLong("timer_start",start).putLong("timer_saved",seconds).putString("timer_id",sessionId).apply()}) { Text(if(start==0L) "Старт" else "Пауза") }
                        OutlinedButton(enabled=!savingSession,onClick={start=0;seconds=0;sessionId="";prefs.edit().putLong("timer_start",0).putLong("timer_saved",0).remove("timer_id").apply()}) { Text("Сбросить") }
                    }
                    if(book!=null && book.status=="reading") {
                        if(book.devices.size>1) Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { book.devices.forEach { d -> FilterChip(sessionDevice==d,{sessionDevice=d},{Text(ReadingHistory.label(d))}) } }
                        val device=if(book.devices.size==1) book.devices.first() else sessionDevice
                        val current = book.positionFor(device)
                        if (device in book.devices) Text("Последняя записанная страница: $current из ${book.totalFor(device)}")
                        OutlinedTextField(sessionPages,{sessionPages=it.filter(Char::isDigit).take(9)},label={Text("Текущая страница")},singleLine=true,modifier=Modifier.fillMaxWidth(),keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number))
                        Button(enabled=!savingSession && start==0L && total>0 && device in book.devices && (sessionPages.toIntOrNull()?:-1) in (current+1)..book.totalFor(device),onClick={
                            val pages=sessionPages.toInt(); savingSession=true; timerError=""
                            if(sessionId.isBlank()) { sessionId=java.util.UUID.randomUUID().toString();prefs.edit().putString("timer_id",sessionId).commit() }
                            val id=sessionId
                            scope.launch { try {
                                if(onTimedReading(book.id,pages,device,today,total,id)) { sessionPages="";seconds=0;sessionId="";prefs.edit().putLong("timer_saved",0).remove("timer_id").apply() }
                                else timerError="Запись не сохранена. Таймер не сброшен."
                            } finally { savingSession=false } }
                        }) { Text(if(savingSession) "Сохранение…" else "Записать чтение") }
                        if(timerError.isNotBlank()) Text(timerError,color=MaterialTheme.colorScheme.error)
                    }
                    Text("Введи страницу, до которой дочитал. В историю сохраняются прирост страниц и время сессии. Таймер необязателен: без него время рассчитывается по прочитанным страницам. Сохраняй текущую страницу здесь, не дублируя запись вручную.",style=MaterialTheme.typography.bodySmall)
                }
                4 -> {
                    for((label,prefix) in listOf("Этот месяц" to today.take(7),"Этот год" to today.take(4))) {
                        val period=entries.filter { it.second.day.startsWith(prefix) }
                        Text(label,style=MaterialTheme.typography.titleMedium)
                        Text("${period.sumOf { it.second.pages }} страниц · ${period.map { it.second.day }.distinct().size} дней чтения")
                        val periodTime=ReadingTime.from(period.map { it.second })
                        Text("Время чтения: ${periodTime.hoursLabel()}")
                        Text("${period.map { it.first }.distinct().size} книг в чтении · ${floor(period.sumOf { it.second.xp }).toInt()} XP за страницы (приблизительно)")
                        period.groupBy { it.first }.maxByOrNull { it.value.sumOf { r -> r.second.pages } }?.let { Text("Больше всего читали: ${it.key}") }
                        OutlinedButton(modifier=Modifier.fillMaxWidth(),onClick={runCatching { shareReadingCard(context,prefix,period.sumOf { it.second.pages },period.map { it.second.day }.distinct().size,period.map { it.first }.distinct().size,floor(period.sumOf { it.second.xp }).toInt(),periodTime.hoursLabel()) }.onFailure { shareError=it.message ?: "Не удалось поделиться" }}) { Text("Поделиться карточкой") }
                        HorizontalDivider()
                    }
                    if(shareError.isNotBlank()) Text(shareError,color=MaterialTheme.colorScheme.error)
                    Text("Итоги основаны на сохранённой истории, не на старом суммарном прогрессе.",style=MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
@Composable private fun GoalBar(label:String,value:Int,target:Int) {
    Text("$label · $value / $target")
    LinearProgressIndicator(progress={ (value.toFloat()/target.coerceAtLeast(1)).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
}

@Composable
private fun CalendarLegend(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Surface(modifier = Modifier.size(12.dp), shape = MaterialTheme.shapes.small, color = color) {}
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
