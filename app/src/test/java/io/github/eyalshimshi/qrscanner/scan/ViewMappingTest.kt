package io.github.eyalshimshi.qrscanner.scan

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ViewMappingTest {

    @Test
    fun portraitPhoneCropsTheSidesOfTheFrame() {
        // A 1280×720 frame shown upright (rotated 90°) in a tall 1080×2400 view: scaled by 1.875,
        // 135 px cut off on the left and right.
        val crop = ViewMapping.visibleCrop(1280, 720, 90, 1080, 2400)
        assertArrayEquals(intArrayOf(0, 72, 1280, 648), crop)
        val (x, y) = ViewMapping.toView(288f, 640f, crop, 1280, 720, 90, 1080, 2400)
        assertEquals(540f, x, 0.01f)
        assertEquals(1200f, y, 0.01f)
    }

    @Test
    fun cropCornersLandOnViewCorners() {
        val frames = listOf(1280 to 720, 640 to 480, 1920 to 1080)
        val views = listOf(1080 to 2400, 2400 to 1080, 1000 to 1000)
        for ((width, height) in frames) {
            for ((viewWidth, viewHeight) in views) {
                for (rotation in listOf(0, 90, 180, 270)) {
                    val crop = ViewMapping.visibleCrop(width, height, rotation, viewWidth, viewHeight)
                    // zxing-cpp reports points in the crop after rotating it upright.
                    val (cropWidth, cropHeight) = ViewMapping.rotatedSize(crop[2] - crop[0], crop[3] - crop[1], rotation)
                    val (rotatedWidth, rotatedHeight) = ViewMapping.rotatedSize(width, height, rotation)
                    // Rounding the crop to whole pixels moves its edges by up to one frame pixel.
                    val tolerance = maxOf(viewWidth.toFloat() / rotatedWidth, viewHeight.toFloat() / rotatedHeight) + 0.5f
                    val case = "frame ${width}x$height, view ${viewWidth}x$viewHeight, rotation $rotation"
                    val (x0, y0) = ViewMapping.toView(0f, 0f, crop, width, height, rotation, viewWidth, viewHeight)
                    val (x1, y1) = ViewMapping.toView(cropWidth.toFloat(), cropHeight.toFloat(), crop, width, height, rotation, viewWidth, viewHeight)
                    assertTrue("$case: top left ($x0, $y0)", abs(x0) <= tolerance && abs(y0) <= tolerance)
                    assertTrue("$case: bottom right ($x1, $y1)", abs(x1 - viewWidth) <= tolerance && abs(y1 - viewHeight) <= tolerance)
                }
            }
        }
    }

    @Test
    fun unknownViewSizeScansTheWholeFrame() {
        assertArrayEquals(intArrayOf(0, 0, 1280, 720), ViewMapping.visibleCrop(1280, 720, 90, 0, 0))
        assertEquals(720 to 1280, ViewMapping.rotatedSize(1280, 720, 270))
        assertEquals(1280 to 720, ViewMapping.rotatedSize(1280, 720, -180))
    }

    @Test
    fun bounds() {
        assertEquals(Box(1f, 2f, 9f, 8f), ViewMapping.bounds(floatArrayOf(1f, 8f, 9f, 2f, 5f, 5f)))
        assertNull(ViewMapping.bounds(floatArrayOf()))
    }

    @Test
    fun pointsGoBackToTheFrameCornerTheyCameFrom() {
        // A frame turned upright: its top-left comes from the frame's bottom-left at 90°, bottom-right
        // at 180° and top-right at 270°.
        val crop = intArrayOf(100, 50, 1100, 650)
        val expected = mapOf(
            0 to listOf(100f to 50f, 1100f to 650f),
            90 to listOf(100f to 650f, 1100f to 50f),
            180 to listOf(1100f to 650f, 100f to 50f),
            270 to listOf(1100f to 50f, 100f to 650f),
        )
        for ((rotation, corners) in expected) {
            val (cropWidth, cropHeight) = ViewMapping.rotatedSize(1000, 600, rotation)
            assertEquals("rotation $rotation, top left", corners[0], ViewMapping.toFrame(0f, 0f, crop, 1280, 720, rotation))
            assertEquals("rotation $rotation, bottom right", corners[1], ViewMapping.toFrame(cropWidth.toFloat(), cropHeight.toFloat(), crop, 1280, 720, rotation))
        }
    }

    @Test
    fun aCodeIsLookedAtAgainWithAMarginInsideTheFrame() {
        val crop = intArrayOf(0, 72, 1280, 648)
        // A code filling the whole upright crop is the crop itself; a margin can't leave the frame.
        val whole = floatArrayOf(0f, 0f, 576f, 0f, 576f, 1280f, 0f, 1280f)
        assertArrayEquals(crop, ViewMapping.frameRegion(whole, crop, 1280, 720, 90, 0f))
        assertArrayEquals(intArrayOf(0, 0, 1280, 720), ViewMapping.frameRegion(whole, crop, 1280, 720, 90, 0.25f))
        // A 100 px code, frame rows 348–448 and columns 300–400, grows by 25 px on each side.
        val code = floatArrayOf(200f, 300f, 300f, 300f, 300f, 400f, 200f, 400f)
        assertArrayEquals(intArrayOf(275, 323, 425, 473), ViewMapping.frameRegion(code, crop, 1280, 720, 90, 0.25f))
    }
}
