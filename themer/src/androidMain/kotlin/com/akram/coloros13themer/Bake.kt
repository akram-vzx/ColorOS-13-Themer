package com.akram.coloros13themer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.ui.util.lerp
import kotlin.math.sign

/**
 * Every glass PNG that must be produced, grouped so that the items of one group do not overlap
 * (they are rendered and captured together). Digits: 3 copies per (slot, digit): left / middle (average) / right
 * of the x range where it can appear. The dot is baked in the same pass as the digit 1 (it takes no space).
 */
fun planBake(a: SceneAssets, r: ClockRanges): List<BakeGroup> {
    val pad = Design.PAD
    val dotSdf = a.dot
    val ic = Design.ICON_SIZE
    val circles = ArrayList<BakeItem>()
    val digits = ArrayList<BakeItem>()

    val cs = ic + 2 * pad
    circles.add(BakeItem(BakeKind.Circle, "Shortcut/camera_glass.png", Design.CAMERA_X - ic / 2 - pad, Design.ICON_Y - ic / 2 - pad, cs, cs))
    circles.add(BakeItem(BakeKind.Circle, "Shortcut/flash_glass.png", Design.FLASH_X - ic / 2 - pad, Design.ICON_Y - ic / 2 - pad, cs, cs))

    // dot first, then the digit 1 of every slot, then the others -> the dot shares a pass with the 1
    for (p in 0..2) {
        digits.add(
            BakeItem(
                BakeKind.Digit(10), "time/time_dot_$p.png",
                r.dot.variantX(p).roundToInt() - pad, Design.CLOCK_Y - pad, dotSdf.texW, dotSdf.texH
            )
        )
    }
    val slots = mapOf(1 to 0..2, 2 to 0..9, 3 to 0..5, 4 to 0..9)
    val order = listOf(1, 0, 2, 3, 4, 5, 6, 7, 8, 9)
    for (d in order) {
        for ((slot, ds) in slots) {
            if (d !in ds) continue
            val range = r.digit[slot * 10 + d] ?: continue
            val sdf = a.digits[d]
            for (p in 0..2) {
                digits.add(
                    BakeItem(
                        BakeKind.Digit(d), "time/time_${slot}${d}${p}.png",
                        range.variantX(p).roundToInt() - pad, Design.CLOCK_Y - pad, sdf.texW, sdf.texH
                    )
                )
            }
        }
    }

    fun pack(items: List<BakeItem>): List<BakeGroup> {
        val gap = 2
        val groups = ArrayList<ArrayList<BakeItem>>()
        for (item in items) {
            var placed = false
            for (g in groups) {
                val free = g.none { o ->
                    item.x < o.x + o.w + gap && o.x < item.x + item.w + gap &&
                        item.y < o.y + o.h + gap && o.y < item.y + item.h + gap
                }
                if (free) {
                    g.add(item)
                    placed = true
                    break
                }
            }
            if (!placed) groups.add(arrayListOf(item))
        }
        return groups.map { BakeGroup(it) }
    }
    return pack(circles) + pack(digits)
}

fun Bitmap.toPng(): ByteArray {
    val bo = ByteArrayOutputStream()
    compress(Bitmap.CompressFormat.PNG, 100, bo)
    return bo.toByteArray()
}

