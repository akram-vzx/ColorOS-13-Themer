package com.akram.coloros13themer

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min

@Composable
fun AppRoot(model: AppModel) {
    LaunchedEffect(Unit) { model.restore() }
    val busyScreen = model.screen == Screen.Baking || model.screen == Screen.DockBaking || model.screen == Screen.IconBaking
    BackHandler(enabled = model.screen != Screen.Home && !busyScreen) { model.screen = backTarget(model) }
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0F14)).navigationBarsPadding()) {
        when (model.screen) {
            Screen.Home -> HomeScreen(model)
            Screen.Setup -> SetupScreen(model)
            Screen.Editor -> EditorScreen(model)
            Screen.Baking -> BakingHost(model)
            Screen.Done -> DoneScreen(model)
            Screen.Dock -> DockScreen(model)
            Screen.DockBaking -> DockBakingHost(model)
            Screen.Preview -> PreviewScreen(model)
            Screen.IconStart -> IconStartScreen(model)
            Screen.IconSelect -> IconSelectScreen(model)
            Screen.IconSample -> IconSampleScreen(model)
            Screen.IconEditor -> IconEditorScreen(model)
            Screen.IconBaking -> IconBakingHost(model)
        }
    }
}

private fun backTarget(model: AppModel): Screen = when (model.screen) {
    Screen.Editor -> Screen.Setup
    Screen.Done -> model.doneTo
    Screen.IconSelect -> Screen.IconStart
    Screen.IconSample -> Screen.IconSelect
    Screen.IconEditor -> if (model.iconSelected.size > 1) Screen.IconSample else Screen.IconSelect
    else -> Screen.Home
}

@Composable
private fun HomeCard(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF151C25))
            .clickable { onClick() }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Label(title, 18, bold = true)
        Label(subtitle, 13, Dim)
    }
}

/** The four tools of the app. */
@Composable
fun HomeScreen(model: AppModel) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Label("ColorOS Themer", 26, bold = true)
        Label("Liquid glass  ·  v${model.versionName}", 14, Dim)
        HomeCard("Edit lockscreen", "اختيار ملف lockstyle والخلفيات ثم تعديل زجاج الساعة والـ shortcuts") { model.message = ""; model.screen = Screen.Setup }
        HomeCard("Dock", "رف زجاجي لخلفية الشاشة الرئيسية") { model.message = ""; model.screen = Screen.Dock }
        HomeCard("Preview lockscreen", "معاينة ملف lockstyle أو ملف .theme (لا يُحفظ شيء)") { model.message = ""; model.screen = Screen.Preview }
        HomeCard("Icon maker", "أيقونات التطبيقات بتأثير liquid glass") { model.message = ""; model.screen = Screen.IconStart }
    }
}

@Composable
fun SetupScreen(model: AppModel) {
    val scope = rememberCoroutineScope()
    val pickZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { model.busy = true; model.importLockstyle(uri); model.busy = false }
    }
    val pickBg = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { model.busy = true; model.importImage(uri, false); model.busy = false }
    }
    val pickBg1 = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { model.busy = true; model.importImage(uri, true); model.busy = false }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Label("ColorOS Themer", 26, bold = true)
        Label("Edit lockscreen", 14, Dim)

        FileRow(
            title = "lockstyle (zip)",
            status = if (model.lockstyle != null) model.lockName else "لم يتم اختيار ملف",
            ok = model.lockstyle != null,
            action = if (model.lockstyle != null) "تبديل" else "اختيار",
            onAction = { pickZip.launch(arrayOf("*/*")) }
        )
        FileRow(
            title = "bg (الخلفية)",
            status = if (model.hasCustomBg) "صورة مخصصة" else "من ملف lockstyle",
            ok = true,
            action = if (model.hasCustomBg) "تبديل" else "اختيار",
            onAction = { pickBg.launch(arrayOf("image/*")) },
            extraAction = if (model.hasCustomBg) "إزالة" else null,
            onExtra = { model.clearImage(false) }
        )
        FileRow(
            title = "bg1 (الطبقة العلوية)",
            status = if (model.hasCustomBg1) "صورة مخصصة" else "من ملف lockstyle",
            ok = true,
            action = if (model.hasCustomBg1) "تبديل" else "اختيار",
            onAction = { pickBg1.launch(arrayOf("image/*")) },
            extraAction = if (model.hasCustomBg1) "إزالة" else null,
            onExtra = { model.clearImage(true) }
        )

        if (model.message.isNotEmpty()) Label(model.message, 13, Color(0xFFFF8A80))
        if (model.busy) Label("...", 14, Dim)

        Btn("Start", Modifier.fillMaxWidth(), primary = true, enabled = model.lockstyle != null && !model.busy) {
            scope.launch {
                model.busy = true
                model.message = ""
                try {
                    model.loaded = model.load()
                    model.screen = Screen.Editor
                } catch (e: Throwable) {
                    model.message = e.message ?: e.toString()
                }
                model.busy = false
            }
        }
        Btn("Back", Modifier.fillMaxWidth()) { model.screen = Screen.Home }
        Label("الملفات التي تختارها تُحفظ داخل التطبيق، ولن تحتاج لاختيارها مرة أخرى.", 12, Dim)
    }
}

