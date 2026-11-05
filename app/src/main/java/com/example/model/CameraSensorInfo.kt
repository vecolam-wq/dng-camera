package com.example.model

import android.util.Size
import com.example.data.FocusCalPoint

/**
 * Reprezentuje snímač (fyzický alebo logický) objektívu.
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
    val equivalentMm: Float = focalLength,     // Ohnisko prepočítané na kinofilm
    val magnification: Float = 1f,             // Zväčšenie voči hlavnému objektívu
    val closeFocusCm: Int? = null,             // Vlastné najbližšie ostrenie z karty Lenses
    val sensorMinFocusDpt: Float = 0f,         // Najbližšie ostrenie nahlásené snímačom
    val focusCalibration: Int = 0,             // LENS_INFO_FOCUS_DISTANCE_CALIBRATION
    val distanceCalibration: List<FocusCalPoint> = emptyList(),  // Vlastná kalibrácia vzdialeností
    val hasOis: Boolean = false,               // Optická stabilizácia (hlási telefón)
    val exposureSimScale: Float = 1f,          // Sila simulácie expozície (1 = fyzikálne presne)
    val exposureSimOffsetEv: Float = 0f,       // Posun náhľadu pri zámku oproti automatike
    val exposureSimVignetteEv: Float = 0f,     // Stmavenie rohov pri zámku navyše
    val exposureSimCurve: FloatArray? = null,  // Tónová krivka náhľadu z kalibrácie (null = bez nej)
    val exposureSimCalEv: Float? = null        // Odchýlka fotky pri kalibrácii krivky
)
