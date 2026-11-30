package com.akram.coloros13themer

import android.content.Context
import androidx.compose.ui.graphics.Color
import java.util.Locale
import kotlin.math.roundToInt

/** Positions of the 4 digit slots + the dot, same maths as the lock screen XML. */
class ClockPos(val x1: Float, val x2: Float, val xd: Float, val x3: Float, val x4: Float)

fun clockLayout(w: IntArray, wDot: Int, hour: Int, minute: Int, sp: Int = Design.CLOCK_SPACE): ClockPos {
    val d1 = hour / 10
    val d2 = hour % 10
    val d3 = minute / 10
    val d4 = minute % 10
    val ws1 = w[d1]
    val ws2 = w[d2]
    val ws3 = w[d3]
    val ws4 = w[d4]
    val tot = ws1 + ws2 + wDot + ws3 + ws4 + 4 * sp
    val x1 = Design.SCREEN_W / 2f - tot / 2f
    val x2 = x1 + ws1 + sp
    val xd = x2 + ws2 + sp
    val x3 = xd + wDot + sp
    val x4 = x3 + ws3 + sp
    return ClockPos(x1, x2, xd, x3, x4)
}

/**
 * Where one digit (or the dot) can appear: the x range over all 24h times and its average.
 * The range is cut in 3 equal parts -> 3 baked copies:
 *   0 = left  (centre of the left third)
 *   1 = middle (the average)
 *   2 = right (centre of the right third)
 */
class SlotRange(val min: Float, val max: Float, val avg: Float) {
    val t1: Float get() = min + (max - min) / 3f
    val t2: Float get() = min + (max - min) * 2f / 3f

    fun variantX(p: Int): Float = when (p) {
        0 -> min + (max - min) / 6f
        1 -> avg
        else -> min + (max - min) * 5f / 6f
    }
}

/** key of [digit] = slot * 10 + digit (slot 1..4) */
class ClockRanges(val digit: Map<Int, SlotRange>, val dot: SlotRange)

fun clockRanges(w: IntArray, wDot: Int): ClockRanges {
    val mn = HashMap<Int, Float>()
    val mx = HashMap<Int, Float>()
    val sum = HashMap<Int, Double>()
    val cnt = HashMap<Int, Int>()
    fun add(k: Int, x: Float) {
        mn[k] = minOf(mn[k] ?: Float.MAX_VALUE, x)
        mx[k] = maxOf(mx[k] ?: -Float.MAX_VALUE, x)
        sum[k] = (sum[k] ?: 0.0) + x
        cnt[k] = (cnt[k] ?: 0) + 1
    }
    for (h in 0..23) for (m in 0..59) {
        val p = clockLayout(w, wDot, h, m)
        add(10 + h / 10, p.x1)
        add(20 + h % 10, p.x2)
        add(30 + m / 10, p.x3)
        add(40 + m % 10, p.x4)
        add(0, p.xd)
    }
    fun range(k: Int) = SlotRange(mn[k]!!, mx[k]!!, (sum[k]!! / cnt[k]!!).toFloat())
    val digits = HashMap<Int, SlotRange>()
    for (k in mn.keys) if (k != 0) digits[k] = range(k)
    return ClockRanges(digits, range(0))
}

private fun f2(v: Float): String = String.format(Locale.US, "%.2f", v)

