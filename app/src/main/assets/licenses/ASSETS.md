# 素材、来源和授权

Curtayn 图标由 ImageGen 根据 Nikon FM2 顶板实拍重绘，取局部控制区，调整光线、背景和感光度窗显示。参考照片作者为 Pciarl，图标按相同许可提供。 [实拍原图](https://commons.wikimedia.org/wiki/File:Fm2_top.jpg) · [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/)

逐卷实拍的署名、许可、源链接和所用 LUT 见 [胶卷目录](../films/catalog.tsv)。归档图缩放为 WebP。声音原作和处理方式见 [机械音效](MECHANICS.md)。

项目原创代码的 [MIT 许可](curtayn-MIT.txt) 与第三方 [Apache 2.0 许可文本](Apache-2.0.txt) 随 APK 提供。胶卷目录所列的许可版本可从原图页面跳转。 [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) · [CC BY-SA 3.0 AT](https://creativecommons.org/licenses/by-sa/3.0/at/) · [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) · [CC0](https://creativecommons.org/publicdomain/zero/1.0/)

## 首发四卷

抽屉底图 [film-atlas.png](../materials/film-atlas.png) 由 ImageGen 参考四张原照重绘并排成 2×2。直立 135 卷壳采用统一角度、尺度、软光和暖灰底色。包装细节以详情里的原始实拍为准。

| 位置 / 胶卷 | 实拍与署名 | 原图及该格衍生渲染授权 |
| --- | --- | --- |
| 左上 / Ektar 100 | [Kodak Ektar 100 135 film cartridge (01)](https://commons.wikimedia.org/wiki/File:Kodak_Ektar_100_135_film_cartridge_%2801%29.jpg)，El Grafo | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) |
| 右上 / Kodachrome 64 | [Kodachrome 64 - Film for colour slides](https://commons.wikimedia.org/wiki/File:Kodachrome_64_-_Film_for_colour_slides.jpg)，Dnalor_01 摄影，Ubcule 修图 | [CC BY-SA 3.0 AT](https://creativecommons.org/licenses/by-sa/3.0/at/) |
| 左下 / Delta 100 | [Ilford Delta 100 Professional 135 film cartridge 01](https://commons.wikimedia.org/wiki/File:Ilford_Delta_100_Professional_135_film_cartridge_01.jpg)，El Grafo | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) |
| 右下 / Delta 3200 | [Ilford Delta 3200 Professional 135 film cartridge 01](https://commons.wikimedia.org/wiki/File:Ilford_Delta_3200_Professional_135_film_cartridge_01.jpg)，El Grafo | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) |

## 色彩和机身

- [YahiaAngelo/Film-Luts @ af957b6](https://github.com/YahiaAngelo/Film-Luts/tree/af957b631a304e6be94778b96cb3395de3438e9f) 的 .cube 文件按应用胶卷编号命名。仓库 MIT 声明见 [film-luts-MIT.txt](film-luts-MIT.txt)。上游参考 [Pat David 的胶片模拟工作](https://patdavid.net/topics/film-emulation-presets/)及 [HaldCLUT 合集](https://github.com/NatronGitHub/clut)适用的 [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)（合集另署名 Pavlov Dmitry、Michael Ezra）。感谢 [G’MIC](https://gmic.eu/color_presets/negative_color_sample_1.html) 的整理与转换。
- 机身蒙皮采用独立生成的纹理。快门、拨杆与拨盘的外观和行程为交互模拟。


## 通用胶卷与日期戳

缺少对应图片的预设使用内置 ImageGen 生成的无品牌透明 135 卷壳，按预设键稳定随机换色。已有真实素材优先。日期戳采用原创晕染点阵，原厂资料仅作参考，详见 DATEBACK-REFERENCES.md；生成记录见 tools/default-film-generation.json。


## M/A 过片模式选择件

按用户参考照片，用内置 ImageGen 重绘为透明黑色金属拨片。轴孔内 A/M 文字和两种状态位置由程序绘制。素材位于 app/src/main/res/drawable-nodpi/advance_mode_selector.png；提示记录 tools/advance-selector-generation.json。