@Composable
fun FileRow(
    title: String, status: String, ok: Boolean, action: String, onAction: () -> Unit,
    extraAction: String? = null, onExtra: () -> Unit = {}
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF151C25)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Label(title, 16, bold = true)
        Label(status, 13, if (ok) Dim else Color(0xFFFFB74D))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(action, onClick = onAction)
            if (extraAction != null) Btn(extraAction, onClick = onExtra)
        }
    }
}

@Composable
fun EditorScreen(model: AppModel) {
    val loaded = model.loaded
    if (loaded == null) {
        LaunchedEffect(Unit) { model.screen = Screen.Setup }
        return
    }
    val p = model.params
    var panelOpen by remember { mutableStateOf(true) }
    var showOther by remember { mutableStateOf(false) }
    var target by remember { mutableIntStateOf(0) }   // 0 = clock, 1 = shortcuts
    var askName by remember { mutableStateOf(false) }
    var nameText by remember { mutableStateOf(model.savedName) }

    var hm by remember { mutableIntStateOf(currentHm()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            hm = currentHm()
        }
    }
    val dateText = remember { SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(Date()) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val k = min(constraints.maxWidth.toFloat() / Design.SCREEN_W, constraints.maxHeight.toFloat() / Design.SCREEN_H)
        val panelMax = maxHeight * 0.56f
        Box(Modifier.align(Alignment.TopCenter)) {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.fixedScaled(Design.SCREEN_W, Design.SCREEN_H, k)) {
                    LockScene(loaded.assets, p, model.shortcuts, hm / 60, hm % 60, dateText)
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
        ) {
            Box(
                Modifier.align(Alignment.End).padding(12.dp).clip(RoundedCornerShape(12.dp))
                    .background(PanelBg).clickable { panelOpen = !panelOpen }.padding(horizontal = 14.dp, vertical = 8.dp)
            ) { Label(if (panelOpen) "▼ hide" else "▲ edit", 13, bold = true) }

            if (panelOpen) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = panelMax)
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(PanelBg)
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        if (showOther) {
                            OtherPanel(p, onResetAll = { model.resetAll() })
                        } else {
                            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Chip("Clock", target == 0) { target = 0 }
                                Chip("Shortcuts", target == 1) { target = 1 }
                            }
                            if (target == 0) {
                                EditPanel(p, false, onMatchClock = {})
                            } else {
                                EditPanel(model.shortcuts, true, onMatchClock = { model.shortcuts.matchClock(p) })
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Btn(if (showOther) "Back" else "Other") { showOther = !showOther }
                        Btn("Files") { model.screen = Screen.Setup }
                        Btn("Save", Modifier.weight(1f), primary = true) { askName = true }
                    }
                }
            }
        }

        if (askName) {
            Box(
                Modifier.fillMaxSize().background(Color(0xAA000000)).clickable { askName = false },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.padding(28.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF151C25))
                        .clickable(enabled = false) {}.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Label("اسم المجلد", 16, bold = true)
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF0B0F14)).padding(12.dp)) {
                        BasicTextField(
                            value = nameText,
                            onValueChange = { nameText = it },
                            singleLine = true,
                            textStyle = TextStyle(Ink, 16.sp),
                            cursorBrush = SolidColor(Accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Label("Download/liquid glass/<الاسم>/lockscreen/lockstyle", 12, Dim)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("إلغاء") { askName = false }
                        Btn("حفظ", primary = true) {
                            askName = false
                            model.saveParams()
                            model.savedName = nameText.ifBlank { "lockstyle" }
                            model.groups = planBake(loaded.assets, loaded.ranges)
                            model.screen = Screen.Baking
                        }
                    }
                }
            }
        }
    }
}

private fun currentHm(): Int {
    val c = Calendar.getInstance()
    return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
}

@Composable
fun BakingHost(model: AppModel) {
    val loaded = model.loaded
    if (loaded == null || model.groups.isEmpty()) {
        LaunchedEffect(Unit) { model.screen = Screen.Editor }
        return
    }
    val scope = rememberCoroutineScope()
    var sdfs by remember { mutableStateOf<Map<Int, DigitSdf>?>(null) }
    LaunchedEffect(Unit) {
        try {
            sdfs = model.bakeSdfs(loaded.assets)
        } catch (e: Throwable) {
            model.resultText = "فشل تحضير الـ bake:\n$e"
            model.screen = Screen.Done
        }
    }
    val ready = sdfs
    if (ready == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Label("Preparing the glass templates ...", 16) }
        return
    }
    BakeScreen(
        a = loaded.assets,
        p = model.params,
        sp = model.shortcuts,
        sdfs = ready,
        groups = model.groups,
        onDone = { baked, preview ->
            scope.launch {
                try {
                    val path = model.finish(baked, preview, model.savedName)
                    model.resultText = "تم الحفظ:\n$path"
                    model.doneTo = Screen.Editor
                } catch (e: Throwable) {
                    model.resultText = "فشل الحفظ:\n$e"
                }
                model.screen = Screen.Done
            }
        },
        onError = {
            model.resultText = "فشل الـ bake:\n$it"
            model.screen = Screen.Done
        }
    )
}

@Composable
fun DoneScreen(model: AppModel) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Label(model.resultText, 17, bold = true)
        Box(Modifier.padding(top = 20.dp)) {
            Btn("رجوع", primary = true) { model.screen = model.doneTo }
        }
    }
}
