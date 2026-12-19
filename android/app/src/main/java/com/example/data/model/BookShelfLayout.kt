package com.example.data.model

import com.example.data.local.BookEntity
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Physical shelves are kept independently of books, reading history and pet XP. */
data class ShelfSlot(val id:String, val name:String, val books:List<String>)
data class BookShelfLayout(val shelves:List<ShelfSlot>) {
    fun move(bookId:String, destination:String, before:String?=null):BookShelfLayout {
        if(shelves.none { bookId in it.books } || shelves.none { it.id==destination }) return this
        val rows=shelves.map { it.copy(books=it.books.filterNot { id -> id==bookId }) }.toMutableList()
        val index=rows.indexOfFirst { it.id==destination }
        val row=rows[index]
        val items=row.books.toMutableList()
        val position=before?.let { items.indexOf(it) }?.takeIf { it>=0 } ?: items.size
        items.add(position,bookId)
        rows[index]=row.copy(books=items)
        return copy(shelves=rows)
    }
    fun create(name:String):BookShelfLayout? {
        val value=name.trim().take(64)
        if(value.isBlank()||shelves.size>=40||shelves.any { it.name.equals(value,true) }) return null
        return copy(shelves=shelves+ShelfSlot("s"+UUID.randomUUID().toString().replace("-","").take(20),value, emptyList()))
    }
    fun rename(id:String,name:String):BookShelfLayout? {
        val value=name.trim().take(64)
        if(value.isBlank()||shelves.any { it.id!=id && it.name.equals(value,true) })return null
        return copy(shelves=shelves.map { if(it.id==id)it.copy(name=value) else it })
    }
    fun delete(id:String):BookShelfLayout? {
        if(shelves.size<2)return null
        val removed=shelves.firstOrNull { it.id==id }?:return null
        val result=shelves.filterNot { it.id==id }.toMutableList()
        val primary=result.indexOfFirst { it.id=="main" }.takeIf { it>=0 }?:0
        result[primary]=result[primary].copy(books=(result[primary].books+removed.books).distinct())
        return copy(shelves=result)
    }
    fun asJson():JSONObject = JSONObject().put("version",1).put("shelves",JSONArray().apply {
        shelves.forEach { s -> put(JSONObject().put("id",s.id).put("name",s.name).put("books",JSONArray(s.books))) }
    })
    companion object {
        fun normalize(raw:String?, books:List<BookEntity>):BookShelfLayout {
            val known=books.map { it.id }.toSet()
            val input=runCatching { JSONObject(raw ?: "").optJSONArray("shelves") }.getOrNull()
            if(input==null||input.length()==0) {
                val result=mutableListOf(ShelfSlot("main","Моя полка", emptyList()))
                books.forEach { b ->
                    val name=b.shelf.trim().take(64).ifBlank { "Моя полка" }
                    val pos=result.indexOfFirst { it.name==name }
                    val index=if(pos>=0)pos else {
                        val sid="legacy-"+name.fold(2166136261L){h,c -> ((h xor c.code.toLong())*16777619L) and 0xffffffffL}.toString(36)
                        result.add(ShelfSlot(sid,name, emptyList()));result.lastIndex
                    }
                    result[index]=result[index].copy(books=result[index].books+b.id)
                }
                return BookShelfLayout(result)
            }
            val result=mutableListOf<ShelfSlot>();val used=mutableSetOf<String>();val ids=mutableSetOf<String>()
            for(i in 0 until minOf(input.length(),40)) {
                val s=input.optJSONObject(i)?:continue;val id=s.optString("id");val name=s.optString("name").trim().take(64)
                val items=s.optJSONArray("books")?:continue
                if(!id.matches(Regex("[A-Za-z0-9_-]{1,48}"))||id in ids||name.isBlank())continue
                ids.add(id);val list=mutableListOf<String>()
                for(j in 0 until items.length()) {val bid=items.optString(j);if(bid in known&&used.add(bid))list.add(bid)}
                result.add(ShelfSlot(id,name,list))
            }
            if(result.isEmpty())result.add(ShelfSlot("main","Моя полка", emptyList()))
            val primary=result.indexOfFirst { it.id=="main" }.takeIf { it>=0 }?:0
            result[primary]=result[primary].copy(books=result[primary].books+books.map { it.id }.filterNot { it in used })
            return BookShelfLayout(result)
        }
    }
}
