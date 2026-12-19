package com.example.data.reader

import kotlin.math.ceil
import kotlin.math.roundToInt

/** The FB2 text remains private on the Android device, never uploaded to Supabase.
 * Non-destructive rich FB2 layer: all offsets refer to the unchanged plain text.
 * Keeping the text byte-for-byte identical preserves existing bookmarks, XP and page counts. */
enum class Fb2TextStyle { BOLD, ITALIC, TITLE, SUBTITLE, EPIGRAPH, CODE }
data class Fb2StyleRange(val start: Int, val endExclusive: Int, val kind: Fb2TextStyle)
data class Fb2ImageAnchor(val offset: Int, val imageId: String, val description: String = "")
data class Fb2ImageAsset(val mimeType: String, val data: ByteArray)

data class Fb2Document(
    val title: String, val author: String, val text: String,
    val styles: List<Fb2StyleRange> = emptyList(),
    val imageAnchors: List<Fb2ImageAnchor> = emptyList(),
    val images: Map<String, Fb2ImageAsset> = emptyMap(),
    val chapterBreaks: List<Int> = emptyList()
) {
    // Import and reading must agree about the virtual-page count; page breaks
    // favour whitespace, so a plain text-length division may undercount pages.
    val estimatedPages: Int get() = Fb2Pagination.pages(text).size.coerceAtLeast(1)
}

data class Fb2Page(val text: String, val start: Int, val endExclusive: Int)

/** Break a virtual page at real FB2 image anchors without inserting characters.
 * These pieces are presentation-only. The reader/XP layer still uses Fb2Page offsets.
 */
data class Fb2PageElement(
    val start: Int, val endExclusive: Int,
    val image: Fb2ImageAnchor? = null, val chapterDivider: Boolean = false
)

object Fb2RichLayout {
    fun elements(document: Fb2Document, page: Fb2Page): List<Fb2PageElement> {
        if (page.start >= page.endExclusive) return emptyList()
        val isLast = page.endExclusive == document.text.length
        val illustrations = document.imageAnchors.filter { anchor ->
            anchor.offset >= page.start && (anchor.offset < page.endExclusive ||
                isLast && anchor.offset == page.endExclusive)
        }
        val dividers = document.chapterBreaks.filter { offset ->
            offset >= page.start && (offset < page.endExclusive ||
                isLast && offset == page.endExclusive)
        }
        if (illustrations.isEmpty() && dividers.isEmpty())
            return listOf(Fb2PageElement(page.start, page.endExclusive))
        data class Marker(val offset: Int, val image: Fb2ImageAnchor?, val divider: Boolean)
        val markers = (illustrations.map { Marker(it.offset, it, false) } +
            dividers.map { Marker(it, null, true) }).sortedWith(compareBy<Marker> { it.offset }
                .thenBy { if (it.divider) 0 else 1 })
        val pieces = ArrayList<Fb2PageElement>()
        var cursor = page.start
        for (marker in markers) {
            val at = marker.offset.coerceIn(cursor, page.endExclusive)
            if (at > cursor) pieces.add(Fb2PageElement(cursor, at))
            pieces.add(Fb2PageElement(at, at, marker.image, marker.divider))
            cursor = at
        }
        if (cursor < page.endExclusive) pieces.add(Fb2PageElement(cursor, page.endExclusive))
        return pieces
    }
}

/** Stable text offsets: changing font size or colour does not change the bookmark. */
object Fb2Pagination {
    fun pages(text: String, approximateCharacters: Int = 950): List<Fb2Page> {
        require(approximateCharacters >= 200)
        if (text.isBlank()) return emptyList()
        val result = ArrayList<Fb2Page>()
        var start = 0
        while (start < text.length) {
            var end = (start + approximateCharacters).coerceAtMost(text.length)
            if (end < text.length) {
                val minBreak = start + approximateCharacters * 2 / 3
                var probe = end
                while (probe > minBreak && !text[probe - 1].isWhitespace()) probe--
                if (probe > minBreak) end = probe
            }
            result.add(Fb2Page(text.substring(start, end).trim(), start, end))
            start = end
        }
        return result
    }

    fun indexForOffset(pages: List<Fb2Page>, offset: Int): Int {
        if (pages.isEmpty()) return 0
        // Find the last page whose start is not greater than the saved character offset.
        var low = 0
        var high = pages.lastIndex
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (pages[mid].start <= offset) low = mid else high = mid - 1
        }
        return low
    }
}

/** Give reading credit only for advancing one displayed text fragment at a time.
 * There is NO time requirement: the source of truth is the sequential text offset.
 * This guard prevents credit for jumps and rereads, not deliberately rapid tapping.
 * The repository separately guarantees that persisted progress and XP are monotonic.
 */
object Fb2ReadingCredit {
    fun canCredit(displayedIndex: Int, nextUncreditedIndex: Int, nextIndex: Int): Boolean =
        displayedIndex >= 0 && displayedIndex == nextUncreditedIndex && nextIndex == displayedIndex + 1

    fun targetPages(endExclusive: Int, allCharacters: Int, devicePages: Int): Int {
        if (allCharacters <= 0 || devicePages <= 0) return 0
        val at = endExclusive.coerceIn(0, allCharacters)
        if (at == allCharacters) return devicePages
        // Never complete a book before its last text fragment has been read.
        return ceil(at.toDouble() / allCharacters * devicePages)
            .toInt().coerceIn(0, (devicePages - 1).coerceAtLeast(0))
    }
}



