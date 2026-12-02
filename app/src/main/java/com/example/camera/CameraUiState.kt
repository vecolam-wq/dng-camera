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
    FOCUS_BRACKETING,
    BRACKETING,
    TIMELAPSE,
    BURST
}

/** Samospúšť ako predčasovač pred ľubovoľným režimom okrem časozberu. CUSTOM = čas z nastavení (1–60 s). */
enum class SelfTimer(val fixedSeconds: Int?) {
    OFF(null), CUSTOM(null), S2(2), S5(5), S10(10);

    fun next(): SelfTimer = entries[(ordinal + 1) % entries.size]

    fun seconds(customSeconds: Int): Int = when (this) {
        OFF -> 0
        CUSTOM -> customSeconds.coerceIn(1, 60)
        else -> fixedSeconds ?: 0
    }
}

/** Cieľové vzdialenosti krokov kalibrácie; null = najbližšie ostrenie, ktoré sa zmeria. */
val DISTANCE_CALIBRATION_TARGETS_CM: List<Float?> = listOf(null, 30f, 100f, 500f)

data class CalibrationStepResult(val realCm: Float, val reportedDpt: Float)

/** Rozbehnutá kalibrácia vzdialeností. step = index v DISTANCE_CALIBRATION_TARGETS_CM, za koncom je súhrn. */
data class DistanceCalibrationSession(
    val lensKey: String,
    val lensLabel: String,
    val step: Int = 0,
    val results: List<CalibrationStepResult?> = List(DISTANCE_CALIBRATION_TARGETS_CM.size) { null },
    val error: String? = null,
    /** Prekalibruje sa iba tento bod, ostatné ostanú (null = všetky body postupne). */
    val singleSlot: Int? = null
) {
    val isSummary: Boolean get() = step >= results.size
}

/**
 * Farba kruhu zaostrenia aj lupy. Mení sa iba pri udalostiach (ťuknutie, podržanie, krúžok), nie pri každej snímke:
 * biela = automatika hľadá, zelená = zaostrila, oranžová = zámok alebo ručné preostrenie, červená = nezaostrila.
 */
enum class FocusRingState { SEARCHING, FOCUSED, LOCKED, FAILED }

/**
 * Objektív zo zálohy (iná verzia aplikácie alebo iný telefón) má snímač, ktorý tu nie je dostupný.
 * Navrhuje sa snímač, ktorému by aplikácia na tomto telefóne sama dala rovnaké označenie.
 */
data class LensRemap(
    val entryKey: String,
    val label: String,
    val fromId: String,
    val toId: String,
    val toParentId: String?,
    val toDescription: String
)

/** Zobrazenie expozície: červené EV za hranicou a voliteľná simulácia expozície fotky v hľadáčiku. */
data class ExposureDisplaySettings(
    /** EV sčervená, keď je odchýlka väčšia (0,5 až 3 EV). */
    val warningThresholdEv: Float = 1.0f,
    /** V Auto hľadáčik stmavne alebo zosvetlí ako fotka (v rozsahu korekcie telefónu). */
    val simulateInViewfinder: Boolean = false
)

/** Upozornenie na roztrasenie: červená ikona v hľadáčiku, keď je čas dlhší než bezpečný z ruky. */
data class ShakeWarningSettings(
    val enabled: Boolean = true,
    /** Posun bezpečného času po pol EV, -2..2 (záporné = prísnejšie). */
    val toleranceHalfStops: Int = 0,
    /** Upozorniť aj na čas nastavený ručne alebo zamknutý. */
    val includeManual: Boolean = false
)

/** Násobky písma pre voľbu veľkosti; prvá je pôvodná veľkosť. */
val FONT_SIZE_SCALES = listOf(1.0f, 1.15f)

/** Nečinnosť: po limite sa obrazovka stlmí, potom sa kamera uspí. */
enum class IdleStage { ACTIVE, DIMMED, ASLEEP }

