/*
 * Ported from two open-source projects, whose notices follow.
 *
 * zint, https://github.com/zint/zint (commit 556fa719), backend/maxicode.c: the minimal encodation
 * (Bue Jensen's, from BWIPP), the latch sequences, the padding and the error correction layout.
 * ZXing's tables below were checked against zint's backend/maxicode.h.
 *
 *   libzint - the open source barcode library
 *   Copyright (C) 2010-2026 Robin Stuart <rstuart114@gmail.com>
 *
 *   Redistribution and use in source and binary forms, with or without
 *   modification, are permitted provided that the following conditions
 *   are met:
 *
 *   1. Redistributions of source code must retain the above copyright
 *      notice, this list of conditions and the following disclaimer.
 *   2. Redistributions in binary form must reproduce the above copyright
 *      notice, this list of conditions and the following disclaimer in the
 *      documentation and/or other materials provided with the distribution.
 *   3. Neither the name of the project nor the names of its contributors
 *      may be used to endorse or promote products derived from this software
 *      without specific prior written permission.
 *
 *   THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 *   ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 *   IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 *   ARE DISCLAIMED.  IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE
 *   FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 *   DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS
 *   OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION)
 *   HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT
 *   LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY
 *   OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF
 *   SUCH DAMAGE.
 *
 *   SPDX-License-Identifier: BSD-3-Clause
 *
 * ZXing 3.5.4, https://github.com/zxing/zxing, core/src/main/java/com/google/zxing/maxicode/decoder/
 * BitMatrixParser.java (the module placement table) and DecodedBitStreamParser.java (the code sets).
 * Copyright 2011 ZXing authors. Licensed under the Apache License, Version 2.0
 * (http://www.apache.org/licenses/LICENSE-2.0).
 */
package io.github.eyalshimshi.qrscanner.create.symbols

import com.google.zxing.common.reedsolomon.GenericGF
import com.google.zxing.common.reedsolomon.ReedSolomonEncoder
import io.github.eyalshimshi.qrscanner.create.CodeMatrix
import io.github.eyalshimshi.qrscanner.create.EncodeException

/**
 * MaxiCode (ISO/IEC 16023) in mode 4, a standard symbol with standard error correction: 93 message
 * codewords of Latin-1 (ISO 8859-1) text, as few as zint's minimal encodation can use. That holds
 * 138 digits, 93 capitals (Code Set A), 92 lower-case letters, and less when the text switches sets.
 *
 * [encode]'s matrix is 30 × 33 modules with no quiet zone, and (x, y) is the hexagon in column x of
 * row y, as in ZXing's `maxicode/decoder/BitMatrixParser.java` and `MaxiCodeReader.extractPureBits`
 * (and zxing-cpp's `maxicode/MCBitMatrixParser.cpp` and `MCReader.cpp`):
 * - Row 0 is at the top. Even rows (0, 2, … 32) have 30 hexagons, x = 0…29. Odd rows (1, 3, … 31)
 *   are drawn half a module to the right and have 29, x = 0…28; x = 29 of an odd row is always false.
 * - In module widths (a hexagon's flat-to-flat width), hexagon (x, y) is centred x + 0.5 (even rows)
 *   or x + 1 (odd rows) from the symbol's left edge and y·√3/2 + 1/√3 from its top: rows are √3/2
 *   apart. The symbol is 30 wide and 32·√3/2 + 2/√3 ≈ 28.87 high (zint's `backend/vector.c`).
 * - The bullseye is centred where hexagon (14, 16) would be: 14.5 from the left edge, halfway down
 *   (16·√3/2 + 1/√3 ≈ 14.43 from the top). Its six circles' diameters are evenly spaced from 2/√3
 *   (the light centre) to 9, dark between the 1st and 2nd, 3rd and 4th, and 5th and 6th (zint's
 *   `backend/vector.c` and `backend/raster.c`, after ISO/IEC 16023:2000 §4.2.1.1 and §4.11.4).
 *   It isn't in the matrix: every module whose centre is nearer than 5 to that point is false.
 * - The orientation modules are in the matrix: 13 always dark (row 0's x = 28 and 29, and 11 around
 *   the bullseye) and 7 always light.
 * - ZXing's and zxing-cpp's MaxiCode readers only read pure images and don't look for the bullseye:
 *   they take the rectangle enclosing all dark pixels as the symbol and sample hexagon (x, y) at
 *   (x + 0.5 + (y odd ? 0.5 : 0)) / 30 of its width and (y + 0.5) / 33 of its height.
 */
