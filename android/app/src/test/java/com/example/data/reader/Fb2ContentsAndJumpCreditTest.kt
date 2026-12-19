package com.example.data.reader

import org.junit.Assert.*
import org.junit.Test

class Fb2ContentsAndJumpCreditTest {
    private val novel = "Intro\n" + "Words ".repeat(240) + "\nChapter II\n" + "More ".repeat(240)
    private val second = novel.indexOf("Chapter II")
    private val pages = Fb2Pagination.pages(novel, 400)

    @Test fun headingsLeadToTheirRealVirtualPages() {
        val doc = Fb2Document("Example", "", novel,
            styles = listOf(Fb2StyleRange(0, 5, Fb2TextStyle.TITLE),
                            Fb2StyleRange(second, second + 10, Fb2TextStyle.TITLE)),
            chapterBreaks = listOf(second - 1))
        val chapters = Fb2Contents.chapters(doc, pages)
        assertTrue(chapters.any { it.title == "Intro" && it.pageIndex == 0 })
        assertTrue(chapters.any { it.title == "Chapter II" &&
            it.pageIndex == Fb2Pagination.indexForOffset(pages, second) })
        assertFalse(chapters.any { it.title.startsWith("\u0420\u0430\u0437\u0434\u0435\u043b") })
    }

    @Test fun fallbackIndexWithoutMarkupHasStartPageOnly() {
        val doc = Fb2Document("Example", "", novel)
        val chapters = Fb2Contents.chapters(doc, pages)
        assertEquals(1, chapters.size)
        assertEquals(0, chapters.single().pageIndex)
    }

    @Test fun jumpOnlyCreditsIncreasingHighWaterMark() {
        var credited = 0
        for (next in listOf(20, 7, 20, 31, 31, 1, 200)) {
            val updated = Fb2JumpCredit.newCreditTarget(next, credited, 50)
            if (updated != null) credited = updated
        }
        assertEquals(50, credited)
        assertNull(Fb2JumpCredit.newCreditTarget(3, credited, 50))
        assertNull(Fb2JumpCredit.newCreditTarget(50, credited, 50))
    }
}
