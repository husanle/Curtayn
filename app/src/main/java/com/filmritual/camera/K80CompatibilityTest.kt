package com.filmritual.camera

import android.content.Context
import android.content.Intent
import android.os.Build

data class CameraVisibility(val scanned: Boolean = false, val publicIds: Set<String> = emptySet(),
    val rearIds: Set<String> = emptySet(), val physicalIds: Set<String> = emptySet(), val mainFocal: Int? = null)

internal enum class K80ProbeResult(val title: String) {
    WAITING("等待相机检测"), MAIN_ONLY("仍只检测到主摄"), METADATA_ONLY("返回了更多相机信息，超广角尚不可选"),
    WIDE_CANDIDATE("发现超广角候选，可以点击测试"), WIDE_SELECTED("已选超广角候选，请确认画面变宽")
}

internal fun k80WideCandidate(camera: CameraState): Int? {
    val main = camera.visibility.mainFocal?.takeIf { it > 0 } ?: return null
    return camera.available.filter { it > 0 && it <= main * .83 }.minOrNull()
}

internal fun k80ProbeResult(camera: CameraState): K80ProbeResult {
    if (!camera.visibility.scanned) return K80ProbeResult.WAITING
    val wide = k80WideCandidate(camera)
    return when {
        wide != null && camera.current == wide && camera.ready -> K80ProbeResult.WIDE_SELECTED
        wide != null -> K80ProbeResult.WIDE_CANDIDATE
        camera.visibility.rearIds.size > 1 || camera.visibility.physicalIds.isNotEmpty() -> K80ProbeResult.METADATA_ONLY
        else -> K80ProbeResult.MAIN_ONLY
    }
}

internal fun k80ShortReport(camera: CameraState, packageName: String): String =
    "K80 测试 T1：${k80ProbeResult(camera).title}；后摄=${camera.visibility.rearIds.size}；" +
        "可选视角=${camera.available.size}；Camera2=${camera.visibility.publicIds.sorted().joinToString().ifBlank { "无" }}；" +
        "physical=${camera.visibility.physicalIds.sorted().joinToString().ifBlank { "无" }}；包名=$packageName"

internal fun k80FullReport(context: Context, camera: CameraState, compatibleZoom: Boolean): String =
    context.getString(R.string.app_name) + " " + context.packageManager.getPackageInfo(context.packageName, 0).versionName + "\n" +
        k80ShortReport(camera, context.packageName) + "\n" +
        Build.MANUFACTURER + " " + Build.MODEL + "\nAndroid " + Build.VERSION.RELEASE + " / " + Build.DISPLAY + "\n" +
        "preferredMode=${if (compatibleZoom) "logical" else "direct"} ready=${camera.ready}\n" +
        "current=${camera.current} available=${camera.available.sorted()} main=${camera.visibility.mainFocal}\n" +
        camera.diagnostics + "\n\nThis experimental build uses an alternate application ID for an auxiliary-camera access test. " +
        "A discovered candidate is not proof that its preview or JPEG uses the intended sensor."

internal fun k80ReportShareIntent(report: String): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Curtayn K80 compatibility test")
        putExtra(Intent.EXTRA_TEXT, report)
    }