object MaxiCodeEncoder {

    private const val WIDTH = 30
    private const val HEIGHT = 33

    /** Mode 4: standard symbol, standard error correction. */
    private const val MODE = 4

    /** Message codewords in mode 4: 9 in the primary message (after the mode), 84 in the secondary. */
    private const val MESSAGE_LENGTH = 93

    /** No longer text fits: 15 Numeric Shifts of 9 digits (6 codewords each), and 3 more digits. */
    private const val MAX_TEXT_LENGTH = 138

    private const val PRIMARY_DATA = 10
    private const val PRIMARY_EC = 10
    private const val SECONDARY_START = PRIMARY_DATA + PRIMARY_EC
    private const val SECONDARY_DATA = 84
    private const val SECONDARY_EC = 40
    private const val CODEWORDS = SECONDARY_START + SECONDARY_DATA + SECONDARY_EC

    /** Numeric Shift, in every code set: 9 digits follow as a 30-bit number in 5 codewords. */
    private const val NS = 31

    /** Pad, in Code Sets A and B. */
    private const val PAD = 33

    /** Pad, in Code Set E. */
    private const val PAD_E = 28

    /** Latch A, in Code Sets C, D and E. */
    private const val LATCH_A = 58

    // MODULES' values for modules that aren't codeword bits.
    private const val DARK = -2

    /** A length that no encodation reaches. */
    private const val UNREACHABLE = 1_000_000

    // Code sets, in zint's order (the ones with a pad first), which settles ties between encodations.
    private const val A = 0
    private const val B = 1
    private const val E = 2
    private const val C = 3
    private const val D = 4
    private const val SETS = 5

    /** A codeword that isn't a character: a shift, latch, lock-in, pad, ECI or Numeric Shift. */
    private const val FN = '\uFFFF'