/** An existing book may already have progress from paper/manual reading. Importing FB2
 * must not award XP for that previously-read portion or reset the book's history.
 */
enum class Fb2ImportPosition { CONTINUE_PROGRESS, FROM_START }

data class Fb2ResumePlan(
    val bookmarkOffset: Int,
    /** First fragment eligible for a new credit on sequential page turning. */
    val nextUncreditedIndex: Int,
    val approximatePageIndex: Int
)

object Fb2ResumePlanner {
    fun plan(pages: List<Fb2Page>, existingFraction: Double, mode: Fb2ImportPosition): Fb2ResumePlan {
        if (pages.isEmpty()) return Fb2ResumePlan(0, 0, 0)
        // A book's original page count can differ from its FB2 edition. Use the same
        // fraction shown on Home, mapped onto stable text offsets, not visual pages.
        val fraction = if (existingFraction.isFinite()) existingFraction.coerceIn(0.0, 1.0) else 0.0
        val offset = (pages.last().endExclusive.toDouble() * fraction).roundToInt()
        val index = Fb2Pagination.indexForOffset(pages, offset)
        // Start from page zero only affects the bookmark. Credit cannot be received
        // again for previously counted text. A 100%-completed book has no new credit.
        val firstUncredited = if (fraction >= 1.0 - 1e-9) pages.size else index
        val bookmark = if (mode == Fb2ImportPosition.CONTINUE_PROGRESS) pages[index].start else 0
        return Fb2ResumePlan(bookmark, firstUncredited, index)
    }
}

/** Handle a vertical swipe after a paged reader has reached its scroll boundary.
 * Accumulate a deliberate overscroll rather than flipping from a tiny touch.
 * Pure Kotlin: the same decision can be tested without Android UI classes.
 */
class Fb2BoundaryNavigation(private val thresholdPx: Float) {
    private var overscrollPx = 0f
    init { require(thresholdPx.isFinite() && thresholdPx > 0f) }

    fun consume(unconsumedY: Float, atTop: Boolean, atBottom: Boolean,
                pageIndex: Int, pageCount: Int): Int? {
        if (!unconsumedY.isFinite() || unconsumedY == 0f || pageCount <= 0) {
            reset()
            return null
        }
        val next = when {
            unconsumedY < 0f && atBottom && pageIndex < pageCount - 1 -> pageIndex + 1
            unconsumedY > 0f && atTop && pageIndex > 0 -> pageIndex - 1
            else -> { reset(); return null }
        }
        if (overscrollPx * unconsumedY < 0f) overscrollPx = 0f
        overscrollPx += unconsumedY
        if (kotlin.math.abs(overscrollPx) >= thresholdPx) {
            reset()
            return next
        }
        return null
    }

    fun reset() { overscrollPx = 0f }
}

/** Chapter index from FB2 title/section markup. No guessed chapters from percentage points. */
data class Fb2Chapter(val title: String, val pageIndex: Int, val offset: Int)

object Fb2Contents {
    fun chapters(document: Fb2Document, pages: List<Fb2Page>): List<Fb2Chapter> {
        if (pages.isEmpty()) return emptyList()
        val titles = document.styles.asSequence()
            .filter { it.kind == Fb2TextStyle.TITLE && it.endExclusive > it.start }
            .mapNotNull { span ->
                val start = span.start.coerceIn(0, document.text.length)
                val end = span.endExclusive.coerceIn(start, document.text.length)
                val label = document.text.substring(start, end).replace(Regex("\\s+"), " ").trim().take(105)
                if (label.isBlank()) null else start to label
            }.sortedBy { it.first }.toList()
        val candidates = mutableListOf<Pair<Int,String>>()
        candidates.add(0 to "\u041d\u0430\u0447\u0430\u043b\u043e \u043a\u043d\u0438\u0433\u0438")
        candidates.addAll(titles)
        var unlabelled = 0
        for (start in document.chapterBreaks.sorted()) {
            if (start !in 0..document.text.length) continue
            // Section offsets usually precede the title by a few whitespace chars.
            if (titles.any { it.first >= start && it.first - start <= 700 }) continue
            // Avoid adding two synthetic sections on one virtual page.
            if (candidates.any { Fb2Pagination.indexForOffset(pages, it.first) ==
                        Fb2Pagination.indexForOffset(pages, start) }) continue
            unlabelled++
            candidates.add(start to "\u0420\u0430\u0437\u0434\u0435\u043b $unlabelled")
        }
        val ordered = candidates.distinct().sortedBy { it.first }
        val seen = mutableSetOf<Pair<String, Int>>()
        return ordered.mapNotNull { (offset, title) ->
            val page = Fb2Pagination.indexForOffset(pages, offset)
            if (seen.add(title to page)) Fb2Chapter(title, page, offset) else null
        }.take(500)
    }
}

/** An exclusive high-water index: a forward jump awards each covered page at most once.
 * Backward jumps/revisits do not reduce it, and jumps to an earlier chapter do not
 * create extra XP. This is separate from the current reading bookmark. */
object Fb2JumpCredit {
    fun newCreditTarget(nextPageIndex: Int, creditedThrough: Int, pageCount: Int): Int? {
        if (pageCount <= 0) return null
        val exclusive = nextPageIndex.coerceIn(0, pageCount)
        return exclusive.takeIf { it > creditedThrough }
    }
}
