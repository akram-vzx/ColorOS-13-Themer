package com.akram.coloros13themer

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class Screen { Setup, Editor, Baking, Done }

enum class Tab { Edit, Preview }

class Loaded(val assets: SceneAssets, val bgBmp: Bitmap, val bg1Bmp: Bitmap?, val ranges: ClockRanges)

class AppModel(val ctx: Context) {
    val prefs = ctx.getSharedPreferences("themer", Context.MODE_PRIVATE)
    val params = GlassParams().also { it.load(prefs) }

    private val dir = File(ctx.filesDir, "project").also { it.mkdirs() }
    private val zipFile = File(dir, "lockstyle.zip")
    private val bgFile = File(dir, "bg.png")
    private val bg1File = File(dir, "bg1.png")

    var screen by mutableStateOf(Screen.Setup)
    var tab by mutableStateOf(Tab.Edit)

    // ---- preview tab (nothing here is saved) ----
    var previewSource: LockStyle? by mutableStateOf(null)
    var previewName by mutableStateOf("")
    var previewRenderer: ManifestRenderer? by mutableStateOf(null)
    var previewError by mutableStateOf("")
    var lockstyle: LockStyle? by mutableStateOf(null)
    var lockName by mutableStateOf("")
    var hasCustomBg by mutableStateOf(false)
    var hasCustomBg1 by mutableStateOf(false)
    var loaded: Loaded? by mutableStateOf(null)
    var busy by mutableStateOf(false)
    var message by mutableStateOf("")
    var groups: List<BakeGroup> = emptyList()
    var savedName = "lockstyle"
    var resultText by mutableStateOf("")

