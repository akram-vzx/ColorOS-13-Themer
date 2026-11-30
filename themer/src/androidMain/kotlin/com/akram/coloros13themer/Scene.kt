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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
import com.kyant.shapes.RoundedRectangle
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class SceneAssets(
    val bg: ImageBitmap,
    val bg1: ImageBitmap?,
    val navbar: ImageBitmap?,
    val symCamera: ImageBitmap,
    val symFlash: ImageBitmap,
    val symCameraBmp: Bitmap,
    val symFlashBmp: Bitmap,
    /** the white-on-transparent masks of time_0 .. time_9 (index 0..9) and time_dot (index 10) */
    val masks: List<Bitmap>,
    /** distance fields (scale 1) of the same glyphs, index 0..9 and 10 = dot */
    val sdfs: List<DigitSdf>,
    /** reference "minimum dimension" of a glyph (twice the thickest stroke radius) */
    val refDim: Float,
    val fontFamily: FontFamily?
) {
    val digits: List<DigitSdf> get() = sdfs.subList(0, 10)
    val dot: DigitSdf get() = sdfs[10]
    val widths: IntArray = IntArray(10) { sdfs[it].w }
}

/**
 * One glass digit. The box is the glyph + [Design.PAD] px of margin on every side (room for the shadow),
 * the glass itself only exists where the PNG mask is white.
 */
@Composable
fun GlassDigit(sdf: DigitSdf, backdrop: Backdrop, p: GlassParams, refDim: Float, modifier: Modifier = Modifier) {
    val sc = sdf.scale.toFloat()
    Box(
        modifier
            .requiredSize(sdf.texW.dp, sdf.texH.dp)
            .drawPlainBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    commonGlassEffects(p, Design.UI_SCALE * sc)
                    digitLens(sdf, p, Design.UI_SCALE * sc, refDim, sc)
                }
            )
    )
}

private const val CircleShadowShader = """
uniform float2 size;
uniform float radius;
uniform float reach;
uniform float alpha;
uniform float angle;

half4 main(float2 coord) {
    float2 c = coord - size * 0.5;
    float len = length(c);
    float sd = len - radius;
    if (sd <= -0.75) {
        return half4(0.0);
    }
    float2 n = len > 0.0001 ? c / len : float2(0.0, 0.0);
    float cov = clamp(0.5 - sd, 0.0, 1.0);
    float prof = 1.0 - smoothstep(0.0, reach, max(sd, 0.0));
    float2 L = float2(cos(angle), sin(angle));
    float k = clamp(alpha * abs(dot(n, L)) * prof, 0.0, 1.0) * (1.0 - cov);
    return half4(0.0, 0.0, 0.0, half(k));
}
"""

/** The glass circle of the library (lens + angular highlight). [diameter] px, [ui] = px per "dp". */
@Composable
private fun GlassCircle(diameter: Int, ui: Float, backdrop: Backdrop, p: GlassParams, base: GlassParams, modifier: Modifier = Modifier) {
    Box(
        modifier
            .requiredSize(diameter.dp, diameter.dp)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { CircleShape },
                effects = {
                    commonGlassEffects(p, ui, base)
                    val minDim = size.minDimension
                    lens(
                        refractionHeight = (base.refractionHeight * minDim * 0.5f).coerceAtLeast(0.01f),
                        refractionAmount = (base.refractionAmount * minDim).coerceAtLeast(0.01f),
                        depthEffect = true,
                        chromaticAberration = base.chromatic > 0f
                    )
                },
                highlight = {
                    Highlight(
                        width = (0.5f * ui * p.highlightWidth.coerceAtLeast(0.1f)).dp,
                        style = HighlightStyle.Default(
                            color = Color.White.copy(alpha = (0.5f * p.highlightStrength).coerceIn(0f, 1f)),
                            angle = p.highlightAngle
                        )
                    )
                },
                shadow = null
            )
    )
}

/**
 * A shortcut circle: the shadow is drawn behind (outside the circle only), the glass on top.
 * The item is (140 + 2 * PAD) * [s] px wide. [s] = super-sampling (1 preview, 2 bake).
 */