    /** The 64 codewords of each code set (ISO/IEC 16023 Appendix A, as zint cites it; ZXing's DecodedBitStreamParser.SETS). */
    private val CODE_SETS = arrayOf(
        // A: Shift B, C, D and E (59-62) and Latch B (63) after ":".
        "\rABCDEFGHIJKLMNOPQRSTUVWXYZ" + FN + "\u001C\u001D\u001E" + FN + " " + FN +
            "\"#\$%&'()*+,-./0123456789:" + FN + FN + FN + FN + FN,
        // B: then pad, 2 Shift A, 3 Shift A, pad, Shift A, C, D and E, and Latch A (55-63).
        "`abcdefghijklmnopqrstuvwxyz" + FN + "\u001C\u001D\u001E" + FN + "{" + FN +
            "}~\u007F;<=>?[\\]^_ ,./:@!|" + FN + FN + FN + FN + FN + FN + FN + FN + FN,
        // E: pads at 28 and 29; then Latch A, space, Shift C, Shift D, Lock-in E and Latch B (58-63).
        "\u0000\u0001\u0002\u0003\u0004\u0005\u0006\u0007\u0008\u0009\n\u000B\u000C\r\u000E\u000F" +
            "\u0010\u0011\u0012\u0013\u0014\u0015\u0016\u0017\u0018\u0019\u001A" + FN + FN + FN + "\u001B" + FN +
            "\u001C\u001D\u001E\u001F\u009F\u00A0\u00A2\u00A3\u00A4\u00A5\u00A6\u00A7\u00A9\u00AD\u00AE\u00B6" +
            "\u0095\u0096\u0097\u0098\u0099\u009A\u009B\u009C\u009D\u009E" + FN + " " + FN + FN + FN + FN,
        // C: then Latch A, space, Lock-in C, Shift D, Shift E and Latch B (58-63).
        "\u00C0\u00C1\u00C2\u00C3\u00C4\u00C5\u00C6\u00C7\u00C8\u00C9\u00CA\u00CB\u00CC\u00CD\u00CE\u00CF" +
            "\u00D0\u00D1\u00D2\u00D3\u00D4\u00D5\u00D6\u00D7\u00D8\u00D9\u00DA" + FN + "\u001C\u001D\u001E" + FN +
            "\u00DB\u00DC\u00DD\u00DE\u00DF\u00AA\u00AC\u00B1\u00B2\u00B3\u00B5\u00B9\u00BA\u00BC\u00BD\u00BE" +
            "\u0080\u0081\u0082\u0083\u0084\u0085\u0086\u0087\u0088\u0089" + FN + " " + FN + FN + FN + FN,
        // D: then Latch A, space, Shift C, Lock-in D, Shift E and Latch B (58-63).
        "\u00E0\u00E1\u00E2\u00E3\u00E4\u00E5\u00E6\u00E7\u00E8\u00E9\u00EA\u00EB\u00EC\u00ED\u00EE\u00EF" +
            "\u00F0\u00F1\u00F2\u00F3\u00F4\u00F5\u00F6\u00F7\u00F8\u00F9\u00FA" + FN + "\u001C\u001D\u001E" + FN +
            "\u00FB\u00FC\u00FD\u00FE\u00FF\u00A1\u00A8\u00AB\u00AF\u00B0\u00B4\u00B7\u00B8\u00BB\u00BF" +
            "\u008A\u008B\u008C\u008D\u008E\u008F\u0090\u0091\u0092\u0093\u0094" + FN + " " + FN + FN + FN + FN,
    )

    /** VALUES[set][c]: the codeword of Latin-1 character c in a code set, or -1. */
    private val VALUES: Array<IntArray> = Array(SETS) { set ->
        val values = IntArray(256) { -1 }
        CODE_SETS[set].forEachIndexed { value, c -> if (c != FN) values[c.code] = value }
        values
    }

    /** LATCHES[to][from]: the codewords that move from one code set to another (zint's mx_latch_seq). */
    private val LATCHES: Array<Array<IntArray>> = arrayOf(
        // Latch A
        arrayOf(intArrayOf(), intArrayOf(63), intArrayOf(58), intArrayOf(58), intArrayOf(58)),
        // Latch B
        arrayOf(intArrayOf(63), intArrayOf(), intArrayOf(63), intArrayOf(63), intArrayOf(63)),
        // Shift E then Lock-in E; the same for C and D.
        arrayOf(intArrayOf(62, 62), intArrayOf(62, 62), intArrayOf(), intArrayOf(62, 62), intArrayOf(62, 62)),
        arrayOf(intArrayOf(60, 60), intArrayOf(60, 60), intArrayOf(60, 60), intArrayOf(), intArrayOf(60, 60)),
        arrayOf(intArrayOf(61, 61), intArrayOf(61, 61), intArrayOf(61, 61), intArrayOf(61, 61), intArrayOf()),
    )

    /**
     * An encodation step: [intake] characters as [cost] codewords, which are [prefix] (unless -1) and
     * the characters' values in code set [set] (or for [DIGITS], Numeric Shift and the number).
     */
    private class Op(val set: Int, val intake: Int, val prefix: Int, val cost: Int)

    private val DIGITS = Op(A, 9, NS, 6)
    private val IN_A = Op(A, 1, -1, 1)
    private val IN_B = Op(B, 1, -1, 1)
    private val IN_E = Op(E, 1, -1, 1)
    private val IN_C = Op(C, 1, -1, 1)
    private val IN_D = Op(D, 1, -1, 1)
    private val SHIFT_A = Op(A, 1, 59, 2)
    private val SHIFT_2A = Op(A, 2, 56, 3)
    private val SHIFT_3A = Op(A, 3, 57, 4)
    private val SHIFT_B = Op(B, 1, 59, 2)
    private val SHIFT_E = Op(E, 1, 62, 2)
    private val SHIFT_C = Op(C, 1, 60, 2)
    private val SHIFT_D = Op(D, 1, 61, 2)

