package com.example.ljk

import android.graphics.PointF

/** Geometri LJK (satuan poin, A4 = 595 x 842). Dipakai bersama oleh pembuat PDF dan pemindai. */
object Sheet {
    const val W = 595; const val H = 842
    const val ROWS = 25          // soal per kolom
    const val ROW_H = 22f
    const val TOP = 210f
    const val COL_W = 125f
    const val LEFT = 45f
    const val OPT_X0 = 30f
    const val OPT_DX = 18f
    const val R = 7f             // jari-jari bulatan
    const val MARK = 24f         // sisi kotak penanda sudut
    // urutan: kiri-atas, kanan-atas, kiri-bawah, kanan-bawah
    val markers = listOf(PointF(30f, 30f), PointF(565f, 30f), PointF(30f, 812f), PointF(565f, 812f))

    fun cols(n: Int) = (n + ROWS - 1) / ROWS
    fun colX(c: Int) = LEFT + c * COL_W
    fun bubble(q: Int, opt: Int) = PointF(colX(q / ROWS) + OPT_X0 + opt * OPT_DX, TOP + (q % ROWS) * ROW_H)
}
