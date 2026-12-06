# Duo 长焦兼容调查与处理方案

调查日期：2026-12-06。适用构建：Duo.20。此文区分已实现的应用改动与需要目标手机确认的厂商能力，不把规格表等同于第三方相机权限。

## 机型与预期

| 机型 | 长焦硬件依据 | 本次处理 |
|---|---|---|
| 小米“12U”，暂按 12S Ultra | [官方产品页](https://www.mi.com/global/product/xiaomi-12s-ultra/)：120 mm、f/4.1 | 对已公开且有光学证据的模块恢复缺失视角；公开物理输出与逻辑路线回退 |
| Xiaomi 13 Ultra | [官方规格](https://www.mi.com/global/product/xiaomi-13-ultra/specs/)：75 mm f/1.8、120 mm f/3.0 | 延续光学证据匹配，增加切换返回信息检查和重试机会 |
| Xiaomi 14 Ultra | [官方规格](https://www.mi.com/global/product/xiaomi-14-ultra/specs/)：75 mm f/1.8、120 mm f/2.5 | 补充自身模组匹配，避免套用 13 Ultra 的长焦光圈 |
| Xiaomi 15 Ultra | [官方规格](https://www.mi.com/global/product/xiaomi-15-ultra/specs/)：70 mm f/1.8、100 mm f/2.6 | 使用该代自己的焦段匹配，不沿用 75/120 mm |
| vivo X200 Pro | [官方产品页](https://www.vivo.com/en/products/x200-pro/)：85 mm f/2.67；[官方商城](https://shop.vivo.com/in/product/10298)：3.7× 光学长焦 | 显示根据实测视角计算的倍率，自动尝试逻辑路线，并核对真实模组信息 |
| iQOO 10 | [官方型号页](https://www.vivo.com.cn/vivo/param/iqoo10)：V2217A；[官网社区实测](https://bbs.vivo.com.cn/newbbs/thread/33832068)：2× 人像镜头 | 保留公开 RGB/YUV 模组；自动尝试连接路线；元数据不足时保留副摄候选，不编造焦段 |

社区实测是设备使用者的原始报告，不等同于厂商 Camera2 权限承诺。当前没有这些机型及对应系统版本的实际诊断，因此不能确认各台手机的问题都属于白名单限制。

## 应用内已经实现

1. 枚举公开逻辑与物理相机，补充 YUV 输出识别；无可靠视角但有真实焦距的 RGB 模组仍可选择。焦段缺失时，只有匹配机型、实测光学焦距与光圈才使用机型光学资料。
2. vivo/iQOO 对已发现的模组自动尝试逻辑路线，失败后回退原生物理路线。逻辑路线必须得到目标物理 ID 或匹配的实际光学焦距，才进入可拍状态；主摄裁切不能仅凭变焦倍率标为长焦成功。
3. 给备用路线预留切换时间，避免首次物理路线占完总超时。预览重试仍保留最高成片请求，不通过降低 JPEG 尺寸掩盖问题。
4. 区分 CameraX 的旋转元数据与原生 Camera2 JPEG：对于已经物理转正、EXIF 为正常方向的 JPEG，不再重复旋转。物理与逻辑传感器安装方向不同的镜头走已有原生拍摄后端，按物理镜头方向发出请求。
5. 界面只列实测模块，附上根据该机主摄计算的倍率；不添加一个假的 3× 裁切来替代 X200 Pro 的 3.7×。
6. 已识别镜头连接失败后保留入口，用户可以重试；不会因为一次超时就把长焦从列表移除。诊断补充每条路径的传感器方向、光圈、尺寸和 JPEG/YUV 最高输出。

方向处理依据：[CameraX 回调说明](https://developer.android.com/reference/androidx/camera/core/ImageCapture.OnImageCapturedCallback)、[JPEG_ORIENTATION](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest#JPEG_ORIENTATION)、[传感器方向](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics#SENSOR_ORIENTATION)。CameraX 图像的旋转值、Camera2 编码进 EXIF 的旋转和 ISP 已经转过的像素不能简单相加。

## 小米官方接入

[小米相机生态引擎文档](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=1812)列出开发者注册、SDK 授权与 AAR/JAR 接入流程，并在多摄章节明确提出白名单权限。文档提供按镜头类型获得 ID、读取调校尺寸及创建会话的接口。其列举机型包含 12S/13/14 Ultra；这份 2024 年文档未足以证明 15 Ultra 在同一授权范围内，需要向厂商确认。

普通应用不能通过声明一个额外的 Manifest 权限获得这份白名单。本次没有厂商授权包或授权结果，因此没有添加一个不生效的 SDK 占位，也没有把 Root 修改打进普通 APK。申请信息草稿见 [小米接入申请](MI-CAMERA-ACCESS-REQUEST.md)。

## GitHub 项目调查：含 vivo / iQOO

| 项目 / 原始资料 | 可以参考什么 | 能否证明上述机型普通安装即可解锁长焦 |
|---|---|---|
| [bjzhou/PhotonCamera](https://github.com/bjzhou/PhotonCamera)；[相机控制器](https://github.com/bjzhou/PhotonCamera/blob/main/app/src/main/java/com/hinnka/mycamera/camera/Camera2Controller.kt) | 物理输出绑定、记录不支持的输出格式、回退逻辑输出；主代码 Apache-2.0 | 不能。该类代码处理已获得访问权的设备能力 |
| [google/jetpack-camera-app](https://github.com/google/jetpack-camera-app) | 官方 CameraX 逻辑多摄与变焦实现 | 不能代替 OEM 对独立物理相机的访问授权 |
| [hletrd/telecam-pro](https://github.com/hletrd/telecam-pro) | 按 Camera2 能力枚举长焦、设备适配集中管理；Apache-2.0 | README 仅明确 OPPO Find X9 Ultra 的测试情况，不能外推到本次 vivo/iQOO/小米 |
| [etcherfx/LensUnlock](https://github.com/etcherfx/LensUnlock) | 改写应用发出的 Camera2 变焦等请求 | 需要 Root + Xposed；README 指定 Pixel 测试，并将其他 OEM 列为未验证；不是通用 HAL 白名单解锁 |
| [历史 vivo X50 Pro 固件配置](https://github.com/acervenky/x50pro/blob/master/build.prop) | 可见 `vendor.camera.aux.packagelist` 机制的历史证据 | 不能外推到 X200 Pro 或 iQOO 10 当前 OriginOS 固件 |
| [OnePlus 9 Pro 副摄模块](https://github.com/sean6541/op9pro_aux_cam_enabler) | 展示系统层把镜头标为系统专用的限制与 Root 修改思路 | 作者明确限制机型，不能给小米/vivo/iQOO 套用 |

本次检索没有找到明确验证在 X200 Pro、iQOO 10 当前系统上通用、免 Root 解锁隐藏长焦的开源项目。“启用 Camera2”“设置相机运行时权限”“用 Shizuku 获得 shell 权限”与获得厂商副摄权限是不同事项。旧设备的包名或属性方案必须逐机验证；此前 K80 特殊包名无效的结果也说明它不是通用办法。

另一种可选产品方案是让用户在原厂相机拍摄，再回到 Duo 应用 LUT；它可以利用原厂相机已拥有的能力，但会改变取景与快门流程，也不能保证系统拍摄 Intent 提供所有焦段。本版未擅自替换现有取景流程。

## 目标手机验证

用户随后提供的两份 MiCode 仓库及具体 aurora 配置核查，见 [MiCode 对照记录](MI-CODE-CAMERA-NOTES.md)。

每台手机先记录型号、系统版本和“关于”中的诊断；在充足光线下逐镜头测试，记录 Camera2/物理 ID、真实光学焦距、方向、输出格式和尺寸。遮挡对应镜头确认物理切换；分别竖拍、左右横拍及倒持，检查成片与 EXIF。只出现主摄且没有公开副摄 ID，与有 ID 但会话失败，需要使用不同方案。当前这些目标机型的实机验证仍待进行。
