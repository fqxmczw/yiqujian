package com.express.pickup.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Local image processing for WeChat 1D barcode screenshot auto-cropping and top illustration center-cropping.
 */
object BarcodeImageCropper {
    private const val MAX_BARCODE_WIDTH = 1000
    private const val ILLUST_WIDTH = 1361
    private const val ILLUST_HEIGHT = 674

    fun extractAndSaveBarcode(context: Context, uri: Uri, outputDir: File): String? {
        val raw = decodeSampledBitmap(context, uri, maxDimension = 1600) ?: return null
        val scale = if (raw.width > MAX_BARCODE_WIDTH) MAX_BARCODE_WIDTH.toFloat() / raw.width else 1f
        val w = max(1, (raw.width * scale).roundToInt())
        val h = max(1, (raw.height * scale).roundToInt())

        val normalized = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(normalized).apply {
            drawColor(Color.WHITE)
            drawBitmap(raw, null, Rect(0, 0, w, h), null)
        }
        if (raw !== normalized) raw.recycle()

        val pixels = IntArray(w * h)
        normalized.getPixels(pixels, 0, w, 0, 0, w, h)

        fun isDarkPixel(idx: Int): Boolean {
            val c = pixels[idx]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            return (r * 299 + g * 587 + b * 114) < 110_000
        }

        val barcodeRows = ArrayList<Int>()
        val xStart = floor(w * 0.05).toInt()
        val xEnd = ceil(w * 0.95).toInt()
        val spanWidth = max(1, xEnd - xStart)

        var y = 0
        while (y < h) {
            var transitions = 0
            var darkCount = 0
            var prevDark = false
            val rowOffset = y * w
            for (x in xStart until xEnd) {
                val isDark = isDarkPixel(rowOffset + x)
                if (isDark) darkCount++
                if (x > xStart && isDark != prevDark) transitions++
                prevDark = isDark
            }
            val darkRatio = darkCount.toDouble() / spanWidth
            if (transitions >= 28 && darkRatio in 0.14..0.72) {
                barcodeRows.add(y)
            }
            y += 2
        }

        var bestStart = -1
        var bestEnd = -1
        var runStart = -1
        var prevY = -999
        for (row in barcodeRows) {
            if (row - prevY <= 6) {
                if (row - runStart > bestEnd - bestStart) {
                    bestStart = runStart
                    bestEnd = row
                }
            } else {
                runStart = row
            }
            prevY = row
        }

        val outputBitmap = if (bestStart >= 0 && (bestEnd - bestStart) >= 24 && (bestEnd - bestStart) < h * 0.75) {
            val midY = (bestStart + bestEnd) / 2
            var left = w
            var right = 0
            val midOffset = midY * w
            for (x in 0 until w) {
                if (isDarkPixel(midOffset + x)) {
                    if (x < left) left = x
                    if (x > right) right = x
                }
            }
            val cropX = max(0, left - 16)
            val cropW = min(w - cropX, max(40, (right - left) + 32))
            val cropY = max(0, bestStart - 8)
            val cropH = min(h - cropY, (bestEnd - bestStart) + 16)

            Bitmap.createBitmap(cropW + 32, cropH + 24, Bitmap.Config.ARGB_8888).also { out ->
                Canvas(out).apply {
                    drawColor(Color.WHITE)
                    drawBitmap(
                        normalized,
                        Rect(cropX, cropY, cropX + cropW, cropY + cropH),
                        Rect(16, 12, 16 + cropW, 12 + cropH),
                        null,
                    )
                }
            }
        } else {
            normalized.copy(Bitmap.Config.ARGB_8888, false)
        }
        normalized.recycle()

        outputDir.mkdirs()
        val outFile = File(outputDir, "barcode_${UUID.randomUUID()}.png")
        return try {
            FileOutputStream(outFile).use { fos ->
                outputBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            outFile.absolutePath
        } catch (_: Throwable) {
            outFile.delete()
            null
        } finally {
            outputBitmap.recycle()
        }
    }

    fun cropAndSaveIllustration(context: Context, uri: Uri, destFile: File): String? {
        val raw = decodeSampledBitmap(context, uri, maxDimension = 2048) ?: return null
        val scale = max(ILLUST_WIDTH.toFloat() / raw.width, ILLUST_HEIGHT.toFloat() / raw.height)
        val sourceW = ILLUST_WIDTH / scale
        val sourceH = ILLUST_HEIGHT / scale
        val sourceX = ((raw.width - sourceW) / 2f).roundToInt().coerceAtLeast(0)
        val sourceY = ((raw.height - sourceH) / 2f).roundToInt().coerceAtLeast(0)
        val srcRect = Rect(
            sourceX,
            sourceY,
            (sourceX + sourceW.roundToInt()).coerceAtMost(raw.width),
            (sourceY + sourceH.roundToInt()).coerceAtMost(raw.height),
        )

        val outBitmap = Bitmap.createBitmap(ILLUST_WIDTH, ILLUST_HEIGHT, Bitmap.Config.ARGB_8888)
        Canvas(outBitmap).apply {
            drawColor(Color.WHITE)
            drawBitmap(raw, srcRect, Rect(0, 0, ILLUST_WIDTH, ILLUST_HEIGHT), null)
        }
        raw.recycle()

        return try {
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use { fos ->
                outBitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            destFile.absolutePath
        } catch (_: Throwable) {
            null
        } finally {
            outBitmap.recycle()
        }
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var inSampleSize = 1
            while (max(bounds.outWidth / inSampleSize, bounds.outHeight / inSampleSize) > maxDimension * 2) {
                inSampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: Throwable) {
            null
        }
    }
}
