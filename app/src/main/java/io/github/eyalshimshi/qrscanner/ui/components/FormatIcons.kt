package io.github.eyalshimshi.qrscanner.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.eyalshimshi.qrscanner.create.Template
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Icons shaped like each barcode, so a format is recognized by its look (SPEC-02 §5.5): QR-family
 * finders, Data Matrix's L border, Aztec's bullseye, PDF417's stacked rows, MaxiCode's rings and dots,
 * retail guard bars, ITF-14's bearer frame, and the bar rhythm of each linear code. Drawn on the
 * same 24-unit grid as the Material icons; the dots are a fixed pattern, not real data.
 */
object FormatIcons {

    fun of(template: Template): ImageVector = when (template) {
        Template.DATA_MATRIX -> DataMatrix
        Template.AZTEC -> Aztec
        Template.PDF_417 -> Pdf417
        Template.MICRO_QR -> MicroQr
        Template.RMQR -> Rmqr
        Template.MICRO_PDF_417 -> MicroPdf417
        Template.MAXICODE -> MaxiCode
        Template.EAN_13, Template.UPC_A -> Retail
        Template.EAN_8, Template.UPC_E -> RetailShort
        Template.ISBN -> Isbn
        Template.DATA_BAR -> DataBar
        Template.DATA_BAR_LIMITED -> DataBarLimited
        Template.DATA_BAR_EXPANDED -> DataBarExpanded
        Template.CODE_128, Template.GS1_128 -> Code128
        Template.CODE_93 -> Code93
        Template.ITF -> Itf
        Template.ITF_14 -> Itf14
        Template.CODE_39, Template.CODE_39_FULL_ASCII, Template.CODE_32, Template.PZN -> Code39
        Template.CODABAR -> Codabar
        Template.TELEPEN -> Telepen
        else -> AppIcons.QrCode
    }

    /** A solid L on the left and bottom, dashed timing on the top and right. */
    private val DataMatrix by lazy {
        cells("DataMatrix", 12, 12) { x, y ->
            when {
                x == 0 || y == 11 -> true
                y == 0 -> x % 2 == 0
                x == 11 -> y % 2 == 1
                else -> dots(x, y, 1)
            }
        }
    }

    /** A square bullseye in the middle. */
    private val Aztec by lazy {
        cells("Aztec", 15, 15) { x, y ->
            when (max(abs(x - 7), abs(y - 7))) {
                0, 2, 4 -> true
                1, 3 -> false
                5 -> (x <= 3 && y <= 3) || (x >= 11 && y <= 3 && x + y <= 15) || (x >= 12 && y >= 12)
                else -> dots(x, y, 2)
            }
        }
    }

    /** One finder in the corner, with timing marks along the top and the left. */
    private val MicroQr by lazy {
        cells("MicroQr", 11, 11) { x, y ->
            when {
                x < 7 && y < 7 -> max(abs(x - 3), abs(y - 3)) != 2
                (x == 7 && y <= 7) || (y == 7 && x <= 7) -> false
                y == 0 -> x % 2 == 0
                x == 0 -> y % 2 == 0
                else -> dots(x, y, 3)
            }
        }
    }

    /** A wide strip: a finder on the left, a smaller one at the far end, timing along the edges. */
    private val Rmqr by lazy {
        cells("Rmqr", 27, 7) { x, y ->
            when {
                x < 7 -> max(abs(x - 3), abs(y - 3)) != 2
                x == 7 -> false
                x >= 22 && y >= 2 -> max(abs(x - 24), abs(y - 4)) != 1
                y == 0 || y == 6 -> x % 2 == 0
                else -> dots(x, y, 4)
            }
        }
    }

    /** Wide stacked rows between a start and a stop pattern. */
    private val Pdf417 by lazy {
        cells("Pdf417", 34, 12) { x, y ->
            when {
                x <= 4 -> "##.#."[x] == '#'
                x >= 29 -> ".#.##"[x - 29] == '#'
                else -> dots(x, y / 3, 5)
            }
        }
    }

    /** Narrower and taller rows, with row-address columns on both sides. */
    private val MicroPdf417 by lazy {
        cells("MicroPdf417", 18, 16) { x, y ->
            when (x) {
                3, 14 -> false
                0, 17 -> true
                else -> dots(x, y / 2, 6)
            }
        }
    }

    /** Three rings in the middle and rows of dots around them. */
    private val MaxiCode by lazy {
        val path = StringBuilder()
        for ((outer, inner) in listOf(4.6f to 3.7f, 3.0f to 2.1f, 1.4f to 0.6f)) {
            path.circle(12f, 12f, outer, clockwise = true)
            path.circle(12f, 12f, inner, clockwise = false)
        }
        var row = 0
        var y = 1.8f
        while (y < 22.5f) {
            var column = 0
            var x = if (row % 2 == 0) 1.6f else 2.4f
            while (x < 22.6f) {
                if (hypot(x - 12f, y - 12f) > 5.6f && dots(column, row, 7)) path.circle(x, y, 0.62f, clockwise = true)
                x += 1.6f
                column++
            }
            y += 1.4f
            row++
        }
        icon("MaxiCode", path.toString())
    }

    /** EAN-13 and UPC-A: guard bars reaching below the others. */
    private val Retail by lazy {
        bars("Retail", "111" + "3211" + "2221" + "2122" + "1411" + "11111" + "1132" + "1231" + "4111" + "1312" + "111", 4f, 17f, setOf(0, 1, 10, 11, 20, 21), 20f)
    }

