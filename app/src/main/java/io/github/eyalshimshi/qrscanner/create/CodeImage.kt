package io.github.eyalshimshi.qrscanner.create

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import kotlin.math.max

/** Draws a [CodeMatrix] as a black-on-white bitmap with its quiet zone, in whole pixels per module. */
object CodeImage {

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    /** Renders [matrix] about [targetWidth] pixels wide. Linear codes get bars 35% as tall as wide. */
    fun render(matrix: CodeMatrix, format: BarcodeFormat, targetWidth: Int = 1000): Bitmap {
        val quiet = CodeEncoder.quietZone(format)
        val columns = matrix.width + 2 * quiet
        val module = max(1, targetWidth / columns)
        val width = columns * module
        return if (format.isLinear) {
            val barHeight = max(module * 24, (width * 0.35f).toInt())
            val margin = module * 6
            val height = barHeight + 2 * margin
            val pixels = IntArray(width * height) { WHITE }
            for (x in 0 until matrix.width) {
                if (!matrix[x, 0]) continue
                val left = (quiet + x) * module
                for (y in margin until margin + barHeight) {
                    val row = y * width
                    for (dx in 0 until module) pixels[row + left + dx] = BLACK
                }
            }
            Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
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
            Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }
    }

    /** [bars] with [caption] printed under them, as on product barcodes; for shared and saved images. */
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
