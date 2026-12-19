package com.example.data.model

import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.ToJson

data class EquippedAccessories(val items: List<String>)

class EquippedAccessoriesAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): EquippedAccessories {
        return when (reader.peek()) {
            JsonReader.Token.STRING -> {
                val single = reader.nextString().trim()
                EquippedAccessories(if (single.isNotEmpty()) listOf(single) else emptyList())
            }
            JsonReader.Token.BEGIN_ARRAY -> {
                val list = mutableListOf<String>()
                reader.beginArray()
                while (reader.hasNext()) {
                    if (reader.peek() == JsonReader.Token.STRING) {
                        val value = reader.nextString().trim()
                        if (value.isNotEmpty()) list.add(value)
                    } else {
                        reader.skipValue()
                    }
                }
                reader.endArray()
                EquippedAccessories(list)
            }
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                EquippedAccessories(emptyList())
            }
            else -> {
                reader.skipValue()
                EquippedAccessories(emptyList())
            }
        }
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: EquippedAccessories?) {
        writer.beginArray()
        value?.items?.forEach { writer.value(it) }
        writer.endArray()
    }
}

@JsonClass(generateAdapter = true)
data class BackupPetDto(
    val name: String = "Луми",
    val xp: Int = 0,
    val accessories: List<String> = emptyList(),
    val equipped: EquippedAccessories = EquippedAccessories(emptyList()),
    val pageLedger: Map<String, Int> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val speciesId: String = "lavender",
    val collection: Map<String, String> = emptyMap(),
    val archivedXp: Map<String, Int> = emptyMap(),
    val completionOwners: Map<String, String> = emptyMap(),
    val xpOverflow: Map<String, Long> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class BackupBookDto(
    val id: String,
    val title: String,
    val author: String = "",
    val pages: Int = 0,
    val paperPages: Int = 0,
    val readerPages: Int = 0,
    val phonePages: Int = 0,
    val readingHistory: String = "",
    val baseFraction: Double = -1.0,
    val progress: Int = 0,
    val status: String = BookStatus.WANT.key,
    val genre: String = "",
    val rating: Double? = null,
    val notes: String = "",
    val favorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val completionRewarded: Boolean = false,
    val coverFile: String? = null,
    val cover: String? = null,
    val shelf: String = "",
    val series: String = "",
    val isbn: String = "",
    val quotes: String = "",
    val review: String = ""
)

@JsonClass(generateAdapter = true)
data class ZipBackupPayload(
    val format: String = "booknest-backup",
    val version: Int = 5,
    val createdAt: Long = System.currentTimeMillis(),
    val books: List<BackupBookDto> = emptyList(),
    val pet: BackupPetDto? = null
)

@JsonClass(generateAdapter = true)
data class JsonExportPayload(
    val format: String = "booknest-json",
    val version: Int = 3,
    val books: List<BackupBookDto> = emptyList()
)