    /** The steps that can be taken in each code set, in zint's order (mx_code_set_op_idxs). */
    private val OPS: Array<Array<Op>> = arrayOf(
        arrayOf(IN_A, SHIFT_B, SHIFT_E, SHIFT_C, SHIFT_D),
        arrayOf(IN_B, SHIFT_A, SHIFT_2A, SHIFT_3A, SHIFT_E, SHIFT_C, SHIFT_D),
        arrayOf(IN_E, SHIFT_C, SHIFT_D),
        arrayOf(IN_C, SHIFT_E, SHIFT_D),
        arrayOf(IN_D, SHIFT_E, SHIFT_C),
    )

    /** Nothing beats 9 digits in 6 codewords. */
    private val DIGIT_OPS: Array<Op> = arrayOf(DIGITS)

    /**
     * Which bit each module shows (ISO/IEC 16023 Figure 5, as zint cites it; ZXing's
     * BitMatrixParser.BITNR, the same as zxing-cpp's and as zint's maxiGrid minus 1): bit n is codeword
     * n / 6's bit 5 - n % 6 (bit 5 is the most significant). -2 is a dark orientation module, -1 a
     * light one, and -3 no module (the bullseye, and x = 29 of odd rows).
     */
    private val MODULES: Array<IntArray> = arrayOf(
        intArrayOf(121, 120, 127, 126, 133, 132, 139, 138, 145, 144, 151, 150, 157, 156, 163, 162, 169, 168, 175, 174, 181, 180, 187, 186, 193, 192, 199, 198,  -2,  -2),
        intArrayOf(123, 122, 129, 128, 135, 134, 141, 140, 147, 146, 153, 152, 159, 158, 165, 164, 171, 170, 177, 176, 183, 182, 189, 188, 195, 194, 201, 200, 816,  -3),
        intArrayOf(125, 124, 131, 130, 137, 136, 143, 142, 149, 148, 155, 154, 161, 160, 167, 166, 173, 172, 179, 178, 185, 184, 191, 190, 197, 196, 203, 202, 818, 817),
        intArrayOf(283, 282, 277, 276, 271, 270, 265, 264, 259, 258, 253, 252, 247, 246, 241, 240, 235, 234, 229, 228, 223, 222, 217, 216, 211, 210, 205, 204, 819,  -3),
        intArrayOf(285, 284, 279, 278, 273, 272, 267, 266, 261, 260, 255, 254, 249, 248, 243, 242, 237, 236, 231, 230, 225, 224, 219, 218, 213, 212, 207, 206, 821, 820),
        intArrayOf(287, 286, 281, 280, 275, 274, 269, 268, 263, 262, 257, 256, 251, 250, 245, 244, 239, 238, 233, 232, 227, 226, 221, 220, 215, 214, 209, 208, 822,  -3),
        intArrayOf(289, 288, 295, 294, 301, 300, 307, 306, 313, 312, 319, 318, 325, 324, 331, 330, 337, 336, 343, 342, 349, 348, 355, 354, 361, 360, 367, 366, 824, 823),
        intArrayOf(291, 290, 297, 296, 303, 302, 309, 308, 315, 314, 321, 320, 327, 326, 333, 332, 339, 338, 345, 344, 351, 350, 357, 356, 363, 362, 369, 368, 825,  -3),
        intArrayOf(293, 292, 299, 298, 305, 304, 311, 310, 317, 316, 323, 322, 329, 328, 335, 334, 341, 340, 347, 346, 353, 352, 359, 358, 365, 364, 371, 370, 827, 826),
        intArrayOf(409, 408, 403, 402, 397, 396, 391, 390,  79,  78,  -2,  -2,  13,  12,  37,  36,   2,  -1,  44,  43, 109, 108, 385, 384, 379, 378, 373, 372, 828,  -3),
        intArrayOf(411, 410, 405, 404, 399, 398, 393, 392,  81,  80,  40,  -2,  15,  14,  39,  38,   3,  -1,  -1,  45, 111, 110, 387, 386, 381, 380, 375, 374, 830, 829),
        intArrayOf(413, 412, 407, 406, 401, 400, 395, 394,  83,  82,  41,  -3,  -3,  -3,  -3,  -3,   5,   4,  47,  46, 113, 112, 389, 388, 383, 382, 377, 376, 831,  -3),
        intArrayOf(415, 414, 421, 420, 427, 426, 103, 102,  55,  54,  16,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  20,  19,  85,  84, 433, 432, 439, 438, 445, 444, 833, 832),
        intArrayOf(417, 416, 423, 422, 429, 428, 105, 104,  57,  56,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  22,  21,  87,  86, 435, 434, 441, 440, 447, 446, 834,  -3),
        intArrayOf(419, 418, 425, 424, 431, 430, 107, 106,  59,  58,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  23,  89,  88, 437, 436, 443, 442, 449, 448, 836, 835),
        intArrayOf(481, 480, 475, 474, 469, 468,  48,  -2,  30,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,   0,  53,  52, 463, 462, 457, 456, 451, 450, 837,  -3),
        intArrayOf(483, 482, 477, 476, 471, 470,  49,  -1,  -2,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -2,  -1, 465, 464, 459, 458, 453, 452, 839, 838),
        intArrayOf(485, 484, 479, 478, 473, 472,  51,  50,  31,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,   1,  -2,  42, 467, 466, 461, 460, 455, 454, 840,  -3),
        intArrayOf(487, 486, 493, 492, 499, 498,  97,  96,  61,  60,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  26,  91,  90, 505, 504, 511, 510, 517, 516, 842, 841),
        intArrayOf(489, 488, 495, 494, 501, 500,  99,  98,  63,  62,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  28,  27,  93,  92, 507, 506, 513, 512, 519, 518, 843,  -3),
        intArrayOf(491, 490, 497, 496, 503, 502, 101, 100,  65,  64,  17,  -3,  -3,  -3,  -3,  -3,  -3,  -3,  18,  29,  95,  94, 509, 508, 515, 514, 521, 520, 845, 844),
        intArrayOf(559, 558, 553, 552, 547, 546, 541, 540,  73,  72,  32,  -3,  -3,  -3,  -3,  -3,  -3,  10,  67,  66, 115, 114, 535, 534, 529, 528, 523, 522, 846,  -3),
        intArrayOf(561, 560, 555, 554, 549, 548, 543, 542,  75,  74,  -2,  -1,   7,   6,  35,  34,  11,  -2,  69,  68, 117, 116, 537, 536, 531, 530, 525, 524, 848, 847),
        intArrayOf(563, 562, 557, 556, 551, 550, 545, 544,  77,  76,  -2,  33,   9,   8,  25,  24,  -1,  -2,  71,  70, 119, 118, 539, 538, 533, 532, 527, 526, 849,  -3),
        intArrayOf(565, 564, 571, 570, 577, 576, 583, 582, 589, 588, 595, 594, 601, 600, 607, 606, 613, 612, 619, 618, 625, 624, 631, 630, 637, 636, 643, 642, 851, 850),
        intArrayOf(567, 566, 573, 572, 579, 578, 585, 584, 591, 590, 597, 596, 603, 602, 609, 608, 615, 614, 621, 620, 627, 626, 633, 632, 639, 638, 645, 644, 852,  -3),
        intArrayOf(569, 568, 575, 574, 581, 580, 587, 586, 593, 592, 599, 598, 605, 604, 611, 610, 617, 616, 623, 622, 629, 628, 635, 634, 641, 640, 647, 646, 854, 853),
        intArrayOf(727, 726, 721, 720, 715, 714, 709, 708, 703, 702, 697, 696, 691, 690, 685, 684, 679, 678, 673, 672, 667, 666, 661, 660, 655, 654, 649, 648, 855,  -3),
        intArrayOf(729, 728, 723, 722, 717, 716, 711, 710, 705, 704, 699, 698, 693, 692, 687, 686, 681, 680, 675, 674, 669, 668, 663, 662, 657, 656, 651, 650, 857, 856),
        intArrayOf(731, 730, 725, 724, 719, 718, 713, 712, 707, 706, 701, 700, 695, 694, 689, 688, 683, 682, 677, 676, 671, 670, 665, 664, 659, 658, 653, 652, 858,  -3),
        intArrayOf(733, 732, 739, 738, 745, 744, 751, 750, 757, 756, 763, 762, 769, 768, 775, 774, 781, 780, 787, 786, 793, 792, 799, 798, 805, 804, 811, 810, 860, 859),
        intArrayOf(735, 734, 741, 740, 747, 746, 753, 752, 759, 758, 765, 764, 771, 770, 777, 776, 783, 782, 789, 788, 795, 794, 801, 800, 807, 806, 813, 812, 861,  -3),
        intArrayOf(737, 736, 743, 742, 749, 748, 755, 754, 761, 760, 767, 766, 773, 772, 779, 778, 785, 784, 791, 790, 797, 796, 803, 802, 809, 808, 815, 814, 863, 862),
    )

