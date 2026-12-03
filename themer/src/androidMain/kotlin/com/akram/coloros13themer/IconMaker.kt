package com.akram.coloros13themer

import android.content.SharedPreferences
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.Bitmap
import android.graphics.BlendMode as AndroidBlend
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Output size of every icon (px). */
const val ICON_OUT = 240

/** Everything the icon maker edits (a copy of the liquid-composer settings that make sense for a finished icon). */
data class IconSettings(
    val intensity: Float, val top: Float, val bottom: Float, val edge: Float,
    val width: Float, val angle: Float,
    val fillMode: Int, val hue1: Float, val tone1: Float, val hue2: Float, val tone2: Float,
    val gradAngle: Float, val fillOpacity: Float, val blend: Int,
    val imgScale: Float, val imgX: Float, val imgY: Float
) {
    /** only the part that changes the highlight maps */
    fun lightingKey() = listOf(intensity, top, bottom, edge, width, angle)
}

class IconParams {
    /** liquid glass (cannot be switched off, only tuned) */
    var intensity by mutableFloatStateOf(1f)     // "Light intensity" 0..2
    var top by mutableFloatStateOf(1f)           // "Top highlight" 0..2
    var bottom by mutableFloatStateOf(1f)        // "Bottom highlight" 0..2
    var edge by mutableFloatStateOf(1f)          // "Edge definition" (dark edges) 0..2
    var width by mutableFloatStateOf(1f)         // highlight width 0.25..3
    var angle by mutableFloatStateOf(0f)         // light direction, 0 = top, clockwise

    /** colour layer above the icon: 0 none, 1 solid, 2 gradient */
    var fillMode by mutableIntStateOf(0)
    var hue1 by mutableFloatStateOf(0.6f)
    var tone1 by mutableFloatStateOf(0f)
    var hue2 by mutableFloatStateOf(0.85f)
    var tone2 by mutableFloatStateOf(0f)
    var gradAngle by mutableFloatStateOf(90f)    // 90 = top to bottom
    var fillOpacity by mutableFloatStateOf(1f)
    /** 0 normal, 1 multiply, 2 screen, 3 overlay, 4 soft light */
    var blend by mutableIntStateOf(0)

    /** only for a single icon */
    var imgScale by mutableFloatStateOf(1f)
    var imgX by mutableFloatStateOf(0f)
    var imgY by mutableFloatStateOf(0f)

    fun snapshot() = IconSettings(
        intensity, top, bottom, edge, width, angle, fillMode, hue1, tone1, hue2, tone2,
        gradAngle, fillOpacity, blend, imgScale, imgX, imgY
    )

    fun reset() {
        val d = IconParams()
        intensity = d.intensity; top = d.top; bottom = d.bottom; edge = d.edge; width = d.width; angle = d.angle
        fillMode = d.fillMode; hue1 = d.hue1; tone1 = d.tone1; hue2 = d.hue2; tone2 = d.tone2
        gradAngle = d.gradAngle; fillOpacity = d.fillOpacity; blend = d.blend
        imgScale = d.imgScale; imgX = d.imgX; imgY = d.imgY
    }

    fun load(p: SharedPreferences) {
        intensity = p.getFloat("ic_int", intensity); top = p.getFloat("ic_top", top)
        bottom = p.getFloat("ic_bot", bottom); edge = p.getFloat("ic_edge", edge)
        width = p.getFloat("ic_w", width); angle = p.getFloat("ic_ang", angle)
        fillMode = p.getInt("ic_fm", fillMode)
        hue1 = p.getFloat("ic_h1", hue1); tone1 = p.getFloat("ic_t1", tone1)
        hue2 = p.getFloat("ic_h2", hue2); tone2 = p.getFloat("ic_t2", tone2)
        gradAngle = p.getFloat("ic_ga", gradAngle); fillOpacity = p.getFloat("ic_fo", fillOpacity)
        blend = p.getInt("ic_bl", blend)
    }

    fun save(p: SharedPreferences) {
        p.edit()
            .putFloat("ic_int", intensity).putFloat("ic_top", top).putFloat("ic_bot", bottom).putFloat("ic_edge", edge)
            .putFloat("ic_w", width).putFloat("ic_ang", angle)
            .putInt("ic_fm", fillMode)
            .putFloat("ic_h1", hue1).putFloat("ic_t1", tone1).putFloat("ic_h2", hue2).putFloat("ic_t2", tone2)
            .putFloat("ic_ga", gradAngle).putFloat("ic_fo", fillOpacity).putInt("ic_bl", blend)
            .apply()
    }
}

