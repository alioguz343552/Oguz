package com.oguz.golortalamasi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.abs

/** Ekran görüntüsünü telefonun içinde yazıya çevirir; internet kullanmaz. */
class ScreenReader {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun read(bitmap: Bitmap, done: (List<TextItem>?) -> Unit) {
        // Tek haneli skorlar küçük kalınca atlanıyor; büyütmek okumayı iyileştirir.
        val scale = if (bitmap.width < 1400) 2f else 1f
        val image = if (scale == 1f) bitmap
        else Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        recognizer.process(InputImage.fromBitmap(image, 0))
            .addOnSuccessListener { text ->
                val items = markSelected(OcrLayout.cells(lines(text, scale)), bitmap)
                val gaps = OcrLayout.gaps(items).take(20)
                if (gaps.isEmpty()) done(items) else readGaps(bitmap, gaps) { done(items + it) }
            }
            .addOnFailureListener { done(null) }
    }

    fun close() = recognizer.close()

    /**
     * Tanıyıcı tek başına duran rakamı bazen yok sayar. Hücre yan yana [COPIES] kez dizilince
     * bir kelimeye benzer ("0000") ve okunur.
     */
    private fun readGaps(bitmap: Bitmap, gaps: List<TextItem>, done: (List<TextItem>) -> Unit) {
        val cellHeight = 96
        val rowHeight = cellHeight * 2
        val sheet = Bitmap.createBitmap(cellHeight * 3 * COPIES, rowHeight * gaps.size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawColor(bitmap.getPixel(gaps[0].left.coerceIn(0, bitmap.width - 1), gaps[0].top.coerceIn(0, bitmap.height - 1)))
        gaps.forEachIndexed { row, g ->
            val ink = inkBounds(bitmap, g) ?: return@forEachIndexed
            val width = ink.width() * cellHeight / ink.height()
            val step = width + cellHeight / 6
            for (i in 0 until COPIES) {
                val x = cellHeight / 2 + i * step
                val y = row * rowHeight + cellHeight / 2
                canvas.drawBitmap(bitmap, ink, Rect(x, y, x + width, y + cellHeight), paint)
            }
        }
        recognizer.process(InputImage.fromBitmap(sheet, 0))
            .addOnSuccessListener { text ->
                val byRow = lines(text, 1f).flatten().groupBy { it.cy / rowHeight }
                done(gaps.mapIndexedNotNull { row, g ->
                    val joined = byRow[row].orEmpty().sortedBy { it.left }.joinToString("") { it.text }
                    val unit = OcrLayout.repeatedUnit(joined, COPIES) ?: return@mapIndexedNotNull null
                    val ink = inkBounds(bitmap, g) ?: return@mapIndexedNotNull null
                    TextItem(unit, ink.left, ink.top, ink.right, ink.bottom)
                })
            }
            .addOnFailureListener { done(emptyList()) }
    }

    /** Hücrede zeminden farklı renkteki alan; boş hücrede null. */
    private fun inkBounds(bitmap: Bitmap, g: TextItem): Rect? {
        val l = g.left.coerceIn(0, bitmap.width - 1); val r = g.right.coerceIn(l + 1, bitmap.width)
        val t = g.top.coerceIn(0, bitmap.height - 1); val b = g.bottom.coerceIn(t + 1, bitmap.height)
        val back = bitmap.getPixel(l, (t + b) / 2)
        val out = Rect(r, b, l, t)
        for (y in t until b) for (x in l until r) {
            val c = bitmap.getPixel(x, y)
            val diff = abs(Color.red(c) - Color.red(back)) + abs(Color.green(c) - Color.green(back)) + abs(Color.blue(c) - Color.blue(back))
            if (diff > 240) {
                out.left = minOf(out.left, x); out.right = maxOf(out.right, x + 1)
                out.top = minOf(out.top, y); out.bottom = maxOf(out.bottom, y + 1)
            }
        }
        return out.takeIf { it.width() >= 3 && it.height() >= (b - t) / 4 }
    }

    private fun lines(text: Text, scale: Float) = text.textBlocks.flatMap { it.lines }.map { line ->
        line.elements.mapNotNull { e ->
            e.boundingBox?.let { TextItem(e.text, (it.left / scale).toInt(), (it.top / scale).toInt(), (it.right / scale).toInt(), (it.bottom / scale).toInt()) }
        }
    }

    companion object {
        private const val COPIES = 4

        /** Seçili sekme kırmızı zeminlidir; yazının iki yanındaki renge bakılır. */
        fun markSelected(items: List<TextItem>, bitmap: Bitmap) = items.map { item ->
            if (TableParser.tabKind(item.text) == null) return@map item
            val step = (item.bottom - item.top) / 2
            val red = listOf(item.left - step, item.right + step).any { x ->
                if (x !in 0 until bitmap.width || item.cy !in 0 until bitmap.height) return@any false
                val c = bitmap.getPixel(x, item.cy)
                Color.red(c) > 170 && Color.green(c) < 90 && Color.blue(c) < 130
            }
            item.copy(selected = item.selected || red)
        }
    }
}
