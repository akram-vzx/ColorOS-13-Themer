package com.akram.coloros13themer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** One thing to draw on the 1080x2400 preview: an image or a text. */
class DrawOp(
    val bmp: ImageBitmap?,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val alpha: Float,
    val text: String? = null,
    val color: Int = 0,
    val size: Float = 0f,
    val align: String = "left",
    val typeface: Typeface? = null
)

/** Small recursive-descent evaluator of the expressions used in lockstyle manifests. */
private class ExprParser(private val src: String, private val v: (String) -> Double) {
    private var pos = 0

    fun parse(): Double = orExpr()

    private fun ws() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }

    private fun peek(s: String): Boolean {
        ws()
        return src.startsWith(s, pos)
    }

    private fun orExpr(): Double {
        var l = andExpr()
        while (peek("||")) {
            pos += 2
            val r = andExpr()
            l = if (l != 0.0 || r != 0.0) 1.0 else 0.0
        }
        return l
    }

    private fun andExpr(): Double {
        var l = cmpExpr()
        while (peek("&&")) {
            pos += 2
            val r = cmpExpr()
            l = if (l != 0.0 && r != 0.0) 1.0 else 0.0
        }
        return l
    }

    private fun cmpExpr(): Double {
        var l = addExpr()
        while (true) {
            l = when {
                peek("==") -> { pos += 2; if (l == addExpr()) 1.0 else 0.0 }
                peek("!=") -> { pos += 2; if (l != addExpr()) 1.0 else 0.0 }
                peek("<=") -> { pos += 2; if (l <= addExpr()) 1.0 else 0.0 }
                peek(">=") -> { pos += 2; if (l >= addExpr()) 1.0 else 0.0 }
                peek("<") -> { pos += 1; if (l < addExpr()) 1.0 else 0.0 }
                peek(">") -> { pos += 1; if (l > addExpr()) 1.0 else 0.0 }
                else -> return l
            }
        }
    }

    private fun addExpr(): Double {
        var l = mulExpr()
        while (true) {
            ws()
            if (pos < src.length && src[pos] == '+') {
                pos++
                l += mulExpr()
            } else if (pos < src.length && src[pos] == '-') {
                pos++
                l -= mulExpr()
            } else return l
        }
    }

    private fun mulExpr(): Double {
        var l = unary()
        while (true) {
            ws()
            if (pos < src.length && src[pos] == '*') {
                pos++
                l *= unary()
            } else if (pos < src.length && src[pos] == '/') {
                pos++
                val r = unary()
                l = if (r != 0.0) l / r else 0.0
            } else if (pos < src.length && src[pos] == '%') {
                pos++
                val r = unary()
                l = if (r != 0.0) l % r else 0.0
            } else return l
        }
    }

    private fun unary(): Double {
        ws()
        if (pos < src.length) {
            when (src[pos]) {
                '-' -> { pos++; return -unary() }
                '+' -> { pos++; return unary() }
                '!' -> if (!src.startsWith("!=", pos)) { pos++; return if (unary() == 0.0) 1.0 else 0.0 }
            }
        }
        return primary()
    }

    private fun isIdent(c: Char) = c.isLetterOrDigit() || c == '_'

    private fun primary(): Double {
        ws()
        if (pos >= src.length) return 0.0
        val c = src[pos]
        if (c == '(') {
            pos++
            val r = orExpr()
            ws()
            if (pos < src.length && src[pos] == ')') pos++
            return r
        }
        if (c == '#') {
            pos++
            val st = pos
            while (pos < src.length && (isIdent(src[pos]) || src[pos] == '.')) pos++
            return v(src.substring(st, pos))
        }
        if (c.isDigit() || c == '.') {
            val st = pos
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
            return src.substring(st, pos).toDoubleOrNull() ?: 0.0
        }
        if (c == '\'' || c == '"') {
            pos++
            while (pos < src.length && src[pos] != c) pos++
            if (pos < src.length) pos++
            return 0.0
        }
        if (c.isLetter() || c == '_') {
            val st = pos
            while (pos < src.length && isIdent(src[pos])) pos++
            val name = src.substring(st, pos).lowercase()
            ws()
            if (pos < src.length && src[pos] == '(') {
                pos++
                val args = ArrayList<Double>()
                ws()
                if (pos < src.length && src[pos] == ')') {
                    pos++
                } else {
                    while (true) {
                        args.add(orExpr())
                        ws()
                        if (pos < src.length && src[pos] == ',') {
                            pos++
                            continue
                        }
                        if (pos < src.length && src[pos] == ')') pos++
                        break
                    }
                }
                return call(name, args)
            }
            return 0.0
        }
        pos++
        return 0.0
    }

    private fun b(x: Boolean) = if (x) 1.0 else 0.0

    private fun call(n: String, a: List<Double>): Double {
        fun g(i: Int) = if (i < a.size) a[i] else 0.0
        return when (n) {
            "eq" -> b(g(0) == g(1))
            "ne" -> b(g(0) != g(1))
            "ge" -> b(g(0) >= g(1))
            "gt" -> b(g(0) > g(1))
            "le" -> b(g(0) <= g(1))
            "lt" -> b(g(0) < g(1))
            "int" -> g(0).toLong().toDouble()
            "abs" -> kotlin.math.abs(g(0))
            "min" -> minOf(g(0), g(1))
            "max" -> maxOf(g(0), g(1))
            "not" -> b(g(0) == 0.0)
            "ifelse" -> if (g(0) != 0.0) g(1) else g(2)
            "sin" -> kotlin.math.sin(g(0))
            "cos" -> kotlin.math.cos(g(0))
            "tan" -> kotlin.math.tan(g(0))
            "sqrt" -> sqrt(kotlin.math.max(g(0), 0.0))
            "pow" -> Math.pow(g(0), g(1))
            "floor" -> kotlin.math.floor(g(0))
            "ceil" -> kotlin.math.ceil(g(0))
            "round" -> kotlin.math.round(g(0))
            else -> 0.0
        }
    }
}

