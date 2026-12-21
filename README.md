# Curtayn CUBE

**[下载 CUBE.24 APK](https://github.com/husanle/Curtayn/releases/download/v0.3.10-cube.24/Curtayn-CUBE-0.3.10-cube.24.apk)** · [SHA-256 校验文件](https://github.com/husanle/Curtayn/releases/download/v0.3.10-cube.24/Curtayn-CUBE-0.3.10-cube.24.apk.sha256) · [更新说明](https://github.com/husanle/Curtayn/releases/tag/v0.3.10-cube.24)

可在「设置 → 水印机型」自定义新照片 EXIF 中的品牌和型号，供水印工具读取。导入照片可单独设置。

**影像暗房**　从拍摄页选择「相册 → 导入照片」，也可以在相册里选中已有照片，点「影像暗房」。一次可处理 1～12 张，导出为 JPEG 副本，原照片保持不变。

点「换滤镜」可按片种、品牌或收藏筛选，用自己的照片预览各款滤镜。选好色彩后可以单独搭配 35mm 齿孔或四种规格的拍立得相纸。未知片种的齿孔边码默认采用 KODAK PORTRA 400，仅影响边框。

当前构建为 **Curtayn CUBE 0.3.10-cube.24**。声音总开关覆盖试听、快门、拨盘和过片，关闭时取消排队声音并停止正在播放的应用音效；保留元数据不完整但系统已公开的 RGB 镜头，并补充小米 13 Ultra 的光学参数匹配。[修复范围与设备限制](docs/SOUND-LENS-2026-12-05.md)。

[CUBE.11 Release 与 APK 下载](https://github.com/husanle/Curtayn/releases/tag/v0.3.10-cube.11) · [K80 独立兼容包 T2](https://github.com/husanle/Curtayn/releases/tag/v0.3.10-k80.2)。合入 Duo.13 同步的长焦等待超时、预览停帧恢复及镜头检测／报告功能，保留普通 CUBE 包名。Android 11 起可用；[限制与测试方法](CAMERA-COMPATIBILITY.md)。

本版加入哑黑金属质感的 CURTAYN / PHOTOS 字标相册按钮、音量键快门、滤镜收藏与排序、5207／5219／原有 M72，以及四镜头展开和最高 JPEG 请求。主流品牌的软件审查与真机限制见 [更新说明](docs/UPDATE-2026-12-04.md)。

当前分支 `feature/classic-cube-0.3.10` 是基于非 Duo 原版 `v0.3.9` 的 **Curtayn CUBE 0.3.10-cube.24**。保留原来的胶片取景、装卷、过片和 48 款胶卷，加入「选卷 → 导入 CUBE → 我的 CUBE」流程，支持多选文件、实时预览、强度与附加颗粒调节。

CUBE.12 在原机身控制面板内加入有凹刻数字、三分之一档刻度和固定指针的 −3～+3 曝光补偿拨盘，按相机实际支持范围生效，与测光结果相加。放大的机械拨盘避开过片杆完整行程；声音和振动沿用应用开关。相册改为应用内查看自己的照片，顶部依次为「设置」「关于」。较短屏幕可滚动控制区，取景比例保持不变。[拨盘与机型依据](app/src/main/assets/info/EXPOSURE-CONTROLS.txt)。

使用独立包名 `com.filmritual.camera.cube`，可与原版和 Duo 并存。照片保存到 `Pictures/Curtayn CUBE`。[使用与构建说明](CUBE.md)。下方下载链接仍为原版 0.3.9；本分支安装包见页面顶部的 CUBE.24 下载链接。

**[直接下载 APK · v0.3.9](https://github.com/husanle/Curtayn/releases/download/v0.3.9/Curtayn-0.3.9.apk)** · **[最新 Release](https://github.com/husanle/Curtayn/releases/latest)**

手机用户点击「直接下载 APK」即可获取安装包，支持 Android 11 及以上。也可进入 Release，在 **Assets** 中选择 `Curtayn-0.3.9.apk`；`Source code` 是源码压缩包。Release 同时提供 SHA-256 校验文件。

**先装一卷，拨一下，再按快门。**

Curtayn 是一款在设备端处理照片的 Android 胶片模拟相机。做这个项目，是想把按下快门前的那几秒留在手机上。看到卷壳、选定一卷，再听机械拨杆到位的那声咔哒，每个动作都能让人重新留意正在拍什么。

[素材与署名](ASSETS.md) · [开放源代码许可](NOTICE.md) · [隐私说明](PRIVACY.md)

## 有什么

- **48 款胶卷模拟。** 从富士、柯达、Fomapan、Ilford、Kentmere 等胶卷的壳或包装选卷，实时预览。24 款使用 Film-Luts，另外 24 款采用 Curtayn 自制的近似曲线。
- **机身、快门与过片联动。** 在 Leica M6、Nikon FM2／SP、Zeiss Ikon ZM、Canon P／AE-1、Pentax K1000 和 Agfa Optima Sensor 等参考风格间切换。右边拨杆有短拨累积、到位和回弹。快门、棘轮和 ISO 拨盘都有可试听的机械音效及振动。
- **颗粒可以转出来。** 拨 ASA/ISO 档位改变颗粒，细粒主要落在中间调。设备实拍的曝光参数继续写入 JPEG 的 EXIF。
- **片边也跟着胶卷走。** 成片可加 35mm 齿孔、胶卷名、已经核对的型号代码和帧号。画面完整保留在片边以内。
- **按手机公开能力拍摄。** 识别 35mm 等效焦段，优先请求该镜头可用的高分辨率 JPEG。桌面构建和单元测试可复现，副摄与高像素仍需按机型验证。

## 怎么拍

### 0.3.9 功能预览

- 取景窗右下角使用透明底的白色相机式测光符号，去掉绿色底和边框，轻点循环切换平均、中央权重、点测光、高光权重；模式名称短暂显示。点测光轻点画面选点。符号左侧显示相机返回的 EV，便于确认曝光正在响应。
- 点测光优先读取最近 700 毫秒内缓存的无滤镜画面，直接提交完整目标曝光补偿；没有新鲜缓存时请求下一帧取样。连续点选直接替换旧请求，不等待旧曝光完成；每次点选计算一次，之后保持该补偿，重新构图后再点选。去掉逐级加减 EV 和曝光变化后的反复追调。
- 测光从滤镜、颗粒和界面叠加之前的 32×32 相机画面取样，以全幅均值与选区亮度之比计算相对于相机基础曝光的绝对补偿。平均测光回到 0 EV；中央权重偏重中央；点测光参考点击的小区域；高光权重参考第 98 百分位亮部且只减曝。中央与高光模式持续检测场景，变化超过约半档且连续两次一致才更新，避免噪声引起抖动。相机基础自动曝光持续运行。无法使用曝光补偿时尝试硬件 AE 区域，核对相机返回的区域后才标记生效；两者都不可用时显示警告。均匀光照下，各种测光结果可能接近。
- 「设置 → 成片 → 时间戳」选择尼康、佳能或富士参考样式，可附加小时和分钟。日期背固定在胶片横幅右下，随照片整体旋转，竖拍时文字转 90°；预览使用同一绘制函数。打开齿孔时，戳保留在画面内部。横竖拍方向由设备方向传感器更新，界面可以保持竖屏。
- 屏幕取景器外框从 6dp 缩至 2dp，收窄金属描边和两侧留白。
- 「设置 → 语言 / Language」选择自动、中文或英文。自动模式以 IP 国家代码判断，中国大陆使用中文，其他地区使用英文，失败回退系统语言。国家代码缓存 24 小时，可重新检测；手动模式不再发起新的 IP 查询。详见 [隐私说明](PRIVACY.md)。
- 顶部「Info」包含使用说明、测光说明、隐私、开源素材署名、项目链接和可复制的镜头诊断。
- 小米设备默认开启「兼容焦段切换」。通过 CameraX 的逻辑相机变焦改变视角，具体使用哪个物理镜头由系统决定，可能包含数码裁切。可在「设置 → 成片」或「Info」关闭，改用直接物理镜头切换；预览与 JPEG 显式绑定同一物理 ID。诊断显示请求路径、系统报告的物理 ID、真实焦距和变焦倍率。

发布安装包为 `Curtayn-0.3.9.apk`。此版本尚未在小米 17 Ultra 徕卡版真机验证。测光验收可对准同时有亮窗和暗部的场景，点测光分别点击两处，再连续快速点选；检查是否每次只有一个目标补偿，以及 EV、预览亮度和保存 JPEG 的曝光参数是否响应。把暗色主体放在中央、明亮窗户放在边缘，对比平均、中央权重和高光权重。焦段切换需核对视角变化，再通过遮挡镜头、Info 诊断和 JPEG EXIF 确认物理换摄。系统未向第三方开放的镜头无法强制启用。

1. 授予相机权限，点底部当前胶卷的缩略图，按品牌挑选。点某卷预览颜色，点「装卷」切换。「实拍与来源」展示包装依据和署名。卡片会标出 Film-Luts 或自制近似。
2. 在「设置」选 **快门、过片、ISO 拨盘和取景器**。快门风格决定机身纹理。打开默认的「锁定机身品牌」时，快门、拨杆与取景器一起切换。关闭后可混搭。Leica M6 TTL 和 Agfa Optima 1035 拨杆把快门安在过片转轴上。设置页可试听三种动作，声音使用媒体音量，震感强度可独立调节。
3. 沿右侧过片杆的弧线拨到底并松手。也可连续短拨，靠棘轮累计行程。每次拨动都有回程，到位后才上弦。按住快门对焦，松手拍照。保存成功后计帧并等待再次过片。
4. 旋转左侧 ASA 拨盘，或轻点拨盘打开档位表。装新卷时使用该卷参考感光度。较高档位有稍粗、稍明显的颗粒，阴影和高光处更淡。实时预览和成片共用颗粒算法，JPEG 的真实传感器 ISO 继续由原始 EXIF 记录。
5. 在胶卷旁选择 35 mm 等效焦段。Curtayn 从设备公开的 Camera2 镜头参数计算并显示可选焦段。优先绑定高分辨率 JPEG，若当前镜头组合不支持则重试常规拍摄。系统相册的 `Pictures/过片` 可查看照片。
6. 在「设置 → 成片」开启「35mm 胶片齿孔」。横拍加在上下边，竖拍加在左右边。边缘按所选胶卷印片名、已核对的型号代码、冲洗标记和当前帧号。保留拍摄画面，增加 JPEG 外边缘。

## 构建与安装

公开试用包为 Android APK。需 Android 11 或更新版本、后置相机和 OpenGL ES 3.0。[直接下载 v0.3.9 APK](https://github.com/husanle/Curtayn/releases/download/v0.3.9/Curtayn-0.3.9.apk)，或到 [最新 Release](https://github.com/husanle/Curtayn/releases/latest) 的 **Assets** 获取安装包。

旧版备用下载：[Curtayn 0.3.4 · 百度网盘](https://pan.baidu.com/s/1DjXrYG8Z4JV7UBv5PxjS4A?pwd=3i34)，提取码 `3i34`。此备用链接为旧版，新版请使用上方 GitHub 下载入口。

从源码构建需要 JDK 17、Android SDK 36 和 Build Tools 35.0.0，并设置 `JAVA_HOME` 与 `ANDROID_HOME`。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

macOS 和 Linux 使用 `./gradlew :app:assembleDebug :app:testDebugUnitTest`。构建产物在 `app/build/outputs/apk/debug/`。

## 真机验收

- 在亮处逐个切换检测到的焦段，遮住对应镜头确认换摄，检查 JPEG EXIF 焦段。核对「设置 → 成片」里的镜头尺寸与保存的实际像素。开启齿孔时，实际像素包含新增片边。
- 同一场景分别用彩色、黑白和即显片拍摄，核对预览与成片颜色、图片方向和标线。将 ISO 拨到 100、400、1600，比较颗粒。
- 检查拨杆半程松手、到底回弹、未过片禁拍和快门移出取消。切换快门、过片和 ISO 拨盘后重启，确认设置恢复。自定义声音关闭时仍保留系统要求的快门声。

## Android 设备与分辨率

应用要求 Android 11+、后置相机和 OpenGL ES 3.0。相机驱动决定了第三方应用能用的镜头与 JPEG 输出。厂商相机的专用高像素模式可能另有访问限制。Curtayn 对相机返回的完整 JPEG 分块处理，按拍摄方向旋转，保留原始像素；胶片齿孔加在画面外。

不同品牌的 Android 机型使用同一 APK。具体可用焦段、振动与输出尺寸取决于机型和系统版本。HarmonyOS 5 及以上的 APK 安装兼容范围以卓易通的实际支持为准。 [CameraX 配置](https://developer.android.com/media/camera/camerax/configuration) · [华为安装说明](https://consumer.huawei.com/cn/support/content/zh-cn16061787/)

反馈时附上机型、系统版本、所选焦段与成片尺寸即可，便于复现。 [Issues](https://github.com/husanle/Curtayn/issues)

## 许可

Curtayn 的原创代码和项目文档采用 MIT 许可。第三方素材遵循各自的许可和署名。Curtayn 是独立项目。 [MIT](LICENSE) · [权利声明](NOTICE.md) · [素材说明](ASSETS.md) · [隐私](PRIVACY.md)
