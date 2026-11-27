# ColorOS Themer

Liquid-glass lock-screen generator for ColorOS 13 (lockstyle zip).
Uses the Kyant AndroidLiquidGlass `backdrop` library (module `:backdrop`) for the glass:
blur, lens refraction, chromatic aberration, adaptive luminance, angular highlight.

Flow: choose lockstyle zip (+ optional bg / bg1) -> Start -> edit the live preview -> Save
(the glass is baked into the PNGs) -> `Download/liquid glass/<name>.zip`.

Build: push to GitHub, the workflow builds the APK (Actions artifact + Releases "latest").
