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
 * Signed distance field of one glyph (a time_N.png mask), used as the "template" of the glass.
 * RGBA_F16 texture, R = signed distance in px (negative inside the white part of the PNG, positive outside),
 * covering the glyph plus [pad] px of transparent margin on every side (room for the shadow).
 * Everything is multiplied by [scale] (1 = preview, 2 = bake super-sampling).
 */
class DigitSdf(
    /** glyph size (scaled) */
    val w: Int,
    val h: Int,
    /** margin around the glyph (scaled) */
    val pad: Int,
    val shader: BitmapShader,
    /** deepest point inside the glyph (px, unscaled) */
    val maxInside: Float,
    val scale: Int
) {
    val texW: Int get() = w + 2 * pad
    val texH: Int get() = h + 2 * pad
}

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
internal fun edt2d(feature: BooleanArray, w: Int, h: Int): FloatArray {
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

fun buildDigitSdf(maskIn: Bitmap, scale: Int = 1): DigitSdf {
    val mask = if (scale > 1) Bitmap.createScaledBitmap(maskIn, maskIn.width * scale, maskIn.height * scale, true) else maskIn
    val w = mask.width
    val h = mask.height
    val px = IntArray(w * h)
    mask.getPixels(px, 0, w, 0, 0, w, h)
    if (mask !== maskIn) mask.recycle()

    val pad = Design.PAD * scale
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
    val dOut = edt2d(inside, pw, ph)   // for outside pixels: distance to the glyph
    val dIn = edt2d(outside, pw, ph)   // for inside pixels: distance to the background

    val buf = ByteBuffer.allocateDirect(pw * ph * 8).order(ByteOrder.nativeOrder())
    val sb = buf.asShortBuffer()
    val zero = Half.toHalf(0f)
    val one = Half.toHalf(1f)
    var maxInside = 0f
    val lim = 250f * scale
    for (i in 0 until pw * ph) {
        var sd = if (inside[i]) -(sqrt(dIn[i]) - 0.5f) else (sqrt(dOut[i]) - 0.5f)
        val a = alpha[i]
        if (a > 0.004f && a < 0.996f) sd = 0.5f - a     // sub-pixel anti-aliased edge of the mask
        sd = sd.coerceIn(-lim, lim)
        if (-sd > maxInside) maxInside = -sd
        sb.put(Half.toHalf(sd))
        sb.put(zero)
        sb.put(zero)
        sb.put(one)
    }
    buf.rewind()
    val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.RGBA_F16)
    bmp.copyPixelsFromBuffer(buf)
    val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    return DigitSdf(w, h, pad, shader, maxInside / scale, scale)
}
