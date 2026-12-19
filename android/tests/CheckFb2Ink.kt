import com.example.data.reader.*

fun main() {
    val a = InkStroke(0xFF112233.toInt(), .006f, listOf(InkPoint(.3f, .4f), InkPoint(.6f, .5f)))
    val b = InkStroke(0xFF445566.toInt(), .006f, listOf(InkPoint(.8f, .8f), InkPoint(.9f, .9f)))
    check(eraseInkStrokes(listOf(a,b), listOf(InkPoint(.6f,.5f))) == listOf(b))
    check(eraseInkStrokes(listOf(a,b), listOf(InkPoint(.1f,.1f))).size == 2)
    check(eraseInkStrokes(listOf(a,b), emptyList()).size == 2)
    val pages=Fb2Pagination.pages("a ".repeat(2200))
    check(pages.size>3)
    val plan=Fb2ResumePlanner.plan(pages,.42,Fb2ImportPosition.CONTINUE_PROGRESS)
    check(plan.nextUncreditedIndex==plan.approximatePageIndex)
    check(!Fb2ReadingCredit.canCredit(plan.nextUncreditedIndex+1, plan.nextUncreditedIndex, plan.nextUncreditedIndex+2))
    println("OK: ink erase and FB2 credit invariants")
}
