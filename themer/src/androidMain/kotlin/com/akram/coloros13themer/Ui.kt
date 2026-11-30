package com.akram.coloros13themer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFFEAF0F7)
val Dim = Color(0xFF9AA7B6)
val PanelBg = Color(0xE6121820)
val Accent = Color(0xFF4DA3FF)

@Composable
fun Label(text: String, size: Int = 14, color: Color = Ink, bold: Boolean = false, modifier: Modifier = Modifier) {
    BasicText(
        text,
        modifier,
        style = TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    )
}

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    !enabled -> Color(0xFF2A323C)
                    primary -> Accent
                    else -> Color(0xFF2B3542)
                }
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Label(text, 15, if (enabled) (if (primary) Color(0xFF04121F) else Ink) else Dim, bold = true)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Accent else Color(0xFF2B3542))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Label(text, 13, if (selected) Color(0xFF04121F) else Ink, bold = true)
    }
}

/** Slider. [brush] draws a colourful track (used by the tint colour). [mid] marks the default position. */
@Composable
fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    default: Float,
    brush: Brush? = null,
    mid: Float? = null,
    onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(label, 14)
            Label(valueText, 13, Dim)
        }
        var w by remember { mutableIntStateOf(1) }
        fun fromX(x: Float): Float {
            val f = (x / w.coerceAtLeast(1)).coerceIn(0f, 1f)
            return range.start + f * (range.endInclusive - range.start)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .onSizeChanged { w = it.width }
                .pointerInput(range) {
                    detectTapGestures(
                        onDoubleTap = { onChange(default) },
                        onTap = { o -> onChange(fromX(o.x)) }
                    )
                }
                .pointerInput(range) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> onChange(fromX(o.x)) }
                    ) { change, _ ->
                        change.consume()
                        onChange(fromX(change.position.x))
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val th = 8.dp.toPx()
                val top = (size.height - th) / 2f
                val r = CornerRadius(th / 2f, th / 2f)
                if (brush != null) {
                    drawRoundRect(brush, Offset(0f, top), Size(size.width, th), r)
                } else {
                    drawRoundRect(Color(0xFF2B3542), Offset(0f, top), Size(size.width, th), r)
                }
                val f = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                if (brush == null && f > 0.004f) {
                    drawRoundRect(Accent, Offset(0f, top), Size((size.width * f).coerceAtLeast(th), th), r)
                }
                if (mid != null) {
                    val mf = ((mid - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                    drawRect(Color(0x99FFFFFF), Offset(size.width * mf - 1f, top - 3.dp.toPx()), Size(2f, th + 6.dp.toPx()))
                }
                val cx = size.width * f
                drawCircle(Color.White, 11.dp.toPx(), Offset(cx, size.height / 2f))
                drawCircle(Color(0x33000000), 11.dp.toPx(), Offset(cx, size.height / 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
        }
    }
}

val HueBrush: Brush = Brush.horizontalGradient(
    (0..12).map { Color.hsv(it * 30f, 1f, 1f) }
)

/** black -> pure hue -> white */
fun toneBrush(hue: Float): Brush =
    Brush.horizontalGradient(listOf(Color.Black, Color.hsv(hue.coerceIn(0f, 1f) * 360f, 1f, 1f), Color.White))

/**
 * The edit list (like the glass playground). Double tap on a slider = back to its default.
 * [shortcuts] = true edits the shortcuts: they have their own look but always use the clock's blur / refraction /
 * chromatic aberration, so those sliders are not shown.
 */
@Composable
fun EditPanel(p: GlassParams, shortcuts: Boolean, onMatchClock: () -> Unit, modifier: Modifier = Modifier) {
    val d = if (shortcuts) ShortcutDefaults else GlassDefaults
    Column(modifier) {
        if (shortcuts) {
            Row(Modifier.padding(bottom = 4.dp)) { Btn("Match clock settings", onClick = onMatchClock) }
        } else {
            SliderRow("Blur radius", p.blur, 0f..32f, "%.1f".format(p.blur), d.blur) { p.blur = it }
            SliderRow("Refraction height", p.refractionHeight, 0f..1f, "%.2f".format(p.refractionHeight), d.refractionHeight) { p.refractionHeight = it }
            SliderRow("Refraction amount", p.refractionAmount, 0f..1f, "%.2f".format(p.refractionAmount), d.refractionAmount) { p.refractionAmount = it }
            SliderRow(
                "Chromatic aberration", p.chromatic, 0f..1f,
                if (p.chromatic > 0f) "on" else "off", d.chromatic
            ) { p.chromatic = it }
        }
        SliderRow("Luminance", p.luminance, 0f..1f, "%.2f".format(p.luminance), d.luminance, mid = 0.5f) { p.luminance = it }
        SliderRow("Highlight direction", p.highlightAngle, 0f..360f, "%d°".format(p.highlightAngle.toInt()), d.highlightAngle) { p.highlightAngle = it }
        SliderRow("Highlight strength", p.highlightStrength, 0f..2f, "%.2f".format(p.highlightStrength), d.highlightStrength) { p.highlightStrength = it }
        SliderRow("Highlight width", p.highlightWidth, 0f..2f, "%.2f".format(p.highlightWidth), d.highlightWidth, mid = 1f) { p.highlightWidth = it }
        SliderRow("Shadow strength", p.shadowStrength, 0f..2f, "%.2f".format(p.shadowStrength), d.shadowStrength) { p.shadowStrength = it }
        SliderRow("Shadow blur", p.shadowBlur, 0f..1f, "%.2f".format(p.shadowBlur), d.shadowBlur) { p.shadowBlur = it }
        SliderRow("Shadow opacity", p.shadowOpacity, 0f..1f, "%.2f".format(p.shadowOpacity), d.shadowOpacity) { p.shadowOpacity = it }
        SliderRow("Vibrance", p.vibrance, 0f..1f, "%.2f".format(p.vibrance), d.vibrance, mid = 0.5f) { p.vibrance = it }
        SliderRow("Tint blend", p.tintBlend, 0f..2f, "%.2f".format(p.tintBlend), d.tintBlend) { p.tintBlend = it }
        Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Hue blend", p.tintMode == 0) { p.tintMode = 0 }
            Chip("Hue + layer", p.tintMode == 1) { p.tintMode = 1 }
            Chip("Color layer", p.tintMode == 2) { p.tintMode = 2 }
        }
        SliderRow("Tint color", p.tintHue, 0f..1f, "%d°".format((p.tintHue * 360).toInt()), d.tintHue, brush = HueBrush) { p.tintHue = it }
        SliderRow("Tint tone (black / white)", p.tintTone, -1f..1f, "%.2f".format(p.tintTone), d.tintTone, brush = toneBrush(p.tintHue), mid = 0f) { p.tintTone = it }
    }
}

/** "Other" settings. */
@Composable
fun OtherPanel(p: GlassParams, onResetAll: () -> Unit, modifier: Modifier = Modifier) {
    val d = GlassDefaults
    Column(modifier) {
        Label("Glass shape", 15, bold = true, modifier = Modifier.padding(bottom = 4.dp))
        SliderRow("Curve smoothing", p.curveSmooth, 0f..1f, "%.2f".format(p.curveSmooth), d.curveSmooth) { p.curveSmooth = it }
        SliderRow("Outer corner smoothing", p.cornerSmooth, 0f..1f, "%.2f".format(p.cornerSmooth), d.cornerSmooth) { p.cornerSmooth = it }
        SliderRow("Corner threshold", p.cornerThreshold, 0f..1f, "%.2f".format(p.cornerThreshold), d.cornerThreshold) { p.cornerThreshold = it }
        Label("Date", 15, bold = true, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        SliderRow("Date color", p.dateHue, 0f..1f, "%d°".format((p.dateHue * 360).toInt()), d.dateHue, brush = HueBrush) { p.dateHue = it }
        SliderRow("Date saturation", p.dateSat, 0f..1f, "%.2f".format(p.dateSat), d.dateSat) { p.dateSat = it }
        SliderRow("Date tone (black / white)", p.dateTone, -1f..1f, "%.2f".format(p.dateTone), d.dateTone, brush = toneBrush(p.dateHue), mid = 0f) { p.dateTone = it }
        SliderRow("Date opacity", p.dateAlpha, 0f..1f, "%.2f".format(p.dateAlpha), d.dateAlpha) { p.dateAlpha = it }
        Box(Modifier.padding(top = 12.dp)) { Btn("Reset all", onClick = onResetAll) }
    }
}
