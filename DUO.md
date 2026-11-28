# Curtayn Duo 0.4.0-duo.6

基于 `v0.3.9` 的独立试用分支。包名为 `com.filmritual.camera.duo`，应用名称为 Curtayn Duo。安装不会覆盖原版，也不会自动读取原版私有数据。

## 拍摄流程

进入页先选记录介质，再选相机：

- 胶片：保留原版八套机械机身参考。默认 A 自动过片，装卷即可拍摄；切到 M 后必须手拨再按快门，每次成功拍摄后重新手拨。原有 48 个胶卷条目按介质分开显示；已有胶卷图片、参考照片与署名继续使用。
- 拍立得：选择 instax mini 90、SQUARE SQ6、WIDE 300、SX-70 或 OneStep 600。上方按真实相纸开口比例取景，下方点击机身快门直接拍摄，可独立选色彩；成功保存后出片槽显示缩略图。成片按相纸画幅居中裁切，保持图像比例，不拉伸，不消耗一份额外全尺寸位图。
- SD 卡：按品牌选择 12 项机型／系列参考界面，再选色彩模式，直接拍摄。包含 RICOH GR II、GR III、GR IV、GR Digital 系列，Canon EOS 5D Mark II、PowerShot G12，Leica M9、M (Typ 240)，FUJIFILM X100VI、Epson R-D1、Contax N Digital 和哈苏中画幅风格。风格强度与附加颗粒独立调节，默认不附加胶片颗粒。

GR Digital 文件未注明具体代际，哈苏文件未注明具体型号，分别以系列和风格入口呈现；哈苏控制区采用 X2D 参考，不能据此认定 LUT 来自 X2D。完全相同的 GR II／GR III HiBW 只保存一份数表，同时关联两款机型。

胶片选择按产品品牌归并，GLOAM 只显示在版本来源，不作为品牌分类。例：Kodak → Gold 200 → 原有预设、GLOAM +1、cold 等版本；Portra 的作者配方也并入相应胶卷。250D／5207、500T／5219、50D／5203 分开显示，5205 不会误并入 5207。C100 与 XT400 复用已有富士素材。Duo.3 根据用户确认，将 PR400L 更名为 Pro400L、归入 Fujifilm，原版、cold 与 warm 保留为三个版本；旧名称作为识别别名继续兼容，预设键、原始文件路径与数表保持不变。

拍摄页顶部“介质”返回选择页。正在保存时禁止换介质、机型与镜头；胶片帧数不因切换到数码而清空。按快门时冻结 LUT、强度、颗粒和日期戳配方，使用同一配方生成成片。

照片保存在系统相册 `Pictures/Curtayn Duo`。真实设备的 EXIF 厂商、型号、ISO、焦距等保持原相机数据；参考机型和 LUT 记录在处理说明中，不伪装为真实相机硬件。

## 本地 LUT

本版保留整套个人 CUBE 包：318 个源文件按完整文件 SHA-256 去重为 312 个预设，胶片／电影风格 162 个、数码风格 147 个、即显风格 3 个。Duo.6 另外添加 10 个有来源与许可记录的开放即显风格，总计 322 个。安装后可离线选用，无须导入外部 ZIP。15 个未适配的 Log 或技术转换条目暂不能启用，点击会解释原因；其余 307 个可作为风格试拍。其中 10 个 Phantom/ARRI 创意风格使用已有的手机 SDR 近似适配。

胶卷或色彩模式选择区的 `+ CUBE / ZIP` 可多选文件，也可选择“导入文件夹”。数据复制到分支版自己的私有库，之后移动原下载文件不影响使用。卸载会清除私有库，请保留原始 CUBE。

导入会检查扩展名、3D 阶数、行数、数值与 DOMAIN；支持 3D、1D、1D+3D 及范围归一，完整能力与限制见 CUBE-COMPATIBILITY.md。使用完整文件哈希识别重复，并依据已盘点的 318 个文件索引、头标签与名称初分介质。无法判断时沿用当前介质。已识别的同系列冷暖、作者与历史版本在卡片内选择；单个文件损坏不会阻止其他普通文件导入。

明确声明未适配 Log、Linear、HLG/PQ 等输入的文件可入库，点击显示输入说明。Cinelike D2、Portrait、L.MONO 等 SDR 照片风格可在手机上试用，保留输入差异说明。旧私有索引中误禁用的普通照片风格会自动重新判断，重新导入同一文件也会刷新输入说明和头标签。输入未知的预设标注为试拍；松下 Standard 也不等于手机原生颜色输出。

当前颜色管线为 SDR / 8 位 3D LUT 纹理；超出 0–1 的输出会被裁切。文件格式通过检查不代表已经校色，需在目标手机上检查肤色、灰阶和高光。

导入限制为每条目 24 MiB、总解压量 512 MiB；对 ZIP 内跳过的条目也计量，超限立即中断。条目写入使用哈希文件名，ZIP 中的原路径不会被解压到文件系统。已完成的导入会保留。

LUT 按需读取，CPU 缓存最多 8 个，GPU 纹理最多 6 个。换色彩不重新绑定相机。原有测光仍从未加 LUT 的相机画面取样。

全部数表预编译为当前 SDR / RGB8 管线使用的二进制格式，合计 33,558,330 字节；不会在启动时解析全部 CUBE。13 个 Duo.1 预装键保持不变。已导入且同介质的相同文件升级后指向内置条目，隐藏重复卡片，原私有文件与索引保留；不同介质的导入保持原分类。帧数、过片状态与 ISO 继续按原设置恢复。

## 预装内容与素材

