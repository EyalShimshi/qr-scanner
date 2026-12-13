package io.github.eyalshimshi.qrscanner.create

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import kotlin.math.ceil
import kotlin.math.max

/** Black-on-white ARGB [pixels], row by row. */
internal class Raster(val width: Int, val height: Int, val pixels: IntArray)

/** Draws a [CodeMatrix] as a black-on-white bitmap with its quiet zone, in whole pixels per module. */
object CodeImage {

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    /** An ITF symbol of 14 digits (ITF-14) is 135 modules wide: it gets bearer bars. */
    private const val ITF14_MODULES = 135

    /** Bearer bars' thickness in modules (GS1: at least twice the narrow bar; 4.8 mm is typical). */
    private const val BEARER = 4

    /** Renders [matrix] about [targetWidth] pixels wide. Linear codes get bars 35% as tall as wide. */
    fun render(matrix: CodeMatrix, format: BarcodeFormat, targetWidth: Int = 1000): Bitmap {
        if (format == BarcodeFormat.MAXICODE) return renderMaxiCode(matrix, targetWidth)
        val raster = raster(matrix, format, targetWidth)
        return Bitmap.createBitmap(raster.pixels, raster.width, raster.height, Bitmap.Config.ARGB_8888)
    }

    /** [render]'s pixels, for every format but MaxiCode (whose hexagons are drawn smoothed). */
    internal fun raster(matrix: CodeMatrix, format: BarcodeFormat, targetWidth: Int = 1000): Raster {
        val quiet = CodeEncoder.quietZone(format)
        val columns = matrix.width + 2 * quiet
        val module = max(1, targetWidth / columns)
        val width = columns * module
        return if (format.isLinear) {
            val barHeight = max(module * 24, (width * 0.35f).toInt())
            val margin = module * 6
            // ITF-14's bearer bars run along the top and bottom of the bars, across the quiet zones.
            val bearer = if (format == BarcodeFormat.ITF && matrix.width == ITF14_MODULES) module * BEARER else 0
            val height = barHeight + 2 * margin + 2 * bearer
            val pixels = IntArray(width * height) { WHITE }
            for (x in 0 until matrix.width) {
                if (!matrix[x, 0]) continue
                val left = (quiet + x) * module
                for (y in margin + bearer until margin + bearer + barHeight) {
                    val row = y * width
                    for (dx in 0 until module) pixels[row + left + dx] = BLACK
                }
            }
            if (bearer > 0) {
                for (y in (margin until margin + bearer) + (margin + bearer + barHeight until margin + 2 * bearer + barHeight)) {
                    pixels.fill(BLACK, y * width, (y + 1) * width)
                }
            }
            Raster(width, height, pixels)
        } else {
            val rows = matrix.height + 2 * quiet
            val height = rows * module
            val pixels = IntArray(width * height) { WHITE }
            for (y in 0 until matrix.height) {
                for (x in 0 until matrix.width) {
                    if (!matrix[x, y]) continue
                    val left = (quiet + x) * module
                    val top = (quiet + y) * module
                    for (dy in 0 until module) {
                        val row = (top + dy) * width
                        for (dx in 0 until module) pixels[row + left + dx] = BLACK
                    }
                }
            }
            Raster(width, height, pixels)
        }
    }

    /** MaxiCode's hexagons and bullseye ([MaxiCodeShape]), X = [targetWidth] / (30 + quiet zones). */
    private fun renderMaxiCode(matrix: CodeMatrix, targetWidth: Int): Bitmap {
        val quiet = CodeEncoder.quietZone(BarcodeFormat.MAXICODE)
        val x = targetWidth / (MaxiCodeShape.WIDTH + 2f * quiet)
        val margin = quiet * x
        val width = ceil(MaxiCodeShape.WIDTH * x + 2 * margin).toInt()
        val height = ceil(MaxiCodeShape.HEIGHT * x + 2 * margin).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BLACK }
        val hexagon = Path()
        MaxiCodeShape.forEachHexagon(matrix) { corners ->
            hexagon.reset()
            hexagon.moveTo(margin + corners[0] * x, margin + corners[1] * x)
            for (i in 2 until corners.size step 2) hexagon.lineTo(margin + corners[i] * x, margin + corners[i + 1] * x)
            hexagon.close()
            canvas.drawPath(hexagon, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = MaxiCodeShape.RING_WIDTH * x
        for (radius in MaxiCodeShape.RING_RADII) {
            canvas.drawCircle(margin + MaxiCodeShape.BULLSEYE_X * x, margin + MaxiCodeShape.BULLSEYE_Y * x, radius * x, paint)
        }
        return bitmap
    }

    /** A bitmap of [bars] with [caption] (the code's text) below, for linear codes. */
    fun withCaption(bars: Bitmap, caption: String): Bitmap {
        val textSize = bars.width / 14f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BLACK
            this.textSize = textSize
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
        val extra = (textSize * 1.6f).toInt()
        val result = Bitmap.createBitmap(bars.width, bars.height + extra, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bars, 0f, 0f, null)
        val shown = if (caption.length > 48) caption.take(47) + "…" else caption
        canvas.drawText(shown, bars.width / 2f, bars.height + textSize * 0.9f, paint)
        return result
    }

    /**
     * Whether the scanner read back what was encoded. EAN/UPC may gain their check digit, and
     * Codabar's start and stop letters may or may not be reported.
     */
    fun matches(format: BarcodeFormat, payload: String, read: String): Boolean {
        if (read == payload) return true
        return when (format) {
            BarcodeFormat.CODABAR -> stripGuards(read) == stripGuards(payload)
            BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E ->
                read.trimStart('0') == payload.trimStart('0') || (read.length == payload.length + 1 && read.startsWith(payload))
            else -> false
        }
    }

    private fun stripGuards(s: String): String = s.uppercase().trim('A', 'B', 'C', 'D', 'T', 'N', '*', 'E')
}
