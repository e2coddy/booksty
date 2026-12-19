package com.example.data.model

import com.example.data.local.ReadingEntry
import kotlin.math.floor

object PetXpLedger {
    // Old records lack an owner. Attribute only when there has never been a switch.
    fun owner(pet: PetState, entry: ReadingEntry): String? = entry.petId.ifBlank {
        if (pet.collection.isEmpty()) pet.speciesId else ""
    }.takeIf { it == pet.speciesId || it in pet.collection }

    fun totals(pet: PetState, entries: List<ReadingEntry>): Map<String, Int> = entries
        .mapNotNull { entry -> owner(pet, entry)?.let { it to entry.xp } }
        .groupBy({ it.first }, { it.second }).mapValues { floor(it.value.sum()+1e-8).toInt() }

    fun adjust(pet: PetState, owner: String?, delta: Int): PetState {
        if (owner == null || delta == 0) return pet
        if (owner != pet.speciesId && owner !in pet.collection) return pet
        val old = if (owner == pet.speciesId) pet.xp else pet.archivedXp[owner] ?: PetCatalog.MAX_XP
        val balance = (old.toLong() + (pet.xpOverflow[owner] ?: 0L) + delta).coerceAtLeast(0L)
        val xp = balance.coerceAtMost(PetCatalog.MAX_XP.toLong()).toInt()
        val overflow = (balance-PetCatalog.MAX_XP).coerceAtLeast(0L)
        val updated = pet.copy(xpOverflow=if(overflow==0L) pet.xpOverflow-owner else pet.xpOverflow+(owner to overflow))
        return if(owner==pet.speciesId) updated.copy(xp=xp) else updated.copy(archivedXp=pet.archivedXp+(owner to xp))
    }
    fun completion(pet: PetState, bookId: String, bonus: Int): PetState {
        if (bonus > 0) return adjust(pet,pet.speciesId,bonus).copy(completionOwners=pet.completionOwners+(bookId to pet.speciesId))
        if (bonus < 0) return adjust(pet,pet.completionOwners[bookId] ?: pet.speciesId.takeIf { pet.collection.isEmpty() },bonus).copy(completionOwners=pet.completionOwners-bookId)
        return pet
    }
}
