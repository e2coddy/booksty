package com.example.data.reader

import org.junit.Assert.*
import org.junit.Test

class Fb2ResumePlannerTest {
    private val novel = (1..300).joinToString("\n") { n ->
        "Глава $n. " + "Длинный фрагмент произведения для проверки позиции. ".repeat(12)
    }
    private val pages = Fb2Pagination.pages(novel)

    @Test fun continueAnExistingBookNearThirtyPercent() {
        val plan = Fb2ResumePlanner.plan(pages, 150.0 / 500, Fb2ImportPosition.CONTINUE_PROGRESS)
        assertTrue(plan.approximatePageIndex > 0)
        assertEquals(plan.approximatePageIndex, plan.nextUncreditedIndex)
        assertEquals(pages[plan.approximatePageIndex].start, plan.bookmarkOffset)
        assertTrue(plan.bookmarkOffset <= (novel.length * .30).toInt())
        assertTrue(pages[plan.approximatePageIndex].endExclusive >= (novel.length * .30).toInt())
    }

    @Test fun fromStartNeverRecreditsAlreadyReadFragments() {
        val plan = Fb2ResumePlanner.plan(pages, .30, Fb2ImportPosition.FROM_START)
        assertEquals(0, plan.bookmarkOffset)
        assertTrue(plan.nextUncreditedIndex > 0)
        for (i in 0 until plan.nextUncreditedIndex) {
            assertFalse(Fb2ReadingCredit.canCredit(i, plan.nextUncreditedIndex, i + 1))
        }
        assertTrue(Fb2ReadingCredit.canCredit(plan.nextUncreditedIndex, plan.nextUncreditedIndex,
            plan.nextUncreditedIndex + 1))
    }

    @Test fun alreadyCompletedBookCannotEarnMoreXpFromLocalPages() {
        for (mode in Fb2ImportPosition.entries) {
            val plan = Fb2ResumePlanner.plan(pages, 1.0, mode)
            assertEquals(pages.size, plan.nextUncreditedIndex)
            assertFalse(Fb2ReadingCredit.canCredit(pages.lastIndex, plan.nextUncreditedIndex, pages.size))
            assertEquals(if (mode == Fb2ImportPosition.FROM_START) 0 else pages.last().start, plan.bookmarkOffset)
        }
    }

    @Test fun zeroAndInvalidProgressCannotSkipOrDoubleCredit() {
        for (value in listOf(0.0, -0.5, Double.NaN, Double.POSITIVE_INFINITY)) {
            val plan = Fb2ResumePlanner.plan(pages, value, Fb2ImportPosition.CONTINUE_PROGRESS)
            assertEquals(0, plan.bookmarkOffset)
            assertEquals(0, plan.nextUncreditedIndex)
        }
        assertEquals(pages.size, Fb2ResumePlanner.plan(pages, 500.0, Fb2ImportPosition.FROM_START).nextUncreditedIndex)
    }

    @Test fun currentBookmarkIsStableAcrossEditionPageCounts() {
        val percent = .41
        val resume = Fb2ResumePlanner.plan(pages, percent, Fb2ImportPosition.CONTINUE_PROGRESS)
        assertTrue(resume.bookmarkOffset in 0..novel.length)
        for (printedPages in listOf(110, 340, 800)) {
            val target = Fb2ReadingCredit.targetPages(
                pages[resume.nextUncreditedIndex].endExclusive, novel.length, printedPages
            )
            assertTrue(target >= (printedPages * percent).toInt())
        }
    }
}
