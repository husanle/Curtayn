# Duo.6 即显参考与 GitHub 调研

核对日期：2026-11-28。下列是用途判断，不把同名预设当作实际相纸校准。

| 项目 | 内容与许可 | 本次处理 |
| --- | --- | --- |
| [YahiaAngelo/Film-Luts](https://github.com/YahiaAngelo/Film-Luts/tree/af957b631a304e6be94778b96cb3395de3438e9f) | 现成 13³ CUBE，含 PX-70、PX-680、Time Zero、FP 和 669。转换仓库 MIT，G’MIC/Pat David 上游色彩保留 CC BY-SA 4.0 来源 | 内置 10 项；保留原 CUBE、固定提交、文件哈希、许可和 RGB8 编译变更说明 |
| [Shanmus4/Polaroid](https://github.com/Shanmus4/Polaroid) | 网页相机界面、CSS 色彩效果；树中未见独立 LICENSE 文件 | 仅参考交互，没有复制界面代码或素材 |
| [openSX70](https://github.com/openSX70/openSX70-PCB) | SX-70 硬件改造、PCB 与固件，CC BY-NC 4.0 | 属于真实相机硬件，并非 Android 界面包；未复制 |
| [Polaroid_LUTProfile-Unity](https://github.com/Josephy5/Polaroid_LUTProfile-Unity) | Unity URP 配置，GPL-3.0 | 不是可直接导入的 CUBE，未合入 |
| [polaroid-lab-print-corrector](https://github.com/Kunkles/polaroid-lab-print-corrector) | MIT，Polaroid Lab 打印反向补偿，可输出 CUBE | 用于补偿打印误差，不能直接作为正向即显滤镜，未合入 |
| [rawtherapee-film-looks](https://github.com/cschmertz/rawtherapee-film-looks) | HaldCLUT / RawTherapee 流程，包含即显风格 | 与 G’MIC 部分重叠，不是独立的新机型校准，本次未复制 |
| [spektrafilm](https://github.com/andreavolpato/spektrafilm) | 光谱风格生成器；代码 GPL-3.0，作者的预设与生成 LUT 按单独 SPEKTRAFILM_LICENSE 采用 CC BY-SA 4.0 | 可研究后续自制 LUT，本次未安装或复制；当前源文件未找到 Instax 配方 |
| [slaycamera/luts](https://github.com/slaycamera/luts) | CC BY 4.0，一般创意 CUBE | 可自行导入尝试，并非特定即显相纸；未内置 |

这次没有找到来源清楚、针对现代 instax mini / SQUARE / WIDE 实测校准的开放 CUBE。Fuji 机身继续默认已有个人 Instax 风格，开放 FP-100C / FP-3000B 明确标成撕拉片风格。Pat David 也说明这些预设属于创意近似，见 [作者介绍](https://patdavid.net/2013/08/film-emulation-presets-in-gmic-gimp/)、[后续说明](https://patdavid.net/2015/03/film-emulation-in-rawtherapee/) 与 [G’MIC 即显预设](https://www.gmic.eu/color_presets/instant_consumer_sample_5.html)。

## 实机与纸张

五款参考：Fujifilm instax mini 90、instax SQUARE SQ6、instax WIDE 300、Polaroid SX-70、Polaroid OneStep 600。选机卡片的机身图独立重绘，Duo.8 拍摄页按用户确认的方向使用局部机械面板，保留有辨识度的材质、快门与色彩拨盘，重新映射应用功能；不是原厂控制固件。生成提示与最终文件位置见 tools/instant-controls-generation.json。取景不显示相纸边，成片的纸纹、条纹和小字是本项目设计。SX-70 无内置闪光灯，见 [Polaroid 支持](https://support.polaroid.com/hc/en-us/articles/115012463268-Polaroid-SX-70-series-cameras)。

| 画幅 | 纸张宽 × 高，mm | 成像宽 × 高，mm |
| --- | --- | --- |
| instax mini | 54 × 86 | 46 × 62 |
| instax SQUARE | 72 × 86 | 62 × 62 |
| instax WIDE | 108 × 86 | 99 × 62 |
| Polaroid 600 / SX-70 | 88.47 × 107.52 | 76.80 × 78.94 |

尺寸出处：[Fuji 相纸规格](https://instax.jp/item/film/)；[Polaroid 相片尺寸](https://support.polaroid.com/hc/en-us/articles/115012363647-What-are-Polaroid-photo-dimensions)。左右边和上沿布局按比例参考，纸面质感由本项目程序绘制，未声称微观扫描复刻。成片按开口居中裁切，不非等比缩放；设备方向旋转整张纸。

## 资源与可复现处理

- `app/src/main/assets/duo/instant-open/cubes/`：上游原始 CUBE；`looks.json` 记录源地址、固定提交、原始与二进制 SHA-256。
- `tools/prepare_instant_luts.py`：读取保留的 CUBE，按现有 SDR RGB8 数表编译，不提高原始 13³ 精度。
- `app/src/main/assets/duo/instant-open/NOTICE.md`、MIT.txt、CC-BY-SA-4.0.txt：署名、许可与修改说明。
- `tools/instant-camera-generation.json`：内置 ImageGen 的五个提示、参考路径和 SX-70 纠错记录；相机素材保存于应用的 `duo/instant-cameras/`。
- `app/build/instant-ui/`：Robolectric 原生 Compose 界面和四种纸张渲染检查。测试相机画面是替代视图，不验证真实传感器、GLES 或设备出片方向。
