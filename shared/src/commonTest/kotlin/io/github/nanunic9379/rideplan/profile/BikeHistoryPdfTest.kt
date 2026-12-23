package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BikeHistoryPdfTest {
    /** Every letter is 4 points wide, so the lines of a text follow from its length. */
    private val metrics = object : PdfMetrics {
        override fun width(text: String, size: Float, bold: Boolean) = text.length * 4f
        override fun lines(text: String, width: Float, size: Float, bold: Boolean) =
            ((text.length * 4f) / width).let { kotlin.math.ceil(it.toDouble()).toInt() }.coerceAtLeast(1)
    }

    private fun table(title: String, rows: Int, text: String = "Oil changed") = PdfTable(
        title, listOf("Date", "Km", "Work", "By"), listOf(0.14f, 0.12f, 0.4f, 0.34f),
        List(rows) { i -> listOf(PdfCell("$i"), PdfCell("1000"), PdfCell(text), PdfCell("", listOf(PdfChip("Owner", PdfChipKind.HAND)))) },
    )

    private fun doc(logbookRows: Int, looks: List<String> = listOf("A fact."), official: PdfTable? = null, disclaimer: String = "Not a certificate.") = BikeHistoryPdfDoc(
        title = "Bike history", subtitle = "V7", madeLines = listOf("a", "b"), tiles = listOf("Odometer" to "1 km"),
        official = official, lookTitle = "Worth a look", looks = looks, logbook = table("Logbook", logbookRows),
        disclaimer = disclaimer, pageOf = { p, n -> "Page $p of $n" },
    )

    private fun heights(page: List<PdfBlock>) = page.sumOf { it.height.toDouble() }

    @Test
    fun maskKeepsTheLastTwoLettersAndDigits() {
        assertEquals("•• •••45", maskedId("AB 12345"))
        assertEquals("•••••••••••••1234", maskedId("ZFC00000000001234", keep = 4))
        assertEquals("•", maskedId("A", keep = 0))
        assertEquals("AB", maskedId("AB"))
        assertEquals("", maskedId("  "))
    }

    @Test
    fun aShortHistoryIsOnePage() {
        val pages = BikeHistoryPdfPages.paginate(doc(3), metrics)
        assertEquals(1, pages.size)
        assertTrue(pages.single().first() is PdfBlock.Header)
        assertTrue(pages.single().last() is PdfBlock.Paragraph)
    }

    @Test
    fun theLogbookContinuesOnTheNextPagesWithItsHeaderRepeated() {
        val pages = BikeHistoryPdfPages.paginate(doc(120), metrics)
        assertTrue(pages.size > 2)
        for (page in pages.drop(1)) assertTrue(page.first { it !is PdfBlock.Heading } is PdfBlock.TableHead, "a continued table starts with its header")
        val rows = pages.flatten().filterIsInstance<PdfBlock.Row>()
        assertEquals(120, rows.size)
        assertEquals((0 until 120).map { "$it" }, rows.map { it.cells[0].text })
    }

    @Test
    fun noPageGrowsPastTheBottomMargin() {
        for (n in listOf(0, 1, 30, 77, 200)) {
            for (page in BikeHistoryPdfPages.paginate(doc(n), metrics)) {
                // The gaps between the blocks add up to less than 20 points a page.
                assertTrue(heights(page) <= PdfLayout.BOTTOM - PdfLayout.MARGIN_TOP, "page of $n rows too tall: ${heights(page)}")
            }
        }
    }

    @Test
    fun aHeadingIsNeverLastOnAPage() {
        for (n in 0..60) {
            val pages = BikeHistoryPdfPages.paginate(doc(n, official = table("Official", 2)), metrics)
            for (page in pages) assertTrue(page.last() !is PdfBlock.Heading, "heading left alone with $n rows")
        }
    }

    @Test
    fun theDisclaimerClosesTheLastPage() {
        for (n in 0..60) {
            val pages = BikeHistoryPdfPages.paginate(doc(n), metrics)
            val last = pages.last().last()
            assertTrue(last is PdfBlock.Paragraph && last.small, "disclaimer last with $n rows")
            assertEquals(1, pages.flatten().count { it is PdfBlock.Paragraph && it.small })
        }
    }

    @Test
    fun anEmptyOfficialTableIsLeftOut() {
        val pages = BikeHistoryPdfPages.paginate(doc(2, official = table("Official", 0)), metrics)
        assertTrue(pages.flatten().none { it is PdfBlock.Heading && it.text == "Official" })
    }

    @Test
    fun aLongTextMakesATallerRow() {
        val short = BikeHistoryPdfPages.row(table("t", 1), listOf(PdfCell("1"), PdfCell("2"), PdfCell("short"), PdfCell()), metrics)
        val long = BikeHistoryPdfPages.row(table("t", 1), listOf(PdfCell("1"), PdfCell("2"), PdfCell("long ".repeat(60)), PdfCell()), metrics)
        assertTrue(long.height > short.height)
        assertTrue(long.textLines[2] > 1)
    }

    @Test
    fun chipsWrapWhenTheyDoNotFitOneRow() {
        val chips = listOf("Workshop: Moto Rossi", "Saved the same day", "Added later").map { PdfChip(it, PdfChipKind.SHOP) }
        val wide = BikeHistoryPdfPages.chipFlow(chips, 1_000f, metrics)
        assertEquals(1, wide.size)
        val narrow = BikeHistoryPdfPages.chipFlow(chips, 120f, metrics)
        assertTrue(narrow.size > 1)
        assertEquals(chips, narrow.flatten())
        assertTrue(BikeHistoryPdfPages.chipFlow(emptyList(), 100f, metrics).isEmpty())
    }
}
