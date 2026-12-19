package com.example.data.reader

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import android.graphics.BitmapFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Fb2RichParserTest {
    private val tinyPng = "iVBORw0KGgoAAAANSUhEUgAAAAMAAAADCAYAAABWKLW/AAAAFUlEQVR4nGMU0XD7zwAFTAxIAIUDADYRAYfiguUAAAAAAElFTkSuQmCC"
    private fun fixture(extra: String = "") = """
      <?xml version="1.0" encoding="UTF-8"?>
      <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
        <description><title-info><book-title>Тестовая книга</book-title>
          <author><first-name>Анна</first-name><last-name>Автор</last-name></author>
        </title-info></description>
        <body><section><title><p>Глава 71</p></title>
          <image l:href="#chapter" alt="Номер главы"/>
          <p>Обычный <emphasis>курсив</emphasis> и <strong>жирный</strong> текст.</p>
          $extra
        </section></body>
        <binary id="chapter" content-type="image/png">$tinyPng</binary>
      </FictionBook>
    """.trimIndent()

    @Test fun illustrationAndFormattingStayAtTheirSourceLocations() {
        val document = Fb2Parser.parse(ByteArrayInputStream(fixture().toByteArray()), zipped = false)
        assertEquals("Тестовая книга", document.title)
        assertEquals("Анна Автор", document.author)
        assertTrue(document.text.contains("Глава 71"))
        assertTrue(document.text.contains("Обычный курсив и жирный текст."))
        assertEquals(1, document.imageAnchors.size)
        val anchor = document.imageAnchors.single()
        assertTrue(anchor.offset >= document.text.indexOf("Глава 71"))
        assertTrue(anchor.offset <= document.text.indexOf("Обычный"))
        assertEquals("Номер главы", anchor.description)
        val img = document.images["chapter"] ?: error("Inline FB2 image was lost")
        val bitmap = BitmapFactory.decodeByteArray(img.data, 0, img.data.size)
        assertEquals(3, bitmap.width)
        assertEquals(3, bitmap.height)
        assertTrue(document.styles.any { it.kind == Fb2TextStyle.TITLE && document.text.substring(it.start,it.endExclusive).contains("Глава 71") })
        assertTrue(document.styles.any { it.kind == Fb2TextStyle.ITALIC && document.text.substring(it.start,it.endExclusive) == "курсив" })
        assertTrue(document.styles.any { it.kind == Fb2TextStyle.BOLD && document.text.substring(it.start,it.endExclusive) == "жирный" })
        val rendered = Fb2Pagination.pages(document.text).flatMap { Fb2RichLayout.elements(document, it) }
        assertEquals(1, rendered.count { it.image != null })
        assertEquals(document.text, rendered.filter { it.image == null && !it.chapterDivider }.joinToString("") {
            document.text.substring(it.start, it.endExclusive)
        })
    }

    @Test fun zippedFb2RetainsEmbeddedIllustrations() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("book.fb2"))
            zip.write(fixture().toByteArray())
            zip.closeEntry()
        }
        val document = Fb2Parser.parse(ByteArrayInputStream(bytes.toByteArray()), zipped = true)
        assertTrue(document.images["chapter"]?.data?.isNotEmpty() == true)
    }

    @Test fun imageAtExactPageBoundaryAndFinalOffsetAppearsOnce() {
        val text = "a".repeat(950) + "b".repeat(950)
        val document = Fb2Document("T", "A", text, imageAnchors = listOf(
            Fb2ImageAnchor(950, "chapter"), Fb2ImageAnchor(text.length, "final")))
        val ids = Fb2Pagination.pages(text).flatMap { Fb2RichLayout.elements(document, it) }
            .mapNotNull { it.image?.imageId }
        assertEquals(listOf("chapter", "final"), ids)
    }
}