/** Box filter: every s x s block of the (super-sampled) capture becomes one pixel (premultiplied average). */
fun downsample(src: Bitmap, s: Int): Bitmap {
    if (s <= 1) return src
    val sw = src.width
    val w = sw / s
    val h = src.height / s
    val px = IntArray(sw * src.height)
    src.getPixels(px, 0, sw, 0, 0, sw, src.height)
    val out = IntArray(w * h)
    val n = s * s
    for (y in 0 until h) for (x in 0 until w) {
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (dy in 0 until s) {
            val row = (y * s + dy) * sw + x * s
            for (dx in 0 until s) {
                val c = px[row + dx]
                val ca = c ushr 24
                a += ca
                r += ((c shr 16) and 255) * ca
                g += ((c shr 8) and 255) * ca
                b += (c and 255) * ca
            }
        }
        if (a == 0) continue
        val oa = (a + n / 2) / n
        out[y * w + x] = (oa shl 24) or ((r / a) shl 16) or ((g / a) shl 8) or (b / a)
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(out, 0, w, 0, 0, w, h)
    return bmp
}

/**
 * Renders the glass over the real wallpaper position at [Design.BAKE_SS] x resolution (SSAA), captures the region,
 * crops every item, scales it back down and compresses the PNGs in parallel on other threads.
 */
@Composable
fun BakeScreen(
    a: SceneAssets,
    p: GlassParams,
    sp: GlassParams,
    sdfs: Map<Int, DigitSdf>,
    groups: List<BakeGroup>,
    onDone: (Map<String, ByteArray>, ByteArray) -> Unit,
    onError: (String) -> Unit
) {
    val ss = Design.BAKE_SS
    var idx by remember { mutableIntStateOf(0) }
    var done by remember { mutableIntStateOf(0) }
    val total = remember { groups.sumOf { it.items.size } }
    val layer = rememberGraphicsLayer()

    LaunchedEffect(Unit) {
        try {
            val jobs = ArrayList<Deferred<Pair<String, ByteArray>>>()
            for (i in groups.indices) {
                idx = i
                val g = groups[i]
                repeat(8) { withFrameNanos { } }
                delay(200)
                val img = layer.toImageBitmap()
                val cap = img.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                if (cap.width != g.rw * ss || cap.height != g.rh * ss) {
                    error("capture is ${cap.width}x${cap.height}, expected ${g.rw * ss}x${g.rh * ss}")
                }
                for (item in g.items) {
                    val crop = Bitmap.createBitmap(cap, (item.x - g.rx) * ss, (item.y - g.ry) * ss, item.w * ss, item.h * ss)
                    jobs.add(
                        async(Dispatchers.Default) {
                            val small = downsample(crop, ss)
                            val png = small.toPng()
                            crop.recycle()
                            if (small !== crop) small.recycle()
                            item.name to png
                        }
                    )
                }
                done += g.items.size
            }
            // last step: a screenshot of the whole lock screen (the preview image of the theme)
            idx = groups.size
            repeat(10) { withFrameNanos { } }
            delay(500)
            val shot = layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            if (shot.width != Design.SCREEN_W || shot.height != Design.SCREEN_H) {
                error("screenshot is ${shot.width}x${shot.height}, expected ${Design.SCREEN_W}x${Design.SCREEN_H}")
            }
            val jpg = ByteArrayOutputStream()
            shot.compress(Bitmap.CompressFormat.JPEG, 92, jpg)
            val out = HashMap<String, ByteArray>()
            for (j in jobs) {
                val (n, b) = j.await()
                out[n] = b
            }
            onDone(out, jpg.toByteArray())
        } catch (e: Throwable) {
            onError(e.toString())
        }
    }

    val finalShot = idx >= groups.size
    val g = groups[min(idx, groups.size - 1)]
    val nowMin = remember { Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) } }
    val dateText = remember { SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(Date()) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0B0F14))) {
        val gw = if (finalShot) Design.SCREEN_W else g.rw * ss
        val gh = if (finalShot) Design.SCREEN_H else g.rh * ss
        val k = min(constraints.maxWidth.toFloat() / gw, constraints.maxHeight * 0.8f / gh)
        Box(Modifier.align(Alignment.TopStart).padding(top = 24.dp)) {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(
                    Modifier
                        .fixedScaled(gw, gh, k)
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                ) {
                    key(idx) {
                        if (finalShot) LockScene(a, p, sp, nowMin / 60, nowMin % 60, dateText)
                        else BakeScene(a, p, sp, sdfs, g, ss)
                    }
                }
            }
        }
        BasicText(
            if (finalShot) "Preview image ..." else "Baking $done / $total ...",
            Modifier.align(Alignment.BottomCenter).padding(24.dp),
            style = TextStyle(Color.White, 16.sp)
        )
    }
}

/** Soft white symbol without the glass body or the rim light (derived from camera_0 / flash_0). */
fun extractSymbol(icon: Bitmap): Bitmap {
    val w = icon.width
    val h = icon.height
    val px = IntArray(w * h)
    icon.getPixels(px, 0, w, 0, 0, w, h)
    // glass body = the most common non-zero alpha
    val hist = IntArray(256)
    for (c in px) hist[c ushr 24]++
    var base = 51
    var best = 0
    for (a in 1..254) if (hist[a] > best) { best = hist[a]; base = a }
    val cx = (w - 1) / 2f
    val cy = (h - 1) / 2f
    val rMax = w / 2f * 0.86f
    val out = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
        val dx = x - cx
        val dy = y - cy
        if (dx * dx + dy * dy > rMax * rMax) continue
        val a = px[y * w + x] ushr 24
        val v = ((a - base).toFloat() / (255 - base)).coerceIn(0f, 1f)
        val oa = (v * 255f + 0.5f).toInt()
        if (oa > 0) out[y * w + x] = AColor.argb(oa, 255, 255, 255)
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(out, 0, w, 0, 0, w, h)
    return bmp
}

