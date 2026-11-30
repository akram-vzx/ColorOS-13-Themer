package com.akram.coloros13themer

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.asAndroidRuntimeShader
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.colorFilter
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sign

private fun BackdropEffectScope.safeTint(color: Color, alpha: Float, mode: BlendMode) {
    val a = alpha.coerceIn(0f, 1f)
    if (a < 0.01f) return
    try {
        colorFilter(ColorFilter.tint(color.copy(alpha = a), mode))
    } catch (_: Throwable) {
        // a filter the system turns into "nothing" is simply skipped
    }
}

private fun BackdropEffectScope.safeColorControls(brightness: Float, saturation: Float) {
    try {
        colorControls(brightness = brightness, contrast = 1f, saturation = saturation)
    } catch (_: Throwable) {
    }
}

/** Pure hue colour, pulled towards white (tone > 0) or black (tone < 0). */
fun toneColor(hue: Float, tone: Float, sat: Float = 1f): Color {
    val c = Color.hsv(hue.coerceIn(0f, 1f) * 360f, sat.coerceIn(0f, 1f), 1f)
    return when {
        tone > 0f -> lerpColor(c, Color.White, tone.coerceAtMost(1f))
        tone < 0f -> lerpColor(c, Color.Black, (-tone).coerceAtMost(1f))
        else -> c
    }
}

/**
 * Effects shared by the digits and the circles, applied in the same order as the library demos:
 * colour controls (luminance, vibrance) -> tint -> blur.
 * [ui] = how many pixels one "dp" of the library demos is worth. [base] = where the blur radius comes from
 * (the shortcuts use the clock's blur).
 */
fun BackdropEffectScope.commonGlassEffects(p: GlassParams, ui: Float, base: GlassParams = p) {
    // luminance: manual value, middle = default. Both directions keep the contrast (up = lit glass, down = dark glass)
    val raw = p.luminance * 2f - 1f
    val l = sign(raw) * raw * raw
    safeColorControls(
        brightness = (if (l > 0f) lerp(0.1f, 0.55f, l) else lerp(0.1f, -0.55f, -l)) + 0.0001f,
        saturation = 1f
    )
    // vibrance: 0.5 == the library's vibrancy() (saturation 1.5)
    safeColorControls(brightness = 0f, saturation = p.vibrance * 3f + 0.0001f)
    // tint: tints the glass itself (Hue blend), optionally plus the LiquidButton colour layer.
    // IMPORTANT: Skia turns a colour filter that does nothing (alpha rounds to 0 in 8 bit, e.g. SrcOver with a
    // transparent colour) into a null filter and RenderEffect.createColorFilterEffect then throws
    // "nativePtr is null". So a step is only added when it really changes something (alpha >= 0.01).
    val tb = p.tintBlend.coerceIn(0f, 2f)
    if (tb >= 0.01f) {
        val hue = Color.hsv(p.tintHue.coerceIn(0f, 1f) * 360f, 1f, 1f)
        val toned = toneColor(p.tintHue, p.tintTone)
        val mode = p.tintMode
        val t = p.tintTone.coerceIn(-1f, 1f)
        if (mode != 2) {
            safeTint(hue, tb.coerceAtMost(1f), BlendMode.Hue)
            if (tb > 1f) safeTint(hue, tb - 1f, BlendMode.Color)   // above 1 the tint also takes the saturation
        }
        if (mode != 0) {
            safeTint(toned, 0.75f * tb, BlendMode.SrcOver)
        } else if (abs(t) > 0f) {
            safeTint(if (t > 0f) Color.White else Color.Black, abs(t) * 0.8f * tb.coerceAtMost(1f), BlendMode.SrcOver)
        }
    }
    // ---- blur (scaled by luminance like the adaptive glass demo: 8dp -> 16dp / 2dp) ----
    val blurFactor = if (l > 0f) lerp(1f, 2f, l) else lerp(1f, 0.25f, -l)
    blur((base.blur * ui * blurFactor).coerceAtLeast(0.01f))
}

