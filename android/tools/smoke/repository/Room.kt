package androidx.room
annotation class Entity(val tableName:String="")
annotation class PrimaryKey
annotation class ColumnInfo(val defaultValue:String="")
annotation class Ignore
suspend fun <T> com.example.data.local.BooknestDatabase.withTransaction(block:suspend ()->T):T=block()
