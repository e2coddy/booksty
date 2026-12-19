package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.remote.BookstyApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun CloudBackupPanel(api: BookstyApi, account: String, onBackup: suspend () -> com.example.data.local.CloudDocument.Records,
                              onRestore: suspend (com.example.data.local.CloudDocument) -> String, onResolve: (suspend (Boolean) -> String)? = null) {
    val scope = rememberCoroutineScope()
    var copies by remember(account) { mutableStateOf(emptyList<BookstyApi.CloudCopy>()) }
    var busy by remember(account) { mutableStateOf(false) }
    var message by remember(account) { mutableStateOf("") }
    var confirmUpload by remember(account) { mutableStateOf(false) }
    val liveStatus by api.liveStatus.collectAsState()
    var resolve by remember(account) { mutableStateOf<Boolean?>(null) }
    var restore by remember(account) { mutableStateOf<BookstyApi.CloudCopy?>(null) }
    fun run(action: suspend () -> Unit) {
        if(busy) return
        busy=true; message=""
        scope.launch { try { action() } catch(e: CancellationException) { throw e }
            catch(e: Exception) { message=e.message ?: "Ошибка облачной копии" } finally { busy=false } }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Облачные копии",style=MaterialTheme.typography.titleLarge)
            Text("Личная библиотека, история, обложки и питомцы. До трёх новых облачных копий. Обложки хранятся отдельно, старые ZIP-копии сохраняются. Данные доступны только вашему аккаунту. Автоматическая синхронизация выполняется отдельно.")
            if(onResolve!=null && liveStatus.contains("Конфликт")) {
                Text("Независимые изменения объединяются автоматически. Для этого конфликта безопасное автоматическое решение не найдено. Можно выбрать источник для спорных полей (для старых конфликтов без общей версии — для спорной книги). Независимые записи сохранятся. Если опыт нельзя пересчитать, операция будет остановлена.",color=MaterialTheme.colorScheme.error)
                OutlinedButton(enabled=!busy,onClick={resolve=true},modifier=Modifier.fillMaxWidth()) { Text("Спорные поля — из облака") }
                OutlinedButton(enabled=!busy,onClick={resolve=false},modifier=Modifier.fillMaxWidth()) { Text("Спорные поля — с телефона") }
            }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(enabled=!busy,onClick={run { copies=api.listCloudCopies(account); message=if(copies.isEmpty()) "Копий пока нет" else "Список обновлён" }},modifier=Modifier.fillMaxWidth()) { Text("Показать облачные копии") }
            Button(enabled=!busy,onClick={confirmUpload=true},modifier=Modifier.fillMaxWidth()) { Text("Создать облачную копию") }
            copies.forEach { copy ->
                HorizontalDivider()
                Text(copy.createdAt.replace('T',' ').take(19)+" UTC")
                Text("Сохранённая версия библиотеки",style=MaterialTheme.typography.bodySmall)
                OutlinedButton(enabled=!busy,onClick={restore=copy},modifier=Modifier.fillMaxWidth()) { Text("Восстановить эту копию") }
            }
            if(message.isNotBlank()) Text(message)
        }
    }
    if(confirmUpload) AlertDialog(onDismissRequest={confirmUpload=false},title={Text("Сохранить в облако?")},text={Text("В Supabase будут отправлены книги, заметки, обложки, история чтения и питомцы. Сохраняются три последние копии нового формата; старые ZIP-копии остаются доступными. Продолжить?")},confirmButton={TextButton(onClick={confirmUpload=false;run { api.saveCloudCopy(account,onBackup()); copies=api.listCloudCopies(account); message="Копия сохранена" }}) { Text("Сохранить") }},dismissButton={TextButton(onClick={confirmUpload=false}) { Text("Отмена") }})
    restore?.let { copy -> AlertDialog(onDismissRequest={restore=null},title={Text("Восстановить копию?")},text={Text("Копия от ${copy.createdAt.take(10)}. Восстановление разрешено только в пустой библиотеке без накопленного опыта. Существующие данные не будут перезаписаны.")},confirmButton={TextButton(onClick={restore=null;run { val bytes=api.getCloudCopy(account,copy.id); check(api.uid==account) { "Аккаунт изменился" }; message=onRestore(bytes) }}) { Text("Восстановить") }},dismissButton={TextButton(onClick={restore=null}) { Text("Отмена") }}) }
    resolve?.let { preferCloud -> AlertDialog(onDismissRequest={resolve=null},title={Text("Объединить спорные поля?")},text={Text("Независимые книги и изменения сохранятся. Для спорных полей приоритет получит ${if(preferCloud) "облако" else "телефон"}. Перед публикацией обе версии будут сохранены в облаке. Если не удастся безопасно пересчитать XP, объединение будет остановлено.")},confirmButton={TextButton(onClick={resolve=null;run { message=checkNotNull(onResolve)(preferCloud) }}) { Text("Объединить") }},dismissButton={TextButton(onClick={resolve=null}) { Text("Отмена") }}) }

}
