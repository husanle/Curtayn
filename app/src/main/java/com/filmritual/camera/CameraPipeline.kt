package com.filmritual.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.TimeoutException
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.MirrorMode
import androidx.camera.core.ExperimentalMirrorMode
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCamera2Interop::class,ExperimentalMirrorMode::class)
class CameraPipeline(
    private val context: Context,
    private val lifecycle: LifecycleOwner,
    private val view: PreviewView,
    private val cubes: (Film) -> Cube,
    private val onState: (CameraState) -> Unit,
) {
    private val main = ContextCompat.getMainExecutor(context)
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var capture: ImageCapture? = null
    private var movieMode = false
    private var video: androidx.camera.video.VideoCapture<androidx.camera.video.Recorder>? = null

    internal fun setMovieMode(enabled: Boolean) {
        if (closed || captureInProgress || enabled == movieMode) return
        movieMode = enabled
        val target = state.current ?: mainLens ?: if (provider != null) 0 else return
        switchTo(target, force = true, frameMm = framing.mm)
    }

    internal fun recordingOutput(): androidx.camera.video.Recorder? {
        if (closed || !movieMode || !state.ready || !opticalLock.confirmed) return null
        return video?.apply { targetRotation = deviceRotation }?.output
    }
    private var activeCapabilities: CaptureCapabilities? = null
    private var nativeCapture: java.io.Closeable? = null
    private val fullSensorBackend: CaptureBackend = Camera2CaptureBackend(context)
    private var requestedJpegMaximum: Size? = null
    private val scannedSizes = mutableMapOf<Pair<String, String?>, CaptureCapabilities>()
    private var state = CameraState()
    private var paths = emptyMap<Int, List<CameraPath>>()
    private var logicalOnlyIds = emptySet<String>()
    private val xiaomiRear get() = useXiaomiLensRouting(android.os.Build.MANUFACTURER, android.os.Build.BRAND, frontCamera)
    private var active: CameraPath? = null
    private var starting = false
    private var closed = false
    private var generation = 0
    private var lastReady: Int? = null
    private var fallbackPrimary: CameraPath? = null
    private var primaryIntrinsic: Float?=null
    private val moduleDetails = linkedMapOf<Pair<String,String?>,String>()
    private var mainLens: Int? = null
    private var unavailable = emptySet<Int>()
    private var detached = false
    private var captureInProgress = false
    private var frontCamera = false
    private val primarySelector get() = if (frontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
    private var deviceRotation = android.view.Surface.ROTATION_0
    private val orientationListener = object : android.view.OrientationEventListener(context) {
        override fun onOrientationChanged(orientation: Int) {
            val rotation = captureRotation(orientation) ?: return
            if (deviceRotation == rotation) return
            deviceRotation = rotation
            main.execute { if (!closed) show(state.copy(deviceRotation = rotation)) }
            if (!captureInProgress) capture?.targetRotation = rotation
        }
    }
    private var attempt = 0
    private var compatibleZoom = false
    private var zoomRequest = 0
    private var previewReady = false
    private var opticalTarget: OpticalTarget? = null
    private var opticalLock = OpticalLock(null)
    private var framing = LensFraming(0, null)
    // CameraX may issue several requests per still. Match only the result for this image's timestamp.
    private val frameReadings = android.util.LruCache<Long, LensReading>(48)
    private var zoomPending = false
    private var diagnosticCatalog = ""
    private var diagnosticAt = 0L
    private val metering = PreviewMetering(view, main, { status ->
        if (!closed && state.metering != status) show(state.copy(metering = status))
    }, { ev ->
        if (!closed && state.meteringEv != ev) show(state.copy(meteringEv = ev))
    }, { range -> if (!closed && state.exposureRange != range) show(state.copy(exposureRange = range)) })
    @Volatile private var frameGeneration = -1
    @Volatile private var frameGoal = Long.MAX_VALUE
    private val frameNoticePending = AtomicBoolean(false)
    private val heartbeat = PreviewHeartbeat()
    private var zoomWait: CameraOperationGuard<Void>? = null
    private var switchTimeout: Runnable? = null
    private var sessionFailure: ((String) -> Unit)? = null
    private var recoveryNotice: String? = null
    private val previewWatchdog = PreviewWatchdog(handler, SystemClock::elapsedRealtime,
        { !closed && state.ready && !captureInProgress && foreground() && view.isAttachedToWindow && view.isShown },
        { heartbeat.snapshot().lastAt }, { previewStopped() })
    private val renderer = LutRenderer(cubes, { token, error -> main.execute {
        if (!closed && generation == token) sessionFailure?.invoke(error.message ?: "实时着色失败")
    } }) { token ->
        val serial = heartbeat.frame(token, SystemClock.elapsedRealtime())
        if (serial != null && token == frameGeneration && serial >= frameGoal && frameNoticePending.compareAndSet(false, true)) {
            main.execute {
                frameNoticePending.set(false)
                if (!closed && generation == token && (capture != null || video != null) && !zoomPending && opticalLock.confirmed && heartbeat.snapshot().frames >= frameGoal) {
                    frameGoal = Long.MAX_VALUE
                    previewReady = true
                    state.current?.let { lastReady = it }
                    switchTimeout?.let(handler::removeCallbacks); switchTimeout = null
                    previewWatchdog.resume()
                    show(state.copy(ready = true, switching = false, message = null, lensNotice = recoveryNotice))
                    if (recoveryNotice != null) handler.postDelayed({
                        if (!closed && generation == token) { recoveryNotice = null; show(state.copy(lensNotice = null)) }
                    }, 4500)
                }
            }
        }
    }.apply {
        onLuminance = { token, grid -> main.execute {
            if (!closed && generation == token && !captureInProgress && !zoomPending) metering.onLuminance(grid)
        } }
    }

    private fun recordLensEvent(event: String) {
        diagnosticCatalog = (diagnosticCatalog + "\n" + event).takeLast(12000)
        show(state.copy(diagnostics = (state.diagnostics + "\n" + event).takeLast(16000)))
    }

    private fun foreground() = lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)

    fun onForeground() {
        previewWatchdog.resume()
        if (!closed && provider != null && !captureInProgress && !state.ready) returnToPrimary()
    }

    fun returnToPrimary() { recoverPrimary("镜头切换已取消，已返回主摄", null) }

    private fun recoverPrimary(message: String, failed: Int?) {
        if (closed || captureInProgress) return
        val primary = mainLens ?: lastReady
        if (primary == null) { show(state.copy(ready = false, switching = false, message = "相机未恢复，请重新检测镜头")); return }
        if (failed != null && failed != primary) unavailable = unavailable + failed
        recoveryNotice = message
        switchTo(primary, force = true, recovering = true)
    }

    private fun previewStopped() {
        recordLensEvent("preview stalled generation=$generation current=${state.current}")
        previewReady = false
        if (state.current != mainLens) recoverPrimary("该镜头停止出帧，已返回主摄", state.current)
        else show(state.copy(ready = false, switching = false, message = "预览停止，请重新连接相机"))
    }

    private fun awaitPreview(equivalent: Int?) {
        previewReady = false
        frameGoal = heartbeat.snapshot().frames + 3
        show(state.copy(ready = false, current = equivalent?.takeIf { it != 0 }, switching = true, message = "等待镜头稳定…"))
    }

    fun setFilm(film: FilmRender) { renderer.film = film }

    fun setFrontCamera(front: Boolean): Boolean {
        if (closed || captureInProgress) return false
        if (frontCamera == front) return true
        val source = provider
        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        if (source != null && !runCatching { source.hasCamera(selector) }.getOrDefault(false)) return false
        frontCamera = front
        lastReady = null
        fallbackPrimary = null
        mainLens = null
        paths = emptyMap()
        unavailable = emptySet()
        show(state.copy(ready = false, current = null, available = emptySet(), exposure = Exposure.UNKNOWN))
        if (source != null) { scan(source); switchTo(mainLens ?: 0, force = true) }
        return true
    }

    fun setCompatibleZoom(enabled: Boolean) {
        if (captureInProgress || compatibleZoom == enabled) return
        compatibleZoom = enabled
        unavailable = emptySet()
        zoomRequest++
        updateAvailable()
        if (provider != null) switchTo(mainLens ?: 0, force = true)
    }

    private fun zoomFocals(): Set<Int> {
        val source = provider ?: return emptySet()
        val base = fallbackPrimary?.equivalent?.takeIf { it.isFinite() && it > 0 } ?: return emptySet()
        val info = runCatching { source.getCameraInfo(primarySelector) }.getOrNull() ?: return emptySet()
        val range = info.zoomState.value ?: return emptySet()
        return compatibleFocals(base, range.minZoomRatio, range.maxZoomRatio, paths.keys, paths.mapValues { it.value.first().equivalent })
    }

    private fun updateAvailable() {
        val native = paths.keys
        val equivalents = paths.mapValues { it.value.first().equivalent }
        show(state.copy(available = native, lensLabels = nativeLensLabels(native, mainLens, frontCamera, equivalents), lensEquivalents = equivalents))
    }

    private fun changeZoom(equivalent: Int?, nativeOnly: Boolean = false, onFailure: ((String) -> Unit)? = null): Boolean {
        val session = camera ?: return false
        val range = session.cameraInfo.zoomState.value
        zoomWait?.cancel(); zoomWait = null
        val request = ++zoomRequest
        previewReady = false
        frameGoal = Long.MAX_VALUE
        if (nativeOnly && (range == null || kotlin.math.abs(range.zoomRatio - 1f) < .001f)) {
            // CameraX resets zoom on an inactive camera. Do not wait for a redundant
            // native 1x request that some physical modules never acknowledge.
            zoomPending = false
            awaitPreview(equivalent)
            return true
        }
        if (range == null) return false
        val ratio = if (nativeOnly) 1f else {
            val base = fallbackPrimary?.equivalent?.takeIf { it.isFinite() && it > 0 } ?: return false
            if (equivalent == null || equivalent !in compatibleFocals(base, range.minZoomRatio, range.maxZoomRatio, paths.keys, paths.mapValues { it.value.first().equivalent })) return false
            ((paths[equivalent]?.firstOrNull()?.equivalent ?: equivalent.toDouble()) / base).toFloat().coerceIn(range.minZoomRatio, range.maxZoomRatio)
        }
        zoomPending = true
        show(state.copy(ready = false, switching = true, message = "正在打开镜头…"))
        fun failed(message: String) {
            zoomPending = false
            recordLensEvent("zoom failed request=$request target=$equivalent: $message")
            if (onFailure != null) onFailure(message) else recoverPrimary("该镜头未响应，已返回主摄", equivalent)
        }
        val future = runCatching { session.cameraControl.setZoomRatio(ratio) }.getOrElse {
            failed("变焦失败"); return true
        }
        val wait = CameraOperationGuard<Void>(handler, main, 1800,
            { !closed && request == zoomRequest && session == camera }, { result ->
                zoomWait = null
                zoomPending = false
                if (result.isSuccess) awaitPreview(equivalent)
                else failed(if (result.exceptionOrNull() is TimeoutException) "变焦等待超时" else "变焦失败")
            })
        zoomWait = wait
        wait.watch(future)
        return true
    }

    fun setExposureBias(value: Float) { if (!captureInProgress) metering.setBias(value) }

    fun setMetering(mode: MeteringMode, target: Pair<Float, Float>?) {
        metering.set(mode, target)
        renderer.requestMeteringSample(mode)
        if (state.ready && !captureInProgress) metering.apply()
    }

    fun start() {
        if (starting || closed || view.viewPort == null) return
        starting = true
        previewWatchdog.start()
        deviceRotation = view.display?.rotation ?: android.view.Surface.ROTATION_0
        if (orientationListener.canDetectOrientation()) orientationListener.enable()
        val task = ProcessCameraProvider.getInstance(context)
        task.addListener({
            if (closed) return@addListener
            runCatching { task.get() }.onSuccess {
                provider = it
                scan(it)
                switchTo(mainLens ?: 0)
            }.onFailure { show(state.copy(message = "无法打开相机")) }
        }, main)
    }

    fun rescanLenses() {
        if (closed || captureInProgress) return
        val source = provider ?: return
        unavailable = emptySet()
        scan(source)
        val preset = state.framingMm?.takeIf { it == 35 || it == 50 }?.let { state.framingFor(it) }
        val selected = preset?.lens ?: state.current?.takeIf { it in paths } ?: mainLens ?: 0
        switchTo(selected, force = true, frameMm = preset?.mm)
    }

    private fun scan(source: ProcessCameraProvider) {
        scannedSizes.clear()
        moduleDetails.clear()
        val manager = context.getSystemService(CameraManager::class.java)
        val facing = if (frontCamera) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
        val logical = source.availableCameraInfos.mapNotNull { info ->
            runCatching { if (info.lensFacing == facing) Camera2CameraInfo.from(info).cameraId to info else null }.getOrNull()
        }.toMap()
        val primary = runCatching { Camera2CameraInfo.from(source.getCameraInfo(primarySelector)).cameraId }.getOrNull() ?: logical.keys.firstOrNull()
        fallbackPrimary=null
        primaryIntrinsic=runCatching{logical[primary]?.intrinsicZoomRatio}.getOrNull()
        if(primary!=null)fallbackPrimary=toPath(runCatching{manager.getCameraCharacteristics(primary)}.getOrNull(),primary,null,
            alternate=logical[primary]?.let{Camera2CameraInfo.from(it)}) ?: CameraPath(primary,null,Double.NaN,Float.NaN)
        val report = mutableListOf("facing=${if (frontCamera) "front" else "back"}", "CameraX=${logical.keys.joinToString()}")
        val visibleIds = runCatching { manager.cameraIdList.toSet() }.getOrDefault(emptySet())
        report += "Camera2=${visibleIds.joinToString()}"
        val rearIds = visibleIds.filter { id -> runCatching {
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraSelector.LENS_FACING_BACK
        }.getOrDefault(false) }.toSet()
        val physicalSeen = mutableSetOf<String>()
        // Camera2 IDs excluded by CameraX are reported instead of silently disappearing.
        for (id in visibleIds - logical.keys) {
            runCatching {
                val metadata = manager.getCameraCharacteristics(id)
                if (metadata.get(CameraCharacteristics.LENS_FACING) == facing)
                    report += "id=$id not exposed by CameraX; capabilities=${metadata.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.joinToString()}"
            }.onFailure { report += "id=$id metadata denied: ${it.javaClass.simpleName}" }
        }
        val candidates = buildList {
            for ((parent, cameraInfo) in logical) {
                val metadata = runCatching { manager.getCameraCharacteristics(parent) }.getOrNull()
                val alternate = Camera2CameraInfo.from(cameraInfo)
                val standalone = toPath(metadata, parent, null, alternate = alternate,intrinsicRatio=runCatching{cameraInfo.intrinsicZoomRatio}.getOrNull())
                if (parent == primary) fallbackPrimary = standalone ?: CameraPath(parent, null, Double.NaN, Float.NaN)
                if (standalone != null) add(standalone) else report += "id=$parent: no public RGB JPEG/YUV path or optical metadata"
                // Query both public APIs; retain cached CameraX metadata when a vendor's
                // direct getCameraCharacteristics call fails for a physical-only ID.
                val physicalInfos = if (frontCamera) emptyMap() else runCatching {
                    cameraInfo.physicalCameraInfos.associateBy { Camera2CameraInfo.from(it).cameraId }
                }.getOrDefault(emptyMap())
                val physicalIds = if (frontCamera) emptySet() else
                    runCatching { metadata?.physicalCameraIds.orEmpty() }.getOrDefault(emptySet()) + physicalInfos.keys
                physicalSeen += physicalIds
                for (physical in physicalIds) {
                    val info = runCatching { manager.getCameraCharacteristics(physical) }.getOrNull()
                    val found = toPath(info, parent, physical, metadata,physicalInfos[physical]?.let{Camera2CameraInfo.from(it)},
                        runCatching{physicalInfos[physical]?.intrinsicZoomRatio}.getOrNull())
                    if (found != null) add(found) else report += "id=$parent/$physical: no public RGB JPEG/YUV path or optical metadata"
                }
            }
        }
        val extraTargets = if (checkExtraRearIds(android.os.Build.MANUFACTURER, android.os.Build.BRAND, frontCamera) && primary != null) {
            val range = runCatching { logical[primary]?.zoomState?.value }.getOrNull()
            val extra = (rearIds - logical.keys).mapNotNull { id ->
                // A physical-only path already has its own output on its parent.
                if (candidates.any { it.physical == id }) return@mapNotNull null
                runCatching { toPath(manager.getCameraCharacteristics(id), id, null) }.getOrNull()
            }
            xiaomiTeleTargets(fallbackPrimary, candidates, extra, range?.minZoomRatio, range?.maxZoomRatio)
                .also { report += "Rear Camera2-only tele candidates=${it.map { lens -> lens.parent }} zoom=${range?.minZoomRatio}..${range?.maxZoomRatio}" }
        } else emptyList()
        logicalOnlyIds = extraTargets.map { it.parent }.toSet()
        val catalog = candidates + extraTargets
        paths = lensPaths(catalog)
        mainLens = fallbackPrimary?.let { primaryPath ->
            paths.entries.firstOrNull { primaryPath in it.value }?.key
        }
        report += moduleDetails.values
        report += catalog.map { "logical=${it.parent} physical=${it.physical ?: "auto"} eq=${"%.1f".format(Locale.US, it.equivalent)}mm focal=${it.focal}mm" }
        diagnosticCatalog = report.joinToString("\n")
        val switchable = runCatching { source.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) && source.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
        show(state.copy(diagnostics = diagnosticCatalog, canSwitchCamera = switchable,
            visibility = CameraVisibility(true, visibleIds, rearIds, physicalSeen, mainLens, frontCamera)))
        updateAvailable()
    }

    private fun toPath(info: CameraCharacteristics?, parent: String, physical: String?, fallback: CameraCharacteristics? = null,
        alternate: Camera2CameraInfo? = null,intrinsicRatio: Float?=null): CameraPath? {
        fun <T> read(key: CameraCharacteristics.Key<T>): T? = runCatching { info?.get(key) }.getOrNull()
            ?: runCatching { alternate?.getCameraCharacteristic(key) }.getOrNull()
        val ownMap = read(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val fullMap = if (android.os.Build.VERSION.SDK_INT >= 31)
            read(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION) else null
        val sizes = CaptureCapabilities.fromMaps(ownMap, fullMap)
        val ownJpeg = sizes.ordinary
        val ownYuv = sizes.ordinaryYuv
        scannedSizes[parent to physical] = sizes
        moduleDetails[parent to physical] = "metadata=$parent/${physical ?: "auto"} orientation=${read(CameraCharacteristics.SENSOR_ORIENTATION)} " +
            "sensor=${read(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)} apertures=${read(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.joinToString()} " +
            "jpegMax=${ownJpeg.maxByOrNull { it.width.toLong()*it.height }} yuvMax=${ownYuv.maxByOrNull { it.width.toLong()*it.height }} maxOutput=${sizes.target}"
        val capabilities = read(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
        if (read(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT) == CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT_NIR) return null
        if (CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT in capabilities &&
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE !in capabilities && ownJpeg.isEmpty()) return null
        val parentJpeg = runCatching { fallback?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.let {
            !it.getOutputSizes(ImageFormat.JPEG).isNullOrEmpty() || !it.getHighResolutionOutputSizes(ImageFormat.JPEG).isNullOrEmpty()
        } == true }.getOrDefault(false)
        if (sizes.target == null && !parentJpeg) return null
        val sensor = read(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val focal = read(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull { it.isFinite() && it > 0 }
        val intrinsics = read(CameraCharacteristics.LENS_INTRINSIC_CALIBRATION)
        val array = read(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE)
            ?: read(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val pixelArray=read(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val equivalent = cameraEquivalent(focal, sensor?.width, sensor?.height,
            intrinsics?.getOrNull(0), intrinsics?.getOrNull(1), array?.width() ?: pixelArray?.width, array?.height() ?: pixelArray?.height)
            ?: intrinsicLensEquivalent(fallbackPrimary?.equivalent,intrinsicRatio,primaryIntrinsic)
            ?: if(!frontCamera)missingLensEquivalent(android.os.Build.MANUFACTURER,android.os.Build.MODEL,android.os.Build.DEVICE,
                focal,read(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES),fallbackPrimary?.focal) else null
        // A public RGB module remains selectable when only its FOV metadata is missing.
        // NaN is an unknown field of view, never a manufactured equivalent focal length.
        if(equivalent==null && focal==null)return null
        return CameraPath(parent, physical,equivalent ?: Double.NaN,focal ?: Float.NaN)
    }

    private fun setFraming(value: LensFraming) {
        framing = value
        renderer.previewFraction = value.fraction
        metering.setFraming(value.fraction)
    }

    fun chooseFraming(mm: Int) {
        if (mm != 35 && mm != 50 && state.cropOffers.none { state.teleCrop(it)?.mm == mm }) return
        val choice = state.framingFor(mm, unavailable) ?: return
        switchTo(choice.lens, frameMm = mm)
    }

    fun switchTo(equiv: Int, force: Boolean = false, recovering: Boolean = false, frameMm: Int? = null) {
        if (closed || captureInProgress) return
        val next = if (frameMm == null) LensFraming(equiv, null)
            else state.framingFor(frameMm, unavailable)?.takeIf { it.lens == equiv } ?: return
        if (!force && state.ready && state.current == equiv) {
            // Software framing never touches the CameraX zoom ratio or the optical lock.
            if (next != framing) { setFraming(next); show(state) }
            return
        }
        val source = provider ?: return
        // A failed attempt does not erase real hardware from the catalogue. Explicit taps retry it.
        if (!force && !recovering && equiv in unavailable) { unavailable = unavailable - equiv; updateAvailable() }
        val isTele = state.isTelephoto(equiv)
        val targets = paths[equiv].orEmpty().takeUnless { equiv in unavailable }.orEmpty()
        val logicalAvailable = !recovering && equiv != mainLens && equiv in zoomFocals()
        val candidates = when {
            recovering -> listOfNotNull(fallbackPrimary?.let { CameraRoute(it) })
            targets.any { it.parent in logicalOnlyIds } || (xiaomiRear && isTele) -> xiaomiTeleRoutes(targets, fallbackPrimary, logicalAvailable, logicalOnlyIds, compatibleZoom)
            else -> cameraRoutes(targets, fallbackPrimary, logicalAvailable,
                compatibleZoom || preferAutomaticLogicalRoute(android.os.Build.MANUFACTURER))
        }
            .ifEmpty { if (equiv == 0 || equiv == mainLens) listOfNotNull(fallbackPrimary?.let { CameraRoute(it) }) else emptyList() }
            .preferLargestNative(preferResolution = !compatibleZoom) { scannedSizes[it.parent to it.physical] }

        if (candidates.isEmpty()) {
            if (targets.any { it.parent in logicalOnlyIds }) recoverPrimary("未确认目标镜头，已返回主摄", equiv)
            return
        }
        setFraming(next)
        zoomWait?.cancel(); zoomWait = null
        switchTimeout?.let(handler::removeCallbacks)
        zoomRequest++
        val request = ++attempt
        val auxiliary = mainLens != null && equiv != mainLens
        val initialProfile = initialLensProfile(auxiliary, recovering)
        val expiresAt = SystemClock.elapsedRealtime() + if (auxiliary) 16000L else 18000L
        if (!recovering) recoveryNotice = null
        fun failed(message: String) {
            if (closed || request != attempt) return
            zoomWait?.cancel(); zoomWait = null; zoomPending = false
            switchTimeout?.let(handler::removeCallbacks); switchTimeout = null
            if (!foreground()) {
                show(state.copy(ready = false, switching = false, message = "返回相机后重新连接")); return
            }
            recordLensEvent("switch failed target=$equiv: $message")
            if (auxiliary && framing.mm != null) {
                val mm = framing.mm!!
                unavailable = unavailable + equiv
                val backup = state.framingFor(mm, unavailable)
                if (backup != null) switchTo(backup.lens, force = true, frameMm = mm)
                else recoverPrimary("未确认目标镜头，已返回主摄", equiv)
            } else if (auxiliary) recoverPrimary("未确认目标镜头，已返回主摄", equiv)
            else { previewReady = false; show(state.copy(ready = false, switching = false, message = "相机未恢复，请重新连接相机")) }
        }
        switchTimeout = Runnable { if (!closed && request == attempt && !state.ready) failed("镜头切换超时") }
            .also { handler.postDelayed(it, expiresAt - SystemClock.elapsedRealtime()) }
        fun tryNext(index: Int, profile: LensCaptureProfile = initialProfile, staging: Boolean = false) {
            if (closed || request != attempt) return
            if (SystemClock.elapsedRealtime() >= expiresAt) { failed("镜头切换超时"); return }
            val route = candidates.getOrNull(index) ?: run { failed("已尝试可用连接方式"); return }
            val selected = route.path
            val useCompatible = route.logicalZoom
            val expectedOptics = paths[equiv].orEmpty()
            fun retry(message: String, skipProfile: Boolean = false) {
                if (closed || request != attempt) return
                if (!foreground()) { failed(message); return }
                recordLensEvent("failed=${selected.parent}/${selected.physical ?: "auto"} profile=$profile zoom=$useCompatible: $message")
                val reduced = if (skipProfile || staging) null else profile.reduced()
                if (reduced != null) tryNext(index, reduced)
                else if(!skipProfile && !staging)tryNext(index,LensCaptureProfile.SMALL_PREVIEW,true)
                else tryNext(index + 1)
            }
            zoomWait?.cancel(); zoomWait = null
            previewReady = false; zoomPending = false
            val target = if (useCompatible || isTele) OpticalTarget(route, expectedOptics,
                paths.filterKeys { it != equiv }.values.flatten()) else null
            opticalTarget = target
            val lock = OpticalLock(target)
            opticalLock = lock
            frameReadings.evictAll()
            frameGeneration = -1; frameGoal = Long.MAX_VALUE
            camera = null; metering.bind(null); capture = null; video = null; active = null
            val token = ++generation
            heartbeat.begin(token, SystemClock.elapsedRealtime())
            frameNoticePending.set(false)
            sessionFailure = { if (generation == token) retry(it) }
            show(state.copy(ready = false, switching = true, current = equiv.takeIf { it != 0 },
                available = paths.keys, exposure = Exposure.UNKNOWN, stillSize = null, maximumSize = null, maximumMode = "",
                metering = MeteringStatus.WAITING, lensNotice = null, message = "正在打开镜头…"))
            val selector = CameraSelector.Builder().addCameraFilter { infos -> infos.filter { Camera2CameraInfo.from(it).cameraId == selected.parent } }
                .apply { selected.physical?.let { setPhysicalCameraId(it) } }.build()
            val previewSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(if (movieMode) AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY else AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            if (profile != LensCaptureProfile.FULL) previewSelector
                .setAllowedResolutionMode(ResolutionSelector.PREFER_CAPTURE_RATE_OVER_HIGHER_RESOLUTION)
                .setResolutionStrategy(ResolutionStrategy(profile.previewSize ?: Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                .setResolutionFilter { sizes, _ -> sizes.filter { profile.previewMaximumPixels == null || it.width.toLong() * it.height <= profile.previewMaximumPixels } }
            val previewBuilder = Preview.Builder().setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY).setResolutionSelector(previewSelector.build())
            selected.physical?.let { Camera2Interop.Extender(previewBuilder).setPhysicalCameraId(it) }
            Camera2Interop.Extender(previewBuilder).setSessionStateCallback(object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) { main.execute {
                    if (!closed && generation == token) recordLensEvent("session configured ${selected.parent}/${selected.physical ?: "auto"} preview=$profile")
                } }
                override fun onConfigureFailed(session: CameraCaptureSession) { main.execute {
                    if (!closed && generation == token) recordLensEvent("session CONFIGURE_FAILED ${selected.parent}/${selected.physical ?: "auto"} preview=$profile maximumJpeg=$requestedJpegMaximum")
                } }
            })
            Camera2Interop.Extender(previewBuilder).setSessionCaptureCallback(object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(session: CameraCaptureSession, captureRequest: android.hardware.camera2.CaptureRequest, result: TotalCaptureResult) {
                    val ae = when (result.get(CaptureResult.CONTROL_AE_STATE)) {
                        CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED -> Exposure.LOW
                        CaptureResult.CONTROL_AE_STATE_CONVERGED, CaptureResult.CONTROL_AE_STATE_LOCKED -> Exposure.READY
                        CaptureResult.CONTROL_AE_STATE_SEARCHING, CaptureResult.CONTROL_AE_STATE_PRECAPTURE -> Exposure.METERING
                        else -> Exposure.UNKNOWN
                    }
                    val crop = result.get(CaptureResult.SCALER_CROP_REGION)
                    val physicalId = result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID)
                    @Suppress("DEPRECATION")
                    val physicalResults = result.physicalCameraResults
                    val outputResult = selected.physical?.let { physicalResults[it] } ?: result
                    val focal = outputResult.get(CaptureResult.LENS_FOCAL_LENGTH)
                    val reading = LensReading(physicalId, focal, selected.physical?.takeIf { it in physicalResults })
                    if (target != null) result.get(CaptureResult.SENSOR_TIMESTAMP)?.let { frameReadings.put(it, reading) }
                    val actualZoom = result.get(CaptureResult.CONTROL_ZOOM_RATIO)
                    val exposureNs = outputResult.get(CaptureResult.SENSOR_EXPOSURE_TIME)
                    val sensorIso = outputResult.get(CaptureResult.SENSOR_SENSITIVITY)
                    main.execute {
                        if (!closed && generation == token) {
                            if (target != null && !zoomPending && !captureInProgress) {
                                val wasConfirmed = lock.confirmed
                                lock.observe(reading)
                                if (!wasConfirmed && lock.confirmed)
                                    recordLensEvent("confirmed target=$equiv id=$physicalId output=${reading.outputId} focal=$focal")
                                if (wasConfirmed && !lock.confirmed && previewReady) {
                                    recordLensEvent("lost target=$equiv id=$physicalId focal=$focal")
                                    awaitPreview(equiv)
                                    handler.postDelayed({
                                        if (!closed && generation == token && !previewReady && !captureInProgress)
                                            retry("实际镜头已改变", skipProfile = true)
                                    }, 1200L)
                                }
                            }
                            if (ae != state.exposure) show(state.copy(exposure = ae))
                            if (!captureInProgress) metering.onFrame(crop,
                                outputResult.get(CaptureResult.CONTROL_AE_REGIONS) ?: result.get(CaptureResult.CONTROL_AE_REGIONS),
                                result.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION))
                            if (android.os.SystemClock.elapsedRealtime() - diagnosticAt > 1200) {
                                diagnosticAt = android.os.SystemClock.elapsedRealtime()
                                show(state.copy(diagnostics = "mode=${if (useCompatible) "logical zoom" else "physical"}\nrequested=${selected.parent}/${selected.physical ?: "auto"}\nactivePhysical=${physicalId ?: "not reported"}\nphysicalResults=${physicalResults.keys.joinToString().ifBlank { "not reported" }}\nfocal=${focal ?: "not reported"}mm zoom=${actualZoom ?: 1f}\nexposureNs=$exposureNs sensorIso=$sensorIso stillRotation=$deviceRotation profile=$profile\n" + metering.diagnostics + diagnosticCatalog))
                            }
                        }
                    }
                }
            })
            val preview = previewBuilder.build().also { it.setSurfaceProvider(view.surfaceProvider) }
            val scanned = scannedSizes[selected.parent to selected.physical] ?: CaptureCapabilities(emptyList(), emptyList())
            val capabilities = scanned.merged(runCatching { CaptureCapabilities.read(context,selected) }.getOrNull())
            val supportedJpeg = capabilities.ordinary.filter { it.width > 0 && it.height > 0 }.toSet().ifEmpty { null }
            requestedJpegMaximum = supportedJpeg?.maxByOrNull { it.width.toLong() * it.height }
            // ImageCapture's public default is unmirrored; only preview opts into front-camera mirroring.
            val stillBuilder = ImageCapture.Builder().setJpegQuality(PHOTO_JPEG_QUALITY).setTargetRotation(deviceRotation)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setResolutionSelector(ResolutionSelector.Builder()
                    .setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .setResolutionFilter { sizes, _ ->
                        // A small staging surface is safe only when a separate full-size capture is known.
                        if (staging && capabilities.target != null)
                            sizes.filter { it.width > 0 && it.height > 0 }.sortedBy { it.width.toLong()*it.height }.take(1)
                        else compatibleStillSizes(sizes, supportedJpeg, profile)
                    }.build())
            recordLensEvent("request=${selected.parent}/${selected.physical ?: "auto"} targetJpeg=${supportedJpeg?.maxByOrNull { it.width.toLong() * it.height } ?: "CameraX maximum"} preview=$profile staging=$staging maximum=${capabilities.target}")
            selected.physical?.let { Camera2Interop.Extender(stillBuilder).setPhysicalCameraId(it) }
            // Bind exactly one capture use case. Photo sessions keep the original high-res selector.
            val still = if (movieMode) null else stillBuilder.build()
            val clip = if (movieMode) movieCapture(profile != LensCaptureProfile.FULL).also {
                it.targetRotation = deviceRotation
            } else null
            frameGeneration = token
            runCatching {
                val group = UseCaseGroup.Builder().addUseCase(preview)
                    .addUseCase(still ?: checkNotNull(clip))
                    .addEffect(renderer.effect(token, clip != null)).build()
                source.unbindAll()
                source.bindToLifecycle(lifecycle, selector, group)
            }.onSuccess {
                if (closed || request != attempt || generation != token) return@onSuccess
                camera = it
                val physicalLimit = selected.physical?.let { id -> runCatching {
                    context.getSystemService(CameraManager::class.java).getCameraCharacteristics(id).get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE)
                }.getOrNull() }
                metering.bind(it, physicalLimit); active = selected; capture = still; video = clip; activeCapabilities = capabilities
                show(state.copy(stillSize = still?.resolutionInfo?.resolution,
                    maximumSize = capabilities.target?.size ?: requestedJpegMaximum,
                    maximumMode = capabilities.target?.let { target -> "${target.mode}/${if(target.format==ImageFormat.JPEG)"JPEG" else "YUV"}" }.orEmpty(),
                    photoRotation = it.cameraInfo.getSensorRotationDegrees(view.display?.rotation ?: android.view.Surface.ROTATION_0)))
                updateAvailable()
                val zoomStarted = changeZoom(equiv, nativeOnly = !useCompatible,
                    onFailure = { reason -> retry(reason, skipProfile = true) })
                if (!zoomStarted) { retry("变焦不可用", skipProfile = true); return@onSuccess }
                handler.postDelayed({
                    if (!closed && request == attempt && generation == token && !previewReady && !captureInProgress) {
                        if (!lock.confirmed && heartbeat.snapshot().frames >= 3)
                            retry("目标镜头未确认", skipProfile = true)
                        else retry("镜头没有持续输出画面")
                    }
                }, minOf(if (auxiliary && candidates.size > 1) 2500L else 5000L, maxOf(1L, expiresAt - SystemClock.elapsedRealtime())))
            }.onFailure { error -> retry("${error.javaClass.simpleName}: ${error.message ?: "相机组合不支持"}") }
        }
        // Each different lens needs its own callback, expected optics and timeout.
        // Reusing the previous logical camera here used to inherit the main camera's ready flag.
        tryNext(0)
    }

    fun focus(x: Float, y: Float) {
        if (!state.ready || captureInProgress || view.width == 0 || view.height == 0) return
        runCatching {
            val point = view.meteringPointFactory.createPoint(sensorPoint(x, view.width.toFloat(), framing.fraction),
                sensorPoint(y, view.height.toFloat(), framing.fraction))
            camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                .setAutoCancelDuration(3, TimeUnit.SECONDS).build())
        }
    }

    fun shoot(film: FilmRender, edge: FilmEdge?, imprint: DateImprint?, onExposed: () -> Unit, onDone: (Result<SavedFrame>) -> Unit): Boolean {
        val session = capture ?: return false
        if (!state.ready || !opticalLock.confirmed || captureInProgress || closed) return false
        captureInProgress = true
        val path = active
        val selectedFrame = framing
        val proof = opticalTarget
        val equivalent = if (selectedFrame.simulated) selectedFrame.mm?.toDouble() else state.lensEquivalents[state.current]
        val target = activeCapabilities?.target ?: requestedJpegMaximum?.let { CaptureTarget(it,CapturePixelMode.DEFAULT) }
        val expectedMaximum = target?.size ?: requestedJpegMaximum ?: session.resolutionInfo?.resolution
        val physicalOrientationDiffers = path?.physical?.let { physical -> runCatching {
            val manager = context.getSystemService(CameraManager::class.java)
            manager.getCameraCharacteristics(physical).get(CameraCharacteristics.SENSOR_ORIENTATION) !=
                manager.getCameraCharacteristics(path.parent).get(CameraCharacteristics.SENSOR_ORIENTATION)
        }.getOrDefault(false) } ?: false
        val useFullSensor = target!=null && (target.mode==CapturePixelMode.MAXIMUM || target.format != ImageFormat.JPEG ||
            physicalOrientationDiffers ||
            session.resolutionInfo?.resolution?.let { jpegMeetsMaximum(it, target.size) } != true)
        fun done(result: Result<SavedFrame>) = main.execute {
            captureInProgress = false
            nativeCapture=null
            previewWatchdog.resume()
            if (!closed) capture?.targetRotation = deviceRotation
            if (!closed) {
                result.onSuccess { saved ->
                    val report = "lens=${path?.parent}/${path?.physical ?: "auto"} target=$expectedMaximum " +
                        "mode=${state.maximumMode} framing=${selectedFrame.mm ?: "native"} " +
                        "fraction=${selectedFrame.fraction} saved=${saved.width}x${saved.height}"
                    show(state.copy(lastCaptureSummary = report, lastSavedSize = Size(saved.width, saved.height)))
                }
                onDone(result)
            }
            if (!closed && result.exceptionOrNull() is LensMismatch)
                recoverPrimary("未确认目标镜头，已返回主摄", state.current)
            else if (!closed && useFullSensor) state.current?.let { switchTo(it, force = true, frameMm = selectedFrame.mm) }
            if (detached) release()
        }
        fun exposed() { main.execute { if (!closed) onExposed() } }
        fun process(frame: CapturedJpeg, reading: LensReading?) {
            if (proof != null) {
                val exifFocal = frame.exif?.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, Double.NaN)?.toFloat()
                val accepted = proof.acceptsStill(reading, exifFocal)
                main.execute { if (!closed) recordLensEvent("still optics=$reading exifFocal=$exifFocal accepted=$accepted") }
                if (!accepted) { done(Result.failure(LensMismatch())); return }
            }
            val transform=PhotoTransform.from(frame.rotation,frame.exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION,0),frame.normalExifUpright)
            val output=runCatching{File.createTempFile("rendered-", ".jpg",context.cacheDir)}.getOrElse{done(Result.failure(it));return}
            renderer.renderToFile(frame.bytes, transform, film, edge, imprint, output, selectedFrame.fraction) { result ->
                io.execute { done(result.mapCatching { filtered -> publishPhoto(context, filtered, frame.exif, equivalent, path, film) }) }
            }
        }
        if(useFullSensor && path!=null) {
            val zoom=camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1f
            val rotation=runCatching {
                val info=context.getSystemService(CameraManager::class.java).getCameraCharacteristics(path.physical ?: path.parent)
                val sensor=info.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
                jpegRotationForSensor(sensor,deviceRotation,frontCamera)
            }.getOrDefault(0)
            val ev=state.meteringEv?.let { if(state.exposureRange.step>0)(it/state.exposureRange.step).toInt() else 0 } ?: 0
            ++generation;frameGeneration=-1;sessionFailure=null;switchTimeout?.let(handler::removeCallbacks)
            provider?.unbindAll()
            show(state.copy(ready=false,switching=true,message="正在拍摄最高像素…"))
            fun startNative(output: CaptureTarget, alternate: CaptureTarget?) {
                if (closed) { done(Result.failure(java.util.concurrent.CancellationException())); return }
                nativeCapture=fullSensorBackend.capture(path,output,rotation,ev,zoom,::exposed) { result ->
                    result.onSuccess { source ->
                        io.execute { runCatching { checkedJpeg(source.bytes,source.rotation,expectedMaximum).also { frame ->
                            source.metadata.forEach { (tag,value) -> frame.exif?.setAttribute(tag,value) }
                        } }
                            .onSuccess { process(it, source.optics) }.onFailure { done(Result.failure(it)) } }
                    }.onFailure { error ->
                        // onConfigureFailed occurs before exposure. Never shoot twice after a shutter event.
                        if (alternate != null && error.cause is OutputConfigurationRejected) {
                            main.execute {
                                recordLensEvent("configuration rejected=$output retry=$alternate")
                                show(state.copy(maximumMode = "${alternate.mode}/${if (alternate.format == ImageFormat.JPEG) "JPEG" else "YUV"}"))
                                startNative(alternate, null)
                            }
                        } else done(Result.failure(error))
                    }
                }
            }
            handler.postDelayed({ startNative(target, activeCapabilities?.alternateFor(target)) }, 300)
            return true
        }
        try {
            session.takePicture(io, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureStarted() {
                    exposed()
                }
                override fun onCaptureSuccess(image: ImageProxy) {
                    val timestamp = image.imageInfo.timestamp
                    val captured = runCatching { image.use { readJpeg(it, expectedMaximum) } }
                    val frame = captured.getOrElse { done(Result.failure(it)); return }
                    process(frame, frameReadings.get(timestamp))
                }
                override fun onError(exception: ImageCaptureException) { done(Result.failure(exception)) }
            })
        } catch (error: Exception) {
            captureInProgress = false
            return false
        }
        return true
    }


    private fun readJpeg(image: ImageProxy, expectedMaximum: Size?): CapturedJpeg {
        require(image.format == ImageFormat.JPEG) { "相机没有返回 JPEG" }
        val buffer = image.planes.first().buffer
        val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
        return checkedJpeg(bytes,image.imageInfo.rotationDegrees,expectedMaximum,normalExifUpright=false)
    }
    private fun checkedJpeg(bytes: ByteArray,rotation: Int,expectedMaximum: Size?,normalExifUpright: Boolean=true): CapturedJpeg {
        val dimensions = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dimensions)
        val actual = Size(dimensions.outWidth, dimensions.outHeight)
        main.execute { if (!closed) recordLensEvent("JPEG actual=$actual expectedMaximum=$expectedMaximum") }
        if (!jpegMeetsMaximum(actual, expectedMaximum)) throw MaximumResolutionException()
        return CapturedJpeg(bytes, rotation,
            runCatching { ExifInterface(bytes.inputStream()) }.getOrNull(),normalExifUpright)
    }

    private fun show(updated: CameraState) {
        state = updated.copy(deviceRotation = deviceRotation, frontCamera = frontCamera,
            framingMm = framing.mm, cropFraction = framing.fraction, cropOffers = unavailable)
        onState(state)
    }

    fun close() {
        closed = true
        zoomWait?.cancel(); zoomWait = null
        heartbeat.stop(); previewWatchdog.stop()
        orientationListener.disable()
        nativeCapture?.close();nativeCapture=null
        detached = true
        metering.close()
        provider?.unbindAll()
        handler.removeCallbacksAndMessages(null)
        if (!captureInProgress) release()
    }

    private fun release() { renderer.close(); io.shutdown() }

    private data class CapturedJpeg(val bytes: ByteArray, val rotation: Int, val exif: ExifInterface?,val normalExifUpright: Boolean=true)
}

enum class Exposure { UNKNOWN, METERING, READY, LOW }
data class CameraState(val ready: Boolean = false, val current: Int? = null, val available: Set<Int> = emptySet(),
    val message: String? = null, val exposure: Exposure = Exposure.UNKNOWN, val stillSize: Size? = null,
    val metering: MeteringStatus = MeteringStatus.WAITING, val meteringEv: Float? = null,
    val photoRotation: Int = 90, val diagnostics: String = "", val deviceRotation: Int = 0,
    val frontCamera: Boolean = false, val canSwitchCamera: Boolean = false, val lensLabels: Map<Int, String> = emptyMap(),
    val switching: Boolean = false, val lensNotice: String? = null, val visibility: CameraVisibility = CameraVisibility(), val lensEquivalents: Map<Int, Double> = emptyMap(), val exposureRange: ExposureDialRange = ExposureDialRange(),
    val maximumSize: Size? = null, val maximumMode: String = "", val lastCaptureSummary: String = "", val lastSavedSize: Size? = null,
    val framingMm: Int? = null, val cropFraction: Double = 1.0, val cropOffers: Set<Int> = emptySet())
data class SavedFrame(val uri: Uri, val width: Int, val height: Int)
