package io.github.eyalshimshi.qrscanner.create

import io.github.eyalshimshi.qrscanner.scan.BarcodeFormat
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.ceil

/**
 * Draws codes of every barcode template the way the app draws them (CodeImage's pixels; MaxiCode's
 * hexagons from MaxiCodeShape) into build/created-codes, with a manifest.json of what each holds.
 * The JVM has no zxing-cpp, so CI reads them with zxing-cpp's Python package, the same reader the app
 * scans with (.github/scripts/read-created-codes.py).
 */
class CreatedCodesTest {

    /** [formats]: the names zxing-cpp may report, lowercase letters and digits only. */
    private class Sample(val template: Template, val input: String, vararg val formats: String)

    private val samples = listOf(
        // A control: ZXing's QR writer, which the app has always used.
        Sample(Template.TEXT, "QR Scanner", "qrcode", "qrcodemodel2"),
        Sample(Template.DATA_MATRIX, "QR Scanner 1.0", "datamatrix"),
        Sample(Template.AZTEC, "QR Scanner 1.0", "aztec", "azteccode"),
        Sample(Template.PDF_417, "QR Scanner 1.0", "pdf417"),
        Sample(Template.MICRO_QR, "12345", "microqrcode"),
        Sample(Template.MICRO_QR, "HELLO 42", "microqrcode"),
        Sample(Template.MICRO_QR, "Hi there!", "microqrcode"),
        Sample(Template.RMQR, "0123456789", "rmqrcode"),
        Sample(Template.RMQR, "https://github.com/EyalShimshi/qr-scanner", "rmqrcode"),
        Sample(Template.RMQR, "QR Scanner ".repeat(10).trim(), "rmqrcode"),
        // Not ASCII: UTF-8 behind ECI 26.
        Sample(Template.RMQR, "\u05E9\u05DC\u05D5\u05DD caf\u00e9 \uD83D\uDE00", "rmqrcode"),
        Sample(Template.MICRO_PDF_417, "QR Scanner 1.0", "micropdf417"),
        Sample(Template.MICRO_PDF_417, "12345678901234567890", "micropdf417"),
        Sample(Template.MICRO_PDF_417, "The quick brown fox jumps over the lazy dog. 0123456789", "micropdf417"),
        // Latin-1 behind ECI 3, and other text as UTF-8 behind ECI 26.
        Sample(Template.MICRO_PDF_417, "Gr\u00fc\u00dfe, \u00b15 \u00b0C", "micropdf417"),
        Sample(Template.MICRO_PDF_417, "\u05E9\u05DC\u05D5\u05DD \uD83D\uDE00", "micropdf417"),
        Sample(Template.MAXICODE, "QR Scanner 1.0", "maxicode"),
        Sample(Template.MAXICODE, "Hello, MaxiCode! 123456789", "maxicode"),
        Sample(Template.MAXICODE, "Caf\u00e9 au lait, 25\u00b0C, \u00a35", "maxicode"),
        Sample(Template.MAXICODE, "1Z999AA10123456784 - The quick brown fox jumps over the lazy dog", "maxicode"),
        Sample(Template.EAN_13, "400638133393", "ean13"),
        Sample(Template.EAN_8, "9638507", "ean8"),
        // zxing-cpp 3.1.1 reports UPC-A as EAN-13.
        Sample(Template.UPC_A, "03600029145", "upca", "ean13"),
        Sample(Template.UPC_E, "01234565", "upce"),
        Sample(Template.ISBN, "0-306-40615-2", "isbn", "ean13"),
        Sample(Template.DATA_BAR, "0950110153000", "databar", "databaromni"),
        Sample(Template.DATA_BAR, "0001234567890", "databar", "databaromni"),
        Sample(Template.DATA_BAR_LIMITED, "1501234567890", "databarltd", "databarlimited"),
        Sample(Template.DATA_BAR_LIMITED, "0001234567890", "databarltd", "databarlimited"),
        Sample(Template.DATA_BAR_EXPANDED, "(01)98898765432106(3202)012345(15)991231", "databarexp", "databarexpanded"),
        Sample(Template.DATA_BAR_EXPANDED, "(01)09501101530003(10)AB-123", "databarexp", "databarexpanded"),
        Sample(Template.DATA_BAR_EXPANDED, "(10)ABC123(21)XYZ", "databarexp", "databarexpanded"),
        // An FNC1 after letters, which ZXing's Java reader gets wrong.
        Sample(Template.DATA_BAR_EXPANDED, "(10)ABC(21)XYZ", "databarexp", "databarexpanded"),
        Sample(Template.CODE_128, "QR Scanner, v1.0!", "code128"),
        Sample(Template.GS1_128, "(01)09501101530003(17)251231(10)AB12", "code128"),
        Sample(Template.ITF, "1234567890", "itf"),
        Sample(Template.ITF_14, "0001234567890", "itf14", "itf"),
        Sample(Template.CODE_39, "QR-SCANNER 1.0", "code39", "code39std", "code39standard"),
        Sample(Template.CODE_39_FULL_ASCII, "Hello, World!", "code39ext", "code39extended"),
        // Looks like Full ASCII pairs ("%O", "+A"), so it's written with pairs to read back as typed.
        Sample(Template.CODE_39_FULL_ASCII, "50%OFF+A", "code39ext", "code39extended"),
        Sample(Template.CODE_93, "QR SCANNER-1.0", "code93"),
        Sample(Template.CODABAR, "A40156B", "codabar"),
        Sample(Template.TELEPEN, "Telepen 123", "telepen", "telepenalpha"),
        Sample(Template.TELEPEN, "ABC-abc~!", "telepen", "telepenalpha"),
        Sample(Template.CODE_32, "12345678", "code32"),
        Sample(Template.CODE_32, "01234567", "code32"),
        Sample(Template.PZN, "0458508", "pzn", "pharmazentralnummer"),
    )