/**
 * Draws the lock screen described by a lockstyle manifest.xml: Wallpaper, Image, Group and DateTime elements
 * (everything that is idle on a real lock screen). Variables are evaluated from their expressions, animations take
 * their final value, unknown variables are 0. Nothing is saved.
 */
class ManifestRenderer(private val ls: LockStyle, private val cacheDir: File) {
    private val doc: Element
    private val vars = HashMap<String, Element>()
    private val images = HashMap<String, ImageBitmap?>()
    private val fonts = HashMap<String, Typeface?>()
    private val cache = HashMap<String, Double>()
    private val stack = HashSet<String>()
    private var hour = 0
    private var minute = 0

    init {
        val bytes = ls.bytes("manifest.xml") ?: error("manifest.xml is missing")
        val d = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        doc = d.documentElement
        collect(doc)
    }

    private fun collect(e: Element) {
        var n = e.firstChild
        while (n != null) {
            if (n is Element) {
                if (n.tagName == "Var" && n.getAttribute("name").isNotEmpty()) vars[n.getAttribute("name")] = n
                collect(n)
            }
            n = n.nextSibling
        }
    }

    private fun childrenOf(e: Element, tag: String): List<Element> {
        val out = ArrayList<Element>()
        var n = e.firstChild
        while (n != null) {
            if (n is Element && n.tagName == tag) out.add(n)
            n = n.nextSibling
        }
        return out
    }

    private fun value(name: String): Double {
        when (name) {
            "screen_width" -> return Design.SCREEN_W.toDouble()
            "screen_height" -> return Design.SCREEN_H.toDouble()
            "hour24" -> return hour.toDouble()
            "hour12" -> return (if (hour % 12 == 0) 12 else hour % 12).toDouble()
            "minute" -> return minute.toDouble()
            "second" -> return 0.0
        }
        cache[name]?.let { return it }
        val e = vars[name] ?: return 0.0
        if (!stack.add(name)) return 0.0
        var v = 0.0
        try {
            val ani = childrenOf(e, "VariableAnimation").firstOrNull()
            if (ani != null) {
                val frames = childrenOf(ani, "AniFrame").map { it.getAttribute("value").toDoubleOrNull() ?: 0.0 }
                // our clock animations (ck*) end at their final value, any other animation is idle (first frame)
                v = if (name.startsWith("ck")) (frames.lastOrNull() ?: 0.0) else (frames.firstOrNull() ?: 0.0)
            } else {
                val ex = e.getAttribute("expression")
                v = if (ex.isEmpty()) 0.0 else eval(ex)
            }
        } finally {
            stack.remove(name)
        }
        cache[name] = v
        return v
    }

