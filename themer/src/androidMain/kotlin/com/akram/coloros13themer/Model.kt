package com.akram.coloros13themer

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class Screen {
    Home, Setup, Editor, Baking, Done, Dock, DockBaking, Preview,
    IconStart, IconSelect, IconSample, IconEditor, IconBaking
}

/** An app that has a launcher icon. */
class AppEntry(val pkg: String, val label: String, val thumb: ImageBitmap)

class Loaded(val assets: SceneAssets, val bgBmp: Bitmap, val bg1Bmp: Bitmap?, val ranges: ClockRanges)

class AppModel(val ctx: Context) {
    val prefs = ctx.getSharedPreferences("themer", Context.MODE_PRIVATE)
    val params = GlassParams().also { it.load(prefs) }
    val shortcuts = GlassParams().also {
        it.copyFrom(ShortcutDefaults)
        it.load(prefs, "s_")
    }

    /** The glass of the home screen dock (same sliders as the clock, same defaults). */
    val dock = GlassParams().also {
        it.copyFrom(GlassDefaults)
        it.load(prefs, "d_")
    }
    var dockBase: Bitmap? = null
    var dockImage: ImageBitmap? by mutableStateOf(null)
    var doneTo = Screen.Editor

    fun saveParams() {
        params.save(prefs)
        shortcuts.save(prefs, "s_")
        dock.save(prefs, "d_")
        iconParams.save(prefs)
    }

    suspend fun importDockImage(uri: Uri) = withContext(Dispatchers.IO) {
        try {
            val src = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
                ?: error("cannot decode image")
            val cov = coverTo(src, DockDesign.W, DockDesign.H)
            dockBase = cov
            dockImage = cov.asImageBitmap()
            message = ""
        } catch (e: Throwable) {
            message = "Image error: $e"
        }
        Unit
    }

