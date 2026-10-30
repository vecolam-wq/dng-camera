package com.example.camera

import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest

/**
 * Samostatný modul pre experimentálne funkcie a ISP filtre fotoaparátu.
 * Umožňuje aplikovať parametre (vypnutie tieňovania, ZSL)
 * priamo do živého náhľadu (hľadáčika) aj do snímky spúšte bez nafukovania hlavného kódu.
 */
object CameraExperimental {

    /** Aplikuje experimentálne voľby priamo do požiadavky živého náhľadu (hľadáčika). */
    fun applyToPreview(builder: CaptureRequest.Builder, state: CameraUiState) {
        if (state.isShadingModeOff) {
            builder.set(CaptureRequest.SHADING_MODE, CameraMetadata.SHADING_MODE_OFF)
        }
    }

    /** Aplikuje experimentálne voľby do požiadavky samotnej expozície spúšte (RAW capture). */
    fun applyToStillCapture(builder: CaptureRequest.Builder, state: CameraUiState) {
        builder.set(CaptureRequest.CONTROL_ENABLE_ZSL, state.isZslEnabled)
        builder.set(
            CaptureRequest.SHADING_MODE,
            if (state.isShadingModeOff) CameraMetadata.SHADING_MODE_OFF else CameraMetadata.SHADING_MODE_FAST
        )
    }
}