# 素材来源与署名

## Duo 个人分支补充

Duo.11 的彩色 SD 与 SD＋CF 叠卡图使用内置 ImageGen 独立生成，纸质标签采用应用自己的 CURTAYN 名称。透明 PNG 位于 `app/src/main/assets/duo/sd-card-color.png` 和 `sd-cf-stack.png`，提示和保存路径见 [digital-media-generation.json](tools/digital-media-generation.json)。叠卡图用于数码介质入口，单卡用于机型选择页。

Duo.8 的五张局部机械面板使用内置 ImageGen 参照实机重绘，不复制原厂产品照片到应用。布局按快门、色彩环与应用设置重新适配，不是全功能原机复刻。文件位于 `app/src/main/assets/duo/instant-controls/`，提示、参考路径和输出路径记录在 [instant-controls-generation.json](tools/instant-controls-generation.json)。相纸的细条纹、色块和 CURTAYN 小字由本项目代码绘制。

Duo.6 增加五款即显机身的透明重绘图，使用内置 ImageGen 生成，完整提示与 SX-70 无内置闪光灯修正记录见 [instant-camera-generation.json](tools/instant-camera-generation.json)。新增十个开放即显风格单独保存在 `duo/instant-open`，保留 Pat David / G’MIC 的 CC BY-SA 4.0 来源、YahiaAngelo 的 MIT 转换声明及原 CUBE。RGB8 编译的修改与完整许可随包保留，见 [NOTICE](app/src/main/assets/duo/instant-open/NOTICE.md) 和 [即显调研](INSTANT-RESEARCH.md)。其他个人 LUT 的来源状态不受此开放小包影响。

此分支沿用原有胶卷真实参考与可用的重绘缩略图。新增的 GR III、M9、EOS 5D II、X100VI 和即显控制区，以及 SD 卡图片，由 ImageGen 独立生成；它们是参考外观，不是官方产品界面。新增快门声音由代码合成，不是真机录音。

`app/src/main/assets/duo/looks.json` 记录了 312 个去重后的用户本地 LUT、文件哈希、原路径、版本与输入说明。这些预设的来源身份及再分发授权未核验，当前分支和安装包仅供用户本地个人试用，未向 GitHub 发布。其他素材的原许可与署名仍按下文保留。

