package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.remote.BookstyApi
import com.example.data.local.BookEntity
import com.example.data.model.BookShelfLayout
import com.example.data.model.ShelfSlot
import com.example.data.model.FriendBookOffer
import java.io.File
import com.example.data.model.PetCatalog
import com.example.ui.components.DragonPetMiniOrb
import com.example.ui.viewmodel.BooknestUiState
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import org.json.JSONArray

private fun obj(vararg pairs: Pair<String, Any>): JSONObject = JSONObject().apply { pairs.forEach { put(it.first,it.second) } }

@Composable
fun SocialScreen(uiState: BooknestUiState, onGiftSync: (Set<String>) -> Unit, onBack: () -> Unit, onProfile: () -> Unit = {}, profileOnly: Boolean = false, onStealBook: suspend (FriendBookOffer)->Unit = {}, onBackup: (suspend ()->com.example.data.local.CloudDocument.Records)? = null, onRestore: (suspend (com.example.data.local.CloudDocument)->String)? = null, onResolve: (suspend (Boolean)->String)? = null, onSyncNow: (() -> Unit)? = null) {
    val context = LocalContext.current
    val api = remember { BookstyApi.get(context) }
    val scope = rememberCoroutineScope()
    val counts by api.counts.collectAsState()
    val syncStatus by api.syncStatus.collectAsState()
    val liveStatus by api.liveStatus.collectAsState()
    var signed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    var avatar by remember { mutableStateOf("lavender") }
    var name by remember { mutableStateOf("") }; var search by remember { mutableStateOf("") }
    var profiles by remember { mutableStateOf(emptyList<JSONObject>()) }
    var links by remember { mutableStateOf(emptyList<JSONObject>()) }
    var stats by remember { mutableStateOf(emptyList<JSONObject>()) }
    var pets by remember { mutableStateOf(emptyList<JSONObject>()) }
    var collection by remember { mutableStateOf(emptyList<JSONObject>()) }
    var reactions by remember { mutableStateOf(emptyList<JSONObject>()) }
    var gifts by remember { mutableStateOf(emptyList<JSONObject>()) }
    var marathons by remember { mutableStateOf(emptyList<JSONObject>()) }
    var members by remember { mutableStateOf(emptyList<JSONObject>()) }
    var reading by remember { mutableStateOf(emptyList<JSONObject>()) }; var emailMatch by remember { mutableStateOf("") }; var inboxFilter by remember { mutableStateOf(0) }; var showReading by remember { mutableStateOf(true) }; var showShelves by remember { mutableStateOf(false) }; var showStats by remember { mutableStateOf(true) }; var showPets by remember { mutableStateOf(true) }
    var allowMediaCopy by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf("") }; var tab by remember { mutableStateOf(if(profileOnly) 0 else 1) }
    var stolenBook by remember { mutableStateOf<BookEntity?>(null) }
    var visitorData by remember { mutableStateOf<JSONObject?>(null) }
    var visitorId by remember { mutableStateOf("") }
    val visitorImages=remember { mutableStateMapOf<String,File>() }
    val visitorCovers=remember { mutableStateMapOf<String,File>() }
    var visitorMediaErrors by remember { mutableIntStateOf(0) }
    var goal by remember { mutableStateOf("1000") }
    var refreshedAt by remember { mutableStateOf(0L) }
    var invited by remember { mutableStateOf(emptySet<String>()) }; var rankBy by remember { mutableStateOf("pages") }
    suspend fun refresh() {
        val u=api.uid
        if(profileOnly) {
            val data=api.batchRows(mapOf("profiles" to "select=*&id=eq.$u", "privacy_settings" to "select=*&user_id=eq.$u"))
            profiles=data.getValue("profiles")
            profiles.firstOrNull()?.let { name=it.optString("display_name");avatar=it.optString("avatar_id","lavender") }
            data.getValue("privacy_settings").firstOrNull()?.let { showReading=it.optBoolean("show_reading",true);showShelves=it.optBoolean("show_shelves",false);allowMediaCopy=it.optBoolean("allow_shelf_media_copy",false);showStats=it.optBoolean("show_stats");showPets=it.optBoolean("show_pets") }
            refreshedAt=android.os.SystemClock.elapsedRealtime();return
        }
        val data=api.batchRows(mapOf("current_reading" to "select=*", "profiles" to "select=*", "friendships" to "select=*", "reading_stats" to "select=*", "pets" to "select=*", "pet_collection" to "select=*", "pet_reactions" to "select=*", "gifts" to "select=*", "marathons" to "select=*", "marathon_members" to "select=*", "privacy_settings" to "select=*&user_id=eq.$u"))
        reading=data.getValue("current_reading"); profiles=data.getValue("profiles"); links=data.getValue("friendships"); stats=data.getValue("reading_stats"); pets=data.getValue("pets"); collection=data.getValue("pet_collection"); reactions=data.getValue("pet_reactions"); gifts=data.getValue("gifts"); marathons=data.getValue("marathons"); members=data.getValue("marathon_members")
        onGiftSync(api.refreshNotifications(force=true))
        profiles.firstOrNull { it.optString("id")==u }?.let { name=it.optString("display_name"); avatar=it.optString("avatar_id","lavender") }
        data.getValue("privacy_settings").firstOrNull()?.let { showReading=it.optBoolean("show_reading",true); showShelves=it.optBoolean("show_shelves",false); allowMediaCopy=it.optBoolean("allow_shelf_media_copy",false); showStats=it.optBoolean("show_stats"); showPets=it.optBoolean("show_pets") }; refreshedAt=android.os.SystemClock.elapsedRealtime()
    }
    fun run(action: suspend () -> Unit) { if(busy) return; busy=true; notice=""; scope.launch { try { action(); notice="Готово" } catch(e: CancellationException) { throw e } catch(e: Exception) { notice=e.message ?: "Ошибка подключения" } finally { busy=false } } }
    LaunchedEffect(Unit) { if(api.uid.isNotEmpty()) run { signed=true; refresh() } }
    LaunchedEffect(signed, tab, selected, busy, counts) {
        if (signed && !busy && refreshedAt>0L) when (tab) {
            1 -> if (selected.isEmpty() && counts[0] > 0) api.markNotificationsRead(0)
            3 -> if (counts[1] > 0) api.markNotificationsRead(1)
            4 -> if (counts[2] > 0) api.markInboxRead()
        }
    }
    fun label(id:String)=profiles.firstOrNull { it.optString("id")==id }?.optString("display_name") ?: id
    val friends=links.filter { it.optString("status")=="accepted" }.map { if(it.optString("requester")==api.uid) it.optString("recipient") else it.optString("requester") }.toSet()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack) { Text("Назад") }
            Text(if(profileOnly) "Аккаунт" else "Друзья", Modifier.weight(1f), style=MaterialTheme.typography.headlineMedium)
            if(!profileOnly) TextButton(onClick=onProfile) { Text("Профиль") }
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth()); if(notice.isNotEmpty()) Text(notice)
        if(!signed) {
            OutlinedTextField(email,{email=it},label={Text("Email")}); OutlinedTextField(password,{password=it},label={Text("Пароль")},visualTransformation=PasswordVisualTransformation())
            Button(enabled=!busy && email.isNotBlank() && password.length>=8,onClick={run { api.login(email.trim(),password,false); password=""; signed=true; refresh() }}) { Text("Войти") }
            OutlinedButton(enabled=!busy && email.isNotBlank() && password.length>=8,onClick={run { api.login(email.trim(),password,true); password=""; signed=true; refresh() }}) { Text("Регистрация") }
            Text("Без аккаунта библиотека остаётся доступной. Восстановление пароля по почте пока не настроено.")
        } else {
            Row {
                TextButton(enabled=!busy,onClick={run { refresh() }}) { Text("Обновить") }
            if(profileOnly) TextButton(enabled=!busy,onClick={run { try { api.logout() } finally { signed=false; selected=""; tab=0 } }}) { Text("Выйти") }
            }
            if(syncStatus != liveStatus && !syncStatus.startsWith("Синхронизация:")) Text(syncStatus,style=MaterialTheme.typography.bodySmall)
            Text(liveStatus,style=MaterialTheme.typography.bodySmall)
            if(profileOnly && onSyncNow!=null) OutlinedButton(onClick=onSyncNow,modifier=Modifier.fillMaxWidth()) { Text("Синхронизировать сейчас") }
            if(profileOnly && onBackup!=null && onRestore!=null) CloudBackupPanel(api,api.uid,onBackup,onRestore,onResolve)
            Text("Прогресс синхронизируется автоматически. Облачные копии создаются отдельно.",style=MaterialTheme.typography.bodySmall)
            if(!profileOnly) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf(1 to "Друзья",4 to "Входящие",2 to "Рейтинг",3 to "Марафоны").forEach { (i,t) -> FilterChip(tab==i,{tab=i;selected=""; if(android.os.SystemClock.elapsedRealtime()-refreshedAt>15000 || i==4 && counts[2]>0 || i==3 && counts[1]>0 || i==1 && counts[0]>0) run { refresh() }}, {Text(t + when(i) { 1 -> if(counts[0]>0) " (${counts[0]})" else ""; 3 -> if(counts[1]>0) " (${counts[1]})" else ""; 4 -> if(counts[2]>0) " (${counts[2]})" else ""; else -> "" })}) }
            }
            when(tab) {
                0 -> { val bookstyId=profiles.firstOrNull { it.optString("id")==api.uid }?.optString("booksty_id").orEmpty(); Text("Booksty ID: $bookstyId"); TextButton(onClick={ val clipboard=context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Booksty ID",bookstyId)) }) { Text("Копировать ID") }; OutlinedTextField(name,{name=it},label={Text("Имя")},modifier=Modifier.fillMaxWidth()); AvatarPicker(avatar,{avatar=it}); Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(showStats,{showStats=it}); Text("Показывать статистику друзьям",Modifier.weight(1f)) }; Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(showPets,{showPets=it}); Text("Показывать питомцев друзьям",Modifier.weight(1f)) }; Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(showReading,{showReading=it}); Text("Показывать текущие книги",Modifier.weight(1f)) }; Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(showShelves,{showShelves=it}); Text("Разрешить друзьям смотреть мои полки, обложки и фото корешков",Modifier.weight(1f)) }; Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(allowMediaCopy,{allowMediaCopy=it},enabled=showShelves); Text("\u0420\u0430\u0437\u0440\u0435\u0448\u0438\u0442\u044c \u0434\u0440\u0443\u0437\u044c\u044f\u043c \u043a\u043e\u043f\u0438\u0440\u043e\u0432\u0430\u0442\u044c \u043c\u043e\u0438 \u043e\u0431\u043b\u043e\u0436\u043a\u0438 \u0438 \u043a\u043e\u0440\u0435\u0448\u043a\u0438",Modifier.weight(1f)) }; Button(enabled=!busy && name.trim().length in 1..80,onClick={run { api.write("profiles","PATCH","id=eq.${api.uid}",obj("display_name" to name.trim(),"avatar_id" to avatar)); api.write("privacy_settings","PATCH","user_id=eq.${api.uid}",obj("show_stats" to showStats,"show_pets" to showPets,"show_reading" to showReading,"show_shelves" to showShelves,"allow_shelf_media_copy" to (allowMediaCopy && showShelves))); refresh() }}) { Text("Сохранить профиль") } }
                1 -> { if(selected.isEmpty()) { OutlinedTextField(search,{search=it; emailMatch=""},label={Text("Имя, почта или Booksty ID")},modifier=Modifier.fillMaxWidth()); Button(enabled=!busy && search.contains("@"),onClick={run { emailMatch=api.findEmail(search.trim()); profiles=api.rows("profiles") }}) { Text("Найти по почте") }; profiles.filter { it.optString("id")!=api.uid && (it.optString("id") in friends || (search.isNotBlank() && (it.optString("display_name").contains(search,true)||it.optString("booksty_id")==search || (search.contains("@") && it.optString("id")==emailMatch)))) }.forEach { p -> val id=p.optString("id"); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) { Row(verticalAlignment=Alignment.CenterVertically) { AvatarIcon(p.optString("avatar_id","lavender")); Spacer(Modifier.width(8.dp)); Text(label(id),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium) }; if(id in friends) TextButton(onClick={selected=id; visitorId="";visitorData=null;visitorImages.clear();visitorCovers.clear();visitorMediaErrors=0;run { refresh() }}) { Text("Профиль друга") } else Button(enabled=!busy && links.none { it.optString("requester")==id || it.optString("recipient")==id },onClick={run { api.write("friendships","POST",body=obj("requester" to api.uid,"recipient" to id)); refresh() }}) { Text("Добавить в друзья") } } } }; links.forEach { l -> val a=l.optString("requester"); val b=l.optString("recipient"); Text(label(if(a==api.uid)b else a)+" • "+l.optString("status")); if(b==api.uid && l.optString("status")=="pending") Button(enabled=!busy,onClick={run { api.write("friendships","PATCH","requester=eq.$a&recipient=eq.$b",obj("status" to "accepted")); refresh() }}) { Text("Принять") }; TextButton(enabled=!busy,onClick={run { api.write("friendships","DELETE","requester=eq.$a&recipient=eq.$b"); refresh() }}) { Text("Удалить / отклонить") } } } else { val id=selected; TextButton(onClick={selected=""}) { Text("К друзьям") }; Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){ AvatarIcon(profiles.firstOrNull { it.optString("id")==id }?.optString("avatar_id","lavender") ?: "lavender",64); Text(label(id),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge) }; Text("Сейчас читает",style=MaterialTheme.typography.titleMedium); reading.firstOrNull { it.optString("user_id")==id }?.optJSONArray("books")?.let { a -> for(i in 0 until a.length()) { val b=a.getJSONObject(i); Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text(b.optString("title")); Text(b.optString("author")); Text("${b.optInt("progress")} / ${b.optInt("pages")} стр."); if(b.optInt("pages")>0) LinearProgressIndicator(progress={ (b.optInt("progress").toFloat()/b.optInt("pages")).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth()) } } } };
                Spacer(Modifier.height(8.dp))
                Text("🏠 В гости на книжные полки",style=MaterialTheme.typography.titleMedium)
                Text("Можно подсмотреть книгу и «стащить» её себе. У друга она останется.",style=MaterialTheme.typography.bodySmall)
                OutlinedButton(enabled=!busy,onClick={run {
                    val payload=api.friendShelves(id)
                    if(selected!=id)return@run
                    visitorData=payload;visitorId=id;visitorImages.clear();visitorCovers.clear();visitorMediaErrors=0
                    if(payload.optBoolean("allowed",false)){
                        val arr=payload.optJSONArray("shelves")?:JSONArray()
                        val photoQueue=mutableListOf<Pair<String,String>>()
                        val coverQueue=mutableListOf<Pair<String,String>>()
                        for(i in 0 until arr.length()){
                            val books=arr.optJSONObject(i)?.optJSONArray("books")?:continue
                            for(j in 0 until books.length()){
                                val b=books.optJSONObject(j)?:continue;val path=b.optString("spineObject")
                                if(path.isNotBlank())photoQueue.add(b.optString("id") to path)
                                val cover=b.optString("coverObject")
                                if(com.example.data.local.CloudCoverCache.valid(cover))coverQueue.add(b.optString("id") to cover)
                            }
                        }
                        // Paint shelves immediately, then progressively fetch the owner's
                        // real spine photographs and explicitly consented cover thumbnails.
                        // Bound concurrency and item count avoid exhausting mobile memory.
                        scope.launch {
                            val limiter=kotlinx.coroutines.sync.Semaphore(4)
                            kotlinx.coroutines.coroutineScope {
                                photoQueue.distinctBy { it.first }.take(120).forEach { (bid,path) ->
                                    launch {
                                        limiter.withPermit {
                                            val photo=try { api.ensureSpineFile(path) }
                                              catch(e:kotlinx.coroutines.CancellationException){ throw e }
                                              catch(_:Exception){ if(selected==id && visitorId==id)visitorMediaErrors++;null }
                                            if(photo!=null && selected==id && visitorId==id)visitorImages[bid]=photo
                                        }
                                    }
                                }
                                coverQueue.distinctBy { it.first }.take(120).forEach { (bid,objectName) ->
                                    launch {
                                        limiter.withPermit {
                                            val photo=try { api.ensureFriendCoverFile(id,objectName) }
                                              catch(e:kotlinx.coroutines.CancellationException){ throw e }
                                              catch(_:Exception){ if(selected==id && visitorId==id)visitorMediaErrors++;null }
                                            if(photo!=null && selected==id && visitorId==id)visitorCovers[bid]=photo
                                        }
                                    }
                                }
                            }
                        }
                    }
                }}) {Text(if(visitorId==id)"Обновить полки друга" else "Сходить в гости")}
                if(visitorId==id){
                    val visit=visitorData
                    if(visit?.optBoolean("allowed",false)!=true){
                        Text("Друг пока не разрешил просмотр полок в настройках.")
                    }else{
                        val shelves=mutableListOf<ShelfSlot>();val books=mutableListOf<BookEntity>();val seen=mutableSetOf<String>()
                        val arr=visit.optJSONArray("shelves")?:JSONArray()
                        for(i in 0 until arr.length()){
                            val sh=arr.optJSONObject(i)?:continue
                            val bb=sh.optJSONArray("books")?:JSONArray();val ids=mutableListOf<String>()
                            for(j in 0 until bb.length()){
                                val obj=bb.optJSONObject(j)?:continue;val bid=obj.optString("id");val t=obj.optString("title")
                                if(bid.isBlank()||t.isBlank()||!seen.add(bid))continue
                                books.add(BookEntity(id=bid,title=t,author=obj.optString("author"),isbn=obj.optString("isbn"),pages=obj.optInt("pages").coerceAtLeast(0)))
                                ids.add(bid)
                            }
                            shelves.add(ShelfSlot(sh.optString("id","main"),sh.optString("name","Моя полка"),ids))
                        }
                        if(shelves.isEmpty())shelves.add(ShelfSlot("main","Моя полка",emptyList()))
                        Box(Modifier.fillMaxWidth().height(430.dp)){
                            PhysicalBookcase(BookShelfLayout(shelves),books,{null},{},onOpen={stolenBook=it},
                                editable=false,spineFiles=visitorImages,coverFiles=visitorCovers)
                        }
                        if(visitorMediaErrors>0)Text("Не удалось загрузить фото ($visitorMediaErrors). Проверь миграцию 3.1.3, доступ к Storage и согласие друга.",
                            style=MaterialTheme.typography.bodySmall)

                    }
                }
                stats.firstOrNull { it.optString("user_id")==id }?.let { Text("${it.optLong("pages")} страниц • ${it.optInt("books")} книг") }; pets.firstOrNull { it.optString("user_id")==id }?.let { p -> val xp=p.optInt("xp"); val eq=p.optJSONArray("equipped") ?: JSONArray(); DragonPetMiniOrb(PetCatalog.progressForXp(xp).stage.index,List(eq.length()){eq.getString(it)},uiState.isDarkTheme,Modifier.size(140.dp),p.optString("species_id")); Text(p.optString("name")+" • $xp XP"); Row(Modifier.horizontalScroll(rememberScrollState())) { listOf("heart" to "❤️","love" to "😍","star" to "⭐","fire" to "🔥").forEach { (r,e) -> val active=reactions.any { it.optString("sender")==api.uid && it.optString("recipient")==id && it.optString("reaction")==r }; FilterChip(active,{run { if(active) api.write("pet_reactions","DELETE","sender=eq.${api.uid}&recipient=eq.$id&reaction=eq.$r") else api.write("pet_reactions","POST",body=obj("sender" to api.uid,"recipient" to id,"reaction" to r)); refresh() }},{Text(e)}) } } }; collection.filter { it.optString("user_id")==id }.forEach { p -> DragonPetMiniOrb(PetCatalog.stageForXp(p.optInt("xp",PetCatalog.MAX_XP)).index,emptyList(),uiState.isDarkTheme,Modifier.size(72.dp),p.optString("species_id")); Text(p.optString("name")+" · ${p.optInt("xp",PetCatalog.MAX_XP)} XP") }; listOf("friendship_star" to "Звезда дружбы","constellation_ribbon" to "Лента созвездий","unity_pendant" to "Кулон единства").forEach { (g,n) -> OutlinedButton(enabled=!busy && gifts.none { it.optString("sender")==api.uid && it.optString("recipient")==id && it.optString("accessory")==g },onClick={run { api.write("gifts","POST",body=obj("sender" to api.uid,"recipient" to id,"accessory" to g)); refresh() }}) { Text("Подарить: $n") } } } }
                2 -> {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        listOf("pages" to "Страницы", "books" to "Книги", "total_xp" to "XP", "reading_seconds" to "Время").forEach { (key,title) -> FilterChip(rankBy==key,{rankBy=key},{Text(title)}) }
                    }
                    if(rankBy=="total_xp" || rankBy=="reading_seconds") Text("Учитывается только опубликованная статистика. Время включает сохранённые сессии таймера и оценку по страницам.",style=MaterialTheme.typography.bodySmall)
                    stats.filter { it.optString("user_id")==api.uid || it.optString("user_id") in friends }.filter { it.has(rankBy) && !it.isNull(rankBy) }.sortedByDescending { it.optLong(rankBy) }.forEachIndexed { i,s ->
                        val value=s.optLong(rankBy);Text("${i+1}. ${label(s.optString("user_id"))}: " + if(rankBy=="reading_seconds") "${value/3600} ч ${value/60%60} мин" else value.toString())
                    }
                }
                3 -> { Text("Марафоны"); OutlinedTextField(goal,{goal=it},label={Text("Цель в страницах")}); friends.forEach { id -> Row { Checkbox(id in invited,{invited=if(it)invited+id else invited-id}); Text(label(id)) } }; Button(enabled=!busy && (goal.toIntOrNull()?:0) in 1..1000000,onClick={run { val id=java.util.UUID.randomUUID().toString(); api.write("marathons","POST",body=obj("id" to id,"owner_id" to api.uid,"title" to "Читательский марафон","goal" to goal.toInt())); api.write("marathon_members","POST",body=obj("marathon_id" to id,"user_id" to api.uid,"status" to "accepted","baseline" to (stats.firstOrNull { it.optString("user_id")==api.uid }?.optLong("pages")?:0L))); invited.forEach { u -> api.write("marathon_members","POST",body=obj("marathon_id" to id,"user_id" to u)) }; refresh() }}) { Text("Создать марафон") }; marathons.forEach { m -> val id=m.optString("id"); val mm=members.filter { it.optString("marathon_id")==id }; Text(m.optString("title")); val progress=mm.filter { it.optString("status")=="accepted" }.sumOf { x -> ((stats.firstOrNull { it.optString("user_id")==x.optString("user_id") }?.optLong("pages")?:0L)-x.optLong("baseline")).coerceAtLeast(0) }; Text("Видимый прогресс: $progress / ${m.optInt("goal")}"); if(mm.any { it.optString("user_id")==api.uid && it.optString("status")=="pending" }) Button(enabled=!busy,onClick={run { api.write("marathon_members","PATCH","marathon_id=eq.$id&user_id=eq.${api.uid}",obj("status" to "accepted","baseline" to (stats.firstOrNull { it.optString("user_id")==api.uid }?.optLong("pages")?:0L))); refresh() }}) { Text("Принять приглашение") } } }
                4 -> {
                    Text("Входящие",style=MaterialTheme.typography.headlineSmall)
                    TextButton(onClick={api.markInboxRead()}) { Text("Отметить всё прочитанным") }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) { listOf("Все","Подарки","Реакции").forEachIndexed { i,t -> FilterChip(inboxFilter==i,{inboxFilter=i},{Text(t)}) } }
                    if(inboxFilter==0 || inboxFilter==1) gifts.filter { it.optString("recipient")==api.uid }.forEach { g -> InboxCard("🎁 Подарок",giftName(g.optString("accessory")),label(g.optString("sender"))+" • "+g.optString("created_at").take(10),"Доступен в гардеробе питомца") }
                    if(inboxFilter==0 || inboxFilter==2) reactions.filter { it.optString("recipient")==api.uid }.forEach { r -> InboxCard("Реакция на питомца",mapOf("heart" to "❤️","love" to "😍","star" to "⭐","fire" to "🔥")[r.optString("reaction")].orEmpty(),label(r.optString("sender")),"") }
                }
            }
        }
    }
    stolenBook?.let { book ->
        AlertDialog(onDismissRequest={stolenBook=null},title={Text("Стащить книжку?")},
            text={Text("Добавить «${book.title}» на свою полку? У друга книга останется. Прогресс чтения не копируется.")},
            confirmButton={TextButton(onClick={
                run {
                    onStealBook(FriendBookOffer(selected,book.id,book.title,book.author,book.isbn,book.pages,label(selected)))
                    stolenBook=null
                }
            }){Text("Стащить к себе")}},
            dismissButton={TextButton(onClick={stolenBook=null}){Text("Не сейчас")}})
    }
}

private fun giftName(id:String)=mapOf("friendship_star" to "Звезда дружбы","constellation_ribbon" to "Лента созвездий","unity_pendant" to "Кулон единства")[id] ?: id
@Composable private fun InboxCard(kind:String,title:String,subtitle:String,body:String) { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) { Text(kind,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary); Text(title,style=MaterialTheme.typography.titleMedium); Text(subtitle,style=MaterialTheme.typography.bodySmall); if(body.isNotBlank()) Text(body) } } }
