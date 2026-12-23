package io.github.nanunic9379.rideplan.profile

// The bike history as a PDF: the content model and its pagination. Pure code: the text is already
// in the rider's language, and the sizes of the text come from a [PdfMetrics] (Android's own text
// layout on the phone, a fixed width in the tests). Nothing here reads a route, a place or a ride time.

/** What the rider chose to put in the PDF. Costs and notes are off by default: they are private. */
data class BikeHistoryExportOptions(
    val costs: Boolean = false,
    val shopNames: Boolean = true,
    val notes: Boolean = false,
    val fullPlate: Boolean = true,
)

/** The plate or the frame number with all but its last [keep] letters and digits hidden. */
fun maskedId(id: String, keep: Int = 2): String {
    val trimmed = id.trim()
    val visible = trimmed.count { it.isLetterOrDigit() }
    var seen = 0
    return trimmed.map { c ->
        if (!c.isLetterOrDigit()) c
        else {
            seen++
            if (seen > visible - keep) c else '•'
        }
    }.joinToString("")
}

/** Where a line of the history comes from: drives the colour of its label. */
enum class PdfChipKind { APP, HAND, SHOP, OFFICIAL }

data class PdfChip(val text: String, val kind: PdfChipKind)

/** One table cell: some text and, below it, labels saying where the line comes from. */
data class PdfCell(val text: String = "", val chips: List<PdfChip> = emptyList())

/** A table with column [widths] (fractions of the page width, summing to 1). */
data class PdfTable(val title: String, val headers: List<String>, val widths: List<Float>, val rows: List<List<PdfCell>>)

/** Everything the PDF says, already in the rider's language. */
data class BikeHistoryPdfDoc(
    val title: String,
    val subtitle: String,
    /** The two small lines at the right of the title: when and by what it was made. */
    val madeLines: List<String>,
    /** Label and value of the summary tiles. */
    val tiles: List<Pair<String, String>>,
    val official: PdfTable?,
    val lookTitle: String,
    /** The facts worth a look; one line says there is nothing when the list is empty. */
    val looks: List<String>,
    val logbook: PdfTable,
    val disclaimer: String,
    /** "Page %1 of %2", with the two numbers still to put in. */
    val pageOf: (page: Int, pages: Int) -> String,
)

/** Text sizes the layout needs; the same measurement draws and paginates, so they always agree. */
interface PdfMetrics {
    /** Number of lines [text] takes in [width] points at [size] points. */
    fun lines(text: String, width: Float, size: Float, bold: Boolean = false): Int

    /** Width of [text] on one line. */
    fun width(text: String, size: Float, bold: Boolean = false): Float
}

/** A block of a page with its height, in the order it is drawn from the top. */
sealed interface PdfBlock {
    val height: Float

    data class Header(val title: String, val subtitle: String, val madeLines: List<String>, override val height: Float) : PdfBlock
    data class Tiles(val tiles: List<Pair<String, String>>, override val height: Float) : PdfBlock
    data class Heading(val text: String, override val height: Float) : PdfBlock
    data class Paragraph(val text: String, override val height: Float, val small: Boolean = false) : PdfBlock
    data class TableHead(val table: PdfTable, override val height: Float) : PdfBlock
    data class Row(val table: PdfTable, val cells: List<PdfCell>, val chipRows: List<List<List<PdfChip>>>, val textLines: List<Int>, override val height: Float) : PdfBlock
}

/** The layout of the A4 page, in points (1/72 in). */
object PdfLayout {
    const val PAGE_W = 595
    const val PAGE_H = 842
    const val MARGIN_X = 39f
    const val MARGIN_TOP = 36f
    const val MARGIN_BOTTOM = 36f
    const val FOOTER_H = 16f
    const val GAP = 15f
    const val CONTENT_W = PAGE_W - 2 * MARGIN_X

    const val TITLE = 19.5f
    const val SUBTITLE = 10.5f
    const val SMALL = 8.25f
    const val HEADING = 11.25f
    const val BODY = 9f
    const val CELL = 8.6f
    const val CELL_HEAD = 8.25f
    const val CHIP = 7.5f
    const val TILE_LABEL = 7.9f
    const val TILE_VALUE = 12f
    const val DISCLAIMER = 7.9f

    const val CELL_PAD_X = 6f
    const val CELL_PAD_Y = 4.5f
    const val CHIP_PAD_X = 3.75f
    const val CHIP_PAD_Y = 1f
    const val CHIP_GAP = 3f
    const val LEADING = 1.35f

    const val HEADER_H = 62f
    const val TILES_H = 44f
    const val HEADING_H = 18f

    /** Lowest point a page's content may reach. */
    const val BOTTOM = PAGE_H - MARGIN_BOTTOM - FOOTER_H

    fun lineH(size: Float) = size * LEADING
    fun chipH() = CHIP + 2 * CHIP_PAD_Y + 2f
    fun chipW(chip: PdfChip, m: PdfMetrics) = m.width(chip.text, CHIP, bold = true) + 2 * CHIP_PAD_X
}

