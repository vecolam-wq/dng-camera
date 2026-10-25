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
import com.example.data.AppProfile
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
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log2

class Camera2RawController(
    private val context: Context,
    private val preferences: CameraPreferences,
    private val dngStorageService: DngStorageService
) {
    companion object {
        private const val TAG = "Camera2RawController"
        private const val PREFS_SETTINGS = "camera_settings_prefs"

        // Skryté samostatné ID teleobjektívu Samsung (S23: 52 = čistý 3x snímač bez prepínania na hlavný objektív)
        private val STANDALONE_TELE_IDS = listOf("52", "21")

        // Najbližšie ostrenie 3x: 40,1 cm (tesne nad deklarovaným limitom 40 cm)
        private const val TELE_MIN_FOCUS_DPT = 1f / 0.401f

        const val QUICK_PRESET_COUNT = 6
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
    // Plocha náhľadu – pred otvorením každého objektívu sa jej nastaví veľkosť, ktorú daný snímač podporuje
    private var previewSurfaceTexture: SurfaceTexture? = null
    private var previewRequestBuilder: CaptureRequest.Builder? = null

    private var currentCharacteristics: CameraCharacteristics? = null
    private var currentActiveArray: Rect? = null
    private var currentSensorOrientation: Int = 90
    var hasAutofocus: Boolean = true
        private set
    private var lastFocusDistance: Float? = null

    // Príznak aktívneho manuálneho mikroostrenia (DMF) – zabraňuje prepisovaniu zo senzora
    @Volatile
    private var isManualFocusActive: Boolean = false

    // Rozmery hľadáčika pre výpočet bodov na displeji
    private var lastViewWidth: Int = 1080
    private var lastViewHeight: Int = 1440

    // Čerstvé namerané surové dáta zo snímača
    private var lastMeasuredIso: Int = 100
    private var lastMeasuredExpTime: Long = 33_333_333L

    // Coroutine joby pre expozíciu, samospúšť, časozber a sériu
    private var exposureCountdownJob: Job? = null
    private var timerJob: Job? = null
    private var timelapseJob: Job? = null
    private var burstJob: Job? = null

    // Synchronizácia sekvenčného bracketingu
    private var stillCaptureDeferred: CompletableDeferred<Unit>? = null

    // Coroutine job a stav pre zameranie a uzamknutie expozície (AE lock)
    private var aeLockJob: Job? = null
    @Volatile
    private var isAwaitingAeConvergence: Boolean = false
    @Volatile
    private var aePrecaptureStarted: Boolean = false
    @Volatile
    private var aePrecaptureStartTime: Long = 0L

    // Systémový tón pre pípanie samospúšte
    private var toneGenerator: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
    } catch (_: Exception) { null }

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

    // Priebežne zaznamenané vyváženie bielej z hlavnej 1x kamery pre 3x teleobjektív
    private var lastMainWbGains: RggbChannelVector? = null
    private var lastMainWbTransform: ColorSpaceTransform? = null
    private var is3xLowLightApplied: Boolean = false

    // Záložná cesta k 3x (logická kamera 0 + fyzický stream), ak sa samostatný snímač nedá otvoriť
    private var teleFallbackLens: CameraSensorInfo? = null
    private var lastActivePhysicalId: String? = null
    // Objektív, ktorý je skutočne otvorený (pri zálohe sa líši od vybraného)
    private var activeLens: CameraSensorInfo? = null
    private var lastLoggedAfDistance: Float? = null

    init {
        CameraDiagnostics.init(context)
        try {
            orientationEventListener.enable()
        } catch (e: Exception) {
            Log.w(TAG, "Cannot enable orientation listener", e)
        }

        loadSettingsFromPrefs()
        refreshStorageInfo()
        discoverCameras()
    }

    /** Načíta všetky nastavenia z preferencií do stavu (pri štarte a po načítaní profilu aplikácie / zálohy). */
    private fun loadSettingsFromPrefs() {
        val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        val presets = (1..QUICK_PRESET_COUNT).map { loadPresetFromPrefs(prefs, it, "Preset $it") }
        val savedActiveSlot = if (prefs.contains("active_slot")) prefs.getInt("active_slot", -1).takeIf { it in 1..QUICK_PRESET_COUNT } else null
        val vibEnabled = prefs.getBoolean("shutter_vib", false)
        val flashScreenEnabled = prefs.getBoolean("shutter_flash_screen", false)
        val controlHaptics = prefs.getBoolean("haptics_controls", true)
        val focusRingHaptics = prefs.getBoolean("haptics_focus_ring", true)
        val timerDuration = prefs.getInt("timer_duration", 5).coerceIn(1, 60)
        val timerBeep = prefs.getBoolean("timer_beep", true)
        val timerFlash = prefs.getBoolean("timer_flash", true)
        val bracketingStep = prefs.getFloat("bracketing_ev", 1.0f)
        val profileName = prefs.getString("dng_profile", "PureRaw") ?: "PureRaw"

        val savedMaxIso = preferences.getMaxAutoIso("default")
        val savedAntiBlur = preferences.getAntiBlurMinShutterSpeed("default")
        val savedManualIso = preferences.getLastManualIso()
        val savedManualExp = preferences.getLastManualExposureTime()
        val savedProfiles = preferences.getProfiles()
        val activeProfile = preferences.getActiveProfileName()
        val savedTimelapseInterval = preferences.getTimelapseInterval().coerceIn(3, 10)
        val savedTimelapseDuration = preferences.getTimelapseDuration()
        val underExpEnabled = preferences.isUnderExposureShortcutEnabled()
        val underExpThreshold = preferences.getUnderExposureEvThreshold()
        val underExpDelay = preferences.getUnderExposureDelaySeconds()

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
                isShutterVibrationEnabled = vibEnabled,
                isShutterFlashScreenEnabled = flashScreenEnabled,
                isControlHapticsEnabled = controlHaptics,
                isFocusRingHapticsEnabled = focusRingHaptics,
                timerDurationSeconds = timerDuration,
                isTimerBeepEnabled = timerBeep,
                isTimerFlashBlinkEnabled = timerFlash,
                bracketingEvStep = bracketingStep,
                timelapseIntervalSeconds = savedTimelapseInterval,
                timelapseDurationMinutes = savedTimelapseDuration,
                dngProfileName = profileName,
                appProfiles = preferences.getAppProfiles(),
                activeAppProfileName = preferences.getActiveAppProfileName(),
                isUnderExposureShortcutEnabled = underExpEnabled,
                underExposureEvThreshold = underExpThreshold,
                underExposureDelaySeconds = underExpDelay
            )
        }
    }

    /** Po zmene všetkých nastavení naraz: znova načítať stav, objektívy a otvoriť kameru. */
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

    // --- Profily aplikácie, export/import a kompletná záloha ---

    private fun refreshProfileLists() {
        _uiState.update {
            it.copy(
                savedProfiles = preferences.getProfiles(),
                activeProfileName = preferences.getActiveProfileName(),
                appProfiles = preferences.getAppProfiles(),
                activeAppProfileName = preferences.getActiveAppProfileName()
            )
        }
    }

    fun appProfileNameExists(name: String): Boolean = preferences.appProfileNameExists(name)

    fun nextFreeAppProfileName(baseName: String): String = preferences.nextFreeAppProfileName(baseName)

    /** Uloží aktuálne nastavenia ako profil aplikácie (rovnaký názov = prepis, UI sa pýta vopred). */
    fun saveAppProfile(name: String) {
        val trimmed = name.trim().ifEmpty { "Setup ${System.currentTimeMillis() % 10000}" }
        val snapshot = SettingsBackup.snapshot(context)
        preferences.saveAppProfile(AppProfile(trimmed, System.currentTimeMillis(), snapshot.toString()))
        preferences.setActiveAppProfileName(trimmed)
        refreshProfileLists()
        CameraDiagnostics.log("APP_PROFILE", "Uložený profil aplikácie '$trimmed'")
    }

    fun loadAppProfile(name: String) {
        val profile = preferences.getAppProfiles().find { it.name == name } ?: return
        SettingsBackup.apply(context, JSONObject(profile.settingsJson))
        preferences.setActiveAppProfileName(profile.name)
        reloadAllFromPreferences()
        CameraDiagnostics.log("APP_PROFILE", "Načítaný profil aplikácie '${profile.name}'")
    }

    fun renameAppProfile(oldName: String, newName: String): Boolean {
        val ok = preferences.renameAppProfile(oldName, newName)
        if (ok) refreshProfileLists()
        return ok
    }

    fun deleteAppProfile(name: String) {
        preferences.deleteAppProfile(name)
        refreshProfileLists()
    }

    fun exportLimitsProfile(name: String): String? =
        preferences.getProfiles().find { it.name == name }?.let { SettingsBackup.limitsProfileFile(it) }

    fun exportAppProfile(name: String): String? =
        preferences.getAppProfiles().find { it.name == name }?.let { SettingsBackup.appProfileFile(it) }

    fun exportBackup(): String = SettingsBackup.backupFile(
        SettingsBackup.snapshot(context),
        preferences.getProfiles(),
        preferences.getAppProfiles()
    )

    fun parseImportFile(text: String): ImportedFile = SettingsBackup.parseFile(text)

    /** Pridá importovaný profil limitov pod zvoleným názvom (prípadný prepis potvrdil používateľ). */
    fun addImportedLimitsProfile(profile: LimitsProfile, name: String) {
        val list = preferences.getProfiles().filterNot { it.name.equals(name, ignoreCase = true) }
        preferences.replaceAllProfiles(listOf(profile.copy(name = name.trim(), timestamp = System.currentTimeMillis())) + list)
        refreshProfileLists()
        CameraDiagnostics.log("IMPORT", "Importovaný profil limitov '$name'")
    }

    fun addImportedAppProfile(profile: AppProfile, name: String) {
        preferences.saveAppProfile(profile.copy(name = name.trim(), timestamp = System.currentTimeMillis()))
        refreshProfileLists()
        CameraDiagnostics.log("IMPORT", "Importovaný profil aplikácie '$name'")
    }

    /** Obnoví kompletnú zálohu: všetky nastavenia aj obe knižnice profilov. */
    fun restoreBackup(backup: ImportedFile.BackupFile) {
        SettingsBackup.apply(context, backup.settings)
        preferences.replaceAllProfiles(backup.limitsProfiles)
        preferences.replaceAllAppProfiles(backup.appProfiles)
        preferences.setActiveAppProfileName(null)
        reloadAllFromPreferences()
        CameraDiagnostics.log("IMPORT", "Obnovená záloha: ${backup.limitsProfiles.size} profilov limitov, ${backup.appProfiles.size} profilov aplikácie")
    }

    // --- JSON Serializácia pre 3 Rýchle predvoľby ---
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
            Log.e(TAG, "Chyba ukladania predvoľby ${preset.slot}", e)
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
        CameraDiagnostics.log("PRESET", "Aktivovaná rýchla predvoľba $slot: '${preset.name}'")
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
        CameraDiagnostics.log("PRESET", "Uložená nová konfigurácia do rýchlej predvoľby $slot: '$trimmedName'")
    }

    /** Premenuje predvoľbu bez zmeny jej uložených limitov. */
    fun renameQuickPreset(slot: Int, name: String) {
        val preset = _uiState.value.quickPresets.find { it.slot == slot } ?: return
        val renamed = preset.copy(name = name.trim().ifEmpty { "Preset $slot" })
        savePresetToPrefs(renamed)
        _uiState.update { state ->
            state.copy(quickPresets = state.quickPresets.map { if (it.slot == slot) renamed else it })
        }
        CameraDiagnostics.log("PRESET", "Predvoľba $slot premenovaná na '${renamed.name}'")
    }

    /** Aktuálne limity všetkých objektívov (na porovnanie pred prepisom predvoľby). */
    fun getCurrentLimits(): Map<String, LensLimitItem> =
        _uiState.value.availableLenses.associate { lens ->
            lens.uniqueKey to LensLimitItem(
                lens.uniqueKey,
                preferences.getMaxAutoIso(lens.uniqueKey),
                preferences.getAntiBlurMinShutterSpeed(lens.uniqueKey)
            )
        }

    // --- Správa režimov spúšte a nastavení ---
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
        val s = seconds.coerceIn(3, 10)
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

            // Bezpečnostná podmienka: nesmieme zaplniť viac ako 95% úložiska (min 5% zostáva voľné)
            val minReservedBytes = (totalBytes * 0.05).toLong()
            val safeBytesForRaw = maxOf(0L, usableBytes - minReservedBytes)

            val avgDngBytes = 24_000_000L // Odhad ~24 MB na DNG súbor
            val estimatedShots = (safeBytesForRaw / avgDngBytes).toInt()

            val gbFree = safeBytesForRaw / (1024.0 * 1024.0 * 1024.0)
            val formatted = String.format(Locale.US, "%.1f GB (cca %d RAW fotiek)", gbFree, estimatedShots)

            _uiState.update {
                it.copy(
                    storageAvailableFormatted = formatted,
                    timelapseSafeRemainingShots = estimatedShots
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Chyba pri zisťovaní úložiska", e)
        }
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

    fun setShutterVibrationEnabled(enabled: Boolean) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putBoolean("shutter_vib", enabled).apply()
        _uiState.update { it.copy(isShutterVibrationEnabled = enabled) }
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

    // --- Interný Fullscreen prehliadač fotografií ---
    fun openFullscreenViewer(result: DngSaveResult? = null) {
        val target = result ?: _uiState.value.lastSavedResult
        if (target != null) {
            _uiState.update {
                it.copy(
                    isFullscreenViewerOpen = true,
                    fullscreenPhotoResult = target
                )
            }
        }
    }

    fun closeFullscreenViewer() {
        _uiState.update {
            it.copy(
                isFullscreenViewerOpen = false,
                fullscreenPhotoResult = null
            )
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
                                    details = "ID $id • Predný snímač (${String.format(Locale.US, "%.1fmm", focalLength)})",
                                    uniqueKey = uniqueKey
                                )
                            )
                            hasFront = true
                        }
                    } else {
                        when {
                            (focalLength > 6.0f || id == "3") && !hasTele -> {
                                val uniqueKey = "cam_${id}_tele_3x"
                                discoveredList.add(
                                    CameraSensorInfo(
                                        id = id,
                                        label = "3x",
                                        focalLength = if (focalLength > 6.0f) focalLength else 7.0f,
                                        isFrontFacing = false,
                                        rawSize = largestRaw,
                                        supportsRaw = true,
                                        isPhysical = true,
                                        physicalCameraId = id,
                                        logicalParentId = "0",
                                        zoomRatio = 3.0f,
                                        isVisible = !hiddenIds.contains(uniqueKey),
                                        details = "ID $id • 3x Optický teleobjektív (${String.format(Locale.US, "%.1fmm", if (focalLength > 6.0f) focalLength else 7.0f)})",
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
                                        details = "ID $id • Ultra-širokouhlý snímač (${String.format(Locale.US, "%.1fmm", if (focalLength in 0.1f..3.0f) focalLength else 2.2f)})",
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
                                        details = "ID $id • Hlavný širokouhlý snímač (${String.format(Locale.US, "%.1fmm", if (focalLength in 3.1f..6.0f) focalLength else 5.4f)})",
                                        uniqueKey = uniqueKey
                                    )
                                )
                                hasWide = true
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Chyba pri inšpekcii kamery $id", e)
                }
            }

            if (!hasTele) {
                teleFallbackLens?.let { discoveredList.add(it) }
            }

            val sortedList = discoveredList.sortedWith(
                compareBy<CameraSensorInfo> { it.isFrontFacing }.thenBy { it.focalLength }
            )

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
            Log.e(TAG, "Chyba detekcie kamier", e)
            _uiState.update { it.copy(errorMessage = "Chyba detekcie kamier: ${e.message}") }
        }
    }

    /**
     * Skrytý samostatný teleobjektív (napr. ID 52 na S23). Nie je to logická kamera,
     * takže HAL nemôže pri blízkom ostrení potichu prepnúť na výrez z hlavného objektívu.
     */
    private fun findStandaloneTele(hiddenIds: Set<String>): CameraSensorInfo? {
        for (id in STANDALONE_TELE_IDS) {
            try {
                val chars = cameraManager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 0f
                val isLogical = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && chars.physicalCameraIds.isNotEmpty()
                if (facing != CameraCharacteristics.LENS_FACING_BACK || focal <= 6.0f || isLogical) {
                    CameraDiagnostics.log("LENS_DISCOVERY", "ID $id preskočené (facing=$facing, ohnisko=$focal mm, logická=$isLogical)")
                    continue
                }
                val rawSizes = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    ?.getOutputSizes(ImageFormat.RAW_SENSOR) ?: emptyArray()
                val rawSize = rawSizes.maxByOrNull { it.width * it.height }
                    ?: chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)?.let { Size(it.width(), it.height()) }
                    ?: Size(4000, 3000)
                val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
                val uniqueKey = "cam_${id}_tele_3x"
                CameraDiagnostics.log("LENS_DISCOVERY", "3x = samostatný snímač ID $id (ohnisko $focal mm, RAW ${rawSize.width}x${rawSize.height}, min. ostrenie $minFocus dpt)")
                return CameraSensorInfo(
                    id = id,
                    label = "3x",
                    focalLength = focal,
                    isFrontFacing = false,
                    rawSize = rawSize,
                    supportsRaw = true,
                    isVisible = !hiddenIds.contains(uniqueKey),
                    details = "ID $id • 3x Optický teleobjektív, samostatný snímač (${String.format(Locale.US, "%.1fmm", focal)})",
                    uniqueKey = uniqueKey
                )
            } catch (e: Exception) {
                CameraDiagnostics.log("LENS_DISCOVERY", "ID $id nedostupné: ${e.javaClass.simpleName} ${e.message}")
            }
        }
        return null
    }

    /** Teleobjektív ako fyzický stream pod logickou kamerou 0 (pôvodná cesta, HAL môže prepínať objektívy). */
    private fun findTeleUnderLogicalMain(hiddenIds: Set<String>): CameraSensorInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        try {
            val mainChars = cameraManager.getCameraCharacteristics("0")
            for (physId in mainChars.physicalCameraIds) {
                try {
                    val physChars = cameraManager.getCameraCharacteristics(physId)
                    val physFocal = physChars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 0f
                    if (physFocal > 6.0f || physId == "3") {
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
                            details = "ID $physId • 3x Optický teleobjektív (${String.format(Locale.US, "%.1fmm", if (physFocal > 6.0f) physFocal else 7.0f)})",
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
            Log.w(TAG, "Prepnutie objektívu ignorované počas prebiehajúcej expozície / časozberu")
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

    fun onSurfaceDestroyed() {
        previewSurface = null
        previewSurfaceTexture = null
        closeCamera()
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
                CameraDiagnostics.log("LENS_OPEN", "Náhľad pre ID ${lens.id}: ${size.width}x${size.height}")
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
                    flashMode = FlashMode.OFF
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
                    Log.d(TAG, "RAW Image prijatý timestamp=${image.timestamp}")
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
                "Objektív ${lens.label}: otváram ID ${lens.id}" +
                    (if (isStandaloneTele(lens)) " (samostatný snímač)" else "") +
                    (lens.logicalParentId?.let { " (záloha: logická $it + fyzický stream ${lens.physicalCameraId})" } ?: "") +
                    " | min. ostrenie $minFocusDist dpt, AF=$hasAutofocus, zoom=${lens.zoomRatio}"
            )

            tryOpenDevice(lens.id, lens, surface) {
                val fallback = teleFallbackLens
                if (isStandaloneTele(lens) && fallback != null) {
                    CameraDiagnostics.log("LENS_OPEN", "Samostatný snímač ${lens.id} sa nedá otvoriť, používam zálohu: logická ${fallback.logicalParentId} + fyzický ${fallback.physicalCameraId}")
                    closeCamera()
                    openCamera(fallback, surface)
                } else if (lens.logicalParentId != null && lens.id != lens.logicalParentId) {
                    tryOpenDevice(lens.logicalParentId, lens, surface, null)
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Chyba pri otváraní kamery ${lens.id}", e)
            _uiState.update { it.copy(errorMessage = "Nepodarilo sa otvoriť kameru: ${e.message}") }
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
                    camera.close()
                    cameraDevice = null
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    cameraDevice = null
                    if (onFail != null) onFail()
                    else _uiState.update { it.copy(errorMessage = "Chyba kamery (kód $error)") }
                }
            }, backgroundHandler)
        } catch (e: Exception) {
            if (onFail != null) onFail()
            else _uiState.update { it.copy(errorMessage = "Chyba kamery: ${e.message}") }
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
                        CameraDiagnostics.log("LENS_OPEN", "Konfigurácia streamov pre ID ${lens.id} zlyhala, používam zálohu: logická ${fallback.logicalParentId} + fyzický ${fallback.physicalCameraId}")
                        closeCamera()
                        openCamera(fallback, previewSurfaceNow)
                        return
                    }
                    CameraDiagnostics.log("LENS_OPEN", "Konfigurácia streamov pre ID ${lens.id} zlyhala")
                    _uiState.update { it.copy(errorMessage = "Konfigurácia náhľadu zlyhala.") }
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
            Log.w(TAG, "startPreview ignorovaný: cameraDevice je už zatvorený alebo vymenený")
            return
        }
        try {
            val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(surface)
                set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)

                if (hasAutofocus) {
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                } else {
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                }

                // Zakázať Samsung Scene Optimizer / Focus Enhancer pre stabilné priame ovládanie ostrenia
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
        } catch (e: IllegalStateException) {
            Log.w(TAG, "CameraDevice bol počas startPreview zatvorený: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Chyba pri spúšťaní náhľadu", e)
        }
    }

    // 1. Kontinuálny prepočet expozície a EV odchýlky v náhľade
    private val previewCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val measuredExpTime = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 33_333_333L
            val measuredIso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 100
            val afState = result.get(CaptureResult.CONTROL_AF_STATE)
            val aeState = result.get(CaptureResult.CONTROL_AE_STATE)
            val focusDist = result.get(CaptureResult.LENS_FOCUS_DISTANCE)

            // 3x reálne doostrí až na ~15 cm, hoci deklaruje 40 cm. Automatiku zastaviť na 40,1 cm.
            if (isStandaloneTele(activeLens) && hasAutofocus && !isManualFocusActive &&
                focusDist != null && focusDist > TELE_MIN_FOCUS_DPT + 0.01f
            ) {
                CameraDiagnostics.log("AF_CLAMP", "[kamera ${cameraDevice?.id}] AF išiel na ${String.format(Locale.US, "%.2f", focusDist)} dpt (${(100f / focusDist).toInt()} cm) -> zastavené na 40,1 cm")
                lastFocusDistance = TELE_MIN_FOCUS_DPT
                lockFocusForManualDmf()
            }

            // Na samostatnom 3x zapisovať, kam automatika naozaj ostrí (každá zmena o >= 0.1 dpt)
            if (isStandaloneTele(activeLens) && focusDist != null && !isManualFocusActive) {
                val prev = lastLoggedAfDistance
                if (prev == null || abs(focusDist - prev) >= 0.1f) {
                    lastLoggedAfDistance = focusDist
                    val cm = if (focusDist > 0.01f) "${(100f / focusDist).toInt()} cm" else "∞"
                    CameraDiagnostics.log("AF_DIST", "[kamera ${cameraDevice?.id}] AF ostrí na ${String.format(Locale.US, "%.2f", focusDist)} dpt ($cm), AF_STATE=${result.get(CaptureResult.CONTROL_AF_STATE)}, limit ${getMaxFocusDistance()} dpt")
                }
            }

            // Odhalenie tichého prepnutia objektívu v logickej kamere (napr. 3x -> výrez z 1x pri blízkom ostrení)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val activePhysId = result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID)
                if (activePhysId != null && activePhysId != lastActivePhysicalId) {
                    CameraDiagnostics.log(
                        "LENS_SWITCH",
                        "Aktívny snímač: ${lastActivePhysicalId ?: "-"} -> $activePhysId (kamera ${cameraDevice?.id}, ostrenie ${focusDist ?: "?"} dpt)"
                    )
                    lastActivePhysicalId = activePhysId
                }
            }

            // Ak beží manuálne ostrenie (DMF), senzor nesmie prepisovať nastavenú hodnotu
            if (focusDist != null && focusDist > 0f && !isManualFocusActive) {
                val maxLimit = getMaxFocusDistance()
                lastFocusDistance = if (maxLimit > 0f) focusDist.coerceIn(0f, maxLimit) else focusDist
            }

            val isAfFocused = afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
                              afState == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED ||
                              !hasAutofocus

            val state = _uiState.value

            val currentCamId = cameraDevice?.id ?: state.selectedLens?.id
            if (currentCamId == "0") {
                result.get(CaptureResult.COLOR_CORRECTION_GAINS)?.let { lastMainWbGains = it }
                result.get(CaptureResult.COLOR_CORRECTION_TRANSFORM)?.let { lastMainWbTransform = it }
            } else if (currentCamId == "3") {
                val isLowLight = measuredExpTime >= 50_000_000L || measuredIso >= 800
                if (isLowLight != is3xLowLightApplied) {
                    is3xLowLightApplied = isLowLight
                    updatePreviewExposure()
                }
            }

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
                    displayIso = calculatedIso.coerceIn(state.minIso, maxAllowedIso)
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
                    calcIso = (calcIso.toDouble() * factor).toInt().coerceIn(state.minIso, maxAllowedIso)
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

            _uiState.update {
                it.copy(
                    iso = displayIso,
                    exposureTimeNs = displayExpTime,
                    exposureTimeFormatted = expFormatted,
                    evOffsetFormatted = evFormatted,
                    rawEvDiff = evDiff,
                    isFocused = isAfFocused
                )
            }
        }
    }

    // 2. Aplikácia reálnej expozície a WB do náhľadu (WYSIWYG náhľad)
    private fun applyExposureSettingsToBuilder(builder: CaptureRequest.Builder) {
        val state = _uiState.value

        // Vyváženie bielej: prenos z 1x kamery na 3x teleobjektív v šere
        val is3xTele = (cameraDevice?.id ?: state.selectedLens?.id) == "3"
        val isLowLight = lastMeasuredExpTime >= 50_000_000L || lastMeasuredIso >= 800
        if (is3xTele && isLowLight) {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
            builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
            val gains = lastMainWbGains ?: RggbChannelVector(1.85f, 1.0f, 1.0f, 2.05f)
            builder.set(CaptureRequest.COLOR_CORRECTION_GAINS, gains)
            lastMainWbTransform?.let { transform ->
                builder.set(CaptureRequest.COLOR_CORRECTION_TRANSFORM, transform)
            }
        } else {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
        }

        // Zámok vyváženia bielej pri uzamknutej expozícii (AE Lock)
        if (state.isAeLocked) {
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
                FlashMode.AUTO -> CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH
                FlashMode.ON -> CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH
                else -> CaptureRequest.CONTROL_AE_MODE_ON
            }
            builder.set(CaptureRequest.CONTROL_AE_MODE, aeMode)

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

        // Blesk / baterka (Torch) musí spoľahlivo fungovať v Auto, v plne Manuálnom režime aj pri AE Lock
        if (state.flashMode == FlashMode.TORCH) {
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
        } else {
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
        }
    }

    private fun updatePreviewExposure() {
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        if (cameraDevice == null) return
        try {
            applyExposureSettingsToBuilder(builder)
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "CameraDevice zatvorený počas updatePreviewExposure: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Chyba pri aktualizácii expozície náhľadu", e)
        }
    }

    fun setFlashMode(mode: FlashMode) {
        if (!_uiState.value.isFlashAvailable) return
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
        val current = _uiState.value.flashMode
        val supportsAuto = _uiState.value.isAutoFlashSupported
        val nextMode = when (current) {
            FlashMode.OFF -> FlashMode.ON
            FlashMode.ON -> if (supportsAuto) FlashMode.AUTO else FlashMode.TORCH
            FlashMode.AUTO -> FlashMode.TORCH
            FlashMode.TORCH -> FlashMode.OFF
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
            Log.e(TAG, "Chyba pri resetovaní na automatiku", e)
        }
    }

    fun toggleSlider(mode: SliderMode) {
        _uiState.update {
            it.copy(activeSlider = if (it.activeSlider == mode) SliderMode.NONE else mode)
        }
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

        _uiState.update {
            it.copy(
                focusPoint = Offset(touchX, touchY),
                showFocusRing = true,
                isFocused = !hasAutofocus,
                isAfLocked = hasAutofocus
            )
        }

        try {
            if (hasAutofocus) {
                builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(meteringRect))
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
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

            coroutineScope.launch {
                delay(300)
                if (_uiState.value.showFocusRing) {
                    _uiState.update { it.copy(isFocused = true) }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Chyba pri zaostrovaní", e)
        }
    }

    fun onLongPressLock(touchX: Float, touchY: Float, viewWidth: Int, viewHeight: Int) {
        // Nové AF meranie: ručné ostrenie z lupy už neplatí (inak by neplatil ani limit 40,1 cm na 3x)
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
                            CameraDiagnostics.log("TIMEOUT_GUARD", "Snímač nestihol nabehnúť z manuálu, lock preskočený.")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Chyba pri aktivácii AE/AF locku", e)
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
            newLockedIso = calculatedIso.coerceIn(curState.minIso, maxAllowedIso)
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
                calcIso = (calcIso.toDouble() * factor).toInt().coerceIn(curState.minIso, maxAllowedIso)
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

    // --- Mikrodoostrovanie (DMF) ---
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

            // Zrušiť akýkoľvek prebiehajúci AF sken (CANCEL trigger vyčistí internú stavovú automatiku Samsungu)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_CANCEL)
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, null)
            session.capture(builder.build(), null, backgroundHandler)

            // Prepnúť na čisté manuálne ovládanie bez zásahov algoritmov Samsungu
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, dist)
            builder.set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_DISABLED)
            builder.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF)

            session.setRepeatingRequest(builder.build(), previewCaptureCallback, backgroundHandler)
            CameraDiagnostics.log("DMF_FOCUS", "[kamera ${cameraDevice?.id}] Autofokus VYPNUTÝ (CONTROL_AF_MODE_OFF), šošovka zmrazená na: $dist dpt (limit $maxLimit dpt)")
        } catch (e: Exception) {
            Log.e(TAG, "Chyba pri odpájaní AF pre lupu", e)
        }
    }

    fun getMaxFocusDistance(): Float {
        if (!hasAutofocus) return 0f
        if (isStandaloneTele(activeLens)) {
            val declared = currentCharacteristics?.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 2.5f
            return minOf(declared, TELE_MIN_FOCUS_DPT)
        }
        val is3xTele = (cameraDevice?.id ?: _uiState.value.selectedLens?.id) == "3" ||
                (_uiState.value.selectedLens?.label?.contains("3x", ignoreCase = true) == true)
        if (is3xTele) {
            return 2.5f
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

            val formattedDist = if (newDist <= 0.05f) "∞ Nekonečno" else {
                val meters = 1.0f / newDist
                when {
                    meters < 0.20f -> "${(meters * 1000).toInt()} mm"
                    meters < 1.0f -> "${(meters * 100).toInt()} cm"
                    else -> String.format(Locale.US, "%.2f m", meters)
                }
            }

            CameraDiagnostics.log(
                "DMF_FOCUS",
                "[kamera ${cameraDevice?.id}] Šošovka posunutá na: ${String.format(Locale.US, "%.3f", newDist)} dpt ($formattedDist) | krok: ${String.format(Locale.US, "%+.3f", deltaDiopters)}"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Chyba pri manuálnom posune šošovky", e)
        }
        return newDist
    }

    // --- Samospúšť (Timer) Choreografia ---
    fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
        setTorchContinuous(false)
        _uiState.update { it.copy(isTimerRunning = false, timerRemainingSeconds = null) }
        CameraDiagnostics.log("TIMER", "Samospúšť bola zrušená ťuknutím.")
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

    private fun startTimerCountdown(onShutterFeedback: () -> Unit) {
        val duration = _uiState.value.timerDurationSeconds.coerceIn(1, 60)
        _uiState.update { it.copy(isTimerRunning = true, timerRemainingSeconds = duration) }
        CameraDiagnostics.log("TIMER", "Štart samospúšte na $duration sekúnd")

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
            executeSingleRawCapture(onShutterFeedback)
        }
    }
    // --- Auto Bracketing s ISO kompenzáciou a fixným zaostrením ---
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
            overIso = (baseIso * missing).toInt().coerceIn(state.minIso, maxAllowedIso)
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
            "Štart AEB séria (krok ±${state.bracketingEvStep} EV, timestamp $seriesTimestamp): " +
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

    // Hlavná spúšť: riadi podľa zvoleného režimu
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

        when (state.shutterMode) {
            ShutterMode.NORMAL -> executeSingleRawCapture(onShutterFeedback)
            ShutterMode.TIMER -> startTimerCountdown(onShutterFeedback)
            ShutterMode.BRACKETING -> takeBracketingPictures(onShutterFeedback)
            ShutterMode.TIMELAPSE -> startTimelapse(onShutterFeedback)
            ShutterMode.BURST -> startBurstCapture(onShutterFeedback)
        }
    }

    fun startTimelapse(onShutterFeedback: () -> Unit) {
        if (_uiState.value.isTimelapseRunning) {
            stopTimelapse()
            return
        }

        refreshStorageInfo()
        val state = _uiState.value
        if (state.timelapseSafeRemainingShots <= 5) {
            _uiState.update { it.copy(errorMessage = "Nedostatok miesta v úložisku (dosiahnutý 95% bezpečnostný limit).") }
            return
        }

        val baseIso = (state.manualIso ?: state.lockedIso ?: state.iso ?: lastMeasuredIso).coerceIn(state.minIso, state.maxIso)
        val baseExp = (state.manualExposureTimeNs ?: state.lockedExposureTimeNs ?: state.exposureTimeNs ?: lastMeasuredExpTime).coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)
        val fixedFocus = lastFocusDistance

        val intervalSec = state.timelapseIntervalSeconds.coerceIn(3, 10)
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
            "Štart RAW časozberu: interval=${intervalSec}s, trvanie=${if (durationMin > 0) "${durationMin}m" else "Neobmedzene"}, ISO=$baseIso, čas=${CameraUtils.formatExposureSeconds(baseExp)}"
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
                            it.copy(errorMessage = "Časozber zastavený: dosiahnutý 95% bezpečnostný limit úložiska.")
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
                CameraDiagnostics.log("TIMELAPSE", "Časozber ukončený. Celkovo nasnímaných: $shotIndex snímok.")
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

        // Zobrazenie zeleného potvrdenia zaostrenia v čistom Auto režime len pri expozícii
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

        if (state.isShutterVibrationEnabled) {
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

                val is3xTele = (cameraDevice?.id ?: selectedLens.id) == "3"
                val isLowLight = stillExp >= 50_000_000L || stillIso >= 800
                if (is3xTele && isLowLight) {
                    set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
                    set(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
                    val gains = lastMainWbGains ?: RggbChannelVector(1.85f, 1.0f, 1.0f, 2.05f)
                    set(CaptureRequest.COLOR_CORRECTION_GAINS, gains)
                    lastMainWbTransform?.let { transform ->
                        set(CaptureRequest.COLOR_CORRECTION_TRANSFORM, transform)
                    }
                } else {
                    set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                }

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
                    Log.d(TAG, "Still capture result prijatý timestamp=${result.get(CaptureResult.SENSOR_TIMESTAMP)}")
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
                    Log.e(TAG, "Still capture zlyhalo: dôvod ${failure.reason}")
                    exposureCountdownJob?.cancel()
                    synchronized(captureSyncLock) {
                        pendingStillCaptureResult = null
                        pendingStillImage = null
                        pendingCustomFileName = null
                    }
                    _uiState.update { it.copy(isCapturing = false, exposureCountdownText = null, errorMessage = "Zlyhalo snímanie RAW dát.") }
                    stillCaptureDeferred?.complete(Unit)
                }
            }, backgroundHandler)

        } catch (e: Exception) {
            Log.e(TAG, "Chyba pri snímaní RAW", e)
            exposureCountdownJob?.cancel()
            _uiState.update { it.copy(isCapturing = false, exposureCountdownText = null, errorMessage = "Chyba spúšte: ${e.message}") }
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
                Log.e(TAG, "Zlyhalo uloženie DNG", err)
                CameraDiagnostics.logDngSaveBenchmark(isSuccess = false, errorMessage = err.message)
                _uiState.update {
                    it.copy(
                        errorMessage = "Chyba uloženia DNG: ${err.message}",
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

    // --- JSON Profily limitov pre objektívy ---
    fun saveLimitsProfile(name: String) {
        val trimmedName = name.trim().ifEmpty { "Profil_${System.currentTimeMillis() % 1000}" }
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

    /**
     * Upraví uložený profil. Hodnoty objektívov, ktoré v telefóne už nie sú, sa zachovajú.
     * Ak bol profil načítaný, nové limity sa hneď použijú. Vráti false pri duplicitnom názve.
     */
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
        CameraDiagnostics.log("PROFILE", "Profil '$oldName' upravený (nový názov '$trimmed', aktívny=$wasActive)")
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
        try {
            orientationEventListener.disable()
            toneGenerator?.release()
            toneGenerator = null
        } catch (_: Exception) {}
        closeCamera()
        stopBackgroundThread()
    }
}