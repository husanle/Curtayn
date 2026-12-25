package com.filmritual.camera

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
internal fun DevelopControls(app: MainActivity) {
    var open by remember { mutableStateOf(false) }
    val zh = app.uiLanguage == UiLanguage.ZH
    Column(Modifier.fillMaxWidth().padding(vertical=8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
            FilmText(if (zh) "冲洗与颗粒" else "Film lab", Modifier.weight(1f), color=paper, fontSize=15.sp)
            val label = when {
                open -> if (zh) "收起" else "Close"
                app.lab.automatic -> if (zh) "随机组合" else "Mix"
                app.lab.active -> if (zh) "已开启" else "Active"
                else -> if (zh) "调节" else "Edit"
            }
            Control(label + if (open) " ▴" else " ▾", { open = !open }, selected=app.lab.active)
        }
        if (open) LabPanel(app.uiLanguage, app.lab, app.frameSeed, app::changeLab,
            app.currentRender().grainAmount, app::adjustLabGrain, app.labGrainLimit)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LabPanel(language: UiLanguage, lab: LabFinish, frame: Int, change: (LabFinish) -> Unit,
                      grain: Float, setGrain: (Float) -> Unit, grainLimit: Float = 2f, movie: Boolean = false) {
    val zh = language == UiLanguage.ZH
    fun t(c: String, e: String) = if (zh) c else e
    fun LabFault.title() = t(this.zh, en)
    var grainTab by remember { mutableStateOf(false) }
    var focus by remember { mutableStateOf(lab.manual.keys.firstOrNull() ?: LabFault.LEAK) }
    val gap = Arrangement.spacedBy(5.dp)
    Column(Modifier.fillMaxWidth().padding(vertical=6.dp).testTag("film-lab"),verticalArrangement=gap) {
        FlowRow(horizontalArrangement=gap, verticalArrangement=gap) {
            Control(t("冲洗缺陷","Defects"), { grainTab = false }, !grainTab)
            Control(t("颗粒","Grain"), { grainTab = true }, grainTab)
            Control(if (lab.fixed != null) t("已锁定","Locked") else if (movie) t("每段随机","Per clip") else t("逐张随机","Per shot"),
                { change(lab.copy(fixed = if (lab.fixed == null) frame else null)) }, lab.fixed != null)
        }
        if (grainTab) {
            LabSlider(t("颗粒强度","Amount"), (grain*100).roundToInt(), 0f..(grainLimit*100f)) { setGrain(it*.01f) }
            if (grain == 0f) {
                FilmText(t("调高强度后可见颗粒","Raise the amount to see grain."), color=brass, fontSize=12.sp)
            }
            LabSlider(t("颗粒粗细","Grain size"), lab.grainSize, 50f..200f) { change(lab.copy(grainSize=it)) }
            FlowRow(horizontalArrangement=gap, verticalArrangement=gap) {
                Control(t("换一组颗粒","New grain"), { change(lab.reshuffleGrain()) }, enabled=grain > 0f)
                Control(t("标准粗细","Standard"), { change(lab.copy(grainSize=100)) }, lab.grainSize==100)
            }
        } else {
            FlowRow(horizontalArrangement=gap, verticalArrangement=gap) {
                Control(t("无缺陷","Off"), { change(lab.clear()) }, !lab.automatic && lab.manual.isEmpty())
                Control(t("随机组合","Mix"), { change(lab.copy(automatic=true).reroll()) }, lab.automatic)
                Control(t("换一组","Shuffle"), { change(lab.reroll()) }, enabled=lab.active)
            }
            if (lab.automatic) {
                FilmText(lab.chosen(frame).joinToString("  ·  ") { it.title() }, color=brass, fontSize=14.sp)
                LabSlider(t("组合强度","Intensity"), lab.intensity) { change(lab.copy(intensity=it)) }
            }
            FilmText(t("手选可叠加，点已选项可调节","Select effects to layer or adjust"), color=paper, fontSize=12.sp)
            FlowRow(horizontalArrangement=gap, verticalArrangement=gap) {
                LabFault.entries.forEach { fault ->
                    val enabled = !lab.automatic && fault in lab.manual
                    Control(fault.title(), {
                        focus = fault
                        change(lab.update(fault, lab.manual[fault] ?: LabSetting()))
                    }, selected=enabled)
                }
            }
            val item = lab.manual[focus]
            if (!lab.automatic && item != null) {
                fun edit(s: LabSetting) = change(lab.update(focus,s))
                LabSlider(focus.title(),item.amount) { edit(item.copy(amount=it)) }
                if (focus == LabFault.LEAK) {
                    FlowRow(horizontalArrangement=gap, verticalArrangement=gap) {
                        val titles = if (zh) listOf("随机形态","边缘光晕","片角亮斑","侧边光带")
                            else listOf("Any shape","Glow","Corner","Band")
                        LabLeak.entries.forEach { shape ->
                            Control(titles[shape.ordinal], { change(lab.copy(leak=shape)) }, lab.leak==shape)
                        }
                    }
                }
                FlowRow(horizontalArrangement=gap, verticalArrangement=gap) {
                    val sides=if (zh) listOf("随机位置","左","右","上","下") else listOf("Any edge","L","R","Top","Bottom")
                    LabSide.entries.forEach { side ->
                        Control(sides[side.ordinal], { edit(item.copy(side=side)) }, item.side==side)
                    }
                }
                FlowRow(horizontalArrangement=gap, verticalArrangement=gap) {
                    val counts=if (zh) listOf("随机数量","单处","多处") else listOf("Any count","One","Several")
                    LabCount.entries.forEach { count ->
                        Control(counts[count.ordinal], { edit(item.copy(count=count)) }, item.count==count)
                    }
                }
                FlowRow(horizontalArrangement=gap, verticalArrangement=gap) {
                    Control(t("仅换此项","Shuffle this"), { edit(item.copy(salt=LabFinish.freshSeed())) })
                    Control(t("移除此项","Remove"), {
                        val next = lab.manual - focus
                        focus = next.keys.firstOrNull() ?: LabFault.LEAK
                        change(lab.copy(manual=next))
                    })
                }
            }
        }
        FilmText(if (movie) t("同一段视频保持同一组缺陷。锁定后可沿用这组纹理。","Defects stay stable throughout the clip. Lock to reuse this pattern.")
            else if (lab.fixed == null) t("每张独立随机，点「逐张随机」锁定本次。","Tap Per shot to keep this pattern.")
            else t("后续照片沿用本次纹理，点「已锁定」恢复随机。","Tap Locked to resume per-shot variation."),
            color=paper,fontSize=12.sp)
    }
}

@Composable
private fun LabSlider(label: String, value: Int, range: ClosedFloatingPointRange<Float> = 0f..100f,
                      update: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        FilmText(label, color=paper, fontSize=13.sp)
        Slider(value.toFloat(), { update(it.roundToInt()) }, Modifier.weight(1f).padding(horizontal=5.dp), valueRange=range)
        FilmText(value.toString()+"%", color=brass,fontSize=12.sp)
    }
}
