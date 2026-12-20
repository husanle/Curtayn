package com.filmritual.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Size

internal enum class CapturePixelMode { DEFAULT, MAXIMUM }
internal data class CaptureTarget(val size: Size, val mode: CapturePixelMode, val format: Int = ImageFormat.JPEG)
internal data class CaptureCapabilities(val ordinary: List<Size>, val maximum: List<Size>, val maximumYuv: List<Size> = emptyList(), val ordinaryYuv: List<Size> = emptyList()) {
    // Camera characteristics can be incomplete on a subsequent query during binding.
    fun merged(other: CaptureCapabilities?): CaptureCapabilities = if (other == null) this else CaptureCapabilities(
        (ordinary + other.ordinary).distinct(), (maximum + other.maximum).distinct(),
        (maximumYuv + other.maximumYuv).distinct(), (ordinaryYuv + other.ordinaryYuv).distinct()
    )

    private val outputs = (ordinary.map { CaptureTarget(it,CapturePixelMode.DEFAULT) } +
        maximum.map { CaptureTarget(it,CapturePixelMode.MAXIMUM) } +
        ordinaryYuv.map { CaptureTarget(it,CapturePixelMode.DEFAULT,ImageFormat.YUV_420_888) } +
        maximumYuv.map { CaptureTarget(it,CapturePixelMode.MAXIMUM,ImageFormat.YUV_420_888) })
        .filter { it.size.width>0 && it.size.height>0 }
        .distinct().sortedWith(compareByDescending<CaptureTarget> { it.size.width.toLong()*it.size.height }
            .thenByDescending { it.format==ImageFormat.JPEG }.thenByDescending { it.mode==CapturePixelMode.DEFAULT })
    val target: CaptureTarget? get() = outputs.firstOrNull()
    // Retry an alternate encoding only at the identical sensor dimensions.
    fun alternateFor(first: CaptureTarget): CaptureTarget? =
        outputs.firstOrNull { it.size == first.size && it.format != first.format }
    companion object {
        fun read(context: Context, path: CameraPath): CaptureCapabilities {
            val manager=context.getSystemService(CameraManager::class.java)
            val info=manager.getCameraCharacteristics(path.physical ?: path.parent)
            val regular=info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val maximum = if (Build.VERSION.SDK_INT >= 31) runCatching {
                info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION)
            }.getOrNull() else null
            return fromMaps(regular, maximum)
        }
        fun fromMaps(regular: android.hardware.camera2.params.StreamConfigurationMap?,
                     maximum: android.hardware.camera2.params.StreamConfigurationMap?): CaptureCapabilities {
            fun sizes(map: android.hardware.camera2.params.StreamConfigurationMap?,format: Int): List<Size> =
                (runCatching { map?.getOutputSizes(format).orEmpty().toList() }.getOrDefault(emptyList())+
                    runCatching { map?.getHighResolutionOutputSizes(format).orEmpty().toList() }.getOrDefault(emptyList())).distinct()
            return CaptureCapabilities(sizes(regular,ImageFormat.JPEG),sizes(maximum,ImageFormat.JPEG),sizes(maximum,ImageFormat.YUV_420_888),sizes(regular,ImageFormat.YUV_420_888))
        }
    }
}

// Routes in one lens group can advertise different output limits. A logical zoom
// route describes the parent, so never infer an auxiliary sensor size from it.
internal fun List<CameraRoute>.preferLargestNative(preferResolution: Boolean = true, caps: (CameraPath) -> CaptureCapabilities?): List<CameraRoute> {
    if (size < 2) return this
    fun pixels(route: CameraRoute) =
        caps(route.path)?.target?.size?.let { it.width.toLong() * it.height } ?: 0L
    val direct = filterNot { it.logicalZoom }.sortedByDescending(::pixels).iterator()
    val ordered = map { if (it.logicalZoom) it else direct.next() }
    // A logical preview may be capped at 12 MP while the actual module exposes 50 MP.
    // Keep an explicit compatibility preference and the vendor's order for equal sizes.
    val logical = ordered.firstOrNull { it.logicalZoom } ?: return ordered
    val limit = pixels(logical)
    if (!preferResolution || limit == 0L) return ordered
    return ordered.sortedBy { if (!it.logicalZoom && pixels(it) > limit) 0 else 1 }
}

internal class OutputConfigurationRejected : IllegalStateException("系统拒绝最高像素拍摄会话，未降低分辨率")

internal class HighResolutionCaptureException(message: String,cause: Throwable?=null): IllegalStateException(message,cause)

internal data class CaptureSource(val bytes: ByteArray, val rotation: Int, val metadata: Map<String,String> = emptyMap(), val optics: LensReading? = null)
internal interface CaptureBackend {
    fun capture(path: CameraPath,target: CaptureTarget,rotation: Int,evIndex: Int,zoom: Float,
        onExposed: () -> Unit,onDone: (Result<CaptureSource>) -> Unit): java.io.Closeable
}