    /**
     * [text] as a 30 × 33 matrix (see above). Throws [EncodeException] when it's empty, has characters
     * beyond Latin-1, or needs more than 93 codewords.
     */
    fun encode(text: String): CodeMatrix {
        if (text.isEmpty()) throw EncodeException("MaxiCode needs some text")
        if (text.any { it.code > 0xFF }) throw EncodeException("MaxiCode holds only Latin-1 characters")
        if (text.length > MAX_TEXT_LENGTH) {
            throw EncodeException("Too long for MaxiCode: it holds at most 93 characters, or 138 digits")
        }
        val message = messageCodewords(text)
        val codewords = IntArray(CODEWORDS)
        codewords[0] = MODE
        message.copyInto(codewords, 1, 0, PRIMARY_DATA - 1)
        message.copyInto(codewords, SECONDARY_START, PRIMARY_DATA - 1, MESSAGE_LENGTH)
        addErrorCorrection(codewords)
        val bits = BooleanArray(WIDTH * HEIGHT) { i ->
            val bit = MODULES[i / WIDTH][i % WIDTH]
            if (bit >= 0) ((codewords[bit / 6] shr (5 - bit % 6)) and 1) == 1 else bit == DARK
        }
        return CodeMatrix(WIDTH, HEIGHT, bits)
    }

