package com.filmritual.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt
import java.util.Locale

@Composable
internal fun ImprintPreview(app: MainActivity, modifier: Modifier, displayScale: Float = 1f, followCamera: Boolean = true) {
    val now by produceState(Instant.now()) {
        while (true) { value = Instant.now(); delay(1000) }
    }
    val stamp = DateImprint(app.imprintStyle, app.imprintTime, now, ZoneId.systemDefault(), app.imprintBrightness, app.imprintOffsetX, app.imprintOffsetY)
    Canvas(modifier) {
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawFilmDateImprint(stamp, android.graphics.RectF(0f, 0f, size.width, size.height),
                if (followCamera && app.medium != RecordingMedium.INSTANT) app.camera.photoRotation else 0, displayScale)
        }
    }
}

@Composable
internal fun ImprintSettings(app: MainActivity) {
    FilmText("时间戳", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
    ImprintStyle.entries.forEach { style ->
        Choice(style.title, DateImprint(style, false, Instant.parse("2026-11-22T12:00:00Z"), ZoneId.of("UTC")).text,
            style == app.imprintStyle) { app.chooseImprint(style) }
    }
    if (app.imprintStyle != ImprintStyle.OFF) {
        Toggle("日期与时间", app.imprintTime, app::toggleImprintTime)
        FilmText(app.text("时间戳亮度") + " ${(app.imprintBrightness * 100).roundToInt()}%", color = paper, fontSize = 13.sp)
        Slider(value = app.imprintBrightness, onValueChange = app::chooseImprintBrightness, valueRange = 0f..2f,
            modifier = Modifier.fillMaxWidth().testTag("imprint-brightness").semantics { contentDescription = app.text("时间戳亮度") })
        ImprintPreview(app, Modifier.fillMaxWidth().height(78.dp).clip(shape).background(Color(0xff353128)), displayScale = 9f, followCamera = false)
        ImprintPositionSlider(app, "水平位置", app.imprintOffsetX, "左", "右", "imprint-offset-x", app::chooseImprintOffsetX)
        ImprintPositionSlider(app, "垂直位置", app.imprintOffsetY, "上", "下", "imprint-offset-y", app::chooseImprintOffsetY)
        TextButton(app::resetImprintPosition) { FilmText("恢复默认位置") }
    }
    FilmText("晕染点阵日期戳，固定在胶片横幅右下；竖拍随画面旋转。", color = muted, fontSize = 12.sp)
    FilmText("样式为独立绘制的参考设计，与相机品牌无关联。", color = muted, fontSize = 11.sp,
        modifier = Modifier.padding(bottom = 10.dp))
}

@Composable
private fun ImprintPositionSlider(app: MainActivity, title: String, value: Float, negative: String, positive: String,
    tag: String, changed: (Float) -> Unit) {
    val direction = if (value < 0) negative else positive
    FilmText(app.text(title) + " · " + app.text(direction) + " " + String.format(Locale.US, "%.1f%%", kotlin.math.abs(value) * 100),
        color = paper, fontSize = 13.sp)
    Slider(value = value, onValueChange = changed, valueRange = -.1f.. .1f,
        modifier = Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = app.text(title) })
}

@Composable
internal fun LanguageSettings(app: MainActivity) {
    for ((choice, title) in listOf(LanguageChoice.AUTO to "自动 · IP", LanguageChoice.CHINESE to "简体中文", LanguageChoice.ENGLISH to "English")) {
        Choice(title, "", app.languageChoice == choice) { app.chooseLanguage(choice) }
    }
    FilmText("中国大陆使用中文，其他地区使用英文。手动选择始终优先。", fontSize = 12.sp, color = muted)
    if (app.languageChoice == LanguageChoice.AUTO) {
        FilmText(when {
            app.languagePending -> "正在查询 IP 地区…"
            app.languageCountry != null -> app.text("IP 地区：") + app.languageCountry
            else -> "IP 查询失败，使用系统语言"
        }, fontSize = 12.sp, color = brass, modifier = Modifier.padding(vertical = 10.dp))
        TextButton(onClick = { app.detectLanguage(force = true) }, enabled = !app.languagePending) { FilmText("重新检测 IP") }
    }
    FilmText("自动模式仅向 ipapi.co 查询国家代码；服务可见公网 IP，不上传照片，不使用 GPS。", fontSize = 12.sp, color = muted)
}

