package com.filmritual.camera

import android.content.Context
import android.content.Intent
import android.os.Build

/** Only IDs and geometry returned by the public APIs; never guessed camera IDs. */
data class CameraVisibility(val scanned: Boolean = false, val publicIds: Set<String> = emptySet(),
    val rearIds: Set<String> = emptySet(), val physicalIds: Set<String> = emptySet(),
    val mainFocal: Int? = null, val front: Boolean = false)

internal enum class CameraProbeResult(val title: String) {
    WAITING("等待相机检测"), FRONT("当前为前置相机，请切回后摄检测"), MAIN_ONLY("仍只检测到主摄"),
    METADATA_ONLY("返回了更多相机信息，副摄尚不可选"),
    CANDIDATE("发现副摄候选，可以点击测试"), SELECTED("已选副摄候选，请确认画面视角")
}
internal fun cameraWideCandidate(camera: CameraState): Int? {
    val main = camera.visibility.mainFocal?.takeIf { !camera.visibility.front && (camera.lensEquivalents[it] ?: it.toDouble()) > 0 } ?: return null
    val mainView = camera.lensEquivalents[main] ?: main.toDouble()
    return camera.available.filter { (camera.lensEquivalents[it] ?: it.toDouble()).let { view -> view > 0 && view <= mainView * .83 } }
        .minByOrNull { camera.lensEquivalents[it] ?: it.toDouble() }
}
internal fun cameraTeleCandidate(camera: CameraState): Int? {
    val main = camera.visibility.mainFocal?.takeIf { !camera.visibility.front && (camera.lensEquivalents[it] ?: it.toDouble()) > 0 } ?: return null
    val mainView = camera.lensEquivalents[main] ?: main.toDouble()
    return camera.available.filter { (camera.lensEquivalents[it] ?: it.toDouble()) >= mainView * 1.4 }
        .minByOrNull { camera.lensEquivalents[it] ?: it.toDouble() }
}
internal fun cameraUnclassifiedCandidate(camera: CameraState): Int? =
    camera.available.firstOrNull{!camera.visibility.front && it!=camera.visibility.mainFocal && camera.lensEquivalents[it]?.isNaN()==true}
internal fun cameraProbeResult(camera: CameraState): CameraProbeResult {
    if (!camera.visibility.scanned) return CameraProbeResult.WAITING
    if (camera.visibility.front) return CameraProbeResult.FRONT
    val candidates = listOfNotNull(cameraWideCandidate(camera), cameraTeleCandidate(camera),cameraUnclassifiedCandidate(camera))
    return when {
        camera.ready && camera.current in candidates -> CameraProbeResult.SELECTED
        candidates.isNotEmpty() -> CameraProbeResult.CANDIDATE
        camera.visibility.rearIds.size > 1 || camera.visibility.physicalIds.isNotEmpty() -> CameraProbeResult.METADATA_ONLY
        else -> CameraProbeResult.MAIN_ONLY
    }
}
internal fun cameraShortReport(camera: CameraState, packageName: String): String =
    "Curtayn：${cameraProbeResult(camera).title}；后摄=${camera.visibility.rearIds.size}；" +
        "可选视角=${camera.available.size}；Camera2=${camera.visibility.publicIds.sorted().joinToString().ifBlank { "无" }}；" +
        "physical=${camera.visibility.physicalIds.sorted().joinToString().ifBlank { "无" }}；包名=$packageName" +
        (camera.maximumSize?.let { "；当前上限=$it" } ?: "") +
        camera.lastSavedSize?.let { "；上次成片=$it" }.orEmpty()

internal fun cameraFullReport(context: Context, camera: CameraState, compatibleZoom: Boolean): String =
    context.getString(R.string.app_name) + " " + context.packageManager.getPackageInfo(context.packageName, 0).versionName + "\n" +
        cameraShortReport(camera, context.packageName) + "\n" +
        Build.MANUFACTURER + " " + Build.MODEL + "\nAndroid " + Build.VERSION.RELEASE + " / " + Build.DISPLAY + "\n" +
        "preferredMode=${if (compatibleZoom) "logical" else "direct"} ready=${camera.ready} switching=${camera.switching}\n" +
        "current=${camera.current} available=${camera.available.sorted()} main=${camera.visibility.mainFocal} views=${camera.lensEquivalents}\n" +
        "framingMm=${camera.framingMm ?: "native"} nativeFraction=${camera.cropFraction} unavailable=${camera.cropOffers}\n" +
        "maximum=${camera.maximumSize} mode=${camera.maximumMode} lastCapture=${camera.lastCaptureSummary}\n" +
        camera.diagnostics + "\n\nA discovered candidate is not proof that its preview or JPEG uses the intended sensor. " +
        "Please compare the actual field of view. No photos or location data are included."

internal fun cameraReportShareIntent(report: String): Intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_SUBJECT, "Curtayn lens compatibility report")
    putExtra(Intent.EXTRA_TEXT, report)
}
