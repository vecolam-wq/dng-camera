package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.SensorManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.ColorSpaceTransform
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.RggbChannelVector
import android.media.AudioManager
import android.media.Image
import android.media.ImageReader
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.StatFs
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import android.view.OrientationEventListener
import android.view.Surface
import androidx.compose.ui.geometry.Offset
import com.example.data.CameraPreferences
import com.example.data.DngSaveResult
import com.example.data.DngStorageService
import com.example.data.LensLimitItem
import com.example.data.LimitsProfile
import com.example.data.ImportedFile
import com.example.data.SettingsBackup
import com.example.model.CameraSensorInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt

class Camera2RawController(
    private val context: Context,
    private val preferences: CameraPreferences,
    private val dngStorageService: DngStorageService
) {
    companion object {
        private const val TAG = "Camera2RawController"
        private const val PREFS_SETTINGS = "camera_settings_prefs"

        // Samsung standalone telephoto IDs (S23: 52 = direct 3x sensor without switching to main lens)
        private val STANDALONE_TELE_IDS = listOf("52", "21")

        // Closest focus for 3x: 40.1 cm (just above declared 40 cm limit)
        private const val TELE_MIN_FOCUS_DPT = 1f / 0.401f

        // Experimental toggle for 3x close focus (true = unlocked, false = original 40.1 cm clamp)
        private const val ENABLE_TELE_CLOSE_FOCUS_OVERDRIVE = true

        const val QUICK_PRESET_COUNT = 6

        // Obnova kamery: po tomto čase bez snímky náhľadu sa kamera otvorí znova
        private const val FRAME_STALL_LIMIT_MS = 6_000L
        private const val MAX_CAMERA_REOPEN_ATTEMPTS = 3
    }

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var backgroundThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var rawImageReader: ImageReader? = null
    private var previewSurface: Surface? = null
    private var previewSurfaceTexture: SurfaceTexture? = null
    private var previewRequestBuilder: CaptureRequest.Builder? = null

    private var currentCharacteristics: CameraCharacteristics? = null
    private var currentActiveArray: Rect? = null
    private var currentSensorOrientation: Int = 90
    var hasAutofocus: Boolean = true
        private set
    private var lastFocusDistance: Float? = null

    @Volatile
    private var isManualFocusActive: Boolean = false

    private var lastViewWidth: Int = 1080
    private var lastViewHeight: Int = 1440

    private var lastMeasuredIso: Int = 100
    private var lastMeasuredExpTime: Long = 33_333_333L

    private var exposureCountdownJob: Job? = null
    private var timerJob: Job? = null
    private var timelapseJob: Job? = null
    private var burstJob: Job? = null

    private var stillCaptureDeferred: CompletableDeferred<Unit>? = null

    private var aeLockJob: Job? = null
    @Volatile
    private var isAwaitingAeConvergence: Boolean = false
    @Volatile
    private var aePrecaptureStarted: Boolean = false
    @Volatile
    private var aePrecaptureStartTime: Long = 0L

    private var isTorchSuspendedForViewer: Boolean = false
    private var hasAwbConverged: Boolean = false
    private var lastAwbGains: RggbChannelVector? = null
    private var lastAwbTransform: ColorSpaceTransform? = null

    private var toneGenerator: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
    } catch (_: Exception) { null }

    private val shutterSound = android.media.MediaActionSound().apply {
        try { load(android.media.MediaActionSound.SHUTTER_CLICK) } catch (_: Exception) {}
    }

    var currentDeviceOrientationDegrees: Int = 0
        private set

    private val orientationEventListener = object : OrientationEventListener(context, SensorManager.SENSOR_DELAY_UI) {
        override fun onOrientationChanged(orientation: Int) {
            if (orientation == ORIENTATION_UNKNOWN) return
            val newRotation = when (orientation) {
                in 45..134 -> 90
                in 135..224 -> 180
                in 225..314 -> 270
                else -> 0
            }
            if (newRotation != currentDeviceOrientationDegrees) {
                currentDeviceOrientationDegrees = newRotation
            }
        }
    }

    private var pendingStillCaptureResult: TotalCaptureResult? = null
    private var pendingStillImage: Image? = null
    private var pendingCustomFileName: String? = null
    private val captureSyncLock = Any()

    private var teleFallbackLens: CameraSensorInfo? = null
    private var lastActivePhysicalId: String? = null

    // Strážca náhľadu: čas poslednej snímky a počet pokusov o obnovu kamery
    @Volatile private var lastFrameAtMs = 0L
    @Volatile private var lastPreviewExposureMs = 0L
    @Volatile private var cameraReopenAttempts = 0
    private var cameraRecoveryJob: Job? = null
    private var frameWatchdogJob: Job? = null
    private var activeLens: CameraSensorInfo? = null
    private var lastLoggedAfDistance: Float? = null

    init {
        val crashPrefs = context.getSharedPreferences("camera_settings_prefs", Context.MODE_PRIVATE)
        if (crashPrefs.getBoolean("has_crashed_last_time", false)) {
            val errorMsg = crashPrefs.getString("last_crash_message", "Unknown error") ?: "Unknown crash event"
            crashPrefs.edit().putBoolean("has_crashed_last_time", false).apply()
            _uiState.update { it.copy(errorMessage = "Previous crash: $errorMsg") }
        }

        CameraDiagnostics.init(context)
        try {
            orientationEventListener.enable()
        } catch (e: Exception) {
            Log.w(TAG, "Cannot enable orientation listener", e)
        }

        preferences.removeLegacyAppProfiles()
        loadSettingsFromPrefs()
        refreshStorageInfo()
        discoverCameras()
    }

    private fun loadSettingsFromPrefs() {
        val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        val presets = (1..QUICK_PRESET_COUNT).map { loadPresetFromPrefs(prefs, it, "Preset $it") }
        val savedActiveSlot = if (prefs.contains("active_slot")) prefs.getInt("active_slot", -1).takeIf { it in 1..QUICK_PRESET_COUNT } else null
        val shutterSoundEnabled = prefs.getBoolean("shutter_sound", true)
        val flashScreenEnabled = prefs.getBoolean("shutter_flash_screen", false)
        val controlHaptics = prefs.getBoolean("haptics_controls", true)
        val focusRingHaptics = prefs.getBoolean("haptics_focus_ring", true)
        val timerDuration = prefs.getInt("timer_duration", 5).coerceIn(1, 60)
        val timerBeep = prefs.getBoolean("timer_beep", true)
        val timerFlash = prefs.getBoolean("timer_flash", true)
        val bracketingStep = prefs.getFloat("bracketing_ev", 1.0f)
        val focusStepMultiplier = prefs.getFloat("focus_bracket_step", 1f)
        val profileName = prefs.getString("dng_profile", "PureRaw") ?: "PureRaw"

        val savedMaxIso = preferences.getMaxAutoIso("default")
        val savedAntiBlur = preferences.getAntiBlurMinShutterSpeed("default")
        val savedManualIso = preferences.getLastManualIso()
        val savedManualExp = preferences.getLastManualExposureTime()
        val savedProfiles = preferences.getProfiles()
        val activeProfile = preferences.getActiveProfileName()
        // Expanded interval range: 1s to 60s
        val savedTimelapseInterval = preferences.getTimelapseInterval().coerceIn(1, 60)
        val savedTimelapseDuration = preferences.getTimelapseDuration()
        val underExpEnabled = preferences.isUnderExposureShortcutEnabled()
        val underExpThreshold = preferences.getUnderExposureEvThreshold()
        val underExpDelay = preferences.getUnderExposureDelaySeconds()
        val zslEnabled = preferences.isZslEnabled()
        val shadingOff = preferences.isShadingModeOff()
        val minBrightness = preferences.getViewfinderMinBrightness()

        _uiState.update {
            it.copy(
                maxAutoIsoLimit = savedMaxIso,
                antiBlurMinShutterSpeedNs = savedAntiBlur,
                manualIso = savedManualIso,
                manualExposureTimeNs = savedManualExp,
                savedProfiles = savedProfiles,
                activeProfileName = activeProfile,
                quickPresets = presets,
                activeQuickPresetSlot = savedActiveSlot,
                isShutterSoundEnabled = shutterSoundEnabled,
                isShutterFlashScreenEnabled = flashScreenEnabled,
                isControlHapticsEnabled = controlHaptics,
                isFocusRingHapticsEnabled = focusRingHaptics,
                timerDurationSeconds = timerDuration,
                isTimerBeepEnabled = timerBeep,
                isTimerFlashBlinkEnabled = timerFlash,
                bracketingEvStep = bracketingStep,
                focusBracketStepMultiplier = focusStepMultiplier,
                timelapseIntervalSeconds = savedTimelapseInterval,
                timelapseDurationMinutes = savedTimelapseDuration,
                dngProfileName = profileName,
                isUnderExposureShortcutEnabled = underExpEnabled,
                underExposureEvThreshold = underExpThreshold,
                underExposureDelaySeconds = underExpDelay,
                isZslEnabled = zslEnabled,
                isShadingModeOff = shadingOff,
                viewfinderMinBrightness = minBrightness
            )
        }
    }

    private fun reloadAllFromPreferences() {
        loadSettingsFromPrefs()
        discoverCameras()
        val lensKey = _uiState.value.selectedLens?.uniqueKey ?: "default"
        _uiState.update {
            it.copy(
                maxAutoIsoLimit = preferences.getMaxAutoIso(lensKey),
                antiBlurMinShutterSpeedNs = preferences.getAntiBlurMinShutterSpeed(lensKey)
            )
        }
        reopenCurrentCamera()
    }

    private fun refreshProfileLists() {
        _uiState.update {
            it.copy(
                savedProfiles = preferences.getProfiles(),
                activeProfileName = preferences.getActiveProfileName()
            )
        }
    }

    fun exportLimitsProfile(name: String): String? =
        preferences.getProfiles().find { it.name == name }?.let { SettingsBackup.limitsProfileFile(it) }

    fun exportBackup(): String = SettingsBackup.backupFile(
        SettingsBackup.snapshot(context),
        preferences.getProfiles()
    )

    fun parseImportFile(text: String): ImportedFile = SettingsBackup.parseFile(text)

    fun addImportedLimitsProfile(profile: LimitsProfile, name: String) {
        val list = preferences.getProfiles().filterNot { it.name.equals(name, ignoreCase = true) }
        preferences.replaceAllProfiles(listOf(profile.copy(name = name.trim(), timestamp = System.currentTimeMillis())) + list)
        refreshProfileLists()
        CameraDiagnostics.log("IMPORT", "Imported limits profile '$name'")
    }

    fun restoreBackup(backup: ImportedFile.BackupFile) {
        SettingsBackup.apply(context, backup.settings)
        preferences.replaceAllProfiles(backup.limitsProfiles)
        reloadAllFromPreferences()
        CameraDiagnostics.log("IMPORT", "Restored backup: ${backup.limitsProfiles.size} limits profiles")
    }

    private fun loadPresetFromPrefs(prefs: android.content.SharedPreferences, slot: Int, defaultName: String): QuickPreset {
        val raw = prefs.getString("slot_$slot", null) ?: return QuickPreset(slot, defaultName, emptyMap())
        return try {
            val obj = JSONObject(raw)
            val name = obj.optString("name", defaultName)
            val limitsObj = obj.optJSONObject("limits")
            val limitsMap = mutableMapOf<String, LensLimitItem>()
            if (limitsObj != null) {
                val it = limitsObj.keys()
                while (it.hasNext()) {
                    val key = it.next()
                    val item = limitsObj.getJSONObject(key)
                    limitsMap[key] = LensLimitItem(
                        lensKey = key,
                        maxAutoIso = item.optInt("maxIso", 0),
                        antiBlurMinShutterNs = item.optLong("antiBlur", 0L)
                    )
                }
            }
            QuickPreset(slot, name, limitsMap)
        } catch (_: Exception) {
            QuickPreset(slot, defaultName, emptyMap())
        }
    }

    private fun savePresetToPrefs(preset: QuickPreset) {
        val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        try {
            val obj = JSONObject()
            obj.put("slot", preset.slot)
            obj.put("name", preset.name)
            val limitsObj = JSONObject()
            preset.limits.forEach { (key, item) ->
                val itemObj = JSONObject()
                itemObj.put("maxIso", item.maxAutoIso)
                itemObj.put("antiBlur", item.antiBlurMinShutterNs)
                limitsObj.put(key, itemObj)
            }
            obj.put("limits", limitsObj)
            prefs.edit().putString("slot_${preset.slot}", obj.toString()).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error saving preset ${preset.slot}", e)
        }
    }

    fun loadQuickPreset(slot: Int) {
        val preset = _uiState.value.quickPresets.find { it.slot == slot } ?: return
        val lenses = _uiState.value.availableLenses

        for (lens in lenses) {
            val limitItem = preset.limits[lens.uniqueKey]
            val maxIso = limitItem?.maxAutoIso ?: 0
            val antiBlur = limitItem?.antiBlurMinShutterNs ?: 0L
            preferences.setMaxAutoIso(lens.uniqueKey, maxIso)
            preferences.setAntiBlurMinShutterSpeed(lens.uniqueKey, antiBlur)
        }

        val curKey = _uiState.value.selectedLens?.uniqueKey ?: "default"
        val newMaxIso = preferences.getMaxAutoIso(curKey)
        val newAntiBlur = preferences.getAntiBlurMinShutterSpeed(curKey)

        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit()
            .putInt("active_slot", slot)
            .apply()

        _uiState.update {
            it.copy(
                activeQuickPresetSlot = slot,
                maxAutoIsoLimit = newMaxIso,
                antiBlurMinShutterSpeedNs = newAntiBlur
            )
        }
        updatePreviewExposure()
        CameraDiagnostics.log("PRESET", "Activated quick preset $slot: '${preset.name}'")
    }

    fun saveQuickPreset(slot: Int, name: String) {
        val trimmedName = name.trim().ifEmpty { "Preset $slot" }
        val lenses = _uiState.value.availableLenses
        val limitsMap = mutableMapOf<String, LensLimitItem>()
        for (lens in lenses) {
            val maxIso = preferences.getMaxAutoIso(lens.uniqueKey)
            val antiBlur = preferences.getAntiBlurMinShutterSpeed(lens.uniqueKey)
            limitsMap[lens.uniqueKey] = LensLimitItem(lens.uniqueKey, maxIso, antiBlur)
        }

        val updatedPreset = QuickPreset(slot, trimmedName, limitsMap)
        savePresetToPrefs(updatedPreset)

        val updatedList = _uiState.value.quickPresets.map {
            if (it.slot == slot) updatedPreset else it
        }

        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit()
            .putInt("active_slot", slot)
            .apply()

        _uiState.update {
            it.copy(
                quickPresets = updatedList,
                activeQuickPresetSlot = slot
            )
        }
        CameraDiagnostics.log("PRESET", "Saved new configuration to quick preset $slot: '$trimmedName'")
    }

    fun renameQuickPreset(slot: Int, name: String) {
        val preset = _uiState.value.quickPresets.find { it.slot == slot } ?: return
        val renamed = preset.copy(name = name.trim().ifEmpty { "Preset $slot" })
        savePresetToPrefs(renamed)
        _uiState.update { state ->
            state.copy(quickPresets = state.quickPresets.map { if (it.slot == slot) renamed else it })
        }
        CameraDiagnostics.log("PRESET", "Preset $slot renamed to '${renamed.name}'")
    }

    fun swapQuickPresets(slotA: Int, slotB: Int) {
        if (slotA == slotB) return
        val list = _uiState.value.quickPresets.toMutableList()
        val indexA = list.indexOfFirst { it.slot == slotA }
        val indexB = list.indexOfFirst { it.slot == slotB }
        if (indexA == -1 || indexB == -1) return

        val presetA = list[indexA]
        val presetB = list[indexB]

        val newPresetA = presetB.copy(slot = slotA)
        val newPresetB = presetA.copy(slot = slotB)

        list[indexA] = newPresetA
        list[indexB] = newPresetB

        savePresetToPrefs(newPresetA)
        savePresetToPrefs(newPresetB)

        var newActiveSlot = _uiState.value.activeQuickPresetSlot
        if (newActiveSlot == slotA) newActiveSlot = slotB
        else if (newActiveSlot == slotB) newActiveSlot = slotA

        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit()
            .putInt("active_slot", newActiveSlot ?: -1)
            .apply()

        _uiState.update {
            it.copy(
                quickPresets = list,
                activeQuickPresetSlot = newActiveSlot
            )
        }
        CameraDiagnostics.log("PRESET", "Swapped preset slots $slotA and $slotB")
    }

    fun getCurrentLimits(): Map<String, LensLimitItem> =
        _uiState.value.availableLenses.associate { lens ->
            lens.uniqueKey to LensLimitItem(
                lens.uniqueKey,
                preferences.getMaxAutoIso(lens.uniqueKey),
                preferences.getAntiBlurMinShutterSpeed(lens.uniqueKey)
            )
        }

    fun setShutterMode(mode: ShutterMode) {
        _uiState.update { it.copy(shutterMode = mode, isShutterModeSelectorOpen = false) }
        if (mode == ShutterMode.TIMELAPSE) {
            refreshStorageInfo()
        }
    }

    fun toggleShutterModeSelector(open: Boolean? = null) {
        _uiState.update {
            it.copy(isShutterModeSelectorOpen = open ?: !it.isShutterModeSelectorOpen)
        }
        refreshStorageInfo()
    }

    fun setTimelapseInterval(seconds: Int) {
        // Expanded interval range: 1s to 60s
        val s = seconds.coerceIn(1, 60)
        preferences.setTimelapseInterval(s)
        _uiState.update { it.copy(timelapseIntervalSeconds = s) }
        refreshStorageInfo()
    }

    fun setTimelapseDuration(minutes: Int) {
        preferences.setTimelapseDuration(minutes)
        _uiState.update { it.copy(timelapseDurationMinutes = minutes) }
    }

    fun refreshStorageInfo() {
        try {
            val path = context.getExternalFilesDir(null) ?: context.filesDir
            val stat = StatFs(path.absolutePath)
            val blockSize = stat.blockSizeLong
            val totalBlocks = stat.blockCountLong
            val availableBlocks = stat.availableBlocksLong

            val totalBytes = totalBlocks * blockSize
            val usableBytes = availableBlocks * blockSize

            val minReservedBytes = (totalBytes * 0.05).toLong()
            val safeBytesForRaw = maxOf(0L, usableBytes - minReservedBytes)

            val avgDngBytes = 24_000_000L
            val estimatedShots = (safeBytesForRaw / avgDngBytes).toInt()

            val gbFree = safeBytesForRaw / (1024.0 * 1024.0 * 1024.0)
            val formatted = String.format(Locale.US, "%.1f GB (≈ %d RAW photos)", gbFree, estimatedShots)

            _uiState.update {
                it.copy(
                    storageAvailableFormatted = formatted,
                    timelapseSafeRemainingShots = estimatedShots
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error checking storage", e)
        }
    }

    fun setBurstCount(count: Int) {
        val clamped = count.coerceIn(2, 5)
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putInt("burst_count", clamped).apply()
        _uiState.update { it.copy(burstCount = clamped) }
        CameraDiagnostics.log("SETTINGS", "Burst count: $clamped shots")
    }

    fun setTimerDurationSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(1, 60)
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putInt("timer_duration", clamped).apply()
        _uiState.update { it.copy(timerDurationSeconds = clamped) }
    }

    fun setTimerBeepEnabled(enabled: Boolean) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putBoolean("timer_beep", enabled).apply()
        _uiState.update { it.copy(isTimerBeepEnabled = enabled) }
    }

    fun setTimerFlashBlinkEnabled(enabled: Boolean) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putBoolean("timer_flash", enabled).apply()
        _uiState.update { it.copy(isTimerFlashBlinkEnabled = enabled) }
    }

    fun setBracketingEvStep(step: Float) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putFloat("bracketing_ev", step).apply()
        _uiState.update { it.copy(bracketingEvStep = step) }
    }

    fun setShutterSoundEnabled(enabled: Boolean) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putBoolean("shutter_sound", enabled).apply()
        _uiState.update { it.copy(isShutterSoundEnabled = enabled) }
    }

    fun setControlHapticsEnabled(enabled: Boolean) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putBoolean("haptics_controls", enabled).apply()
        _uiState.update { it.copy(isControlHapticsEnabled = enabled) }
    }

    fun setFocusRingHapticsEnabled(enabled: Boolean) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putBoolean("haptics_focus_ring", enabled).apply()
        _uiState.update { it.copy(isFocusRingHapticsEnabled = enabled) }
    }

    fun setShutterFlashScreenEnabled(enabled: Boolean) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putBoolean("shutter_flash_screen", enabled).apply()
        _uiState.update { it.copy(isShutterFlashScreenEnabled = enabled) }
    }

    fun setUnderExposureShortcutEnabled(enabled: Boolean) {
        preferences.setUnderExposureShortcutEnabled(enabled)
        _uiState.update { it.copy(isUnderExposureShortcutEnabled = enabled) }
    }

    fun setUnderExposureEvThreshold(threshold: Float) {
        preferences.setUnderExposureEvThreshold(threshold)
        _uiState.update { it.copy(underExposureEvThreshold = threshold) }
    }

    fun setUnderExposureDelaySeconds(seconds: Int) {
        val clamped = seconds.coerceIn(1, 5)
        preferences.setUnderExposureDelaySeconds(clamped)
        _uiState.update { it.copy(underExposureDelaySeconds = clamped) }
    }

    fun openFullscreenViewer(result: DngSaveResult? = null) {
        val target = result ?: _uiState.value.lastSavedResult
        if (target != null) {
            if (_uiState.value.flashMode == FlashMode.TORCH) {
                isTorchSuspendedForViewer = true
                temporarilySetTorchHardware(false)
            }
            _uiState.update {
                it.copy(
                    isFullscreenViewerOpen = true,
                    fullscreenPhotoResult = target
                )
            }
        }
    }

    fun closeFullscreenViewer() {
        val shouldResumeTorch = isTorchSuspendedForViewer
        isTorchSuspendedForViewer = false
        if (shouldResumeTorch && _uiState.value.flashMode == FlashMode.TORCH) {
            temporarilySetTorchHardware(true)
        }
        _uiState.update {
            it.copy(
                isFullscreenViewerOpen = false,
                fullscreenPhotoResult = null
            )
        }
    }

    fun clearLastSavedResult() {
        val shouldResumeTorch = isTorchSuspendedForViewer
        isTorchSuspendedForViewer = false
        if (shouldResumeTorch && _uiState.value.flashMode == FlashMode.TORCH) {
            temporarilySetTorchHardware(true)
        }
        _uiState.update {
            it.copy(
                lastSavedResult = null,
                fullscreenPhotoResult = null,
                isFullscreenViewerOpen = false
            )
        }
    }

    private fun temporarilySetTorchHardware(enabled: Boolean) {
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        try {
            builder.set(CaptureRequest.FLASH_MODE, if (enabled) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF)
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
            updateStandaloneTorchState(enabled)
            CameraDiagnostics.log("TORCH", "Torch hardware temporarily set to: $enabled")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to toggle torch hardware", e)
        }
    }

    fun checkLastSavedResultExists() {
        val current = _uiState.value.lastSavedResult ?: return
        val uri = current.uri ?: run {
            clearLastSavedResult()
            return
        }
        coroutineScope.launch(Dispatchers.IO) {
            val exists = try {
                context.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.Images.Media._ID),
                    null,
                    null,
                    null
                )?.use { cursor -> cursor.moveToFirst() } == true
            } catch (e: Exception) {
                false
            }
            if (!exists) {
                CameraDiagnostics.log("STORAGE", "Last saved DNG no longer exists in MediaStore: $uri")
                withContext(Dispatchers.Main) {
                    _uiState.update { state ->
                        val isViewerAffected = state.fullscreenPhotoResult?.uri == uri
                        state.copy(
                            lastSavedResult = null,
                            fullscreenPhotoResult = if (isViewerAffected) null else state.fullscreenPhotoResult,
                            isFullscreenViewerOpen = if (isViewerAffected) false else state.isFullscreenViewerOpen
                        )
                    }
                }
            }
        }
    }

    private fun startBackgroundThread() {
        if (backgroundThread == null) {
            backgroundThread = HandlerThread("Camera2RawThread").apply {
                start()
                backgroundHandler = Handler(looper)
            }
        }
    }

    private fun stopBackgroundThread() {
        backgroundThread?.quitSafely()
        try {
            backgroundThread?.join()
        } catch (e: InterruptedException) {
            Log.e(TAG, "Error stopping background thread", e)
        }
        backgroundThread = null
        backgroundHandler = null
    }

    fun discoverCameras() {
        try {
            val cameraIds = cameraManager.cameraIdList
            val hiddenIds = preferences.getHiddenCameraIds()

            val allCandidateIds = linkedSetOf<String>()
            allCandidateIds.addAll(cameraIds)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                for (id in cameraIds) {
                    try {
                        val chars = cameraManager.getCameraCharacteristics(id)
                        allCandidateIds.addAll(chars.physicalCameraIds)
                    } catch (_: Exception) {}
                }
            }

            for (probeId in listOf("2", "3", "52")) {
                try {
                    cameraManager.getCameraCharacteristics(probeId)
                    allCandidateIds.add(probeId)
                } catch (_: Exception) {}
            }

            val discoveredList = mutableListOf<CameraSensorInfo>()

            var hasTele = false
            var hasWide = false
            var hasUltraWide = false
            var hasFront = false

            teleFallbackLens = findTeleUnderLogicalMain(hiddenIds)
            findStandaloneTele(hiddenIds)?.let { standaloneTele ->
                discoveredList.add(standaloneTele)
                hasTele = true
            }

            for (id in allCandidateIds) {
                try {
                    val chars = cameraManager.getCameraCharacteristics(id)
                    val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK
                    val isFront = facing == CameraCharacteristics.LENS_FACING_FRONT
                    val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS) ?: floatArrayOf(0f)
                    val focalLength = focalLengths.firstOrNull() ?: 0f

                    val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    val rawSizes = map?.getOutputSizes(ImageFormat.RAW_SENSOR) ?: emptyArray()
                    val largestRaw = rawSizes.maxByOrNull { it.width * it.height }
                        ?: chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)?.let { Size(it.width(), it.height()) }
                        ?: Size(4000, 3000)

                    val capabilities = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
                    val supportsRaw = capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) || rawSizes.isNotEmpty()

                    if (isFront) {
                        if (!hasFront) {
                            val uniqueKey = "cam_${id}_selfie"
                            discoveredList.add(
                                CameraSensorInfo(
                                    id = id,
                                    label = "Selfie",
                                    focalLength = focalLength,
                                    isFrontFacing = true,
                                    rawSize = largestRaw,
                                    supportsRaw = supportsRaw,
                                    isVisible = !hiddenIds.contains(uniqueKey),
                                    details = "ID $id • Front sensor (${String.format(Locale.US, "%.1fmm", focalLength)})",
                                    uniqueKey = uniqueKey
                                )
                            )
                            hasFront = true
                        }
                    } else {
                        when {
                            focalLength >= 6.0f && !hasTele -> {
                                val uniqueKey = "cam_${id}_tele_3x"
                                discoveredList.add(
                                    CameraSensorInfo(
                                        id = id,
                                        label = "3x",
                                        focalLength = focalLength,
                                        isFrontFacing = false,
                                        rawSize = largestRaw,
                                        supportsRaw = true,
                                        isPhysical = true,
                                        physicalCameraId = id,
                                        logicalParentId = "0",
                                        zoomRatio = 3.0f,
                                        isVisible = !hiddenIds.contains(uniqueKey),
                                        details = "ID $id • 3x optical telephoto (${String.format(Locale.US, "%.1fmm", if (focalLength > 6.0f) focalLength else 7.0f)})",
                                        uniqueKey = uniqueKey
                                    )
                                )
                                hasTele = true
                            }
                            (focalLength in 0.1f..3.0f || id == "2") && !hasUltraWide -> {
                                val uniqueKey = "cam_${id}_uw"
                                discoveredList.add(
                                    CameraSensorInfo(
                                        id = id,
                                        label = "UW",
                                        focalLength = if (focalLength in 0.1f..3.0f) focalLength else 2.2f,
                                        isFrontFacing = false,
                                        rawSize = largestRaw,
                                        supportsRaw = supportsRaw,
                                        isVisible = !hiddenIds.contains(uniqueKey),
                                        details = "ID $id • Ultra-wide sensor (${String.format(Locale.US, "%.1fmm", if (focalLength in 0.1f..3.0f) focalLength else 2.2f)})",
                                        uniqueKey = uniqueKey
                                    )
                                )
                                hasUltraWide = true
                            }
                            (focalLength in 3.1f..6.0f || id == "0") && !hasWide -> {
                                val uniqueKey = "cam_${id}_wide_1x"
                                discoveredList.add(
                                    CameraSensorInfo(
                                        id = id,
                                        label = "1x",
                                        focalLength = if (focalLength in 3.1f..6.0f) focalLength else 5.4f,
                                        isFrontFacing = false,
                                        rawSize = largestRaw,
                                        supportsRaw = supportsRaw,
                                        isVisible = !hiddenIds.contains(uniqueKey),
                                        details = "ID $id • Main wide sensor (${String.format(Locale.US, "%.1fmm", if (focalLength in 3.1f..6.0f) focalLength else 5.4f)})",
                                        uniqueKey = uniqueKey
                                    )
                                )
                                hasWide = true
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Error inspecting camera $id", e)
                }
            }

            if (!hasTele) {
                teleFallbackLens?.let { discoveredList.add(it) }
            }

            val sortedList = discoveredList.sortedWith(
                compareBy<CameraSensorInfo> { it.isFrontFacing }.thenBy { it.focalLength }
            )

            for (lens in sortedList) {
                try {
                    val cId = lens.physicalCameraId ?: lens.id
                    val cChars = cameraManager.getCameraCharacteristics(cId)
                    val afModes = cChars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: intArrayOf()
                    val hasMacro = afModes.contains(CaptureRequest.CONTROL_AF_MODE_MACRO)
                    val minFocusDpt = cChars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
                    CameraDiagnostics.log(
                        "MACRO_DISCOVERY",
                        "Lens '${lens.label}' (id $cId): supportsMacro=$hasMacro, minFocusDist=${minFocusDpt}dpt"
                    )
                } catch (_: Exception) {}
            }

            val savedCameraKey = preferences.getLastCameraId()
            val initialSelected = sortedList.find { it.uniqueKey == savedCameraKey && it.isVisible }
                ?: sortedList.find { it.label == "1x" && it.isVisible }
                ?: sortedList.find { it.isVisible }
                ?: sortedList.firstOrNull()

            val initialMaxIso = initialSelected?.let { preferences.getMaxAutoIso(it.uniqueKey) } ?: 0
            val initialAntiBlur = initialSelected?.let { preferences.getAntiBlurMinShutterSpeed(it.uniqueKey) } ?: 0L

            _uiState.update {
                it.copy(
                    availableLenses = sortedList,
                    selectedLens = initialSelected,
                    maxAutoIsoLimit = initialMaxIso,
                    antiBlurMinShutterSpeedNs = initialAntiBlur
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting cameras", e)
            _uiState.update { it.copy(errorMessage = "Camera detection failed: ${e.message}") }
        }
    }

    private fun findStandaloneTele(hiddenIds: Set<String>): CameraSensorInfo? {
        for (id in STANDALONE_TELE_IDS) {
            try {
                val chars = cameraManager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 0f
                val isLogical = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && chars.physicalCameraIds.isNotEmpty()
                if (facing != CameraCharacteristics.LENS_FACING_BACK || focal <= 6.0f || isLogical) {
                    CameraDiagnostics.log("LENS_DISCOVERY", "ID $id skipped (facing=$facing, focal=$focal mm, logical=$isLogical)")
                    continue
                }
                val rawSizes = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    ?.getOutputSizes(ImageFormat.RAW_SENSOR) ?: emptyArray()
                val rawSize = rawSizes.maxByOrNull { it.width * it.height }
                    ?: chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)?.let { Size(it.width(), it.height()) }
                    ?: Size(4000, 3000)
                val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
                val uniqueKey = "cam_${id}_tele_3x"
                CameraDiagnostics.log("LENS_DISCOVERY", "3x = standalone sensor ID $id (focal $focal mm, RAW ${rawSize.width}x${rawSize.height}, min focus $minFocus dpt)")
                return CameraSensorInfo(
                    id = id,
                    label = "3x",
                    focalLength = focal,
                    isFrontFacing = false,
                    rawSize = rawSize,
                    supportsRaw = true,
                    isVisible = !hiddenIds.contains(uniqueKey),
                    details = "ID $id • 3x optical telephoto, standalone sensor (${String.format(Locale.US, "%.1fmm", focal)})",
                    uniqueKey = uniqueKey
                )
            } catch (e: Exception) {
                CameraDiagnostics.log("LENS_DISCOVERY", "ID $id unavailable: ${e.javaClass.simpleName} ${e.message}")
            }
        }
        return null
    }

    private fun findTeleUnderLogicalMain(hiddenIds: Set<String>): CameraSensorInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        try {
            val mainChars = cameraManager.getCameraCharacteristics("0")
            for (physId in mainChars.physicalCameraIds) {
                try {
                    val physChars = cameraManager.getCameraCharacteristics(physId)
                    val physFocal = physChars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 0f
                    if (physFocal >= 6.0f) {
                        val physMap = physChars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                        val physRawSizes = physMap?.getOutputSizes(ImageFormat.RAW_SENSOR) ?: emptyArray()
                        val physRawSize = physRawSizes.maxByOrNull { it.width * it.height } ?: Size(4000, 3000)
                        val teleKey = "cam_0_phys_${physId}_3x"

                        return CameraSensorInfo(
                            id = physId,
                            label = "3x",
                            focalLength = if (physFocal > 6.0f) physFocal else 7.0f,
                            isFrontFacing = false,
                            rawSize = physRawSize,
                            supportsRaw = true,
                            isPhysical = true,
                            physicalCameraId = physId,
                            logicalParentId = "0",
                            zoomRatio = 3.0f,
                            isVisible = !hiddenIds.contains(teleKey),
                            details = "ID $physId • 3x optical telephoto (${String.format(Locale.US, "%.1fmm", if (physFocal > 6.0f) physFocal else 7.0f)})",
                            uniqueKey = teleKey
                        )
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
        return null
    }

    private fun isStandaloneTele(lens: CameraSensorInfo?): Boolean =
        lens != null && lens.id in STANDALONE_TELE_IDS && lens.logicalParentId == null

    fun toggleCameraVisibility(sensorKey: String, visible: Boolean) {
        preferences.setCameraHidden(sensorKey, !visible)
        _uiState.update { state ->
            val updated = state.availableLenses.map {
                if (it.uniqueKey == sensorKey) it.copy(isVisible = visible) else it
            }
            val currentSelected = state.selectedLens
            val newSelected = if (currentSelected?.uniqueKey == sensorKey && !visible) {
                updated.firstOrNull { it.isVisible }
            } else {
                currentSelected
            }
            state.copy(availableLenses = updated, selectedLens = newSelected)
        }
        _uiState.value.selectedLens?.let {
            selectLens(it)
        }
    }

    fun updateCameraLabel(sensorKey: String, label: String) {
        preferences.setCustomLabel(sensorKey, label)
        _uiState.update { state ->
            val updated = state.availableLenses.map {
                if (it.uniqueKey == sensorKey) it.copy(label = label) else it
            }
            state.copy(availableLenses = updated)
        }
    }

    fun selectLens(lens: CameraSensorInfo) {
        if (_uiState.value.isCapturing || _uiState.value.isTimelapseRunning || _uiState.value.isBurstRunning) {
            Log.w(TAG, "Lens switch ignored during ongoing exposure / timelapse")
            return
        }
        lastFocusDistance = null
        isManualFocusActive = false
        preferences.setLastCameraId(lens.uniqueKey)
        val savedMaxIso = preferences.getMaxAutoIso(lens.uniqueKey)
        val savedAntiBlur = preferences.getAntiBlurMinShutterSpeed(lens.uniqueKey)

        val curManualIso = _uiState.value.manualIso
        val curManualExp = _uiState.value.manualExposureTimeNs

        _uiState.update {
            it.copy(
                selectedLens = lens,
                isAeLocked = false,
                isAfLocked = false,
                focusPoint = null,
                showFocusRing = false,
                lockedIso = null,
                lockedExposureTimeNs = null,
                manualIso = curManualIso,
                manualExposureTimeNs = curManualExp,
                maxAutoIsoLimit = savedMaxIso,
                antiBlurMinShutterSpeedNs = savedAntiBlur
            )
        }
        reopenCurrentCamera()
    }

    fun onSurfaceAvailable(surface: Surface, surfaceTexture: SurfaceTexture? = null) {
        previewSurface = surface
        if (surfaceTexture != null) previewSurfaceTexture = surfaceTexture
        dismissErrorMessage()
        reopenCurrentCamera()
    }

    fun hasPreviewSurface(): Boolean = previewSurface != null

    fun onSurfaceDestroyed() {
        cameraRecoveryJob?.cancel()
        previewSurface = null
        previewSurfaceTexture = null
        closeCamera()
    }

    /** Kamera sa odpojila, nahlásila chybu alebo prestali chodiť snímky: otvoriť ju znova bez zásahu používateľa. */
    private fun scheduleCameraRecovery(reason: String) {
        if (previewSurface == null || cameraRecoveryJob?.isActive == true) return
        if (cameraReopenAttempts >= MAX_CAMERA_REOPEN_ATTEMPTS) {
            CameraDiagnostics.log("CAMERA_RECOVERY", "Vzdávam obnovu po $cameraReopenAttempts pokusoch: $reason")
            _uiState.update { it.copy(errorMessage = "The camera stopped responding. Reopen the app.") }
            return
        }
        cameraReopenAttempts++
        val attempt = cameraReopenAttempts
        CameraDiagnostics.log("CAMERA_RECOVERY", "Pokus $attempt/$MAX_CAMERA_REOPEN_ATTEMPTS: $reason")
        cameraRecoveryJob = coroutineScope.launch {
            delay(500L * attempt)
            if (previewSurface != null) reopenCurrentCamera()
        }
    }

    private fun startFrameWatchdog() {
        if (frameWatchdogJob?.isActive == true) return
        frameWatchdogJob = coroutineScope.launch {
            while (true) {
                delay(2_000L)
                if (captureSession == null || previewSurface == null) continue
                val now = System.currentTimeMillis()
                // Počas expozície spúšte náhľad legitímne stojí
                if (_uiState.value.isCapturing) {
                    lastFrameAtMs = now
                    continue
                }
                val limit = maxOf(FRAME_STALL_LIMIT_MS, lastPreviewExposureMs * 3)
                val silence = now - lastFrameAtMs
                if (silence > limit) {
                    lastFrameAtMs = now
                    scheduleCameraRecovery("žiadna snímka náhľadu ${silence} ms (kamera ${cameraDevice?.id})")
                }
            }
        }
    }

    private fun reopenCurrentCamera() {
        closeCamera()
        val lens = _uiState.value.selectedLens ?: return
        val surface = previewSurface ?: return
        openCamera(lens, surface)
    }

    fun getOptimalPreviewSize(isLandscape: Boolean = false): Size? {
        val chars = currentCharacteristics ?: return null
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return null
        val sizes = map.getOutputSizes(SurfaceTexture::class.java)
            ?: map.getOutputSizes(Surface::class.java)
            ?: emptyArray()

        val fourToThreeSizes = sizes.filter {
            val aspect = it.width.toFloat() / it.height.toFloat()
            abs(aspect - (4f / 3f)) < 0.05f
        }

        return fourToThreeSizes.maxByOrNull { it.width * it.height }
            ?: sizes.maxByOrNull { it.width * it.height }
    }

    @SuppressLint("MissingPermission")
    private fun openCamera(lens: CameraSensorInfo, surface: Surface) {
        startBackgroundThread()
        try {
            val chars = cameraManager.getCameraCharacteristics(lens.id)
            currentCharacteristics = chars
            currentActiveArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            currentSensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90

            getOptimalPreviewSize()?.let { size ->
                previewSurfaceTexture?.setDefaultBufferSize(size.width, size.height)
                CameraDiagnostics.log("LENS_OPEN", "Preview for ID ${lens.id}: ${size.width}x${size.height}")
            }

            val minFocusDist = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
            val isUw = lens.label.contains("UW", ignoreCase = true) ||
                    lens.label.contains("0.6", ignoreCase = true) ||
                    lens.focalLength < 3.0f
            hasAutofocus = if (isUw) false else minFocusDist > 0f

            val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val minIso = isoRange?.lower ?: 50
            val maxIso = isoRange?.upper ?: 3200

            val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val minExp = expRange?.lower ?: 125_000L
            val maxExp = maxOf(expRange?.upper ?: 30_000_000_000L, 30_000_000_000L)

            val hasRearFlash = try {
                cameraManager.getCameraCharacteristics("0").get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } catch (_: Exception) { false }

            val isFlashAvail = if (lens.isFrontFacing) {
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } else {
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true || hasRearFlash
            }
            val aeModes = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES) ?: intArrayOf()
            val autoFlashAvail = aeModes.contains(CameraCharacteristics.CONTROL_AE_MODE_ON_AUTO_FLASH) || (!lens.isFrontFacing && hasRearFlash)

            _uiState.update { state ->
                state.copy(
                    minIso = minIso,
                    maxIso = maxIso,
                    minExposureTimeNs = minExp,
                    maxExposureTimeNs = maxExp,
                    isFlashAvailable = isFlashAvail,
                    isAutoFlashSupported = autoFlashAvail,
                    flashMode = if (isFlashAvail) state.flashMode else FlashMode.OFF
                )
            }

            val rawSize = lens.rawSize
            rawImageReader = ImageReader.newInstance(
                rawSize.width,
                rawSize.height,
                ImageFormat.RAW_SENSOR,
                2
            ).apply {
                setOnImageAvailableListener({ reader ->
                    val image = reader.acquireNextImage() ?: return@setOnImageAvailableListener
                    Log.d(TAG, "RAW image received timestamp=${image.timestamp}")
                    synchronized(captureSyncLock) {
                        val result = pendingStillCaptureResult
                        val customName = pendingCustomFileName
                        if (result != null) {
                            pendingStillCaptureResult = null
                            pendingCustomFileName = null
                            processAndSaveDng(image, result, customFileName = customName)
                        } else {
                            pendingStillImage = image
                        }
                    }
                }, backgroundHandler)
            }

            lastActivePhysicalId = null
            activeLens = lens
            CameraDiagnostics.log(
                "LENS_OPEN",
                "Lens ${lens.label}: opening ID ${lens.id}" +
                    (if (isStandaloneTele(lens)) " (standalone sensor)" else "") +
                    (lens.logicalParentId?.let { " (fallback: logical $it + physical stream ${lens.physicalCameraId})" } ?: "") +
                    " | min focus $minFocusDist dpt, AF=$hasAutofocus, zoom=${lens.zoomRatio}"
            )

            tryOpenDevice(lens.id, lens, surface) {
                val fallback = teleFallbackLens
                if (isStandaloneTele(lens) && fallback != null) {
                    CameraDiagnostics.log("LENS_OPEN", "Standalone sensor ${lens.id} cannot be opened, using fallback: logical ${fallback.logicalParentId} + physical ${fallback.physicalCameraId}")
                    closeCamera()
                    openCamera(fallback, surface)
                } else if (lens.logicalParentId != null && lens.id != lens.logicalParentId) {
                    tryOpenDevice(lens.logicalParentId, lens, surface, null)
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error opening camera ${lens.id}", e)
            _uiState.update { it.copy(errorMessage = "Could not open the camera: ${e.message}") }
        }
    }

    @SuppressLint("MissingPermission")
    private fun tryOpenDevice(
        cameraIdToOpen: String,
        lens: CameraSensorInfo,
        surface: Surface,
        onFail: (() -> Unit)?
    ) {
        try {
            cameraManager.openCamera(cameraIdToOpen, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    dismissErrorMessage()
                    createCaptureSession(camera, surface, lens, cameraIdToOpen)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    val wasCurrent = cameraDevice == camera
                    camera.close()
                    if (wasCurrent) cameraDevice = null
                    CameraDiagnostics.log("CAMERA_RECOVERY", "Kamera ${camera.id} odpojená systémom")
                    if (wasCurrent) coroutineScope.launch { scheduleCameraRecovery("odpojenie kamery ${camera.id}") }
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    val wasCurrent = cameraDevice == camera || cameraDevice == null
                    camera.close()
                    if (cameraDevice == camera) cameraDevice = null
                    CameraDiagnostics.log("CAMERA_RECOVERY", "Chyba kamery ${camera.id}, kód $error")
                    if (onFail != null) {
                        onFail()
                    } else if (wasCurrent) {
                        coroutineScope.launch { scheduleCameraRecovery("chyba kamery ${camera.id}, kód $error") }
                    }
                }
            }, backgroundHandler)
        } catch (e: Exception) {
            if (onFail != null) onFail()
            else _uiState.update { it.copy(errorMessage = "Camera error: ${e.message}") }
        }
    }

    private fun createCaptureSession(
        camera: CameraDevice,
        surface: Surface,
        lens: CameraSensorInfo,
        openedCameraId: String
    ) {
        val readerSurface = rawImageReader?.surface ?: return
        try {
            val isLogicalWithPhysicalTarget = openedCameraId == lens.logicalParentId && lens.physicalCameraId != null
            if (isLogicalWithPhysicalTarget && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val previewOutput = OutputConfiguration(surface).apply {
                    setPhysicalCameraId(lens.physicalCameraId)
                }
                val rawOutput = OutputConfiguration(readerSurface).apply {
                    setPhysicalCameraId(lens.physicalCameraId)
                }

                camera.createCaptureSessionByOutputConfigurations(
                    listOf(previewOutput, rawOutput),
                    object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            if (cameraDevice != camera) {
                                try { session.close() } catch (_: Exception) {}
                                return
                            }
                            captureSession = session
                            startPreview(camera, session, surface, lens, openedCameraId)
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            if (cameraDevice != camera) return
                            createFallbackSession(camera, surface, readerSurface, lens, openedCameraId)
                        }
                    },
                    backgroundHandler
                )
            } else {
                createFallbackSession(camera, surface, readerSurface, lens, openedCameraId)
            }
        } catch (e: Exception) {
            createFallbackSession(camera, surface, readerSurface, lens, openedCameraId)
        }
    }

    private fun createFallbackSession(
        camera: CameraDevice,
        surface: Surface,
        readerSurface: Surface,
        lens: CameraSensorInfo,
        openedCameraId: String
    ) {
        if (cameraDevice != camera) return
        try {
            val targets = listOf(surface, readerSurface)
            camera.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    if (cameraDevice != camera) {
                        try { session.close() } catch (_: Exception) {}
                        return
                    }
                    captureSession = session
                    startPreview(camera, session, surface, lens, openedCameraId)
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    if (cameraDevice != camera) return
                    val fallback = teleFallbackLens
                    val previewSurfaceNow = previewSurface
                    if (isStandaloneTele(lens) && fallback != null && previewSurfaceNow != null) {
                        CameraDiagnostics.log("LENS_OPEN", "Stream configuration for ID ${lens.id} failed, using fallback: logical ${fallback.logicalParentId} + physical ${fallback.physicalCameraId}")
                        closeCamera()
                        openCamera(fallback, previewSurfaceNow)
                        return
                    }
                    CameraDiagnostics.log("LENS_OPEN", "Stream configuration for ID ${lens.id} failed")
                    _uiState.update { it.copy(errorMessage = "Preview setup failed.") }
                }
            }, backgroundHandler)
        } catch (e: Exception) {
            Log.e(TAG, "Error in createFallbackSession", e)
        }
    }

    private fun startPreview(
        camera: CameraDevice,
        session: CameraCaptureSession,
        surface: Surface,
        lens: CameraSensorInfo,
        openedCameraId: String
    ) {
        if (cameraDevice != camera) {
            Log.w(TAG, "startPreview ignored: cameraDevice already closed or replaced")
            return
        }
        try {
            hasAwbConverged = false
            val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(surface)
                set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)

                if (hasAutofocus) {
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                } else {
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                }

                set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_DISABLED)
                set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF)

                applyExposureSettingsToBuilder(this)

                val isDirectPhysicalTele = openedCameraId == "3" || (lens.id == "3" && openedCameraId != "0") || isStandaloneTele(lens)
                if (!isDirectPhysicalTele && lens.zoomRatio > 1.0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    set(CaptureRequest.CONTROL_ZOOM_RATIO, lens.zoomRatio)
                }
            }
            previewRequestBuilder = builder
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
            lastFrameAtMs = System.currentTimeMillis()
            startFrameWatchdog()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "CameraDevice was closed during startPreview: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting preview", e)
        }
    }

    // 1. Continuous exposure and EV diff calculation in preview
    private val previewCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val measuredExpTime = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 33_333_333L
            lastFrameAtMs = System.currentTimeMillis()
            lastPreviewExposureMs = measuredExpTime / 1_000_000L
            cameraReopenAttempts = 0
            val measuredIso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 100
            val afState = result.get(CaptureResult.CONTROL_AF_STATE)
            val aeState = result.get(CaptureResult.CONTROL_AE_STATE)
            val focusDist = result.get(CaptureResult.LENS_FOCUS_DISTANCE)
            val awbState = result.get(CaptureResult.CONTROL_AWB_STATE)
            val awbGains = result.get(CaptureResult.COLOR_CORRECTION_GAINS)
            val awbTransform = result.get(CaptureResult.COLOR_CORRECTION_TRANSFORM)
            if (awbGains != null) lastAwbGains = awbGains
            if (awbTransform != null) lastAwbTransform = awbTransform
            if (awbState == CaptureResult.CONTROL_AWB_STATE_CONVERGED || awbState == CaptureResult.CONTROL_AWB_STATE_LOCKED) {
                if (!hasAwbConverged) {
                    hasAwbConverged = true
                    if (_uiState.value.isAeLocked) {
                        updatePreviewExposure()
                    }
                }
            }

            // 3x physically focuses down to ~15 cm although declared at 40 cm
            if (!ENABLE_TELE_CLOSE_FOCUS_OVERDRIVE && isStandaloneTele(activeLens) && hasAutofocus && !isManualFocusActive &&
                focusDist != null && focusDist > TELE_MIN_FOCUS_DPT + 0.01f
            ) {
                CameraDiagnostics.log("AF_CLAMP", "[camera ${cameraDevice?.id}] AF moved to ${String.format(Locale.US, "%.2f", focusDist)} dpt (${(100f / focusDist).toInt()} cm) -> clamped at 40.1 cm")
                lastFocusDistance = TELE_MIN_FOCUS_DPT
                lockFocusForManualDmf()
            }

            // On standalone 3x, log where AF actually focuses (on change >= 0.1 dpt)
            if (isStandaloneTele(activeLens) && focusDist != null && !isManualFocusActive) {
                val prev = lastLoggedAfDistance
                if (prev == null || abs(focusDist - prev) >= 0.1f) {
                    lastLoggedAfDistance = focusDist
                    val cm = if (focusDist > 0.01f) "${(100f / focusDist).toInt()} cm" else "∞"
                    CameraDiagnostics.log("AF_DIST", "[camera ${cameraDevice?.id}] AF focusing at ${String.format(Locale.US, "%.2f", focusDist)} dpt ($cm), AF_STATE=${result.get(CaptureResult.CONTROL_AF_STATE)}, limit ${getMaxFocusDistance()} dpt")
                }
            }

            // Detect silent lens switch in logical camera (e.g. 3x -> 1x crop on close focus)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val activePhysId = result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID)
                if (activePhysId != null && activePhysId != lastActivePhysicalId) {
                    CameraDiagnostics.log(
                        "LENS_SWITCH",
                        "Active physical sensor: ${lastActivePhysicalId ?: "-"} -> $activePhysId (camera ${cameraDevice?.id}, focus ${focusDist ?: "?"} dpt)"
                    )
                    lastActivePhysicalId = activePhysId
                }
            }

            // In manual focus (DMF), sensor must not overwrite chosen value
            if (focusDist != null && focusDist > 0f && !isManualFocusActive) {
                val maxLimit = getMaxFocusDistance()
                lastFocusDistance = if (maxLimit > 0f) focusDist.coerceIn(0f, maxLimit) else focusDist
            }

            val isAfFocused = afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
                              afState == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED ||
                              !hasAutofocus
            val isAfFailed = afState == CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED

            val state = _uiState.value

            if (!state.isAeLocked && (state.manualIso == null || state.manualExposureTimeNs == null)) {
                lastMeasuredIso = measuredIso
                lastMeasuredExpTime = measuredExpTime
            }

            if (isAwaitingAeConvergence) {
                val timeElapsed = System.currentTimeMillis() - aePrecaptureStartTime
                CameraDiagnostics.logFrame(aeState, measuredIso, measuredExpTime, timeElapsed, true)

                if (aeState == CaptureResult.CONTROL_AE_STATE_SEARCHING ||
                    aeState == CaptureResult.CONTROL_AE_STATE_PRECAPTURE
                ) {
                    aePrecaptureStarted = true
                }
                val isConverged = aeState == CaptureResult.CONTROL_AE_STATE_CONVERGED ||
                                  aeState == CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED ||
                                  aeState == CaptureResult.CONTROL_AE_STATE_LOCKED

                if (aePrecaptureStarted && isConverged && timeElapsed >= 280L) {
                    isAwaitingAeConvergence = false
                    aePrecaptureStarted = false
                    aeLockJob?.cancel()
                    lastMeasuredIso = measuredIso
                    lastMeasuredExpTime = measuredExpTime
                    coroutineScope.launch {
                        lockCurrentExposure(measuredIso, measuredExpTime)
                    }
                }
            }

            val displayIso: Int
            val displayExpTime: Long

            if (state.manualIso != null && state.manualExposureTimeNs != null) {
                displayIso = state.manualIso.coerceIn(state.minIso, state.maxIso)
                displayExpTime = state.manualExposureTimeNs.coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)
            } else if (state.manualIso != null) {
                displayIso = state.manualIso.coerceIn(state.minIso, state.maxIso)
                if (state.isAeLocked && state.lockedExposureTimeNs != null) {
                    displayExpTime = state.lockedExposureTimeNs.coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)
                } else {
                    val factor = lastMeasuredIso.toDouble() / displayIso.toDouble()
                    var calculatedExp = (lastMeasuredExpTime.toDouble() * factor).toLong()

                    if (state.antiBlurMinShutterSpeedNs > 0L && calculatedExp > state.antiBlurMinShutterSpeedNs) {
                        calculatedExp = state.antiBlurMinShutterSpeedNs
                    }
                    displayExpTime = calculatedExp.coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)
                }
            } else if (state.manualExposureTimeNs != null) {
                displayExpTime = state.manualExposureTimeNs.coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)
                if (state.isAeLocked && state.lockedIso != null) {
                    displayIso = state.lockedIso.coerceIn(state.minIso, state.maxIso)
                } else {
                    val factor = lastMeasuredExpTime.toDouble() / displayExpTime.toDouble()
                    var calculatedIso = (lastMeasuredIso.toDouble() * factor).toInt()

                    val maxAllowedIso = if (state.maxAutoIsoLimit > 0) state.maxAutoIsoLimit else state.maxIso
                    val safeMaxIso = maxOf(state.minIso, maxAllowedIso)
                    displayIso = calculatedIso.coerceIn(state.minIso, safeMaxIso)
                }
            } else if (state.isAeLocked) {
                displayIso = state.lockedIso ?: lastMeasuredIso
                displayExpTime = state.lockedExposureTimeNs ?: lastMeasuredExpTime
            } else {
                var calcIso = lastMeasuredIso
                var calcExp = lastMeasuredExpTime

                if (state.maxAutoIsoLimit > 0 && calcIso > state.maxAutoIsoLimit) {
                    val factor = calcIso.toDouble() / state.maxAutoIsoLimit.toDouble()
                    calcExp = (calcExp.toDouble() * factor).toLong()
                    calcIso = state.maxAutoIsoLimit
                }

                if (state.antiBlurMinShutterSpeedNs > 0L && calcExp > state.antiBlurMinShutterSpeedNs) {
                    val factor = calcExp.toDouble() / state.antiBlurMinShutterSpeedNs.toDouble()
                    calcExp = state.antiBlurMinShutterSpeedNs
                    val maxAllowedIso = if (state.maxAutoIsoLimit > 0) state.maxAutoIsoLimit else state.maxIso
                    val safeMaxIso = maxOf(state.minIso, maxAllowedIso)
                    calcIso = (calcIso.toDouble() * factor).toInt().coerceIn(state.minIso, safeMaxIso)
                }

                displayIso = calcIso
                displayExpTime = calcExp
            }

            val currentProduct = displayIso.toDouble() * (displayExpTime.toDouble() / 1_000_000_000.0)
            val meterProduct = lastMeasuredIso.toDouble() * (lastMeasuredExpTime.toDouble() / 1_000_000_000.0)
            val evDiff = if (meterProduct > 0.0 && currentProduct > 0.0) {
                log2(currentProduct / meterProduct)
            } else 0.0

            val evFormatted = when {
                abs(evDiff) < 0.15 -> "±0.0 EV"
                evDiff > 0 -> String.format(Locale.US, "+%.1f EV", evDiff)
                else -> String.format(Locale.US, "%.1f EV", evDiff)
            }

            val expFormatted = CameraUtils.formatExposureSeconds(displayExpTime)

            // Night shortcut is evaluated against real physical darkness (subtract bias)
            val uncalibratedPhysicalEv = evDiff - state.exposureCalibrationEv

            _uiState.update {
                it.copy(
                    iso = displayIso,
                    exposureTimeNs = displayExpTime,
                    exposureTimeFormatted = expFormatted,
                    evOffsetFormatted = evFormatted,
                    rawEvDiff = uncalibratedPhysicalEv,
                    isFocused = isAfFocused,
                    isFocusFailed = if (isAfFailed) true else if (isAfFocused) false else it.isFocusFailed
                )
            }
        }
    }

    private fun applyExposureSettingsToBuilder(builder: CaptureRequest.Builder) {
        val state = _uiState.value

        builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)

        if (state.isAeLocked && hasAwbConverged) {
            builder.set(CaptureRequest.CONTROL_AWB_LOCK, true)
        } else {
            builder.set(CaptureRequest.CONTROL_AWB_LOCK, false)
        }

        if (state.isAeLocked || (state.manualIso != null && state.manualExposureTimeNs != null)) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            builder.set(CaptureRequest.CONTROL_AE_LOCK, false)

            val targetIso = (state.manualIso ?: state.lockedIso ?: state.iso ?: lastMeasuredIso).coerceIn(state.minIso, state.maxIso)
            val targetExp = (state.manualExposureTimeNs ?: state.lockedExposureTimeNs ?: state.exposureTimeNs ?: lastMeasuredExpTime).coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)

            val previewExp = minOf(targetExp, 200_000_000L).coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)
            val boostRatio = targetExp.toDouble() / previewExp.toDouble()
            val previewIso = (targetIso * boostRatio).toInt().coerceIn(state.minIso, state.maxIso)
            val frameDur = maxOf(previewExp, 33_333_333L)

            builder.set(CaptureRequest.SENSOR_SENSITIVITY, previewIso)
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, previewExp)
            builder.set(CaptureRequest.SENSOR_FRAME_DURATION, frameDur)

            CameraDiagnostics.logApplyExposure(
                aeMode = CaptureRequest.CONTROL_AE_MODE_OFF,
                targetIso = targetIso,
                targetExp = targetExp,
                previewIso = previewIso,
                previewExp = previewExp,
                frameDuration = frameDur
            )
        } else {
            builder.set(CaptureRequest.CONTROL_AE_LOCK, false)

            val aeMode = when (state.flashMode) {
                FlashMode.ON -> CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH
                else -> CaptureRequest.CONTROL_AE_MODE_ON
            }
            builder.set(CaptureRequest.CONTROL_AE_MODE, aeMode)

            val compStep = currentCharacteristics?.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)
            val compRange = currentCharacteristics?.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
            if (compStep != null && compRange != null && compStep.toFloat() > 0f) {
                val targetIndex = (state.exposureCalibrationEv / compStep.toFloat()).roundToInt().coerceIn(compRange.lower, compRange.upper)
                builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, targetIndex)
            }

            val availableFpsRanges = currentCharacteristics?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            val lowestFpsRange = availableFpsRanges?.filter { it.upper >= 30 }?.minByOrNull { it.lower }
            if (lowestFpsRange != null) {
                builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, lowestFpsRange)
            }

            CameraDiagnostics.logApplyExposure(
                aeMode = aeMode,
                targetIso = lastMeasuredIso,
                targetExp = lastMeasuredExpTime,
                previewIso = lastMeasuredIso,
                previewExp = lastMeasuredExpTime,
                frameDuration = 33_333_333L
            )
        }

        val torchActive = state.flashMode == FlashMode.TORCH && !isTorchSuspendedForViewer
        if (torchActive) {
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
        } else {
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
        }

        CameraExperimental.applyToPreview(builder, state)
    }

    private fun updatePreviewExposure() {
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        if (cameraDevice == null) return
        try {
            applyExposureSettingsToBuilder(builder)
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "CameraDevice closed during updatePreviewExposure: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Error updating preview exposure", e)
        }
    }

    fun setFlashMode(mode: FlashMode) {
        if (!_uiState.value.isFlashAvailable) return
        isTorchSuspendedForViewer = false
        _uiState.update { it.copy(flashMode = mode) }
        updatePreviewExposure()
        updateStandaloneTorchState(mode == FlashMode.TORCH)
    }

    private fun updateStandaloneTorchState(enabled: Boolean) {
        val openedId = cameraDevice?.id
        val isFront = _uiState.value.selectedLens?.isFrontFacing == true
        if (openedId != null && openedId != "0" && !isFront) {
            try {
                cameraManager.setTorchMode("0", enabled)
            } catch (_: Exception) {}
        }
    }

    fun cycleFlashMode() {
        if (!_uiState.value.isFlashAvailable) return
        val nextMode = when (_uiState.value.flashMode) {
            FlashMode.OFF -> FlashMode.ON
            FlashMode.ON -> FlashMode.TORCH
            FlashMode.TORCH -> FlashMode.OFF
            else -> FlashMode.OFF
        }
        setFlashMode(nextMode)
    }

    fun turnOffFlash() {
        setFlashMode(FlashMode.OFF)
    }

    fun setMaxAutoIsoLimit(maxIso: Int) {
        val lensKey = _uiState.value.selectedLens?.uniqueKey ?: "default"
        preferences.setMaxAutoIso(lensKey, maxIso)
        _uiState.update { it.copy(maxAutoIsoLimit = maxIso) }
        updatePreviewExposure()
    }

    fun setAntiBlurMinShutterSpeed(nanoseconds: Long) {
        val lensKey = _uiState.value.selectedLens?.uniqueKey ?: "default"
        preferences.setAntiBlurMinShutterSpeed(lensKey, nanoseconds)
        _uiState.update { it.copy(antiBlurMinShutterSpeedNs = nanoseconds) }
        updatePreviewExposure()
    }

    fun setManualIso(iso: Int?) {
        preferences.setLastManualIso(iso)
        _uiState.update {
            val isPureManual = iso != null && it.manualExposureTimeNs != null
            it.copy(
                manualIso = iso,
                lockedIso = null,
                isAeLocked = if (isPureManual) false else it.isAeLocked
            )
        }
        updatePreviewExposure()
    }

    fun unlockIso() {
        setManualIso(null)
    }

    fun setManualExposureTime(nanoseconds: Long?) {
        preferences.setLastManualExposureTime(nanoseconds)
        _uiState.update {
            val isPureManual = it.manualIso != null && nanoseconds != null
            it.copy(
                manualExposureTimeNs = nanoseconds,
                lockedExposureTimeNs = null,
                isAeLocked = if (isPureManual) false else it.isAeLocked
            )
        }
        updatePreviewExposure()
    }

    fun unlockExposureTime() {
        setManualExposureTime(null)
    }

    fun resetAllToAuto() {
        isManualFocusActive = false
        preferences.setLastManualIso(null)
        preferences.setLastManualExposureTime(null)
        cancelTimer()
        aeLockJob?.cancel()
        isAwaitingAeConvergence = false
        aePrecaptureStarted = false
        _uiState.update {
            it.copy(
                isAeLocked = false,
                isAfLocked = false,
                isFocused = !hasAutofocus,
                showFocusRing = false,
                focusPoint = null,
                lockedIso = null,
                lockedExposureTimeNs = null,
                manualIso = null,
                manualExposureTimeNs = null,
                activeSlider = SliderMode.NONE
            )
        }
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        try {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            builder.set(CaptureRequest.CONTROL_AE_LOCK, false)
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, 33_333_333L)
            builder.set(CaptureRequest.SENSOR_FRAME_DURATION, 33_333_333L)
            if (hasAutofocus) {
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                builder.set(CaptureRequest.CONTROL_AF_REGIONS, null)
            }
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, null)
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
        } catch (e: Exception) {
            Log.e(TAG, "Error resetting to auto", e)
        }
    }

    fun toggleSlider(mode: SliderMode) {
        _uiState.update {
            it.copy(activeSlider = if (it.activeSlider == mode) SliderMode.NONE else mode)
        }
    }

    fun isMacroAfSupported(chars: CameraCharacteristics? = currentCharacteristics): Boolean {
        if (!hasAutofocus) return false
        val modes = chars?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: return false
        return modes.contains(CaptureRequest.CONTROL_AF_MODE_MACRO)
    }

    fun onTapToFocus(touchX: Float, touchY: Float, viewWidth: Int, viewHeight: Int) {
        isManualFocusActive = false
        lastViewWidth = viewWidth
        lastViewHeight = viewHeight
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        val activeArray = currentActiveArray ?: return

        val meteringRect = CameraUtils.calculateMeteringRectangle(
            touchX, touchY, viewWidth, viewHeight, activeArray, currentSensorOrientation
        )

        val isAeCurrentlyLocked = _uiState.value.isAeLocked
        val supportsMacro = isMacroAfSupported()
        val afMode = if (supportsMacro) {
            CaptureRequest.CONTROL_AF_MODE_MACRO
        } else {
            CaptureRequest.CONTROL_AF_MODE_AUTO
        }
        CameraDiagnostics.log(
            "AF_MACRO",
            "onTapToFocus: using ${if (supportsMacro) "CONTROL_AF_MODE_MACRO" else "CONTROL_AF_MODE_AUTO"} [camera ${cameraDevice?.id}, lens ${activeLens?.label}]"
        )

        _uiState.update {
            it.copy(
                focusPoint = Offset(touchX, touchY),
                showFocusRing = true,
                isFocused = !hasAutofocus,
                isFocusFailed = false,
                isAfLocked = hasAutofocus
            )
        }

        try {
            if (hasAutofocus) {
                builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_CANCEL)
                session.capture(builder.build(), null, backgroundHandler)

                builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(meteringRect))
                builder.set(CaptureRequest.CONTROL_AF_MODE, afMode)
                builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
            }

            if (!isAeCurrentlyLocked) {
                builder.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(meteringRect))
                if (_uiState.value.manualIso == null && _uiState.value.manualExposureTimeNs == null) {
                    builder.set(CaptureRequest.CONTROL_AE_LOCK, false)
                }
            }

            session.capture(builder.build(), null, backgroundHandler)

            if (hasAutofocus) {
                builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
            }
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)

            if (hasAutofocus) {
                coroutineScope.launch {
                    val startMs = System.currentTimeMillis()
                    while (isActive && (System.currentTimeMillis() - startMs) < 1400L) {
                        delay(50L)
                        if (_uiState.value.isFocused || _uiState.value.isFocusFailed) {
                            break
                        }
                    }
                    if (!_uiState.value.isFocused && _uiState.value.showFocusRing) {
                        _uiState.update { it.copy(isFocusFailed = true) }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during focusing", e)
        }
    }

    /**
     * Re-focuses autofocus at the exact center of the DMF loupe.
     * Keeps AE Lock and AE regions 100% intact and untouched.
     * Waits for real AF convergence before freezing into manual DMF.
     */
    fun refocusAtLoupe(touchX: Float, touchY: Float, viewWidth: Int, viewHeight: Int) {
        if (!hasAutofocus) return
        isManualFocusActive = false
        lastViewWidth = viewWidth
        lastViewHeight = viewHeight
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        val activeArray = currentActiveArray ?: return

        val meteringRect = CameraUtils.calculateMeteringRectangle(
            touchX, touchY, viewWidth, viewHeight, activeArray, currentSensorOrientation
        )

        val supportsMacro = isMacroAfSupported()
        val afMode = if (supportsMacro) {
            CaptureRequest.CONTROL_AF_MODE_MACRO
        } else {
            CaptureRequest.CONTROL_AF_MODE_AUTO
        }
        CameraDiagnostics.log(
            "AF_MACRO",
            "refocusAtLoupe: using ${if (supportsMacro) "CONTROL_AF_MODE_MACRO" else "CONTROL_AF_MODE_AUTO"} [camera ${cameraDevice?.id}, lens ${activeLens?.label}]"
        )

        // Keep AE lock intact, unlock AF temporarily to focus on loupe center
        _uiState.update { it.copy(isAfLocked = false, isFocused = false, isFocusFailed = false) }

        try {
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_CANCEL)
            session.capture(builder.build(), null, backgroundHandler)

            builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(meteringRect))
            builder.set(CaptureRequest.CONTROL_AF_MODE, afMode)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
            session.capture(builder.build(), null, backgroundHandler)

            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)

            coroutineScope.launch {
                val startMs = System.currentTimeMillis()
                // Wait for sensor to converge focus (up to 1400ms timeout)
                while (isActive && (System.currentTimeMillis() - startMs) < 1400L) {
                    delay(50L)
                    if (_uiState.value.isFocused || _uiState.value.isFocusFailed) {
                        break
                    }
                }
                if (!_uiState.value.isFocused) {
                    _uiState.update { it.copy(isFocusFailed = true) }
                }
                lockFocusForManualDmf()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error refocusing at loupe", e)
        }
    }
    fun onLongPressLock(touchX: Float, touchY: Float, viewWidth: Int, viewHeight: Int) {
        isManualFocusActive = false
        lastViewWidth = viewWidth
        lastViewHeight = viewHeight
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        val activeArray = currentActiveArray ?: return

        val meteringRect = CameraUtils.calculateMeteringRectangle(
            touchX, touchY, viewWidth, viewHeight, activeArray, currentSensorOrientation
        )

        val state = _uiState.value
        val isPureManual = state.manualIso != null && state.manualExposureTimeNs != null
        val shouldLockAe = !isPureManual

        aeLockJob?.cancel()
        isAwaitingAeConvergence = false
        aePrecaptureStarted = false
        aePrecaptureStartTime = System.currentTimeMillis()

        CameraDiagnostics.logLongPress(
            touchX = touchX,
            touchY = touchY,
            isAeLocked = state.isAeLocked,
            lockedIso = state.lockedIso,
            lockedExpNs = state.lockedExposureTimeNs,
            manualIso = state.manualIso,
            manualExpNs = state.manualExposureTimeNs,
            maxAutoIso = state.maxAutoIsoLimit,
            antiBlurNs = state.antiBlurMinShutterSpeedNs
        )

        _uiState.update {
            it.copy(
                focusPoint = Offset(touchX, touchY),
                showFocusRing = true,
                isFocused = !hasAutofocus,
                isAeLocked = false,
                isAfLocked = hasAutofocus,
                lockedIso = null,
                lockedExposureTimeNs = null
            )
        }

        try {
            if (hasAutofocus) {
                builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(meteringRect))
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
                builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
            }
            if (shouldLockAe) {
                builder.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(meteringRect))
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                builder.set(CaptureRequest.CONTROL_AE_LOCK, false)
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, 33_333_333L)
                builder.set(CaptureRequest.SENSOR_FRAME_DURATION, 33_333_333L)
                builder.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CameraMetadata.CONTROL_AE_PRECAPTURE_TRIGGER_START)
                isAwaitingAeConvergence = true
            }

            session.capture(builder.build(), null, backgroundHandler)

            if (hasAutofocus) {
                builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
            }
            if (shouldLockAe) {
                builder.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CameraMetadata.CONTROL_AE_PRECAPTURE_TRIGGER_IDLE)
            }
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)

            if (shouldLockAe) {
                aeLockJob = coroutineScope.launch {
                    delay(1200)
                    if (isAwaitingAeConvergence) {
                        isAwaitingAeConvergence = false
                        aePrecaptureStarted = false
                        if (lastMeasuredExpTime < 190_000_000L) {
                            lockCurrentExposure(lastMeasuredIso, lastMeasuredExpTime)
                        } else {
                            CameraDiagnostics.log("TIMEOUT_GUARD", "Sensor did not converge from manual in time, lock skipped.")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error activating AE/AF lock", e)
        }
    }

    private fun lockCurrentExposure(rawIso: Int, rawExpTime: Long) {
        val curState = _uiState.value
        if (curState.manualIso != null && curState.manualExposureTimeNs != null) {
            return
        }

        var newLockedIso: Int? = null
        var newLockedExp: Long? = null

        if (curState.manualIso != null) {
            val manualIso = curState.manualIso.coerceIn(curState.minIso, curState.maxIso)
            val factor = rawIso.toDouble() / manualIso.toDouble()
            var calculatedExp = (rawExpTime.toDouble() * factor).toLong()

            if (curState.antiBlurMinShutterSpeedNs > 0L && calculatedExp > curState.antiBlurMinShutterSpeedNs) {
                calculatedExp = curState.antiBlurMinShutterSpeedNs
            }
            newLockedExp = calculatedExp.coerceIn(curState.minExposureTimeNs, curState.maxExposureTimeNs)
        } else if (curState.manualExposureTimeNs != null) {
            val manualExp = curState.manualExposureTimeNs.coerceIn(curState.minExposureTimeNs, curState.maxExposureTimeNs)
            val factor = rawExpTime.toDouble() / manualExp.toDouble()
            var calculatedIso = (rawIso.toDouble() * factor).toInt()

            val maxAllowedIso = if (curState.maxAutoIsoLimit > 0) curState.maxAutoIsoLimit else curState.maxIso
            val safeMaxIso = maxOf(curState.minIso, maxAllowedIso)
            newLockedIso = calculatedIso.coerceIn(curState.minIso, safeMaxIso)
        } else {
            var calcIso = rawIso
            var calcExp = rawExpTime

            if (curState.maxAutoIsoLimit > 0 && calcIso > curState.maxAutoIsoLimit) {
                val factor = calcIso.toDouble() / curState.maxAutoIsoLimit.toDouble()
                calcExp = (calcExp.toDouble() * factor).toLong()
                calcIso = curState.maxAutoIsoLimit
            }

            if (curState.antiBlurMinShutterSpeedNs > 0L && calcExp > curState.antiBlurMinShutterSpeedNs) {
                val factor = calcExp.toDouble() / curState.antiBlurMinShutterSpeedNs.toDouble()
                calcExp = curState.antiBlurMinShutterSpeedNs
                val maxAllowedIso = if (curState.maxAutoIsoLimit > 0) curState.maxAutoIsoLimit else curState.maxIso
                val safeMaxIso = maxOf(curState.minIso, maxAllowedIso)
                calcIso = (calcIso.toDouble() * factor).toInt().coerceIn(curState.minIso, safeMaxIso)
            }

            newLockedIso = calcIso.coerceIn(curState.minIso, curState.maxIso)
            newLockedExp = calcExp.coerceIn(curState.minExposureTimeNs, curState.maxExposureTimeNs)
        }

        CameraDiagnostics.logLockCalculation(
            rawIso = rawIso,
            rawExpTime = rawExpTime,
            maxAutoIsoLimit = curState.maxAutoIsoLimit,
            antiBlurNs = curState.antiBlurMinShutterSpeedNs,
            resultIso = newLockedIso,
            resultExpNs = newLockedExp
        )

        _uiState.update {
            it.copy(
                isAeLocked = true,
                lockedIso = newLockedIso,
                lockedExposureTimeNs = newLockedExp
            )
        }
        updatePreviewExposure()
    }

    fun toggleAeLock() {
        if (_uiState.value.isAeLocked) {
            unlockAeAf()
        } else {
            lockCurrentExposure(lastMeasuredIso, lastMeasuredExpTime)
        }
    }

    fun unlockAeAf() {
        cancelTimer()
        aeLockJob?.cancel()
        isAwaitingAeConvergence = false
        aePrecaptureStarted = false
        hasAwbConverged = false
        lastAwbGains = null
        lastAwbTransform = null
        _uiState.update {
            it.copy(
                isAeLocked = false,
                isAfLocked = false,
                isFocused = !hasAutofocus,
                showFocusRing = false,
                focusPoint = null,
                lockedIso = null,
                lockedExposureTimeNs = null
            )
        }
        updatePreviewExposure()
    }

    fun lockFocusForManualDmf() {
        if (!hasAutofocus) return
        isManualFocusActive = true
        _uiState.update { it.copy(isAfLocked = true) }

        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        try {
            val maxLimit = getMaxFocusDistance()
            val dist = (lastFocusDistance ?: if (maxLimit > 0f) (maxLimit / 2f) else 1.0f).coerceIn(0f, maxLimit)
            lastFocusDistance = dist

            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_CANCEL)
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, null)
            session.capture(builder.build(), null, backgroundHandler)

            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, dist)
            builder.set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_DISABLED)
            builder.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF)

            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
            CameraDiagnostics.log("DMF_FOCUS", "[camera ${cameraDevice?.id}] Autofocus OFF (CONTROL_AF_MODE_OFF), lens frozen at: $dist dpt (limit $maxLimit dpt)")
        } catch (e: Exception) {
            Log.e(TAG, "Error disabling AF for loupe", e)
        }
    }

    fun getMaxFocusDistance(): Float {
        if (!hasAutofocus) return 0f
        if (isStandaloneTele(activeLens)) {
            if (ENABLE_TELE_CLOSE_FOCUS_OVERDRIVE) {
                return 10.0f // Unlocked limit up to ~10 cm to test physical VCM stop
            }
            val declared = currentCharacteristics?.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 2.5f
            return minOf(declared, TELE_MIN_FOCUS_DPT)
        }
        val is3xTele = (cameraDevice?.id ?: _uiState.value.selectedLens?.id) == "3" ||
                (_uiState.value.selectedLens?.label?.contains("3x", ignoreCase = true) == true)
        if (is3xTele) {
            return if (ENABLE_TELE_CLOSE_FOCUS_OVERDRIVE) 10.0f else 2.5f
        }
        val chars = currentCharacteristics ?: return 10.0f
        return chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 10.0f
    }

    fun getLastFocusDistance(): Float {
        val maxDiopters = getMaxFocusDistance()
        return lastFocusDistance ?: if (maxDiopters > 0f) (maxDiopters / 2f) else 1.0f
    }

    fun adjustManualFocusDistance(deltaDiopters: Float): Float {
        if (!hasAutofocus) return 0f
        isManualFocusActive = true
        val maxDiopters = getMaxFocusDistance()
        if (maxDiopters <= 0f) return 0f

        val current = lastFocusDistance ?: (maxDiopters / 2f)
        val newDist = (current + deltaDiopters).coerceIn(0.0f, maxDiopters)
        lastFocusDistance = newDist

        _uiState.update {
            it.copy(
                isAfLocked = true,
                isFocused = true
            )
        }

        val session = captureSession ?: return newDist
        val builder = previewRequestBuilder ?: return newDist
        try {
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, null)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, newDist)
            builder.set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_DISABLED)
            builder.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF)

            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)

            val formattedDist = if (newDist <= 0.05f) "∞" else {
                val meters = 1.0f / newDist
                when {
                    meters < 0.20f -> "${(meters * 1000).toInt()} mm"
                    meters < 1.0f -> "${(meters * 100).toInt()} cm"
                    else -> String.format(Locale.US, "%.2f m", meters)
                }
            }

            CameraDiagnostics.log(
                "DMF_FOCUS",
                "[camera ${cameraDevice?.id}] Lens shifted to: ${String.format(Locale.US, "%.3f", newDist)} dpt ($formattedDist) | step: ${String.format(Locale.US, "%+.3f", deltaDiopters)}"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error adjusting manual focus distance", e)
        }
        return newDist
    }

    fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
        setTorchContinuous(false)
        _uiState.update { it.copy(isTimerRunning = false, timerRemainingSeconds = null) }
        CameraDiagnostics.log("TIMER", "Self-timer cancelled by tap.")
    }

    private fun playTimerBeep() {
        if (!_uiState.value.isTimerBeepEnabled) return
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
        } catch (_: Exception) {}
    }

    private fun pulseTorch(durationMs: Long) {
        if (!_uiState.value.isFlashAvailable || !_uiState.value.isTimerFlashBlinkEnabled) return
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        try {
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
            updateStandaloneTorchState(true)
            coroutineScope.launch {
                delay(durationMs)
                builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
                updateStandaloneTorchState(false)
            }
        } catch (_: Exception) {}
    }

    private fun setTorchContinuous(on: Boolean) {
        if (!_uiState.value.isFlashAvailable || !_uiState.value.isTimerFlashBlinkEnabled) return
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        try {
            builder.set(CaptureRequest.FLASH_MODE, if (on) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF)
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
            updateStandaloneTorchState(on)
        } catch (_: Exception) {}
    }

    private fun startTimerCountdown(duration: Int, action: () -> Unit) {
        _uiState.update { it.copy(isTimerRunning = true, timerRemainingSeconds = duration) }
        CameraDiagnostics.log("TIMER", "Starting self-timer for $duration seconds")

        timerJob = coroutineScope.launch {
            for (sec in duration downTo 1) {
                _uiState.update { it.copy(timerRemainingSeconds = sec) }

                when {
                    sec > 2 -> {
                        playTimerBeep()
                        pulseTorch(70)
                        delay(1000)
                    }
                    sec == 2 -> {
                        playTimerBeep()
                        pulseTorch(50)
                        delay(500)
                        playTimerBeep()
                        pulseTorch(50)
                        delay(500)
                    }
                    sec == 1 -> {
                        setTorchContinuous(true)
                        for (tick in 0 until 8) {
                            playTimerBeep()
                            delay(125)
                        }
                        setTorchContinuous(false)
                    }
                }
            }
            _uiState.update { it.copy(isTimerRunning = false, timerRemainingSeconds = null) }
            action()
        }
    }

    fun cycleSelfTimer() {
        if (_uiState.value.isTimerRunning) return
        _uiState.update { it.copy(selfTimer = it.selfTimer.next()) }
        CameraDiagnostics.log("TIMER", "Self-timer: ${_uiState.value.selfTimer}")
    }

    fun turnOffSelfTimer() {
        if (_uiState.value.isTimerRunning) cancelTimer()
        _uiState.update { it.copy(selfTimer = SelfTimer.OFF) }
    }

    fun setFocusBracketStepMultiplier(multiplier: Float) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putFloat("focus_bracket_step", multiplier).apply()
        _uiState.update { it.copy(focusBracketStepMultiplier = multiplier) }
    }

    fun currentFocusBracketStep(): Float {
        val lens = activeLens ?: _uiState.value.selectedLens
        val isTele = isStandaloneTele(lens) || lens?.label?.contains("3x", ignoreCase = true) == true
        val base = if (isTele) 0.25f else 0.60f
        return base * _uiState.value.focusBracketStepMultiplier
    }

    private suspend fun moveLensAndSettle(distance: Float) {
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        try {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, distance)
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
        } catch (e: Exception) {
            Log.w(TAG, "Lens movement for focus bracketing failed", e)
        }
        delay(350)
    }

    private fun takeFocusBracketingPictures(onShutterFeedback: () -> Unit) {
        if (!hasAutofocus) {
            _uiState.update { it.copy(errorMessage = "Focus bracketing needs a lens with autofocus.") }
            executeSingleRawCapture(onShutterFeedback)
            return
        }
        val state = _uiState.value
        val stillIso = (state.manualIso ?: state.lockedIso ?: state.iso ?: lastMeasuredIso).coerceIn(state.minIso, state.maxIso)
        val stillExp = (state.manualExposureTimeNs ?: state.lockedExposureTimeNs ?: state.exposureTimeNs ?: lastMeasuredExpTime).coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)

        val maxDiopters = getMaxFocusDistance()
        val center = lastFocusDistance ?: (maxDiopters / 2f)
        val step = currentFocusBracketStep()
        val (near, mid, far) = CameraUtils.focusBracketDistances(center, step, maxDiopters)
        val seriesTimestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

        val wasManualFocus = isManualFocusActive
        val previousAfMode = previewRequestBuilder?.get(CaptureRequest.CONTROL_AF_MODE)
        isManualFocusActive = true

        CameraDiagnostics.log(
            "FOCUS_BRACKET",
            "Starting focus bracket series [camera ${cameraDevice?.id}] step ±${String.format(Locale.US, "%.2f", step)} dpt: " +
                listOf(near, mid, far).joinToString(" | ") { d ->
                    String.format(Locale.US, "%.2f dpt (%s)", d, if (d > 0.01f) "${(100f / d).toInt()} cm" else "∞")
                }
        )

        coroutineScope.launch {
            try {
                listOf(near, mid, far).forEachIndexed { index, distance ->
                    moveLensAndSettle(distance)
                    captureStillFrame(
                        stillIso, stillExp, onShutterFeedback,
                        forceFixedFocus = distance,
                        customFileName = "RAW_${seriesTimestamp}_FOCUS_${index + 1}of3.dng"
                    )
                    waitForStillCapture()
                }
            } finally {
                lastFocusDistance = mid
                isManualFocusActive = wasManualFocus
                val builder = previewRequestBuilder
                val session = captureSession
                if (builder != null && session != null) {
                    try {
                        if (wasManualFocus || previousAfMode == null) {
                            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, mid)
                        } else {
                            builder.set(CaptureRequest.CONTROL_AF_MODE, previousAfMode)
                        }
                        session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    private data class ExposurePair(val iso: Int, val expTimeNs: Long)

    private fun calculateBracketingExposures(baseIso: Int, baseExpNs: Long, evStep: Float): Triple<ExposurePair, ExposurePair, ExposurePair> {
        val state = _uiState.value

        val basePair = ExposurePair(baseIso, baseExpNs)

        val underFactor = Math.pow(2.0, -evStep.toDouble())
        var underExp = (baseExpNs * underFactor).toLong()
        var underIso = baseIso
        if (underExp < state.minExposureTimeNs) {
            val remain = underExp.toDouble() / state.minExposureTimeNs.toDouble()
            underExp = state.minExposureTimeNs
            underIso = (baseIso * remain).toInt().coerceIn(state.minIso, state.maxIso)
        }
        val underPair = ExposurePair(underIso.coerceIn(state.minIso, state.maxIso), underExp.coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs))

        val overFactor = Math.pow(2.0, +evStep.toDouble())
        var overExp = (baseExpNs * overFactor).toLong()
        var overIso = baseIso

        val maxAllowedExp = if (state.antiBlurMinShutterSpeedNs > 0L) state.antiBlurMinShutterSpeedNs else state.maxExposureTimeNs
        if (overExp > maxAllowedExp) {
            val missing = overExp.toDouble() / maxAllowedExp.toDouble()
            overExp = maxAllowedExp
            val maxAllowedIso = if (state.maxAutoIsoLimit > 0) state.maxAutoIsoLimit else state.maxIso
            val safeMaxIso = maxOf(state.minIso, maxAllowedIso)
            overIso = (baseIso * missing).toInt().coerceIn(state.minIso, safeMaxIso)
        }
        val overPair = ExposurePair(overIso.coerceIn(state.minIso, state.maxIso), overExp.coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs))

        return Triple(underPair, basePair, overPair)
    }

    private suspend fun waitForStillCapture() {
        withTimeoutOrNull(2500) {
            stillCaptureDeferred?.await()
        }
        delay(60)
    }

    private fun takeBracketingPictures(onShutterFeedback: () -> Unit) {
        val state = _uiState.value
        val baseIso = (state.manualIso ?: state.lockedIso ?: state.iso ?: lastMeasuredIso).coerceIn(state.minIso, state.maxIso)
        val baseExp = (state.manualExposureTimeNs ?: state.lockedExposureTimeNs ?: state.exposureTimeNs ?: lastMeasuredExpTime).coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)

        val (under, base, over) = calculateBracketingExposures(baseIso, baseExp, state.bracketingEvStep)
        val seriesTimestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        CameraDiagnostics.log(
            "BRACKETING",
            "Starting AEB series (step ±${state.bracketingEvStep} EV, timestamp $seriesTimestamp): " +
                    "1. Under=[ISO ${under.iso}, ${CameraUtils.formatExposureSeconds(under.expTimeNs)}] | " +
                    "2. Base=[ISO ${base.iso}, ${CameraUtils.formatExposureSeconds(base.expTimeNs)}] | " +
                    "3. Over=[ISO ${over.iso}, ${CameraUtils.formatExposureSeconds(over.expTimeNs)}]"
        )

        val fixedFocusDistance = lastFocusDistance

        coroutineScope.launch {
            captureStillFrame(
                under.iso, under.expTimeNs, onShutterFeedback,
                forceFixedFocus = fixedFocusDistance,
                customFileName = "RAW_${seriesTimestamp}_AEB_1of3.dng"
            )
            waitForStillCapture()

            captureStillFrame(
                base.iso, base.expTimeNs, onShutterFeedback,
                forceFixedFocus = fixedFocusDistance,
                customFileName = "RAW_${seriesTimestamp}_AEB_2of3.dng"
            )
            waitForStillCapture()

            captureStillFrame(
                over.iso, over.expTimeNs, onShutterFeedback,
                forceFixedFocus = fixedFocusDistance,
                customFileName = "RAW_${seriesTimestamp}_AEB_3of3.dng"
            )
        }
    }

    fun takeRawPicture(onShutterFeedback: () -> Unit) {
        val state = _uiState.value

        if (state.isTimerRunning) {
            cancelTimer()
            return
        }

        if (state.isTimelapseRunning) {
            stopTimelapse()
            return
        }

        if (state.shutterMode == ShutterMode.TIMELAPSE) {
            startTimelapse(onShutterFeedback)
            return
        }

        val action: () -> Unit = when (state.shutterMode) {
            ShutterMode.FOCUS_BRACKETING -> { { takeFocusBracketingPictures(onShutterFeedback) } }
            ShutterMode.BRACKETING -> { { takeBracketingPictures(onShutterFeedback) } }
            ShutterMode.BURST -> { { startBurstCapture(onShutterFeedback) } }
            else -> { { executeSingleRawCapture(onShutterFeedback) } }
        }

        val delaySeconds = state.selfTimer.seconds(state.timerDurationSeconds)
        if (delaySeconds > 0) startTimerCountdown(delaySeconds, action) else action()
    }

    fun startTimelapse(onShutterFeedback: () -> Unit) {
        if (_uiState.value.isTimelapseRunning) {
            stopTimelapse()
            return
        }

        refreshStorageInfo()
        val state = _uiState.value
        if (state.timelapseSafeRemainingShots <= 5) {
            _uiState.update { it.copy(errorMessage = "Not enough storage (95 % safety limit reached).") }
            return
        }

        val baseIso = (state.manualIso ?: state.lockedIso ?: state.iso ?: lastMeasuredIso).coerceIn(state.minIso, state.maxIso)
        val baseExp = (state.manualExposureTimeNs ?: state.lockedExposureTimeNs ?: state.exposureTimeNs ?: lastMeasuredExpTime).coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)
        val fixedFocus = lastFocusDistance

        // Expanded interval range: 1s to 60s
        val intervalSec = state.timelapseIntervalSeconds.coerceIn(1, 60)
        val durationMin = state.timelapseDurationMinutes
        val maxShotsByDuration = if (durationMin > 0) (durationMin * 60) / intervalSec else Int.MAX_VALUE

        val seriesTimestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

        _uiState.update {
            it.copy(
                isTimelapseRunning = true,
                timelapseShotCount = 0,
                isTimelapseOledDimmed = false
            )
        }

        CameraDiagnostics.log(
            "TIMELAPSE",
            "Starting RAW timelapse: interval=${intervalSec}s, duration=${if (durationMin > 0) "${durationMin}m" else "Unlimited"}, ISO=$baseIso, exp=${CameraUtils.formatExposureSeconds(baseExp)}"
        )

        timelapseJob = coroutineScope.launch {
            val oledDimJob = launch {
                delay(10_000L)
                if (isActive && _uiState.value.isTimelapseRunning) {
                    _uiState.update { it.copy(isTimelapseOledDimmed = true) }
                }
            }

            var shotIndex = 0
            val startTimeMs = System.currentTimeMillis()

            try {
                while (isActive && _uiState.value.isTimelapseRunning) {
                    refreshStorageInfo()
                    if (_uiState.value.timelapseSafeRemainingShots <= 2) {
                        _uiState.update {
                            it.copy(errorMessage = "Timelapse stopped: 95 % storage safety limit reached.")
                        }
                        break
                    }

                    if (durationMin > 0 && shotIndex >= maxShotsByDuration) {
                        break
                    }

                    shotIndex++
                    val fileName = "RAW_${seriesTimestamp}_TL_${String.format(Locale.US, "%04d", shotIndex)}.dng"
                    _uiState.update { it.copy(timelapseShotCount = shotIndex) }

                    captureStillFrame(
                        stillIso = baseIso,
                        stillExp = baseExp,
                        onShutterFeedback = onShutterFeedback,
                        forceFixedFocus = fixedFocus,
                        customFileName = fileName
                    )

                    waitForStillCapture()

                    val targetNextShotMs = startTimeMs + (shotIndex * intervalSec * 1000L)
                    val delayMs = maxOf(200L, targetNextShotMs - System.currentTimeMillis())
                    delay(delayMs)
                }
            } finally {
                oledDimJob.cancel()
                _uiState.update {
                    it.copy(
                        isTimelapseRunning = false,
                        isTimelapseOledDimmed = false
                    )
                }
                CameraDiagnostics.log("TIMELAPSE", "Timelapse finished. Total frames captured: $shotIndex.")
            }
        }
    }

    fun stopTimelapse() {
        timelapseJob?.cancel()
        timelapseJob = null
        _uiState.update {
            it.copy(
                isTimelapseRunning = false,
                isTimelapseOledDimmed = false
            )
        }
    }

    fun wakeTimelapseDimmed() {
        _uiState.update { it.copy(isTimelapseOledDimmed = false) }
    }

    private fun startBurstCapture(onShutterFeedback: () -> Unit) {
        val state = _uiState.value
        val stillIso = (state.manualIso ?: state.lockedIso ?: state.iso ?: lastMeasuredIso).coerceIn(state.minIso, state.maxIso)
        val stillExp = (state.manualExposureTimeNs ?: state.lockedExposureTimeNs ?: state.exposureTimeNs ?: lastMeasuredExpTime).coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)
        val fixedFocus = lastFocusDistance
        val totalShots = state.burstCount.coerceIn(3, 10)
        val seriesTimestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

        _uiState.update { it.copy(isBurstRunning = true) }

        burstJob = coroutineScope.launch {
            try {
                for (i in 1..totalShots) {
                    if (!isActive) break
                    val fileName = "RAW_${seriesTimestamp}_BURST_${i}of${totalShots}.dng"
                    captureStillFrame(
                        stillIso = stillIso,
                        stillExp = stillExp,
                        onShutterFeedback = onShutterFeedback,
                        forceFixedFocus = fixedFocus,
                        customFileName = fileName
                    )
                    waitForStillCapture()
                }
            } finally {
                _uiState.update { it.copy(isBurstRunning = false) }
            }
        }
    }

    private fun executeSingleRawCapture(onShutterFeedback: () -> Unit) {
        val state = _uiState.value
        val stillIso = (state.manualIso ?: state.lockedIso ?: state.iso ?: lastMeasuredIso).coerceIn(state.minIso, state.maxIso)
        val stillExp = (state.manualExposureTimeNs ?: state.lockedExposureTimeNs ?: state.exposureTimeNs ?: lastMeasuredExpTime).coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)
        captureStillFrame(stillIso, stillExp, onShutterFeedback)
    }

    private fun captureStillFrame(
        stillIso: Int,
        stillExp: Long,
        onShutterFeedback: () -> Unit,
        forceFixedFocus: Float? = null,
        customFileName: String? = null
    ) {
        val camera = cameraDevice ?: return
        val session = captureSession ?: return
        val readerSurface = rawImageReader?.surface ?: return
        val selectedLens = _uiState.value.selectedLens ?: return
        val state = _uiState.value

        if (!state.isAfLocked && state.focusPoint == null && hasAutofocus && !state.isTimelapseRunning) {
            val centerOffset = Offset(lastViewWidth / 2f, lastViewHeight / 2f)
            _uiState.update {
                it.copy(
                    focusPoint = centerOffset,
                    showFocusRing = true,
                    isFocused = true
                )
            }
            coroutineScope.launch {
                delay(800)
                if (!_uiState.value.isAfLocked && !_uiState.value.isAeLocked) {
                    _uiState.update { it.copy(showFocusRing = false, focusPoint = null) }
                }
            }
        }

        exposureCountdownJob?.cancel()
        stillCaptureDeferred = CompletableDeferred()

        if (state.isShutterSoundEnabled) {
            try { shutterSound.play(android.media.MediaActionSound.SHUTTER_CLICK) } catch (_: Exception) {}
            onShutterFeedback()
        }

        CameraDiagnostics.onShutterPressed(stillIso, stillExp)

        if (stillExp >= 1_000_000_000L) {
            val totalMs = stillExp / 1_000_000L
            val initialSec = String.format(Locale.US, "%.1fs", totalMs / 1000.0)
            _uiState.update { it.copy(isCapturing = true, isFlashActive = false, exposureCountdownText = initialSec) }

            exposureCountdownJob = coroutineScope.launch {
                val start = System.currentTimeMillis()
                while (isActive) {
                    val elapsed = System.currentTimeMillis() - start
                    val remaining = totalMs - elapsed
                    if (remaining <= 0) {
                        _uiState.update { it.copy(exposureCountdownText = null) }
                        break
                    }
                    val formatted = String.format(Locale.US, "%.1fs", remaining / 1000.0)
                    _uiState.update { it.copy(exposureCountdownText = formatted) }
                    delay(100)
                }
            }
        } else {
            val showFlash = state.isShutterFlashScreenEnabled
            _uiState.update { it.copy(isCapturing = true, isFlashActive = showFlash, exposureCountdownText = null) }
            if (showFlash) {
                coroutineScope.launch {
                    delay(60)
                    _uiState.update { it.copy(isFlashActive = false) }
                }
            }
        }

        synchronized(captureSyncLock) {
            pendingStillCaptureResult = null
            pendingStillImage = null
            pendingCustomFileName = customFileName
        }

        try {
            val stillBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(readerSurface)

                set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                set(CaptureRequest.CONTROL_AE_LOCK, false)

                set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)

                CameraExperimental.applyToStillCapture(this, state)

                if (state.isAeLocked) {
                    set(CaptureRequest.CONTROL_AWB_LOCK, true)
                } else {
                    set(CaptureRequest.CONTROL_AWB_LOCK, false)
                }

                set(CaptureRequest.SENSOR_SENSITIVITY, stillIso)
                set(CaptureRequest.SENSOR_EXPOSURE_TIME, stillExp)
                set(CaptureRequest.SENSOR_FRAME_DURATION, maxOf(stillExp, 33_333_333L))

                if (state.flashMode == FlashMode.TORCH) {
                    set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                } else if (state.flashMode == FlashMode.ON) {
                    set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_SINGLE)
                } else {
                    set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                }

                if (hasAutofocus) {
                    if (forceFixedFocus != null) {
                        set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                        set(CaptureRequest.LENS_FOCUS_DISTANCE, forceFixedFocus)
                        set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_DISABLED)
                        set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF)
                    } else if (state.isAfLocked || state.focusPoint != null) {
                        set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                        lastFocusDistance?.let { dist ->
                            set(CaptureRequest.LENS_FOCUS_DISTANCE, dist)
                        }
                        set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_DISABLED)
                        set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF)
                    } else {
                        val currentAfMode = previewRequestBuilder?.get(CaptureRequest.CONTROL_AF_MODE)
                            ?: CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                        set(CaptureRequest.CONTROL_AF_MODE, currentAfMode)
                    }
                    set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
                    previewRequestBuilder?.get(CaptureRequest.CONTROL_AF_REGIONS)?.let {
                        set(CaptureRequest.CONTROL_AF_REGIONS, it)
                    }
                } else {
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                }

                previewRequestBuilder?.get(CaptureRequest.CONTROL_AE_REGIONS)?.let {
                    set(CaptureRequest.CONTROL_AE_REGIONS, it)
                }

                val zoomLens = activeLens ?: selectedLens
                val isDirectPhysicalTele = zoomLens.id == "3" || isStandaloneTele(zoomLens)
                if (!isDirectPhysicalTele && zoomLens.zoomRatio > 1.0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    set(CaptureRequest.CONTROL_ZOOM_RATIO, zoomLens.zoomRatio)
                }

                set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_OFF)
                set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF)
            }

            session.capture(stillBuilder.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureStarted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    timestamp: Long,
                    frameNumber: Long
                ) {
                    CameraDiagnostics.onCaptureStarted()
                }

                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: TotalCaptureResult
                ) {
                    Log.d(TAG, "Still capture result received timestamp=${result.get(CaptureResult.SENSOR_TIMESTAMP)}")
                    exposureCountdownJob?.cancel()
                    _uiState.update { it.copy(exposureCountdownText = null) }

                    CameraDiagnostics.verifyStillCaptureExposure(result)
                    currentCharacteristics?.let { chars ->
                        CameraDiagnostics.checkDngMetadata(chars, result)
                    }

                    synchronized(captureSyncLock) {
                        val img = pendingStillImage
                        val customName = pendingCustomFileName
                        if (img != null) {
                            pendingStillImage = null
                            pendingCustomFileName = null
                            processAndSaveDng(img, result, stillIso, stillExp, customFileName = customName)
                        } else {
                            pendingStillCaptureResult = result
                        }
                    }
                    stillCaptureDeferred?.complete(Unit)
                }

                override fun onCaptureFailed(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    failure: android.hardware.camera2.CaptureFailure
                ) {
                    Log.e(TAG, "Still capture failed: reason ${failure.reason}")
                    exposureCountdownJob?.cancel()
                    synchronized(captureSyncLock) {
                        pendingStillCaptureResult = null
                        pendingStillImage = null
                        pendingCustomFileName = null
                    }
                    _uiState.update { it.copy(isCapturing = false, exposureCountdownText = null, errorMessage = "RAW capture failed.") }
                    stillCaptureDeferred?.complete(Unit)
                }
            }, backgroundHandler)

        } catch (e: Exception) {
            Log.e(TAG, "Error capturing RAW", e)
            exposureCountdownJob?.cancel()
            _uiState.update { it.copy(isCapturing = false, exposureCountdownText = null, errorMessage = "Shutter error: ${e.message}") }
            stillCaptureDeferred?.complete(Unit)
        }
    }

    private fun processAndSaveDng(
        image: Image,
        result: TotalCaptureResult,
        stillIso: Int = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 100,
        stillExp: Long = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 33_333_333L,
        customFileName: String? = null
    ) {
        val characteristics = currentCharacteristics
        if (characteristics == null) {
            try { image.close() } catch (_: Exception) {}
            _uiState.update { it.copy(isCapturing = false, exposureCountdownText = null) }
            return
        }

        val deviceRotation = currentDeviceOrientationDegrees
        val profile = _uiState.value.dngProfileName.ifEmpty { "PureRaw" }
        val expFormatted = CameraUtils.formatExposureSeconds(stillExp)
        val evFormatted = _uiState.value.evOffsetFormatted
        val lensLabel = _uiState.value.selectedLens?.label ?: "1x"

        coroutineScope.launch {
            CameraDiagnostics.onDngSaveStarted()
            val saveResult = dngStorageService.saveRawImage(
                image = image,
                characteristics = characteristics,
                captureResult = result,
                deviceRotationDegrees = deviceRotation,
                profileName = profile,
                iso = stillIso,
                exposureTimeFormatted = expFormatted,
                evOffsetFormatted = evFormatted,
                lensLabel = lensLabel,
                customFileName = customFileName
            )
            saveResult.onSuccess { dng ->
                CameraDiagnostics.logDngSaveBenchmark(isSuccess = true)
                _uiState.update { it.copy(lastSavedResult = dng, isCapturing = false, exposureCountdownText = null) }
            }.onFailure { err ->
                Log.e(TAG, "Failed to save DNG", err)
                CameraDiagnostics.logDngSaveBenchmark(isSuccess = false, errorMessage = err.message)
                _uiState.update {
                    it.copy(
                        errorMessage = "Saving the DNG failed: ${err.message}",
                        isCapturing = false,
                        exposureCountdownText = null
                    )
                }
            }
        }
    }

    fun dismissLastSavedResult() {
        _uiState.update { it.copy(lastSavedResult = null) }
    }

    fun dismissErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun setDngProfileName(name: String) {
        val trimmed = name.trim().ifEmpty { "PureRaw" }
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putString("dng_profile", trimmed).apply()
        _uiState.update { it.copy(dngProfileName = trimmed) }
    }

    fun saveLimitsProfile(name: String) {
        val trimmedName = name.trim().ifEmpty { "Profile_${System.currentTimeMillis() % 1000}" }
        val lenses = _uiState.value.availableLenses
        val limitsMap = mutableMapOf<String, LensLimitItem>()
        for (lens in lenses) {
            val maxIso = preferences.getMaxAutoIso(lens.uniqueKey)
            val antiBlur = preferences.getAntiBlurMinShutterSpeed(lens.uniqueKey)
            limitsMap[lens.uniqueKey] = LensLimitItem(lens.uniqueKey, maxIso, antiBlur)
        }
        val profile = LimitsProfile(trimmedName, System.currentTimeMillis(), limitsMap)
        preferences.saveProfile(profile)
        _uiState.update {
            it.copy(
                savedProfiles = preferences.getProfiles(),
                activeProfileName = trimmedName
            )
        }
    }

    fun loadLimitsProfile(name: String) {
        val profile = preferences.getProfiles().find { it.name == name } ?: return
        for ((key, item) in profile.limits) {
            preferences.setMaxAutoIso(key, item.maxAutoIso)
            preferences.setAntiBlurMinShutterSpeed(key, item.antiBlurMinShutterNs)
        }
        preferences.setActiveProfileName(name)

        val currentLensKey = _uiState.value.selectedLens?.uniqueKey ?: "default"
        val newMaxIso = preferences.getMaxAutoIso(currentLensKey)
        val newAntiBlur = preferences.getAntiBlurMinShutterSpeed(currentLensKey)

        _uiState.update {
            it.copy(
                activeProfileName = name,
                maxAutoIsoLimit = newMaxIso,
                antiBlurMinShutterSpeedNs = newAntiBlur
            )
        }
        updatePreviewExposure()
    }

    fun updateLimitsProfile(oldName: String, newName: String, limits: Map<String, LensLimitItem>): Boolean {
        val existing = preferences.getProfiles().find { it.name == oldName } ?: return false
        val trimmed = newName.trim().ifEmpty { oldName }
        val merged = existing.limits + limits
        val wasActive = preferences.getActiveProfileName() == oldName
        val ok = preferences.updateProfile(oldName, LimitsProfile(trimmed, System.currentTimeMillis(), merged))
        if (!ok) return false
        _uiState.update {
            it.copy(
                savedProfiles = preferences.getProfiles(),
                activeProfileName = preferences.getActiveProfileName()
            )
        }
        CameraDiagnostics.log("PROFILE", "Profile '$oldName' updated (new name '$trimmed', active=$wasActive)")
        if (wasActive) loadLimitsProfile(trimmed)
        return true
    }

    fun nextFreeProfileName(baseName: String): String = preferences.nextFreeProfileName(baseName)

    fun profileNameExists(name: String): Boolean = preferences.profileNameExists(name)

    fun deleteLimitsProfile(name: String) {
        preferences.deleteProfile(name)
        val activeProfile = preferences.getActiveProfileName()
        _uiState.update {
            it.copy(
                savedProfiles = preferences.getProfiles(),
                activeProfileName = activeProfile
            )
        }
    }

    fun resetAllLimitsToDefault() {
        val keys = _uiState.value.availableLenses.map { it.uniqueKey }
        preferences.resetAllLensLimits(keys)
        _uiState.update {
            it.copy(
                activeProfileName = null,
                maxAutoIsoLimit = 0,
                antiBlurMinShutterSpeedNs = 0L
            )
        }
        updatePreviewExposure()
    }

    fun closeCamera() {
        try {
            try {
                cameraManager.setTorchMode("0", false)
            } catch (_: Exception) {}
            cancelTimer()
            aeLockJob?.cancel()
            exposureCountdownJob?.cancel()
            captureSession?.close()
            captureSession = null
            cameraDevice?.close()
            cameraDevice = null
            rawImageReader?.close()
            rawImageReader = null
        } catch (e: Exception) {
            Log.e(TAG, "Error closing camera", e)
        }
    }

    fun release() {
        cameraRecoveryJob?.cancel()
        frameWatchdogJob?.cancel()
        try {
            orientationEventListener.disable()
            toneGenerator?.release()
            toneGenerator = null
        } catch (_: Exception) {}
        closeCamera()
        stopBackgroundThread()
    }

    fun setZslEnabled(enabled: Boolean) {
        preferences.setZslEnabled(enabled)
        _uiState.update { it.copy(isZslEnabled = enabled) }
        CameraDiagnostics.log("SETTINGS", "ZSL: $enabled")
    }

    fun setShadingModeOff(enabled: Boolean) {
        preferences.setShadingModeOff(enabled)
        _uiState.update { it.copy(isShadingModeOff = enabled) }
        updatePreviewExposure()
        CameraDiagnostics.log("SETTINGS", "Shading Mode OFF: $enabled")
    }

    fun setViewfinderMinBrightness(value: Float) {
        preferences.setViewfinderMinBrightness(value)
        _uiState.update { it.copy(viewfinderMinBrightness = value) }
        CameraDiagnostics.log("SETTINGS", "Min Brightness: $value")
    }

    fun setExposureCalibrationEv(ev: Float) {
        preferences.setExposureCalibrationEv(ev)
        _uiState.update { it.copy(exposureCalibrationEv = ev) }
        updatePreviewExposure()
        CameraDiagnostics.log("SETTINGS", "Exposure calibration (EV Bias): $ev EV")
    }

    fun setDmfSensitivity(value: Float) {
        preferences.setDmfSensitivity(value)
        _uiState.update { it.copy(dmfSensitivity = value) }
        CameraDiagnostics.log("SETTINGS", "DMF Loupe sensitivity: $value x")
    }
}