package dev.android.anotheriptvplayer.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-pixel result from [cutOutWhiteBackground].
 * [modified] is true when white border pixels were removed or margins trimmed.
 */
data class CutoutResult(
    val pixels: IntArray,
    val width: Int,
    val height: Int,
    val modified: Boolean,
)

/**
 * Removes a plain white / near-white background surrounding an uploaded logo
 * by flood-filling from the outer edges, preserving any white details sealed
 * inside the club crest itself.
 */
object LogoCutout {

    private const val MAX_LOGO_DIM_PX = 512
    private const val MIN_WHITE_CHANNEL = 232
    private const val MAX_WHITE_CHROMA = 22
    private const val FRINGE_MIN_CHANNEL = 200
    private const val FRINGE_MAX_CHROMA = 26
    private const val EXISTING_ALPHA_THRESHOLD = 250
    private const val EXISTING_TRANSPARENT_RATIO = 0.02f

    /**
     * Decodes [uri] downscaled so its longest edge is at most [MAX_LOGO_DIM_PX]
     * and writes it as a PNG to [rawTarget]. Returns `false` if unreadable or
     * not a valid image.
     */
    fun saveScaledRawPng(context: Context, uri: Uri, rawTarget: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return false
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_LOGO_DIM_PX)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return false

        val scaled = scaleToMaxDim(decoded, MAX_LOGO_DIM_PX)
        if (scaled !== decoded) decoded.recycle()
        return try {
            rawTarget.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } finally {
            scaled.recycle()
        }
    }

    /**
     * Produces [destFile] from [rawFile]. When [cutOutWhite] is true, any plain
     * white outer background is made transparent and padded margins are trimmed;
     * otherwise [rawFile] is copied verbatim.
     */
    fun renderFromRaw(rawFile: File, destFile: File, cutOutWhite: Boolean): Boolean {
        if (!cutOutWhite) {
            rawFile.copyTo(destFile, overwrite = true)
            return true
        }
        val bitmap = BitmapFactory.decodeFile(
            rawFile.absolutePath,
            BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
        ) ?: return false
        return try {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return false
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            val result = cutOutWhiteBackground(pixels, w, h)
            if (!result.modified) {
                rawFile.copyTo(destFile, overwrite = true)
                return true
            }
            val outBitmap = Bitmap.createBitmap(
                result.pixels,
                result.width,
                result.height,
                Bitmap.Config.ARGB_8888,
            )
            try {
                destFile.outputStream().use { out ->
                    outBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            } finally {
                outBitmap.recycle()
            }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Flood-fills from all four edges across near-white pixels so white stripes
     * or lettering inside the emblem remain untouched, softens 1-pixel fringe
     * halos, and trims excess transparent margins.
     */
    internal fun cutOutWhiteBackground(
        pixels: IntArray,
        width: Int,
        height: Int,
    ): CutoutResult {
        if (width <= 0 || height <= 0 || pixels.size != width * height) {
            return CutoutResult(pixels, width, height, modified = false)
        }
        if (hasMeaningfulTransparency(pixels)) {
            return CutoutResult(pixels, width, height, modified = false)
        }

        val total = width * height
        val out = pixels.copyOf()
        val visited = BooleanArray(total)
        val queue = IntArray(total)
        var head = 0
        var tail = 0

        fun tryEnqueue(idx: Int) {
            if (!visited[idx] && isWhiteOrTransparent(out[idx])) {
                visited[idx] = true
                queue[tail++] = idx
            }
        }

        for (x in 0 until width) {
            tryEnqueue(x)
            tryEnqueue((height - 1) * width + x)
        }
        for (y in 1 until height - 1) {
            tryEnqueue(y * width)
            tryEnqueue(y * width + (width - 1))
        }

        if (tail == 0) {
            return CutoutResult(pixels, width, height, modified = false)
        }

        while (head < tail) {
            val idx = queue[head++]
            out[idx] = 0x00000000
            val x = idx % width
            val y = idx / width
            if (x > 0) tryEnqueue(idx - 1)
            if (x + 1 < width) tryEnqueue(idx + 1)
            if (y > 0) tryEnqueue(idx - width)
            if (y + 1 < height) tryEnqueue(idx + width)
        }

        // Soften 1-pixel light anti-aliased fringe adjacent to removed background.
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val idx = rowOffset + x
                if (visited[idx]) continue
                val hasRemovedNeighbor =
                    (x > 0 && visited[idx - 1]) ||
                        (x + 1 < width && visited[idx + 1]) ||
                        (y > 0 && visited[idx - width]) ||
                        (y + 1 < height && visited[idx + width])
                if (!hasRemovedNeighbor) continue
                out[idx] = softenLightFringe(out[idx])
            }
        }

        // Find tight bounding box of remaining visible pixels.
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val alpha = (out[rowOffset + x] ushr 24) and 0xFF
                if (alpha > 15) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        // Never return an all-transparent blank image if the upload was solid white.
        if (maxX < minX || maxY < minY) {
            return CutoutResult(pixels, width, height, modified = false)
        }

        val boxW = maxX - minX + 1
        val boxH = maxY - minY + 1
        val pad = (max(boxW, boxH) * 0.03f).roundToInt()
        val cropLeft = (minX - pad).coerceAtLeast(0)
        val cropTop = (minY - pad).coerceAtLeast(0)
        val cropRight = (maxX + pad).coerceAtMost(width - 1)
        val cropBottom = (maxY + pad).coerceAtMost(height - 1)
        val newW = cropRight - cropLeft + 1
        val newH = cropBottom - cropTop + 1

        if (newW == width && newH == height) {
            return CutoutResult(out, width, height, modified = true)
        }

        val cropped = IntArray(newW * newH)
        for (row in 0 until newH) {
            val srcPos = (cropTop + row) * width + cropLeft
            System.arraycopy(out, srcPos, cropped, row * newW, newW)
        }
        return CutoutResult(cropped, newW, newH, modified = true)
    }

    private fun hasMeaningfulTransparency(pixels: IntArray): Boolean {
        var transparentCount = 0
        val limit = (pixels.size * EXISTING_TRANSPARENT_RATIO).toInt().coerceAtLeast(1)
        for (argb in pixels) {
            val alpha = (argb ushr 24) and 0xFF
            if (alpha < EXISTING_ALPHA_THRESHOLD) {
                transparentCount++
                if (transparentCount > limit) return true
            }
        }
        return false
    }

    private fun isWhiteOrTransparent(argb: Int): Boolean {
        val a = (argb ushr 24) and 0xFF
        if (a < 20) return true
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val minC = min(r, min(g, b))
        val maxC = max(r, max(g, b))
        return minC >= MIN_WHITE_CHANNEL && (maxC - minC) <= MAX_WHITE_CHROMA
    }

    private fun softenLightFringe(argb: Int): Int {
        val a = (argb ushr 24) and 0xFF
        if (a == 0) return 0
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val minC = min(r, min(g, b))
        val maxC = max(r, max(g, b))
        if (minC < FRINGE_MIN_CHANNEL || (maxC - minC) > FRINGE_MAX_CHROMA) return argb
        val strength = ((255 - minC).toFloat() / (255 - FRINGE_MIN_CHANNEL)).coerceIn(0f, 1f)
        val newAlpha = (a * strength).roundToInt().coerceIn(0, 255)
        return (newAlpha shl 24) or (argb and 0x00FFFFFF)
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (max(w, h) > maxDim * 2) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return sample
    }

    private fun scaleToMaxDim(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = max(w, h)
        if (longest <= maxDim) return bitmap
        val scale = maxDim.toFloat() / longest
        val targetW = (w * scale).roundToInt().coerceAtLeast(1)
        val targetH = (h * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
