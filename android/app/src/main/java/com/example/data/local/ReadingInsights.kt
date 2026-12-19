package com.example.data.local

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object ReadingInsights {
    data class Streak(val current:Int,val record:Int)
    fun streak(days:Collection<String>, now:Long=System.currentTimeMillis()):Streak {
        val fmt=SimpleDateFormat("yyyy-MM-dd",Locale.US).apply { isLenient=false }
        val today=fmt.format(java.util.Date(now))
        val valid=days.filter { it.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) && it<=today && runCatching { fmt.parse(it)?.let(fmt::format)==it }.getOrDefault(false) }.toSortedSet()
        val c=Calendar.getInstance().apply { timeInMillis=now }
        if(today !in valid) c.add(Calendar.DAY_OF_YEAR,-1)
        var current=0
        while(fmt.format(c.time) in valid) { current++;c.add(Calendar.DAY_OF_YEAR,-1) }
        var best=0;var chain=0;var prev:String?=null
        valid.forEach { d -> val p=Calendar.getInstance().apply { time=fmt.parse(d)!!;add(Calendar.DAY_OF_YEAR,-1) };chain=if(prev==fmt.format(p.time)) chain+1 else 1;best=maxOf(best,chain);prev=d }
        return Streak(current,best)
    }
    fun monthKeys(count:Int, now:Long=System.currentTimeMillis()):List<String> {
        val fmt=SimpleDateFormat("yyyy-MM",Locale.US)
        return (count-1 downTo 0).map { back -> fmt.format(Calendar.getInstance().apply { timeInMillis=now;add(Calendar.MONTH,-back) }.time) }
    }
}
