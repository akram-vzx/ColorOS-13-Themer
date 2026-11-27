package com.akram.coloros13themer

import android.content.Context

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

/** Average x position of every (slot,digit) over all 24h times -> where each baked PNG sits on average. */
class AvgPositions(val digit: Map<Int, Float>, val dot: Float)

fun averagePositions(w: IntArray, wDot: Int): AvgPositions {
    val sum = HashMap<Int, Double>()
    val cnt = HashMap<Int, Int>()
    var dotSum = 0.0
    var dotCnt = 0
    fun add(slot: Int, digit: Int, x: Float) {
        val k = slot * 10 + digit
        sum[k] = (sum[k] ?: 0.0) + x
        cnt[k] = (cnt[k] ?: 0) + 1
    }
    for (h in 0..23) for (m in 0..59) {
        val p = clockLayout(w, wDot, h, m)
        add(1, h / 10, p.x1)
        add(2, h % 10, p.x2)
        add(3, m / 10, p.x3)
        add(4, m % 10, p.x4)
        dotSum += p.xd
        dotCnt++
    }
    val map = HashMap<Int, Float>()
    for ((k, v) in sum) map[k] = (v / cnt[k]!!).toFloat()
    return AvgPositions(map, (dotSum / dotCnt).toFloat())
}

/** Builds the new manifest.xml from the assets/manifest templates. */
fun buildManifest(context: Context, w: IntArray, wDot: Int): String {
    fun asset(n: String) = context.assets.open("manifest/$n.xml").bufferedReader(Charsets.UTF_8).use { it.readText() }
    var vars = asset("clockVars")
    for (i in 0..9) vars = vars.replace("@W$i@", w[i].toString())
    vars = vars.replace("@WDOT@", wDot.toString())
        .replace("@SP@", Design.CLOCK_SPACE.toString())
        .replace("@Y@", Design.CLOCK_Y.toString())
    return asset("tpl")
        .replace("@@CLOCKVARS@@", vars)
        .replace("@@CLOCK@@", asset("clockGlass"))
        .replace("@@ICONVARS@@", asset("iconVars"))
        .replace("@@CAMERA@@", asset("camGlass"))
        .replace("@@FLASH@@", asset("flashGlass"))
}