    suspend fun loadPreviewSource(uri: Uri) = withContext(Dispatchers.IO) {
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            previewSource = LockStyle.loadAny(bytes)
            previewName = queryName(uri) ?: "lockstyle"
            previewRenderer = null
            previewError = ""
        } catch (e: Throwable) {
            previewSource = null
            previewRenderer = null
            previewError = "Not a lockstyle / .theme file: $e"
        }
        Unit
    }

    fun buildPreview() {
        val src = previewSource ?: return
        try {
            previewRenderer = ManifestRenderer(src, ctx.cacheDir)
            previewError = ""
        } catch (e: Throwable) {
            previewRenderer = null
            previewError = "Cannot read the manifest: $e"
        }
    }

    /** Restores what was chosen the last time. */
    suspend fun restore() = withContext(Dispatchers.IO) {
        try {
            if (zipFile.exists()) {
                lockstyle = LockStyle.load(zipFile.readBytes())
                lockName = prefs.getString("lockName", "lockstyle.zip") ?: "lockstyle.zip"
            }
            hasCustomBg = bgFile.exists()
            hasCustomBg1 = bg1File.exists()
        } catch (e: Throwable) {
            message = "Failed to restore: $e"
        }
        Unit
    }

    suspend fun importLockstyle(uri: Uri) = withContext(Dispatchers.IO) {
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val ls = LockStyle.load(bytes)
            zipFile.writeBytes(bytes)
            lockstyle = ls
            lockName = queryName(uri) ?: "lockstyle.zip"
            prefs.edit().putString("lockName", lockName).apply()
            loaded = null
            message = ""
        } catch (e: Throwable) {
            message = "Not a valid lockstyle zip: $e"
        }
        Unit
    }

    suspend fun importImage(uri: Uri, bg1: Boolean) = withContext(Dispatchers.IO) {
        try {
            val src = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
                ?: error("cannot decode image")
            val cov = coverToScreen(src)
            (if (bg1) bg1File else bgFile).writeBytes(cov.toPng())
            if (bg1) hasCustomBg1 = true else hasCustomBg = true
            loaded = null
            message = ""
        } catch (e: Throwable) {
            message = "Image error: $e"
        }
        Unit
    }

    fun clearImage(bg1: Boolean) {
        (if (bg1) bg1File else bgFile).delete()
        if (bg1) hasCustomBg1 = false else hasCustomBg = false
        loaded = null
    }

    private fun queryName(uri: Uri): String? = try {
        ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: Throwable) {
        null
    }

    /** Decodes the masks, builds the distance fields, wallpaper, symbols ... */
    suspend fun load(): Loaded = withContext(Dispatchers.Default) {
        val ls = lockstyle ?: error("no lockstyle")
        fun decode(rel: String): Bitmap? =
            ls.bytes(rel)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }

        val masks = (0..9).map { decode("time/time_$it.png") ?: error("time/time_$it.png is missing in the zip") } +
            (decode("time/time_dot.png") ?: error("time/time_dot.png is missing in the zip"))
        val sdfs = masks.map { buildDigitSdf(it, 1) }
        val refDim = 2f * sdfs.maxOf { it.maxInside }

        val bgBmp: Bitmap = if (hasCustomBg && bgFile.exists()) {
            BitmapFactory.decodeFile(bgFile.path)
        } else {
            val src = decode("bg.png") ?: decode("bg.jpg") ?: error("bg.jpg / bg.png is missing in the zip")
            coverToScreen(src)
        }
        val bg1Bmp: Bitmap? = if (hasCustomBg1 && bg1File.exists()) {
            BitmapFactory.decodeFile(bg1File.path)
        } else {
            (decode("bg1.png") ?: decode("bg1.jpg"))?.let { coverToScreen(it) }
        }

        val camIcon = decode("Shortcut/camera_0.png") ?: error("Shortcut/camera_0.png is missing in the zip")
        val flashIcon = decode("Shortcut/flash_0.png") ?: error("Shortcut/flash_0.png is missing in the zip")
        val symCam = extractSymbol(camIcon)
        val symFlash = extractSymbol(flashIcon)
        val navbar = decode("Shortcut/Navbar.png")

        var family: FontFamily? = null
        ls.bytes("4.ttf")?.let { bytes ->
            try {
                val f = File(ctx.cacheDir, "4.ttf")
                f.writeBytes(bytes)
                family = FontFamily(Typeface.createFromFile(f))
            } catch (_: Throwable) {
            }
        }

        val assets = SceneAssets(
            bg = bgBmp.asImageBitmap(),
            bg1 = bg1Bmp?.asImageBitmap(),
            navbar = navbar?.asImageBitmap(),
            symCamera = symCam.asImageBitmap(),
            symFlash = symFlash.asImageBitmap(),
            symCameraBmp = symCam,
            symFlashBmp = symFlash,
            masks = masks,
            sdfs = sdfs,
            refDim = refDim,
            fontFamily = family
        )
        val ranges = clockRanges(assets.widths, assets.dot.w)
        Loaded(assets, bgBmp, bg1Bmp, ranges)
    }

    /** Distance fields at the bake super-sampling scale (built just before the bake). */
    suspend fun bakeSdfs(a: SceneAssets): Map<Int, DigitSdf> = withContext(Dispatchers.Default) {
        val out = HashMap<Int, DigitSdf>()
        a.masks.forEachIndexed { i, mask -> out[i] = buildDigitSdf(mask, Design.BAKE_SS) }
        out
    }

    /** Builds the zip from the baked PNGs and stores it in Download/liquid glass. */
    suspend fun finish(baked: Map<String, ByteArray>, name: String): String = withContext(Dispatchers.IO) {
        val l = loaded ?: error("not loaded")
        val ls = lockstyle ?: error("no lockstyle")
        val dateColor = colorHex(toneColor(params.dateHue, params.dateTone, params.dateSat), params.dateAlpha)
        val manifest = buildManifest(ctx, l.assets.widths, l.assets.dot.w, l.ranges, dateColor)
        val zip = exportZip(
            ls = ls,
            baked = baked,
            manifest = manifest,
            bgPng = l.bgBmp.toPng(),
            bg1Png = l.bg1Bmp?.toPng(),
            symCamera = l.assets.symCameraBmp.toPng(),
            symFlash = l.assets.symFlashBmp.toPng()
        )
        val safe = name.trim().ifEmpty { "lockstyle" }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "$safe.zip")
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/liquid glass")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("cannot create the file in Downloads")
        ctx.contentResolver.openOutputStream(uri)!!.use { it.write(zip) }
        "Download/liquid glass/$safe.zip"
    }
}
