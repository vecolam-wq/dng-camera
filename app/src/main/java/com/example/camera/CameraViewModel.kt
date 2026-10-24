package com.example.camera

import android.app.Application
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Size
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import com.example.data.CameraPreferences
import com.example.data.DngStorageService
import com.example.model.CameraSensorInfo
import kotlinx.coroutines.flow.StateFlow

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = CameraPreferences(application)
    private val dngStorageService = DngStorageService(application)
    val controller = Camera2RawController(application, preferences, dngStorageService)

    val uiState: StateFlow<CameraUiState> = controller.uiState

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = application.getSystemService(VibratorManager::class.java)
        vibratorManager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        application.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun onSurfaceAvailable(surface: Surface, surfaceTexture: android.graphics.SurfaceTexture? = null) {
        controller.onSurfaceAvailable(surface, surfaceTexture)
    }

    fun onSurfaceDestroyed() {
        controller.onSurfaceDestroyed()
    }

    fun getOptimalPreviewSize(isLandscape: Boolean = false): Size? {
        return controller.getOptimalPreviewSize(isLandscape)
    }

    fun onLensSelected(lens: CameraSensorInfo) {
        performHapticClick()
        controller.selectLens(lens)
    }

    fun toggleCameraVisibility(cameraId: String, visible: Boolean) {
        controller.toggleCameraVisibility(cameraId, visible)
    }

    fun updateCameraLabel(cameraId: String, label: String) {
        controller.updateCameraLabel(cameraId, label)
    }

    fun refreshCameras() {
        controller.discoverCameras()
    }

    fun onTapToFocus(touchX: Float, touchY: Float, viewWidth: Int, viewHeight: Int) {
        performHapticClick()
        controller.onTapToFocus(touchX, touchY, viewWidth, viewHeight)
    }

    fun onLongPressLock(touchX: Float, touchY: Float, viewWidth: Int, viewHeight: Int) {
        performHapticHeavyClick()
        controller.onLongPressLock(touchX, touchY, viewWidth, viewHeight)
    }

    fun unlockAeAf() {
        performHapticClick()
        controller.unlockAeAf()
    }

    fun setManualIso(iso: Int) {
        performHapticClick()
        controller.setManualIso(iso)
    }

    fun unlockIso() {
        performHapticHeavyClick()
        controller.unlockIso()
    }

    fun setManualExposureTime(nanoseconds: Long) {
        performHapticClick()
        controller.setManualExposureTime(nanoseconds)
    }

    fun unlockExposureTime() {
        performHapticHeavyClick()
        controller.unlockExposureTime()
    }

    fun toggleSlider(mode: SliderMode) {
        performHapticClick()
        controller.toggleSlider(mode)
    }

    fun resetAllToAuto() {
        performHapticHeavyClick()
        controller.resetAllToAuto()
    }

    fun setMaxAutoIsoLimit(iso: Int) {
        performHapticClick()
        controller.setMaxAutoIsoLimit(iso)
    }

    fun setAntiBlurMinShutterSpeed(timeNs: Long) {
        performHapticClick()
        controller.setAntiBlurMinShutterSpeed(timeNs)
    }

    fun saveLimitsProfile(name: String) {
        performHapticClick()
        controller.saveLimitsProfile(name)
    }

    fun loadLimitsProfile(name: String) {
        performHapticClick()
        controller.loadLimitsProfile(name)
    }

    fun deleteLimitsProfile(name: String) {
        performHapticHeavyClick()
        controller.deleteLimitsProfile(name)
    }

    fun resetAllLimitsToDefault() {
        performHapticHeavyClick()
        controller.resetAllLimitsToDefault()
    }

    // Rýchle predvoľby (Slot 1, 2, 3) pre všetky objektívy
    fun loadQuickPreset(slot: Int) {
        performHapticClick()
        controller.loadQuickPreset(slot)
    }

    fun saveQuickPreset(slot: Int, name: String) {
        performHapticClick()
        controller.saveQuickPreset(slot, name)
    }

    // Prepínače vibrácie a bieleho záblesku displeja
    fun setShutterVibrationEnabled(enabled: Boolean) {
        controller.setShutterVibrationEnabled(enabled)
    }

    fun setShutterFlashScreenEnabled(enabled: Boolean) {
        controller.setShutterFlashScreenEnabled(enabled)
    }

    fun takePicture() {
        controller.takeRawPicture {
            performHapticHeavyClick()
        }
    }

    fun dismissLastSaved() {
        controller.dismissLastSavedResult()
    }

    fun dismissError() {
        controller.dismissErrorMessage()
    }
	
    fun toggleAeLock() {
        performHapticClick()
        controller.toggleAeLock()
    }

    fun cycleFlashMode() {
        performHapticClick()
        controller.cycleFlashMode()
    }

    fun turnOffFlash() {
        performHapticHeavyClick()
        controller.turnOffFlash()
    }

    private fun performHapticClick() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(30)
            }
        } catch (_: Exception) {}
    }

    private fun performHapticHeavyClick() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(70)
            }
        } catch (_: Exception) {}
    }

    override fun onCleared() {
        super.onCleared()
        controller.release()
    }
}