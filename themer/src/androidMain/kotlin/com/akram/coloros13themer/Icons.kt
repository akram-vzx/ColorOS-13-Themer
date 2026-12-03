package com.akram.coloros13themer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Step 1: choose allApps.xml, then how the apps are chosen. */
@Composable
fun IconStartScreen(model: AppModel) {
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { model.busy = true; model.loadIconXml(uri); model.busy = false }
    }
    fun start(mode: Int) {
        scope.launch {
            model.busy = true
            model.iconMode = mode
            if (model.iconApps.isEmpty()) model.loadApps()
            model.iconSelected.clear()
            model.iconSample = null
            model.busy = false
            model.screen = Screen.IconSelect
        }
    }
    val hasXml = model.iconXmlText != null
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Label("Icon maker", 26, bold = true)
        Label("اختر ملف allApps.xml (الأيقونات الموجودة مسبقًا). الناتج: نسخة جديدة منه + صور الأيقونات 240×240.", 14, Dim)
        Btn(if (hasXml) "تبديل الملف" else "اختيار allApps.xml", primary = !hasXml) { pick.launch(arrayOf("*/*")) }
        if (hasXml) Label("${model.iconXmlName}  ·  ${model.iconExisting.size} apps", 13, Dim)
        Btn("Select just apps with no custom icon", Modifier.fillMaxWidth(), primary = true, enabled = hasXml && !model.busy) { start(0) }
        Btn("Select from all apps", Modifier.fillMaxWidth(), enabled = hasXml && !model.busy) { start(1) }
        if (model.busy) Label("...", 14, Dim)
        Btn("رجوع") { model.screen = Screen.Home }
        if (model.message.isNotEmpty()) Label(model.message, 13, Color(0xFFFF8A80))
    }
}

@Composable
private fun AppRow(app: AppEntry, selected: Boolean, note: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color(0xFF1D3350) else Color(0xFF151C25))
            .clickable { onClick() }.padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(app.thumb, null, Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f)) {
            Label(app.label, 15, bold = true)
            Label(app.pkg, 11, Dim)
            if (note != null) Label(note, 11, Accent)
        }
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(if (selected) Accent else Color(0xFF2B3542)),
            contentAlignment = Alignment.Center
        ) { if (selected) Label("✓", 15, Color(0xFF04121F), bold = true) }
    }
}

/** Step 2: choose the apps to change. */
@Composable
fun IconSelectScreen(model: AppModel) {
    var query by remember { mutableStateOf("") }
    val all = model.iconApps
    val list = if (model.iconMode == 0) all.filter { it.pkg !in model.iconExisting } else all
    val shown = list.filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }
    val sel = model.iconSelected
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(
            (if (model.iconMode == 0) "Apps with no custom icon" else "All apps") + "  (${sel.size} / ${list.size})",
            16, bold = true
        )
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF151C25)).padding(12.dp)) {
            BasicTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                textStyle = TextStyle(Ink, 15.sp), cursorBrush = SolidColor(Accent), modifier = Modifier.fillMaxWidth()
            )
            if (query.isEmpty()) Label("بحث ...", 15, Dim)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("تحديد الكل") { shown.forEach { if (it.pkg !in sel) sel.add(it.pkg) } }
            Btn("إلغاء التحديد") { sel.clear() }
        }
        if (list.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Label("كل التطبيقات لديها أيقونات في الملف.", 14, Dim)
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(shown, key = { it.pkg }) { app ->
                    val isSel = app.pkg in sel
                    AppRow(app, isSel, model.iconExisting[app.pkg]?.let { "icon: $it" }) {
                        if (isSel) sel.remove(app.pkg) else sel.add(app.pkg)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("رجوع") { model.screen = Screen.IconStart }
            Btn("Next", Modifier.weight(1f), primary = true, enabled = sel.isNotEmpty()) {
                if (sel.size == 1) {
                    model.iconSample = sel[0]
                    model.iconCustom = null
                    model.iconCustomImage = null
                    model.screen = Screen.IconEditor
                } else {
                    model.screen = Screen.IconSample
                }
            }
        }
    }
}

/** Step 3: choose the app that is used as the example while editing. */
@Composable
fun IconSampleScreen(model: AppModel) {
    val chosen = model.iconApps.filter { it.pkg in model.iconSelected }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label("اختر التطبيق الذي ستعدّل عليه أولًا", 16, bold = true)
        Label("تُطبَّق التعديلات بعد ذلك على كل التطبيقات الـ ${chosen.size} التي اخترتها.", 12, Dim)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(chosen, key = { it.pkg }) { app ->
                AppRow(app, false, null) {
                    model.iconSample = app.pkg
                    model.iconCustom = null
                    model.iconCustomImage = null
                    model.screen = Screen.IconEditor
                }
            }
        }
        Btn("رجوع") { model.screen = Screen.IconSelect }
    }
}

