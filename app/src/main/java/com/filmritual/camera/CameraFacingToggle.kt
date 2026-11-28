package com.filmritual.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun CameraFacingToggle(app: MainActivity) {
    val front = app.camera.frontCamera
    val color = if (front) brass else Color.White.copy(alpha = .88f)
    Column(Modifier.size(48.dp, 50.dp).testTag("camera-facing-toggle")
        .semantics { contentDescription = app.text(if (front) "切换至后置相机" else "切换至自拍镜头") }
        .clickable(enabled = !app.busy, role = Role.Button, onClick = app::toggleFrontCamera),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(32.dp)) {
            val unit = size.width / 32f
            drawRoundRect(color, Offset(3 * unit, 8 * unit), Size(26 * unit, 19 * unit), CornerRadius(3 * unit), style = Stroke(1.5f * unit))
            drawLine(color, Offset(10 * unit, 8 * unit), Offset(12 * unit, 4 * unit), 1.5f * unit)
            drawLine(color, Offset(12 * unit, 4 * unit), Offset(20 * unit, 4 * unit), 1.5f * unit)
            drawLine(color, Offset(20 * unit, 4 * unit), Offset(22 * unit, 8 * unit), 1.5f * unit)
            drawArc(color, -45f, 285f, false, Offset(10 * unit, 11 * unit), Size(12 * unit, 12 * unit), style = Stroke(1.5f * unit))
            drawPath(Path().apply {
                moveTo(21.8f * unit, 11.5f * unit); lineTo(22.2f * unit, 17f * unit)
                lineTo(17f * unit, 14.5f * unit); close()
            }, color)
        }
        FilmText(if (front) "自拍" else "后置", color = color, fontSize = 9.sp)
    }
}