@Composable
internal fun InfoDialog(app: MainActivity, dismiss: () -> Unit) {
    var credits by remember { mutableStateOf(false) }
    val version = remember { app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "0.3.9" }
    Dialog(dismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 700.dp).clip(shape).background(deck).padding(18.dp)) {
            FilmText(app.getString(R.string.launcher_name), fontSize = if (app.isDuoXiaomi) 20.sp else 25.sp, fontWeight = FontWeight.Bold, color = paper)
            FilmText("v$version · Android ${android.os.Build.VERSION.RELEASE}", color = brass, fontSize = 12.sp)
            FilmText("先选记录介质，再拿起相机。", color = muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
            HorizontalDivider(color = line)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (app.isDuoXiaomi) {
                    InfoSection("小米镜头兼容测试", "包名 org.codeaurora.snapcam。实际可用镜头取决于机型和系统版本。可在下方「镜头诊断」中重新检测。")
                }
                InfoSection("使用说明", "胶片需过片；拍立得与 SD 卡可直接拍摄。照片保存到 ${curtaynPhotoDirectory(app)}。")
                InfoSection("本地 CUBE", "支持 CUBE 多选、文件夹和 ZIP。LUT 在本机解析，Log 或专用基底需另行适配。卸载会清除导入库，请保留原文件。")
                FilmText("胶卷素材保留原有真实参考；数码与即显控制区为独立生成的参考外观。", color = muted, fontSize = 12.sp)
                FilmText("机型为独立重绘参考外观，快门声为合成设计。", color = muted, fontSize = 12.sp)
                InfoSection("拍摄快捷操作", "音量键松开拍一张；M 手动过片需先拨杆。滤镜可标星，按常用或自定义排序。拍摄页可保存四组配置，在介质页直达。")
                InfoSection("测光说明", "平均：全画面；中央权重：偏重中央；点测光：点击取景窗选点；高光权重：持续寻找亮部并优先测量。")
                FilmText("点击右下测光符号切换模式。点测光可分别点击亮处和暗处，等待 EV 稳定后拍摄。", color = muted, fontSize = 12.sp)
                FilmText("点测光每次点选计算一次曝光补偿，重新构图后再点选。中央权重和高光权重持续检测画面变化。", color = muted, fontSize = 12.sp)
                FilmText("优先使用画面亮度与相机曝光补偿；不支持时尝试硬件区域。两者都不可用时显示设备自动测光。", color = muted, fontSize = 12.sp)
                InfoSection("隐私", "照片、滤镜、颗粒与时间戳均在本机处理。无需账号，无广告、无统计，不申请定位权限。")
                FilmText("自动模式仅向 ipapi.co 查询国家代码；服务可见公网 IP，不上传照片，不使用 GPS。", color = muted, fontSize = 12.sp)
                InfoSection("开源与素材", "原创代码采用 MIT 许可。胶卷 LUT、图片和声音依各自许可使用，完整署名随应用附带。")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton({ app.openUrl("https://github.com/husanle/Curtayn") }) { FilmText("项目主页") }
                    TextButton({ app.openUrl("https://github.com/husanle/Curtayn/issues") }) { FilmText("反馈问题") }
                }
                DateBackReferenceLinks(app)
                TextButton({ credits = true }) { FilmText("查看素材署名") }
                InfoSection("镜头诊断", "系统未开放的镜头无法强制调用。诊断可用于排查小米等多摄机型。")
                CameraProbePanel(app.camera, app.permitted, app.busy, app::chooseLens, app::returnToPrimary,
                    app::rescanLenses, app::copyLensResult, app::shareLensReport)
                Toggle("兼容镜头切换", app.compatibleZoom, app::toggleCompatibleZoom)
                FilmText("直接切换无效时开启，列表仍只显示手机实际开放的镜头。", color = muted, fontSize = 12.sp)
                FilmText("${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}", color = paper, fontSize = 12.sp,
                    modifier = Modifier.padding(top = 10.dp))
                FilmText(app.camera.diagnostics.ifBlank { "尚未连接相机" }, fontFamily = mono, color = muted, fontSize = 10.sp)
                Row {
                    TextButton(app::rescanLenses) { FilmText("重新检测镜头") }
                    TextButton(app::copyDiagnostics) { FilmText("复制诊断") }
                }
            }
            TextButton(dismiss, Modifier.align(Alignment.End)) { FilmText("完成") }
        }
    }
    if (credits) CreditsDialog(app) { credits = false }
}

@Composable
private fun InfoSection(title: String, body: String) {
    FilmText(title, color = brass, fontWeight = FontWeight.Bold, fontSize = 14.sp,
        modifier = Modifier.padding(top = 15.dp, bottom = 6.dp))
    FilmText(body, color = paper, fontSize = 12.sp, lineHeight = 19.sp)
}

@Composable
private fun CreditsDialog(app: MainActivity, dismiss: () -> Unit) {
    val content by produceState("") {
        value = withContext(Dispatchers.IO) {
            (listOf("info/LICENSE", "info/NOTICE.md", "info/ASSETS.md", "info/ALBUM-ICON.txt", "info/SPECTRAL-FILM-LUT-LICENSE.txt") +
                app.assets.list("licenses").orEmpty().map { "licenses/$it" }).joinToString("\n\n") { file ->
                file + "\n\n" + app.assets.open(file).bufferedReader().use { it.readText() }
            }
        }
    }
    Dialog(dismiss) {
        Column(Modifier.heightIn(max = 650.dp).clip(shape).background(deck).padding(16.dp)) {
            FilmText("开源与素材", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            androidx.compose.material3.Text(content, Modifier.weight(1f).verticalScroll(rememberScrollState()), color = muted, fontSize = 11.sp)
            TextButton(dismiss, Modifier.align(Alignment.End)) { FilmText("返回") }
        }
    }
}