    private fun eval(expr: String): Double = ExprParser(expr) { value(it) }.parse()

    private fun num(e: Element, attr: String, def: Double): Double {
        val s = e.getAttribute(attr)
        return if (s.isEmpty()) def else eval(s)
    }

    private fun visible(e: Element): Boolean {
        val s = e.getAttribute("visibility")
        return s.isEmpty() || eval(s) != 0.0
    }

    private fun bitmap(path: String): ImageBitmap? {
        if (images.containsKey(path)) return images[path]
        val bytes = ls.bytes(path)
        val bmp: Bitmap? = if (bytes == null) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        val ib = bmp?.asImageBitmap()
        images[path] = ib
        return ib
    }

    private fun font(path: String): Typeface? {
        if (path.isEmpty()) return null
        if (fonts.containsKey(path)) return fonts[path]
        val bytes = ls.bytes(path)
        var tf: Typeface? = null
        if (bytes != null) {
            try {
                val f = File(cacheDir, "preview_font_" + path.replace('/', '_'))
                f.writeBytes(bytes)
                tf = Typeface.createFromFile(f)
            } catch (_: Throwable) {
            }
        }
        fonts[path] = tf
        return tf
    }

    /** Builds the list of things to draw for the time [h]:[m]. */
    fun render(h: Int, m: Int): List<DrawOp> {
        hour = h
        minute = m
        cache.clear()
        val ops = ArrayList<DrawOp>()
        walk(doc, 0.0, 0.0, 1.0, ops)
        return ops
    }

    private fun alphaOf(e: Element): Double = (num(e, "alpha", 255.0) / 255.0).coerceIn(0.0, 1.0)

    private fun walk(parent: Element, ox: Double, oy: Double, a: Double, ops: MutableList<DrawOp>) {
        var n = parent.firstChild
        while (n != null) {
            if (n is Element) {
                try {
                    when (n.tagName) {
                        "Group" -> if (visible(n)) walk(n, ox + num(n, "x", 0.0), oy + num(n, "y", 0.0), a * alphaOf(n), ops)
                        "Image" -> image(n, ox, oy, a, ops)
                        "Wallpaper" -> {
                            val bmp = bitmap(n.getAttribute("src"))
                            if (bmp != null) {
                                ops.add(DrawOp(bmp, (ox + num(n, "x", 0.0)).toFloat(), (oy + num(n, "y", 0.0)).toFloat(), bmp.width.toFloat(), bmp.height.toFloat(), a.toFloat()))
                            }
                        }
                        "DateTime" -> dateTime(n, ox, oy, a, ops)
                    }
                } catch (_: Throwable) {
                    // one broken element must not stop the whole preview
                }
            }
            n = n.nextSibling
        }
    }

    private fun image(n: Element, ox: Double, oy: Double, a: Double, ops: MutableList<DrawOp>) {
        val src = n.getAttribute("src")
        if (src.isEmpty() || !visible(n)) return
        var path = src
        val sid = n.getAttribute("srcid")
        if (sid.isNotEmpty()) {
            val id = eval(sid).toInt()
            val dot = src.lastIndexOf('.')
            if (dot > 0) path = src.substring(0, dot) + "_" + id + src.substring(dot)
        }
        val bmp = bitmap(path) ?: return
        val w = num(n, "w", bmp.width.toDouble())
        val h = num(n, "h", bmp.height.toDouble())
        var x = ox + num(n, "x", 0.0)
        var y = oy + num(n, "y", 0.0)
        if (n.getAttribute("align") == "center") x -= w / 2
        if (n.getAttribute("alignV") == "center") y -= h / 2
        ops.add(DrawOp(bmp, x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), (a * alphaOf(n)).toFloat()))
    }

    private fun dateTime(n: Element, ox: Double, oy: Double, a: Double, ops: MutableList<DrawOp>) {
        if (!visible(n)) return
        val fmt = n.getAttribute("format").ifEmpty { "EEEE, d MMMM" }
        val text = try {
            SimpleDateFormat(fmt, Locale.ENGLISH).format(Date())
        } catch (_: Throwable) {
            fmt
        }
        val col = try {
            android.graphics.Color.parseColor(n.getAttribute("color").ifEmpty { "#FFFFFFFF" })
        } catch (_: Throwable) {
            android.graphics.Color.WHITE
        }
        ops.add(
            DrawOp(
                null, (ox + num(n, "x", 0.0)).toFloat(), (oy + num(n, "y", 0.0)).toFloat(), 0f, 0f, a.toFloat(),
                text = text, color = col, size = num(n, "size", 40.0).toFloat(),
                align = n.getAttribute("align").ifEmpty { "left" }, typeface = font(n.getAttribute("typeface"))
            )
        )
    }
}