    /** Puts the baked glass over the (untouched) wallpaper and stores it in Pictures/liquid glass. */
    suspend fun saveDock(region: Bitmap, rx: Int, ry: Int): String = withContext(Dispatchers.IO) {
        val base = dockBase ?: error("no wallpaper")
        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        android.graphics.Canvas(out).drawBitmap(region, rx.toFloat(), ry.toFloat(), null)
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
        val name = "dock_$stamp.png"
        val rel = Environment.DIRECTORY_PICTURES + "/liquid glass"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, rel)
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("cannot create $rel/$name")
        ctx.contentResolver.openOutputStream(uri)!!.use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        "$rel/$name"
    }

    fun resetAll() {
        params.copyFrom(GlassDefaults)
        shortcuts.copyFrom(ShortcutDefaults)
    }

    private val dir = File(ctx.filesDir, "project").also { it.mkdirs() }
    private val zipFile = File(dir, "lockstyle.zip")
    private val bgFile = File(dir, "bg.png")
    private val bg1File = File(dir, "bg1.png")

    val versionName: String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    } catch (_: Throwable) {
        ""
    }

    var screen by mutableStateOf(Screen.Home)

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

    // ---------------------------------------------------------------------------------------------
    // Icon maker
    // ---------------------------------------------------------------------------------------------
    val iconParams = IconParams().also { it.load(prefs) }
    var iconXmlText: String? by mutableStateOf(null)
    var iconXmlName by mutableStateOf("")
    /** package -> icon file name already used in allApps.xml */
    var iconExisting: Map<String, String> = emptyMap()
    var iconApps: List<AppEntry> by mutableStateOf(emptyList())
    /** 0 = only apps without a custom icon, 1 = all apps */
    var iconMode by mutableIntStateOf(0)
    val iconSelected = mutableStateListOf<String>()
    var iconSample: String? by mutableStateOf(null)
    var iconCustom: Bitmap? = null
    var iconCustomImage: ImageBitmap? by mutableStateOf(null)
    var iconDone by mutableIntStateOf(0)
    var iconTotal by mutableIntStateOf(0)
    private var iconMask: Bitmap? = null

    fun iconMaskBitmap(): Bitmap {
        iconMask?.let { return it }
        val b = ctx.assets.open("icon/mask.png").use { BitmapFactory.decodeStream(it) }
        iconMask = b
        return b
    }

    suspend fun loadIconXml(uri: Uri) = withContext(Dispatchers.IO) {
        try {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }.toString(Charsets.UTF_8)
            val map = LinkedHashMap<String, String>()
            for (m in Regex("<icon\\b[^>]*>").findAll(text)) {
                val tag = m.value
                val name = Regex("name\\s*=\\s*\"([^\"]*)\"").find(tag)?.groupValues?.get(1)
                val pkg = Regex("package\\s*=\\s*\"([^\"]*)\"").find(tag)?.groupValues?.get(1)
                if (name != null && pkg != null && !map.containsKey(pkg)) map[pkg] = name
            }
            if (map.isEmpty() && !text.contains("<iconinfo")) error("this is not an allApps.xml file")
            iconXmlText = text
            iconExisting = map
            iconXmlName = queryName(uri) ?: "allApps.xml"
            message = ""
        } catch (e: Throwable) {
            iconXmlText = null
            message = "allApps.xml error: $e"
        }
        Unit
    }

    /** Every app that has a launcher icon, with a small thumbnail. */
    suspend fun loadApps() = withContext(Dispatchers.Default) {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val seen = HashSet<String>()
        val out = ArrayList<AppEntry>()
        for (ri in pm.queryIntentActivities(intent, 0)) {
            val pkg = ri.activityInfo.packageName
            if (!seen.add(pkg) || pkg == ctx.packageName) continue
            try {
                val label = ri.loadLabel(pm).toString()
                val thumb = drawableToIconBitmap(pm.getApplicationIcon(pkg), 96).asImageBitmap()
                out.add(AppEntry(pkg, label, thumb))
            } catch (_: Throwable) {
            }
        }
        out.sortBy { it.label.lowercase() }
        iconApps = out
    }

    /** The icon picture of an app (full size). */
    fun iconFull(pkg: String): Bitmap = drawableToIconBitmap(ctx.packageManager.getApplicationIcon(pkg), 288)

    suspend fun importIconImage(uri: Uri) = withContext(Dispatchers.IO) {
        try {
            val src = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
                ?: error("cannot decode image")
            iconCustom = src
            iconCustomImage = src.asImageBitmap()
            message = ""
        } catch (e: Throwable) {
            message = "Image error: $e"
        }
        Unit
    }

    /** Renders every selected icon (240x240, SSAA), saves them and the updated allApps.xml. */
    suspend fun applyIcons(): String = withContext(Dispatchers.Default) {
        val settings = iconParams.snapshot()
        val renderer = IconRenderer(iconMaskBitmap(), Design.BAKE_SS * 2)
        val pkgs = iconSelected.toList()
        iconTotal = pkgs.size
        iconDone = 0
        val single = pkgs.size == 1
        val newEntries = ArrayList<Pair<String, String>>()
        for (pkg in pkgs) {
            val existing = iconExisting[pkg]
            val name = existing ?: "$pkg.png"
            val src: Bitmap = if (single && iconCustom != null) iconCustom!! else iconFull(pkg)
            val s = if (single) settings else settings.copy(imgScale = 1f, imgX = 0f, imgY = 0f)
            val bmp = renderer.render(src, s)
            saveToDownloads("liquid glass/icons", name, "image/png", bmp.toPng())
            bmp.recycle()
            if (existing == null) newEntries.add(name to pkg)
            iconDone++
        }
        // new copy of allApps.xml with the new names added
        val xml = iconXmlText ?: ""
        val add = newEntries.joinToString("") { "<icon name=\"${it.first}\" package=\"${it.second}\"/>\n" }
        val out = if (xml.contains("</iconinfo>")) {
            val i = xml.lastIndexOf("</iconinfo>")
            xml.substring(0, i).trimEnd() + "\n" + add + xml.substring(i)
        } else {
            xml.trimEnd() + "\n" + add + "</iconinfo>\n"
        }
        saveToDownloads("liquid glass/icons", "allApps.xml", "text/xml", out.toByteArray(Charsets.UTF_8))
        "Download/liquid glass/icons\n${pkgs.size} icons, ${newEntries.size} new in allApps.xml"
    }

    /** Writes [data] to Download/<relDir>/<name> (an older copy of the same file is replaced). */
    private fun saveToDownloads(relDir: String, name: String, mime: String, data: ByteArray) {
        val rel = Environment.DIRECTORY_DOWNLOADS + "/" + relDir
        try {
            ctx.contentResolver.delete(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                MediaStore.MediaColumns.RELATIVE_PATH + "=? AND " + MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                arrayOf("$rel/", name)
            )
        } catch (_: Throwable) {
        }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, rel)
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("cannot create $rel/$name")
        ctx.contentResolver.openOutputStream(uri)!!.use { it.write(data) }
    }

    /**
     * Builds the lockstyle and stores
     *   Download/liquid glass/<name>/lockscreen/lockstyle                      (the zip, no extension)
     *   Download/liquid glass/<name>/picture/res/drawable-xxhdpi/preview_0.jpg (screenshot of the lock screen)
     */
    suspend fun finish(baked: Map<String, ByteArray>, preview: ByteArray, name: String): String = withContext(Dispatchers.IO) {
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
        val base = "liquid glass/$safe"
        saveToDownloads("$base/lockscreen", "lockstyle", "application/octet-stream", zip)
        saveToDownloads("$base/picture/res/drawable-xxhdpi", "preview_0.jpg", "image/jpeg", preview)
        "Download/$base/lockscreen/lockstyle\nDownload/$base/picture/res/drawable-xxhdpi/preview_0.jpg"
    }
}
