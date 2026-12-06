# 用户提供的 MiCode 仓库核查

核查日期：2026-12-06。结论：可作为硬件与方向的对照资料，不能直接作为普通 APK 的副摄授权组件。

## 具体发现

- [camera-kernel](https://github.com/MiCode/vendor_qcom_opensource_camera-kernel) 包含相机内核驱动。已核实存在 `aurora-u-oss` 与 `xuanyuan-v-oss` 分支。驱动中 [cam_sensor_soc.c](https://github.com/MiCode/vendor_qcom_opensource_camera-kernel/blob/34fcdfe570843fb890d4434fd0caf56a00deca97/drivers/cam_sensor_module/cam_sensor/cam_sensor_soc.c) 读取传感器位置与子设备配置。
- [camera-devicetree](https://github.com/MiCode/vendor_qcom_proprietary_camera-devicetree) 的 [aurora 设备树](https://github.com/MiCode/vendor_qcom_proprietary_camera-devicetree/blob/c07bd5b2c17c003829b8b04d776ee28d66bbdad1/aurora-sm8650-camera-sensor.dtsi) 有独立的 `tele3x`、`tele5x`、EEPROM、OIS、对焦驱动配置。其相应传感器节点为 3、4；两者的 roll 配置均为 90、pitch 为 0、yaw 为 180。
- 硬件节点编号并非 Android Camera2 ID，设备树角度也不应直接覆盖运行时 `SENSOR_ORIENTATION`。它们用于交叉核对模块关系与安装方向，需要结合目标机当前 HAL 返回值。
- 本次这两个仓库的分支清单中未发现 `thor`、`ishtar`，设备树仓库未发现 `xuanyuan` 分支；因此不能把 aurora 文件当成四代 Ultra 的统一配置。

## 对 Duo 的实际作用

已将运行时每条路径的方向、光圈和 JPEG/YUV 输出上限加入诊断，方便与设备树比对。保留真实模块、检查逻辑路线返回的物理镜头信息，并修复原生 JPEG 已转正后再次旋转的情况。不能因设备树出现“3”“4”，就在 APK 中硬编码并声称已获得这些镜头。

若目标镜头被标为系统专用，[AOSP 文档](https://source.android.com/docs/core/camera/system-cameras)说明其权限由系统应用／签名及 HAL 能力决定；小米的 SDK 与白名单要求另见[官方接入文档](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=1812)。本次未更改用户系统、刷写驱动或修改系统权限。

vivo X200 Pro 是天玑 9400 平台，不能使用这套高通驱动；iQOO 10 虽为高通平台，仍需其自己的固件配置和公开相机报告。小米的设备树不能证明这两款 vivo/iQOO 手机的第三方权限。
