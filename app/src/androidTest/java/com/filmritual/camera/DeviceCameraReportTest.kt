package com.filmritual.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Read-only capability inventory: never opens a camera or captures the user's surroundings. */
@RunWith(AndroidJUnit4::class)
class DeviceCameraReportTest {
    @Test fun writePublicCameraCapabilitiesWithoutOpeningAnyCamera() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val manager=context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val seen=linkedSetOf<String>();val entries=JSONArray()
        fun add(id: String,parent: String?) {
            if(!seen.add(id))return
            val row=JSONObject().put("id",id).put("parent",parent)
            runCatching {
                val info=manager.getCameraCharacteristics(id)
                row.put("facing",info.get(CameraCharacteristics.LENS_FACING))
                row.put("focalLengths",JSONArray(info.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList().orEmpty()))
                row.put("sensorSize",info.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)?.toString())
                row.put("sensorActiveArray",info.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)?.toShortString())
                row.put("capabilities",JSONArray(info.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toList().orEmpty()))
                val modes=listOf("normal" to info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)) +
                    if(Build.VERSION.SDK_INT>=31)listOf("maximumSensor" to info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION))else emptyList()
                for((name,map)in modes) {
                    val formats=JSONObject()
                    for((format,title)in listOf(ImageFormat.JPEG to "jpeg",ImageFormat.YUV_420_888 to "yuv",ImageFormat.RAW_SENSOR to "raw")) {
                        formats.put(title,JSONArray(runCatching { (map?.getOutputSizes(format).orEmpty().toList()+map?.getHighResolutionOutputSizes(format).orEmpty().toList()).distinct().map { "${it.width}x${it.height}" } }.getOrDefault(emptyList<String>())))
                    }
                    row.put(name,formats)
                }
            }.onFailure{row.put("error",it.javaClass.simpleName+": "+it.message)}
            entries.put(row)
        }
        for(id in manager.cameraIdList) {
            add(id,null)
            runCatching{manager.getCameraCharacteristics(id).physicalCameraIds}.getOrDefault(emptySet()).forEach{add(it,id)}
        }
        val report=JSONObject().put("manufacturer",Build.MANUFACTURER).put("brand",Build.BRAND).put("model",Build.MODEL)
            .put("device",Build.DEVICE).put("sdk",Build.VERSION.SDK_INT).put("cameraOpened",false).put("entries",entries)
        File(context.getExternalFilesDir(null),"camera-capabilities.json").writeText(report.toString(2))
    }
}