/** Pick a lockstyle (or a whole .theme), press Preview, see its lock screen. Nothing is saved. */
@Composable
fun PreviewScreen(model: AppModel) {
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { model.loadPreviewSource(uri) }
    }
    val renderer = model.previewRenderer

    if (renderer == null) {
        // same layout as the dock chooser
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Label("Preview", 26, bold = true)
            Label("اختر ملف lockstyle أو ملف الثيم (.theme) كاملًا ثم اضغط معاينة. لا يتم حفظ شيء.", 14, Dim)
            Btn(if (model.previewSource != null) "تبديل الملف" else "اختيار ملف", primary = model.previewSource == null) { pick.launch(arrayOf("*/*")) }
            Label(if (model.previewName.isNotEmpty()) model.previewName else "لم يتم اختيار ملف", 13, Dim)
            Btn("معاينة", primary = true, enabled = model.previewSource != null) { model.buildPreview() }
            Btn("رجوع") { model.screen = Screen.Home }
            if (model.previewError.isNotEmpty()) Label(model.previewError, 13, Color(0xFFFF8A80))
        }
        return
    }

    val nowMin = remember { currentMinutes() }
    var minutes by remember { mutableIntStateOf(nowMin) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("رجوع") { model.previewRenderer = null }
            Btn("تبديل الملف") { model.previewRenderer = null; pick.launch(arrayOf("*/*")) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val ops by produceState<List<DrawOp>>(emptyList(), renderer, minutes) {
                value = withContext(Dispatchers.Default) {
                    try {
                        renderer.render(minutes / 60, minutes % 60)
                    } catch (e: Throwable) {
                        emptyList()
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val k = min(constraints.maxWidth.toFloat() / Design.SCREEN_W, constraints.maxHeight.toFloat() / Design.SCREEN_H)
                Box(Modifier.align(Alignment.TopCenter)) {
                    CompositionLocalProvider(LocalDensity provides Density(1f)) {
                        Box(Modifier.fixedScaled(Design.SCREEN_W, Design.SCREEN_H, k)) {
                            PreviewCanvas(ops)
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
            SliderRow(
                "Time", minutes.toFloat(), 0f..1439f,
                "%02d:%02d".format(minutes / 60, minutes % 60), nowMin.toFloat()
            ) { minutes = it.roundToInt().coerceIn(0, 1439) }
        }
    }
}

private fun currentMinutes(): Int {
    val c = java.util.Calendar.getInstance()
    return c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
}

@Composable
private fun PreviewCanvas(ops: List<DrawOp>) {
    Canvas(Modifier.requiredSize(Design.SCREEN_W.dp, Design.SCREEN_H.dp)) {
        drawRect(Color.Black)
        for (op in ops) {
            val bmp = op.bmp
            if (bmp != null) {
                drawImage(
                    bmp,
                    dstOffset = IntOffset(op.x.roundToInt(), op.y.roundToInt()),
                    dstSize = IntSize(op.w.roundToInt().coerceAtLeast(1), op.h.roundToInt().coerceAtLeast(1)),
                    alpha = op.alpha.coerceIn(0f, 1f),
                    filterQuality = FilterQuality.Medium
                )
            } else if (op.text != null) {
                drawIntoCanvas { c ->
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                    paint.textSize = op.size
                    paint.color = op.color
                    paint.alpha = ((paint.alpha / 255f) * op.alpha * 255f).roundToInt().coerceIn(0, 255)
                    if (op.typeface != null) paint.typeface = op.typeface
                    paint.textAlign = when (op.align) {
                        "center" -> Paint.Align.CENTER
                        "right" -> Paint.Align.RIGHT
                        else -> Paint.Align.LEFT
                    }
                    c.nativeCanvas.drawText(op.text, op.x, op.y - paint.ascent(), paint)
                }
            }
        }
    }
}
