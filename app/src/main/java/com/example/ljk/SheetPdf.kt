package com.example.ljk

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File

fun createSheetPdf(ctx: Context, title: String, n: Int, opts: Int): File {
    val doc = PdfDocument()
    val page = doc.startPage(PdfDocument.PageInfo.Builder(Sheet.W, Sheet.H, 1).create())
    val c = page.canvas
    val fill = Paint().apply { color = Color.BLACK; style = Paint.Style.FILL }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 1f }
    val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 11f }
    val center = Paint(txt).apply { textAlign = Paint.Align.CENTER }
    val right = Paint(txt).apply { textAlign = Paint.Align.RIGHT }
    val h = Sheet.MARK / 2

    for (m in Sheet.markers) c.drawRect(m.x - h, m.y - h, m.x + h, m.y + h, fill)

    c.drawText(title, 60f, 70f, Paint(txt).apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD })
    listOf("Nama" to 105f, "Kelas" to 130f, "Tanggal" to 155f).forEach { (l, y) ->
        c.drawText("$l :", 60f, y, txt); c.drawLine(115f, y + 2, 400f, y + 2, line)
    }
    c.drawText("Hitamkan bulatan sampai penuh (pensil 2B / pulpen hitam). Jangan dilipat atau dicoret.",
        60f, 182f, Paint(txt).apply { textSize = 9f })

    for (col in 0 until Sheet.cols(n)) for (j in 0 until opts)
        c.drawText(('A' + j).toString(), Sheet.colX(col) + Sheet.OPT_X0 + j * Sheet.OPT_DX, Sheet.TOP - 18f, center)

    for (q in 0 until n) {
        val first = Sheet.bubble(q, 0)
        c.drawText("${q + 1}.", first.x - 14f, first.y + 4f, right)
        for (o in 0 until opts) { val b = Sheet.bubble(q, o); c.drawCircle(b.x, b.y, Sheet.R, line) }
    }
    doc.finishPage(page)
    val f = File(ctx.cacheDir, "LJK_${n}_soal.pdf")
    f.outputStream().use { doc.writeTo(it) }
    doc.close()
    return f
}