/**
 * Lens refraction shaped like a digit. Same maths as the library's rounded-rect lens
 * (circleMap falloff, depth effect, dispersion) but the signed distance comes from the glyph.
 * The shader masks the result with the glyph (the white part of the PNG = the template),
 * draws the angular highlight rim inside and the shadow outside (never under the glass).
 * [ui] = px per "dp", [scale] = super-sampling factor (1 preview, 2 bake).
 */
fun BackdropEffectScope.digitLens(sdf: DigitSdf, p: GlassParams, ui: Float, refDim: Float, scale: Float) {
    if (!isRuntimeShaderSupported()) return
    val ref = refDim * scale
    val height = (p.refractionHeight * ref * 0.5f).coerceAtLeast(0.001f)
    val amount = p.refractionAmount * ref
    if (padding > 0f) {
        padding = (padding - height).coerceAtLeast(0f)
    }
    val pad = padding
    val hlAlpha = (0.5f * p.highlightStrength).coerceIn(0f, 1f)
    val shAlpha = (0.5f * p.shadowStrength).coerceIn(0f, 1f) * p.shadowOpacity.coerceIn(0f, 1f)
    val angle = (p.highlightAngle * PI / 180.0).toFloat()
    val hlWidth = 0.5f * ui * p.highlightWidth.coerceAtLeast(0.1f)
    val shReach = (2f + p.shadowBlur.coerceIn(0f, 1f) * 14f) * scale
    val curveR = p.curveSmooth.coerceIn(0f, 1f) * 12f * scale
    val outlineR = p.cornerSmooth.coerceIn(0f, 1f) * 6f * scale
    val outlineThr = p.cornerThreshold.coerceIn(0f, 1f) * 1.5f * scale
    runtimeShaderEffect("DigitLens", DigitLensShader, "content") {
        asAndroidRuntimeShader().setInputBuffer("sdfTex", sdf.shader)
        setFloatUniform("texSize", sdf.texW.toFloat(), sdf.texH.toFloat())
        setFloatUniform("glyphSize", sdf.w.toFloat(), sdf.h.toFloat())
        setFloatUniform("offset", -pad, -pad)
        setFloatUniform("refractionHeight", height)
        setFloatUniform("refractionAmount", -amount)
        setFloatUniform("depthEffect", 1f)
        setFloatUniform("chromatic", if (p.chromatic > 0f) 1f else 0f)
        setFloatUniform("hlWidth", hlWidth)
        setFloatUniform("hlAlpha", hlAlpha)
        setFloatUniform("hlAngle", angle)
        setFloatUniform("shAlpha", shAlpha)
        setFloatUniform("shReach", shReach)
        setFloatUniform("curveR", curveR)
        setFloatUniform("outlineR", outlineR)
        setFloatUniform("outlineThr", outlineThr)
    }
}

