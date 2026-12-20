package com.filmritual.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Clear near-zero export alpha so rotating the transparent sprite cannot reveal its canvas edge.
private val selectorEdgeFilter = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    1f, 0f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f, 0f,
    0f, 0f, 1f, 0f, 0f,
    0f, 0f, 0f, 255f / 252f, -3f * 255f / 252f
)))

@Composable
internal fun AdvanceModeButton(app: MainActivity, scale: Float = 1f) {
    val label = if (app.autoAdvance) "自动过片" else "手动过片"
    val angle by animateFloatAsState(if (app.autoAdvance) 18f else -12f, label = "advance selector")
    val interactions = remember { MutableInteractionSource() }
    Box(Modifier.size(76.dp * scale, 64.dp * scale).testTag("advance-mode-toggle")
        .semantics { contentDescription = app.text("切换过片模式"); stateDescription = app.text(label) }
        .toggleable(app.autoAdvance, interactionSource = interactions, indication = null,
            enabled = app.libraryReady && app.roll.phase != Phase.CAPTURING && !app.deleteCubeBusy,
            role = Role.Switch, onValueChange = app::toggleAutoAdvance), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.advance_mode_selector), null, Modifier.size(64.dp * scale).graphicsLayer {
            transformOrigin = TransformOrigin(.645f, .613f); rotationZ = angle
        }, colorFilter = selectorEdgeFilter)
        FilmText(if (app.autoAdvance) "A" else "M", modifier = Modifier.offset(x = 9.3.dp * scale, y = 7.2.dp * scale),
            color = if (app.autoAdvance) brass else paper, fontFamily = mono, fontWeight = FontWeight.Bold, fontSize = 10.sp)
    }
}

@Composable
internal fun HorizonOverlay(reading: HorizonReading?, modifier: Modifier) {
    Canvas(modifier) {
        val color = if (reading?.aligned == true) Color(0xffa8d89a) else Color.White.copy(alpha = .72f)
        val half = size.minDimension * .24f
        val center = this.center
        // Short fixed target ticks and a rotating gravity reference; no pointer input here.
        rotate(reading?.let { it.angle - it.error } ?: 0f) { for (sign in listOf(-1, 1)) {
            val p = center + Offset(sign * (half + 8.dp.toPx()), 0f)
            drawLine(color.copy(alpha = .55f), p - Offset(0f, 4.dp.toPx()), p + Offset(0f, 4.dp.toPx()), 1.dp.toPx())
        } }
        if (reading != null) rotate(reading.angle) {
            drawLine(Color.Black.copy(alpha = .35f), center - Offset(half, 0f), center + Offset(half, 0f), 3.dp.toPx())
            drawLine(color, center - Offset(half, 0f), center - Offset(8.dp.toPx(), 0f), 1.dp.toPx())
            drawLine(color, center + Offset(8.dp.toPx(), 0f), center + Offset(half, 0f), 1.dp.toPx())
        }
    }
}

@Composable
internal fun HorizonToggle(app: MainActivity) {
    Box(Modifier.size(44.dp).testTag("horizon-toggle")
        .semantics { contentDescription = app.text("水平辅助"); stateDescription = app.text(if (app.horizonEnabled) "开启" else "关闭") }
        .toggleable(app.horizonEnabled, role = Role.Switch, onValueChange = app::toggleHorizon), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(23.dp, 16.dp)) {
            val c = if (app.horizonEnabled) brass else muted
            val cy = size.height / 2
            drawLine(c, Offset(0f, cy), Offset(size.width, cy), 1.dp.toPx())
            drawCircle(c, 3.dp.toPx(), center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            drawLine(c, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx())
            drawLine(c, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx())
        }
    }
}

@Composable
internal fun DeleteCubeChip(app: MainActivity, film: Film) {
    TextButton({ app.requestCubeDelete(film) }, enabled = !app.deleteCubeBusy,
        modifier = Modifier.heightIn(min = 48.dp).testTag("delete-${film.key}")) { FilmText("删除", color = brass, fontSize = 13.sp) }
}

@Composable
internal fun DeleteCubeDialog(app: MainActivity) {
    val film = app.cubeToDelete ?: return
    AlertDialog(onDismissRequest = app::cancelCubeDelete, title = { FilmText("删除 CUBE") },
        text = { Column { FilmText(if (app.cubesToDelete.size > 1) "${app.cubesToDelete.size} 个 CUBE" else film.label, color = paper, fontWeight = FontWeight.Bold); FilmText("删除已导入的 CUBE？手机中的源文件会保留。", color = paper, fontSize = 13.sp) } },
        confirmButton = { TextButton(app::confirmCubeDelete, enabled = !app.deleteCubeBusy, modifier = Modifier.testTag("cube-delete-confirm")) { FilmText(if (app.deleteCubeBusy) "正在删除…" else "删除") } },
        dismissButton = { TextButton(app::cancelCubeDelete, enabled = !app.deleteCubeBusy) { FilmText("取消") } })
}
