package com.example.camera

import androidx.compose.ui.geometry.Offset
import com.example.data.DngSaveResult
import com.example.data.LensLimitItem
import com.example.data.LimitsProfile
import com.example.model.CameraSensorInfo
import java.util.Locale

enum class SliderMode {
    NONE,
    ISO,
    EXPOSURE_TIME
}

enum class ShutterMode {
    NORMAL,
    TIMER,
    BRACKETING,
    TIMELAPSE,
    BURST
}

data class QuickPreset(
    val slot: Int, // 1 až 6
    val name: String,
    val limits: Map<String, LensLimitItem> = emptyMap()
)

data class CameraUiState(
    val availableLenses: List<CameraSensorInfo> = emptyList(),
    val selectedLens: CameraSensorInfo? = null,
    val iso: Int? = null,
    val exposureTimeFormatted: String = "--",
    val exposureTimeNs: Long? = null,
    
    // AE / AF Lock stavy
    val isAeLocked: Boolean = false,
    val isAfLocked: Boolean = false,
    val isFocused: Boolean = false,
    val focusPoint: Offset? = null,
    val showFocusRing: Boolean = false,
    val lockedIso: Int? = null,
    val lockedExposureTimeNs: Long? = null,

    // Manuálne ovládanie ISO
    val manualIso: Int? = null,
    val minIso: Int = 50,
    val maxIso: Int = 3200,

    // Manuálne ovládanie expozičného času
    val manualExposureTimeNs: Long? = null,
    val minExposureTimeNs: Long = 125_000L,        // 1/8000s
    val maxExposureTimeNs: Long = 30_000_000_000L, // 30 sekúnd

    // Užívateľské limity pre automatickú expozíciu
    val maxAutoIsoLimit: Int = 0,                // 0 = bez limitu (Auto), 400, 800, 1600, 3200
    val antiBlurMinShutterSpeedNs: Long = 0L,    // 0L = Vypnuté (Auto), napr. 8_000_000L (1/125s)

    // Hardvérový LED blesk
    val flashMode: FlashMode = FlashMode.OFF,
    val isFlashAvailable: Boolean = false,
    val isAutoFlashSupported: Boolean = false,

    // Slider
    val activeSlider: SliderMode = SliderMode.NONE,

    // Snímanie a odpočítavanie dlhej expozície
    val isCapturing: Boolean = false,
    val isFlashActive: Boolean = false,
    val exposureCountdownText: String? = null,    // Odpočítavanie pri dlhých expozíciách >= 1s
    val lastSavedResult: DngSaveResult? = null,
    val errorMessage: String? = null,

    // JSON Konfigurácia a profily limitov
    val activeProfileName: String? = null,
    val savedProfiles: List<LimitsProfile> = emptyList(),

    // Číselné zobrazenie odchýlky expozície (EV)
    val evOffsetFormatted: String = "±0.0 EV",

    // 3 Rýchle predvoľby limitov pre všetky objektívy
    val quickPresets: List<QuickPreset> = listOf(
        QuickPreset(1, "Preset 1", emptyMap()),
        QuickPreset(2, "Preset 2", emptyMap()),
        QuickPreset(3, "Preset 3", emptyMap()),
        QuickPreset(4, "Preset 4", emptyMap()),
        QuickPreset(5, "Preset 5", emptyMap()),
        QuickPreset(6, "Preset 6", emptyMap())
    ),
    val activeQuickPresetSlot: Int? = null,

    // Nastavenia správania spúšte
    val isShutterVibrationEnabled: Boolean = false,     // Predvolene vypnuté pre maximálnu ostrosť bez otrasu
    val isShutterFlashScreenEnabled: Boolean = false,   // Predvolene vypnuté bez rušivého blikania

    // Profily aplikácie (všetky nastavenia)
    val appProfiles: List<com.example.data.AppProfile> = emptyList(),
    val activeAppProfileName: String? = null,

    // Haptika: ovládacie prvky (slidery, tlačidlá) a krúžok ostrenia v lupe zvlášť
    val isControlHapticsEnabled: Boolean = true,
    val isFocusRingHapticsEnabled: Boolean = true,

    // Režimy spúšte: Normál, Samospúšť, Bracketing, Časozber, Séria
    val shutterMode: ShutterMode = ShutterMode.NORMAL,
    val isShutterModeSelectorOpen: Boolean = false,

    // Samospúšť (Self-Timer)
    val timerDurationSeconds: Int = 5,                 // 1 až 60 sekúnd
    val timerRemainingSeconds: Int? = null,            // Zostávajúce sekundy odpočítavania priamo v spúšti
    val isTimerRunning: Boolean = false,
    val isTimerBeepEnabled: Boolean = true,
    val isTimerFlashBlinkEnabled: Boolean = true,

    // Auto Bracketing (AEB)
    val bracketingEvStep: Float = 1.0f,                // Krok posunu expozície v EV (napr. 0.3, 0.7, 1.0, 1.5, 2.0, 3.0)

    // Časozber (Timelapse / Intervalometer)
    val timelapseIntervalSeconds: Int = 3,             // 3 až 10 sekúnd
    val timelapseDurationMinutes: Int = 0,             // 0 = Neobmedzene, 5, 15, 30, 60, 120 min
    val timelapseShotCount: Int = 0,                   // Počet exponovaných fotiek
    val isTimelapseRunning: Boolean = false,
    val isTimelapseOledDimmed: Boolean = false,        // Úsporné čierne stmavenie OLED displeja
    val timelapseSafeRemainingShots: Int = 0,          // Odhad bezpečne zostávajúcich snímok podľa 95% limitu úložiska
    val storageAvailableFormatted: String = "",        // Info o voľnom úložisku

    // Séria (Burst)
    val burstCount: Int = 5,
    val isBurstRunning: Boolean = false,

    // Interný Fullscreen prehliadač poslednej snímky
    val isFullscreenViewerOpen: Boolean = false,
    val fullscreenPhotoResult: DngSaveResult? = null,
    val dngProfileName: String = "PureRaw",

    // Skratka na inú kameru pri silnej podexpozícii
    val isUnderExposureShortcutEnabled: Boolean = true,
    val underExposureEvThreshold: Float = -2.5f,
    val underExposureDelaySeconds: Int = 2,
    val rawEvDiff: Double = 0.0
) {
    val isIsoLocked: Boolean
        get() = manualIso != null

    val isExposureTimeLocked: Boolean
        get() = manualExposureTimeNs != null

    val isAnyLocked: Boolean
        get() = isAeLocked || isIsoLocked || isExposureTimeLocked

    val bracketingLabel: String
        get() = String.format(Locale.US, "±%.1f", bracketingEvStep)
}