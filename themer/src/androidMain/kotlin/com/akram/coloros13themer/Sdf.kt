package com.akram.coloros13themer

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import android.util.Half
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Signed distance field of one glyph (a time_N.png mask).
 * Texture layout (RGBA_F16, alpha always 1): R = signed distance in px (negative inside),
 * G/B = outward unit normal.  It is only used to give the lens the *shape of the digit*;
 * the refraction maths is the same as the library's rounded-rect lens.
 */
class DigitSdf(
    val w: Int,
    val h: Int,
    val shader: BitmapShader,
    /** deepest point inside the glyph (px) */
    val maxInside: Float
)

private const val INF = 1e20f

private fun edt1d(f: FloatArray, n: Int, d: FloatArray, v: IntArray, z: FloatArray) {
    var k = 0
    v[0] = 0
    z[0] = -INF
    z[1] = INF
    for (q in 1 until n) {
        var s: Float
        while (true) {
            val p = v[k]
            s = ((f[q] + q.toFloat() * q) - (f[p] + p.toFloat() * p)) / (2f * q - 2f * p)
            if (s <= z[k]) {
                k--
                if (k < 0) {
                    k = 0
                    break
                }
            } else break
        }
        k++
        v[k] = q
        z[k] = s
        z[k + 1] = INF
    }
    k = 0
    for (q in 0 until n) {
        while (z[k + 1] < q) k++
        val dq = q - v[k]
        d[q] = dq.toFloat() * dq + f[v[k]]
    }
}

/** Squared euclidean distance to the nearest pixel where [feature] is true. */
private fun edt2d(feature: BooleanArray, w: Int, h: Int): FloatArray {
    val g = FloatArray(w * h) { if (feature[it]) 0f else INF }
    val n = max(w, h)
    val f = FloatArray(n)
    val d = FloatArray(n)
    val v = IntArray(n)
    val z = FloatArray(n + 1)
    for (x in 0 until w) {
        for (y in 0 until h) f[y] = g[y * w + x]
        edt1d(f, h, d, v, z)
        for (y in 0 until h) g[y * w + x] = d[y]
    }
    for (y in 0 until h) {
        for (x in 0 until w) f[x] = g[y * w + x]
        edt1d(f, w, d, v, z)
        for (x in 0 until w) g[y * w + x] = d[x]
    }
    return g
}

fun buildDigitSdf(mask: Bitmap): DigitSdf {
    val w = mask.width
    val h = mask.height
    val px = IntArray(w * h)
    mask.getPixels(px, 0, w, 0, 0, w, h)

    // pad so that glyph parts touching the image border still get a proper edge
    val pad = 6
    val pw = w + pad * 2
    val ph = h + pad * 2
    val alpha = FloatArray(pw * ph)
    val inside = BooleanArray(pw * ph)
    val outside = BooleanArray(pw * ph) { true }
    for (y in 0 until h) for (x in 0 until w) {
        val a = (px[y * w + x] ushr 24) / 255f
        val i = (y + pad) * pw + (x + pad)
        alpha[i] = a
        if (a >= 0.5f) {
            inside[i] = true
            outside[i] = false
        }
    }
    val dOut = edt2d(inside, pw, ph)   // for outside pixels: distance to glyph
    val dIn = edt2d(outside, pw, ph)   // for inside pixels: distance to background
    val sd = FloatArray(pw * ph)
    for (i in sd.indices) {
        sd[i] = if (inside[i]) -(sqrt(dIn[i]) - 0.5f) else (sqrt(dOut[i]) - 0.5f)
        val a = alpha[i]
        if (a > 0.004f && a < 0.996f) sd[i] = 0.5f - a   // sub-pixel anti-aliased edge
    }

    // smoothed copy -> stable normals
    val sm = FloatArray(pw * ph)
    val tmp = FloatArray(pw * ph)
    repeat(2) { pass ->
        val src = if (pass == 0) sd else sm
        for (y in 0 until ph) for (x in 0 until pw) {
            val a = src[y * pw + max(x - 1, 0)]
            val b = src[y * pw + x]
            val c = src[y * pw + min(x + 1, pw - 1)]
            tmp[y * pw + x] = (a + 2f * b + c) * 0.25f
        }
        for (y in 0 until ph) for (x in 0 until pw) {
            val a = tmp[max(y - 1, 0) * pw + x]
            val b = tmp[y * pw + x]
            val c = tmp[min(y + 1, ph - 1) * pw + x]
            sm[y * pw + x] = (a + 2f * b + c) * 0.25f
        }
    }

    val buf = ByteBuffer.allocateDirect(w * h * 8).order(ByteOrder.nativeOrder())
    val sb = buf.asShortBuffer()
    val one = Half.toHalf(1f)
    var maxInside = 0f
    for (y in 0 until h) for (x in 0 until w) {
        val px0 = x + pad
        val py0 = y + pad
        val i = py0 * pw + px0
        val gx = sm[py0 * pw + min(px0 + 1, pw - 1)] - sm[py0 * pw + max(px0 - 1, 0)]
        val gy = sm[min(py0 + 1, ph - 1) * pw + px0] - sm[max(py0 - 1, 0) * pw + px0]
        val len = sqrt(gx * gx + gy * gy)
        val nx = if (len > 1e-6f) gx / len else 0f
        val ny = if (len > 1e-6f) gy / len else 0f
        val s = sd[i].coerceIn(-120f, 120f)
        if (-s > maxInside) maxInside = -s
        sb.put(Half.toHalf(s))
        sb.put(Half.toHalf(nx))
        sb.put(Half.toHalf(ny))
        sb.put(one)
    }
    buf.rewind()
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGBA_F16)
    bmp.copyPixelsFromBuffer(buf)
    val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    return DigitSdf(w, h, shader, maxInside)
}
