# Curtayn Duo.21 使用与验证

## 相册

从胶片、拍立得或数码拍摄页进入相册。点「导入照片」选 1 至 12 张系统照片，也可以打开 Duo 已有照片，或多选后点「套用 LUT」。先用当前机身的 LUT 预览，轻触缩略图查看其他照片，点「原图」来回对比。换滤镜时可以搜索，列表沿用收藏和排序。强度、片边、相纸仅作用于这次导入。不会给历史照片印上今天的日期，也不更改机身、相机 LUT 或胶卷计数。

点「另存副本」逐张处理。完成后单张直接打开，批量回到相册。停止会保留已完成的照片。失败时按选图顺序标出序号。处理期间请保留应用，进程被系统终止后无法自动恢复队列。系统选择器可能由文件选择器代替，返回结果会再次校验数量。[Android 选图器文档](https://developer.android.com/training/data-storage/shared/photo-picker)

支持 JPEG、PNG、WebP 及系统支持的 HEIF/HEIC、AVIF 等静态图片。输入文件上限为 512 MiB。JPEG 和大图优先分块。需要全图解码时，像素预算取 2400 万与应用堆上限字节数除以 16 的较小值。无法按原尺寸安全解码的照片会报错。输出是质量 95 的 sRGB JPEG，透明部分按白底合成，动态照片只处理静帧，不保留 HDR 增益图、动画或定位。相关限制见 [Android 图像格式表](https://developer.android.com/media/platform/supported-formats)。

## 片边与相纸

- 「设置 → 成片 → 35mm 胶片齿孔」对胶片模式的所有卷和导入 LUT 生效。切换常用配置不再改变齿孔或声音总开关。横图上下、竖图左右各 8 孔，外扩保留全部像素。孔形参考 [35 mm KS 规格图](https://www.trmc.osd.mil/wiki/download/attachments/113019925/451-00.pdf?api=v2#page=43)，孔距 4.75 mm，沿走片方向 1.98 mm，横向 2.79 mm，角半径约 0.51 mm。为适配非 3:2 照片，按短边限制孔宽，细长画面相应拉开孔距。
- 片基色、负片暗孔和反转片亮孔按扫描观感模拟。参考 [NexFilm 全边扫描](https://nexfilm.tech/en/gallery/) 和 [Kodak 边缘印字示意](https://www.kodak.com/content/products-brochures/Film/post-production-35mm-keycode-diagram.pdf)。边缘短线仅作装饰，无法用于识读胶片编码。
- 「拍立得 → 设置 → 相纸质感」提供珠光白、哑光黑、暖象牙和银石灰，默认珠光白。介质设为拍立得时，导入预览可单独换纸或关闭相纸以保留原画幅。开启相纸按 mini、SQUARE、WIDE、600/SX-70 的现有开窗比例居中裁图。取景器保持原样，成片纸面附压痕、边封、色条和型号字样。参考 [富士 instax Stone Gray](https://www.fujifilm.com/us/en/consumer/instax/film/stone-gray)、[富士相纸目录](https://www.instax.com/film/) 和 [Polaroid Black Frame](https://shop-us.polaroid.com/products/color-itype-instant-film-black-frame)。材质图集由 ImageGen 生成，未使用厂商产品图片。四款可跨画幅搭配，属于应用内模拟。

## 保存与声音

按输出宽度自适应处理行数，上限 1024 行和 16 MiB，减少位图区域解码及 GPU 同步次数。发布照片时移除未显示的同步缩略图，保留 JPEG 质量、EXIF 校正和 MediaStore 待发布机制。测速使用同一台 API 30、GLES 3 模拟器，同一张 4000 × 3000 JPEG 旋转 90°，固定颗粒种子。每轮首张预热，后取三次中位数。Duo.20 为 1275 ms，Duo.21 优化阶段两轮为 666 和 674 ms，最终版在构建结束后复测为 718 ms。与旧版相比，最终版这轮缩短约 44%。并行构建时曾达到 1371 ms。数据仅覆盖解码、LUT、旋转、颗粒与 JPEG 编码，未计入相机曝光、重建会话或媒体库写入，不代表实际手机的拍摄延迟。

应用关闭声音时会停止当前播放并取消队列。移除相机管线中单独播放系统快门音的调用。机械震感仍由单独的设置控制，程序不修改系统音量或固件行为。