    @Test
    fun everyBarcodeTemplateHasASample() {
        val covered = samples.map { it.template }.toSet()
        val missing = Template.entries.filter { !it.isQrTemplate && it !in covered }
        assertTrue("Add read-back samples for $missing", missing.isEmpty())
    }

    @Test
    fun drawEveryFormat() {
        System.setProperty("java.awt.headless", "true")
        val folder = File("build/created-codes")
        folder.deleteRecursively()
        folder.mkdirs()
        val manifest = StringBuilder("[\n")
        samples.forEachIndexed { index, sample ->
            val check = BarcodeInput.check(sample.template, sample.input)
            assertTrue("${sample.template} \"${sample.input}\": $check", check.isValid)
            val payload = check.content!!
            val format = sample.template.format
            val matrix = CodeEncoder.encode(payload, format)
            val name = String.format(java.util.Locale.US, "%02d-%s.png", index, sample.template.name.lowercase().replace('_', '-'))
            ImageIO.write(draw(matrix, format), "png", File(folder, name))
            if (index > 0) manifest.append(",\n")
            // EAN/UPC are compared as one number, as the app's self-check does (CodeImage.matches).
            val number = if (format.isProductCode) CodeImage.retailNumber(format, payload) else null
            manifest.append("""  {"file": ${json(name)}, "format": ${json(format.name)}, "text": ${json(payload)}, "number": ${number?.let(::json) ?: "null"}, "formats": [${sample.formats.joinToString { json(it) }}]}""")
        }
        manifest.append("\n]\n")
        File(folder, "manifest.json").writeText(manifest.toString())
    }


    private fun draw(matrix: CodeMatrix, format: BarcodeFormat): BufferedImage {
        if (format == BarcodeFormat.MAXICODE) return drawMaxiCode(matrix)
        val raster = CodeImage.raster(matrix, format)
        val image = BufferedImage(raster.width, raster.height, BufferedImage.TYPE_INT_RGB)
        image.setRGB(0, 0, raster.width, raster.height, raster.pixels, 0, raster.width)
        return image
    }

    /** MaxiCode as CodeImage draws it on Android: smoothed hexagons and rings. */
    private fun drawMaxiCode(matrix: CodeMatrix, targetWidth: Int = 1000): BufferedImage {
        val quiet = CodeEncoder.quietZone(BarcodeFormat.MAXICODE)
        val x = targetWidth / (MaxiCodeShape.WIDTH + 2f * quiet)
        val margin = quiet * x
        val width = ceil(MaxiCodeShape.WIDTH * x + 2 * margin).toInt()
        val height = ceil(MaxiCodeShape.HEIGHT * x + 2 * margin).toInt()
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color.WHITE
        g.fillRect(0, 0, width, height)
        g.color = Color.BLACK
        MaxiCodeShape.forEachHexagon(matrix) { corners ->
            val hexagon = Path2D.Float()
            hexagon.moveTo(margin + corners[0] * x, margin + corners[1] * x)
            for (i in 2 until corners.size step 2) hexagon.lineTo(margin + corners[i] * x, margin + corners[i + 1] * x)
            hexagon.closePath()
            g.fill(hexagon)
        }
        g.stroke = BasicStroke(MaxiCodeShape.RING_WIDTH * x)
        for (radius in MaxiCodeShape.RING_RADII) {
            val r = radius * x
            g.draw(Ellipse2D.Float(margin + MaxiCodeShape.BULLSEYE_X * x - r, margin + MaxiCodeShape.BULLSEYE_Y * x - r, 2 * r, 2 * r))
        }
        g.dispose()
        return image
    }

    private fun json(s: String): String = buildString {
        append('"')
        for (c in s) {
            when {
                c == '"' || c == '\\' -> append('\\').append(c)
                c < ' ' -> append(String.format(java.util.Locale.US, "\\u%04x", c.code))
                else -> append(c)
            }
        }
        append('"')
    }
}