/** Thresholds + the "which copy" variables for every slot. */
private fun pickVars(r: ClockRanges): String {
    val slots = mapOf(1 to 0..2, 2 to 0..9, 3 to 0..5, 4 to 0..9)
    val sb = StringBuilder()
    sb.append("<!-- Which baked copy to show: 0 = left, 1 = middle (average), 2 = right.\n")
    sb.append("     Lo/Hi = the 1/3 and 2/3 points of the x range of the digit currently shown in the slot -->\n")
    for ((slot, digits) in slots) {
        val lo = digits.joinToString("+") { d -> "${f2(r.digit[slot * 10 + d]!!.t1)}*eq(#ckD$slot,$d)" }
        val hi = digits.joinToString("+") { d -> "${f2(r.digit[slot * 10 + d]!!.t2)}*eq(#ckD$slot,$d)" }
        sb.append("<Var name=\"ckLo$slot\" expression=\"$lo\"/>\n")
        sb.append("<Var name=\"ckHi$slot\" expression=\"$hi\"/>\n")
        sb.append("<Var name=\"ckPk$slot\" expression=\"ge(#ckX$slot,#ckLo$slot)+ge(#ckX$slot,#ckHi$slot)\"/>\n")
    }
    sb.append("<Var name=\"ckPkd\" expression=\"ge(#ckXd,${f2(r.dot.t1)})+ge(#ckXd,${f2(r.dot.t2)})\"/>\n")
    return sb.toString()
}

private fun clockGroup(): String {
    val pad = Design.PAD
    val sb = StringBuilder()
    sb.append("\t<!-- Clock: only the fade-in (alpha 50% -> 100%, 1s), it replays every time the lock screen is shown -->\n")
    sb.append("\t<Group x=\"0\" y=\"0\" alpha=\"128+127*#ckEase\">\n")
    sb.append("\t\t<!-- baked glass digits (with a ${pad}px transparent margin for the shadow).\n")
    sb.append("\t\t     file = time_{slot}{digit}{copy}.png  (copy: 0 left, 1 middle, 2 right) -->\n")
    for (slot in 1..4) {
        if (slot == 3) {
            sb.append("\t\t<Image x=\"#ckSXd-$pad\" y=\"#ckY-$pad\" src=\"time/time_dot.png\" srcid=\"#ckSSd\" alpha=\"255\"/>\n")
        }
        sb.append("\t\t<Image x=\"#ckSX$slot-$pad\" y=\"#ckY-$pad\" src=\"time/time.png\" srcid=\"#ckSS$slot\" alpha=\"255\"/>\n")
    }
    sb.append("\t</Group>\n")
    return sb.toString()
}

fun colorHex(c: Color, alpha: Float): String {
    fun h(v: Float) = (v.coerceIn(0f, 1f) * 255f).roundToInt()
    return String.format(Locale.US, "#%02X%02X%02X%02X", h(alpha), h(c.red), h(c.green), h(c.blue))
}

/** Builds the new manifest.xml from the assets/manifest templates. */
fun buildManifest(context: Context, w: IntArray, wDot: Int, ranges: ClockRanges, dateColor: String): String {
    fun asset(n: String) = context.assets.open("manifest/$n.xml").bufferedReader(Charsets.UTF_8).use { it.readText() }
    var vars = asset("clockVars")
    for (i in 0..9) vars = vars.replace("@W$i@", w[i].toString())
    vars = vars.replace("@WDOT@", wDot.toString())
        .replace("@SP@", Design.CLOCK_SPACE.toString())
        .replace("@Y@", Design.CLOCK_Y.toString())
        .replace("@@PICKVARS@@", pickVars(ranges))
        .replace("@@STOREDVARS@@", asset("clockStored"))
    return asset("tpl")
        .replace("@@CLOCKVARS@@", vars)
        .replace("@@CLOCK@@", clockGroup())
        .replace("@@ICONVARS@@", asset("iconVars"))
        .replace("@@CAMERA@@", glassSize(asset("camGlass")))
        .replace("@@FLASH@@", glassSize(asset("flashGlass")))
        .replace("@@DATECOLOR@@", dateColor)
}

/** The baked circle PNG has [Design.PAD] px of margin: bigger image, same centre, same pivot point. */
private fun glassSize(xml: String): String {
    val size = Design.ICON_SIZE + 2 * Design.PAD
    val pivot = 63 + Design.PAD
    return xml.lines().joinToString("\n") { line ->
        if (line.contains("_glass.png")) {
            line.replace("w=\"140\" h=\"140\"", "w=\"$size\" h=\"$size\"")
                .replace("pivotX=\"63\" pivotY=\"63\"", "pivotX=\"$pivot\" pivotY=\"$pivot\"")
        } else line
    }
}
