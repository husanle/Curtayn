# 2020 年后主流手机镜头兼容排查

更新：2026-11-29。适用版本：Duo.12 / CUBE.8。

本表区分“硬件配置资料”“应用已实现的通用连接路径”和“特定手机实测”。厂商参数页可确认手机装了哪些镜头，不能证明第三方应用能打开它们。当前没有 K80、X300 Ultra 或表中其他型号连接到 ADB；本次更新的状态是代码与本地测试完成，目标机型的实际可用镜头需通过 Info 里的诊断核对。此前 PJZ110 的真机检查只代表该设备，不外推到其他型号。

## 平台范围

现有 APK 最低要求 Android 11 / API 30。2020 年上市但仍停留在 Android 10 的手机，需先满足系统版本要求。“2020 年后”按产品家族排查，不表示所有地区版、运营商版和每次系统更新都已逐台验收。

华为按运行平台区分：可原生运行 Android APK 并提供 Camera2 的系统走本工程；HarmonyOS 原生应用的包类型、接口和开发流程另有要求。通过容器安装的 Android 应用还需验证摄像头转接能力，不能视作原生相机验收。[华为应用包类型](https://developer.huawei.com/consumer/cn/doc/App/50104/)、[HarmonyOS 迁移说明](https://developer.huawei.com/consumer/cn/doc/harmonyos-guides-V14/adaptation-process-V14/)。iPhone 的 iOS 应用需要单独工程，现有 APK 的相机实现仅适用于 Android。

## 国内外品牌排查范围

以下各行均使用按能力探测的实现，具体设备仍待实际诊断。相机 ID、镜头数量和变焦端点从运行中的系统读取。

| 品牌 / 产品家族范围 | 重点核对项目 | 资料 / 验证状态 |
| --- | --- | --- |
| 小米 / Redmi / POCO：Mi 10 及后续数字系列、Ultra、Redmi K 与 Note、POCO F/X | HyperOS/MIUI 下的逻辑与物理 ID；标准版、Pro、Ultra 分开；低像素超广角的输出组合 | [K80 参数](https://www.mi.com/prod/redmi-k80/specs)已查：标准 K80 是主摄＋超广角，独立长焦不在其硬件配置内。K80 的缺失超广角待真机诊断。 |
| 华为：P40 / Mate40 及后续 P、Pura、Mate、nova、折叠系列 | 先确认 APK 运行平台，再看辅助镜头开放情况；区分 RGB 镜头、ToF 与光谱辅助器件 | 平台资料见上；实际镜头开放情况待对应系统诊断。 |
| 荣耀：数字系列、Magic、Magic V、X 系列 | 独立长焦、折叠机内外屏方向、不同版本的镜头数量 | [Magic V5 官方资料](https://www.honor.com/global/phones/honor-magic-v5/)；官方列有超广角等硬件，第三方访问仍待实测。 |
| vivo / iQOO：X50 及后续 X 系列、Ultra、S、Y、iQOO 数字与 Neo | OriginOS/Funtouch 的物理 ID、长焦与超广角元数据、最大 JPEG 与预览组合 | [X300 Ultra 参数](https://www.vivo.com.cn/vivo/param/x300ultra)已查；X300U 缺失辅助镜头待实际系统诊断。 |
| OPPO：Find X2 及后续 Find X/N、Reno、A | ColorOS 下的辅助模块、双长焦机型的两个真实视角、高分辨率辅助镜头 | [Find X2 官方相机介绍](https://www.oppo.com/en/newsroom/stories/everything-you-need-to-know-oppo-find-x2-series-ultra-vision-camera-system/)。 |
| 一加：8 系及后续数字系列、Ace、Nord | 实际开放的超广角/长焦、ColorOS/OxygenOS 差异、滤色或辅助传感器 | [OnePlus 8 Pro](https://www.oneplus.com/global/8-pro)；此前 PJZ110 的检查不代表全品牌。 |
| 三星：Galaxy S20 及后续 S、Note20、Z Fold/Flip、A/M | Snapdragon/Exynos 与地区固件差异、混合变焦与真实镜头区分、ToF 排除 | [S20 系官方相机表](https://www.samsung.com/ie/support/mobile-devices/check-out-the-new-camera-functions-of-the-galaxy-s20-plus-s20-ultra/)。 |
| realme：X50 及后续数字系列、GT、Neo、C | 主摄/超广角/微距的真实图像输出；按型号确认是否有长焦 | [realme GT 参数](https://www.realme.com/global/realme-gt/specs)。 |
| 魅族：17 及后续数字系列、Note | 多个后置颜色模块、同视角元数据别名、Flyme 下的输出限制 | [Meizu 17 参数](https://www.meizu.com/en/17/spec/index.html)。 |
| Google：Pixel 4a/5 及后续 Pixel、a、Pro、Fold | 多摄逻辑组、a/Pro 硬件差异、实际可用长焦 | [Pixel 官方历史参数](https://support.google.com/pixelphone/answer/16043605?hl=en-in)、[后续机型参数](https://support.google.com/pixelphone/answer/7158570?hl=en)。 |
| Sony：Xperia 1 II / 5 II / 10 II 及后续、PRO | 独立视角、可变光学长焦与裁切档位的区别、RGB-IR/ToF 辅助器件 | [Xperia 1 II 参数](https://www.sony.com/electronics/support/mobile-phones-tablets-mobile-phones/xperia-1-ii/specifications)。 |
| Motorola / 联想：edge、razr、moto g 等 2020 年后产品 | 镜头配置随型号变化、折叠屏方向、超广角兼微距 | [motorola edge 原厂手册](https://en-us.support.motorola.com/ci/fattach/get/69867978/1587417144/redirect/1/filename/motorola%2Bedge.UG.en-US.SSC8C82789-A_6421.pdf)。 |
| ASUS：Zenfone 7 及后续、ROG Phone | 翻转相机的朝向、游戏机型与数字旗舰镜头差异 | [Zenfone 7 参数](https://www.asus.com/mobile-handhelds/phones/zenfone/zenfone-7/techspec/)。 |
| Nothing：Phone (1) 及后续、CMF | 双摄/多摄型号差异、超广角开放情况 | [Phone (1) 官方参数](https://checkout-jp.nothing.tech/pages/phone-1)；实际 API 待诊断。 |
| HMD / Nokia：8.3 5G 等后续 Android 产品 | 低像素深度/微距模块与可拍摄 RGB 模块区分、系统版本 | [Nokia 8.3 5G 参数](https://www.hmd.com/en_int/nokia-8-3-5g/specs)：出厂 Android 10，使用本 APK 前需核对当前系统版本。 |
| 中兴 / 努比亚 / 红魔、夏普、LG 2020 年后旧机及其他区域 Android 品牌 | 采用同样的能力探测；旧机升级后的 Android 版本、区域版系统、辅助模块是否公开 | 已列入通用探测范围；未完成逐型号的官方硬件清单与真机验收。 |

## 本次实现

1. 同时读取 Camera2 的 `physicalCameraIds` 和 CameraX 的 `physicalCameraInfos`。对物理相机直接查询失败时，继续尝试 CameraX 已缓存的特征。每个 ID 单独处理错误，减少一个异常节点影响整组镜头的情况。
2. 优先用物理镜头自己的焦距和传感器尺寸计算视角。传感器物理尺寸缺失但提供了内参和有效像素区时，使用该模块自身的内参恢复视角。缺少可靠几何信息的 ID 在诊断中说明；不借用主摄的传感器尺寸推测辅助镜头。
3. 硬件 ID、视角与焦距匹配的独立入口与逻辑组内入口归并成一个选择项，保留两条连接路径。元数据视角明显不同的入口继续保留。超广角、主摄和不同真实长焦继续按可用元数据生成名称。
4. 一个模块的直接连接失败后可尝试逻辑组变焦；用户开启“兼容镜头切换”时优先顺序反转。逻辑组范围只用于已经识别到的模块，不生成额外裁切焦段。
5. 物理镜头的 JPEG 分辨率与父逻辑相机的候选尺寸取交集；最高分辨率组合失败时尝试普通约 12MP 及以下组合。最大像素、地区系统和厂商限制不能靠统一品牌表推断。
6. Info 新增“重新检测镜头”，恢复本次运行中因连接失败而移除的候选并重新扫描。“复制诊断”包含厂商、型号、Android 与固件版本、Camera2/CameraX 可见 ID、扫描遗漏原因、实际选中物理 ID 和连接失败记录。

## 系统未开放时的边界

硬件规格中存在的镜头，可能不出现在当前 APK 可访问的 Camera2 ID 或逻辑相机的物理 ID 集合中。此时通用接口无法把该镜头变成可用模块。相同型号换地区固件或系统版本也可能改变开放情况。应以运行时诊断为依据，针对具体系统继续排查。

CameraX 1.5.3 的相机工厂会筛选相机能力；本次会报告 Camera2 可见而 CameraX 未开放的 ID。当前实现没有把这些仅可见、尚无可用连接路径的 ID 伪装成可选择镜头。

## 实测记录建议

每台设备记录：准确型号 / 型号代码、系统与固件版本、APK 版本、原厂镜头配置、应用可见镜头、切换后的画面和诊断实际物理 ID、各模块的一次成功保存、前后摄横竖拍。记录日期戳的四个拍摄方向、位置和亮度恢复。官方参数、模拟元数据测试与真实拍摄分别记录。

本次本地测试覆盖几何信息缺失的恢复、原生/逻辑连接的尝试顺序、物理 JPEG 尺寸限制、同硬件别名归并，以及日期戳位置的四向旋转和设置保存；不作为上表所有手机的实拍证明。

## 技术依据

- [Android 相机枚举与能力](https://developer.android.com/media/camera/camera2/camera-enumeration)
- [Android 多相机 API](https://developer.android.com/media/camera/camera2/multi-camera)
- [CameraInfo 的物理相机查询](https://developer.android.com/reference/androidx/camera/core/CameraInfo#getPhysicalCameraInfos())
- [CameraSelector 物理相机选择](https://developer.android.com/reference/androidx/camera/core/CameraSelector.Builder#setPhysicalCameraId(java.lang.String))
- [CameraCharacteristics：传感器尺寸、内参和有效像素区](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics)
- [CameraX 相机选择和分辨率配置](https://developer.android.com/media/camera/camerax/configuration)
- 本地核对 Google Maven 发布的 `camera-core` 与 `camera-camera2` 1.5.3 源码：`Camera2CameraInfo.from` 可读取物理 CameraInfo；`Camera2CameraFactory` 会按向后兼容能力筛选独立相机 ID。
