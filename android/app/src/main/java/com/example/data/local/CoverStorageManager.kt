package com.example.data.local

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class CoverStorageManager(private val context: Context) {
    private val coversDir: File
        get() = File(context.filesDir, "covers").apply {
            if (!exists()) mkdirs()
        }

    data class SavedCover(
        val relativePath: String,
        val mimeType: String
    )

    suspend fun copyFromUri(uri: Uri): SavedCover? = withContext(Dispatchers.IO) {
        val mime = context.contentResolver.getType(uri)?.lowercase() ?: "image/jpeg"
        val ext = mimeToExtension(mime)
        val fileName = "${UUID.randomUUID()}.$ext"
        val destFile = File(coversDir, fileName)

        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
            true
        } ?: false

        if (!copied || !destFile.exists() || destFile.length() == 0L) {
            destFile.delete()
            return@withContext null
        }

        SavedCover(
            relativePath = "covers/$fileName",
            mimeType = mime
        )
    }

    suspend fun writeBytes(bytes: ByteArray, extHint: String = "jpg", prefix: String = "import_"): SavedCover =
        withContext(Dispatchers.IO) {
            val safeExt = extHint.lowercase().replace("jpeg", "jpg").filter { it.isLetterOrDigit() }.ifEmpty { "jpg" }
            val fileName = "${prefix}${UUID.randomUUID()}.$safeExt"
            val destFile = File(coversDir, fileName)
            destFile.writeBytes(bytes)
            val mime = when (safeExt) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                else -> "image/jpeg"
            }
            SavedCover(
                relativePath = "covers/$fileName",
                mimeType = mime
            )
        }

    suspend fun copyCloudFile(source: File, ext: String): SavedCover = withContext(Dispatchers.IO) {
        check(source.isFile && source.length() in 1..CloudCoverCache.MAX_IMAGE) { "Обложка недоступна" }
        val name="import_${UUID.randomUUID()}.${CloudCoverCache.extension(ext)}"
        val target=File(coversDir,name)
        try { source.inputStream().use { input -> target.outputStream().use { out -> input.copyTo(out) } } }
        catch(e:Exception) { target.delete(); throw e }
        SavedCover("covers/$name", CloudCoverCache.mime(name))
    }

    fun resolveFile(relativePath: String?): File? {
        if (relativePath.isNullOrBlank()) return null
        val candidate = File(context.filesDir, relativePath).canonicalFile
        val root = context.filesDir.canonicalFile
        if (!candidate.path.startsWith(root.path + File.separator)) return null
        return candidate.takeIf { it.exists() && it.isFile }
    }

    suspend fun readBytes(relativePath: String?): ByteArray? = withContext(Dispatchers.IO) {
        resolveFile(relativePath)?.readBytes()
    }

    suspend fun deleteCover(relativePath: String?) = withContext(Dispatchers.IO) {
        if (relativePath.isNullOrBlank()) return@withContext
        resolveFile(relativePath)?.delete()
    }

    // Private non-backup app storage: exact ancestor of the last acknowledged cloud revision.
    private val cloudSyncDir: File get()=File(context.noBackupFilesDir,"cloud-sync").apply { if(!exists()) mkdirs() }
    private fun cloudBaseFile(revision: Long, digest: String, ext: String): File {
        require(revision > 0 && digest.matches(Regex("[0-9a-f]{64}")))
        return File(cloudSyncDir, "cloud-base-$revision-$digest.$ext")
    }
    suspend fun hasCloudBase(revision: Long, digest: String): Boolean = withContext(Dispatchers.IO) {
        cloudBaseFile(revision,digest,"json").let { it.isFile && it.length() in 1..16777216 } ||
            cloudBaseFile(revision,digest,"zip").let { it.isFile && it.length() in 1..6291456 }
    }
    suspend fun readCloudBase(revision: Long, digest: String): CloudDocument? = withContext(Dispatchers.IO) {
        val json=cloudBaseFile(revision,digest,"json")
        if(json.isFile && json.length() in 1..16777216) CloudDocument.Records(json.readText())
        else cloudBaseFile(revision,digest,"zip").takeIf { it.isFile && it.length() in 1..6291456 }?.let { CloudDocument.LegacyZip(it.readBytes()) }
    }
    suspend fun writeCloudBase(revision: Long, digest: String, document: CloudDocument) = withContext(Dispatchers.IO) {
        val ext=if(document is CloudDocument.Records) "json" else "zip"
        val bytes=when(document) { is CloudDocument.Records -> document.json.toByteArray(Charsets.UTF_8); is CloudDocument.LegacyZip -> document.bytes }
        require(bytes.isNotEmpty() && bytes.size <= (if(ext=="json") 16777216 else 6291456))
        val target=cloudBaseFile(revision,digest,ext)
        if(!target.isFile || target.length()!=bytes.size.toLong()) {
            val temp=File.createTempFile("cloud-base-", ".tmp",cloudSyncDir)
            try {
                temp.outputStream().use { it.write(bytes); it.fd.sync() }
                check(temp.renameTo(target)) { "Не удалось сохранить общую версию библиотеки" }
            } finally { temp.delete() }
        }
        Unit
    }
    suspend fun pruneCloudBases(revision: Long,digest: String) = withContext(Dispatchers.IO) {
        val keep=setOf(cloudBaseFile(revision,digest,"json"),cloudBaseFile(revision,digest,"zip"))
        cloudSyncDir.listFiles()?.filter { it.name.startsWith("cloud-base-") && (it.name.endsWith(".zip")||it.name.endsWith(".json")) && it !in keep }
            ?.forEach { it.delete() }
        Unit
    }

    private fun mimeToExtension(mime: String): String = when {
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("gif") -> "gif"
        else -> "jpg"
    }
}
