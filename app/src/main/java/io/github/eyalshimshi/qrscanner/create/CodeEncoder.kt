package io.github.eyalshimshi.qrscanner.create

import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.datamatrix.encoder.SymbolShapeHint
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import java.util.EnumMap

/** A code's modules: one cell per module, no quiet zone. Linear codes are one row high. */
class CodeMatrix(val width: Int, val height: Int, private val bits: BooleanArray) {

    operator fun get(x: Int, y: Int): Boolean = bits[y * width + x]

    companion object {
        fun from(matrix: BitMatrix): CodeMatrix {
            val bits = BooleanArray(matrix.width * matrix.height)
            for (y in 0 until matrix.height) {
                for (x in 0 until matrix.width) bits[y * matrix.width + x] = matrix.get(x, y)
            }
            return CodeMatrix(matrix.width, matrix.height, bits)
        }
    }
}

/** Thrown when the content doesn't fit the format (too long, or characters the format can't hold). */
class EncodeException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Creates codes with ZXing's writers, using the hints checked in ZXing 3.5.4 (SPEC-03 §6). */
object CodeEncoder {

    fun encode(content: String, format: BarcodeFormat): CodeMatrix {
        val zxingFormat = toZxing(format) ?: throw EncodeException("QR Scanner can't create $format")
        val ascii = content.all { it.code < 128 }
        val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
        // No quiet zone here: CodeImage adds the right one for each format.
        hints[EncodeHintType.MARGIN] = 0
        when (format) {
            BarcodeFormat.QR_CODE -> {
                hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.M
                if (!ascii) hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
            }
            BarcodeFormat.DATA_MATRIX -> {
                // Square symbols, as people expect; ZXing would pick rectangles for some lengths.
                hints[EncodeHintType.DATA_MATRIX_SHAPE] = SymbolShapeHint.FORCE_SQUARE
                if (!ascii) {
                    // Data Matrix honors a character set only on its compact (minimal) encoding path.
                    hints[EncodeHintType.DATA_MATRIX_COMPACT] = true
                    hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
                }
            }
            BarcodeFormat.AZTEC, BarcodeFormat.PDF_417 -> if (!ascii) hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
            else -> Unit
        }
        val matrix = try {
            MultiFormatWriter().encode(content, zxingFormat, 0, 0, hints)
        } catch (e: WriterException) {
            if (format != BarcodeFormat.QR_CODE) throw EncodeException(e.message ?: "Can't encode", e)
            // Long text: the lowest error correction holds the most data.
            hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.L
            try {
                MultiFormatWriter().encode(content, zxingFormat, 0, 0, hints)
            } catch (again: WriterException) {
                throw EncodeException(again.message ?: "Can't encode", again)
            }
        } catch (e: IllegalArgumentException) {
            throw EncodeException(e.message ?: "Can't encode", e)
        } catch (e: IllegalStateException) {
            throw EncodeException(e.message ?: "Can't encode", e)
        }
        return CodeMatrix.from(matrix)
    }

    fun toZxing(format: BarcodeFormat): com.google.zxing.BarcodeFormat? = when (format) {
        BarcodeFormat.QR_CODE -> com.google.zxing.BarcodeFormat.QR_CODE
        BarcodeFormat.AZTEC -> com.google.zxing.BarcodeFormat.AZTEC
        BarcodeFormat.DATA_MATRIX -> com.google.zxing.BarcodeFormat.DATA_MATRIX
        BarcodeFormat.PDF_417 -> com.google.zxing.BarcodeFormat.PDF_417
        BarcodeFormat.EAN_13 -> com.google.zxing.BarcodeFormat.EAN_13
        BarcodeFormat.EAN_8 -> com.google.zxing.BarcodeFormat.EAN_8
        BarcodeFormat.UPC_A -> com.google.zxing.BarcodeFormat.UPC_A
        BarcodeFormat.UPC_E -> com.google.zxing.BarcodeFormat.UPC_E
        BarcodeFormat.CODE_128 -> com.google.zxing.BarcodeFormat.CODE_128
        BarcodeFormat.CODE_39 -> com.google.zxing.BarcodeFormat.CODE_39
        BarcodeFormat.CODE_93 -> com.google.zxing.BarcodeFormat.CODE_93
        BarcodeFormat.ITF -> com.google.zxing.BarcodeFormat.ITF
        BarcodeFormat.CODABAR -> com.google.zxing.BarcodeFormat.CODABAR
        else -> null
    }

    /** Whether a history entry of [format] can be drawn again from its text. */
    fun canDraw(format: BarcodeFormat): Boolean = toZxing(format) != null

    /** Quiet zone in modules: what each format's specification asks for. */
    fun quietZone(format: BarcodeFormat): Int = when {
        format == BarcodeFormat.QR_CODE -> 4
        !format.isLinear -> 2
        else -> 10
    }
}