@Composable
fun CircleItem(s: Int, backdrop: Backdrop, p: GlassParams, base: GlassParams, modifier: Modifier = Modifier) {
    val dd = Design.ICON_SIZE * s
    val pad = Design.PAD * s
    val total = dd + 2 * pad
    val shader = remember { RuntimeShader(CircleShadowShader) }
    Box(
        modifier
            .requiredSize(total.dp, total.dp)
            .drawBehind {
                val a = (0.5f * p.shadowStrength).coerceIn(0f, 1f) * p.shadowOpacity.coerceIn(0f, 1f)
                if (a > 0.001f) {
                    shader.setFloatUniform("size", size.width, size.height)
                    shader.setFloatUniform("radius", dd / 2f)
                    shader.setFloatUniform("reach", (2f + p.shadowBlur.coerceIn(0f, 1f) * 14f) * s)
                    shader.setFloatUniform("alpha", a)
                    shader.setFloatUniform("angle", ((p.highlightAngle - 90f) * PI / 180.0).toFloat())
                    drawRect(ShaderBrush(shader))
                }
            }
    ) {
        GlassCircle(dd, Design.UI_SCALE * s, backdrop, p, base, Modifier.offset(pad.dp, pad.dp))
    }
}

/** The whole lock screen, 1080x2400 px (the caller provides Density(1f)). */
@Composable
fun LockScene(a: SceneAssets, p: GlassParams, sp: GlassParams, hour: Int, minute: Int, dateText: String) {
    val backdrop = rememberLayerBackdrop()
    val sw = Design.SCREEN_W
    val sh = Design.SCREEN_H
    val pd = Design.PAD
    Box(Modifier.requiredSize(sw.dp, sh.dp)) {
        Image(a.bg, null, Modifier.requiredSize(sw.dp, sh.dp).layerBackdrop(backdrop))

        // clock
        val pos = clockLayout(a.widths, a.dot.w, hour, minute)
        val y = Design.CLOCK_Y - pd
        GlassDigit(a.digits[hour / 10], backdrop, p, a.refDim, Modifier.offset { IntOffset(pos.x1.roundToInt() - pd, y) })
        GlassDigit(a.digits[hour % 10], backdrop, p, a.refDim, Modifier.offset { IntOffset(pos.x2.roundToInt() - pd, y) })
        GlassDigit(a.dot, backdrop, p, a.refDim, Modifier.offset { IntOffset(pos.xd.roundToInt() - pd, y) })
        GlassDigit(a.digits[minute / 10], backdrop, p, a.refDim, Modifier.offset { IntOffset(pos.x3.roundToInt() - pd, y) })
        GlassDigit(a.digits[minute % 10], backdrop, p, a.refDim, Modifier.offset { IntOffset(pos.x4.roundToInt() - pd, y) })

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
                color = toneColor(p.dateHue, p.dateTone, p.dateSat),
                fontSize = 63.sp,
                fontFamily = a.fontFamily,
                textAlign = TextAlign.Center
            )
        )

        // shortcuts
        val d = Design.ICON_SIZE
        val iy = Design.ICON_Y - d / 2
        CircleItem(1, backdrop, sp, p, Modifier.offset { IntOffset(Design.CAMERA_X - d / 2 - pd, iy - pd) })
        Image(a.symCamera, null, Modifier.offset { IntOffset(Design.CAMERA_X - d / 2, iy) }.requiredSize(d.dp, d.dp))
        CircleItem(1, backdrop, sp, p, Modifier.offset { IntOffset(Design.FLASH_X - d / 2 - pd, iy - pd) })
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

/** What a baked image contains. [index] 0..9 = digit, 10 = dot. */
sealed class BakeKind {
    class Digit(val index: Int) : BakeKind()
    object Circle : BakeKind()
}

/** One PNG to produce: (x, y, w, h) is its rectangle on the real lock screen (1x pixels, margin included). */
class BakeItem(val kind: BakeKind, val name: String, val x: Int, val y: Int, val w: Int, val h: Int)

/** Items that do not overlap: they are rendered and captured together. (rx, ry, rw, rh) = their bounding box. */
class BakeGroup(val items: List<BakeItem>) {
    val rx: Int = items.minOf { it.x }
    val ry: Int = items.minOf { it.y }
    val rw: Int = items.maxOf { it.x + it.w } - rx
    val rh: Int = items.maxOf { it.y + it.h } - ry
}

/**
 * The part of the real lock screen that holds [g], rendered [s] times bigger (super-sampling).
 * The wallpaper is only used as the backdrop of the glass: after it is recorded it is erased, so that the
 * capture only contains the glass (+ shadow) with real transparency around the digit template.
 */