Duo.2 增加 GR II、GR IV、GR Digital 系列、G12、M240、R-D1、Contax N Digital 及哈苏中画幅风格控制区，均为内置 ImageGen 生成的独立参考外观。哈苏 LUT 未注明型号，控制区以 X2D 为参考。胶片新增四张同样由内置 ImageGen 重绘的包装参考图：[Kodak 50D](https://www.kodak.com/en/motion/product/camera-films/50d-5203-7203/)、[250D](https://www.kodak.com/en/motion/product/camera-films/250d-5207-7207/)、[500T](https://www.kodak.com/en/motion/product/camera-films/500t-5219-7219/) 与 [LomoChrome Color ’92](https://shop.lomography.com/us/lomochrome-color-92-35-mm-iso-400)。电影卷采用片罐参考，未伪造原厂 135 分装卷壳。

## 胶卷、照片和重绘

选卷资料按品牌、型号、版次和片幅核对。照片以 Wikimedia Commons 的有许可文件为主，型号与片幅同时参考厂商资料。应用里的「实拍与来源」展示对应的照片、署名和出处。选卷缩略图采用 ImageGen 统一角度、光线和背景。实拍图通常调整尺寸、裁取相应胶卷或转换为 WebP。 [逐卷来源与许可](app/src/main/assets/films/catalog.tsv) · [首发四卷和图标](app/src/main/assets/licenses/ASSETS.md) · [Foma 官方目录](https://www.foma.cz/en/catalogue-bw-film-324)

同一胶卷的不同包装和不同颜色预设会分别对照。富士 Provia 100F 可用 `RDP III` 核对 135 版本，Foma 100 Classic 使用厂商资料。Kodak Pro Image 100 的原照来自 Jakob Owens，保留 Commons 的授权记录。 [Kodak Pro Image 原照与许可](https://commons.wikimedia.org/wiki/File:Pro_Image_%28Unsplash%29.jpg)

## 色彩与颗粒

### 通用胶卷与日期戳

没有对应产品图片的预设使用内置 ImageGen 生成的无品牌透明 135 卷壳，运行时按预设键稳定随机换色；不作为真实商品包装。素材和提示记录见 [default-film-generation.json](tools/default-film-generation.json)。日期戳采用原创晕染点阵，原厂日期背资料仅作参考，见 [DATEBACK-REFERENCES.md](DATEBACK-REFERENCES.md)。

24 个 `.cube` 来自 YahiaAngelo/Film-Luts 固定版本 `af957b6`。随包按 Curtayn 胶卷键命名，TSV 的 `upstream` 列记录上游路径。保留 Yahia 的 MIT 版权说明，同时保留 G’MIC、Pat David 等人的 HaldCLUT 来源及适用的 CC BY-SA 4.0。其余 24 款标为自制近似。 [固定版本](https://github.com/YahiaAngelo/Film-Luts/tree/af957b631a304e6be94778b96cb3395de3438e9f) · [Film-Luts MIT](app/src/main/assets/licenses/film-luts-MIT.txt) · [G’MIC](https://gmic.eu/color_presets/negative_color_sample_1.html) · [Pat David](https://patdavid.net/topics/film-emulation-presets/) · [HaldCLUT](https://github.com/NatronGitHub/clut) · [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)

颗粒使用 Curtayn 自己的 GLES 实现。分开控制强度与尺寸，主要作用在中间调，参考 darktable。输出短边参与颗粒尺寸计算，参考 Newson 等人的跨分辨率渲染思路。grainifier 的实拍扫描示例用于观察颗粒。 [darktable](https://github.com/darktable-org/darktable/blob/master/src/iop/grain.c) · [Newson 等人的实现](https://github.com/alasdairnewson/film_grain_rendering) · [grainifier](https://github.com/grainifier/grainifier)

## 机身、图标和声音

以原机顶板照片和说明书核对快门、拨杆、转轴与拨盘的位置。ImageGen 重绘主要部件，改动视角、光线、透明背景和构图。照片作者和对应许可列在随包署名表。启动图标采用 Pciarl 的 Nikon FM2 顶板参考，按 CC BY-SA 3.0 分发。胶皮、拉丝和漆面纹理采用独立生成的素材。 [部件与声音署名](app/src/main/assets/licenses/MECHANICS.md) · [FM2 顶板原照](https://commons.wikimedia.org/wiki/File:Fm2_top.jpg) · [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/)

声音来自 Freesound 的有许可相机录音，所用片段经过裁切、重采样、响度校准和淡入淡出。部分机型的快门以及拨盘卡点由代码合成。徕卡风格使用 M3 的公开录音作旁轴参考。 [录音原作者及许可](app/src/main/assets/licenses/MECHANICS.md#快门过片和感光度拨盘素材)

## 35mm 片边

- 富士的 `RDP III`、`RVP 100`、`RA`、`S-200`、`S-400`、`REALA`、`400PR` 与 `100 ACROS` 取自厂商产品资料。补充核对 Velvia 50、Provia 400X 和日本版 PN400N。 [富士资料总表](https://asset.fujifilm.com/www/us/files/2020-03/d52487c5c6f84e7f935c299491c5c1ff/ProfessionalFilmDataGuide.pdf) · [Velvia 50](https://asset.fujifilm.com/www/jp/files/2024-04/7d7888aab11c548b2acd50f0fee9e504/datasheet_velvia50_01.pdf) · [Provia 400X](https://www.fujifilm.com.hk/products/professional_films/pdf/provia_400x_datasheet.pdf) · [PN400N 包装](https://commons.wikimedia.org/wiki/File:FUJIFILM_PN400N_Pkg.JPG)
- 柯达 `400TX`、`TP` 与 `P3200TMZ` 核对 Kodak Professional Catalog L-9。彩色 `KR`、`KL`、`EB`、`GB` 查 F-507。历史版 `C`、`CX` 核对包装实拍。 [Kodak L-9](https://filmcolors.org/wp-content/uploads/2025/11/2003KodakProfessionalCatalog_L9.pdf) · [Kodak F-507](https://125px.com/docs/unsorted/kodak/f507ckic.pdf) · [Kodacolor II](https://commons.wikimedia.org/wiki/File:Kodacolor_II_Film.jpg) · [Kodacolor-X](https://commons.wikimedia.org/wiki/File:Kodacolor-X_35mm_Film_Cassette_%26_Box.jpg)

型号代码保存在 TSV 的 `product_code` 列。边缘位置按应用的模拟扫描布局绘制，帧号由应用的装卷和拍摄计数生成。 [胶卷目录](app/src/main/assets/films/catalog.tsv)


## M/A 过片模式选择件

按用户提供的照片，用内置 ImageGen 重绘为透明黑色金属拨片。用于模式切换，轴孔内的 A/M 文字和两种位置由程序绘制。素材：app/src/main/res/drawable-nodpi/advance_mode_selector.png；提示记录：tools/advance-selector-generation.json。