/** Visible, square, un-masked picture of an app icon (adaptive icons: the visible 72/108 of the 108dp canvas). */
fun drawableToIconBitmap(d: Drawable, size: Int = 288): Bitmap {
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    if (d is AdaptiveIconDrawable) {
        val full = (size * 108f / 72f).roundToInt()
        val off = (size - full) / 2
        d.background?.let {
            it.setBounds(off, off, off + full, off + full)
            it.draw(c)
        }
        d.foreground?.let {
            it.setBounds(off, off, off + full, off + full)
            it.draw(c)
        }
    } else {
        d.setBounds(0, 0, size, size)
        d.draw(c)
    }
    return out
}

/**
 * Port of the Icon Composer "chiclet" system highlights of liquid-composer (checked against its own export):
 * a light band (top / bottom) and a dark band (left / right) along the inside of the icon edge, each one
 * multiplied by a conic fall-off around the light direction. The shape is the white area of mask.png (240 px,
 * 8 px margin, Apple-like squircle). Rendered [ss] times bigger and box-filtered down to 240 (SSAA).
 */
class IconRenderer(maskSrc: Bitmap, private val ss: Int) {
    val n = ICON_OUT * ss
    private val alpha = FloatArray(n * n)
    private val dIn = FloatArray(n * n)          // distance inside the edge in px, -1 outside
    private var x0 = n
    private var y0 = n
    private var x1 = 0
    private var y1 = 0
    private var key: List<Float>? = null
    private val light = FloatArray(n * n)
    private val dark = FloatArray(n * n)

    init {
        val big = if (ss > 1) Bitmap.createScaledBitmap(maskSrc, n, n, true) else maskSrc
        val px = IntArray(n * n)
        big.getPixels(px, 0, n, 0, 0, n, n)
        if (big !== maskSrc) big.recycle()
        val inside = BooleanArray(n * n)
        val outside = BooleanArray(n * n) { true }
        for (i in 0 until n * n) {
            val a = (px[i] ushr 24) / 255f
            alpha[i] = a
            if (a >= 0.5f) {
                inside[i] = true
                outside[i] = false
                val x = i % n
                val y = i / n
                if (x < x0) x0 = x
                if (x > x1) x1 = x
                if (y < y0) y0 = y
                if (y > y1) y1 = y
            }
        }
        val dist = edt2d(outside, n, n)    // for inside px: squared distance to the nearest outside px
        for (i in 0 until n * n) {
            val a = alpha[i]
            dIn[i] = when {
                a >= 0.996f -> sqrt(dist[i]) - 0.5f
                a > 0.004f -> a - 0.5f      // anti-aliased edge pixel
                else -> -1f
            }
            if (inside[i] && dIn[i] < 0f) dIn[i] = 0f
        }
    }

    private class Row(val dist: Float, val spreadDeg: Float, val bias: Float, val afk: Double, val opacity: Float, val dark: Boolean)

    private val rows = listOf(
        Row(10f, 120f, 0.5f, 0.0, 0.2f, false), Row(40f, 90f, 0.08f, 0.0, 0.5f, false),
        Row(10f, 120f, 0.5f, PI, 0.2f, false), Row(40f, 90f, 0.08f, PI, 0.25f, false),
        Row(10f, 60f, 0.5f, PI / 2, 0.2f, true), Row(10f, 60f, 0.5f, -PI / 2, 0.2f, true)
    )

    /** (Re)builds the light / dark maps when a lighting value changed. */
    @Synchronized
    fun prepare(s: IconSettings) {
        val k = s.lightingKey()
        if (k == key) return
        key = k
        java.util.Arrays.fill(light, 0f)
        java.util.Arrays.fill(dark, 0f)
        val size = (x1 - x0 + 1).toFloat()             // the icon region (224 px at 1x)
        val lon = Math.toRadians(s.angle.toDouble())
        val hs = FloatArray(rows.size) { rows[it].dist * s.width * size / 1024f }
        val maxH = hs.max()
        val gain = FloatArray(rows.size) { i ->
            val r = rows[i]
            if (r.dark) s.edge else if (r.afk == 0.0) s.intensity * s.top else s.intensity * s.bottom
        }
        val a0 = DoubleArray(rows.size) { lon + rows[it].afk - PI / 2 }
        val cs = FloatArray(rows.size) { cos(Math.toRadians(rows[it].spreadDeg.toDouble())).toFloat() }
        val amount = FloatArray(rows.size) { 1f / rows[it].bias - 2f }
        val cx = n / 2.0
        val cy = n / 2.0
        for (i in 0 until n * n) {
            val d = dIn[i]
            if (d < 0f || d >= maxH) continue
            val phi = atan2((i / n) + 0.5 - cy, (i % n) + 0.5 - cx)
            for (j in rows.indices) {
                if (d >= hs[j]) continue
                val t = 1f - d / hs[j]
                val band = t / (1f + (1f - t) * amount[j])
                val conic = max(0f, (cos(phi - a0[j]).toFloat() - cs[j]) / (1f - cs[j]))
                val v = band * conic * rows[j].opacity * gain[j]
                if (rows[j].dark) dark[i] += v else light[i] += v
            }
        }
    }

