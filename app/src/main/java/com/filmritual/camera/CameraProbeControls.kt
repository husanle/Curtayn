package com.filmritual.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun CameraProbePanel(camera: CameraState, permitted: Boolean, busy: Boolean,
    onTest: (Int) -> Unit, onPrimary: () -> Unit, onRescan: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit) {
    val wide = cameraWideCandidate(camera)
    val tele = cameraTeleCandidate(camera)
    val unclassified=cameraUnclassifiedCandidate(camera)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("camera-probe-panel")) {
        FilmText("镜头兼容检测", color = brass, fontSize = 13.sp)
        FilmText(if (permitted) cameraProbeResult(camera).title else "请先允许相机权限", color = paper, fontSize = 12.sp)
        FilmText("Camera2: ${camera.visibility.publicIds.sorted().joinToString().ifBlank { "—" }} · physical: ${camera.visibility.physicalIds.sorted().joinToString().ifBlank { "—" }}",
            color = muted, fontSize = 10.sp)
        Row {
            TextButton({ wide?.let(onTest) }, enabled = permitted && camera.ready && !busy && wide != null,
                modifier = Modifier.testTag("probe-wide"), contentPadding = PaddingValues(5.dp)) { FilmText("测试超广角", fontSize = 11.sp) }
            TextButton({ tele?.let(onTest) }, enabled = permitted && camera.ready && !busy && tele != null,
                modifier = Modifier.testTag("probe-tele"), contentPadding = PaddingValues(5.dp)) { FilmText("测试长焦", fontSize = 11.sp) }
            TextButton(onPrimary, enabled = permitted && !busy && camera.visibility.scanned,
                contentPadding = PaddingValues(5.dp)) { FilmText("返回主摄", fontSize = 11.sp) }
            if(unclassified!=null)TextButton({onTest(unclassified)},enabled=permitted && camera.ready && !busy,
                modifier=Modifier.testTag("probe-unknown"),contentPadding=PaddingValues(5.dp)){FilmText("测试副摄",fontSize=11.sp)}
        }
        Row {
            TextButton(onRescan, enabled = permitted && !busy, contentPadding = PaddingValues(5.dp)) { FilmText("重新检测", fontSize = 11.sp) }
            TextButton(onCopy, contentPadding = PaddingValues(5.dp)) { FilmText("复制结果", fontSize = 11.sp) }
            TextButton(onShare, contentPadding = PaddingValues(5.dp)) { FilmText("分享报告", fontSize = 11.sp) }
        }
    }
}

@Composable
internal fun CameraRecoveryOverlay(camera: CameraState, permitted: Boolean, busy: Boolean,
    onPermission: () -> Unit, onPrimary: () -> Unit, onReconnect: () -> Unit, modifier: Modifier = Modifier) {
    if (permitted && camera.ready) return
    Column(modifier.background(ink.copy(alpha = .9f), shape).padding(12.dp).testTag("camera-recovery"),
        horizontalAlignment = Alignment.CenterHorizontally) {
        FilmText(if (permitted) camera.message ?: "准备取景…" else "相机权限未开启", color = paper, fontSize = 13.sp)
        when {
            !permitted -> TextButton(onPermission) { FilmText("允许使用相机") }
            camera.switching -> TextButton(onPrimary, enabled = !busy, modifier = Modifier.testTag("cancel-lens-switch")) { FilmText("取消并返回主摄") }
            else -> TextButton(onReconnect, enabled = !busy, modifier = Modifier.testTag("reconnect-camera")) { FilmText("重新连接相机") }
        }
    }
}
