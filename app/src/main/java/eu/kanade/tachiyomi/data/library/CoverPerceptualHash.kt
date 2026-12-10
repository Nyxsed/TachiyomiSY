package eu.kanade.tachiyomi.data.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.File
import kotlin.math.PI
import kotlin.math.cos

/**
 * SY-specific file
 */
internal object CoverPerceptualHash {
    private const val size = 32
    private const val frequencies = 8
    private val basis = Array(frequencies) { frequency ->
        DoubleArray(size) { position -> cos(PI * (position + 0.5) * frequency / size) }
    }

    fun read(file: File): Long? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null

        options.inSampleSize = Integer.highestOneBit((maxOf(options.outWidth, options.outHeight) / (size * 2)).coerceAtLeast(1))
        options.inJustDecodeBounds = false
        val decoded = BitmapFactory.decodeFile(file.path, options) ?: return null
        val small = Bitmap.createScaledBitmap(decoded, size, size, true)
        val pixels = IntArray(size * size)
        small.getPixels(pixels, 0, size, 0, 0, size, size)
        if (small !== decoded) small.recycle()
        decoded.recycle()

        val luminance = DoubleArray(pixels.size) { index ->
            val pixel = pixels[index]
            val alpha = Color.alpha(pixel) / 255.0
            val gray = 0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)
            alpha * gray + (1 - alpha) * 255
        }
        return hash(luminance)
    }

    private fun hash(luminance: DoubleArray): Long? {
        if (luminance.max() - luminance.min() < 12) return null

        val horizontal = DoubleArray(size * frequencies)
        for (y in 0 until size) {
            for (u in 0 until frequencies) {
                for (x in 0 until size) {
                    horizontal[y * frequencies + u] += luminance[y * size + x] * basis[u][x]
                }
            }
        }
        val coefficients = DoubleArray(frequencies * frequencies)
        for (v in 0 until frequencies) {
            for (u in 0 until frequencies) {
                var coefficient = 0.0
                for (y in 0 until size) {
                    coefficient += horizontal[y * frequencies + u] * basis[v][y]
                }
                coefficients[v * frequencies + u] = if (u == 0 || v == 0) coefficient * 0.7071067811865476 else coefficient
            }
        }

        // The DC coefficient measures average brightness and stays out of the comparison.
        val sorted = coefficients.copyOfRange(1, coefficients.size).apply { sort() }
        val median = sorted[sorted.size / 2]
        var hash = 0L
        for (index in 1 until coefficients.size) {
            if (coefficients[index] > median) hash = hash or (1L shl index)
        }
        return hash
    }
}
