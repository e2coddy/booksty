package com.example

import com.example.data.local.ReadingHistory
import com.example.data.model.PetCatalog
import com.example.data.model.PetState
import com.example.data.model.PetXpLedger
import org.junit.Assert.*
import org.junit.Test

class PetXpLedgerTest {
    @Test fun historyBackwardCompatible() {
        val old=ReadingHistory.parse("2026-11-25|paper|10|0.02|30.0").single()
        assertEquals("",old.petId)
        val tagged=old.copy(petId="lavender")
        assertEquals(listOf(old,tagged),ReadingHistory.parse(ReadingHistory.encode(listOf(old,tagged))))
    }
    @Test fun correctionTargetsPreviousPet() {
        val pet=PetCatalog.hatchNext(PetState("Lumi",xp=30000),"rose")!!
        val current=PetXpLedger.adjust(pet,"rose",120)
        val corrected=PetXpLedger.adjust(current,"lavender",-30)
        assertEquals(120,corrected.xp)
        assertEquals(29970,corrected.archivedXp.getValue("lavender"))
        assertEquals(pet.collection,corrected.collection)
        assertEquals(12,PetCatalog.stageForXp(corrected.archivedXp.getValue("lavender")).index)
    }
    @Test fun completionBonusAtCapReversedExactly() {
        val initial=PetState("Lumi",xp=29990)
        val rewarded=PetXpLedger.completion(initial,"book",25)
        assertEquals(15L,rewarded.xpOverflow.getValue("lavender"))
        val switched=PetCatalog.hatchNext(rewarded,"rose")!!
        val corrected=PetXpLedger.completion(switched,"book",-25)
        assertEquals(29990,corrected.archivedXp.getValue("lavender"))
        assertEquals(0,corrected.xp)
        assertTrue(corrected.xpOverflow.isEmpty())
    }
    @Test fun unknownLegacyOwnerNeverPenalizesCurrentPet() {
        val old=ReadingHistory.parse("2026-11-25|paper|10|0.02|30.0").single()
        val switched=PetCatalog.hatchNext(PetState("Lumi",xp=30000),"rose")!!
        assertNull(PetXpLedger.owner(switched,old))
        assertEquals(switched,PetXpLedger.adjust(switched,null,-30))
    }
}