    /**
     * The 93 message codewords: [text] in the fewest codewords, then padding. This is zint's
     * mx_text_process_segs: for each character and code set, the fewest codewords for the text so
     * far with the last step taken in that set, then back from the best end to the start.
     */
    private fun messageCodewords(text: String): IntArray {
        val chars = IntArray(text.length) { text[it].code }
        val n = chars.size
        // lengths[i][s]: the fewest codewords for the first i characters, the last step taken in set s.
        val lengths = Array(n + 1) { IntArray(SETS) }
        // origins[i][s]: the set to be in after the first i characters, for a step in set s. Row 0 is
        // all A: every message starts in Code Set A.
        val origins = Array(n + 1) { IntArray(SETS) }
        val ops = Array(n) { arrayOfNulls<Op>(SETS) }
        val priors = Array(n) { IntArray(SETS) }
        var digits = 0
        var inA = 0
        for (i in 0 until n) {
            val c = chars[i]
            digits = if (c in '0'.code..'9'.code) digits + 1 else 0
            inA = if (VALUES[A][c] >= 0) inA + 1 else 0
            for (set in 0 until SETS) {
                var best = UNREACHABLE
                val candidates = if (digits >= 9) DIGIT_OPS else OPS[set]
                for (op in candidates) {
                    val possible = when (op) {
                        DIGITS -> true
                        SHIFT_2A -> inA >= 2
                        SHIFT_3A -> inA >= 3
                        else -> VALUES[op.set][c] >= 0
                    }
                    if (!possible) continue
                    val from = i + 1 - op.intake
                    val prior = origins[from][set]
                    val length = lengths[from][prior] + LATCHES[set][prior].size + op.cost
                    if (length < best) {
                        best = length
                        ops[i][set] = op
                        priors[i][set] = prior
                    }
                }
                lengths[i + 1][set] = best
            }
            for (set in 0 until SETS) {
                var origin = 0
                for (other in 1 until SETS) {
                    val viaOther = lengths[i + 1][other] + LATCHES[set][other].size
                    if (viaOther < lengths[i + 1][origin] + LATCHES[set][origin].size) origin = other
                }
                origins[i + 1][set] = origin
            }
        }
        var last = 0
        for (set in 1 until SETS) {
            if (lengths[n][set] < lengths[n][last]) last = set
        }
        val used = lengths[n][last]
        if (used > MESSAGE_LENGTH) {
            throw EncodeException("Too long for MaxiCode: this text needs $used of its $MESSAGE_LENGTH codewords")
        }
        val message = IntArray(MESSAGE_LENGTH)
        var end = used
        var state = last
        var i = n
        while (i > 0) {
            val op = checkNotNull(ops[i - 1][state])
            val prior = priors[i - 1][state]
            i -= op.intake
            end = write(op, chars, i, message, end)
            if (prior != state) {
                val latch = LATCHES[state][prior]
                end -= latch.size
                latch.copyInto(message, end)
                state = prior
            }
        }
        check(end == 0 && state == A)
        // Pads are in Code Sets A, B and E: from C or D, latch to A first.
        var size = used
        if (size < MESSAGE_LENGTH && (last == C || last == D)) message[size++] = LATCH_A
        message.fill(if (last == E) PAD_E else PAD, size, MESSAGE_LENGTH)
        return message
    }

