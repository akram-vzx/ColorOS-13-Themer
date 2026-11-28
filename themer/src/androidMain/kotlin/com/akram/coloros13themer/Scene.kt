package com.akram.coloros13themer

import android.graphics.Bitmap
import android.graphics.RuntimeShader
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import kotlin.math.PI
import kotlin.math.roundToInt

class SceneAssets(
    val bg: ImageBitmap,
    val bg1: ImageBitmap?,
    val navbar: ImageBitmap?,
    val symCamera: ImageBitmap,
    val symFlash: ImageBitmap,
    val symCameraBmp: Bitmap,
    val symFlashBmp: Bitmap,
    /** index 0..9 */
    val digits: List<DigitSdf>,
    val dot: DigitSdf,
    /** reference "minimum dimension" of a glyph (twice the thickest stroke radius) */
    val refDim: Float,
    val fontFamily: FontFamily?
) {
    val widths: IntArray = IntArray(10) { digits[it].w }
}

/** One glass digit: the lens uses the glyph as its shape. */
@Composable
fun GlassDigit(sdf: DigitSdf, backdrop: Backdrop, p: GlassParams, refDim: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .requiredSize(sdf.w.dp, sdf.h.dp)
            .drawPlainBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    commonGlassEffects(p, Design.UI_SCALE)
                    digitLens(sdf, p, Design.UI_SCALE, refDim)
                }
            )
    )
}

private const val NegCircleShader = """
uniform float2 size;
uniform float width;
uniform float alpha;
uniform float angle;

half4 main(float2 coord) {
    float2 c = coord - size * 0.5;
    float r = size.x * 0.5;
    float len = length(c);
    float sd = len - r;
    float2 n = len > 0.0001 ? c / len : float2(0.0, 0.0);
    float hw = max(width, 0.5);
    float band = clamp(1.0 - abs(sd + hw * 0.5) / (hw * 0.5 + 0.75), 0.0, 1.0);
    float2 L = float2(cos(angle), sin(angle));
    float k = clamp(alpha * abs(dot(n, L)) * band, 0.0, 1.0);
    return half4(0.0, 0.0, 0.0, k);
}
"""

/** One glass circle (library lens + angular highlight + dark "negative" highlight). [ui] = px per "dp". */
@Composable
fun GlassCircle(diameter: Int, ui: Float, backdrop: Backdrop, p: GlassParams, modifier: Modifier = Modifier) {
    val negShader = remember { RuntimeShader(NegCircleShader) }
    Box(
        modifier
            .requiredSize(diameter.dp, diameter.dp)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { CircleShape },
                effects = {
                    commonGlassEffects(p, ui)
                    val minDim = size.minDimension
                    lens(
                        refractionHeight = p.refractionHeight * minDim * 0.5f,
                        refractionAmount = p.refractionAmount * minDim,
                        depthEffect = true,
                        chromaticAberration = p.chromatic > 0f
                    )
                },
                highlight = {
                    Highlight(
                        width = (0.5f * ui).dp,
                        style = HighlightStyle.Default(
                            color = Color.White.copy(alpha = (0.5f * p.highlightStrength).coerceIn(0f, 1f)),
                            angle = p.highlightAngle
                        )
                    )
                },
                shadow = null,
                onDrawSurface = {
                    val a = (0.5f * p.negHighlight).coerceIn(0f, 1f)
                    if (a > 0.001f) {
                        negShader.setFloatUniform("size", size.width, size.height)
                        negShader.setFloatUniform("width", 0.5f * ui)
                        negShader.setFloatUniform("alpha", a)
                        negShader.setFloatUniform("angle", ((p.highlightAngle - 90f) * PI / 180.0).toFloat())
                        drawRect(ShaderBrush(negShader))
                    }
                }
            )
    )
}

