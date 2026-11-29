package com.example.data

import android.media.Image
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Niektoré telefóny (napr. Huawei P30) hlásia RAW ako 12-bitový (čierna 256, biela 4095), no posielajú 10-bitové
 * dáta (čierna ~64, maximum 1023). Editor potom odčíta čiernu 256 a fotka vyjde takmer čierna a zelená.
 * Spozná sa to bez zoznamu telefónov: skutočný snímač nemá veľa pixelov hlboko pod svojou čiernou (šum tak nízko
 * nesiaha), a zároveň nič nesiaha nad štvrtinu deklarovanej bielej. Vtedy sa dáta vynásobia 4.
 */
object RawLevelFix {

    /** Násobok, ktorým treba dáta zväčšiť, aby sedeli k metadátam (1 = v poriadku). */
    fun scaleFor(sample: IntArray, blackLevel: Int, whiteLevel: Int): Int {
        if (sample.isEmpty() || blackLevel < 16 || whiteLevel < 1023) return 1
        val sorted = sample.sortedArray()
        val p1 = sorted[(sorted.size - 1) / 100]
        val max = sorted.last()
        val scale = 4
        return if (p1 < blackLevel / 2 && max <= (whiteLevel + 1) / scale - 1) scale else 1
    }

    /** Vzorka hodnôt z RAW16 obrazu (asi 20 000 pixelov rovnomerne cez celý obraz). */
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

    /** Celý obraz bez medzier medzi riadkami, vynásobený [scale] a orezaný na [whiteLevel] (pre DngCreator). */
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
