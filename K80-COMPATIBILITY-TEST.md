# Curtayn CUBE K80 兼容测试 T2

[T2 Release 与安装包](https://github.com/husanle/Curtayn/releases/tag/v0.3.10-k80.2)

本次把 T1 检测功能推广到正常 CUBE.9／Duo.13，特殊包仍独立提供。T2 从 CUBE.9 相同提交使用 `-Pk80Compat=true` 构建，包名 `org.codeaurora.snapcam`，版本 `0.3.10-k80.2`，版本码 2，应用名 Curtayn K80 Compat。Android 最低 11。

原 T1 可直接升级；它与正常 CUBE／Duo 的私有库彼此独立。若相同包名已被其他相机占用，请保留那个相机，先用正常版本检测。

T2 同步长焦安全配置、变焦等待超时、三帧确认、停帧检测和主摄恢复。拍摄页保留检测面板，Info 可复制诊断；只有发现真正可选候选时才启用“测试超广角／长焦”，分享报告仅发送用户主动选择的文本。

仍需 K80 真机比较 Camera2／physical ID、候选与实际视角。不能仅靠特殊包名保证解锁；系统隐藏副摄时仍可能只显示主摄。详细行为和验收步骤见 [镜头兼容说明](CAMERA-COMPATIBILITY.md)。