object BikeHistoryPdfPages {
    /** Splits [chips] into rows that each fit in [width], in order. A chip wider than the row gets a row of its own. */
    fun chipFlow(chips: List<PdfChip>, width: Float, m: PdfMetrics): List<List<PdfChip>> {
        val rows = mutableListOf<MutableList<PdfChip>>()
        var used = 0f
        for (chip in chips) {
            val w = PdfLayout.chipW(chip, m)
            val last = rows.lastOrNull()
            if (last == null || used + PdfLayout.CHIP_GAP + w > width) {
                rows += mutableListOf(chip)
                used = w
            } else {
                last += chip
                used += PdfLayout.CHIP_GAP + w
            }
        }
        return rows
    }

    private fun columnWidth(table: PdfTable, column: Int) = table.widths[column] * PdfLayout.CONTENT_W - 2 * PdfLayout.CELL_PAD_X

    /** The block of one table row: its height is the tallest cell. */
    fun row(table: PdfTable, cells: List<PdfCell>, m: PdfMetrics): PdfBlock.Row {
        val textLines = cells.mapIndexed { i, c ->
            if (c.text.isEmpty()) 0 else m.lines(c.text, columnWidth(table, i), PdfLayout.CELL)
        }
        val chipRows = cells.mapIndexed { i, c -> chipFlow(c.chips, columnWidth(table, i), m) }
        val heights = cells.indices.map { i ->
            textLines[i] * PdfLayout.lineH(PdfLayout.CELL) +
                chipRows[i].size * (PdfLayout.chipH() + 2f) + (if (textLines[i] > 0 && chipRows[i].isNotEmpty()) 2f else 0f)
        }
        val h = (heights.maxOrNull() ?: 0f).coerceAtLeast(PdfLayout.lineH(PdfLayout.CELL)) + 2 * PdfLayout.CELL_PAD_Y
        return PdfBlock.Row(table, cells, chipRows, textLines, h)
    }

    private fun tableHead(table: PdfTable, m: PdfMetrics): PdfBlock.TableHead {
        val lines = table.headers.mapIndexed { i, h -> m.lines(h, columnWidth(table, i), PdfLayout.CELL_HEAD, bold = true) }.maxOrNull() ?: 1
        return PdfBlock.TableHead(table, lines * PdfLayout.lineH(PdfLayout.CELL_HEAD) + 2 * PdfLayout.CELL_PAD_Y)
    }

    private fun paragraph(text: String, size: Float, m: PdfMetrics, small: Boolean = false) =
        PdfBlock.Paragraph(text, m.lines(text, PdfLayout.CONTENT_W, size) * PdfLayout.lineH(size), small)

    /**
     * Lays [doc] out on A4 pages, in order: header, summary, official checks, "Worth a look", then the
     * logbook, whose table continues on the next pages with its header row repeated. A heading is
     * never left alone at the bottom of a page, and the disclaimer closes the last page (a page of its
     * own when it does not fit).
     */
    fun paginate(doc: BikeHistoryPdfDoc, m: PdfMetrics): List<List<PdfBlock>> {
        val pages = mutableListOf<MutableList<PdfBlock>>(mutableListOf())
        var y = PdfLayout.MARGIN_TOP
        fun newPage() { pages += mutableListOf<PdfBlock>(); y = PdfLayout.MARGIN_TOP }
        fun add(b: PdfBlock, gapBefore: Boolean = true) {
            val gap = if (y > PdfLayout.MARGIN_TOP && gapBefore) PdfLayout.GAP else 0f
            pages.last() += b
            y += gap + b.height
        }
        /** Adds [first] only if it and the [next] block fit together, else starts a page. */
        fun addKeepingWith(first: PdfBlock, next: PdfBlock) {
            val gap = if (y > PdfLayout.MARGIN_TOP) PdfLayout.GAP else 0f
            if (y + gap + first.height + next.height > PdfLayout.BOTTOM && y > PdfLayout.MARGIN_TOP) newPage()
            add(first)
        }

        add(PdfBlock.Header(doc.title, doc.subtitle, doc.madeLines, PdfLayout.HEADER_H))
        add(PdfBlock.Tiles(doc.tiles, PdfLayout.TILES_H))

        fun table(t: PdfTable) {
            val heading = PdfBlock.Heading(t.title, PdfLayout.HEADING_H)
            val head = tableHead(t, m)
            val rows = t.rows.map { row(t, it, m) }
            addKeepingWith(heading, PdfBlock.Paragraph("", head.height + (rows.firstOrNull()?.height ?: 0f)))
            add(head, gapBefore = false)
            for (r in rows) {
                if (y + r.height > PdfLayout.BOTTOM) {
                    newPage()
                    add(head, gapBefore = false)
                }
                add(r, gapBefore = false)
            }
        }

        doc.official?.takeIf { it.rows.isNotEmpty() }?.let { table(it) }

        val lookHeading = PdfBlock.Heading(doc.lookTitle, PdfLayout.HEADING_H)
        val looks = doc.looks.map { paragraph(it, PdfLayout.BODY, m) }
        addKeepingWith(lookHeading, looks.firstOrNull() ?: PdfBlock.Paragraph("", 0f))
        looks.forEach { add(it, gapBefore = false); y += 3f }

        table(doc.logbook)

        val disclaimer = paragraph(doc.disclaimer, PdfLayout.DISCLAIMER, m, small = true)
        if (y + PdfLayout.GAP + disclaimer.height > PdfLayout.BOTTOM) newPage()
        add(disclaimer)
        return pages
    }
}
