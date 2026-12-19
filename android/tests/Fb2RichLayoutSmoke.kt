import com.example.data.reader.*

fun main() {
    val source = "a".repeat(950) + "b".repeat(950) + "c".repeat(100)
    val old = Fb2Document("Тест", "A", source)
    val new = Fb2Document("Тест", "A", source,
        styles = listOf(Fb2StyleRange(4, 17, Fb2TextStyle.ITALIC)),
        imageAnchors = listOf(Fb2ImageAnchor(0, "cover"), Fb2ImageAnchor(950, "chapter"),
            Fb2ImageAnchor(950, "decoration"), Fb2ImageAnchor(source.length, "end")),
        chapterBreaks = listOf(950))
    val a = Fb2Pagination.pages(old.text)
    val b = Fb2Pagination.pages(new.text)
    check(a.size == b.size && a.map { it.start to it.endExclusive } == b.map { it.start to it.endExclusive })
    check(Fb2Pagination.indexForOffset(a, 1234) == Fb2Pagination.indexForOffset(b, 1234))
    val rendered = b.flatMap { Fb2RichLayout.elements(new, it) }
    check(rendered.filter { it.image != null }.map { it.image!!.imageId } == listOf("cover", "chapter", "decoration", "end"))
    check(rendered.count { it.chapterDivider } == 1)
    check(rendered.filter { it.image == null && !it.chapterDivider }.joinToString("") {
        source.substring(it.start, it.endExclusive)
    } == source)
    check(Fb2ReadingCredit.targetPages(b.last().endExclusive, source.length, 200) == 200)
    println("PASS: original text, page offsets, bookmark positions, credits, image order, chapter separator")
}
