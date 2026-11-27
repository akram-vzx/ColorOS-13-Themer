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
    const val ICON_FILE = 160          // size of the PNG files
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
    var highlightAngle by mutableFloatStateOf(45f)
    var highlightStrength by mutableFloatStateOf(1f)
    var tintBlend by mutableFloatStateOf(0f)
    /** 0..1 hue. */
    var tintHue by mutableFloatStateOf(0.58f)
    /** 0 = Hue blend, 1 = Hue blend + color layer, 2 = color layer. */
    var tintMode by mutableIntStateOf(0)
    /** 0..1, 0.5 == the default vibrancy of the library (saturation 1.5). */
    var vibrance by mutableFloatStateOf(0.5f)
    /** 0..1, 0.5 == neutral (saturation 1.0). */
    var saturation by mutableFloatStateOf(0.5f)

    fun reset() {
        blur = 8f
        refractionHeight = 0.2f
        refractionAmount = 0.2f
        chromatic = 0f
        luminance = 0.5f
        highlightAngle = 45f
        highlightStrength = 1f
        tintBlend = 0f
        tintHue = 0.58f
        tintMode = 0
        vibrance = 0.5f
        saturation = 0.5f
    }

    fun load(p: SharedPreferences) {
        blur = p.getFloat("blur", blur)
        refractionHeight = p.getFloat("rh", refractionHeight)
        refractionAmount = p.getFloat("ra", refractionAmount)
        chromatic = p.getFloat("ca", chromatic)
        luminance = p.getFloat("lum", luminance)
        highlightAngle = p.getFloat("hla", highlightAngle)
        highlightStrength = p.getFloat("hls", highlightStrength)
        tintBlend = p.getFloat("tb", tintBlend)
        tintHue = p.getFloat("th", tintHue)
        tintMode = p.getInt("tm", tintMode)
        vibrance = p.getFloat("vib", vibrance)
        saturation = p.getFloat("sat", saturation)
    }

    fun save(p: SharedPreferences) {
        p.edit()
            .putFloat("blur", blur)
            .putFloat("rh", refractionHeight)
            .putFloat("ra", refractionAmount)
            .putFloat("ca", chromatic)
            .putFloat("lum", luminance)
            .putFloat("hla", highlightAngle)
            .putFloat("hls", highlightStrength)
            .putFloat("tb", tintBlend)
            .putFloat("th", tintHue)
            .putInt("tm", tintMode)
            .putFloat("vib", vibrance)
            .putFloat("sat", saturation)
            .apply()
    }
}
