package com.vecolam.dngcamera.model

import android.util.Size
import com.vecolam.dngcamera.data.FocusCalPoint

/**
 * Represents the sensor (physical or logical) of a lens.
 */
data class CameraSensorInfo(
    val id: String,
    val label: String,
    val focalLength: Float,
    val isFrontFacing: Boolean,
    val rawSize: Size,
    val supportsRaw: Boolean = true,
    val isPhysical: Boolean = false,
    val physicalCameraId: String? = null,
    val logicalParentId: String? = null,
    val isVisible: Boolean = true,
    val zoomRatio: Float = 1.0f,
    val details: String = "",
    val uniqueKey: String = "${id}_${physicalCameraId ?: "main"}_${zoomRatio}_${label}",
    val equivalentMm: Float = focalLength,     // Focal length as 35 mm equivalent
    val magnification: Float = 1f,             // Magnification relative to the main lens
    val closeFocusCm: Int? = null,             // Own closest focus from the Lenses tab
    val sensorMinFocusDpt: Float = 0f,         // Closest focus reported by the sensor
    val focusCalibration: Int = 0,             // LENS_INFO_FOCUS_DISTANCE_CALIBRATION
    val distanceCalibration: List<FocusCalPoint> = emptyList(),  // Own distance calibration
    val hasOis: Boolean = false,               // Optical stabilisation (reported by the phone)
    val exposureSimScale: Float = 1f,          // Exposure simulation strength (1 = physically exact)
)
