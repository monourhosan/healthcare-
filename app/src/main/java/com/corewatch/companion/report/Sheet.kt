package com.corewatch.companion.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File

/** Writes onto A4 pages, line by line, and begins a new page when one is full. All sizes in points. */
internal class Sheet(/** At the bottom of every page. */ private val foot: String) {
    private val doc = PdfDocument()
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 20, 22); textSize = 10f }
    val bold = Paint(text).apply { typeface = Typeface.DEFAULT_BOLD }
    val grey = Paint(text).apply { color = Color.rgb(105, 105, 112) }
    val small = Paint(grey).apply { textSize = 8f }
    val rule = Paint().apply { color = Color.rgb(215, 215, 220); strokeWidth = 0.6f }
    private var number = 0
    private var page: PdfDocument.Page? = null
    var y = 0f

    init { next() }

    val canvas: Canvas get() = page!!.canvas

    private fun next() { end(); number++; page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, number).create()); y = 56f }
    private fun end() { page?.let { it.canvas.drawText("Page $number · $foot", LEFT, 822f, small); doc.finishPage(it) } }

    /** Makes sure that [h] still fits on this page. */
    fun room(h: Float) { if (y + h > 802f) { next(); head?.invoke() } }

    /** What a new page begins with, while a table goes on. */
    private var head: (() -> Unit)? = null

    /** A table with [names] above its columns, on every page that it reaches. */
    fun table(names: List<String>, at: List<Float>, rows: () -> Unit) {
        row(names, at, grey)
        head = { row(names, at, grey) }
        rows()
        head = null
    }

    fun title(s: String, sub: String) {
        bold.textSize = 22f; canvas.drawText(s, LEFT, y, bold); bold.textSize = 10f; y += 20
        grey.textSize = 12f; canvas.drawText(sub, LEFT, y, grey); grey.textSize = 10f; y += 18
    }

    fun heading(s: String, note: String? = null) {
        room(64f); y += 14
        bold.textSize = 13f; canvas.drawText(s, LEFT, y, bold); bold.textSize = 10f
        if (note != null) { y += 13; canvas.drawText(note, LEFT, y, small) }
        y += 18
    }

    fun para(s: String, p: Paint = text) { lines(s, p, RIGHT - LEFT).forEach { room(14f); canvas.drawText(it, LEFT, y, p); y += 14 } }

    /** Cells next to each other, beginning at [at]. What is too long for its column goes on below. */
    fun row(cells: List<String>, at: List<Float>, p: Paint = text) {
        val parts = cells.mapIndexed { i, c -> lines(c, p, (at.getOrNull(i + 1)?.minus(8) ?: RIGHT) - at[i]) }
        val n = parts.maxOf { it.size }
        room(18f + (n - 1) * 12)
        parts.forEachIndexed { i, l -> l.forEachIndexed { k, s -> canvas.drawText(s, at[i], y + k * 12, p) } }
        y += (n - 1) * 12
        canvas.drawLine(LEFT, y + 5, RIGHT, y + 5, rule)
        y += 17
    }

    private fun lines(s: String, p: Paint, width: Float): List<String> {
        val out = ArrayList<String>()
        var line = ""
        s.split(' ').forEach { w ->
            val t = if (line.isEmpty()) w else "$line $w"
            if (line.isNotEmpty() && p.measureText(t) > width) { out += line; line = w } else line = t
        }
        return out + line
    }

    /** Ends the document and puts it into the cache. Older reports there are thrown away. */
    fun save(context: Context, name: String): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        end()
        page = null
        return File(dir, name).also { f -> f.outputStream().use { doc.writeTo(it) }; doc.close() }
    }

    private companion object { const val LEFT = 40f; const val RIGHT = 555f }
}
