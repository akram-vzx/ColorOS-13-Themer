package com.akram.coloros13themer

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** Design constants of the lock screen (pixels). */
object Design {
    const val SCREEN_W = 1080
    const val SCREEN_H = 2400

    /** The scene is rendered at Density(1f); 1 "dp" of the library demos == UI_SCALE px here. */
    const val UI_SCALE = 3f

    const val CLOCK_Y = 340
    const val DIGIT_H = 720
    const val CLOCK_SPACE = 35

    const val ICON_SIZE = 140          // size shown on the lock screen
    const val ICON_FILE = 160          // size of the symbol PNG files (camera_t / flash_t)

    /** Transparent margin around every baked glass PNG (room for the shadow). */
    const val PAD = 32

    /** Bake super-sampling per axis: 2 -> 4 samples per pixel (SSAA 4x). */
    const val BAKE_SS = 2
    const val ICON_Y = SCREEN_H - 217  // #sh-217
    const val CAMERA_X = SCREEN_W - 207
    const val FLASH_X = 207
}

/** Every value that is shown in the edit list. All of them are Compose states. */
class GlassParams {
    /** Blur radius in "dp" (UI_SCALE px). */
    var blur by mutableFloatStateOf(8f)
    var refractionHeight by mutableFloatStateOf(0.2f)
    var refractionAmount by mutableFloatStateOf(0.2f)
    /** > 0 turns chromatic aberration on (same behaviour as the glass playground). */
    var chromatic by mutableFloatStateOf(0f)
    /** 0..1, 0.5 (middle) is the default of the adaptive luminance glass. */
    var luminance by mutableFloatStateOf(0.5f)
    /** Degrees. */
    var highlightAngle by mutableFloatStateOf(90f)
    /** 0..2 */
    var highlightStrength by mutableFloatStateOf(1f)
    /** 0..2 multiplier of the highlight line width, 1 = default */
    var highlightWidth by mutableFloatStateOf(1f)
    /** 0..2 shadow strength (outside the glass), its angle is always highlightAngle - 90 */
    var shadowStrength by mutableFloatStateOf(0f)
    /** 0..1 -> shadow reach 2..16 px */
    var shadowBlur by mutableFloatStateOf(0.3f)
    var shadowOpacity by mutableFloatStateOf(1f)
    /** 0..2 */
    var tintBlend by mutableFloatStateOf(0f)
    /** 0..1 hue. */
    var tintHue by mutableFloatStateOf(0.58f)
    /** -1 (black) .. 0 (pure colour) .. 1 (white) */
    var tintTone by mutableFloatStateOf(0f)
    /** 0 = Hue blend, 1 = Hue blend + color layer, 2 = color layer. */
    var tintMode by mutableIntStateOf(0)
    /** 0..1, 0.5 == the default vibrancy of the library (saturation 1.5); saturation = 3 * value. */
    var vibrance by mutableFloatStateOf(0.5f)

    // ---- other ----
    /** smoothing of the curves used by the refraction (removes small artefacts), 0..1 -> 0..12 px */
    var curveSmooth by mutableFloatStateOf(0.15f)
    /** smoothing of the outer (jagged) corners of the glass outline, 0..1 -> 0..6 px */
    var cornerSmooth by mutableFloatStateOf(0f)
    /** which corners are smoothed: only those whose jaggedness is above this, 0..1 */
    var cornerThreshold by mutableFloatStateOf(0.5f)
    var dateHue by mutableFloatStateOf(0.58f)
    var dateSat by mutableFloatStateOf(1f)
    /** -1 black .. 0 pure colour .. 1 white (default white) */
    var dateTone by mutableFloatStateOf(1f)
    var dateAlpha by mutableFloatStateOf(0.95f)

    fun reset() {
        val d = GlassParams()
        blur = d.blur; refractionHeight = d.refractionHeight; refractionAmount = d.refractionAmount
        chromatic = d.chromatic; luminance = d.luminance
        highlightAngle = d.highlightAngle; highlightStrength = d.highlightStrength; highlightWidth = d.highlightWidth
        shadowStrength = d.shadowStrength; shadowBlur = d.shadowBlur; shadowOpacity = d.shadowOpacity
        curveSmooth = d.curveSmooth; cornerSmooth = d.cornerSmooth; cornerThreshold = d.cornerThreshold
        tintBlend = d.tintBlend; tintHue = d.tintHue; tintTone = d.tintTone; tintMode = d.tintMode
        vibrance = d.vibrance
        dateHue = d.dateHue; dateSat = d.dateSat; dateTone = d.dateTone; dateAlpha = d.dateAlpha
    }

    fun load(p: SharedPreferences) {
        blur = p.getFloat("blur", blur)
        refractionHeight = p.getFloat("rh", refractionHeight)
        refractionAmount = p.getFloat("ra", refractionAmount)
        chromatic = p.getFloat("ca", chromatic)
        luminance = p.getFloat("lum", luminance)
        highlightAngle = p.getFloat("hla2", highlightAngle)
        highlightStrength = p.getFloat("hls", highlightStrength)
        highlightWidth = p.getFloat("hw", highlightWidth)
        shadowStrength = p.getFloat("nhl", shadowStrength)
        shadowBlur = p.getFloat("sb", shadowBlur)
        shadowOpacity = p.getFloat("so", shadowOpacity)
        curveSmooth = p.getFloat("cs2", curveSmooth)
        cornerSmooth = p.getFloat("cos", cornerSmooth)
        cornerThreshold = p.getFloat("cth", cornerThreshold)
        tintBlend = p.getFloat("tb", tintBlend)
        tintHue = p.getFloat("th", tintHue)
        tintTone = p.getFloat("tt", tintTone)
        tintMode = p.getInt("tm", tintMode)
        vibrance = p.getFloat("vib", vibrance)
        dateHue = p.getFloat("dh", dateHue)
        dateSat = p.getFloat("dsat", dateSat)
        dateTone = p.getFloat("dt", dateTone)
        dateAlpha = p.getFloat("da", dateAlpha)
    }

    fun save(p: SharedPreferences) {
        p.edit()
            .putFloat("blur", blur)
            .putFloat("rh", refractionHeight)
            .putFloat("ra", refractionAmount)
            .putFloat("ca", chromatic)
            .putFloat("lum", luminance)
            .putFloat("hla2", highlightAngle)
            .putFloat("hls", highlightStrength)
            .putFloat("hw", highlightWidth)
            .putFloat("nhl", shadowStrength)
            .putFloat("sb", shadowBlur)
            .putFloat("so", shadowOpacity)
            .putFloat("cs2", curveSmooth)
            .putFloat("cos", cornerSmooth)
            .putFloat("cth", cornerThreshold)
            .putFloat("tb", tintBlend)
            .putFloat("th", tintHue)
            .putFloat("tt", tintTone)
            .putInt("tm", tintMode)
            .putFloat("vib", vibrance)
            .putFloat("dh", dateHue)
            .putFloat("dsat", dateSat)
            .putFloat("dt", dateTone)
            .putFloat("da", dateAlpha)
            .apply()
    }
}

/** Factory defaults (used by the double-tap reset of every slider). */
val GlassDefaults = GlassParams()

/** Highlight strength of the shortcuts: 0.75 when the clock is at 1.0, 1.2 when the clock is at 2.0. */
fun shortcutHighlight(s: Float): Float = if (s <= 1f) 0.75f * s else 0.75f + 0.45f * (s - 1f)
