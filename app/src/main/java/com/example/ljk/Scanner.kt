package com.example.ljk

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import kotlin.math.*

/** answers[q]: >=0 indeks opsi (0=A), -1 kosong, -2 lebih dari satu bulatan terisi. */
class ScanOutcome(val answers: IntArray?, val error: String?)

object Scanner {
    private const val FILLED = 0.45f

    fun scan(src: Bitmap, n: Int, opts: Int): ScanOutcome {
        val s = min(1f, 1000f / max(src.width, src.height))
        val w = (src.width * s).toInt(); val h = (src.height * s).toInt()
        val px = IntArray(w * h)
        Bitmap.createScaledBitmap(src, w, h, true).getPixels(px, 0, w, 0, 0, w, h)
        val g = IntArray(w * h) {
            val p = px[it]; (((p shr 16) and 255) * 30 + ((p shr 8) and 255) * 59 + (p and 255) * 11) / 100
        }
        // tingkat kecerahan kertas = persentil ke-90
        val hist = IntArray(256); for (v in g) hist[v]++
        var acc = 0; var paper = 255
        for (i in 0..255) { acc += hist[i]; if (acc >= g.size * 0.9) { paper = i; break } }

        val c = findMarkers(g, w, h, (paper * 0.45).toInt())
            ?: return ScanOutcome(null, "Keempat kotak hitam di sudut LJK tidak terdeteksi. Pastikan seluruh lembar terlihat, terang, dan tidak terlipat.")
        val sp = FloatArray(8); val dp = FloatArray(8)
        Sheet.markers.forEachIndexed { i, p -> sp[2 * i] = p.x; sp[2 * i + 1] = p.y }
        c.forEachIndexed { i, p -> dp[2 * i] = p.x; dp[2 * i + 1] = p.y }
        val m = Matrix()
        if (!m.setPolyToPoly(sp, 0, dp, 0, 4)) return ScanOutcome(null, "Posisi lembar tidak valid.")

        val unit = hypot(c[1].x - c[0].x, c[1].y - c[0].y) / (Sheet.markers[1].x - Sheet.markers[0].x)
        val rad = Sheet.R * unit * 0.65f
        val ink = (paper * 0.62).toInt()
        val out = IntArray(n); val pt = FloatArray(2)
        for (q in 0 until n) {
            var best = -1; var cnt = 0
            for (o in 0 until opts) {
                val b = Sheet.bubble(q, o); pt[0] = b.x; pt[1] = b.y; m.mapPoints(pt)
                if (darkRatio(g, w, h, pt[0], pt[1], rad, ink) > FILLED) { cnt++; best = o }
            }
            out[q] = when (cnt) { 0 -> -1; 1 -> best; else -> -2 }
        }
        return ScanOutcome(out, null)
    }

    private fun darkRatio(g: IntArray, w: Int, h: Int, cx: Float, cy: Float, r: Float, t: Int): Float {
        var tot = 0; var d = 0
        for (y in floor(cy - r).toInt()..ceil(cy + r).toInt()) for (x in floor(cx - r).toInt()..ceil(cx + r).toInt()) {
            if (x < 0 || y < 0 || x >= w || y >= h) continue
            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r) { tot++; if (g[y * w + x] < t) d++ }
        }
        return if (tot == 0) 0f else d / tot.toFloat()
    }

    /** Cari kotak hitam pekat terbesar di tiap kuadran (urutan KiAt, KaAt, KiBw, KaBw). */
    private fun findMarkers(g: IntArray, w: Int, h: Int, t: Int): List<PointF>? {
        val seen = BooleanArray(w * h); val st = IntArray(w * h)
        val best = arrayOfNulls<PointF>(4); val bestA = IntArray(4)
        val minA = (w * h * 0.0002).toInt(); val maxA = (w * h * 0.02).toInt()
        for (start in g.indices) {
            if (seen[start] || g[start] >= t) continue
            var sp = 0; st[sp++] = start; seen[start] = true
            var a = 0; var sx = 0L; var sy = 0L; var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
            while (sp > 0) {
                val i = st[--sp]; val x = i % w; val y = i / w
                a++; sx += x; sy += y
                if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
                if (x > 0 && !seen[i - 1] && g[i - 1] < t) { seen[i - 1] = true; st[sp++] = i - 1 }
                if (x < w - 1 && !seen[i + 1] && g[i + 1] < t) { seen[i + 1] = true; st[sp++] = i + 1 }
                if (y > 0 && !seen[i - w] && g[i - w] < t) { seen[i - w] = true; st[sp++] = i - w }
                if (y < h - 1 && !seen[i + w] && g[i + w] < t) { seen[i + w] = true; st[sp++] = i + w }
            }
            if (a < minA || a > maxA) continue
            val bw = x1 - x0 + 1; val bh = y1 - y0 + 1
            val asp = bw.toFloat() / bh
            if (asp < 0.6f || asp > 1.67f || a.toFloat() / (bw * bh) < 0.75f) continue
            val cx = sx.toFloat() / a; val cy = sy.toFloat() / a
            val qd = (if (cy < h / 2f) 0 else 2) + (if (cx < w / 2f) 0 else 1)
            if (a > bestA[qd]) { bestA[qd] = a; best[qd] = PointF(cx, cy) }
        }
        return if (best.all { it != null }) best.map { it!! } else null
    }
}
