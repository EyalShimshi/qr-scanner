package io.github.eyalshimshi.qrscanner.create

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where MaxiCode's hexagons and bullseye go, in units of X, a hexagon's width. The geometry is
 * zint's (ISO/IEC 16023 Figure 8; zint `backend/vector.c`, BSD-3-Clause): hexagons X wide and
 * 2X/√3 tall, rows √3X/2 apart, odd rows shifted right by X/2 and one hexagon short; three dark rings
 * 9X across, centered 14.5X from the left and halfway down. Readers sample the hexagons' centers
 * inside the symbol's bounding box, so the drawing must keep these proportions.
 */
internal object MaxiCodeShape {

    const val COLUMNS = 30
    const val ROWS = 33
    const val WIDTH = 30f

    /** A hexagon's height: its corners are this far apart, top to bottom. */
    val TALL = 2f / sqrt(3f)
    private val ROW_PITCH = sqrt(3f) / 2f
    val HEIGHT = (ROWS - 1) * ROW_PITCH + TALL

    const val BULLSEYE_X = 14.5f
    val BULLSEYE_Y = HEIGHT / 2f

    /** The rings grow by this much in diameter, dark ring to dark ring and light to light. */
    private val RING_STEP = (9f - TALL) / 5f

    /** The dark rings' thickness. */
    val RING_WIDTH = RING_STEP / 2f

    /** The dark rings' radii, outermost first, measured to the middle of each ring's thickness. */
    val RING_RADII: List<Float> = listOf(5, 3, 1).map { (TALL + RING_STEP * it - RING_WIDTH) / 2f }

    /** A pointy-topped hexagon's corners around its center, x0, y0 … x5, y5, from the top. */
    private val CORNERS = FloatArray(12).also {
        for (corner in 0 until 6) {
            val angle = Math.toRadians(90.0 + 60.0 * corner)
            it[2 * corner] = (TALL / 2 * cos(angle)).toFloat()
            it[2 * corner + 1] = -(TALL / 2 * sin(angle)).toFloat()
        }
    }

    /** Calls [draw] with the corners (x0, y0 … x5, y5) of each dark hexagon of [matrix]. */
    fun forEachHexagon(matrix: CodeMatrix, draw: (FloatArray) -> Unit) {
        val corners = FloatArray(12)
        for (row in 0 until minOf(ROWS, matrix.height)) {
            val odd = row % 2 == 1
            val centerY = row * ROW_PITCH + TALL / 2f
            for (column in 0 until minOf(if (odd) COLUMNS - 1 else COLUMNS, matrix.width)) {
                if (!matrix[column, row]) continue
                val centerX = column + if (odd) 1f else 0.5f
                for (i in 0 until 12 step 2) {
                    corners[i] = centerX + CORNERS[i]
                    corners[i + 1] = centerY + CORNERS[i + 1]
                }
                draw(corners)
            }
        }
    }
}
