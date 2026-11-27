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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import androidx.compose.ui.util.lerp
import kotlin.math.sign

class SheetPlan(val w: Int, val h: Int, val cells: List<BakeCell>)

/** All glass PNGs that must be produced, packed into sprite sheets that fit into a GPU texture. */
fun planBake(a: SceneAssets, p: GlassParams, avg: AvgPositions): List<SheetPlan> {
    val raw = p.luminance * 2f - 1f
    val l = sign(raw) * raw * raw
    val blurFactor = if (l > 0f) lerp(1f, 2f, l) else lerp(1f, 0.25f, -l)
    val blurPx = p.blur * Design.UI_SCALE * blurFactor
    val circleScale = Design.ICON_FILE.toFloat() / Design.ICON_SIZE

    class Item(val kind: BakeKind, val gw: Int, val gh: Int, val margin: Int)

    val items = ArrayList<Item>()
    val mDigit = max(32, ceil(blurPx).toInt() + 24)
    val slots = mapOf(1 to 0..2, 2 to 0..9, 3 to 0..5, 4 to 0..9)
    for ((slot, range) in slots) {
        for (d in range) {
            val sdf = a.digits[d]
            val x = avg.digit[slot * 10 + d] ?: continue
            items += Item(BakeKind.Digit(sdf, "time/time_${slot}${d}.png", x), sdf.w, sdf.h, mDigit)
        }
    }
    items += Item(BakeKind.Digit(a.dot, "time/time_dot.png", avg.dot), a.dot.w, a.dot.h, mDigit)
    val mCircle = max(32, ceil(blurPx * circleScale).toInt() + 24)
    items += Item(
        BakeKind.Circle("Shortcut/camera_glass.png", Design.CAMERA_X.toFloat(), Design.ICON_Y.toFloat()),
        Design.ICON_FILE, Design.ICON_FILE, mCircle
    )
    items += Item(
        BakeKind.Circle("Shortcut/flash_glass.png", Design.FLASH_X.toFloat(), Design.ICON_Y.toFloat()),
        Design.ICON_FILE, Design.ICON_FILE, mCircle
    )

    val maxW = 3600
    val maxH = 3600
    val sheets = ArrayList<SheetPlan>()
    var cells = ArrayList<BakeCell>()
    var curX = 0
    var curY = 0
    var rowH = 0
    var sheetW = 0
    fun flush() {
        if (cells.isNotEmpty()) {
            sheets += SheetPlan(max(sheetW, 1), max(curY + rowH, 1), cells)
        }
        cells = ArrayList()
        curX = 0; curY = 0; rowH = 0; sheetW = 0
    }
    for (item in items) {
        val cw = item.gw + item.margin * 2
        val ch = item.gh + item.margin * 2
        if (curX + cw > maxW) {          // next row
            curY += rowH
            curX = 0
            rowH = 0
        }
        if (curY + ch > maxH) flush()    // next sheet
        cells.add(BakeCell(item.kind, curX, curY, cw, ch, item.margin, item.gw, item.gh))
        curX += cw
        rowH = max(rowH, ch)
        sheetW = max(sheetW, curX)
    }
    flush()
    return sheets
}

fun Bitmap.toPng(): ByteArray {
    val bo = ByteArrayOutputStream()
    compress(Bitmap.CompressFormat.PNG, 100, bo)
    return bo.toByteArray()
}

/**
 * Renders every sheet (the same composables as the preview, just laid out in a grid),
 * captures it once and slices the PNGs. Shows the sheet scaled down while it works.
 */
@Composable
fun BakeScreen(
    a: SceneAssets,
    p: GlassParams,
    sheets: List<SheetPlan>,
    onDone: (Map<String, ByteArray>) -> Unit,
    onError: (String) -> Unit
) {
    var idx by remember { mutableIntStateOf(0) }
    val layer = rememberGraphicsLayer()

    LaunchedEffect(Unit) {
        try {
            val results = HashMap<String, ByteArray>()
            for (i in sheets.indices) {
                idx = i
                repeat(10) { withFrameNanos { } }
                delay(600)
                val img = layer.toImageBitmap()
                val bmp = img.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                withContext(Dispatchers.Default) {
                    for (c in sheets[i].cells) {
                        val name = when (val k = c.kind) {
                            is BakeKind.Digit -> k.outName
                            is BakeKind.Circle -> k.outName
                        }
                        val crop = Bitmap.createBitmap(bmp, c.x + c.margin, c.y + c.margin, c.gw, c.gh)
                        results[name] = crop.toPng()
                        crop.recycle()
                    }
                }
                bmp.recycle()
            }
            onDone(results)
        } catch (e: Throwable) {
            onError(e.toString())
        }
    }

    val sp = sheets[min(idx, sheets.size - 1)]
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0B0F14))) {
        val k = min(constraints.maxWidth.toFloat() / sp.w, constraints.maxHeight * 0.8f / sp.h)
        Box(Modifier.align(Alignment.TopStart).padding(top = 40.dp)) {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(
                    Modifier
                        .fixedScaled(sp.w, sp.h, k)
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                ) {
                    BakeSheet(a, p, sp.cells, sp.w, sp.h)
                }
            }
        }
        BasicText(
            "Baking ${min(idx + 1, sheets.size)}/${sheets.size} ...",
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

    val bo = ByteArrayOutputStream()
    val w = LockStyleWriter(bo)
    for ((name, data) in ls.entries) {
        val rel = name.removePrefix(ls.root)
        if (data == null) { w.dir(name); continue }
        if (rel in files || rel in drop) continue
        w.file(name, data)
    }
    for ((rel, data) in files) w.file(ls.root + rel, data)
    w.close()
    return bo.toByteArray()
}
