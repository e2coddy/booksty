import com.example.data.reader.*

fun main() {
    val source = (1..200).joinToString("\n") { "Абзац $it. " + "сказочная книга для проверки чтения. ".repeat(12) }
    val pages = Fb2Pagination.pages(source)
    check(pages.size > 30)
    check(pages.first().start == 0)
    check(pages.last().endExclusive == source.length)
    check(pages.zipWithNext().all { (left, right) -> left.endExclusive == right.start })
    check(pages.joinToString("") { source.substring(it.start,it.endExclusive) } == source)
    check(Fb2Pagination.indexForOffset(pages, pages[20].start) == 20)
    check(Fb2Pagination.indexForOffset(pages, source.length + 100) == pages.lastIndex)
    check(Fb2Pagination.indexForOffset(pages, 0) == 0)
    check(Fb2Pagination.pages(" ").isEmpty())
    // Credit is triggered by advancing sequentially, and never requires a timer.
    check(!Fb2ReadingCredit.canCredit(9,8,10)) // Skipped a page
    check(Fb2ReadingCredit.canCredit(8,8,9)) // Normal page turn
    check(!Fb2ReadingCredit.canCredit(8,8,11)) // Jump forward
    check(!Fb2ReadingCredit.canCredit(7,8,8)) // Reread
    check(!Fb2ReadingCredit.canCredit(-1,-1,0))
    check(Fb2ReadingCredit.targetPages(0,2000,2)==0)
    check(Fb2ReadingCredit.targetPages(1000,2000,2)==1)
    check(Fb2ReadingCredit.targetPages(1999,2000,2)==1) // Last page is not done
    check(Fb2ReadingCredit.targetPages(2000,2000,2)==2)
    check(Fb2ReadingCredit.targetPages(4000,2000,2)==2)
    check(Fb2ReadingCredit.targetPages(1000,0,2)==0)
    check(Fb2ReadingCredit.targetPages(1000,2000,1)==0)
    check(Fb2Document("Название", "Автор", source).estimatedPages == pages.size)
    for (deviceTotal in listOf(1, 2, 80, 120, 330)) {
        val targets=pages.map { Fb2ReadingCredit.targetPages(it.endExclusive, source.length, deviceTotal) }
        check(targets.zipWithNext().all { (before,after) -> after >= before })
        check(targets.dropLast(1).all { it < deviceTotal })
        check(targets.last() == deviceTotal)
    }
    println("PASS: FB2 text offsets, virtual pagination, no-time reading credit and last-page protection")
}