个人试用包预装全部 312 个去重后的本地预设。具体源文件及重复路径、SHA-256、预编译数表哈希、版本、来源文件夹、介质、机型关联和输入说明记录在 `app/src/main/assets/duo/looks.json`。`tools/prepare_duo_luts.py` 可用原始目录及盘点的 `classified-inventory.json` 重新生成，依赖 NumPy；不会修改原始 CUBE。

上述第三方预设的原目录名称与“逆向”等描述没有经过来源身份或再分发授权核验，因此本分支与安装包仅作用户个人本地试用，本次没有上传到 GitHub。富士色彩未绑定某款真实机型；X100VI 仅为界面参考。

13 张机身控制区、SD 卡图片与四张胶片包装参考图使用内置 ImageGen 生成，位于 `app/src/main/assets/duo/`。按钮为真实 Compose 触区，控制区文字由程序绘制。原有真实胶卷参考和可用的重绘缩略图优先复用。新增 50D、250D、500T 按 Kodak 真实电影片罐重绘，LomoChrome Color ’92 按原版金色 35mm 卷壳重绘；它们是包装参考，不能作为 LUT 校色认证。没有对应图片的预设使用无品牌通用 135 卷壳，颜色按预设键稳定随机；已有真实素材优先。新增透明卷壳由内置 ImageGen 生成，程序只做运行时换色。

新增数码与即显快门声使用代码合成，不是真机录音；胶片原录音与原图继续遵循 [ASSETS.md](ASSETS.md) 中的许可和署名。

## 构建

需要 JDK 17、Android SDK 36、Build Tools 35.0.0。设置 `JAVA_HOME` 与 `ANDROID_HOME` 后运行：

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

UI 本地测试使用 Robolectric SDK 35，第一次运行需要下载测试运行库；它不验证真实相机、GPU 预览、测光或厂商镜头行为。真实拍摄需要在小米等目标手机上验收。

发布 APK 使用独立 Duo 签名，密钥不放进仓库。后续更新应继续使用同一包名与签名，以保留分支版私有导入库。

## Duo.4：机型默认、手机输入与日期戳

选择数码机型时默认载入对应推荐 CUBE：GR II 正片、GR III 负片、GR IV CinemaGreen、GR Digital Positive、G12 Natural、M9/M240/R-D1/Contax N/5D II 标准、X100VI Classic Chrome、哈苏 HNCS。每台机型记住上次选择。色彩选择分“机型推荐 / 全部 CUBE / 我的导入”；全部列表允许跨机型以及胶片、即显色彩选择，SD 路线只改变色彩，不添加即显相纸边框。

10 个 Phantom 创意 LUT 的原始文件针对 Panasonic V-Log/V-Gamut，不是 ARRI 原生输入。新增 tools/adapt_phantom_luts.py 将手机 sRGB 解码为线性 BT.709，再变换至 V-Gamut/V-Log 后采样原 LUT，预编译为 65³ RGB8；原始 312 份数表、13 个旧 ID 和文件哈希均保留。不能逆转手机已经做过的 HDR、局部色调映射或白平衡，因此明确标注“手机 SDR 近似适配”，不是相机色彩认证。技术性 Pre-LUT 不作创意风格开放。转换公式参照 [Panasonic 官方 V-Log/V-Gamut 文档](https://pro-av.panasonic.net/en/cinema_camera_varicam_eva/support/pdf/VARICAM_V-Log_V-Gamut.pdf) 与 [W3C sRGB 转换](https://www.w3.org/TR/css-color-4/#color-conversion-code)。

日期改为晕染点阵，增加 Leica Mini 参考。位置和竖拍旋转保持原来的固定胶片坐标。详见 [日期背参考](DATEBACK-REFERENCES.md)，应用 Info 中也可打开原厂文档。通用卷壳透明 PNG 位于 app/src/main/res/drawable-nodpi/default_film_shell.png，生成提示记录在 tools/default-film-generation.json。


## Duo.5

新增多格式 CUBE 兼容、删除自定义 CUBE、用户参考重绘的 M/A 过片模式切换件，以及可关闭的重力水平线。详见 [导入与辅助说明](CUBE-COMPATIBILITY.md)。

## Duo.6：即显机身、相纸和柔光日期

五款即显机身均用内置 ImageGen 参照实机重绘透明素材，提示与修正记录见 [生成记录](tools/instant-camera-generation.json)。机身保持原比例，实际快门触区覆盖参考机身的快门；SX-70 为无内置闪光灯的折叠款。相纸尺寸参考 Fuji 与 Polaroid 官方资料，四种画幅分别计算纸张和开口。原生 Canvas 绘制纸面细纹、树脂微光与开口边缘，预览与成片共用同一布局；成片保留传感器裁切区域的像素密度，不做非等比缩放。横拍时整体相纸随设备方向旋转。

SX-70 默认 PX-70，OneStep 600 默认 PX-680；三款 Fuji 保留个人库已有 Instax 风格，每款记忆上次选用色彩。新增 PX-70 / PX-680 各三种冷暖版本、Time Zero Expired、FP-100C、FP-3000B 和 669，共十个开放风格。FP 系列明确标为撕拉片风格，不能当作现代 instax 校色结果。GitHub 调研、许可与尺寸出处见 [即显调研](INSTANT-RESEARCH.md)。

参考用户样片新增“柔光点阵”，日期为 `yy MM dd`，可加时间。点阵宽度、淡金色曝光、颗粒覆盖和光晕同时用于预览与 JPEG；不使用系统数字字体。原日期戳已开启的用户首次升级时切到样片风格，原来关闭的保持关闭，随后可自由选回其他日期背。

本次首次升级默认启用 A，后续手动选择会保留。M 必须真实手拨才能触发快门，A→M 也要求重新手拨；保存失败允许重拍，不增加帧数。CUBE 衍生版本只同步此过片逻辑与日期渲染，不添加 Duo 的介质入口。
