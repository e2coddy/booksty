package com.example.data.local
import com.example.data.model.PetState
import kotlinx.coroutines.flow.*
import android.net.Uri
import java.io.File
class BooknestDatabase
class BookDao {
 val books=linkedMapOf<String,BookEntity>()
 fun observeVisibleBooks(): Flow<List<BookEntity>> = flowOf(books.values.filter{!it.deleted})
 suspend fun getBookById(id:String)=books[id]
 suspend fun getAllBooksIncludingDeleted()=books.values.toList()
 suspend fun upsertBook(book:BookEntity){books[book.id]=book}
 suspend fun upsertBooks(items:List<BookEntity>){items.forEach{upsertBook(it)}}
 suspend fun clearAll(){books.clear()}
}
data class AppStateEntity(val key:String,val value:String)
class AppStateDao {
 val values=mutableMapOf<String,String>()
 fun observeValue(key:String):Flow<String?> = flowOf(values[key])
 suspend fun getValue(key:String)=values[key]
 suspend fun putValue(s:AppStateEntity){values[s.key]=s.value}
}
class BackupManager {
 data class ImportedBackup(val books:List<BookEntity>,val pet:PetState?)
 var next=ImportedBackup(emptyList(),null)
 val imports=mutableMapOf<Int,ImportedBackup>()
 var current:PetState?=null
 fun serializePet(pet:PetState):String{current=pet;return "stub"}
 fun deserializePet(raw:String?)=if(raw==null)null else current
 suspend fun exportZip(uri:Uri,books:List<BookEntity>,pet:PetState){}
 suspend fun exportCloud(books:List<BookEntity>,pet:PetState)=CloudDocument.Records("stub")
 suspend fun importCloud(doc:CloudDocument)=if(doc is CloudDocument.LegacyZip) importBytes(doc.bytes) else next
 suspend fun importZip(uri:Uri)=next
 suspend fun importBytes(bytes:ByteArray)=imports[bytes.first().toInt()] ?: next
 suspend fun exportJson(uri:Uri,books:List<BookEntity>){}
}
class CoverStorageManager {
 data class SavedCover(val relativePath:String,val mimeType:String)
 private val bases=mutableMapOf<Pair<Long,String>,CloudDocument>()
 suspend fun hasCloudBase(revision:Long,digest:String)=bases.containsKey(revision to digest)
 suspend fun readCloudBase(revision:Long,digest:String)=bases[revision to digest]
 suspend fun writeCloudBase(revision:Long,digest:String,document:CloudDocument){bases[revision to digest]=document}
 suspend fun pruneCloudBases(revision:Long,digest:String){}
 fun resolveFile(path:String?):File?=null
 suspend fun copyFromUri(uri:Uri):SavedCover?=null
 suspend fun deleteCover(path:String?){}
 suspend fun writeBytes(bytes:ByteArray,ext:String)=SavedCover("test","image/jpeg")
}
class ThemePreferences { val isDarkTheme=flowOf(false);suspend fun setDarkTheme(enabled:Boolean){} }
