package com.example.data.model

import com.example.data.local.BookEntity
import com.example.data.local.ReadingHistory

/** Three-way merge by stable book ID. Never guess which of two overlapping reading histories is correct. */
object CloudRecordMerge {
    data class Snapshot(val books: List<BookEntity>, val pet: PetState)
    class Conflict(message: String): IllegalStateException("Конфликт: $message")
    private fun conflict(message: String): Nothing = throw Conflict(message)
    fun merge(base:Snapshot?,local:Snapshot,remote:Snapshot,cover:(BookEntity)->String,preferCloud:Boolean?=null):Snapshot =
        Merger(preferCloud).merge(base,local,remote,cover)
    private class Merger(private val preferCloud:Boolean?) {
    private fun <T> pick(base: T, local: T, remote: T, label: String): T = when {
        local == remote -> local
        local == base -> remote
        remote == base -> local
        preferCloud != null -> if(preferCloud) remote else local
        else -> conflict(label)
    }
    private fun <K,V> map(base: Map<K,V>, local: Map<K,V>, remote: Map<K,V>, label: String): Map<K,V> =
        (base.keys + local.keys + remote.keys).mapNotNull { key ->
            pick(base[key],local[key],remote[key],label)?.let { key to it }
        }.toMap()
    private fun sets(base: List<String>, local: List<String>, remote: List<String>): List<String> =
        (base + local + remote).distinct().filter { pick(it in base,it in local,it in remote,"аксессуары") }

