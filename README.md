# ColorOS Themer

Liquid-glass lock-screen generator for ColorOS 13 (lockstyle zip).
Uses the Kyant AndroidLiquidGlass `backdrop` library (module `:backdrop`) for the glass:
blur, lens refraction, chromatic aberration, adaptive luminance, angular highlight.

Flow: choose lockstyle zip (+ optional bg / bg1) -> Start -> edit the live preview -> Save
(the glass is baked into the PNGs) -> `Download/liquid glass/<name>.zip`.

Build: push to GitHub, the workflow builds the APK (Actions artifact + Releases "latest").

## Bake algorithm (v2)
Each digit (slot 1..4, value d) is baked 3 times: left / middle (average) / right of the x range where it can appear
(file `time_{slot}{digit}{copy}.png`, copy 0 left, 1 middle, 2 right; the dot is `time_dot_{copy}.png`).
The manifest picks the copy from the real x of the slot. The glass is rendered over the normal wallpaper at the real
position (full 1080x2400 resolution) and the rectangle is cropped. `t*.png` highlight images are not used any more.

## v3
- The glass only exists where the PNG mask is white (the digit template); the wallpaper is erased from the capture.
- Shadow is drawn outside the glass (never under it); every baked PNG has a 32px transparent margin for it.
- Bake renders at 2x2 super-sampling (SSAA 4x) and box-filters back down; constant `Design.BAKE_SS`.
- The manifest fade-in replays on screen-on through `ExternalCommands / resume`; the rise animation was removed.

## v4
- Fixed the start crash (`nativePtr is null`): a colour filter that does nothing is a null filter in Skia; such steps are skipped now.
- New tab "Preview": pick a lockstyle zip or a whole `.theme` (lockscreen/lockstyle inside) and preview its lock screen. Nothing is saved.

## v5
- Shortcuts have their own settings (blur / refraction / chromatic come from the clock) + "Match clock settings".
- Output: Download/liquid glass/<name>/lockscreen/lockstyle and .../picture/res/drawable-xxhdpi/preview_0.jpg
- Fixed a variable name collision in the manifest (ckP2) that broke the slot-2 copy selection.
- New "Dock" tool: glass shelf for the home screen wallpaper, saved to Pictures/liquid glass.

## v1.0 (release process)
- `appVersion` in gradle.properties is the version (shown in the app, release tag `v<appVersion>`). Bump it for a new release.
- `versionCode` = GitHub Actions run number, signed with `app/coloros-themer.keystore` -> every build updates the installed app.

## v1.1 work
- Home screen with 4 tools (Edit lockscreen / Dock / Preview lockscreen / Icon maker), no bottom bar.
- Icon maker: allApps.xml + app icons -> 240x240 liquid glass icons in Download/liquid glass/icons + updated allApps.xml.
  The edge lighting is a Kotlin port of the liquid-composer "chiclet" highlights (verified against its own export).