/** Cover-crops a bitmap to the lock screen size. */
fun coverToScreen(src: Bitmap): Bitmap = coverTo(src, Design.SCREEN_W, Design.SCREEN_H)

/** Cover-crops a bitmap to [tw] x [th]. */
fun coverTo(src: Bitmap, tw: Int, th: Int): Bitmap {
    val out = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
    val k = max(tw.toFloat() / src.width, th.toFloat() / src.height)
    val dw = src.width * k
    val dh = src.height * k
    val c = Canvas(out)
    val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)
    val dst = android.graphics.RectF((tw - dw) / 2f, (th - dh) / 2f, (tw + dw) / 2f, (th + dh) / 2f)
    c.drawBitmap(src, null, dst, paint)
    return out
}

/** Writes the final lockstyle zip. */
fun exportZip(
    ls: LockStyle,
    baked: Map<String, ByteArray>,
    manifest: String,
    bgPng: ByteArray,
    bg1Png: ByteArray?,
    symCamera: ByteArray,
    symFlash: ByteArray
): ByteArray {
    val files = LinkedHashMap<String, ByteArray>()
    files["manifest.xml"] = manifest.toByteArray(Charsets.UTF_8)
    files["bg.png"] = bgPng
    if (bg1Png != null) files["bg1.png"] = bg1Png
    files["Shortcut/camera_t.png"] = symCamera
    files["Shortcut/flash_t.png"] = symFlash
    for ((k, v) in baked) files[k] = v

    val drop = HashSet<String>()
    drop += "bg.jpg"
    if (bg1Png != null) drop += "bg1.jpg"
    // the highlight images (t_*.png) are not used any more, nor the two-digit baked digits of old versions
    val oldBaked = Regex("^time/time_\\d\\d\\.png$")
    val tImages = Regex("^time/t(_[0-9]+|_dot)?\\.png$")

    val bo = ByteArrayOutputStream()
    val w = LockStyleWriter(bo)
    for ((name, data) in ls.entries) {
        val rel = name.removePrefix(ls.root)
        if (data == null) { w.dir(name); continue }
        if (rel in files || rel in drop || oldBaked.matches(rel) || tImages.matches(rel)) continue
        w.file(name, data)
    }
    for ((rel, data) in files) w.file(ls.root + rel, data)
    w.close()
    return bo.toByteArray()
}


/**
 * Dock bake: renders the dock at its real place with Design.BAKE_SS super-sampling, captures it once,
 * scales it down and hands the glass + shadow (transparent around) over to [onDone] together with its position.
 */
@Composable
fun DockBakeScreen(
    bg: ImageBitmap,
    p: GlassParams,
    onDone: (Bitmap, Int, Int) -> Unit,
    onError: (String) -> Unit
) {
    val ss = Design.BAKE_SS
    val layer = rememberGraphicsLayer()
    val r = remember { dockRegion() }
    val ex = DockDesign.EX
    val tw = (r.rw + 2 * ex) * ss
    val th = (r.rh + 2 * ex) * ss

    LaunchedEffect(Unit) {
        try {
            repeat(8) { withFrameNanos { } }
            delay(300)
            val img = layer.toImageBitmap()
            val cap = img.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            if (cap.width != tw || cap.height != th) error("capture is ${cap.width}x${cap.height}, expected ${tw}x$th")
            val crop = Bitmap.createBitmap(cap, ex * ss, ex * ss, r.rw * ss, r.rh * ss)
            val small = withContext(Dispatchers.Default) { downsample(crop, ss) }
            onDone(small, r.rx, r.ry)
        } catch (e: Throwable) {
            onError(e.toString())
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0B0F14))) {
        val k = min(constraints.maxWidth.toFloat() / tw, constraints.maxHeight * 0.8f / th)
        Box(Modifier.align(Alignment.TopStart).padding(top = 24.dp)) {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(
                    Modifier
                        .fixedScaled(tw, th, k)
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                ) {
                    DockBakeScene(bg, p, ss)
                }
            }
        }
        BasicText(
            "Baking the dock ...",
            Modifier.align(Alignment.BottomCenter).padding(24.dp),
            style = TextStyle(Color.White, 16.sp)
        )
    }
}