    /** Writes [op]'s codewords for the characters from [start] to end at [end]; returns where they start. */
    private fun write(op: Op, chars: IntArray, start: Int, message: IntArray, end: Int): Int {
        val first = end - op.cost
        var p = first
        if (op === DIGITS) {
            var number = 0
            for (k in 0 until 9) number = number * 10 + (chars[start + k] - '0'.code)
            message[p++] = NS
            for (shift in intArrayOf(24, 18, 12, 6, 0)) message[p++] = (number shr shift) and 0x3F
        } else {
            if (op.prefix >= 0) message[p++] = op.prefix
            for (k in 0 until op.intake) message[p++] = VALUES[op.set][chars[start + k]]
        }
        return first
    }

    /**
     * Reed-Solomon over GF(64): 10 codewords for the primary message's 10, and 20 each for the
     * secondary message's even and odd codewords, which interleave (zint's mx_do_primary_ecc and
     * mx_do_secondary_ecc; ZXing's maxicode/decoder/Decoder.java reads them so).
     */
    private fun addErrorCorrection(codewords: IntArray) {
        val rs = ReedSolomonEncoder(GenericGF.MAXICODE_FIELD_64)
        val primary = codewords.copyOf(PRIMARY_DATA + PRIMARY_EC)
        rs.encode(primary, PRIMARY_EC)
        primary.copyInto(codewords, PRIMARY_DATA, PRIMARY_DATA, PRIMARY_DATA + PRIMARY_EC)
        val data = SECONDARY_DATA / 2
        val ec = SECONDARY_EC / 2
        for (parity in 0..1) {
            val block = IntArray(data + ec) { if (it < data) codewords[SECONDARY_START + 2 * it + parity] else 0 }
            rs.encode(block, ec)
            for (k in 0 until ec) codewords[SECONDARY_START + SECONDARY_DATA + 2 * k + parity] = block[data + k]
        }
    }
}
