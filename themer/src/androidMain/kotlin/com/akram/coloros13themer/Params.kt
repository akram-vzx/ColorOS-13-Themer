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

/** The glass dock (shelf) of the home screen wallpaper: size / position measured from the reference image (1080x2412). */
object DockDesign {
    const val W = 1080
    const val H = 2412
    const val X = 86
    const val Y = 2038
    const val BW = 908
    const val BH = 214
    /** corner radius of the continuous (Apple-like) rounded rectangle */
    const val R = 64

    /** In the editor the dock is lifted to this y so that the sliders do not cover it (the bake uses Y). */
    const val PREVIEW_Y = 520

    /** extra wallpaper around the dock that the glass can see (blur / refraction) */
    const val EX = 200
}

/** Every value that is shown in the edit list. All of them are Compose states. */
class GlassParams {
    /** Blur radius in "dp" (UI_SCALE px). */
    var blur by mutableFloatStateOf(2.5f)
    var refractionHeight by mutableFloatStateOf(0.32f)
    var refractionAmount by mutableFloatStateOf(0.51f)
    /** > 0 turns chromatic aberration on (same behaviour as the glass playground). */
    var chromatic by mutableFloatStateOf(1f)
    /** 0..1, 0.5 (middle) is the default of the adaptive luminance glass. */
    var luminance by mutableFloatStateOf(0.5f)
    /** Degrees. */
    var highlightAngle by mutableFloatStateOf(90f)
    /** 0..2 */
    var highlightStrength by mutableFloatStateOf(1f)
    /** 0..2 multiplier of the highlight line width, 1 = default */
    var highlightWidth by mutableFloatStateOf(1f)
    /** 0..2 shadow strength (outside the glass), its angle is always highlightAngle - 90 */
    var shadowStrength by mutableFloatStateOf(0.45f)
    /** 0..1 -> shadow reach 2..16 px */
    var shadowBlur by mutableFloatStateOf(0.09f)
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

    fun copyFrom(d: GlassParams) {
        blur = d.blur; refractionHeight = d.refractionHeight; refractionAmount = d.refractionAmount
        chromatic = d.chromatic; luminance = d.luminance
        highlightAngle = d.highlightAngle; highlightStrength = d.highlightStrength; highlightWidth = d.highlightWidth
        shadowStrength = d.shadowStrength; shadowBlur = d.shadowBlur; shadowOpacity = d.shadowOpacity
        curveSmooth = d.curveSmooth; cornerSmooth = d.cornerSmooth; cornerThreshold = d.cornerThreshold
        tintBlend = d.tintBlend; tintHue = d.tintHue; tintTone = d.tintTone; tintMode = d.tintMode
        vibrance = d.vibrance
        dateHue = d.dateHue; dateSat = d.dateSat; dateTone = d.dateTone; dateAlpha = d.dateAlpha
    }

    /** Shortcuts: take the look of the clock (blur / refraction / chromatic are always the clock's anyway). */
    fun matchClock(c: GlassParams) {
        luminance = c.luminance
        highlightAngle = c.highlightAngle; highlightStrength = c.highlightStrength; highlightWidth = c.highlightWidth
        shadowStrength = c.shadowStrength; shadowBlur = c.shadowBlur; shadowOpacity = c.shadowOpacity
        tintBlend = c.tintBlend; tintHue = c.tintHue; tintTone = c.tintTone; tintMode = c.tintMode
        vibrance = c.vibrance
    }

    fun load(p: SharedPreferences, pre: String = "") {
        blur = p.getFloat(pre + "blur", blur)
        refractionHeight = p.getFloat(pre + "rh", refractionHeight)
        refractionAmount = p.getFloat(pre + "ra", refractionAmount)
        chromatic = p.getFloat(pre + "ca", chromatic)
        luminance = p.getFloat(pre + "lum", luminance)
        highlightAngle = p.getFloat(pre + "hla2", highlightAngle)
        highlightStrength = p.getFloat(pre + "hls", highlightStrength)
        highlightWidth = p.getFloat(pre + "hw", highlightWidth)
        shadowStrength = p.getFloat(pre + "nhl", shadowStrength)
        shadowBlur = p.getFloat(pre + "sb", shadowBlur)
        shadowOpacity = p.getFloat(pre + "so", shadowOpacity)
        curveSmooth = p.getFloat(pre + "cs2", curveSmooth)
        cornerSmooth = p.getFloat(pre + "cos", cornerSmooth)
        cornerThreshold = p.getFloat(pre + "cth", cornerThreshold)
        tintBlend = p.getFloat(pre + "tb", tintBlend)
        tintHue = p.getFloat(pre + "th", tintHue)
        tintTone = p.getFloat(pre + "tt", tintTone)
        tintMode = p.getInt(pre + "tm", tintMode)
        vibrance = p.getFloat(pre + "vib", vibrance)
        dateHue = p.getFloat(pre + "dh", dateHue)
        dateSat = p.getFloat(pre + "dsat", dateSat)
        dateTone = p.getFloat(pre + "dt", dateTone)
        dateAlpha = p.getFloat(pre + "da", dateAlpha)
    }

    fun save(p: SharedPreferences, pre: String = "") {
        p.edit()
            .putFloat(pre + "blur", blur)
            .putFloat(pre + "rh", refractionHeight)
            .putFloat(pre + "ra", refractionAmount)
            .putFloat(pre + "ca", chromatic)
            .putFloat(pre + "lum", luminance)
            .putFloat(pre + "hla2", highlightAngle)
            .putFloat(pre + "hls", highlightStrength)
            .putFloat(pre + "hw", highlightWidth)
            .putFloat(pre + "nhl", shadowStrength)
            .putFloat(pre + "sb", shadowBlur)
            .putFloat(pre + "so", shadowOpacity)
            .putFloat(pre + "cs2", curveSmooth)
            .putFloat(pre + "cos", cornerSmooth)
            .putFloat(pre + "cth", cornerThreshold)
            .putFloat(pre + "tb", tintBlend)
            .putFloat(pre + "th", tintHue)
            .putFloat(pre + "tt", tintTone)
            .putInt(pre + "tm", tintMode)
            .putFloat(pre + "vib", vibrance)
            .putFloat(pre + "dh", dateHue)
            .putFloat(pre + "dsat", dateSat)
            .putFloat(pre + "dt", dateTone)
            .putFloat(pre + "da", dateAlpha)
            .apply()
    }
}

/** Factory defaults of the clock (used by the double-tap reset of every slider). */
val GlassDefaults = GlassParams()

/** Factory defaults of the shortcuts (same glass, highlight at 75%). */
val ShortcutDefaults = GlassParams().also { it.highlightStrength = 0.75f }
