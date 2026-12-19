from pathlib import Path
r=(Path(__file__).resolve().parents[1] / 'app/src/main/java/com/example/ui/screens/Fb2ReaderDialog.kt').read_text(encoding='utf-8')
p=(Path(__file__).resolve().parents[1] / 'app/src/main/java/com/example/data/reader/Fb2Paging.kt').read_text(encoding='utf-8')
checks={
 'TOC icon before pen': r.index('Icons.Rounded.MenuBook') < r.index('Text(if (drawing)'),
 'TOC select uses progress navigation': 'contentsOpen = false\n                                moveTo(index)' in r,
 'Slider commits on release only': 'onValueChangeFinished = {' in r and 'moveTo(target)' in r,
 'Slider enabled by separate setting': 'appearance.showFastNavigation' in r,
 'Footer page count active': 'if (appearance.showPageNumbers)' in r and '"${pageIndex + 1} / ${pages.size}"' in r,
 'Appearance dialog previews current page count': 'pagePreview = if (pages.isEmpty()) "" else' in r,
 'Credit is independent of page bar visibility': r.index('fun submitCreditThrough') < r.index('if (appearance.showPageNumbers)'),
 'Credits only forward jumps': 'if (next > previous) submitCreditThrough(next)' in r,
 'High-water dedupe': 'Fb2JumpCredit.newCreditTarget(exclusiveIndex, queuedThrough, pages.size)' in r,
 'Persist reading position using existing API': 'onCreditedPosition(device, physicalPosition)' in r,
 'Bookmarks use original FB2 offsets': 'library.saveBookmark(bookId, pages[next].start)' in r,
 'Section and title TOC data': 'document.chapterBreaks' in p and 'Fb2TextStyle.TITLE' in p,
 'Complete button still present': 'submitCreditThrough(pages.size)' in r,
 'No deprecated percent-of-book indicator': '98% ' not in r,
}
for name,passed in checks.items():
 print(('PASS' if passed else 'FAIL') + ' - ' + name)
assert all(checks.values())
