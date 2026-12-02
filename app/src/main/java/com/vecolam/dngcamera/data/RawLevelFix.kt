package com.vecolam.dngcamera.data

import android.media.Image
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Some phones (e.g. Huawei P30) report RAW as 12-bit (black 256, white 4095) but send 10-bit
 * data (black ~64, maximum 1023). An editor then subtracts black 256 and the photo comes out almost black and green.
 * It is detected without a list of phones: a real sensor has few pixels far below its black level (noise does not
 * reach that low), and nothing reaches above a quarter of the declared white. Then the data is multiplied by 4.
 */
object RawLevelFix {

    /** Factor the data must be scaled by to match the metadata (1 = fine). */
    fun scaleFor(sample: IntArray, blackLevel: Int, whiteLevel: Int): Int {
        if (sample.isEmpty() || blackLevel < 16 || whiteLevel < 1023) return 1
        val sorted = sample.sortedArray()
        val p1 = sorted[(sorted.size - 1) / 100]
        val max = sorted.last()
        val scale = 4
        return if (p1 < blackLevel / 2 && max <= (whiteLevel + 1) / scale - 1) scale else 1
    }

    /** Sample of values from a RAW16 image (about 20,000 pixels spread evenly over the whole image). */
    fun sample(image: Image): IntArray {
        val plane = image.planes[0]
        val buffer = plane.buffer.duplicate().order(ByteOrder.nativeOrder())
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val w = image.width
        val h = image.height
        val stepY = maxOf(1, h / 140)
        val stepX = maxOf(1, w / 140)
        val out = ArrayList<Int>(150 * 150)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                out.add(buffer.getShort(y * rowStride + x * pixelStride).toInt() and 0xFFFF)
                x += stepX
            }
            y += stepY
        }
        return out.toIntArray()
    }

    /** The whole image without gaps between rows, multiplied by [scale] and clipped to [whiteLevel] (for DngCreator). */
    fun scaled(image: Image, scale: Int, whiteLevel: Int): ByteBuffer {
        val plane = image.planes[0]
        val src = plane.buffer.duplicate().order(ByteOrder.nativeOrder())
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val w = image.width
        val h = image.height
        val dst = ByteBuffer.allocateDirect(w * h * 2).order(ByteOrder.nativeOrder())
        for (y in 0 until h) {
            val row = y * rowStride
            for (x in 0 until w) {
                val v = (src.getShort(row + x * pixelStride).toInt() and 0xFFFF) * scale
                dst.putShort(minOf(v, whiteLevel).toShort())
            }
        }
        dst.rewind()
        return dst
    }
}