    private fun history(raw: String): String {
        val parsed=ReadingHistory.parse(raw)
        return if(parsed.size==raw.lineSequence().count { it.isNotBlank() }) ReadingHistory.encode(parsed) else raw
    }
    // These values jointly determine progress and rewards. Never mix them from different histories.
    private data class Reading(val pages:Int,val paper:Int,val reader:Int,val phone:Int,val progress:Int,
        val base:Double,val history:String,val status:String,val rewarded:Boolean)
    private fun reading(b:BookEntity)=Reading(b.pages,b.paperPages,b.readerPages,b.phonePages,b.progress,
        b.baseFraction,history(b.readingHistory),b.status,b.completionRewarded)
    private fun logical(b:BookEntity)=b.copy(coverPath="",coverMime="",updatedAt=0,readingHistory=history(b.readingHistory))
    private fun same(a:BookEntity,b:BookEntity,cover:(BookEntity)->String)=logical(a)==logical(b)&&cover(a)==cover(b)
    private fun mergeBook(base:BookEntity?,l:BookEntity,r:BookEntity,cover:(BookEntity)->String):BookEntity {
        if(same(l,r,cover)) return if(l.updatedAt>=r.updatedAt) l else r
        val label="книга «${l.title.take(70)}»"
        if(base==null) {
            if(preferCloud!=null && l.createdAt==r.createdAt)
                return (if(preferCloud) r else l).copy(updatedAt=maxOf(l.updatedAt,r.updatedAt)+1)
            conflict("$label: разные записи без общей версии")
        }
        if(same(l,base,cover)) return if(r.updatedAt>l.updatedAt) r else r.copy(updatedAt=l.updatedAt+1)
        if(same(r,base,cover)) return if(l.updatedAt>r.updatedAt) l else l.copy(updatedAt=r.updatedAt+1)
        if(l.deleted!=r.deleted || l.deleted || r.deleted) {
            if(preferCloud!=null) return (if(preferCloud) r else l).copy(updatedAt=maxOf(l.updatedAt,r.updatedAt)+1)
            conflict("$label: удаление и редактирование")
        }
        val rd=pick(reading(base),reading(l),reading(r),"$label: прогресс изменён на двух устройствах")
        val c=pick(cover(base),cover(l),cover(r),"$label: две разные обложки")
        val image=if(c==cover(l)) l else r
        fun <T> field(get:(BookEntity)->T,name:String)=pick(get(base),get(l),get(r),"$label: $name")
        val result=l.copy(title=field({it.title},"название"),author=field({it.author},"автор"),
            pages=rd.pages,paperPages=rd.paper,readerPages=rd.reader,phonePages=rd.phone,progress=rd.progress,
            baseFraction=rd.base,readingHistory=rd.history,status=rd.status,completionRewarded=rd.rewarded,
            genre=field({it.genre},"жанр"),rating=field({it.rating},"оценка"),notes=field({it.notes},"заметки"),
            favorite=field({it.favorite},"избранное"),createdAt=field({it.createdAt},"дата создания"),
            shelf=field({it.shelf},"полка"),series=field({it.series},"цикл"),isbn=field({it.isbn},"ISBN"),
            quotes=field({it.quotes},"цитаты"),review=field({it.review},"отзыв"),coverPath=image.coverPath,coverMime=image.coverMime)
        return when { same(result,l,cover) && l.updatedAt>=r.updatedAt -> l
            same(result,r,cover) && r.updatedAt>=l.updatedAt -> r
            else -> result.copy(updatedAt=maxOf(l.updatedAt,r.updatedAt)+1) }
    }
    private fun normalized(p:PetState)=p.copy(accessories=p.accessories.distinct().sorted(),equipped=p.equipped.distinct().sorted(),
        pageLedger=p.pageLedger.filterValues { it!=0 },xpOverflow=p.xpOverflow.filterValues { it!=0L },
        archivedXp=p.collection.keys.associateWith { p.archivedXp[it]?:PetCatalog.MAX_XP })
    private fun owners(p:PetState)=p.collection.keys + p.speciesId
    private fun balances(p:PetState)=owners(p).associateWith { id ->
        (if(id==p.speciesId)p.xp else p.archivedXp[id]?:PetCatalog.MAX_XP).toLong()+(p.xpOverflow[id]?:0L)
    }
    // The existing XP algorithm floors per book/per owner. Include tombstones: deleting a book does not revoke XP.
    private fun credits(s:Snapshot):Map<String,Long> {
        val result=owners(s.pet).associateWith { 0L }.toMutableMap()
        for(b in s.books) {
            for((id,xp) in PetXpLedger.totals(s.pet,ReadingHistory.parse(b.readingHistory))) result[id]=(result[id]?:0L)+xp
            if(b.completionRewarded) {
                val id=s.pet.completionOwners[b.id]?:s.pet.speciesId.takeIf { s.pet.collection.isEmpty() }
                if(id!=null && id in result) result[id]=result.getValue(id)+25
            }
        }
        return result
    }
    private fun withBalances(pet:PetState,merged:Map<String,Long>):PetState {
        if(merged.values.any { it<0 }) conflict("недостаточно данных для исправления XP")
        val xp=merged.getValue(pet.speciesId).coerceAtMost(PetCatalog.MAX_XP.toLong()).toInt()
        val allowed=PetCatalog.accessories.filter { if(it.id in PetCatalog.giftIds) it.id in pet.accessories else xp>=it.minXp }.map { it.id }.toSet()
        return pet.copy(xp=xp,archivedXp=pet.collection.keys.associateWith { merged.getValue(it).coerceAtMost(PetCatalog.MAX_XP.toLong()).toInt() },
            xpOverflow=merged.mapValues { (_,v)->(v-PetCatalog.MAX_XP).coerceAtLeast(0L) }.filterValues { it>0 },
            accessories=pet.accessories.filter { it in allowed },equipped=pet.equipped.filter { it in allowed })
    }
    private fun mergePet(base:Snapshot?,l:Snapshot,r:Snapshot,books:List<BookEntity>):PetState {
        val lp=normalized(l.pet); val rp=normalized(r.pet)
        if(base==null) {
            // Legacy upgrade without a recoverable common ancestor: only merge new, uncredited books.
            val exclusive=l.books.filter { a->r.books.none { it.id==a.id } }+r.books.filter { a->l.books.none { it.id==a.id } }
            val gifts=(lp.accessories+rp.accessories).filter { it in PetCatalog.giftIds }.distinct().sorted()
            val lUnified=lp.copy(accessories=(lp.accessories+gifts).distinct().sorted())
            val rUnified=rp.copy(accessories=(rp.accessories+gifts).distinct().sorted())
            if(exclusive.any { it.progress!=0 || it.readingHistory.isNotBlank() || it.completionRewarded || it.status==BookStatus.READ.key })
                conflict("нет общей версии для новых книг с уже начисленным опытом")
            if(preferCloud==null) {
                if(lUnified!=rUnified) conflict("нет общей версии опыта питомца; обе библиотеки сохранены")
                return lUnified
            }
            // Legacy conflicts may predate the saved ancestor. With explicit user choice only,
            // reconcile the selected records if both ledgers imply exactly the same residual XP.
            if(lp.speciesId!=rp.speciesId || lp.createdAt!=rp.createdAt || lp.collection.keys!=rp.collection.keys)
                conflict("нет общей версии питомцев; обе библиотеки сохранены")
            val lc=credits(l);val rc=credits(r)
            val leftResidual=balances(lp).mapValues { (id,xp)->xp-(lc[id]?:0L) }
            val rightResidual=balances(rp).mapValues { (id,xp)->xp-(rc[id]?:0L) }
            if(leftResidual!=rightResidual) conflict("нет общей версии; исторический XP нельзя пересчитать без риска")
            val selected=if(preferCloud) rUnified else lUnified
            val left=l.books.associateBy { it.id };val right=r.books.associateBy { it.id }
            val completion=selected.completionOwners.toMutableMap()
            for(b in books) {
                completion.remove(b.id)
                if(!b.completionRewarded) continue
                val a=left[b.id];val z=right[b.id]
                val source=when {
                    a!=null && z!=null && reading(b)==reading(a) && reading(b)==reading(z) -> selected
                    a!=null && reading(b)==reading(a) -> lp
                    z!=null && reading(b)==reading(z) -> rp
                    else -> conflict("неизвестен владелец награды за книгу")
                }
                source.completionOwners[b.id]?.let { completion[b.id]=it }
            }
            val ledger=if(preferCloud) lp.pageLedger+rp.pageLedger else rp.pageLedger+lp.pageLedger
            val result=selected.copy(completionOwners=completion,pageLedger=ledger)
            val mergedCredits=credits(Snapshot(books,result))
            return withBalances(result,leftResidual.mapValues { (id,xp)->xp+(mergedCredits[id]?:0L) })
        }
        val bp=normalized(base.pet)
        fun identity(p:PetState)=Triple(p.speciesId,p.createdAt,p.collection.keys)
        if(identity(lp)!=identity(bp)||identity(rp)!=identity(bp)) {
            // A change of pet is safe when the other branch has no reading/reward changes.
            val bc=credits(base)
            if(lp==bp && credits(l)==bc) return rp
            if(rp==bp && credits(r)==bc) return lp
            if(lp==rp && credits(l)==credits(r) && credits(Snapshot(books,lp))==credits(l)) return lp
            conflict("одновременно изменились питомцы или их коллекция")
        }
        val completion=map(bp.completionOwners,lp.completionOwners,rp.completionOwners,"владелец награды за книгу")
            .filterKeys { id->books.none { it.id==id && !it.completionRewarded } }
        val pet=bp.copy(name=pick(bp.name,lp.name,rp.name,"имя питомца"),
            accessories=sets(bp.accessories,lp.accessories,rp.accessories),equipped=sets(bp.equipped,lp.equipped,rp.equipped),
            collection=map(bp.collection,lp.collection,rp.collection,"имя питомца в коллекции"),
            completionOwners=completion,pageLedger=map(bp.pageLedger,lp.pageLedger,rp.pageLedger,"исторический учёт XP"))
        val initial=balances(bp);val baseCredits=credits(base);val lc=credits(l);val rc=credits(r)
        // Verify each branch against the ancestor before deriving the merged balance. This rejects old/unattributed or clamped corrections instead of inventing XP.
        for(id in initial.keys) {
            val start=initial.getValue(id)
            if(start+(lc[id]?:0)-(baseCredits[id]?:0)!=balances(lp)[id] ||
               start+(rc[id]?:0)-(baseCredits[id]?:0)!=balances(rp)[id]) {
                // No changes in the other branch's rewards: keep the exact trusted balance of the changed branch.
                if(lp==bp && lc==baseCredits && credits(Snapshot(books,rp))==rc) return rp
                if(rp==bp && rc==baseCredits && credits(Snapshot(books,lp))==lc) return lp
                conflict("не удалось безопасно объединить исторический опыт")
            }
        }
        val mergedCredits=credits(Snapshot(books,pet))
        val merged=initial.mapValues { (id,xp)->(xp+(mergedCredits[id]?:0)-(baseCredits[id]?:0)).also { if(it<0) conflict("недостаточно данных для исправления XP") } }
        return withBalances(pet,merged)
    }
    fun merge(base:Snapshot?,local:Snapshot,remote:Snapshot,cover:(BookEntity)->String):Snapshot {
        val b=base?.books.orEmpty().associateBy { it.id };val l=local.books.associateBy { it.id };val r=remote.books.associateBy { it.id }
        val books=(b.keys+l.keys+r.keys).sorted().mapNotNull { id ->
            val old=b[id];val a=l[id];val z=r[id]
            when {
                a!=null && z!=null -> mergeBook(old,a,z,cover)
                old==null -> a?:z
                // Current clients retain tombstones. A missing existing ID is not a trusted deletion.
                else -> conflict("отсутствует запись «${old.title.take(70)}»; нельзя определить удаление")
            }
        }
        return Snapshot(books,mergePet(base,local,remote,books))
    }
}
}
