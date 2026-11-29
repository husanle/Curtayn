package com.filmritual.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun K80TestStatus(app: MainActivity) {
    K80ProbePanel(app.camera, app.permitted, app.roll.phase == Phase.CAPTURING,
        onTest = app::chooseLens, onRescan = app::rescanLenses,
        onCopy = app::copyK80Result, onShare = app::shareK80Report)
}

@Composable
internal fun K80ProbePanel(camera: CameraState, permitted: Boolean, busy: Boolean,
    onTest: (Int) -> Unit, onRescan: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit) {
    val outline = RoundedCornerShape(6.dp)
    val wide = k80WideCandidate(camera)
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(outline).background(deck)
        .border(1.dp, line, outline).padding(horizontal = 7.dp, vertical = 4.dp).testTag("k80-probe-panel")) {
        FilmText("K80 包名兼容测试 · T1", color = brass, fontSize = 11.sp)
        FilmText(if (permitted) k80ProbeResult(camera).title else "请先允许相机权限", color = paper,
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        FilmText("系统后摄 ${camera.visibility.rearIds.size} · 可选视角 ${camera.available.size} · org.codeaurora.snapcam",
            color = muted, fontSize = 9.sp, maxLines = 1)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ wide?.let(onTest) }, enabled = wide != null && camera.ready && !busy,
                contentPadding = PaddingValues(horizontal = 5.dp), modifier = Modifier.testTag("k80-test-wide")) { FilmText("测试超广角", fontSize = 11.sp) }
            TextButton(onRescan, enabled = permitted && !busy, contentPadding = PaddingValues(horizontal = 5.dp)) { FilmText("重新检测", fontSize = 11.sp) }
            TextButton(onCopy, contentPadding = PaddingValues(horizontal = 5.dp)) { FilmText("复制结果", fontSize = 11.sp) }
            TextButton(onShare, contentPadding = PaddingValues(horizontal = 5.dp)) { FilmText("分享报告", fontSize = 11.sp) }
        }
    }
}