    /** Draws [icon] (null = nothing) into the icon region, adds the colour layer + the highlights, returns 240x240. */
    @Synchronized
    fun render(icon: Bitmap?, s: IconSettings): Bitmap {
        prepare(s)
        val layer = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(layer)
        val region = RectF(x0.toFloat(), y0.toFloat(), (x1 + 1).toFloat(), (y1 + 1).toFloat())
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFFFFFFFF.toInt()
        c.drawRect(region, p)                                  // opaque base under transparent icons
        if (icon != null) {
            val half = region.width() * s.imgScale / 2f
            val ar = icon.width.toFloat() / icon.height
            val hw = if (ar >= 1f) half else half * ar
            val hh = if (ar >= 1f) half / ar else half
            val cx = region.centerX() + s.imgX * region.width()
            val cy = region.centerY() + s.imgY * region.height()
            c.save()
            c.clipRect(region)
            c.drawBitmap(icon, null, RectF(cx - hw, cy - hh, cx + hw, cy + hh), p)
            c.restore()
        }
        if (s.fillMode != 0) {
            val fp = Paint(Paint.ANTI_ALIAS_FLAG)
            val col1 = toneColor(s.hue1, s.tone1).toArgb()
            if (s.fillMode == 2) {
                val col2 = toneColor(s.hue2, s.tone2).toArgb()
                val a = Math.toRadians(s.gradAngle.toDouble())
                val dx = cos(a).toFloat() * region.width() / 2f
                val dy = sin(a).toFloat() * region.height() / 2f
                fp.shader = LinearGradient(
                    region.centerX() - dx, region.centerY() - dy, region.centerX() + dx, region.centerY() + dy,
                    col1, col2, Shader.TileMode.CLAMP
                )
            } else {
                fp.color = col1
            }
            fp.alpha = (s.fillOpacity.coerceIn(0f, 1f) * 255f).roundToInt()
            fp.blendMode = when (s.blend) {
                1 -> AndroidBlend.MULTIPLY
                2 -> AndroidBlend.SCREEN
                3 -> AndroidBlend.OVERLAY
                4 -> AndroidBlend.SOFT_LIGHT
                else -> AndroidBlend.SRC_OVER
            }
            c.drawRect(region, fp)
        }
        val px = IntArray(n * n)
        layer.getPixels(px, 0, n, 0, 0, n, n)
        layer.recycle()

        val out = IntArray(ICON_OUT * ICON_OUT)
        val nn = (ss * ss).toFloat()
        for (oy in 0 until ICON_OUT) for (ox in 0 until ICON_OUT) {
            var aSum = 0f
            var rSum = 0f
            var gSum = 0f
            var bSum = 0f
            for (dy in 0 until ss) {
                val row = (oy * ss + dy) * n + ox * ss
                for (dx in 0 until ss) {
                    val i = row + dx
                    val a = alpha[i]
                    if (a <= 0f) continue
                    val col = px[i]
                    val l = light[i] - dark[i]
                    val r = (((col shr 16) and 255) / 255f + l).coerceIn(0f, 1f)
                    val g = (((col shr 8) and 255) / 255f + l).coerceIn(0f, 1f)
                    val b = ((col and 255) / 255f + l).coerceIn(0f, 1f)
                    aSum += a
                    rSum += r * a
                    gSum += g * a
                    bSum += b * a
                }
            }
            if (aSum <= 0f) continue
            val oa = ((aSum / nn) * 255f).roundToInt().coerceIn(0, 255)
            val r = (rSum / aSum * 255f).roundToInt().coerceIn(0, 255)
            val g = (gSum / aSum * 255f).roundToInt().coerceIn(0, 255)
            val b = (bSum / aSum * 255f).roundToInt().coerceIn(0, 255)
            out[oy * ICON_OUT + ox] = (oa shl 24) or (r shl 16) or (g shl 8) or b
        }
        val bmp = Bitmap.createBitmap(ICON_OUT, ICON_OUT, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, ICON_OUT, 0, 0, ICON_OUT, ICON_OUT)
        return bmp
    }
}
