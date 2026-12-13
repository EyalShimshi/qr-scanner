package io.github.eyalshimshi.qrscanner.create

import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.datamatrix.encoder.SymbolShapeHint
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.github.eyalshimshi.qrscanner.create.symbols.DataBarEncoder
import io.github.eyalshimshi.qrscanner.create.symbols.MaxiCodeEncoder
import io.github.eyalshimshi.qrscanner.create.symbols.MicroPdf417Encoder
import io.github.eyalshimshi.qrscanner.create.symbols.MicroQrEncoder
import io.github.eyalshimshi.qrscanner.create.symbols.RmqrEncoder
import io.github.eyalshimshi.qrscanner.create.symbols.TelepenEncoder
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

/**
 * Creates codes (SPEC-03 §6): ZXing's writers for the formats they know, with the hints checked in
 * ZXing 3.5.4, and QR Scanner's own encoders (`create/symbols/`) for the rest (SPEC.md D-32).
 */
object CodeEncoder {

    fun encode(content: String, format: BarcodeFormat): CodeMatrix = try {
        when (format) {
            BarcodeFormat.MICRO_QR_CODE -> MicroQrEncoder.encode(content)
            BarcodeFormat.RMQR_CODE -> RmqrEncoder.encode(content)
            BarcodeFormat.MICRO_PDF_417 -> MicroPdf417Encoder.encode(content)
            BarcodeFormat.MAXICODE -> MaxiCodeEncoder.encode(content)
            BarcodeFormat.DATA_BAR -> DataBarEncoder.omni(gtin(content))
            BarcodeFormat.DATA_BAR_LIMITED -> DataBarEncoder.limited(gtin(content))
            BarcodeFormat.DATA_BAR_EXPANDED -> DataBarEncoder.expanded(content)
            BarcodeFormat.TELEPEN -> TelepenEncoder.encode(content)
            BarcodeFormat.CODE_32 -> zxing(code32Symbol(content), BarcodeFormat.CODE_39)
            BarcodeFormat.PZN -> zxing(content, BarcodeFormat.CODE_39)
            BarcodeFormat.CODE_39_FULL_ASCII -> zxing(code39FullAscii(content), BarcodeFormat.CODE_39)
            // GS1 data in its printed form is GS1-128: FNC1 first, and after variable-length values.
            BarcodeFormat.CODE_128 -> Gs1Input.parse(content)?.takeIf { Gs1Input.problem(it) == null }
                ?.let { zxing(Gs1Input.FNC1 + Gs1Input.raw(it), format) }
                ?: zxing(content, format)
            else -> zxing(content, format)
        }
    } catch (e: EncodeException) {
        throw e
    } catch (e: RuntimeException) {
        // An encoder's own failure (a bug or an input it doesn't take) is reported like any other.
        throw EncodeException(e.message ?: "Can't encode", e)
    }

    /** The 14 digits of a GTIN written "(01)…" (DataBar's text), or the digits as they are. */
    private fun gtin(content: String): String = content.filterNot { it.isWhitespace() }.removePrefix("(01)")

    /**
     * Code 32's Code 39 data: the 9 digits after the "A", in base 32 with the digits and the
     * consonants (no vowels), 6 characters (zxing-cpp's Code39Reader, DecodeCode32).
     */
    internal fun code32Symbol(content: String): String {
        val digits = content.trim().removePrefix("A")
        val number = digits.toLongOrNull()
        if (digits.length != 9 || number == null || number < 0) throw EncodeException("Code 32 holds 9 digits")
        val symbol = CharArray(6)
        var rest = number
        for (i in 5 downTo 0) {
            symbol[i] = CODE32_DIGITS[(rest % 32).toInt()]
            rest /= 32
        }
        return String(symbol)
    }

    private const val CODE32_DIGITS = "0123456789BCDFGHJKLMNPQRSTUVWXYZ"

    /**
     * [text] in Code 39's own characters, Full ASCII style (ISO/IEC 16388 Annex A, as ZXing's
     * Code39Writer converts it): digits, capitals, space, "-" and "." as they are, and a pair for
     * every other character ("+A" is "a", "/D" is "$"), so readers can't take "$", "%", "/" or "+"
     * followed by a capital for such a pair.
     */
    internal fun code39FullAscii(text: String): String = buildString {
        for (c in text) {
            when {
                c in '0'..'9' || c in 'A'..'Z' || c == ' ' || c == '-' || c == '.' -> append(c)
                c == '\u0000' -> append("%U")
                c == '@' -> append("%V")
                c == '`' -> append("%W")
                c.code in 1..26 -> append('$').append('A' + (c.code - 1))
                c.code in 27..31 -> append('%').append('A' + (c.code - 27))
                c in '!'..',' || c == '/' || c == ':' -> append('/').append('A' + (c.code - 33))
                c in ';'..'?' -> append('%').append('F' + (c.code - 59))
                c in '['..'_' -> append('%').append('K' + (c.code - 91))
                c in 'a'..'z' -> append('+').append('A' + (c.code - 97))
                c.code in 123..127 -> append('%').append('P' + (c.code - 123))
                else -> throw EncodeException("Code 39 Full ASCII holds ASCII characters only")
            }
        }
    }

    /** A ZXing writer's code. */
    private fun zxing(content: String, format: BarcodeFormat): CodeMatrix {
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
    fun canDraw(format: BarcodeFormat): Boolean = format.canCreate

    /** Quiet zone in modules: what each format's specification asks for. */
    fun quietZone(format: BarcodeFormat): Int = when {
        format == BarcodeFormat.QR_CODE -> 4
        !format.isLinear -> 2
        else -> 10
    }
}
