# CUBE 导入与拍摄辅助

读取依次识别 UTF-8、带 BOM 或无 BOM 的 UTF-16LE/BE，必要时尝试 GB18030 与 Windows-1252。数表支持 Adobe / Resolve 常见 3D（2–128 阶）、1D（2–65536 点）、1D shaper + 3D、DOMAIN_MIN/MAX 和独立的 LUT_1D_INPUT_RANGE / LUT_3D_INPUT_RANGE。大小写、空白、逗号／分号分隔和常见小数逗号可自动归一；没有尺寸头时，仅在 RGB 行数恰好对应完整 2–65 阶 3D 网格时推断。

常规单位范围 3D 保留原网格；1D、组合 LUT、特殊输入范围和大于 65 阶的网格会在导入时按手机 0–1 输入预编译到 65³ RGB8。shaper 先于 3D 执行，中间值保留浮点，最后输出才裁切。DOMAIN 与 Resolve 范围冲突、未知指令、缺行、重复声明和无穷／非数字值仍会报错。输入文件继续受原有每个 24 MiB 的读取上限约束，较大的 128 阶文本可能超过限制。

这些是文件格式兼容，不会自动把未知 Log / HDR 输入变成手机原生颜色。已核对的 Phantom 手机近似适配保持原规则。参考 [Colour 开发者的 Resolve Cube 读取实现与原始格式出处](https://github.com/colour-science/colour/blob/develop/colour/io/luts/resolve_cube.py)；实现为本项目独立编写。

只允许删除已导入的 CUBE，内置预设和适配资产受保护；删除操作只移除应用内部副本，不操作手机中的源文件。删除当前预设时返回可用预设，并清理相关保存的选择；同一文件可再次导入。删除后到新预览生效之间的旧渲染请求使用安全默认色彩。

胶片控制区使用黑色金属拨片式 M/A 切换件。Duo.6 起默认 A 自动过片，装卷即可准备拍摄，成功保存一张后再准备下一张；没有连拍循环，失败不增加帧数。切到 M 必须手拨后才能按快门，每张成功拍摄后重新手拨；从 A 切回 M 也要求手拨。首次更新迁移为 A，之后的选择在重启后保留。Duo 的即显和 SD 路线沿用直接拍摄流程。切换件按用户参考使用内置 ImageGen 重绘，透明素材及提示记录见 tools/advance-selector-generation.json。

取景窗左下可开关水平辅助，优先读取重力传感器，没有时用加速度计平滑估计。白线跟随重力方向，横／竖拍接近水平（±1°）时变为绿色；平放或无有效传感器数据时不显示已水平。辅助线只用于取景，不写入照片。开关会保存，离开前台会停止传感器监听。传感器坐标参考 [Android 开发者文档](https://developer.android.com/develop/sensors-and-location/sensors/sensors_position)。