/** The whole lock screen, 1080x2400 px (the caller provides Density(1f)). */
@Composable
fun LockScene(a: SceneAssets, p: GlassParams, hour: Int, minute: Int, dateText: String) {
    val backdrop = rememberLayerBackdrop()
    val sw = Design.SCREEN_W
    val sh = Design.SCREEN_H
    Box(Modifier.requiredSize(sw.dp, sh.dp)) {
        Image(a.bg, null, Modifier.requiredSize(sw.dp, sh.dp).layerBackdrop(backdrop))

        // clock
        val pos = clockLayout(a.widths, a.dot.w, hour, minute)
        val y = Design.CLOCK_Y
        GlassDigit(a.digits[hour / 10], backdrop, p, a.refDim, Modifier.offset { IntOffset(pos.x1.roundToInt(), y) })
        GlassDigit(a.digits[hour % 10], backdrop, p, a.refDim, Modifier.offset { IntOffset(pos.x2.roundToInt(), y) })
        GlassDigit(a.dot, backdrop, p, a.refDim, Modifier.offset { IntOffset(pos.xd.roundToInt(), y) })
        GlassDigit(a.digits[minute / 10], backdrop, p, a.refDim, Modifier.offset { IntOffset(pos.x3.roundToInt(), y) })
        GlassDigit(a.digits[minute % 10], backdrop, p, a.refDim, Modifier.offset { IntOffset(pos.x4.roundToInt(), y) })

        // overlay + date
        if (a.bg1 != null) {
            Image(a.bg1, null, Modifier.offset(0.dp, 6.dp).requiredSize(sw.dp, sh.dp))
        }
        BasicText(
            dateText,
            Modifier
                .offset(0.dp, 235.dp)
                .requiredSize(sw.dp, 100.dp)
                .graphicsLayer { alpha = p.dateAlpha.coerceIn(0f, 1f) },
            style = TextStyle(
                color = toneColor(p.dateHue, p.dateTone),
                fontSize = 63.sp,
                fontFamily = a.fontFamily,
                textAlign = TextAlign.Center
            )
        )

        // shortcuts
        val d = Design.ICON_SIZE
        val iy = Design.ICON_Y - d / 2
        GlassCircle(d, Design.UI_SCALE, backdrop, p, Modifier.offset { IntOffset(Design.CAMERA_X - d / 2, iy) })
        Image(a.symCamera, null, Modifier.offset { IntOffset(Design.CAMERA_X - d / 2, iy) }.requiredSize(d.dp, d.dp))
        GlassCircle(d, Design.UI_SCALE, backdrop, p, Modifier.offset { IntOffset(Design.FLASH_X - d / 2, iy) })
        Image(a.symFlash, null, Modifier.offset { IntOffset(Design.FLASH_X - d / 2, iy) }.requiredSize(d.dp, d.dp))
        if (a.navbar != null) {
            val nw = a.navbar.width
            val nh = a.navbar.height
            Image(
                a.navbar, null,
                Modifier.offset { IntOffset(540 - nw / 2, sh - 20 - nh / 2) }.requiredSize(nw.dp, nh.dp)
            )
        }
    }
}

/** What a baked image contains. */
sealed class BakeKind {
    class Digit(val sdf: DigitSdf) : BakeKind()
    object Circle : BakeKind()
}

/** One PNG to produce: the glass sits exactly at (x, y) of the real lock screen and that rectangle is cropped. */
class BakeItem(val kind: BakeKind, val name: String, val x: Int, val y: Int, val w: Int, val h: Int)

/**
 * The real lock screen background with a few glass items on top (non overlapping rectangles).
 * Same composables, same coordinates as the preview -> the crop is the exact glass seen in the preview.
 */
@Composable
fun BakeScene(a: SceneAssets, p: GlassParams, items: List<BakeItem>) {
    val backdrop = rememberLayerBackdrop()
    val sw = Design.SCREEN_W
    val sh = Design.SCREEN_H
    Box(Modifier.requiredSize(sw.dp, sh.dp)) {
        Image(a.bg, null, Modifier.requiredSize(sw.dp, sh.dp).layerBackdrop(backdrop))
        for (item in items) {
            val m = Modifier.offset { IntOffset(item.x, item.y) }
            when (val k = item.kind) {
                is BakeKind.Digit -> GlassDigit(k.sdf, backdrop, p, a.refDim, m)
                is BakeKind.Circle -> GlassCircle(item.w, Design.UI_SCALE, backdrop, p, m)
            }
        }
    }
}

/** Lays the content out at w x h px and shows it scaled by [k] (the top-left corner stays put). */
fun Modifier.fixedScaled(w: Int, h: Int, k: Float): Modifier =
    this
        .layout { measurable, _ ->
            val placeable = measurable.measure(Constraints.fixed(w, h))
            layout((w * k).roundToInt(), (h * k).roundToInt()) { placeable.place(0, 0) }
        }
        .graphicsLayer {
            scaleX = k
            scaleY = k
            transformOrigin = TransformOrigin(0f, 0f)
        }
