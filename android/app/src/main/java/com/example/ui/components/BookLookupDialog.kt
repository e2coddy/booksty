package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.example.data.remote.BookCatalog
import com.example.data.remote.CatalogLanguage
import com.example.data.remote.CatalogMatch
import com.example.data.remote.BookstyApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.googlecode.tesseract.android.TessBaseAPI
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import java.io.File


@Composable
internal fun BookLookupDialog(onDismiss: () -> Unit, onSelect: (CatalogMatch) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val api = remember(context) { BookstyApi.get(context.applicationContext) }
    // Remove the obsolete local key from upgrades; it is never transmitted.
    LaunchedEffect(context) { runCatching { java.io.File(context.noBackupFilesDir, "google_books_key").delete() } }
    val signedIn = api.uid.isNotBlank()
    var query by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(CatalogLanguage.RUSSIAN) }
    var langExpanded by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(true) }
    var google by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf(emptyList<CatalogMatch>()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var scannedSuggestion by remember { mutableStateOf("") }
    fun performSearch(term: String) {
        if (term.isBlank() || busy) return
        query=term.take(200);busy=true;notice="";results=emptyList()
        scope.launch {
            try {
                val answer=BookCatalog.search(query,language,open,google,api)
                results=answer.matches
                notice=(answer.notices+if(results.isEmpty()) listOf("Нет результатов. Попробуйте уточнить название.") else emptyList()).joinToString("\n")
            } catch(e:CancellationException) { throw e }
              catch(_:Exception) { notice="Не удалось выполнить поиск" }
            finally { busy=false }
        }
    }
    var scanMode by remember { mutableStateOf<BookPhotoMode?>(null) }
    fun handleCroppedPhoto(photo: Uri) {
        busy=true; notice="Распознаём ISBN и название только на обрезанном снимке…"
        scope.launch {
            try {
                val bitmap=withContext(Dispatchers.IO) { readScanBitmap(context,photo) }
                try {
                    val image=InputImage.fromBitmap(bitmap,0)
                    val isbn=withContext(Dispatchers.Main) {
                        kotlinx.coroutines.suspendCancellableCoroutine<String?> { cont ->
                            val scanner=BarcodeScanning.getClient()
                            scanner.process(image).addOnCompleteListener { result ->
                                val value=if(result.isSuccessful) result.result.orEmpty().mapNotNull{it.rawValue}.firstOrNull{
                                    it.filter(Char::isDigit).length in listOf(10,13)
                                } else null
                                scanner.close()
                                if(cont.isActive) cont.resume(value)
                            }
                        }
                    }
                    val suggestion=if(isbn!=null) isbn else withContext(Dispatchers.Default) { ocrScanText(context,bitmap) }
                    scannedSuggestion=suggestion; busy=false
                    if(suggestion.isNotBlank()) performSearch(suggestion)
                    else notice="На выбранном фрагменте не удалось распознать текст. Попробуй переснять или введи название вручную."
                } finally { bitmap.recycle() }
            } catch(e:CancellationException) { throw e }
              catch(e:Exception) { busy=false; notice="Ошибка сканирования: ${e.message ?: "снимок не распознан"}" }
            finally { removeBookCropCache(context, photo) }
        }
    }
    AlertDialog(onDismissRequest=onDismiss, title={Text("Поиск книги")}, text={
        Column(Modifier.fillMaxWidth().heightIn(max=500.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Поиск в открытых каталогах. Проверьте издание и количество страниц вашего формата. В каталоги отправляется только запрос поиска.",style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(query,{query=it.take(200)},enabled=!busy,label={Text("Название, автор или ISBN")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Box {
                OutlinedButton(onClick={langExpanded=true},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Язык: ${language.label}") }
                DropdownMenu(expanded=langExpanded,onDismissRequest={langExpanded=false}) {
                    CatalogLanguage.entries.forEach { option -> DropdownMenuItem(text={Text(option.label)},onClick={language=option;langExpanded=false}) }
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(open,{open=it},enabled=!busy); Text("Open Library") }
            Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(google,{google=it},enabled=!busy && signedIn); Text("Google Books") }
            if (!signedIn) Text("Для Google Books войдите в аккаунт Booksty. Open Library доступна без входа.",style=MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp), modifier=Modifier.fillMaxWidth()) {
                OutlinedButton(onClick={scanMode=BookPhotoMode.SPINE},enabled=!busy,modifier=Modifier.weight(1f)) { Text("Корешок") }
                OutlinedButton(onClick={scanMode=BookPhotoMode.COVER},enabled=!busy,modifier=Modifier.weight(1f)) { Text("Обложка / ISBN") }
            }
            if(scannedSuggestion.isNotBlank()) Text("Распознано: $scannedSuggestion",style=MaterialTheme.typography.bodySmall)
            Button(enabled=!busy && query.isNotBlank() && (open || (google && signedIn)),modifier=Modifier.fillMaxWidth(),onClick={performSearch(query)}) { Text("Найти") }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(notice.isNotBlank()) Text(notice,style=MaterialTheme.typography.bodySmall)
            results.forEach { match -> OutlinedButton(onClick={onSelect(match)},modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Text(match.title,style=MaterialTheme.typography.titleSmall)
                    if(match.author.isNotBlank()) Text(match.author,style=MaterialTheme.typography.bodySmall)
                    val details=listOfNotNull(match.year.takeIf{it.isNotBlank()},match.language.takeIf{it.isNotBlank()},match.pages.takeIf{it>0}?.let{"$it стр."},match.isbn.takeIf{it.isNotBlank()}?.let{"ISBN $it"})
                    if(details.isNotEmpty()) Text(details.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                    Text(match.sources.joinToString(" + ") + if(match.coverUrl.isNotBlank()) " · обложка" else "",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                }
            }
                match.sourceLinks.forEach { (source,url) -> TextButton(onClick={ runCatching { uriHandler.openUri(url) }.onFailure { notice="Не удалось открыть сайт каталога" } }) { Text("Открыть в $source",style=MaterialTheme.typography.labelSmall) } }
            }
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("Закрыть")}})
    scanMode?.let { mode ->
        BookPhotoScanner(mode=mode, onDismiss={scanMode=null}, onResult={ cropped ->
            scanMode=null
            handleCroppedPhoto(cropped)
        })
    }
}


// OCR stays on the device. Only the resulting search text is sent to Open Library / Google Books.
private fun readScanBitmap(context:android.content.Context,uri:Uri): Bitmap {
    val options=BitmapFactory.Options().apply { inSampleSize=1 }
    val bitmap=context.contentResolver.openInputStream(uri).use { stream ->
        requireNotNull(stream) { "Фото не найдено" }
        requireNotNull(BitmapFactory.decodeStream(stream,null,options)) { "Не удалось прочитать фото" }
    }
    val rotation=context.contentResolver.openInputStream(uri).use { stream ->
        if(stream==null) 0 else when(ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }
    if(rotation==0)return bitmap
    return Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,Matrix().apply{postRotate(rotation.toFloat())},true).also{bitmap.recycle()}
}

private fun ocrScanText(context:android.content.Context,image:Bitmap): String {
    val root=File(context.filesDir,"booksty_ocr")
    val tessdata=File(root,"tessdata").apply{mkdirs()}
    for(name in listOf("rus.traineddata","eng.traineddata")) {
        val file=File(tessdata,name)
        if(!file.exists()||file.length()==0L) {
            context.assets.open("tessdata/$name").use{input -> file.outputStream().use{output -> input.copyTo(output)}}
        }
    }
    val engine=TessBaseAPI()
    return try {
        require(engine.init(root.absolutePath,"rus+eng")) { "Не удалось загрузить модель OCR" }
        engine.setImage(image)
        engine.getUTF8Text().orEmpty().lineSequence()
            .map{it.trim()}.filter{it.length in 3..100 && it.any(Char::isLetter)}
            .take(3).joinToString(" ").take(150)
    } finally { engine.recycle() }
}
