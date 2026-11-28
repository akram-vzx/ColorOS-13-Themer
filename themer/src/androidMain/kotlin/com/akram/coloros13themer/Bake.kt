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
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.ui.util.lerp
import kotlin.math.sign

/**
 * Every glass PNG that must be produced, grouped so that the items of one group do not overlap
 * (they can be rendered on the real lock screen at the same time and cropped).
 * Digits: 3 copies per (slot, digit): left / middle (average) / right of the x range where it can appear.
 */
fun planBake(a: SceneAssets, r: ClockRanges): List<List<BakeItem>> {
    val items = ArrayList<BakeItem>()
    val ic = Design.ICON_SIZE
    items.add(BakeItem(BakeKind.Circle, "Shortcut/camera_glass.png", Design.CAMERA_X - ic / 2, Design.ICON_Y - ic / 2, ic, ic))
    items.add(BakeItem(BakeKind.Circle, "Shortcut/flash_glass.png", Design.FLASH_X - ic / 2, Design.ICON_Y - ic / 2, ic, ic))
    for (p in 0..2) {
        items.add(
            BakeItem(
                BakeKind.Digit(a.dot), "time/time_dot_$p.png",
                r.dot.variantX(p).roundToInt(), Design.CLOCK_Y, a.dot.w, a.dot.h
            )
        )
    }
    val slots = mapOf(1 to 0..2, 2 to 0..9, 3 to 0..5, 4 to 0..9)
    for ((slot, digits) in slots) {
        for (d in digits) {
            val range = r.digit[slot * 10 + d] ?: continue
            val sdf = a.digits[d]
            for (p in 0..2) {
                items.add(
                    BakeItem(
                        BakeKind.Digit(sdf), "time/time_${slot}${d}${p}.png",
                        range.variantX(p).roundToInt(), Design.CLOCK_Y, sdf.w, sdf.h
                    )
                )
            }
        }
    }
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
    return groups
}

fun Bitmap.toPng(): ByteArray {
    val bo = ByteArrayOutputStream()
    compress(Bitmap.CompressFormat.PNG, 100, bo)
    return bo.toByteArray()
}

/**
 * Puts the glass over the normal wallpaper at its real position, captures the whole 1080x2400
 * screen at full resolution and crops every item. Items that do not overlap share one capture;
 * the PNG compression of the crops runs in parallel on other threads.
 */
@Composable
fun BakeScreen(
    a: SceneAssets,
    p: GlassParams,
    groups: List<List<BakeItem>>,
    onDone: (Map<String, ByteArray>) -> Unit,
    onError: (String) -> Unit
) {
    var idx by remember { mutableIntStateOf(0) }
    var done by remember { mutableIntStateOf(0) }
    val total = remember { groups.sumOf { it.size } }
    val layer = rememberGraphicsLayer()

    LaunchedEffect(Unit) {
        try {
            val jobs = ArrayList<Deferred<Pair<String, ByteArray>>>()
            for (i in groups.indices) {
                idx = i
                repeat(8) { withFrameNanos { } }
                delay(200)
                val img = layer.toImageBitmap()
                val bmp = img.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                if (bmp.width != Design.SCREEN_W || bmp.height != Design.SCREEN_H) {
                    error("capture is ${bmp.width}x${bmp.height}, expected ${Design.SCREEN_W}x${Design.SCREEN_H}")
                }
                for (item in groups[i]) {
                    val crop = Bitmap.createBitmap(bmp, item.x, item.y, item.w, item.h)
                    jobs.add(
                        async(Dispatchers.Default) {
                            val png = crop.toPng()
                            crop.recycle()
                            item.name to png
                        }
                    )
                }
                bmp.recycle()
                done += groups[i].size
            }
            val out = HashMap<String, ByteArray>()
            for (j in jobs) {
                val (n, b) = j.await()
                out[n] = b
            }
            onDone(out)
        } catch (e: Throwable) {
            onError(e.toString())
        }
    }

    val items = groups[min(idx, groups.size - 1)]
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0B0F14))) {
        val k = min(
            constraints.maxWidth.toFloat() / Design.SCREEN_W,
            constraints.maxHeight * 0.88f / Design.SCREEN_H
        )
        Box(Modifier.align(Alignment.TopStart)) {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(
                    Modifier
                        .fixedScaled(Design.SCREEN_W, Design.SCREEN_H, k)
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                ) {
                    key(idx) { BakeScene(a, p, items) }
                }
            }
        }
        BasicText(
            "Baking $done / $total ...",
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
fun coverToScreen(src: Bitmap): Bitmap {
    val tw = Design.SCREEN_W
    val th = Design.SCREEN_H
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
