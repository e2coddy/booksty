package com.example.data.remote

import android.content.Context
import com.example.data.local.CloudDocument
import com.example.data.local.CloudCoverCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import javax.net.ssl.HttpsURLConnection

class BookstyApi private constructor(context: Context) {
    companion object {
        @Volatile private var instance: BookstyApi? = null
        fun get(context: Context): BookstyApi = instance ?: synchronized(this) { instance ?: BookstyApi(context.applicationContext).also { instance=it } }
    }
    private val cloudCovers = CloudCoverCache(context)
    private val prefs = context.getSharedPreferences("booksty_session", Context.MODE_PRIVATE)
    private val secureStore = SecureSessionStore(prefs)
    private val notifications = context.getSharedPreferences("booksty_notifications", Context.MODE_PRIVATE)
    private val appContext = context.applicationContext
    private val preferenceMutex = Mutex()
    private val syncMeta = context.getSharedPreferences("booksty_cloud_sync_meta",Context.MODE_PRIVATE)
    fun markLibrarySynced(account:String) {
        if(account.isNotBlank() && uid==account) syncMeta.edit().putLong("last_$account",System.currentTimeMillis()).apply()
    }
    fun lastLibrarySync(account:String):String {
        val time=syncMeta.getLong("last_$account",0L)
        return if(time<=0) "" else java.text.SimpleDateFormat("dd.MM.yyyy HH:mm:ss",java.util.Locale.getDefault()).format(java.util.Date(time))
    }
    private val preferenceBaselines = context.getSharedPreferences("booksty_cloud_pref_baselines", Context.MODE_PRIVATE)
    private val shelfPreferences = context.getSharedPreferences("booksty_shelves", Context.MODE_PRIVATE)
    fun getShelfLayoutJson():String? = uid.takeIf { it.isNotBlank() }?.let { shelfPreferences.getString("layout_$it",null) }
    fun saveShelfLayoutJson(raw:String) {
        val account=uid.takeIf { it.isNotBlank() } ?:return
        val parsed=JSONObject(raw)
        require(parsed.optJSONArray("shelves")!=null && parsed.optInt("version")==1)
        shelfPreferences.edit().putString("layout_$account",parsed.toString()).apply()
        // Explicit first edit must take precedence even when no baseline was read yet.
        preferenceBaselines.edit().putString("${account}_shelves","__edited_locally__").apply()
    }
    private suspend fun localPreference(name: String): Any = when(name) {
        "goals" -> appContext.getSharedPreferences("booksty_diary",0).let { JSONObject().put("daily",it.getInt("daily_goal",30).coerceIn(1,100000)).put("annual",it.getInt("annual_goal",20).coerceIn(1,100000)) }
        "furniture" -> JSONArray(appContext.getSharedPreferences("booksty_room",0).getStringSet("furniture",setOf("rug")).orEmpty().sorted())
        "palette" -> appContext.getSharedPreferences("booksty_palette",0).getString("palette","lavender") ?: "lavender"
        "child" -> appContext.getSharedPreferences("booksty_child_mode",0).getBoolean("enabled",false)
        "shelves" -> JSONObject(shelfPreferences.getString("layout_$uid",null) ?: "{\"version\":1,\"shelves\":[{\"id\":\"main\",\"name\":\"Моя полка\",\"books\":[]}]}")
        else -> com.example.data.local.ThemePreferences(appContext).isDarkTheme.first()
    }
    private fun preferenceSignature(name: String, value: Any): String = when(name) {
        "goals" -> (value as JSONObject).let { "${it.getInt("daily")}:${it.getInt("annual")}" }
        "furniture" -> (value as JSONArray).let { arr -> (0 until arr.length()).map { arr.getString(it) }.sorted().joinToString(",") }
        else -> value.toString()
    }
    private suspend fun applyPreference(name: String, value: Any) {
        when(name) {
            "goals" -> (value as JSONObject).let { appContext.getSharedPreferences("booksty_diary",0).edit().putInt("daily_goal",it.getInt("daily")).putInt("annual_goal",it.getInt("annual")).apply() }
            "furniture" -> (value as JSONArray).let { arr -> appContext.getSharedPreferences("booksty_room",0).edit().putStringSet("furniture",(0 until arr.length()).map { arr.getString(it) }.toSet()).apply() }
            "palette" -> appContext.getSharedPreferences("booksty_palette",0).edit().putString("palette",value.toString()).apply()
            "child" -> appContext.getSharedPreferences("booksty_child_mode",0).edit().putBoolean("enabled",value as Boolean).apply()
            "shelves" -> shelfPreferences.edit().putString("layout_$uid",(value as JSONObject).toString()).apply()
            "dark" -> com.example.data.local.ThemePreferences(appContext).setDarkTheme(value as Boolean)
        }
    }
    suspend fun syncPreferences(account: String) = preferenceMutex.withLock {
        val remote = JSONObject(backupRpc("booksty_v2_prefs_get",JSONObject(),account))
        for (name in listOf("goals","furniture","palette","dark","child","shelves")) {
            check(uid==account)
            val local=localPreference(name)
            val signature=preferenceSignature(name,local)
            val key="${account}_$name"
            val previous=preferenceBaselines.getString(key,null)
            val row=remote.optJSONObject(name)
            // Avoid overwriting migrated Web shelves before the Android user first arranges them.
            if(name=="shelves" && row==null && shelfPreferences.getString("layout_$account",null)==null) continue
            if(row==null || (previous!=null && previous!=signature)) {
                // A local explicit setting change wins against the last known setting, not against a newer library revision.
                backupRpc("booksty_v2_pref_put",JSONObject().put("p_key",name).put("p_value",local).put("p_expected",row?.optLong("revision") ?: 0L),account)
                preferenceBaselines.edit().putString(key,signature).apply()
            } else {
                val value=row.get("value")
                val remoteSig=preferenceSignature(name,value)
                // Do not overwrite an edit made while a network request was running.
                if(preferenceSignature(name,localPreference(name))==signature && uid==account) {
                    if(remoteSig!=signature) applyPreference(name,value)
                    preferenceBaselines.edit().putString(key,remoteSig).apply()
                }
            }
        }
    }
    private val _syncStatus = kotlinx.coroutines.flow.MutableStateFlow("Не подключено")
    val syncStatus: kotlinx.coroutines.flow.StateFlow<String> = _syncStatus
    fun setSyncStatus(status: String) { _syncStatus.value = status }
    private val _counts = kotlinx.coroutines.flow.MutableStateFlow(listOf(0,0,0))
    val counts: kotlinx.coroutines.flow.StateFlow<List<Int>> = _counts
    private var notificationKeys = List(3) { emptySet<String>() }
    private var notificationUser = ""
    @Synchronized fun markNotificationsRead(group: Int) {
        val user = uid
        if (user.isBlank() || notificationUser != user || group !in 0..2) return
        val seen = notifications.getStringSet("seen_$user", emptySet()).orEmpty() + notificationKeys[group]
        notifications.edit().putStringSet("seen_$user", seen).apply()
        _counts.value = notificationKeys.map { (it - seen).size }
    }
    fun markInboxRead() = markNotificationsRead(2)
    @Synchronized private fun updateNotificationKeys(user: String, groups: List<Set<String>>) {
        if (uid != user) return
        val seen = notifications.getStringSet("seen_$user", emptySet()).orEmpty()
        // Forget removed events so a new request or reaction with the same key can notify again.
        val activeSeen = seen.intersect(groups.flatten().toSet())
        notifications.edit().putStringSet("seen_$user", activeSeen).apply()
        notificationUser = user
        notificationKeys = groups
        _counts.value = groups.map { (it - activeSeen).size }
    }
    private val networkSlots = Semaphore(4)
    private val notificationLock = Mutex()
    private var notificationCacheUser = ""
    private var notificationTime = 0L
    private var notificationOwned = emptySet<String>()
    suspend fun batchRows(queries: Map<String,String>): Map<String,List<JSONObject>> = coroutineScope {
        queries.mapValues { (table,query) -> async { rows(table,query) } }.mapValues { it.value.await() }
    }
    suspend fun refreshNotifications(force:Boolean=false): Set<String> = notificationLock.withLock {
        val user = uid
        if (user.isBlank()) { _counts.value = listOf(0,0,0); notificationCacheUser=""; return@withLock emptySet() }
        if(!force && notificationCacheUser==user && android.os.SystemClock.elapsedRealtime()-notificationTime<12000) return@withLock notificationOwned
        val data=notificationSnapshot() ?: batchRows(mapOf("friendships" to "select=requester,recipient,status", "marathon_members" to "select=marathon_id,user_id,status&user_id=eq.$user", "gifts" to "select=id&recipient=eq.$user", "pet_reactions" to "select=sender,reaction&recipient=eq.$user", "user_accessories" to "select=accessory&user_id=eq.$user"))
        val links=data.getValue("friendships"); val members=data.getValue("marathon_members"); val gifts=data.getValue("gifts"); val reactions=data.getValue("pet_reactions")
        val keys = (gifts.map { "g:"+it.optString("id") } + reactions.map { "p:"+it.optString("sender")+":"+it.optString("reaction") } + links.filter { it.optString("requester")==user && it.optString("status")=="accepted" }.map { "f:"+it.optString("recipient") }).toSet()
        val owned = data.getValue("user_accessories").map { it.optString("accessory") }.toSet()
        if(uid != user) return@withLock emptySet()
        val requests = links.filter { it.optString("recipient")==user && it.optString("status")=="pending" }.map { "q:"+it.optString("requester") }.toSet()
        val invitations = members.filter { it.optString("user_id")==user && it.optString("status")=="pending" }.map { "m:"+it.optString("marathon_id") }.toSet()
        try {
            val localSeen=notifications.getStringSet("seen_$user",emptySet()).orEmpty()
            val serverSeen=JSONArray(backupRpc("booksty_v2_seen_merge",JSONObject().put("p_seen",JSONArray(localSeen.toList())),user))
            if(uid==user) synchronized(this@BookstyApi) {
                val merged=(0 until serverSeen.length()).map { serverSeen.getString(it) }.toSet()+notifications.getStringSet("seen_$user",emptySet()).orEmpty()
                notifications.edit().putStringSet("seen_$user",merged).apply()
            }
        } catch(e:kotlinx.coroutines.CancellationException) { throw e } catch(_:Exception) { }
        updateNotificationKeys(user, listOf(requests, invitations, keys))
        notificationCacheUser=user; notificationTime=android.os.SystemClock.elapsedRealtime(); notificationOwned=owned
        owned
    }
    private suspend fun notificationSnapshot():Map<String,List<JSONObject>>? = networkSlots.withPermit { withContext(Dispatchers.IO) {
        ensureSession()
        val raw=try { request("/rest/v1/rpc/booksty_notification_snapshot", "POST", JSONObject()) } catch(e:IllegalStateException) {
            // Compatibility with servers that have not yet applied migration 05.
            if(e.message?.startsWith("HTTP 404:")==true) return@withContext null else throw e
        }
        val obj=JSONObject(raw)
        listOf("friendships","marathon_members","gifts","recommendations","pet_reactions","user_accessories").associateWith { table -> val a=obj.getJSONArray(table); List(a.length()) { a.getJSONObject(it) } }
    } }
    private val base = "https://vcxaqzdijuuyyufyircq.supabase.co"
    private val key = "sb_publishable_kI5gvyK0taJ5qARGSyXbPQ_qlchUh-f"
    @Volatile var uid: String = prefs.getString("uid", "") ?: ""; private set
    @Volatile private var token = ""
    @Volatile private var expiresAt = 0L
    private fun request(path: String, method: String, body: JSONObject? = null, auth: Boolean = true, prefer: String = "return=minimal", bearer: String = token): String {
        val c = URL(base + path).openConnection() as HttpsURLConnection
        try {
            c.requestMethod = method; c.connectTimeout = 15000; c.readTimeout = if(path.contains("/rpc/booksty_v3_")) 60000 else 15000
            c.setRequestProperty("apikey", key)
            if (auth) c.setRequestProperty("Authorization", "Bearer $bearer")
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Prefer", prefer)
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) } }
            val status = c.responseCode
            val text = (if (status in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) error("HTTP $status: " + runCatching { JSONObject(text).optString("message", JSONObject(text).optString("msg", "Ошибка сервера")) }.getOrDefault("Ошибка сервера"))
            return text
        } finally { c.disconnect() }
    }
    @Synchronized private fun save(s: JSONObject) {
        val user = s.getJSONObject("user").getString("id")
        secureStore.save(user, s.getString("refresh_token"))
        token = s.getString("access_token")
        expiresAt = System.currentTimeMillis() + (s.optLong("expires_in", 3600)-60)*1000
        uid = user
    }
    suspend fun login(email: String, password: String, register: Boolean) = withContext(Dispatchers.IO) { save(JSONObject(request(if(register) "/auth/v1/signup" else "/auth/v1/token?grant_type=password", "POST", JSONObject().put("email",email).put("password",password), false))) }
    suspend fun restore() = withContext(Dispatchers.IO) { val r = secureStore.read() ?: error("Войдите в аккаунт"); save(JSONObject(request("/auth/v1/token?grant_type=refresh_token", "POST", JSONObject().put("refresh_token",r), false))) }
    suspend fun logout() = withContext(Dispatchers.IO) { try { if(token.isNotEmpty()) request("/auth/v1/logout", "POST") } finally { synchronized(this@BookstyApi) { prefs.edit().clear().apply(); uid=""; token=""; expiresAt=0; _counts.value=listOf(0,0,0) } } }
    @Synchronized private fun ensureSession() { if (token.isEmpty() || System.currentTimeMillis() >= expiresAt) { val r = secureStore.read() ?: error("Войдите в аккаунт"); save(JSONObject(request("/auth/v1/token?grant_type=refresh_token", "POST", JSONObject().put("refresh_token",r), false))) } }
    internal suspend fun searchGoogleBooks(query: String, language: String, account: String): JSONObject = networkSlots.withPermit { withContext(Dispatchers.IO) {
        val bearer = synchronized(this@BookstyApi) {
            check(account.isNotBlank() && uid == account) { "Войдите в аккаунт Booksty" }
            ensureSession()
            check(uid == account) { "Аккаунт изменился" }
            token
        }
        val c = URL(base + "/functions/v1/booksty-google-books").openConnection() as HttpsURLConnection
        try {
            c.requestMethod = "POST"; c.instanceFollowRedirects = false
            c.connectTimeout = 15000; c.readTimeout = 20000
            c.setRequestProperty("apikey", key)
            c.setRequestProperty("Authorization", "Bearer $bearer")
            c.setRequestProperty("Content-Type", "application/json")
            c.doOutput = true
            val body = JSONObject().put("query", query).put("language", language)
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = c.responseCode
            if (status !in 200..299) throw GoogleBooksHttpError(status)
            val raw = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
                var n = input.read(buffer)
                while (n != -1) { check(out.size() + n <= 2*1024*1024); out.write(buffer,0,n); n = input.read(buffer) }
                out.toByteArray()
            }
            check(uid == account) { "Аккаунт изменился" }
            JSONObject(String(raw, Charsets.UTF_8))
        } finally { c.disconnect() }
    } }
    data class CloudCopy(val id: String, val createdAt: String, val encodedSize: Int)
    private suspend fun backupRpc(name: String, body: JSONObject, account: String): String = withContext(Dispatchers.IO) {
        // Capture the bearer with its owner, then never use a new account's token for this request.
        val bearer = synchronized(this@BookstyApi) { ensureSession(); check(account.isNotBlank() && uid == account) { "Аккаунт изменился" }; token }
        val result = request("/rest/v1/rpc/$name", "POST", body, prefer="return=representation", bearer=bearer)
        check(uid == account) { "Аккаунт изменился" }
        result
    }
    private val _liveStatus = kotlinx.coroutines.flow.MutableStateFlow("Веб-синхронизация: ожидание")
    val liveStatus: kotlinx.coroutines.flow.StateFlow<String> = _liveStatus
    fun setLiveStatus(value: String) { _liveStatus.value = value }
    suspend fun liveInfo(account: String): JSONObject = JSONObject(backupRpc("booksty_v3_info", JSONObject(), account))
    data class CloudLive(val revision: Long, val digest: String, val document: CloudDocument)
    private fun coverBearer(account: String): String = synchronized(this@BookstyApi) {
        ensureSession(); check(account.isNotBlank() && uid==account) { "Аккаунт изменился" }; token
    }
    private fun coverConnection(account: String, name: String, method: String): HttpsURLConnection {
        require(account.matches(Regex("[0-9a-fA-F-]{36}")) && CloudCoverCache.valid(name))
        val bearer=coverBearer(account)
        val endpoint=if(method=="GET") "/storage/v1/object/authenticated/" else "/storage/v1/object/"
        return (URL(base+endpoint+"booksty-covers-v3/$account/$name").openConnection() as HttpsURLConnection).apply {
            requestMethod=method; instanceFollowRedirects=false; connectTimeout=20000; readTimeout=90000
            setRequestProperty("apikey",key);setRequestProperty("Authorization","Bearer $bearer")
        }
    }
    private fun downloadCover(account:String,name:String,verifyExisting:Boolean=false) {
        if(!verifyExisting && cloudCovers.has(name)) return
        val c=coverConnection(account,name,"GET")
        try {
            check(c.responseCode in 200..299) { "Не удалось загрузить обложку (HTTP ${c.responseCode})" }
            check(c.contentLengthLong<=CloudCoverCache.MAX_IMAGE) { "Отдельная обложка превышает 25 МБ" }
            c.inputStream.use { cloudCovers.store(it,name,name) }
            check(uid==account) { "Аккаунт изменился" }
        } finally { c.disconnect() }
    }
    private fun uploadCover(account:String,name:String) {
        val file=cloudCovers.file(name)
        check(cloudCovers.has(name)) { "Не найдена локальная обложка" }
        val c=coverConnection(account,name,"POST")
        try {
            c.setRequestProperty("Content-Type",CloudCoverCache.mime(name));c.setRequestProperty("x-upsert","false")
            c.doOutput=true;c.setFixedLengthStreamingMode(file.length())
            file.inputStream().use { input -> c.outputStream.use { output -> input.copyTo(output) } }
            val status=c.responseCode
            if(status==400||status==409) downloadCover(account,name,true) // concurrent upload: verify existing immutable object
            else check(status in 200..299) { "Не удалось отправить обложку (HTTP $status)" }
            check(uid==account) { "Аккаунт изменился" }
        } finally { c.disconnect() }
    }
    private suspend fun uploadDocument(account:String, document:CloudDocument.Records): JSONObject {
        val refs=CloudCoverCache.references(document.json)
        // Request only missing content hashes; never send images with an ordinary progress edit.
        for(batch in refs.chunked(250)) {
            val missing=JSONArray(backupRpc("booksty_v3_missing_covers",JSONObject().put("p_objects",JSONArray(batch)),account))
            withContext(Dispatchers.IO) { for(i in 0 until missing.length()) {
                val name=missing.getString(i);check(name in batch) { "Некорректный ответ хранилища" };uploadCover(account,name)
            } }
        }
        return JSONObject(document.json)
    }
    private suspend fun decodeDocument(account:String,obj:JSONObject):CloudDocument {
        val state=obj.optJSONObject("state")
        if(state!=null) {
            val json=state.toString()
            check(json.toByteArray(Charsets.UTF_8).size<=16777216) { "Метаданные библиотеки слишком большие" }
            withContext(Dispatchers.IO) { for(name in CloudCoverCache.references(json)) downloadCover(account,name) }
            return CloudDocument.Records(json)
        }
        val encoded=obj.optString("payload", "").takeUnless { it=="null" }.orEmpty()
        check(encoded.length in 1..8388608) { "Старая облачная копия недоступна" }
        return CloudDocument.LegacyZip(android.util.Base64.decode(encoded,android.util.Base64.NO_WRAP))
    }
    suspend fun getLive(account: String): CloudLive {
        val obj=JSONObject(backupRpc("booksty_v3_get",JSONObject(),account))
        return CloudLive(obj.getLong("revision"),obj.getString("digest"),decodeDocument(account,obj))
    }
    suspend fun getPreviousLive(account: String, expectedRevision: Long): CloudDocument? {
        val raw=backupRpc("booksty_v3_previous_get",JSONObject(),account)
        if(raw.isBlank() || raw.trim()=="null") return null
        val obj=JSONObject(raw)
        if(obj.optLong("revision",-1)!=expectedRevision) return null
        return decodeDocument(account,obj)
    }
    suspend fun publishLive(account: String, writer: String, revision: Long, snapshot: com.example.data.repository.BooknestRepository.LiveSnapshot): Long {
        val state=uploadDocument(account,checkNotNull(snapshot.document) { "Нет данных для отправки" })
        val books=snapshot.books.filter { !it.deleted }
        val pet=snapshot.pet
        val pages=books.sumOf { b -> if(b.baseFraction>=0) com.example.data.local.ReadingHistory.parse(b.readingHistory).sumOf { it.pages }.toLong()+(b.baseFraction*b.pages).toLong() else b.progress.toLong() }
        val totalXp=pet.xp.toLong()+pet.collection.keys.sumOf { (pet.archivedXp[it] ?: com.example.data.model.PetCatalog.MAX_XP).toLong() }+pet.xpOverflow.values.sum()
        val collection=JSONArray().apply { pet.collection.forEach { (id,name) -> put(JSONObject().put("species_id",id).put("name",name).put("xp",pet.archivedXp[id] ?: com.example.data.model.PetCatalog.MAX_XP)) } }
        val current=JSONArray().apply { books.filter { it.status=="reading" }.forEach { b -> put(JSONObject().put("title",b.title).put("author",b.author).put("pages",b.pages).put("progress",b.progress)) } }
        val summary=JSONObject().put("pages",pages).put("books",books.count { it.status=="read" }).put("reading_seconds",books.sumOf { it.lifetimeReadingTime().totalSeconds }).put("total_xp",totalXp)
            .put("pet",JSONObject().put("species_id",pet.speciesId).put("name",pet.name).put("xp",pet.xp).put("equipped",JSONArray(pet.equipped))).put("collection",collection).put("reading",current)
        return backupRpc("booksty_v3_android_commit",JSONObject().put("p_writer",writer).put("p_expected",revision).put("p_digest",snapshot.digest)
            .put("p_state",state).put("p_summary",summary),account).trim().toLong()
    }
    suspend fun saveConflictCopy(account: String, revision: Long, local: CloudDocument.Records) {
        val state=uploadDocument(account,local)
        check(backupRpc("booksty_v3_conflict_save",JSONObject().put("p_expected",revision).put("p_local",state),account).trim()=="true") { "Не удалось сохранить обе версии" }
    }
    suspend fun listCloudCopies(account: String): List<CloudCopy> {
        val rows = JSONArray(backupRpc("booksty_v3_backup_list",JSONObject(),account))
        return List(rows.length()) { i -> rows.getJSONObject(i).let { CloudCopy(it.getString("id"),it.getString("created_at"),it.getInt("encoded_size")) } }
    }
    suspend fun saveCloudCopy(account: String, document: CloudDocument.Records) {
        backupRpc("booksty_v3_backup_save",JSONObject().put("p_state",uploadDocument(account,document)),account)
    }
    suspend fun getCloudCopy(account: String, id: String): CloudDocument {
        val raw=backupRpc("booksty_v3_backup_get",JSONObject().put("p_backup",id),account)
        check(raw.isNotBlank() && raw.trim()!="null") { "Копия недоступна" }
        return decodeDocument(account,JSONObject(raw))
    }
    /** Friend visit: the database returns only consented, sanitized metadata. */
    suspend fun friendShelves(friendId:String): JSONObject {
        require(friendId.matches(Regex("[0-9a-fA-F-]{36}")))
        val account=uid
        return JSONObject(backupRpc("booksty_friend_shelves_media",JSONObject().put("p_friend",friendId),account))
    }
    /** Friend's cover is downloaded only when the owner consented to bookshelf visits.
     *  Immutable images are integrity checked and cached as ephemeral thumbnails.
     *  They are never added to the viewer's library or cloud backup. */
    suspend fun ensureFriendCoverFile(friendId:String,objectName:String):java.io.File = withContext(Dispatchers.IO) {
        require(friendId.matches(Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))) { "Некорректный владелец обложки" }
        require(CloudCoverCache.valid(objectName)) { "Некорректный идентификатор обложки" }
        val account=uid;val bearer=coverBearer(account)
        val dir=java.io.File(appContext.cacheDir,"booksty_friend_cover_thumbnails").apply{mkdirs()}
        val file=java.io.File(dir,"${friendId}_${objectName}.thumb.jpg")
        if(file.isFile && file.length() in 1L..1048576L)return@withContext file
        val connection=(URL(base+"/storage/v1/object/authenticated/booksty-covers-v3/$friendId/$objectName")
            .openConnection() as HttpsURLConnection).apply {
            requestMethod="GET";instanceFollowRedirects=false;connectTimeout=15000;readTimeout=60000
            setRequestProperty("apikey",key);setRequestProperty("Authorization","Bearer $bearer")
        }
        try {
            check(connection.responseCode in 200..299) { "Обложка друга недоступна (HTTP ${connection.responseCode})" }
            check(connection.contentLengthLong<=CloudCoverCache.MAX_IMAGE) { "Обложка друга слишком большая" }
            check(connection.contentType?.startsWith("image/")==true) { "Неверный тип файла обложки" }
            val digest=java.security.MessageDigest.getInstance("SHA-256")
            val temporary=java.io.File.createTempFile("friend-cover", ".tmp", dir)
            try {
                connection.inputStream.use { input ->temporary.outputStream().use { output ->
                    val buffer=ByteArray(32768);var size=0L
                    while(true){val n=input.read(buffer);if(n<0)break;if(n==0)continue
                        size+=n;check(size<=CloudCoverCache.MAX_IMAGE) { "Обложка друга слишком большая" }
                        digest.update(buffer,0,n);output.write(buffer,0,n)
                    }
                    check(size>0) { "Обложка друга пуста" }
                } }
                val sha=digest.digest().joinToString(""){ "%02x".format(it.toInt() and 255) }
                check(sha==objectName.substringBefore('.')) { "Ошибка проверки обложки друга" }
                check(uid==account) { "Аккаунт изменился" }
                // Keep only a tiny, display-sized JPEG. Never persist the private
                // full-resolution original in another account's book collection.
                val bounds=android.graphics.BitmapFactory.Options().apply {inJustDecodeBounds=true}
                android.graphics.BitmapFactory.decodeFile(temporary.absolutePath,bounds)
                check(bounds.outWidth>0 && bounds.outHeight>0) { "Не удалось прочитать обложку" }
                var sample=1
                while(maxOf(bounds.outWidth,bounds.outHeight)/sample>640)sample*=2
                val bitmap=android.graphics.BitmapFactory.decodeFile(temporary.absolutePath,
                    android.graphics.BitmapFactory.Options().apply {inSampleSize=sample})
                    ?:error("Не удалось обработать обложку")
                val thumbnail=java.io.File.createTempFile("friend-thumbnail", ".jpg", dir)
                try {
                    thumbnail.outputStream().use { out ->
                        check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,78,out)) { "Не удалось уменьшить обложку" }
                    }
                    check(uid==account) { "Аккаунт изменился" }
                    if(file.exists())file.delete()
                    check(thumbnail.renameTo(file)) { "Не удалось сохранить миниатюру" }
                }finally{bitmap.recycle();thumbnail.delete()}
                file
            }finally{temporary.delete()}
        }finally{connection.disconnect()}
    }

    private val friendSpineTransfers = appContext.getSharedPreferences("booksty_friend_spine_transfers", Context.MODE_PRIVATE)
    private val friendSpineTransferMutex = Mutex()
    private val uuidLower = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
    private val spinePathRegex = Regex("[0-9a-f-]{36}/[0-9a-f-]{36}/[0-9a-f-]{36}\\.jpg")

    /** Strictly server-authorized owner opt-in, independent from visiting a friend's shelves. */
    suspend fun friendMediaForCopy(friendId: String, sourceBookId: String): JSONObject {
        require(uuidLower.matches(friendId) && uuidLower.matches(sourceBookId))
        val account=uid
        require(account.isNotBlank() && account!=friendId)
        return JSONObject(backupRpc("booksty_friend_media_for_copy",
            JSONObject().put("p_friend",friendId).put("p_book_id",sourceBookId),account))
    }

    /** Download the ORIGINAL bytes, not the small thumbnail used by shelf browsing.
     * Content hash and authenticated Storage RLS must both match. */
    suspend fun friendCoverForCopy(friendId: String, objectName: String): java.io.File = withContext(Dispatchers.IO) {
        require(uuidLower.matches(friendId) && CloudCoverCache.valid(objectName))
        val account=uid
        val bearer=coverBearer(account)
        if(cloudCovers.has(objectName)) return@withContext cloudCovers.file(objectName)
        val c=(URL(base+"/storage/v1/object/authenticated/booksty-covers-v3/$friendId/$objectName")
            .openConnection() as HttpsURLConnection).apply {
            requestMethod="GET";instanceFollowRedirects=false;connectTimeout=20000;readTimeout=60000
            setRequestProperty("apikey",key);setRequestProperty("Authorization","Bearer $bearer")
        }
        try {
            check(c.responseCode in 200..299) { "\u0414\u0440\u0443\u0433 \u043d\u0435 \u0440\u0430\u0437\u0440\u0435\u0448\u0438\u043b \u043a\u043e\u043f\u0438\u0440\u043e\u0432\u0430\u043d\u0438\u0435 \u043e\u0431\u043b\u043e\u0436\u043a\u0438 (HTTP ${c.responseCode})" }
            check(c.contentLengthLong<=CloudCoverCache.MAX_IMAGE) { "\u0424\u043e\u0442\u043e\u0433\u0440\u0430\u0444\u0438\u044f \u0441\u043b\u0438\u0448\u043a\u043e\u043c \u0431\u043e\u043b\u044c\u0448\u0430\u044f" }
            c.inputStream.use { cloudCovers.store(it,objectName,objectName) }
            check(uid==account) { "\u0410\u043a\u043a\u0430\u0443\u043d\u0442 \u0438\u0437\u043c\u0435\u043d\u0438\u043b\u0441\u044f" }
            cloudCovers.file(objectName)
        } finally { c.disconnect() }
    }

    /** Persist the association before network transfer: a lost connection cannot lose a stolen spine. */
    suspend fun stageFriendSpine(account: String, targetBookId: String, friendId: String, sourceBookId: String, path: String) = friendSpineTransferMutex.withLock {
        require(uid==account && uuidLower.matches(account) && uuidLower.matches(targetBookId))
        require(uuidLower.matches(friendId) && uuidLower.matches(sourceBookId) &&
            com.example.data.model.FriendMediaPaths.sourceBelongsTo(path,friendId,sourceBookId))
        val json=runCatching { JSONObject(friendSpineTransfers.getString(account,"{}") ?: "{}") }.getOrElse { JSONObject() }
        json.put(targetBookId,JSONObject().put("friend",friendId).put("source",sourceBookId).put("spine",path))
        check(friendSpineTransfers.edit().putString(account,json.toString()).commit()) { "Could not persist pending spine copy" }
    }

    private fun readAuthorizedSpine(account: String, path: String): ByteArray {
        require(spinePathRegex.matches(path))
        val bearer=coverBearer(account)
        val c=URL(base+"/storage/v1/object/authenticated/booksty-spines/$path").openConnection() as HttpsURLConnection
        try {
            c.requestMethod="GET";c.instanceFollowRedirects=false;c.connectTimeout=15000;c.readTimeout=30000
            c.setRequestProperty("apikey",key);c.setRequestProperty("Authorization","Bearer $bearer")
            check(c.responseCode in 200..299) { "Spine image unavailable (HTTP ${c.responseCode})" }
            check(c.contentType?.startsWith("image/jpeg")==true) { "Invalid spine MIME type" }
            check(c.contentLengthLong<=4194304L) { "Spine is larger than 4 MB" }
            val bytes=java.io.ByteArrayOutputStream().use { out ->
                c.inputStream.use { input ->
                    val buffer=ByteArray(8192)
                    while(true) { val n=input.read(buffer);if(n<0)break;if(n==0)continue
                        check(out.size()+n<=4194304) { "Spine is larger than 4 MB" }
                        out.write(buffer,0,n)
                    }
                }
                out.toByteArray()
            }
            check(bytes.size>=4 && bytes[0]==0xff.toByte() && bytes[1]==0xd8.toByte()) { "Not a JPEG spine" }
            check(uid==account) { "Account changed" }
            return bytes
        } finally { c.disconnect() }
    }

    // Called only inside the IO dispatcher by processFriendSpines. Kept suspend for safe RPC use.
    private suspend fun copySpineWithRegistration(account:String, friendId:String,sourceId:String,
        sourcePath:String,targetBookId:String) {
        require(com.example.data.model.FriendMediaPaths.sourceBelongsTo(sourcePath,friendId,sourceId))
        val jpg=withContext(Dispatchers.IO) { readAuthorizedSpine(account,sourcePath) }
        val targetPath=com.example.data.model.FriendMediaPaths.copyDestination(account,targetBookId,sourcePath)
        withContext(Dispatchers.IO) {
            val bearer=coverBearer(account)
            val c=URL(base+"/storage/v1/object/booksty-spines/$targetPath").openConnection() as HttpsURLConnection
            try {
                c.requestMethod="POST";c.instanceFollowRedirects=false;c.connectTimeout=15000;c.readTimeout=30000
                c.setRequestProperty("apikey",key);c.setRequestProperty("Authorization","Bearer $bearer")
                c.setRequestProperty("Content-Type","image/jpeg");c.setRequestProperty("x-upsert","false")
                c.doOutput=true;c.setFixedLengthStreamingMode(jpg.size)
                c.outputStream.use { it.write(jpg) }
                val status=c.responseCode
                // A previous attempt may have uploaded successfully but failed to register.
                // Before registration, SELECT RLS intentionally blocks GET of an unreferenced
                // spine; therefore handle an idempotent 409, register, THEN verify the bytes.
                check(status in 200..299 || status==400 || status==409) { "Spine upload failed (HTTP $status)" }
                check(uid==account) { "Account changed" }
            } finally {c.disconnect()}
        }
        backupRpc("booksty_spine_register",JSONObject().put("p_book_id",targetBookId).put("p_object_name",targetPath),account)
        withContext(Dispatchers.IO) {
            val stored=readAuthorizedSpine(account,targetPath)
            check(java.security.MessageDigest.isEqual(stored,jpg)) { "Copied spine bytes differ from the source" }
            spineCacheFile(targetPath).writeBytes(jpg)
        }
        shelfPreferences.edit().putLong("spine_refresh_$account",System.currentTimeMillis()).apply()
    }

    /** Retry outstanding copies after each successful cloud commit. Returns (copied,pending). */
    suspend fun finishPendingFriendSpines(account:String):Pair<Int,Int> {
        if(account.isBlank() || uid!=account) return 0 to 0
        return friendSpineTransferMutex.withLock {
            val state=runCatching { JSONObject(friendSpineTransfers.getString(account,"{}") ?: "{}") }.getOrElse { JSONObject() }
            var transferred=0
            val activeSpines=runCatching { mySpines() }.getOrElse { emptyMap() }
            for(target in state.keys().asSequence().toList()) {
                if(uid!=account) break
                val item=state.optJSONObject(target) ?: continue
                val friend=item.optString("friend");val source=item.optString("source");val path=item.optString("spine")
                try {
                    // A newly selected personal photo takes precedence over a delayed copy.
                    val existing=activeSpines[target]
                    val planned=com.example.data.model.FriendMediaPaths.copyDestination(account,target,path)
                    if(existing!=null && existing!=planned) {
                        state.remove(target)
                        friendSpineTransfers.edit().putString(account,state.toString()).apply()
                        continue
                    }
                    val offer=friendMediaForCopy(friend,source)
                    check(offer.optBoolean("allowed",false) && offer.optString("spineObject")==path) { "Friend has disabled photo copying" }
                    check(rows("booksty_v3_books","select=book_id&book_id=eq.$target").isNotEmpty()) { "Book has not reached the cloud yet" }
                    copySpineWithRegistration(account,friend,source,path,target)
                    state.remove(target)
                    friendSpineTransfers.edit().putString(account,state.toString()).apply()
                    transferred++
                } catch(e:kotlinx.coroutines.CancellationException) { throw e }
                  catch(_:Exception) { /* Connectivity, server propagation and owner permission can be retried. */ }
            }
            transferred to state.length()
        }
    }

    /** Prefetch own spine thumbnails, including after the first login on a NEW device.
     * The bookshelf continues to fetch remaining images on demand. */
    suspend fun prefetchOwnSpines(account:String):Int {
        if(account.isBlank() || uid!=account) return 0
        val items=mySpines().entries.take(120)
        val downloaded=coroutineScope {
            val limiter=Semaphore(3)
            items.map { (_,path) -> async {
                limiter.withPermit {
                    try { ensureSpineFile(path); 1 }
                    catch(e:kotlinx.coroutines.CancellationException) { throw e }
                    catch(_:Exception) { 0 }
                }
            } }.sumOf { it.await() }
        }
        if(downloaded>0 && uid==account) shelfPreferences.edit()
            .putLong("spine_refresh_$account",System.currentTimeMillis()).apply()
        return downloaded
    }

    suspend fun mySpines(): Map<String,String> = rows("booksty_spine_photos","select=book_id,object_name")
        .associate { it.getString("book_id") to it.getString("object_name") }

    private fun spineCacheFile(path:String):java.io.File {
        require(path.matches(Regex("[0-9a-f-]{36}/[0-9a-f-]{36}/[0-9a-f-]{36}\\.jpg"))) { "Некорректный адрес фото корешка" }
        val key=java.security.MessageDigest.getInstance("SHA-256").digest(path.toByteArray()).joinToString(""){ "%02x".format(it) }
        return java.io.File(java.io.File(appContext.cacheDir,"booksty_spines").apply{mkdirs()},"$key.jpg")
    }
    fun cachedSpineFile(path:String):java.io.File? = runCatching {spineCacheFile(path).takeIf { it.isFile && it.length() in 1L..4194304L }}.getOrNull()
    suspend fun ensureSpineFile(path:String):java.io.File = withContext(Dispatchers.IO) {
        cachedSpineFile(path)?.let {return@withContext it}
        val account=uid; val bearer=coverBearer(account); val file=spineCacheFile(path)
        val c=URL(base+"/storage/v1/object/authenticated/booksty-spines/"+path).openConnection() as HttpsURLConnection
        try {
            c.requestMethod="GET"; c.instanceFollowRedirects=false; c.connectTimeout=15000;c.readTimeout=25000
            c.setRequestProperty("apikey",key);c.setRequestProperty("Authorization","Bearer $bearer")
            check(c.responseCode in 200..299) { "Фото корешка недоступно (HTTP ${c.responseCode})" }
            check(c.contentType?.startsWith("image/jpeg")==true) { "Неверный тип файла корешка" }
            val tmp=java.io.File.createTempFile("spine", ".tmp",file.parentFile)
            try {
                c.inputStream.use { input ->tmp.outputStream().use { output ->
                    val buffer=ByteArray(8192); var size=0;while(true){val n=input.read(buffer);if(n<0)break;size+=n;check(size<=4194304){"Фото слишком большое"};output.write(buffer,0,n)}
                } }
                check(uid==account) { "Аккаунт изменился" }
                check(tmp.renameTo(file)) { "Не удалось сохранить фото локально" }
            } finally {tmp.delete()}
            file
        } finally {c.disconnect()}
    }
    suspend fun saveSpinePhoto(bookId:String,photo:android.net.Uri):String {
        val account=uid;require(account.matches(Regex("[0-9a-fA-F-]{36}"))) { "Войди в аккаунт для сохранения корешка" }
        require(bookId.matches(Regex("[0-9a-fA-F-]{36}")))
        val jpg=withContext(Dispatchers.IO){
            val bytes=appContext.contentResolver.openInputStream(photo)?.use { input ->
                val out=java.io.ByteArrayOutputStream(); val buf=ByteArray(8192)
                while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=15*1024*1024){"Фото больше 15 МБ"};out.write(buf,0,n)}
                out.toByteArray()
            } ?: error("Не удалось прочитать фотографию")
            val cfg=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true}
            android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,cfg)
            check(cfg.outWidth>0 && cfg.outHeight>0) {"Некорректное изображение"}
            var sample=1;while(maxOf(cfg.outWidth,cfg.outHeight)/sample>2200)sample*=2
            val opt=android.graphics.BitmapFactory.Options().apply{inSampleSize=sample}
            val bitmap=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,opt)?:error("Фото не открылось")
            val exif=runCatching {android.media.ExifInterface(java.io.ByteArrayInputStream(bytes)).getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,android.media.ExifInterface.ORIENTATION_NORMAL)}.getOrDefault(1)
            val degrees=when(exif){android.media.ExifInterface.ORIENTATION_ROTATE_90->90f;android.media.ExifInterface.ORIENTATION_ROTATE_180->180f;android.media.ExifInterface.ORIENTATION_ROTATE_270->270f;else->0f}
            val rotated=if(degrees!=0f) android.graphics.Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,
                android.graphics.Matrix().apply {postRotate(degrees)},true) else bitmap
            if(rotated!==bitmap)bitmap.recycle()
            try {
                // The user has already approved the exact crop in BookPhotoScanner.
                // Never center-crop a second time: this used to reintroduce a bad offset
                // and discard parts of a manually selected book spine.
                val scale=minOf(1f,900f/rotated.width,1800f/rotated.height)
                val scaled=if(scale<1f) android.graphics.Bitmap.createScaledBitmap(rotated,
                    (rotated.width*scale).toInt().coerceAtLeast(1),
                    (rotated.height*scale).toInt().coerceAtLeast(1),true) else rotated
                try {
                    java.io.ByteArrayOutputStream().use {out ->
                        check(scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,out)) {"Не удалось сжать снимок"}
                        check(out.size()<=4194304) {"Фото корешка слишком большое"}
                        out.toByteArray()
                    }
                }finally {if(scaled!==rotated)scaled.recycle()}
            }finally {rotated.recycle()}
        }
        val path="$account/$bookId/${java.util.UUID.randomUUID()}.jpg"
        withContext(Dispatchers.IO){
            val bearer=coverBearer(account)
            val c=URL(base+"/storage/v1/object/booksty-spines/"+path).openConnection() as HttpsURLConnection
            try {
                c.requestMethod="POST";c.instanceFollowRedirects=false;c.connectTimeout=15000;c.readTimeout=30000
                c.setRequestProperty("apikey",key);c.setRequestProperty("Authorization","Bearer $bearer")
                c.setRequestProperty("Content-Type","image/jpeg");c.setRequestProperty("x-upsert","false")
                c.doOutput=true;c.setFixedLengthStreamingMode(jpg.size)
                c.outputStream.use{it.write(jpg)}
                check(c.responseCode in 200..299) {"Не удалось отправить корешок (HTTP ${c.responseCode})"}
            } finally {c.disconnect()}
            check(uid==account){"Аккаунт изменился"}
        }
        backupRpc("booksty_spine_register",JSONObject().put("p_book_id",bookId).put("p_object_name",path),account)
        withContext(Dispatchers.IO){spineCacheFile(path).writeBytes(jpg)}
        shelfPreferences.edit().putLong("spine_refresh_$account",System.currentTimeMillis()).apply()
        return path
    }
    suspend fun findEmail(email: String): String = withContext(Dispatchers.IO) { ensureSession(); val a=JSONArray(request("/rest/v1/rpc/find_booksty_email", "POST", JSONObject().put("email_query",email))); a.optJSONObject(0)?.optString("id").orEmpty() }
    suspend fun rows(table: String, query: String = "select=*"): List<JSONObject> = networkSlots.withPermit { withContext(Dispatchers.IO) { ensureSession(); val user=uid; val a=JSONArray(request("/rest/v1/$table?$query", "GET")); check(uid==user) { "Аккаунт изменился" }; List(a.length()) { a.getJSONObject(it) } } }
    suspend fun write(table: String, method: String, query: String = "", body: JSONObject? = null, merge: Boolean = false) = withContext(Dispatchers.IO) { ensureSession(); request("/rest/v1/$table" + if(query.isEmpty()) "" else "?$query", method, body, prefer=if(merge) "resolution=merge-duplicates,return=minimal" else "return=minimal") }
}

internal class GoogleBooksHttpError(val status: Int) : Exception()
