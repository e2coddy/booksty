package com.example.data.reader

import org.junit.Assert.*
import org.junit.Test

class Fb2PaginationTest {
    private val source = (1..180).joinToString("\n") { "Строка $it. " + "Узкая книжная страница. ".repeat(12) }

    @Test fun pageOffsetsAlwaysReconstructOriginalText() {
        val pages = Fb2Pagination.pages(source)
        assertTrue(pages.size > 10)
        assertEquals(0, pages.first().start)
        assertEquals(source.length, pages.last().endExclusive)
        assertEquals(source, pages.joinToString("") { source.substring(it.start, it.endExclusive) })
        assertEquals(pages.size, Fb2Document("Тест", "Автор", source).estimatedPages)
    }

    @Test fun bookmarkIsIndependentOfVisualReaderThemeOrFont() {
        val pages = Fb2Pagination.pages(source)
        assertEquals(21, Fb2Pagination.indexForOffset(pages, pages[21].start))
        assertEquals(pages.lastIndex, Fb2Pagination.indexForOffset(pages, Int.MAX_VALUE))
    }

    @Test fun elapsedTimeHasNoRoleInPageCredit() {
        assertTrue(Fb2ReadingCredit.canCredit(5, 5, 6))
        assertFalse(Fb2ReadingCredit.canCredit(5, 5, 40)) // jump
        assertFalse(Fb2ReadingCredit.canCredit(4, 5, 5)) // repeated page
    }

    @Test fun fullBookIsCreditedOnlyOnItsLastTextFragment() {
        val targets = Fb2Pagination.pages(source).map {
            Fb2ReadingCredit.targetPages(it.endExclusive, source.length, 100)
        }
        assertTrue(targets.dropLast(1).all { it < 100 })
        assertEquals(100, targets.last())
        assertTrue(targets.zipWithNext().all { (before, after) -> after >= before })
    }
}