    /** EAN-8 and UPC-E: the same, shorter. */
    private val RetailShort by lazy {
        bars("RetailShort", "111" + "3211" + "1411" + "11111" + "1132" + "4111" + "111", 4f, 17f, setOf(0, 1, 6, 7, 12, 13), 20f, left = 5f, right = 19f)
    }

    /** Retail bars under an open book. */
    private val Isbn by lazy {
        bars(
            "Isbn", "111" + "3211" + "2221" + "1411" + "11111" + "1132" + "1231" + "1312" + "111", 11f, 19f, setOf(0, 1, 8, 9, 16, 17), 21f,
            extra = "M5,3.5L11.4,4.6V9.4L5,8.3Z" + "M12.6,4.6L19,3.5V8.3L12.6,9.4Z",
        )
    }

    /** DataBar: short and wide, with wide finder elements. */
    private val DataBar by lazy {
        bars("DataBar", "11" + "2113121" + "1" + "38211" + "1421131" + "2" + "1311412" + "11239" + "2111122" + "11", 8f, 16f, left = 1f, right = 23f)
    }

    private val DataBarLimited by lazy {
        bars("DataBarLimited", "11" + "131131211" + "12" + "111113231" + "11" + "131111212" + "11", 9.5f, 14.5f, left = 1f, right = 23f)
    }

    private val DataBarExpanded by lazy {
        bars("DataBarExpanded", "11" + "3121122" + "8311" + "1213112" + "1131" + "2211211" + "1148" + "1312211" + "11", 9f, 15f, left = 1f, right = 23f)
    }

    /** Code 128: bars and spaces of four widths. */
    private val Code128 by lazy { bars("Code128", "211214" + "131222" + "212213" + "2331112", 5f, 19f) }

    private val Code93 by lazy { bars("Code93", "111141" + "131112" + "112113" + "1111411", 5f, 19f) }

    /** ITF: wide and narrow bars in pairs. */
    private val Itf by lazy { bars("Itf", "1111" + "3113111131" + "1311131131" + "311", 5f, 19f) }

    /** ITF-14: ITF inside a bearer frame. */
    private val Itf14 by lazy {
        bars(
            "Itf14", "1111" + "3113111131" + "1311131131" + "311", 7.6f, 16.4f, left = 4.4f, right = 19.6f,
            extra = "M1,4H23V20H1Z" + "M2.6,5.6V18.4H21.4V5.6Z",
        )
    }

    /** Code 39 and its relatives: narrow and wide bars with a gap between characters. */
    private val Code39 by lazy { bars("Code39", "1311311111" + "3111131111" + "1311311111", 5f, 19f) }

    private val Codabar by lazy { bars("Codabar", "1111331" + "1" + "1131131" + "1" + "3131111", 5f, 19f) }

    /** Telepen: mostly narrow bars. */
    private val Telepen by lazy { bars("Telepen", "1111111111" + "33" + "31313131" + "1131313111" + "331111", 5f, 19f) }

    /** A fixed pattern that looks like data: about 40% dark. */
    private fun dots(x: Int, y: Int, seed: Int): Boolean = ((x * 73856093) xor (y * 19349663) xor (seed * 83492791)).ushr(7) % 5 < 2

    /** A grid of [columns] × [rows] cells, [dark] ones filled, centered in the icon with a 1-unit margin. */
    private fun cells(name: String, columns: Int, rows: Int, dark: (x: Int, y: Int) -> Boolean): ImageVector {
        val cell = 22f / max(columns, rows)
        val left = (24f - columns * cell) / 2f
        val top = (24f - rows * cell) / 2f
        val path = StringBuilder()
        for (y in 0 until rows) {
            var x = 0
            while (x < columns) {
                if (!dark(x, y)) {
                    x++
                    continue
                }
                val start = x
                while (x < columns && dark(x, y)) x++
                path.rect(left + start * cell, top + y * cell, (x - start) * cell, cell)
            }
        }
        return icon(name, path.toString())
    }

    /**
     * Bars and spaces of the given relative [widths] (alternating, starting with a bar) between
     * [left] and [right], from [top] to [bottom]; the bars numbered in [long] reach [longBottom].
     */
    private fun bars(
        name: String,
        widths: String,
        top: Float,
        bottom: Float,
        long: Set<Int> = emptySet(),
        longBottom: Float = bottom,
        left: Float = 2f,
        right: Float = 22f,
        extra: String = "",
    ): ImageVector {
        val unit = (right - left) / widths.sumOf { it - '0' }
        val path = StringBuilder(extra)
        var x = left
        var bar = 0
        widths.forEachIndexed { index, c ->
            val width = (c - '0') * unit
            if (index % 2 == 0) {
                path.rect(x, top, width, (if (bar in long) longBottom else bottom) - top)
                bar++
            }
            x += width
        }
        return icon(name, path.toString())
    }

    private fun StringBuilder.rect(x: Float, y: Float, width: Float, height: Float) {
        append(String.format(Locale.US, "M%.3f,%.3fh%.3fv%.3fh%.3fz", x, y, width, height, -width))
    }

    /** A circle; one drawn the other way inside it cuts a hole (a ring). */
    private fun StringBuilder.circle(x: Float, y: Float, r: Float, clockwise: Boolean) {
        val sweep = if (clockwise) 1 else 0
        append(String.format(Locale.US, "M%.3f,%.3fa%.3f,%.3f 0 1,%d %.3f,0a%.3f,%.3f 0 1,%d %.3f,0z", x - r, y, r, r, sweep, 2 * r, r, r, sweep, -2 * r))
    }
}
