package com.akram.coloros13themer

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.min

/** Glass dock for the home screen wallpaper: choose a wallpaper, tune the glass, save the image. */
@Composable
fun DockScreen(model: AppModel) {
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { model.busy = true; model.importDockImage(uri); model.busy = false }
    }
    val img = model.dockImage
    if (img == null) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Label("Dock", 26, bold = true)
            Label("رف زجاجي لخلفية الشاشة الرئيسية. اختر صورة الخلفية، وستُقص إلى 1080×2412.", 14, Dim)
            Btn("اختيار صورة الخلفية", primary = true) { pick.launch(arrayOf("image/*")) }
            Btn("رجوع") { model.screen = Screen.Setup }
            if (model.message.isNotEmpty()) Label(model.message, 13, Color(0xFFFF8A80))
        }
        return
    }

    val p = model.dock
    var panelOpen by remember { mutableStateOf(true) }
    val dy = DockDesign.PREVIEW_Y - DockDesign.Y
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val k = min(constraints.maxWidth.toFloat() / DockDesign.W, constraints.maxHeight.toFloat() / DockDesign.H)
        val panelMax = maxHeight * 0.5f
        Box(Modifier.align(Alignment.TopCenter)) {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.fixedScaled(DockDesign.W, DockDesign.H, k)) {
                    DockPreviewScene(img, p, dy)
                }
            }
        }
        Label(
            "المعاينة: الرف مرفوع لأعلى حتى لا تغطيه القائمة، وعند الحفظ ينزل لمكانه الحقيقي.",
            11, Color(0xCCFFFFFF),
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(8.dp)
        )
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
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
                        EditPanel(p, false, onMatchClock = {})
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("Back") { model.saveParams(); model.screen = Screen.Setup }
                        Btn("Image") { pick.launch(arrayOf("image/*")) }
                        Btn("Save", Modifier.weight(1f), primary = true) {
                            model.saveParams()
                            model.screen = Screen.DockBaking
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DockBakingHost(model: AppModel) {
    val img = model.dockImage
    if (img == null) {
        LaunchedEffect(Unit) { model.screen = Screen.Dock }
        return
    }
    val scope = rememberCoroutineScope()
    DockBakeScreen(
        bg = img,
        p = model.dock,
        onDone = { region, rx, ry ->
            scope.launch {
                model.resultText = try {
                    "تم الحفظ:\n" + model.saveDock(region, rx, ry)
                } catch (e: Throwable) {
                    "فشل الحفظ:\n$e"
                }
                model.doneTo = Screen.Dock
                model.screen = Screen.Done
            }
        },
        onError = {
            model.resultText = "فشل الـ bake:\n$it"
            model.doneTo = Screen.Dock
            model.screen = Screen.Done
        }
    )
}
