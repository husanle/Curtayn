package com.filmritual.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import java.io.Closeable
import java.util.concurrent.Executor
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/** A temporary Camera2 session, with a low-resolution AE/AF stream and a full-size still stream.
 * Maximum-pixel-mode outputs are never targeted by an ordinary preview request. */
internal class Camera2CaptureBackend(private val context: Context): CaptureBackend {
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    override fun capture(path: CameraPath,target: CaptureTarget,rotation: Int,evIndex: Int,zoom: Float,
        onExposed: () -> Unit,onDone: (Result<CaptureSource>) -> Unit): Closeable {
        val thread=HandlerThread("curtayn-full-sensor").apply { start() }
        val handler=Handler(thread.looper)
        val watchdog=Handler(android.os.Looper.getMainLooper())
        val executor=Executor { handler.post(it) }
        val finished=AtomicBoolean(false)
        var camera: CameraDevice?=null;var session: CameraCaptureSession?=null
        var still: ImageReader?=null;var meter: ImageReader?=null
        var image: CaptureSource?=null;var capturedResult: TotalCaptureResult?=null
        var timeout: Runnable?=null
        fun cleanup() {
            handler.removeCallbacksAndMessages(null)
            timeout?.let(watchdog::removeCallbacks)
            runCatching{session?.close()};runCatching{camera?.close()}
            runCatching{still?.close()};runCatching{meter?.close()};thread.quitSafely()
        }
        fun finish(result: Result<CaptureSource>) {
            if(!finished.compareAndSet(false,true))return
            if(android.os.Looper.myLooper()==thread.looper)cleanup() else handler.post{cleanup()}
            onDone(result)
        }
        fun fail(error: Throwable)=finish(Result.failure(if(error is HighResolutionCaptureException || error is LensMismatch || error is java.util.concurrent.CancellationException)error
            else HighResolutionCaptureException(error.message ?: "系统未开放该镜头的最高像素拍摄",error)))
        fun complete() { image?.let { source -> capturedResult?.let { result ->
            val resultForLens: CaptureResult=path.physical?.let { result.physicalCameraResults[it] } ?: result
            val actualFocal=resultForLens.get(CaptureResult.LENS_FOCAL_LENGTH)
            if(path.physical!=null && path.focal.isFinite() && path.focal>0 &&
                (actualFocal==null || kotlin.math.abs(actualFocal/path.focal-1f)>.08f)) {
                fail(LensMismatch());return
            }
            val metadata=linkedMapOf<String,String>()
            resultForLens.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.let{metadata[androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME]="$it/1000000000"}
            resultForLens.get(CaptureResult.SENSOR_SENSITIVITY)?.let{metadata[androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY]=it.toString()}
            resultForLens.get(CaptureResult.LENS_APERTURE)?.let{metadata[androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER]=it.toString()}
            actualFocal?.let{metadata[androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH]=it.toString()}
            val reading = LensReading(result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID), actualFocal,
                path.physical?.takeIf { it in result.physicalCameraResults })
            finish(Result.success(source.copy(metadata = metadata, optics = reading)))
        } } }
        timeout=Runnable{fail(TimeoutException("最高像素拍摄超时，未降低分辨率"))}.also{watchdog.postDelayed(it,20000)}
        handler.post {
            runCatching {
                val manager=context.getSystemService(CameraManager::class.java)
                val info=manager.getCameraCharacteristics(path.physical ?: path.parent)
                // Open a physical module directly only when the system actually lists its ID.
                val directPhysical=path.physical?.takeIf{it in manager.cameraIdList}
                val openId=directPhysical ?: path.parent
                val physicalOutput=path.physical?.takeUnless{it==directPhysical}
                if(Build.VERSION.SDK_INT>=31 && target.mode==CapturePixelMode.MAXIMUM && physicalOutput!=null) {
                    val parentInfo=manager.getCameraCharacteristics(openId)
                    if(CaptureRequest.SENSOR_PIXEL_MODE !in parentInfo.availablePhysicalCameraRequestKeys.orEmpty())
                        throw HighResolutionCaptureException("系统未开放该物理镜头的全像素控制")
                }
                val previewSizes=info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
                val small=previewSizes.filter { it.width.toLong()*it.height<=1280L*960 }
                    .minByOrNull { kotlin.math.abs(it.width.toLong()*it.height-640L*480) }
                    ?: previewSizes.minByOrNull{it.width.toLong()*it.height}
                    ?: throw HighResolutionCaptureException("该镜头没有开放测光预览尺寸")
                val previewReader=ImageReader.newInstance(small.width,small.height,ImageFormat.YUV_420_888,2).also { meter=it }
                previewReader.setOnImageAvailableListener({ reader -> runCatching{reader.acquireLatestImage()?.close()} },handler)
                val jpegReader=ImageReader.newInstance(target.size.width,target.size.height,target.format,2).also { still=it }
                jpegReader.setOnImageAvailableListener({ reader ->
                    if(finished.get())return@setOnImageAvailableListener
                    runCatching {
                        reader.acquireNextImage()?.use { frame ->
                            check(frame.width==target.size.width && frame.height==target.size.height) { "相机返回尺寸与最高像素请求不符" }
                            if(frame.format!=ImageFormat.JPEG) {
                                val temporary=java.io.File.createTempFile("full-sensor-yuv-",".jpg",context.cacheDir)
                                try { StreamingJpeg.encodeYuv(frame,temporary);image=CaptureSource(temporary.readBytes(),rotation) }finally{temporary.delete()}
                            } else {
                                val buffer=frame.planes[0].buffer
                                image=CaptureSource(ByteArray(buffer.remaining()).also{buffer.get(it)},rotation)
                            }
                        };complete()
                    }.onFailure(::fail)
                },handler)
                manager.openCamera(openId,object: CameraDevice.StateCallback() {
                    override fun onOpened(device: CameraDevice) {
                        if(finished.get()){device.close();return};camera=device
                        runCatching {
                            val previewConfig=OutputConfiguration(previewReader.surface)
                            val stillConfig=OutputConfiguration(jpegReader.surface)
                            physicalOutput?.let{ previewConfig.setPhysicalCameraId(it);stillConfig.setPhysicalCameraId(it) }
                            if(Build.VERSION.SDK_INT>=31 && target.mode==CapturePixelMode.MAXIMUM) {
                                stillConfig.addSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION)
                            }
                            fun controls(builder: CaptureRequest.Builder) {
                                builder.set(CaptureRequest.CONTROL_MODE,CameraMetadata.CONTROL_MODE_AUTO)
                                builder.set(CaptureRequest.CONTROL_AE_MODE,CameraMetadata.CONTROL_AE_MODE_ON)
                                builder.set(CaptureRequest.FLASH_MODE,CameraMetadata.FLASH_MODE_OFF)
                                val af=info.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: intArrayOf()
                                builder.set(CaptureRequest.CONTROL_AF_MODE,if(CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE in af)CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE else CameraMetadata.CONTROL_AF_MODE_OFF)
                                info.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)?.let { builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,evIndex.coerceIn(it.lower,it.upper)) }
                                if(path.physical==null)info.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.let{builder.set(CaptureRequest.CONTROL_ZOOM_RATIO,zoom.coerceIn(it.lower,it.upper))}
                            }
                            device.createCaptureSession(SessionConfiguration(SessionConfiguration.SESSION_REGULAR,listOf(previewConfig,stillConfig),executor,
                                object:CameraCaptureSession.StateCallback() {
                                    override fun onConfigured(configured: CameraCaptureSession) {
                                        if(finished.get()){configured.close();return};session=configured
                                        runCatching {
                                            val request=device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply{controls(this);addTarget(previewReader.surface)}.build()
                                            var fired=false
                                            fun expose() {
                                                if(fired || finished.get())return;fired=true
                                                runCatching {
                                                    configured.stopRepeating()
                                                    // setPhysicalCameraKey requires a builder that was created for this ID.
                                                    val template = CameraDevice.TEMPLATE_STILL_CAPTURE
                                                    val builder = if (target.mode == CapturePixelMode.MAXIMUM && physicalOutput != null)
                                                        device.createCaptureRequest(template, setOf(physicalOutput))
                                                    else device.createCaptureRequest(template)
                                                    val shot=builder.apply {
                                                        controls(this);addTarget(jpegReader.surface)
                                                        set(CaptureRequest.JPEG_ORIENTATION,rotation);set(CaptureRequest.JPEG_QUALITY,PHOTO_JPEG_QUALITY.toByte())
                                                        if(Build.VERSION.SDK_INT>=31 && target.mode==CapturePixelMode.MAXIMUM) {
                                                            if(physicalOutput!=null)setPhysicalCameraKey(CaptureRequest.SENSOR_PIXEL_MODE,CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION,physicalOutput)
                                                            else set(CaptureRequest.SENSOR_PIXEL_MODE,CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION)
                                                        }
                                                    }.build()
                                                    configured.capture(shot,object:CameraCaptureSession.CaptureCallback() {
                                                        override fun onCaptureStarted(s:CameraCaptureSession,r:CaptureRequest,timestamp:Long,frameNumber:Long){if(!finished.get())onExposed()}
                                                        override fun onCaptureCompleted(s:CameraCaptureSession,r:CaptureRequest,result:TotalCaptureResult){capturedResult=result;complete()}
                                                        override fun onCaptureFailed(s:CameraCaptureSession,r:CaptureRequest,failure:CaptureFailure){fail(IllegalStateException("最高像素请求失败：${failure.reason}"))}
                                                    },handler)
                                                }.onFailure(::fail)
                                            }
                                            var frames=0
                                            configured.setRepeatingRequest(request,object:CameraCaptureSession.CaptureCallback() {
                                                override fun onCaptureCompleted(s:CameraCaptureSession,r:CaptureRequest,result:TotalCaptureResult) {
                                                    frames++
                                                    val ae=result.get(CaptureResult.CONTROL_AE_STATE)
                                                    val af=result.get(CaptureResult.CONTROL_AF_STATE)
                                                    if(frames>=3 && ae in listOf(CameraMetadata.CONTROL_AE_STATE_CONVERGED,CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED) &&
                                                        af !in listOf(CameraMetadata.CONTROL_AF_STATE_PASSIVE_SCAN,CameraMetadata.CONTROL_AF_STATE_ACTIVE_SCAN)) expose()
                                                }
                                            },handler)
                                            handler.postDelayed({expose()},1800)
                                        }.onFailure(::fail)
                                    }
                                    override fun onConfigureFailed(s:CameraCaptureSession){fail(OutputConfigurationRejected())}
                                }))
                        }.onFailure(::fail)
                    }
                    override fun onDisconnected(device:CameraDevice){device.close();fail(IllegalStateException("相机连接中断"))}
                    override fun onError(device:CameraDevice,error:Int){device.close();fail(IllegalStateException("相机错误：$error"))}
                },handler)
            }.onFailure(::fail)
        }
        return Closeable { handler.post{fail(java.util.concurrent.CancellationException("拍摄已取消"))} }
    }
}
