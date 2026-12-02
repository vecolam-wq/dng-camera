package com.vecolam.dngcamera.camera

import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest

/**
 * Separate module for experimental camera features and ISP filters.
 * Applies parameters (shading off, ZSL)
 * directly to the live preview (viewfinder) and to the still capture without bloating the main code.
 */
object CameraExperimental {

    /** Applies the experimental options directly to the live preview (viewfinder) request. */
    fun applyToPreview(builder: CaptureRequest.Builder, state: CameraUiState) {
        if (state.isShadingModeOff) {
            builder.set(CaptureRequest.SHADING_MODE, CameraMetadata.SHADING_MODE_OFF)
        }
    }

    /** Applies the experimental options to the still capture request itself (RAW capture). */
    fun applyToStillCapture(builder: CaptureRequest.Builder, state: CameraUiState) {
        builder.set(CaptureRequest.CONTROL_ENABLE_ZSL, state.isZslEnabled)
        builder.set(
            CaptureRequest.SHADING_MODE,
            if (state.isShadingModeOff) CameraMetadata.SHADING_MODE_OFF else CameraMetadata.SHADING_MODE_FAST
        )
    }
}