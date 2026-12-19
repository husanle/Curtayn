package com.filmritual.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.os.Build
import android.util.Size

internal enum class CapturePixelMode { DEFAULT, MAXIMUM }
internal data class CaptureTarget(val size: Size, val mode: CapturePixelMode, val format: Int = ImageFormat.JPEG)
internal data class CaptureCapabilities(val ordinary: List<Size>, val maximum: List<Size>, val maximumYuv: List<Size> = emptyList(), val ordinaryYuv: List<Size> = emptyList()) {
    val target: CaptureTarget? get() = (ordinary.map { CaptureTarget(it,CapturePixelMode.DEFAULT) } +
        maximum.map { CaptureTarget(it,CapturePixelMode.MAXIMUM) } +
        ordinaryYuv.map { CaptureTarget(it,CapturePixelMode.DEFAULT,ImageFormat.YUV_420_888) } +
        maximumYuv.map { CaptureTarget(it,CapturePixelMode.MAXIMUM,ImageFormat.YUV_420_888) })
        .filter { it.size.width>0 && it.size.height>0 }
        .maxWithOrNull(compareBy<CaptureTarget> { it.size.width.toLong()*it.size.height }
            .thenBy { it.format==ImageFormat.JPEG }.thenBy { it.mode==CapturePixelMode.DEFAULT })
    companion object {
        fun read(context: Context, path: CameraPath): CaptureCapabilities {
            val manager=context.getSystemService(CameraManager::class.java)
            val info=manager.getCameraCharacteristics(path.physical ?: path.parent)
            val regular=info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            fun sizes(map: android.hardware.camera2.params.StreamConfigurationMap?,format: Int): List<Size> =
                (runCatching { map?.getOutputSizes(format).orEmpty().toList() }.getOrDefault(emptyList())+
                    runCatching { map?.getHighResolutionOutputSizes(format).orEmpty().toList() }.getOrDefault(emptyList())).distinct()
            val maximum=if(Build.VERSION.SDK_INT>=31 && CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR in
                (info.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()))
                info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION) else null
            return CaptureCapabilities(sizes(regular,ImageFormat.JPEG),sizes(maximum,ImageFormat.JPEG),sizes(maximum,ImageFormat.YUV_420_888),sizes(regular,ImageFormat.YUV_420_888))
        }
    }
}

internal class HighResolutionCaptureException(message: String,cause: Throwable?=null): IllegalStateException(message,cause)

internal data class CaptureSource(val bytes: ByteArray, val rotation: Int, val metadata: Map<String,String> = emptyMap(), val optics: LensReading? = null)
internal interface CaptureBackend {
    fun capture(path: CameraPath,target: CaptureTarget,rotation: Int,evIndex: Int,zoom: Float,
        onExposed: () -> Unit,onDone: (Result<CaptureSource>) -> Unit): java.io.Closeable
}
