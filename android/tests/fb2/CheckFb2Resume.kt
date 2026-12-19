import com.example.data.reader.*

fun main() {
    val source = (1..300).joinToString("\n") { n ->
        "Глава $n. " + "Волшебная читательская библиотека. ".repeat(20)
    }
    val pages = Fb2Pagination.pages(source)
    require(pages.size > 100)
    val progress = 150.0/500
    val continuePlan = Fb2ResumePlanner.plan(pages, progress, Fb2ImportPosition.CONTINUE_PROGRESS)
    val startPlan = Fb2ResumePlanner.plan(pages, progress, Fb2ImportPosition.FROM_START)
    check(continuePlan.bookmarkOffset == pages[continuePlan.approximatePageIndex].start)
    check(startPlan.bookmarkOffset == 0)
    check(startPlan.nextUncreditedIndex == continuePlan.nextUncreditedIndex)
    check(continuePlan.nextUncreditedIndex in 1 until pages.lastIndex)
    // The part already recorded in the book's Room history must not be recredited.
    for (i in 0 until continuePlan.nextUncreditedIndex) {
        check(!Fb2ReadingCredit.canCredit(i, continuePlan.nextUncreditedIndex, i+1))
    }
    check(Fb2ReadingCredit.canCredit(continuePlan.nextUncreditedIndex, continuePlan.nextUncreditedIndex,
        continuePlan.nextUncreditedIndex + 1))
    val done=Fb2ResumePlanner.plan(pages,1.0,Fb2ImportPosition.CONTINUE_PROGRESS)
    check(done.nextUncreditedIndex==pages.size)
    check(done.bookmarkOffset==pages.last().start)
    val doneStart=Fb2ResumePlanner.plan(pages,1.0,Fb2ImportPosition.FROM_START)
    check(doneStart.bookmarkOffset==0 && doneStart.nextUncreditedIndex==pages.size)
    check(Fb2ResumePlanner.plan(pages,Double.NaN,Fb2ImportPosition.CONTINUE_PROGRESS).bookmarkOffset==0)
    check(Fb2ResumePlanner.plan(pages,0.0,Fb2ImportPosition.CONTINUE_PROGRESS).nextUncreditedIndex==0)
    // A changed visual typeface cannot alter a stored char-offset bookmark.
    check(Fb2Pagination.indexForOffset(pages, continuePlan.bookmarkOffset)==continuePlan.approximatePageIndex)
    println("PASS: FB2 resume ~30%, reopen at progress, from-start no XP replay, completed 100%, invalid progress")
}