private const val DigitLensShader = """
uniform shader content;
uniform shader sdfTex;
uniform float2 texSize;
uniform float2 glyphSize;
uniform float2 offset;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromatic;
uniform float hlWidth;
uniform float hlAlpha;
uniform float hlAngle;
uniform float shAlpha;
uniform float shReach;
uniform float curveR;
uniform float outlineR;
uniform float outlineThr;

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

float2 safeNorm(float2 v) {
    float l = length(v);
    return l > 0.00001 ? v / l : float2(0.0, 0.0);
}

float sdAt(float2 q) {
    return sdfTex.eval(q).r;
}

// 3x3 gaussian-like average of the distance field with radius r (r = 0 -> plain sample)
float sdSm(float2 q, float r) {
    float s = sdAt(q);
    if (r < 0.01) {
        return s;
    }
    float d = r * 0.7071;
    s += sdAt(q + float2(r, 0.0)) + sdAt(q + float2(-r, 0.0));
    s += sdAt(q + float2(0.0, r)) + sdAt(q + float2(0.0, -r));
    s += sdAt(q + float2(d, d)) + sdAt(q + float2(-d, d));
    s += sdAt(q + float2(d, -d)) + sdAt(q + float2(-d, -d));
    return s / 9.0;
}

half4 main(float2 coord) {
    float2 p = coord + offset;
    if (p.x < 0.0 || p.y < 0.0 || p.x >= texSize.x || p.y >= texSize.y) {
        return half4(0.0);
    }

    // ---- outline (what is glass and what is not) ----
    float sdRaw = sdAt(p);
    float sdO = sdRaw;
    if (outlineR > 0.01) {
        float sm = sdSm(p, outlineR);
        float dev = abs(sm - sdRaw);
        float m = smoothstep(outlineThr, outlineThr + 0.75, dev);
        sdO = mix(sdRaw, sm, m);
    }
    float cov = clamp(0.5 - sdO, 0.0, 1.0);

    // ---- smoothed distance + normal (for the lens, highlight and shadow) ----
    float sdL = sdSm(p, curveR);
    float e = max(curveR, 1.0);
    float2 gr = float2(
        sdSm(p + float2(e, 0.0), curveR) - sdSm(p - float2(e, 0.0), curveR),
        sdSm(p + float2(0.0, e), curveR) - sdSm(p - float2(0.0, e), curveR)
    );
    float2 n = safeNorm(gr);

    // ---- shadow: outside the glass only, attached to the edge ----
    float shadowA = 0.0;
    if (shAlpha > 0.0 && sdO > -0.75) {
        float prof = 1.0 - smoothstep(0.0, shReach, max(sdO, 0.0));
        float2 L2 = float2(cos(hlAngle - 1.5707963), sin(hlAngle - 1.5707963));
        shadowA = clamp(shAlpha * abs(dot(n, L2)) * prof, 0.0, 1.0) * (1.0 - cov);
    }
    if (cov <= 0.0) {
        return half4(0.0, 0.0, 0.0, half(shadowA));
    }

    // ---- glass ----
    float2 centered = p - texSize * 0.5;
    float2 halfG = glyphSize * 0.5;
    float insideDist = max(-sdL, 0.0);
    float2 refrCoord = coord;
    float2 disp = float2(0.0, 0.0);
    if (insideDist < refractionHeight) {
        float d = circleMap(1.0 - insideDist / refractionHeight) * refractionAmount;
        float2 depthDir = safeNorm(centered / halfG);
        float2 grad = safeNorm(n + depthEffect * depthDir);
        refrCoord = coord + d * grad;
        float dispersionIntensity = (centered.x * centered.y) / (halfG.x * halfG.y);
        disp = d * grad * dispersionIntensity;
    }

    half4 color;
    if (chromatic > 0.5) {
        half4 red = content.eval(refrCoord + disp);
        half4 green = content.eval(refrCoord);
        half4 blue = content.eval(refrCoord - disp);
        half4 red2 = content.eval(refrCoord + disp * 0.5);
        half4 blue2 = content.eval(refrCoord - disp * 0.5);
        color = half4(
            (red.r + red2.r + green.r * 0.5) / 2.5,
            (green.g + red2.g * 0.5 + blue2.g * 0.5) / 2.0,
            (blue.b + blue2.b + green.b * 0.5) / 2.5,
            1.0
        );
    } else {
        color = content.eval(refrCoord);
    }

    // angular highlight rim inside the glass (Plus blend)
    float hw = max(hlWidth, 0.5);
    float band = clamp(1.0 - abs(sdO + hw * 0.5) / (hw * 0.5 + 0.75), 0.0, 1.0);
    float2 L = float2(cos(hlAngle), sin(hlAngle));
    float hi = hlAlpha * abs(dot(n, L)) * band;
    color.rgb = min(color.rgb + half3(hi), half3(1.0));

    // glass over its own shadow (the shadow is only outside, so they never overlap)
    return half4(color.rgb * half(cov), half(cov + shadowA));
}
"""