@Composable
fun BakeScene(a: SceneAssets, p: GlassParams, sp: GlassParams, sdfs: Map<Int, DigitSdf>, g: BakeGroup, s: Int) {
    val backdrop = rememberLayerBackdrop()
    val w = g.rw * s
    val h = g.rh * s
    Box(Modifier.requiredSize(w.dp, h.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        Box(
            Modifier
                .requiredSize(w.dp, h.dp)
                .layerBackdrop(backdrop)
                .drawBehind {
                    val sx = max(g.rx, 0)
                    val sy = max(g.ry, 0)
                    val ex = min(g.rx + g.rw, Design.SCREEN_W)
                    val ey = min(g.ry + g.rh, Design.SCREEN_H)
                    if (ex > sx && ey > sy) {
                        drawImage(
                            a.bg,
                            srcOffset = IntOffset(sx, sy),
                            srcSize = IntSize(ex - sx, ey - sy),
                            dstOffset = IntOffset((sx - g.rx) * s, (sy - g.ry) * s),
                            dstSize = IntSize((ex - sx) * s, (ey - sy) * s),
                            filterQuality = FilterQuality.High
                        )
                    }
                }
        )
        // erase the visible wallpaper (the backdrop layer above keeps its own copy)
        Box(
            Modifier
                .requiredSize(w.dp, h.dp)
                .drawBehind { drawRect(Color.Black, blendMode = BlendMode.Clear) }
        )
        for (item in g.items) {
            val m = Modifier.offset { IntOffset((item.x - g.rx) * s, (item.y - g.ry) * s) }
            when (val k = item.kind) {
                is BakeKind.Digit -> {
                    val sdf = sdfs[k.index]
                    if (sdf != null) GlassDigit(sdf, backdrop, p, a.refDim, m)
                }
                is BakeKind.Circle -> CircleItem(s, backdrop, sp, p, m)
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


// ---------------------------------------------------------------------------------------------
// Dock (glass shelf for the home screen wallpaper)
// ---------------------------------------------------------------------------------------------

private const val DockShadowShader = """
uniform float2 size;
uniform float2 halfBox;
uniform float radius;
uniform float reach;
uniform float alpha;
uniform float angle;

half4 main(float2 coord) {
    float2 c = coord - size * 0.5;
    float2 q = abs(c) - (halfBox - float2(radius, radius));
    float2 qm = max(q, float2(0.0, 0.0));
    float sd = length(qm) + min(max(q.x, q.y), 0.0) - radius;
    if (sd <= -0.75) {
        return half4(0.0);
    }
    float2 sg = float2(c.x < 0.0 ? -1.0 : 1.0, c.y < 0.0 ? -1.0 : 1.0);
    float2 n;
    if (q.x > 0.0 && q.y > 0.0) {
        n = normalize(qm) * sg;
    } else if (q.x > q.y) {
        n = float2(sg.x, 0.0);
    } else {
        n = float2(0.0, sg.y);
    }
    float cov = clamp(0.5 - sd, 0.0, 1.0);
    float prof = 1.0 - smoothstep(0.0, reach, max(sd, 0.0));
    float2 L = float2(cos(angle), sin(angle));
    float k = clamp(alpha * abs(dot(n, L)) * prof, 0.0, 1.0) * (1.0 - cov);
    return half4(0.0, 0.0, 0.0, half(k));
}
"""

/** The glass shelf (library lens on a continuous rounded rectangle + angular highlight). */
@Composable
private fun GlassDock(w: Int, h: Int, r: Float, ui: Float, backdrop: Backdrop, p: GlassParams, modifier: Modifier = Modifier) {
    Box(
        modifier
            .requiredSize(w.dp, h.dp)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedRectangle(r.dp) },
                effects = {
                    commonGlassEffects(p, ui)
                    val minDim = size.minDimension
                    lens(
                        refractionHeight = (p.refractionHeight * minDim * 0.5f).coerceAtLeast(0.01f),
                        refractionAmount = (p.refractionAmount * minDim).coerceAtLeast(0.01f),
                        depthEffect = true,
                        chromaticAberration = p.chromatic > 0f
                    )
                },
                highlight = {
                    Highlight(
                        width = (0.5f * ui * p.highlightWidth.coerceAtLeast(0.1f)).dp,
                        style = HighlightStyle.Default(
                            color = Color.White.copy(alpha = (0.5f * p.highlightStrength).coerceIn(0f, 1f)),
                            angle = p.highlightAngle
                        )
                    )
                },
                shadow = null
            )
    )
}

/** The dock with its shadow behind it (outside only). Size = (BW + 2 PAD) x (BH + 2 PAD), times [s]. */
@Composable
fun DockItem(s: Int, backdrop: Backdrop, p: GlassParams, modifier: Modifier = Modifier) {
    val pad = Design.PAD * s
    val gw = DockDesign.BW * s
    val gh = DockDesign.BH * s
    val shader = remember { RuntimeShader(DockShadowShader) }
    Box(
        modifier
            .requiredSize((gw + 2 * pad).dp, (gh + 2 * pad).dp)
            .drawBehind {
                val a = (0.5f * p.shadowStrength).coerceIn(0f, 1f) * p.shadowOpacity.coerceIn(0f, 1f)
                if (a > 0.001f) {
                    shader.setFloatUniform("size", size.width, size.height)
                    shader.setFloatUniform("halfBox", gw / 2f, gh / 2f)
                    shader.setFloatUniform("radius", (DockDesign.R * s).toFloat())
                    shader.setFloatUniform("reach", (2f + p.shadowBlur.coerceIn(0f, 1f) * 14f) * s)
                    shader.setFloatUniform("alpha", a)
                    shader.setFloatUniform("angle", ((p.highlightAngle - 90f) * PI / 180.0).toFloat())
                    drawRect(ShaderBrush(shader))
                }
            }
    ) {
        GlassDock(gw, gh, (DockDesign.R * s).toFloat(), Design.UI_SCALE * s, backdrop, p, Modifier.offset(pad.dp, pad.dp))
    }
}

/** Editor scene: the wallpaper (1080x2412) with the dock lifted by [dy] px so that the sliders do not cover it. */
@Composable
fun DockPreviewScene(bg: ImageBitmap, p: GlassParams, dy: Int) {
    val backdrop = rememberLayerBackdrop()
    Box(Modifier.requiredSize(DockDesign.W.dp, DockDesign.H.dp)) {
        Image(bg, null, Modifier.requiredSize(DockDesign.W.dp, DockDesign.H.dp).layerBackdrop(backdrop))
        DockItem(
            1, backdrop, p,
            Modifier.offset { IntOffset(DockDesign.X - Design.PAD, DockDesign.Y + dy - Design.PAD) }
        )
    }
}

/** Where (in wallpaper px) the captured part of the dock bake starts, and its size at scale 1. */
class DockRegion(val rx: Int, val ry: Int, val rw: Int, val rh: Int)

fun dockRegion(): DockRegion = DockRegion(
    DockDesign.X - Design.PAD, DockDesign.Y - Design.PAD,
    DockDesign.BW + 2 * Design.PAD, DockDesign.BH + 2 * Design.PAD
)

/**
 * The dock at its real place, rendered [s] times bigger. The wallpaper around is only the backdrop (it is erased
 * afterwards), so the capture holds just the glass + shadow with transparency around it.
 */
@Composable
fun DockBakeScene(bg: ImageBitmap, p: GlassParams, s: Int) {
    val backdrop = rememberLayerBackdrop()
    val r = dockRegion()
    val ex = DockDesign.EX
    val tw = (r.rw + 2 * ex) * s
    val th = (r.rh + 2 * ex) * s
    val ox = r.rx - ex
    val oy = r.ry - ex
    Box(Modifier.requiredSize(tw.dp, th.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        Box(
            Modifier
                .requiredSize(tw.dp, th.dp)
                .layerBackdrop(backdrop)
                .drawBehind {
                    val sx = max(ox, 0)
                    val sy = max(oy, 0)
                    val ex2 = min(ox + r.rw + 2 * ex, DockDesign.W)
                    val ey2 = min(oy + r.rh + 2 * ex, DockDesign.H)
                    if (ex2 > sx && ey2 > sy) {
                        drawImage(
                            bg,
                            srcOffset = IntOffset(sx, sy),
                            srcSize = IntSize(ex2 - sx, ey2 - sy),
                            dstOffset = IntOffset((sx - ox) * s, (sy - oy) * s),
                            dstSize = IntSize((ex2 - sx) * s, (ey2 - sy) * s),
                            filterQuality = FilterQuality.High
                        )
                    }
                }
        )
        Box(Modifier.requiredSize(tw.dp, th.dp).drawBehind { drawRect(Color.Black, blendMode = BlendMode.Clear) })
        DockItem(s, backdrop, p, Modifier.offset { IntOffset(ex * s, ex * s) })
    }
}
