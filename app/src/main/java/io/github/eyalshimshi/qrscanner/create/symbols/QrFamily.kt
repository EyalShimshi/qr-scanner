/*
 * Parts shared by MicroQrEncoder and RmqrEncoder.
 *
 * Ported from zint's backend/qr.c and backend/qr.h (https://github.com/zint/zint, BSD-3-Clause,
 * Copyright (C) 2008-2026 Robin Stuart, Copyright (C) 2006 Kentaro Fukuchi) and checked against
 * zxing-cpp 3.1.1's core/src/qrcode (https://github.com/zxing-cpp/zxing-cpp, Apache-2.0), the
 * reader that decodes these codes.
 */
package io.github.eyalshimshi.qrscanner.create.symbols

import com.google.zxing.common.reedsolomon.GenericGF
import com.google.zxing.common.reedsolomon.ReedSolomonEncoder

/** The data modes these encoders use. A code holds its whole text in one mode. */
internal enum class QrMode { NUMERIC, ALPHANUMERIC, BYTE }

/** A growing run of bits, most significant bit first. */
internal class QrBits {

    private var bits = BooleanArray(128)

    var size = 0
        private set

    /** Appends the [count] low bits of [value]. */
    fun append(value: Int, count: Int) {
        for (i in count - 1 downTo 0) {
            if (size == bits.size) bits = bits.copyOf(2 * size)
            bits[size++] = ((value ushr i) and 1) == 1
        }
    }

    operator fun get(index: Int): Boolean = bits[index]

    /** The [count] bits from [start], as a number. */
    fun read(start: Int, count: Int): Int {
        var value = 0
        for (i in start until start + count) value = (value shl 1) or (if (bits[i]) 1 else 0)
        return value
    }
}

internal object QrFamily {

    /** ISO/IEC 18004 Table 5: the alphanumeric mode's characters, in value order. */
    private const val ALPHANUMERIC = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ \$%*+-./:"

    /** Bits for the digits after the last group of three: none, one or two digits. */
    private val NUMERIC_REST_BITS = intArrayOf(0, 4, 7)

    /** One mode for all of [text]: numeric for digits only, else alphanumeric if Table 5 has it all, else byte. */
    fun modeOf(text: String): QrMode = when {
        text.all { it in '0'..'9' } -> QrMode.NUMERIC
        text.all { ALPHANUMERIC.indexOf(it) >= 0 } -> QrMode.ALPHANUMERIC
        else -> QrMode.BYTE
    }

    /** Bits that [count] characters (bytes, in byte mode) take after the mode and count indicators. */
    fun dataBits(mode: QrMode, count: Int): Int = when (mode) {
        QrMode.NUMERIC -> 10 * (count / 3) + NUMERIC_REST_BITS[count % 3]
        QrMode.ALPHANUMERIC -> 11 * (count / 2) + 6 * (count % 2)
        QrMode.BYTE -> 8 * count
    }

    /** Appends [text] in [mode] (ISO/IEC 18004 7.4.4 to 7.4.6); byte mode appends [bytes] instead. */
    fun appendData(bits: QrBits, mode: QrMode, text: String, bytes: ByteArray) {
        when (mode) {
            QrMode.NUMERIC -> {
                var i = 0
                while (i < text.length) {
                    val n = minOf(3, text.length - i)
                    bits.append(text.substring(i, i + n).toInt(), 3 * n + 1)
                    i += n
                }
            }
            QrMode.ALPHANUMERIC -> {
                var i = 0
                while (i + 1 < text.length) {
                    bits.append(45 * ALPHANUMERIC.indexOf(text[i]) + ALPHANUMERIC.indexOf(text[i + 1]), 11)
                    i += 2
                }
                if (i < text.length) bits.append(ALPHANUMERIC.indexOf(text[i]), 6)
            }
            QrMode.BYTE -> for (b in bytes) bits.append(b.toInt() and 0xFF, 8)
        }
    }

    /** The [count] Reed-Solomon codewords for [data], over QR Code's GF(256) (ISO/IEC 18004 7.5.2). */
    fun errorCorrection(data: IntArray, count: Int): IntArray {
        val message = data.copyOf(data.size + count)
        ReedSolomonEncoder(GenericGF.QR_CODE_FIELD_256).encode(message, count)
        return message.copyOfRange(data.size, message.size)
    }

    /**
     * Puts [bits] into the modules that aren't [function] modules, two columns at a time from
     * column [startX] leftwards: up the first pair, down the next, and so on (ISO/IEC 18004 7.7.3).
     * Modules after the last bit stay light; the data mask still applies to them.
     */
    fun place(width: Int, height: Int, function: BooleanArray, dark: BooleanArray, bits: QrBits, startX: Int) {
        var next = 0
        var upward = true
        var x = startX
        while (x > 0) {
            for (row in 0 until height) {
                val y = if (upward) height - 1 - row else row
                for (column in x downTo x - 1) {
                    val i = y * width + column
                    if (!function[i]) {
                        dark[i] = next < bits.size && bits[next]
                        next++
                    }
                }
            }
            upward = !upward
            x -= 2
        }
        check(next >= bits.size) { "${bits.size} bits don't fit in $next modules" }
    }
}