/** Step 4: the edit screen (settings of liquid-composer that matter for a finished icon). */
@Composable
fun IconEditorScreen(model: AppModel) {
    val sample = model.iconSample
    if (sample == null) {
        LaunchedEffect(Unit) { model.screen = Screen.IconSelect }
        return
    }
    val p = model.iconParams
    val single = model.iconSelected.size == 1
    val d = remember { IconParams() }
    val scope = rememberCoroutineScope()
    val pickImg = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { model.importIconImage(uri) }
    }
    var rendered by remember { mutableStateOf<ImageBitmap?>(null) }
    val custom = model.iconCustomImage

    LaunchedEffect(sample, custom) {
        val src = withContext(Dispatchers.Default) { model.iconCustom ?: model.iconFull(sample) }
        val renderer = withContext(Dispatchers.Default) { IconRenderer(model.iconMaskBitmap(), 2) }
        snapshotFlow { p.snapshot() }.collectLatest { s ->
            val use = if (single) s else s.copy(imgScale = 1f, imgX = 0f, imgY = 0f)
            rendered = withContext(Dispatchers.Default) { renderer.render(src, use).asImageBitmap() }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        val panelMax = maxHeight * 0.62f
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(250.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF39424F)), contentAlignment = Alignment.Center) {
                    val r = rendered
                    if (r != null) Image(r, null, Modifier.size(250.dp))
                }
            }
            Column(
                Modifier.fillMaxWidth().heightIn(max = panelMax)
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(PanelBg)
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    if (single) {
                        Label("Image", 15, bold = true, modifier = Modifier.padding(bottom = 4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Btn("تغيير الصورة") { pickImg.launch(arrayOf("image/*")) }
                            if (custom != null) Btn("أيقونة التطبيق") { model.iconCustom = null; model.iconCustomImage = null }
                        }
                        SliderRow("Size", p.imgScale, 0.2f..2f, "%.2f".format(p.imgScale), d.imgScale, mid = 1f) { p.imgScale = it }
                        SliderRow("Position X", p.imgX, -0.5f..0.5f, "%.2f".format(p.imgX), d.imgX, mid = 0f) { p.imgX = it }
                        SliderRow("Position Y", p.imgY, -0.5f..0.5f, "%.2f".format(p.imgY), d.imgY, mid = 0f) { p.imgY = it }
                    }
                    Label("Liquid glass", 15, bold = true, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                    SliderRow("Light intensity", p.intensity, 0f..2f, "%.2f".format(p.intensity), d.intensity, mid = 1f) { p.intensity = it }
                    SliderRow("Top highlight", p.top, 0f..2f, "%.2f".format(p.top), d.top, mid = 1f) { p.top = it }
                    SliderRow("Bottom highlight", p.bottom, 0f..2f, "%.2f".format(p.bottom), d.bottom, mid = 1f) { p.bottom = it }
                    SliderRow("Edge definition", p.edge, 0f..2f, "%.2f".format(p.edge), d.edge, mid = 1f) { p.edge = it }
                    SliderRow("Highlight width", p.width, 0.25f..3f, "%.2f".format(p.width), d.width, mid = 1f) { p.width = it }
                    SliderRow("Light direction", p.angle, 0f..360f, "%d°".format(p.angle.toInt()), d.angle) { p.angle = it }

                    Label("Color layer", 15, bold = true, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("None", p.fillMode == 0) { p.fillMode = 0 }
                        Chip("Solid", p.fillMode == 1) { p.fillMode = 1 }
                        Chip("Gradient", p.fillMode == 2) { p.fillMode = 2 }
                    }
                    if (p.fillMode != 0) {
                        SliderRow("Color", p.hue1, 0f..1f, "%d°".format((p.hue1 * 360).toInt()), d.hue1, brush = HueBrush) { p.hue1 = it }
                        SliderRow("Tone (black / white)", p.tone1, -1f..1f, "%.2f".format(p.tone1), d.tone1, brush = toneBrush(p.hue1), mid = 0f) { p.tone1 = it }
                    }
                    if (p.fillMode == 2) {
                        SliderRow("Color 2", p.hue2, 0f..1f, "%d°".format((p.hue2 * 360).toInt()), d.hue2, brush = HueBrush) { p.hue2 = it }
                        SliderRow("Tone 2 (black / white)", p.tone2, -1f..1f, "%.2f".format(p.tone2), d.tone2, brush = toneBrush(p.hue2), mid = 0f) { p.tone2 = it }
                        SliderRow("Gradient direction", p.gradAngle, 0f..360f, "%d°".format(p.gradAngle.toInt()), d.gradAngle) { p.gradAngle = it }
                    }
                    if (p.fillMode != 0) {
                        SliderRow("Opacity", p.fillOpacity, 0f..1f, "%.2f".format(p.fillOpacity), d.fillOpacity) { p.fillOpacity = it }
                        Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip("Normal", p.blend == 0) { p.blend = 0 }
                            Chip("Multiply", p.blend == 1) { p.blend = 1 }
                            Chip("Screen", p.blend == 2) { p.blend = 2 }
                            Chip("Overlay", p.blend == 3) { p.blend = 3 }
                            Chip("Soft", p.blend == 4) { p.blend = 4 }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Back") {
                        model.saveParams()
                        model.screen = if (model.iconSelected.size > 1) Screen.IconSample else Screen.IconSelect
                    }
                    Btn("Reset") { p.reset() }
                    Btn("Apply to ${model.iconSelected.size}", Modifier.weight(1f), primary = true) {
                        model.saveParams()
                        model.screen = Screen.IconBaking
                    }
                }
            }
        }
    }
}

/** Step 5: renders and saves every selected icon + the new allApps.xml. */
@Composable
fun IconBakingHost(model: AppModel) {
    LaunchedEffect(Unit) {
        model.resultText = try {
            "تم الحفظ:\n" + model.applyIcons()
        } catch (e: Throwable) {
            "فشل الحفظ:\n$e"
        }
        model.doneTo = Screen.Home
        model.screen = Screen.Done
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Label("Rendering icons  ${model.iconDone} / ${model.iconTotal} ...", 16)
    }
}
