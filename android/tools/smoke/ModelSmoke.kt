import com.example.data.local.*
import com.example.data.model.*
import java.text.SimpleDateFormat
import java.util.Locale
fun main() {
 var checks=0
 fun test(ok:Boolean, name:String) { check(ok) { name }; checks++;println("OK $name") }
 val old=ReadingHistory.parse("2026-11-25|paper|10|0.02|30.0").single()
 test(old.petId=="" && old.seconds==0L,"legacy five fields")
 val tagged=ReadingHistory.parse("2026-11-25|phone|100|0.05|90.0|rose").single()
 test(tagged.petId=="rose" && tagged.seconds==0L,"legacy six fields")
 val timed=tagged.copy(seconds=1800,sessionId="abc")
 test(ReadingHistory.parse(ReadingHistory.encode(listOf(old,tagged,timed)))==listOf(old,tagged,timed),"history round trip")
 test(ReadingHistory.parse("2026-11-25|paper|10|NaN|30.0").isEmpty(),"invalid fraction")
 test(ReadingHistory.parse("2026-11-25|paper|-10|0.02|30.0").isEmpty(),"negative pages")
 test(ReadingHistory.parse("2026-11-25|paper|10|0.02|NaN").isEmpty(),"invalid XP")
 test(ReadingTime.estimate(30,"paper")==3600L,"30 paper pages per hour")
 test(ReadingTime.estimate(60,"reader")==3600L,"60 reader pages per hour")
 test(ReadingTime.estimate(60,"phone")==3600L,"60 phone pages per hour")
 test(ReadingTime.estimate(1,"paper")==120L && ReadingTime.estimate(1,"phone")==60L,"individual pages")
 test(ReadingTime.estimate(-1,"paper")==0L && ReadingTime.estimate(Int.MAX_VALUE,"paper")==Int.MAX_VALUE.toLong()*120L,"safe page bounds")
 test(ReadingTime.from(listOf(timed))==ReadingTime(1800,0),"timer replaces estimate")
 test(ReadingTime.from(listOf(old,tagged,timed))==ReadingTime(1800,7200),"mixed timer and estimates")
 test(ReadingTime.from(listOf(timed.copy(seconds=0)))==ReadingTime(),"zero duration after timer correction does not become estimate")
 test(ReadingTime.from(emptyList())==ReadingTime(),"no reading means zero time")
 test(ReadingTime(0,3600).hoursLabel().startsWith("≈") && !ReadingTime(3600,0).hoursLabel().startsWith("≈"),"estimate visibly distinguished")
 val now=SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).parse("2026-11-30 12:00")!!.time
 test(ReadingInsights.streak(emptyList(),now)==ReadingInsights.Streak(0,0),"empty streak")
 test(ReadingInsights.streak(listOf("2026-11-28","2026-11-29"),now)==ReadingInsights.Streak(2,2),"yesterday preserves streak")
 test(ReadingInsights.streak(listOf("2026-11-28","2026-11-29","2026-11-30"),now)==ReadingInsights.Streak(3,3),"today extends streak")
 test(ReadingInsights.streak(listOf("2026-11-25","2026-11-26","2026-11-27","2026-11-30","2026-12-01","2026-11-31"),now)==ReadingInsights.Streak(1,3),"record and future/invalid days")
 test(ReadingInsights.monthKeys(3,now)==listOf("2026-09","2026-10","2026-11"),"month ordering")
 val first=PetState("Lumi",xp=29990)
 val rewarded=PetXpLedger.completion(first,"book",25)
 test(rewarded.xp==30000 && rewarded.xpOverflow["lavender"]==15L,"XP overflow")
 val switched=PetCatalog.hatchNext(rewarded,"rose")!!
 val corrected=PetXpLedger.completion(switched,"book",-25)
 test(corrected.archivedXp["lavender"]==29990 && corrected.xp==0,"historical completion reversal")
 test(PetXpLedger.owner(first,old.copy(petId="imported-uncredited"))==null,"imported reading not attributed")
 val importedBonus=first.copy(completionOwners=mapOf("b" to "imported-uncredited"))
 test(PetXpLedger.completion(importedBonus,"b",-25).xp==first.xp,"imported completion not deducted")
 println("$checks checks passed")
}
