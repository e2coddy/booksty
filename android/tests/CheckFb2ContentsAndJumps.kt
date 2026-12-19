import com.example.data.reader.*

fun main() {
    val source = "Part I\n" + "a ".repeat(900) + "\nPart II\n" + "b ".repeat(900) + "\nPart III\n" + "c ".repeat(900)
    val partII = source.indexOf("Part II")
    val partIII = source.indexOf("Part III")
    val doc = Fb2Document(
        title = "test", author = "", text = source,
        styles = listOf(
            Fb2StyleRange(0, 6, Fb2TextStyle.TITLE),
            Fb2StyleRange(partII, partII + 7, Fb2TextStyle.TITLE),
            Fb2StyleRange(partIII, partIII + 8, Fb2TextStyle.TITLE)
        ), chapterBreaks = listOf(partII - 1, partIII - 1)
    )
    val pages = Fb2Pagination.pages(source, 250)
    val toc = Fb2Contents.chapters(doc, pages)
    check(toc.any { it.title == "Part I" && it.pageIndex == 0 })
    check(toc.any { it.title == "Part II" && it.pageIndex == Fb2Pagination.indexForOffset(pages, partII) })
    check(toc.any { it.title == "Part III" && it.pageIndex == Fb2Pagination.indexForOffset(pages, partIII) })
    check(toc.none { it.title.startsWith("\u0420\u0430\u0437\u0434\u0435\u043b") })
    check(Fb2JumpCredit.newCreditTarget(75, 0, 100) == 75)
    check(Fb2JumpCredit.newCreditTarget(25, 75, 100) == null)
    check(Fb2JumpCredit.newCreditTarget(75, 75, 100) == null)
    check(Fb2JumpCredit.newCreditTarget(99, 75, 100) == 99)
    check(Fb2JumpCredit.newCreditTarget(200, 99, 100) == 100)
    check(Fb2JumpCredit.newCreditTarget(0, 0, 100) == null)
    println("PASS: chapter index, title-to-page links, forward jumps, high-water and no double credit")
}