/** Najdlhší názov presetu: musí sa zmestiť na tlačidlo v nastaveniach aj nad expozíciu v hľadáčiku. */
const val PRESET_NAME_MAX_LENGTH = 12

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
    val isFocusFailed: Boolean = false,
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
    /** Fotky z tohto spustenia aplikácie, najnovšia prvá. */
    val sessionPhotos: List<DngSaveResult> = emptyList(),
    val distanceCalibration: DistanceCalibrationSession? = null,
    /** Skutočná poloha šošovky (dioptrie telefónu) pre ukazovateľ v lupe; mení sa po krokoch >= 0.01 dpt. */
    val lensFocusDiopters: Float? = null,
    val focusRingState: FocusRingState = FocusRingState.SEARCHING,
    /** Priebeh série AEB a Focus bracketingu („2/3“), null mimo série. */
    val seriesProgress: String? = null,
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
    val isShutterSoundEnabled: Boolean = true,      // Zvuk uzávierky (nahrádza vibráciu, ktorá mohla rozochvieť záber)
    val isModeNameOverlayEnabled: Boolean = true,   // Po zvolení režimu spúšte krátko ukázať jeho názov v hľadáčiku
    val isShutterFlashScreenEnabled: Boolean = false,   // Predvolene vypnuté bez rušivého blikania

    // Haptika: ovládacie prvky (slidery, tlačidlá) a krúžok ostrenia v lupe zvlášť
    val isControlHapticsEnabled: Boolean = true,
    val isFocusRingHapticsEnabled: Boolean = true,

    // Režimy spúšte: Normál, Samospúšť, Bracketing, Časozber, Séria
    val shutterMode: ShutterMode = ShutterMode.NORMAL,
    val isShutterModeSelectorOpen: Boolean = false,

    // Samospúšť (Self-Timer)
    val timerDurationSeconds: Int = 1,                 // 1 až 60 sekúnd (hodnota pre SelfTimer.CUSTOM)
    val selfTimer: SelfTimer = SelfTimer.OFF,          // nepamätá sa: po štarte vždy OFF
    val focusBracketStepMultiplier: Float = 1f,        // Fine 0.5 / Normal 1 / Wide 2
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
    val dngProfileName: String = "DNG Camera",

    // Skratka na inú kameru pri silnej podexpozícii
    val isUnderExposureShortcutEnabled: Boolean = true,
    val underExposureEvThreshold: Float = -2.5f,
    val underExposureDelaySeconds: Int = 2,
    val rawEvDiff: Double = 0.0,

    // Kalibrácia expozície a rýchlosť ostrenia lupy
    val exposureCalibrationEv: Float = 0.0f,
    val dmfSensitivity: Float = 1.0f,

    // Testovacie prepínače hardvéru
    val isZslEnabled: Boolean = false,
    val isShadingModeOff: Boolean = true,
    val viewfinderMinBrightness: Float = 0f,
    val idleSleepSeconds: Int = 120,
    /** Veľkosť písma v celej aplikácii: index do FONT_SIZE_SCALES, 0 = pôvodná. */
    val fontSizeStep: Int = 0,
    /** Otáčanie obrazovky: 0 = auto, 1 = na výšku, 2 = na šírku (orientácia fotky sa ráta zvlášť zo senzora). */
    val screenRotation: Int = 0,
    val shakeWarning: ShakeWarningSettings = ShakeWarningSettings(),
    val exposureDisplay: ExposureDisplaySettings = ExposureDisplaySettings(),
    /** Odchýlka expozície fotky od merania telefónu (EV), číselne. */
    val evDiffValue: Double = 0.0,
    /** Automatika telefónu práve hľadá expozíciu (jas náhľadu sa mení). */
    val isAeSearching: Boolean = false,
    /** Prebieha kalibrácia simulácie expozície pre tento objektív (kľúč), inak null. */
    /** Telefón nedáva RAW zo žiadneho snímača (ani zo skrytých): aplikácia tu nemôže fotiť. */
    val isRawUnsupported: Boolean = false,
    /** Otázka, či preniesť kalibráciu na náhradný snímač (null = nič sa nepýta). */
    val pendingLensRemap: LensRemap? = null,
    val idleStage: IdleStage = IdleStage.ACTIVE,
    val isViewfinderBrightnessLocked: Boolean = true,  // true = pevný jas, false = len spodná hranica v tme
    val underExposureAutoIso: Int = 400                // Prah nočnej skratky pre čistý Auto režim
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