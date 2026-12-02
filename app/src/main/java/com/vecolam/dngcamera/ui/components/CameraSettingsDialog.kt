package com.vecolam.dngcamera.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.DisposableEffect
import android.content.Context
import android.content.res.Configuration
import androidx.compose.material.icons.filled.LockOpen
import com.vecolam.dngcamera.data.AppInfo
import com.vecolam.dngcamera.data.SettingsBackup
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.vecolam.dngcamera.camera.CameraDiagnostics
import com.vecolam.dngcamera.camera.CameraUtils
import com.vecolam.dngcamera.camera.FONT_SIZE_SCALES
import com.vecolam.dngcamera.camera.ShakeWarningSettings
import com.vecolam.dngcamera.camera.ExposureDisplaySettings
import com.vecolam.dngcamera.camera.PRESET_NAME_MAX_LENGTH
import com.vecolam.dngcamera.camera.QuickPreset
import com.vecolam.dngcamera.data.ImportedFile
import com.vecolam.dngcamera.data.LensLimitItem
import com.vecolam.dngcamera.data.LimitsProfile
import com.vecolam.dngcamera.model.CameraSensorInfo
import com.vecolam.dngcamera.ui.theme.RawAmber
import com.vecolam.dngcamera.ui.theme.RawDarkBackground
import com.vecolam.dngcamera.ui.theme.RawSurfaceDark
import com.vecolam.dngcamera.ui.theme.RawSurfaceVariant
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal val DimText = Color.White.copy(alpha = 0.55f)

/** Font multiplier from the Text size choice. The dialog has its own window, which overrides the font setting, so AppDialog restores it. */
val LocalAppFontScale = staticCompositionLocalOf { 1f }

@Composable
internal fun AppDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit
) {
    val scale = LocalAppFontScale.current
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, density.fontScale * scale),
            // Wrapped text without large gaps between lines (the default style has a 24 sp line height)
            LocalTextStyle provides LocalTextStyle.current.merge(TextStyle(lineHeight = 1.3.em)),
            content = content
        )
    }
}
internal val DangerText = Color(0xFFFF6B6B)

private enum class SettingsTab(val title: String, val icon: ImageVector, val defaultSection: String = "") {
    EXPOSURE("Exposure", Icons.Default.Tune, "limits"),
    MODES("Modes", Icons.Default.Timer),
    LENSES("Lenses", Icons.Default.CameraAlt),
    GENERAL("General", Icons.Default.Settings)
}

/** At most one section is open on a tab; an empty id means none. */
internal class OpenSection(val id: String, val onToggle: (String) -> Unit)

private enum class ProfilesPart { LIST, BACKUP }

private sealed interface PresetAction {
    data class Menu(val slot: Int) : PresetAction
    data class Rename(val slot: Int) : PresetAction
    data class ConfirmSave(val slot: Int) : PresetAction
    data object ConfirmReset : PresetAction
}

@Composable
fun CameraSettingsDialog(
    lenses: List<CameraSensorInfo>,
    selectedLens: CameraSensorInfo?,
    onSelectLensForLimits: (CameraSensorInfo) -> Unit,
    currentMaxIso: Int,
    currentAntiBlurShutterNs: Long,
    savedProfiles: List<LimitsProfile> = emptyList(),
    activeProfileName: String? = null,
    quickPresets: List<QuickPreset> = emptyList(),
    activeQuickPresetSlot: Int? = null,
    isShutterSoundEnabled: Boolean = false,
    isModeNameOverlayEnabled: Boolean = true,
    onToggleModeNameOverlay: (Boolean) -> Unit = {},
    isShutterFlashScreenEnabled: Boolean = false,
    isControlHapticsEnabled: Boolean = true,
    isFocusRingHapticsEnabled: Boolean = true,
    onToggleControlHaptics: (Boolean) -> Unit = {},
    onToggleFocusRingHaptics: (Boolean) -> Unit = {},
    timerDurationSeconds: Int = 1,
    isTimerBeepEnabled: Boolean = true,
    isTimerFlashBlinkEnabled: Boolean = true,
    bracketingEvStep: Float = 1.0f,
    focusBracketStepMultiplier: Float = 1f,
    onChangeFocusBracketStep: (Float) -> Unit = {},
    currentFocusStepProvider: () -> Float = { 0.3f },
    burstCount: Int = 3,
    onChangeBurstCount: (Int) -> Unit = {},
    timelapseIntervalSeconds: Int = 3,
    timelapseDurationMinutes: Int = 0,
    storageAvailableFormatted: String = "",
    currentLimitsProvider: () -> Map<String, LensLimitItem> = { emptyMap() },
    isViewfinderBrightnessLocked: Boolean = true,
    onToggleViewfinderBrightnessLock: (Boolean) -> Unit = {},
    underExposureAutoIso: Int = 400,
    onChangeUnderExposureAutoIso: (Int) -> Unit = {},
    isUnderExposureShortcutEnabled: Boolean = true,
    underExposureEvThreshold: Float = -2.5f,
    underExposureDelaySeconds: Int = 2,
    onToggleUnderExposureShortcut: (Boolean) -> Unit = {},
    onChangeUnderExposureEvThreshold: (Float) -> Unit = {},
    onChangeUnderExposureDelaySeconds: (Int) -> Unit = {},
    minIso: Int = 50,
    minExposureTimeNs: Long = 125_000L,
    exposureCalibrationEv: Float = 0.0f,
    onChangeExposureCalibrationEv: (Float) -> Unit = {},
    isZslEnabled: Boolean = false,
    onToggleZsl: (Boolean) -> Unit = {},
    isShadingModeOff: Boolean = true,
    onToggleShadingModeOff: (Boolean) -> Unit = {},
    viewfinderMinBrightness: Float = 0f,
    onChangeViewfinderMinBrightness: (Float) -> Unit = {},
    idleSleepSeconds: Int = 120,
    onChangeIdleSleepSeconds: (Int) -> Unit = {},
    fontSizeStep: Int = 0,
    onChangeFontSizeStep: (Int) -> Unit = {},
    screenRotation: Int = 0,
    onChangeScreenRotation: (Int) -> Unit = {},
    shakeWarning: ShakeWarningSettings = ShakeWarningSettings(),
    onChangeShakeWarning: (ShakeWarningSettings) -> Unit = {},
    exposureDisplay: ExposureDisplaySettings = ExposureDisplaySettings(),
    onChangeExposureDisplay: (ExposureDisplaySettings) -> Unit = {},
    onSwapQuickPresets: (Int, Int) -> Unit = { _, _ -> },
    onToggleVisibility: (String, Boolean) -> Unit,
    onSelectMaxIso: (Int) -> Unit,
    onSelectAntiBlurShutter: (Long) -> Unit,
    onSaveProfile: (String) -> Unit = {},
    onLoadProfile: (String) -> Unit = {},
    onDeleteProfile: (String) -> Unit = {},
    onUpdateProfile: (String, String, Map<String, LensLimitItem>) -> Boolean = { _, _, _ -> false },
    profileNameExists: (String) -> Boolean = { false },
    nextFreeProfileName: (String) -> String = { it },
    profileIo: ProfileIo = ProfileIo(),
    lensIo: LensIo = LensIo(),
    onResetAllToDefaults: () -> Unit = {},
    onLoadQuickPreset: (Int) -> Unit = {},
    onSaveQuickPreset: (Int, String) -> Unit = { _, _ -> },
    onRenameQuickPreset: (Int, String) -> Unit = { _, _ -> },
    onToggleShutterSound: (Boolean) -> Unit = {},
    onToggleShutterFlashScreen: (Boolean) -> Unit = {},
    onChangeTimerDuration: (Int) -> Unit = {},
    onToggleTimerBeep: (Boolean) -> Unit = {},
    onToggleTimerFlashBlink: (Boolean) -> Unit = {},
    onChangeBracketingEvStep: (Float) -> Unit = {},
    onChangeTimelapseInterval: (Int) -> Unit = {},
    onChangeTimelapseDuration: (Int) -> Unit = {},
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val tabPrefs = LocalContext.current.getSharedPreferences(SettingsBackup.PREFS_SETTINGS, Context.MODE_PRIVATE)
    var selectedTab by remember {
        mutableStateOf(SettingsTab.entries.find { it.name == tabPrefs.getString("settings_last_tab", null) } ?: SettingsTab.EXPOSURE)
    }
    var openSectionId by remember(selectedTab) {
        mutableStateOf(tabPrefs.getString("settings_open_${selectedTab.name}", selectedTab.defaultSection).orEmpty())
    }
    val sections = OpenSection(openSectionId) { id ->
        openSectionId = if (openSectionId == id) "" else id
        tabPrefs.edit().putString("settings_open_${selectedTab.name}", openSectionId).apply()
    }
    val tabScrollState = remember(selectedTab) { ScrollState(tabPrefs.getInt("settings_scroll_${selectedTab.name}", 0)) }
    DisposableEffect(selectedTab) {
        tabPrefs.edit().putString("settings_last_tab", selectedTab.name).apply()
        val tab = selectedTab
        val scroll = tabScrollState
        onDispose { tabPrefs.edit().putInt("settings_scroll_${tab.name}", scroll.value).apply() }
    }
    SliderHaptics.enabled = isControlHapticsEnabled
    var presetAction by remember { mutableStateOf<PresetAction?>(null) }
    var draggingSlot by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val slotBounds = remember { mutableMapOf<Int, Rect>() }

    val presets = quickPresets.ifEmpty { (1..6).map { QuickPreset(it, "Preset $it", emptyMap()) } }

    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = RawSurfaceDark,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 760.dp)
                .fillMaxHeight()
                .padding(vertical = 16.dp)
        ) {
            val header: @Composable (Modifier) -> Unit = { headerModifier ->
                // ===== Pinned header =====
                Column(modifier = headerModifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Settings", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Lens ${selectedLens?.label ?: "1x"} · sensor ${selectedLens?.id ?: "-"}",
                                color = RawAmber,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(RawSurfaceVariant)
                                .testTag("close_settings_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 2 columns x 3 rows grid, reorderable by hold and drag (drag & drop)
                    presets.chunked(2).forEachIndexed { rowIndex, rowPresets ->
                        if (rowIndex > 0) Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            rowPresets.forEach { preset ->
                                PresetTile(
                                    preset = preset,
                                    isActive = preset.slot == activeQuickPresetSlot,
                                    isDragging = preset.slot == draggingSlot,
                                    dragOffset = dragOffset,
                                    onTap = {
                                        if (preset.limits.isEmpty()) presetAction = PresetAction.Menu(preset.slot)
                                        else onLoadQuickPreset(preset.slot)
                                    },
                                    onMenu = { presetAction = PresetAction.Menu(preset.slot) },
                                    onDragStart = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggingSlot = preset.slot
                                        dragOffset = Offset.Zero
                                    },
                                    onDrag = { delta ->
                                        dragOffset += delta
                                    },
                                    onDragEnd = {
                                        val cur = draggingSlot
                                        if (cur != null) {
                                            val sourceBounds = slotBounds[cur]
                                            if (sourceBounds != null) {
                                                val dropPoint = sourceBounds.center + dragOffset
                                                val target = slotBounds.entries.find { (s, r) -> s != cur && r.contains(dropPoint) }?.key
                                                if (target != null) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onSwapQuickPresets(cur, target)
                                                }
                                            }
                                        }
                                        draggingSlot = null
                                        dragOffset = Offset.Zero
                                    },
                                    onDragCancel = {
                                        draggingSlot = null
                                        dragOffset = Offset.Zero
                                    },
                                    onPositioned = { rect ->
                                        slotBounds[preset.slot] = rect
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(RawDarkBackground)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SettingsTab.entries.forEach { tab ->
                            val isOn = tab == selectedTab
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isOn) RawAmber else Color.Transparent)
                                    .clickable { selectedTab = tab }
                                    .padding(vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(tab.icon, contentDescription = null, tint = if (isOn) Color.Black else DimText, modifier = Modifier.size(16.dp))
                                Text(
                                    text = tab.title,
                                    color = if (isOn) Color.Black else DimText,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            val body: @Composable (Modifier) -> Unit = { bodyModifier ->
                // ===== Obsah karty =====
                Column(
                    modifier = bodyModifier
                        .then(if (selectedTab == SettingsTab.LENSES) Modifier else Modifier.verticalScroll(tabScrollState))
                        .padding(14.dp)
                ) {
                    when (selectedTab) {
                        SettingsTab.EXPOSURE -> {
                            ExpandableSection(
                                sections, "limits", "Limits",
                                "${selectedLens?.label ?: "1x"} · ${formatIsoLimit(currentMaxIso)} · ${formatShutterLimit(currentAntiBlurShutterNs)}",
                                help = HelpTexts.LIMITS
                            ) {
                                LimitsTab(
                                    lenses = lenses,
                                    selectedLens = selectedLens,
                                    onSelectLens = onSelectLensForLimits,
                                    currentMaxIso = currentMaxIso,
                                    currentAntiBlurShutterNs = currentAntiBlurShutterNs,
                                    onSelectMaxIso = onSelectMaxIso,
                                    onSelectAntiBlurShutter = onSelectAntiBlurShutter,
                                    minIso = minIso,
                                    minExposureTimeNs = minExposureTimeNs
                                )
                            }
                            ExpandableSection(sections, "profiles", "Limit profiles", activeProfileName ?: "${savedProfiles.size} saved", help = HelpTexts.PROFILES) {
                                ProfilesTab(
                                    savedProfiles, activeProfileName, lenses,
                                    onSaveProfile, onLoadProfile, onDeleteProfile,
                                    onUpdateProfile, profileNameExists, nextFreeProfileName,
                                    profileIo, ProfilesPart.LIST
                                )
                            }
                            ExpandableSection(sections, "offset", "Exposure offset", String.format(Locale.US, "%+.1f EV", exposureCalibrationEv), help = HelpTexts.EXPOSURE_OFFSET) {
                                ExposureOffsetCard(exposureCalibrationEv, onChangeExposureCalibrationEv)
                            }
                        }
                        SettingsTab.MODES -> ModesTab(
                            sections = sections,
                            timelapseIntervalSeconds = timelapseIntervalSeconds,
                            timelapseDurationMinutes = timelapseDurationMinutes,
                            storageAvailableFormatted = storageAvailableFormatted,
                            onChangeTimelapseInterval = onChangeTimelapseInterval,
                            onChangeTimelapseDuration = onChangeTimelapseDuration,
                            timerDurationSeconds = timerDurationSeconds,
                            onChangeTimerDuration = onChangeTimerDuration,
                            isTimerBeepEnabled = isTimerBeepEnabled,
                            onToggleTimerBeep = onToggleTimerBeep,
                            isTimerFlashBlinkEnabled = isTimerFlashBlinkEnabled,
                            onToggleTimerFlashBlink = onToggleTimerFlashBlink,
                            bracketingEvStep = bracketingEvStep,
                            onChangeBracketingEvStep = onChangeBracketingEvStep,
                            focusBracketStepMultiplier = focusBracketStepMultiplier,
                            onChangeFocusBracketStep = onChangeFocusBracketStep,
                            currentFocusStepProvider = currentFocusStepProvider,
                            lensLabel = selectedLens?.label ?: "1x",
                            burstCount = burstCount,
                            onChangeBurstCount = onChangeBurstCount,
                            isModeNameOverlayEnabled = isModeNameOverlayEnabled,
                            onToggleModeNameOverlay = onToggleModeNameOverlay
                        )
                        SettingsTab.LENSES -> LensesTab(lenses, onToggleVisibility, lensIo, sections, tabScrollState, Modifier.fillMaxSize())
                        SettingsTab.GENERAL -> GeneralTab(
                            sections = sections,
                            isControlHapticsEnabled = isControlHapticsEnabled,
                            onToggleControlHaptics = onToggleControlHaptics,
                            isFocusRingHapticsEnabled = isFocusRingHapticsEnabled,
                            onToggleFocusRingHaptics = onToggleFocusRingHaptics,
                            isShutterSoundEnabled = isShutterSoundEnabled,
                            onToggleShutterSound = onToggleShutterSound,
                            isShutterFlashScreenEnabled = isShutterFlashScreenEnabled,
                            onToggleShutterFlashScreen = onToggleShutterFlashScreen,
                            isUnderExposureShortcutEnabled = isUnderExposureShortcutEnabled,
                            onToggleUnderExposureShortcut = onToggleUnderExposureShortcut,
                            underExposureEvThreshold = underExposureEvThreshold,
                            onChangeUnderExposureEvThreshold = onChangeUnderExposureEvThreshold,
                            underExposureDelaySeconds = underExposureDelaySeconds,
                            onChangeUnderExposureDelaySeconds = onChangeUnderExposureDelaySeconds,
                            isShadingModeOff = isShadingModeOff,
                            onToggleShadingModeOff = onToggleShadingModeOff,
                            viewfinderMinBrightness = viewfinderMinBrightness,
                            onChangeViewfinderMinBrightness = onChangeViewfinderMinBrightness,
                            idleSleepSeconds = idleSleepSeconds,
                            onChangeIdleSleepSeconds = onChangeIdleSleepSeconds,
                            fontSizeStep = fontSizeStep,
                            onChangeFontSizeStep = onChangeFontSizeStep,
                            screenRotation = screenRotation,
                            onChangeScreenRotation = onChangeScreenRotation,
                            lenses = lenses,
                            shakeWarning = shakeWarning,
                            onChangeShakeWarning = onChangeShakeWarning,
                            exposureDisplay = exposureDisplay,
                            onChangeExposureDisplay = onChangeExposureDisplay,
                            isViewfinderBrightnessLocked = isViewfinderBrightnessLocked,
                            onToggleViewfinderBrightnessLock = onToggleViewfinderBrightnessLock,
                            underExposureAutoIso = underExposureAutoIso,
                            onChangeUnderExposureAutoIso = onChangeUnderExposureAutoIso,
                            backupContent = {
                                ProfilesTab(
                                    savedProfiles, activeProfileName, lenses,
                                    onSaveProfile, onLoadProfile, onDeleteProfile,
                                    onUpdateProfile, profileNameExists, nextFreeProfileName,
                                    profileIo, ProfilesPart.BACKUP
                                )
                            }
                        )
                    }
                }
            }

            val divider = Color.White.copy(alpha = 0.08f)
            if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                // In landscape a header above the content would leave no room, so they sit side by side
                Row(modifier = Modifier.fillMaxSize()) {
                    header(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState()))
                    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(divider))
                    body(Modifier.weight(0.58f).fillMaxHeight())
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    header(Modifier)
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(divider))
                    body(Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }

    PresetActionDialogs(
        action = presetAction,
        presets = presets,
        lenses = lenses,
        currentLimitsProvider = currentLimitsProvider,
        onAction = { presetAction = it },
        onRename = onRenameQuickPreset,
        onSave = onSaveQuickPreset,
        onReset = onResetAllToDefaults
    )
}

// =====================================================================
// Presets: tile and editor
// =====================================================================

@Composable
private fun PresetTile(
    preset: QuickPreset,
    isActive: Boolean,
    isDragging: Boolean,
    dragOffset: Offset,
    onTap: () -> Unit,
    onMenu: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onPositioned: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val isEmpty = preset.limits.isEmpty()
    val isDefaultName = preset.name.equals("Preset ${preset.slot}", ignoreCase = true) || preset.name.isBlank()
    val hasCustomName = !isEmpty && !isDefaultName

    Row(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                onPositioned(coordinates.boundsInRoot())
            }
            .then(
                if (isDragging) {
                    Modifier
                        .zIndex(10f)
                        .graphicsLayer {
                            translationX = dragOffset.x
                            translationY = dragOffset.y
                            scaleX = 1.05f
                            scaleY = 1.05f
                            shadowElevation = 8f
                        }
                } else {
                    Modifier.zIndex(1f)
                }
            )
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) RawAmber else if (isDragging) RawSurfaceVariant.copy(alpha = 0.9f) else RawSurfaceVariant)
            .border(
                width = if (isDragging) 2.dp else 1.5.dp,
                color = if (isDragging) RawAmber else if (isActive) RawAmber else Color.White.copy(alpha = if (isEmpty) 0.1f else 0.18f),
                shape = RoundedCornerShape(12.dp)
            )
            .pointerInput(preset.slot) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStart() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount)
                    },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragCancel
                )
            }
            .clickable(onClick = onTap)
            .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            if (!hasCustomName) {
                Text(
                    text = "SLOT ${preset.slot}",
                    color = if (isActive) Color.Black.copy(alpha = 0.65f) else RawAmber,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = if (isEmpty) "Empty" else preset.name,
                color = when {
                    isActive -> Color.Black
                    isEmpty -> DimText
                    else -> Color.White
                },
                fontSize = if (hasCustomName) 14.sp else 12.sp,
                fontWeight = if (isEmpty) FontWeight.Medium else FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(36.dp, 50.dp)
                .clickable(onClick = onMenu),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = "Preset options",
                tint = if (isActive) Color.Black else Color.White.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun PresetActionDialogs(
    action: PresetAction?,
    presets: List<QuickPreset>,
    lenses: List<CameraSensorInfo>,
    currentLimitsProvider: () -> Map<String, LensLimitItem>,
    onAction: (PresetAction?) -> Unit,
    onRename: (Int, String) -> Unit,
    onSave: (Int, String) -> Unit,
    onReset: () -> Unit
) {
    when (action) {
        null -> Unit
        is PresetAction.Menu -> {
            val preset = presets.find { it.slot == action.slot } ?: return
            val isEmpty = preset.limits.isEmpty()
            BottomSheetDialog(onDismiss = { onAction(null) }) {
                Text(
                    text = if (isEmpty) "Preset ${preset.slot} · Empty" else "Preset ${preset.slot} · ${preset.name}",
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "Tap a preset to load it. Nothing here is overwritten without a confirmation.",
                    color = DimText, fontSize = 10.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (!isEmpty) {
                    SheetAction(Icons.Default.Edit, "Rename", "Changes only the name, the limits stay") {
                        onAction(PresetAction.Rename(preset.slot))
                    }
                }
                SheetAction(
                    Icons.Default.Save,
                    "Save current limits here",
                    if (isEmpty) "Stores the limits of all lenses in this slot" else "Asks before overwriting “${preset.name}”"
                ) {
                    onAction(PresetAction.ConfirmSave(preset.slot))
                }
                SheetAction(Icons.Default.RestartAlt, "Reset all limits to clean Auto", "Asks for confirmation", danger = true) {
                    onAction(PresetAction.ConfirmReset)
                }
            }
        }
        is PresetAction.Rename -> {
            val preset = presets.find { it.slot == action.slot } ?: return
            var name by remember(action) { mutableStateOf(preset.name) }
            ConfirmDialog(
                title = "Rename preset ${preset.slot}",
                message = "Only the name changes. The stored limits stay as they are.",
                confirmLabel = "Rename",
                onConfirm = {
                    onRename(preset.slot, name)
                    onAction(null)
                },
                onDismiss = { onAction(null) }
            ) {
                AppTextField(value = name, onValueChange = { name = it.take(PRESET_NAME_MAX_LENGTH) }, placeholder = "Preset name (max $PRESET_NAME_MAX_LENGTH)")
            }
        }
        is PresetAction.ConfirmSave -> {
            val preset = presets.find { it.slot == action.slot } ?: return
            val isEmpty = preset.limits.isEmpty()
            var name by remember(action) { mutableStateOf(if (isEmpty) "" else preset.name) }
            val current = remember(action) { currentLimitsProvider() }
            ConfirmDialog(
                title = if (isEmpty) "Save to preset ${preset.slot}" else "Overwrite “${preset.name}”?",
                message = if (isEmpty) "The current limits of all lenses will be stored in this slot."
                else "The stored limits will be replaced by the current ones:",
                confirmLabel = if (isEmpty) "Save" else "Overwrite",
                danger = !isEmpty,
                onConfirm = {
                    onSave(preset.slot, name)
                    onAction(null)
                },
                onDismiss = { onAction(null) }
            ) {
                if (!isEmpty) {
                    LimitsDiff(lenses = lenses, old = preset.limits, new = current)
                    Spacer(modifier = Modifier.height(10.dp))
                }
                AppTextField(value = name, onValueChange = { name = it.take(PRESET_NAME_MAX_LENGTH) }, placeholder = "Preset name (e.g. Night, Street)")
            }
        }
        PresetAction.ConfirmReset -> ConfirmDialog(
            title = "Reset all limits?",
            message = "Max auto ISO and the anti-blur shutter limit of every lens go back to Auto (no limit). Saved presets and profiles are not changed.",
            confirmLabel = "Reset",
            danger = true,
            onConfirm = {
                onReset()
                onAction(null)
            },
            onDismiss = { onAction(null) }
        )
    }
}

private fun formatIsoLimit(iso: Int): String = if (iso <= 0) "Auto" else "ISO $iso"
private fun formatShutterLimit(ns: Long): String = if (ns <= 0L) "Auto" else CameraUtils.formatExposureSeconds(ns)

@Composable
private fun LimitsDiff(lenses: List<CameraSensorInfo>, old: Map<String, LensLimitItem>, new: Map<String, LensLimitItem>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(RawDarkBackground)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        lenses.forEach { lens ->
            val o = old[lens.uniqueKey] ?: LensLimitItem(lens.uniqueKey)
            val n = new[lens.uniqueKey] ?: LensLimitItem(lens.uniqueKey)
            val changed = o.maxAutoIso != n.maxAutoIso || o.antiBlurMinShutterNs != n.antiBlurMinShutterNs
            Row {
                Text(lens.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.width(52.dp))
                if (changed) {
                    Column {
                        Text("${formatIsoLimit(o.maxAutoIso)} · ${formatShutterLimit(o.antiBlurMinShutterNs)}", color = DimText, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("→ ${formatIsoLimit(n.maxAutoIso)} · ${formatShutterLimit(n.antiBlurMinShutterNs)}", color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                } else {
                    Text("no change", color = DimText, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

// =====================================================================
// Karty
// =====================================================================

@Composable
private fun LimitsTab(
    lenses: List<CameraSensorInfo>,
    selectedLens: CameraSensorInfo?,
    onSelectLens: (CameraSensorInfo) -> Unit,
    currentMaxIso: Int,
    currentAntiBlurShutterNs: Long,
    onSelectMaxIso: (Int) -> Unit,
    onSelectAntiBlurShutter: (Long) -> Unit,
    minIso: Int = 50,
    minExposureTimeNs: Long = 125_000L
) {
    ChipRow(
        items = lenses.filter { it.isVisible },
        isSelected = { it.uniqueKey == selectedLens?.uniqueKey },
        label = { it.label },
        onClick = onSelectLens,
        scrollable = true
    )

    Spacer(modifier = Modifier.height(8.dp))

    val isoSteps = remember(minIso) {
        CameraUtils.STANDARD_ISO_VALUES.filter { it >= minIso && it <= 3200 }
            .ifEmpty { listOf(minIso, 3200) }
    }
    val isAutoIso = currentMaxIso <= 0
    val isoIndex = if (isAutoIso) isoSteps.indexOf(1600).let { if (it < 0) 0 else it }
    else isoSteps.indexOfLast { it <= currentMaxIso }.let { if (it == -1) 0 else it }
    LimitSliderCard(
        title = "Max auto ISO",
        valueLabel = if (isAutoIso) "Auto" else "ISO $currentMaxIso",
        isAuto = isAutoIso,
        onToggleAuto = { if (isAutoIso) onSelectMaxIso(1600) else onSelectMaxIso(0) },
        value = isoIndex.toFloat(),
        steps = isoSteps.size,
        minLabel = "$minIso",
        maxLabel = "3200",
        onValueChange = { idx -> onSelectMaxIso(isoSteps[idx]) }
    )

    Spacer(modifier = Modifier.height(8.dp))

    val shutterSteps = remember(minExposureTimeNs) {
        CameraUtils.STANDARD_EXPOSURE_TIMES_NS.filter { it >= minExposureTimeNs && it <= 30_000_000_000L }
            .ifEmpty { listOf(minExposureTimeNs, 30_000_000_000L) }
    }
    val isAutoShutter = currentAntiBlurShutterNs <= 0L
    val shutterIndex = if (isAutoShutter) shutterSteps.indexOf(125_000_000L).let { if (it < 0) 0 else it }
    else shutterSteps.indexOfFirst { it >= currentAntiBlurShutterNs }.let { if (it == -1) 0 else it }
    LimitSliderCard(
        title = "Slowest shutter (anti-blur)",
        valueLabel = if (isAutoShutter) "Auto" else CameraUtils.formatExposureSeconds(currentAntiBlurShutterNs),
        isAuto = isAutoShutter,
        onToggleAuto = { if (isAutoShutter) onSelectAntiBlurShutter(125_000_000L) else onSelectAntiBlurShutter(0L) },
        value = shutterIndex.toFloat(),
        steps = shutterSteps.size,
        minLabel = CameraUtils.formatExposureSeconds(minExposureTimeNs),
        maxLabel = "30s",
        onValueChange = { idx -> onSelectAntiBlurShutter(shutterSteps[idx]) }
    )
}

/** Control haptics switch for all sliders in the settings. */
internal object SliderHaptics {
    var enabled = true
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThinCameraSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    stepHapticThreshold: Float = 0f,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(
        thumbColor = RawAmber,
        activeTrackColor = RawAmber,
        inactiveTrackColor = Color.White.copy(alpha = 0.15f)
    )
) {
    val haptic = LocalHapticFeedback.current
    var lastHapticBucket by remember { mutableFloatStateOf(value) }

    Slider(
        value = value,
        onValueChange = { newVal ->
            if (stepHapticThreshold > 0f) {
                val bucket = (newVal / stepHapticThreshold).roundToInt()
                val lastBucket = (lastHapticBucket / stepHapticThreshold).roundToInt()
                if (bucket != lastBucket) {
                    if (SliderHaptics.enabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    lastHapticBucket = newVal
                }
            } else if (steps > 0) {
                val stepSize = (valueRange.endInclusive - valueRange.start) / (steps + 1)
                val bucket = ((newVal - valueRange.start) / stepSize).roundToInt()
                val lastBucket = ((lastHapticBucket - valueRange.start) / stepSize).roundToInt()
                if (bucket != lastBucket) {
                    if (SliderHaptics.enabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    lastHapticBucket = newVal
                }
            }
            onValueChange(newVal)
        },
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        track = { sliderState ->
            SliderDefaults.Track(
                sliderState = sliderState,
                modifier = Modifier.height(4.dp),
                colors = colors,
                drawStopIndicator = null
            )
        },
        thumb = {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(colors.thumbColor)
                    .border(2.dp, RawSurfaceDark, CircleShape)
            )
        },
        modifier = modifier.height(30.dp)
    )
}

@Composable
private fun LimitSliderCard(
    title: String,
    valueLabel: String,
    isAuto: Boolean,
    onToggleAuto: () -> Unit,
    value: Float,
    steps: Int,
    minLabel: String,
    maxLabel: String,
    onValueChange: (Int) -> Unit
) {
    SettingsCard(verticalPadding = 10.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                valueLabel,
                color = if (isAuto) DimText else RawAmber,
                fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
            )
        }
        ThinCameraSlider(
            value = value,
            onValueChange = { onValueChange(it.roundToInt().coerceIn(0, steps - 1)) },
            valueRange = 0f..(steps - 1).toFloat(),
            steps = (steps - 2).coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = if (isAuto) Color.Gray else RawAmber,
                activeTrackColor = if (isAuto) Color.Gray.copy(alpha = 0.4f) else RawAmber,
                inactiveTrackColor = Color.White.copy(alpha = 0.15f)
            ),
            modifier = Modifier.fillMaxWidth().height(28.dp).alpha(if (isAuto) 0.45f else 1f)
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(minLabel, color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (isAuto) "AUTO ● (Reset)" else "AUTO ○ (Reset)",
                color = if (isAuto) RawAmber else DimText,
                fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleAuto)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(maxLabel, color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

class ProfileIo(
    val exportLimitsProfile: (String) -> String? = { null },
    val exportBackup: () -> String = { "" },
    val parseImport: (String) -> ImportedFile = { ImportedFile.Invalid("Not available") },
    val addImportedLimitsProfile: (LimitsProfile, String) -> Unit = { _, _ -> },
    val restoreBackup: (ImportedFile.BackupFile) -> String = { "Backup restored." }
)

private sealed interface ProfileAction {
    data class NameTaken(val name: String) : ProfileAction
    data class Edit(val profile: LimitsProfile) : ProfileAction
    data class LimitsMenu(val profile: LimitsProfile) : ProfileAction
    data class ConfirmDelete(val name: String) : ProfileAction
    data class ConfirmOverwrite(val name: String) : ProfileAction
    data class ImportLimits(val profile: LimitsProfile) : ProfileAction
    data class ConfirmRestore(val backup: ImportedFile.BackupFile) : ProfileAction
    data class Message(val title: String, val text: String) : ProfileAction
}

private fun fileStamp(): String = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
private fun safeFileName(name: String): String = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "profile" }

@Composable
private fun ProfilesTab(
    savedProfiles: List<LimitsProfile>,
    activeProfileName: String?,
    lenses: List<CameraSensorInfo>,
    onSaveProfile: (String) -> Unit,
    onLoadProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onUpdateProfile: (String, String, Map<String, LensLimitItem>) -> Boolean,
    profileNameExists: (String) -> Boolean,
    nextFreeProfileName: (String) -> String,
    io: ProfileIo,
    part: ProfilesPart
) {
    val context = LocalContext.current
    var profileNameInput by remember { mutableStateOf("") }
    var action by remember { mutableStateOf<ProfileAction?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var pendingExport by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = pendingExport
        pendingExport = null
        if (uri != null && text != null) {
            statusText = try {
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                "Saved to file."
            } catch (e: Exception) {
                "Export failed: ${e.message}"
            }
        }
    }
    fun export(fileName: String, text: String?) {
        if (text == null) return
        pendingExport = text
        exportLauncher.launch(fileName)
    }

    fun share(fileName: String, text: String?) {
        if (text == null) return
        try {
            val dir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
            val file = java.io.File(dir, fileName)
            file.writeText(text, Charsets.UTF_8)
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Share $fileName"))
        } catch (e: Exception) {
            statusText = "Sharing failed: ${e.message}"
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: Exception) {
            null
        }
        if (text == null) {
            action = ProfileAction.Message("Import failed", "The file can't be opened.")
            return@rememberLauncherForActivityResult
        }
        when (val parsed = io.parseImport(text)) {
            is ImportedFile.LimitsProfileFile -> {
                if (profileNameExists(parsed.profile.name)) action = ProfileAction.ImportLimits(parsed.profile)
                else {
                    io.addImportedLimitsProfile(parsed.profile, parsed.profile.name)
                    statusText = "Imported limit profile “${parsed.profile.name}”."
                }
            }
            is ImportedFile.BackupFile -> action = ProfileAction.ConfirmRestore(parsed)
            is ImportedFile.Invalid -> action = ProfileAction.Message("Import failed", parsed.reason)
        }
    }

    fun trySaveLimits() {
        val name = profileNameInput.trim().ifEmpty { "Profile ${SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())}" }
        if (profileNameExists(name)) action = ProfileAction.NameTaken(name)
        else {
            onSaveProfile(name)
            profileNameInput = ""
        }
    }

    if (part == ProfilesPart.LIST) {
        Spacer(modifier = Modifier.height(6.dp))
        SaveNameRow(value = profileNameInput, onValueChange = { profileNameInput = it }, placeholder = "New limit profile name", onSave = { trySaveLimits() })
        Spacer(modifier = Modifier.height(6.dp))
        if (savedProfiles.isEmpty()) Text("No limit profiles yet.", color = DimText, fontSize = 11.sp)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            savedProfiles.forEach { profile ->
                ProfileRow(
                    name = profile.name,
                    timestamp = profile.timestamp,
                    isActive = profile.name == activeProfileName,
                    onLoad = { onLoadProfile(profile.name) },
                    onMenu = { action = ProfileAction.LimitsMenu(profile) }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        SettingsButton(
            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            colors = ButtonDefaults.buttonColors(containerColor = RawDarkBackground),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.FileOpen, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Import file", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        statusText?.let {
            Spacer(modifier = Modifier.height(6.dp))
            Text(it, color = RawAmber, fontSize = 11.sp)
        }
    } else {
        SettingsCard(verticalPadding = 10.dp) {
            Spacer(modifier = Modifier.height(8.dp))
            // Three equal buttons, saving a backup is amber
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                SettingsButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    colors = ButtonDefaults.buttonColors(containerColor = RawDarkBackground),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                SettingsButton(
                    onClick = { export("dngcamera-backup-${fileStamp()}.json", io.exportBackup()) },
                    colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Back up", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                SettingsButton(
                    onClick = { share("dngcamera-backup-${fileStamp()}.json", io.exportBackup()) },
                    colors = ButtonDefaults.buttonColors(containerColor = RawDarkBackground),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            statusText?.let {
                Spacer(modifier = Modifier.height(6.dp))
                Text(it, color = RawAmber, fontSize = 11.sp)
            }
        }
    }

    when (val a = action) {
        null -> Unit
        is ProfileAction.NameTaken -> {
            val newName = remember(a) { nextFreeProfileName(a.name) }
            ConfirmDialog(
                title = "“${a.name}” already exists",
                message = "Overwrite the saved profile with the current limits, or keep it and save a new one as “$newName”?",
                confirmLabel = "Overwrite",
                danger = true,
                onConfirm = { onSaveProfile(a.name); profileNameInput = ""; action = null },
                onDismiss = { action = null },
                secondaryLabel = "Save as new",
                onSecondary = { onSaveProfile(newName); profileNameInput = ""; action = null }
            )
        }
        is ProfileAction.LimitsMenu -> BottomSheetDialog(onDismiss = { action = null }) {
            Text(a.profile.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Limit profile", color = DimText, fontSize = 10.sp)
            Spacer(modifier = Modifier.height(6.dp))
            SheetAction(Icons.Default.Save, "Save current limits here", "Overwrite this profile with the limits now set") {
                action = ProfileAction.ConfirmOverwrite(a.profile.name)
            }
            SheetAction(Icons.Default.Edit, "Edit", "Name and limits of every lens") { action = ProfileAction.Edit(a.profile) }
            SheetAction(Icons.Default.Share, "Share", "Send as a .json file (mail, Drive, chat…)") {
                action = null
                share("dngcamera-limits-${safeFileName(a.profile.name)}.json", io.exportLimitsProfile(a.profile.name))
            }
            SheetAction(Icons.Default.Save, "Export to file", "Save as a .json file on this phone") {
                action = null
                export("dngcamera-limits-${safeFileName(a.profile.name)}.json", io.exportLimitsProfile(a.profile.name))
            }
            SheetAction(Icons.Default.Delete, "Delete", "Asks for confirmation", danger = true) { action = ProfileAction.ConfirmDelete(a.profile.name) }
        }
        is ProfileAction.ConfirmDelete -> ConfirmDialog(
            title = "Delete “${a.name}”?",
            message = "The profile is removed. Current limits and presets are not changed.",
            confirmLabel = "Delete",
            danger = true,
            onConfirm = { onDeleteProfile(a.name); action = null },
            onDismiss = { action = null }
        )
        is ProfileAction.ConfirmOverwrite -> ConfirmDialog(
            title = "Overwrite “${a.name}”?",
            message = "The profile gets the limits now set for every lens and becomes the loaded one.",
            confirmLabel = "Overwrite",
            danger = true,
            onConfirm = { onSaveProfile(a.name); statusText = "Saved to “${a.name}”."; action = null },
            onDismiss = { action = null }
        )
        is ProfileAction.Edit -> ProfileEditorDialog(
            profile = a.profile,
            lenses = lenses,
            isLoaded = a.profile.name == activeProfileName,
            onSave = { newName, limits -> onUpdateProfile(a.profile.name, newName, limits) },
            onClose = { action = null }
        )
        is ProfileAction.ImportLimits -> {
            val newName = remember(a) { nextFreeProfileName(a.profile.name) }
            ConfirmDialog(
                title = "“${a.profile.name}” already exists",
                message = "Replace your limit profile with the one from the file, or import it as “$newName”?",
                confirmLabel = "Replace",
                danger = true,
                onConfirm = { io.addImportedLimitsProfile(a.profile, a.profile.name); statusText = "Imported limit profile “${a.profile.name}”."; action = null },
                onDismiss = { action = null },
                secondaryLabel = "Import as new",
                onSecondary = { io.addImportedLimitsProfile(a.profile, newName); statusText = "Imported limit profile “$newName”."; action = null }
            )
        }
        is ProfileAction.ConfirmRestore -> {
            val created = if (a.backup.created > 0) SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US).format(Date(a.backup.created)) else "unknown date"
            val otherPhone = a.backup.device != null && !a.backup.device.equals(SettingsBackup.currentDevice, ignoreCase = true)
            ConfirmDialog(
                title = "Restore full backup?",
                message = "Backup from $created with ${a.backup.limitsProfiles.size} limit profiles" +
                    (a.backup.device?.let { " ($it)" } ?: "") + ". " +
                    (if (otherPhone) "It comes from another phone model, so lens calibrations will not be restored. " else "") +
                    "It replaces ALL current settings, presets and profiles. Export a backup of the current state first if you may need it.",
                confirmLabel = "Restore",
                danger = true,
                onConfirm = { statusText = io.restoreBackup(a.backup); action = null },
                onDismiss = { action = null }
            )
        }
        is ProfileAction.Message -> ConfirmDialog(
            title = a.title,
            message = a.text,
            confirmLabel = "OK",
            onConfirm = { action = null },
            onDismiss = { action = null }
        )
    }
}

@Composable
private fun SaveNameRow(value: String, onValueChange: (String) -> Unit, placeholder: String, onSave: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AppTextField(value = value, onValueChange = onValueChange, placeholder = placeholder, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(8.dp))
        SettingsButton(
            onClick = onSave,
            colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
            shape = RoundedCornerShape(8.dp)
        ) {
            Icon(Icons.Default.Save, contentDescription = "Save", tint = Color.Black, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Save", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ProfileRow(name: String, timestamp: Long, isActive: Boolean, onLoad: () -> Unit, onMenu: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RawSurfaceVariant)
            .border(if (isActive) 1.5.dp else 0.dp, if (isActive) RawAmber else Color.Transparent, RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val dateStr = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US).format(Date(timestamp))
            Text(dateStr, color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
        }
        SettingsButton(
            onClick = onLoad,
            colors = ButtonDefaults.buttonColors(containerColor = if (isActive) RawDarkBackground else RawAmber),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(if (isActive) "Loaded" else "Load", color = if (isActive) RawAmber else Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = onMenu, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Default.MoreVert, contentDescription = "Profile options", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ProfileEditorDialog(
    profile: LimitsProfile,
    lenses: List<CameraSensorInfo>,
    isLoaded: Boolean,
    onSave: (String, Map<String, LensLimitItem>) -> Boolean,
    onClose: () -> Unit
) {
    var name by remember(profile) { mutableStateOf(profile.name) }
    var limits by remember(profile) {
        mutableStateOf(lenses.associate { lens ->
            lens.uniqueKey to (profile.limits[lens.uniqueKey] ?: LensLimitItem(lens.uniqueKey))
        })
    }
    var nameError by remember { mutableStateOf<String?>(null) }

    val isoSteps = CameraUtils.STANDARD_ISO_VALUES.filter { it <= 3200 }
    val shutterSteps = CameraUtils.STANDARD_EXPOSURE_TIMES_NS

    AppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = RawSurfaceDark,
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 720.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Edit profile", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                if (isLoaded) {
                    Text("This profile is loaded – saved changes apply right away.", color = RawAmber, fontSize = 10.sp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(value = name, onValueChange = { name = it; nameError = null }, placeholder = "Profile name")
                nameError?.let { Text(it, color = DangerText, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)) }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    lenses.forEach { lens ->
                        val item = limits[lens.uniqueKey] ?: LensLimitItem(lens.uniqueKey)
                        fun update(newItem: LensLimitItem) { limits = limits + (lens.uniqueKey to newItem) }

                        SectionHeader("${lens.label.uppercase()} LENS")
                        val isAutoIso = item.maxAutoIso <= 0
                        val isoIndex = if (isAutoIso) isoSteps.indexOf(1600).let { if (it < 0) 0 else it }
                        else isoSteps.indexOfLast { it <= item.maxAutoIso }.let { if (it == -1) 0 else it }
                        LimitSliderCard(
                            title = "Max auto ISO",
                            valueLabel = formatIsoLimit(item.maxAutoIso),
                            isAuto = isAutoIso,
                            onToggleAuto = { update(item.copy(maxAutoIso = if (isAutoIso) 1600 else 0)) },
                            value = isoIndex.toFloat(),
                            steps = isoSteps.size,
                            minLabel = "50",
                            maxLabel = "3200",
                            onValueChange = { idx -> update(item.copy(maxAutoIso = isoSteps[idx])) }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val isAutoShutter = item.antiBlurMinShutterNs <= 0L
                        val shutterIndex = if (isAutoShutter) shutterSteps.indexOf(125_000_000L).let { if (it < 0) 0 else it }
                        else shutterSteps.indexOfFirst { it >= item.antiBlurMinShutterNs }.let { if (it == -1) 0 else it }
                        LimitSliderCard(
                            title = "Slowest shutter",
                            valueLabel = formatShutterLimit(item.antiBlurMinShutterNs),
                            isAuto = isAutoShutter,
                            onToggleAuto = { update(item.copy(antiBlurMinShutterNs = if (isAutoShutter) 125_000_000L else 0L)) },
                            value = shutterIndex.toFloat(),
                            steps = shutterSteps.size,
                            minLabel = "1/8k",
                            maxLabel = "30s",
                            onValueChange = { idx -> update(item.copy(antiBlurMinShutterNs = shutterSteps[idx])) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    SettingsButton(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(containerColor = RawSurfaceVariant),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Cancel", color = Color.White, fontSize = 12.sp) }
                    Spacer(modifier = Modifier.width(8.dp))
                    SettingsButton(
                        onClick = {
                            if (name.isBlank()) {
                                nameError = "The name can't be empty."
                            } else if (onSave(name.trim(), limits)) {
                                onClose()
                            } else {
                                nameError = "Another profile is already called “${name.trim()}”."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Save changes", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
@Composable
private fun ModesTab(
    sections: OpenSection,
    timelapseIntervalSeconds: Int,
    timelapseDurationMinutes: Int,
    storageAvailableFormatted: String,
    onChangeTimelapseInterval: (Int) -> Unit,
    onChangeTimelapseDuration: (Int) -> Unit,
    timerDurationSeconds: Int,
    onChangeTimerDuration: (Int) -> Unit,
    isTimerBeepEnabled: Boolean,
    onToggleTimerBeep: (Boolean) -> Unit,
    isTimerFlashBlinkEnabled: Boolean,
    onToggleTimerFlashBlink: (Boolean) -> Unit,
    bracketingEvStep: Float,
    onChangeBracketingEvStep: (Float) -> Unit,
    focusBracketStepMultiplier: Float,
    onChangeFocusBracketStep: (Float) -> Unit,
    currentFocusStepProvider: () -> Float,
    lensLabel: String,
    burstCount: Int,
    onChangeBurstCount: (Int) -> Unit,
    isModeNameOverlayEnabled: Boolean,
    onToggleModeNameOverlay: (Boolean) -> Unit
) {
    var timerInput by remember(timerDurationSeconds) { mutableStateOf(timerDurationSeconds.toString()) }

    SettingsCard {
        SwitchRow("Show mode name", "Briefly shows the shutter mode in the viewfinder when you switch it", isModeNameOverlayEnabled, onToggleModeNameOverlay, divider = false)
    }
    Spacer(modifier = Modifier.height(4.dp))

    ExpandableSection(sections, "timer", "Self-timer", "${timerDurationSeconds}s", help = HelpTexts.TIMER) {
        Spacer(modifier = Modifier.height(6.dp))
        SettingsCard(verticalPadding = 10.dp) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Countdown", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    text = "RESET (1s)",
                    color = if (timerDurationSeconds != 1) RawAmber else DimText,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            onChangeTimerDuration(1)
                            timerInput = "1"
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                OutlinedTextField(
                    value = timerInput,
                    onValueChange = { newVal ->
                        timerInput = newVal.filter { it.isDigit() }.take(2)
                        val num = timerInput.toIntOrNull()
                        if (num != null && num in 1..60) onChangeTimerDuration(num)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = appTextFieldColors(),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.width(72.dp).heightIn(min = 52.dp)
                )
            }
            ThinCameraSlider(
                value = timerDurationSeconds.toFloat(),
                onValueChange = { floatVal ->
                    val sec = floatVal.roundToInt().coerceIn(1, 60)
                    onChangeTimerDuration(sec)
                    timerInput = sec.toString()
                },
                valueRange = 1f..60f,
                steps = 58,
                modifier = Modifier.fillMaxWidth().height(28.dp)
            )
            SwitchRow("Countdown beeps", "Audio beep every second", isTimerBeepEnabled, onToggleTimerBeep)
            SwitchRow("Torch blinks with beeps", "LED flashes along with the countdown", isTimerFlashBlinkEnabled, onToggleTimerFlashBlink, divider = false)
        }
    }

    ExpandableSection(sections, "burst", "Burst", "$burstCount shots") {
        SettingsCard(verticalPadding = 10.dp) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Shots", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    text = "RESET (3)",
                    color = if (burstCount != 3) RawAmber else DimText,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onChangeBurstCount(3) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("${burstCount} shots", color = RawAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Spacer(modifier = Modifier.height(8.dp))
            ChipRow(
                items = listOf(2, 3, 4, 5),
                isSelected = { burstCount == it },
                label = { "$it shots" },
                onClick = onChangeBurstCount,
                spread = true
            )
        }
    }

    ExpandableSection(sections, "aeb", "Exposure bracketing (AEB)", "±$bracketingEvStep EV") {
        SettingsCard(verticalPadding = 10.dp) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Step between 3 shots", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                Text(
                    text = "RESET (±1.0)",
                    color = if (abs(bracketingEvStep - 1.0f) > 0.05f) RawAmber else DimText,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onChangeBracketingEvStep(1.0f) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            ChipRow(
                items = listOf(0.3f, 0.7f, 1.0f, 1.5f, 2.0f, 3.0f),
                isSelected = { abs(bracketingEvStep - it) < 0.05f },
                label = { "±$it" },
                onClick = onChangeBracketingEvStep,
                spread = true
            )
        }
    }

    ExpandableSection(sections, "focus", "Focus bracketing", String.format(Locale.US, "%.1f×", focusBracketStepMultiplier)) {
        SettingsCard(verticalPadding = 10.dp) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Step size multiplier", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    val stepNow = currentFocusStepProvider()
                    Text(
                        String.format(Locale.US, "%s: ±%.2f dpt per shot", lensLabel, stepNow),
                        color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
                    )
                }
                Text(
                    text = "RESET (1.0×)",
                    color = if (abs(focusBracketStepMultiplier - 1.0f) > 0.05f) RawAmber else DimText,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onChangeFocusBracketStep(1.0f) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            ThinCameraSlider(
                value = focusBracketStepMultiplier,
                onValueChange = { onChangeFocusBracketStep(it) },
                valueRange = 0.2f..2.5f,
                stepHapticThreshold = 0.1f,
                modifier = Modifier.fillMaxWidth().height(28.dp)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("0.2× (Fine)", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Spacer(modifier = Modifier.weight(1f))
                Text("1.0× (Normal)", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Spacer(modifier = Modifier.weight(1f))
                Text("2.5× (Wide)", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }

    ExpandableSection(
        sections, "timelapse", "Timelapse",
        "${formatIntervalLabel(timelapseIntervalSeconds)} · ${if (timelapseDurationMinutes == 0) "∞" else "$timelapseDurationMinutes min"}",
        help = HelpTexts.TIMELAPSE
    ) {
        SettingsCard(verticalPadding = 10.dp) {
            Text("Free storage", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(storageAvailableFormatted.ifEmpty { "Calculating…" }, color = RawAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        val intervalSteps = listOf(
            1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
            12, 15, 20, 25, 30, 45, 60,
            90, 120, 180, 240, 300, 420, 600
        )
        val curIntervalIndex = intervalSteps.indexOf(timelapseIntervalSeconds).let {
            if (it < 0) {
                val idx = intervalSteps.indexOfFirst { step -> step >= timelapseIntervalSeconds }
                if (idx < 0) intervalSteps.lastIndex else idx
            } else it
        }
        StepSliderCard(
            title = "Interval between shots",
            valueLabel = formatIntervalLabel(timelapseIntervalSeconds),
            index = curIntervalIndex,
            stepCount = intervalSteps.size,
            minLabel = "1s",
            maxLabel = "10 min",
            resetLabel = "RESET (3s)",
            onReset = { onChangeTimelapseInterval(3) },
            onIndexChange = { onChangeTimelapseInterval(intervalSteps[it]) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        // Starts at 1 minute on the left and ends at ∞ (0) on the right
        val durationSteps = listOf(1, 2, 5, 10, 15, 30, 45, 60, 90, 120, 180, 240, 0)
        val curDurationIndex = durationSteps.indexOf(timelapseDurationMinutes).let {
            if (it < 0) durationSteps.lastIndex else it
        }
        StepSliderCard(
            title = "Maximum duration",
            valueLabel = if (timelapseDurationMinutes == 0) "∞ (until stopped)" else "${timelapseDurationMinutes} min",
            index = curDurationIndex,
            stepCount = durationSteps.size,
            minLabel = "1 min",
            maxLabel = "∞",
            resetLabel = "RESET (∞)",
            onReset = { onChangeTimelapseDuration(0) },
            onIndexChange = { onChangeTimelapseDuration(durationSteps[it]) }
        )
    }
}

private fun formatIdleLabel(sec: Int): String =
    if (sec % 60 == 0) "${sec / 60} min" else "${sec / 60} min ${sec % 60} s"

private fun formatIntervalLabel(sec: Int): String {
    return when {
        sec < 60 -> "${sec}s"
        sec % 60 == 0 -> "${sec / 60} min"
        else -> "${sec / 60}m ${sec % 60}s"
    }
}

@Composable
private fun StepSliderCard(
    title: String,
    valueLabel: String,
    index: Int,
    stepCount: Int,
    minLabel: String,
    maxLabel: String,
    resetLabel: String? = null,
    onReset: (() -> Unit)? = null,
    help: String? = null,
    onIndexChange: (Int) -> Unit
) {
    SettingsCard(verticalPadding = 10.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                if (help != null) HelpHint(title, help)
            }
            if (resetLabel != null && onReset != null) {
                Text(
                    text = resetLabel,
                    color = DimText,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onReset)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(valueLabel, color = RawAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
        ThinCameraSlider(
            value = index.toFloat(),
            onValueChange = { onIndexChange(it.roundToInt().coerceIn(0, stepCount - 1)) },
            valueRange = 0f..(stepCount - 1).toFloat(),
            steps = (stepCount - 2).coerceAtLeast(0),
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(minLabel, color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Spacer(modifier = Modifier.weight(1f))
            Text(maxLabel, color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun ColumnScope.GeneralTab(
    sections: OpenSection,
    isControlHapticsEnabled: Boolean,
    onToggleControlHaptics: (Boolean) -> Unit,
    isFocusRingHapticsEnabled: Boolean,
    onToggleFocusRingHaptics: (Boolean) -> Unit,
    isShutterSoundEnabled: Boolean,
    onToggleShutterSound: (Boolean) -> Unit,
    isShutterFlashScreenEnabled: Boolean,
    onToggleShutterFlashScreen: (Boolean) -> Unit,
    isUnderExposureShortcutEnabled: Boolean,
    onToggleUnderExposureShortcut: (Boolean) -> Unit,
    underExposureEvThreshold: Float,
    onChangeUnderExposureEvThreshold: (Float) -> Unit,
    underExposureDelaySeconds: Int,
    onChangeUnderExposureDelaySeconds: (Int) -> Unit,
    isShadingModeOff: Boolean = true,
    onToggleShadingModeOff: (Boolean) -> Unit = {},
    viewfinderMinBrightness: Float = 0f,
    onChangeViewfinderMinBrightness: (Float) -> Unit = {},
    idleSleepSeconds: Int = 120,
    onChangeIdleSleepSeconds: (Int) -> Unit = {},
    fontSizeStep: Int = 0,
    onChangeFontSizeStep: (Int) -> Unit = {},
    screenRotation: Int = 0,
    onChangeScreenRotation: (Int) -> Unit = {},
    lenses: List<CameraSensorInfo> = emptyList(),
    shakeWarning: ShakeWarningSettings = ShakeWarningSettings(),
    onChangeShakeWarning: (ShakeWarningSettings) -> Unit = {},
    exposureDisplay: ExposureDisplaySettings = ExposureDisplaySettings(),
    onChangeExposureDisplay: (ExposureDisplaySettings) -> Unit = {},
    isViewfinderBrightnessLocked: Boolean = true,
    onToggleViewfinderBrightnessLock: (Boolean) -> Unit = {},
    underExposureAutoIso: Int = 400,
    onChangeUnderExposureAutoIso: (Int) -> Unit = {},
    backupContent: @Composable () -> Unit = {}
) {
    val context = LocalContext.current

    SectionHeader("SCREEN", first = true)
    SettingsCard {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isViewfinderBrightnessLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = if (isViewfinderBrightnessLocked) "Brightness fixed" else "Brightness minimum only",
                    tint = RawAmber,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleViewfinderBrightnessLock(!isViewfinderBrightnessLocked) }
                        .padding(6.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text("Min screen brightness", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false))
                    HelpHint("Screen brightness", HelpTexts.BRIGHTNESS)
                }
                val label = if (viewfinderMinBrightness <= 0f) "Off (Auto)" else "${(viewfinderMinBrightness * 100).toInt()}%"
                Text(label, color = RawAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Spacer(modifier = Modifier.height(6.dp))
            ThinCameraSlider(
                value = viewfinderMinBrightness,
                onValueChange = { onChangeViewfinderMinBrightness(it) },
                valueRange = 0f..1f,
                stepHapticThreshold = 0.05f,
                modifier = Modifier.fillMaxWidth().height(28.dp)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("Off", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Spacer(modifier = Modifier.weight(1f))
                Text("100%", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
            Text(
                text = if (isViewfinderBrightnessLocked) "Locked" else "Minimum in the dark only",
                color = DimText, fontSize = 10.sp, lineHeight = 14.sp
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    val idleSteps = (60..300 step 30).toList()
    StepSliderCard(
        title = "Dim and sleep after",
        valueLabel = formatIdleLabel(idleSleepSeconds),
        index = idleSteps.indexOfFirst { it >= idleSleepSeconds }.let { if (it < 0) idleSteps.lastIndex else it },
        stepCount = idleSteps.size,
        minLabel = "1 min",
        maxLabel = "5 min",
        help = HelpTexts.IDLE,
        onIndexChange = { onChangeIdleSleepSeconds(idleSteps[it]) }
    )

    Spacer(modifier = Modifier.height(8.dp))
    SettingsCard(verticalPadding = 10.dp) {
        Text("Text size", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(8.dp))
        ChipRow(
            items = FONT_SIZE_SCALES.indices.toList(),
            isSelected = { it == fontSizeStep },
            label = { listOf("Normal", "Large")[it] },
            onClick = onChangeFontSizeStep,
            spread = true
        )
        Spacer(modifier = Modifier.height(6.dp))
    }

    Spacer(modifier = Modifier.height(8.dp))
    SettingsCard(verticalPadding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Screen rotation", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            HelpHint("Screen rotation", HelpTexts.SCREEN_ROTATION)
        }
        Spacer(modifier = Modifier.height(8.dp))
        ChipRow(
            items = listOf(0, 1, 2),
            isSelected = { it == screenRotation },
            label = { listOf("Auto", "Portrait", "Landscape")[it] },
            onClick = onChangeScreenRotation,
            spread = true
        )
        Spacer(modifier = Modifier.height(6.dp))
    }

    Spacer(modifier = Modifier.height(4.dp))
    val feedbackOn = listOf(isControlHapticsEnabled, isFocusRingHapticsEnabled, isShutterSoundEnabled, isShutterFlashScreenEnabled).count { it }
    ExpandableSection(sections, "feedback", "Sound and haptics", "$feedbackOn of 4 on") {
        SettingsCard {
            SwitchRow("Control haptics", "Vibration when you move a slider or press a button", isControlHapticsEnabled, onToggleControlHaptics)
            SwitchRow("Focus ring haptics", "Soft tick at the 1:1 focus ring limits", isFocusRingHapticsEnabled, onToggleFocusRingHaptics)
            SwitchRow("Shutter sound", "Click sound when the photo is taken", isShutterSoundEnabled, onToggleShutterSound)
            SwitchRow("Screen flash", "The screen blinks dark when a photo is taken", isShutterFlashScreenEnabled, onToggleShutterFlashScreen, divider = false)
        }
    }

    ExpandableSection(sections, "lowlight", "Low-light shortcut", if (isUnderExposureShortcutEnabled) "On" else "Off", help = HelpTexts.LOW_LIGHT) {
        SettingsCard {
            SwitchRow(
                title = "Low-light camera shortcut",
                subtitle = "Button to another camera app in the dark",
                checked = isUnderExposureShortcutEnabled,
                onCheckedChange = onToggleUnderExposureShortcut,
                divider = isUnderExposureShortcutEnabled
            )
            if (isUnderExposureShortcutEnabled) {
                Column(modifier = Modifier.padding(vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show below", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(String.format(Locale.US, "%.1f EV", underExposureEvThreshold), color = RawAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ChipRow(
                        items = listOf(-2.0f, -2.5f, -3.0f, -3.5f, -4.0f),
                        isSelected = { abs(underExposureEvThreshold - it) < 0.1f },
                        label = { String.format(Locale.US, "%.1f", it) },
                        onClick = onChangeUnderExposureEvThreshold,
                        spread = true
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show in full Auto from", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("ISO $underExposureAutoIso", color = RawAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ChipRow(
                        items = listOf(100, 200, 400, 800, 1600, 3200),
                        isSelected = { underExposureAutoIso == it },
                        label = { "$it" },
                        onClick = onChangeUnderExposureAutoIso,
                        spread = true
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show after", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("${underExposureDelaySeconds}s", color = RawAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ChipRow(
                        items = listOf(1, 2, 3, 4, 5),
                        isSelected = { underExposureDelaySeconds == it },
                        label = { "${it}s" },
                        onClick = onChangeUnderExposureDelaySeconds,
                        spread = true
                    )
                }
            }
        }
    }

    ShakeWarningSection(sections, lenses, shakeWarning, onChangeShakeWarning)

    ExposureDisplaySection(sections, exposureDisplay, onChangeExposureDisplay)

    ExpandableSection(sections, "backup", "Backup", help = HelpTexts.BACKUP) {
        backupContent()
    }

    // The switch is positive (on = the phone corrects), to avoid a double negative "turn off disabling"
    ExpandableSection(sections, "experimental", "Vignetting", if (isShadingModeOff) "Off" else "On", help = HelpTexts.VIGNETTING) {
        SettingsCard {
            SwitchRow(
                title = "Vignetting correction",
                subtitle = null,
                checked = !isShadingModeOff,
                onCheckedChange = { onToggleShadingModeOff(!it) },
                divider = false
            )
        }
    }

    ExpandableSection(sections, "help", "Help") {
        HelpTab()
    }

    ExpandableSection(sections, "logs", "Logs") {
        LogsTab()
    }

    Spacer(modifier = Modifier.height(16.dp))
    AppInfoFooter(modifier = Modifier.align(Alignment.CenterHorizontally))
}

/** Version, author and contact, as in the menu footer of BaristaFlow and ETFINSiM. */
@Composable
private fun AppInfoFooter(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val (version, installed) = remember {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            AppInfo.displayVersion(info.versionName.orEmpty()) to
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(info.lastUpdateTime))
        } catch (_: Exception) {
            "" to ""
        }
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("${AppInfo.NAME} · version $version", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
        Text("© ${AppInfo.YEAR} ${AppInfo.AUTHOR}", color = DimText, fontSize = 11.sp)
        Text("Open source · ${AppInfo.LICENSE} license", color = DimText, fontSize = 10.sp)
        val email = AppInfo.email
        Text(
            text = email,
            color = RawAmber,
            fontSize = 11.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                    try {
                        val mail = Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:$email")).apply {
                            putExtra(Intent.EXTRA_SUBJECT, "${AppInfo.NAME} $version")
                        }
                        context.startActivity(mail)
                    } catch (_: Exception) {}
                }
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
        if (installed.isNotEmpty()) Text("installed $installed", color = DimText, fontSize = 10.sp)
    }
}

@Composable
private fun ExposureOffsetCard(exposureCalibrationEv: Float, onChangeExposureCalibrationEv: (Float) -> Unit) {
    SettingsCard(verticalPadding = 10.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto exposure offset", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = String.format(Locale.US, "%+.1f EV", exposureCalibrationEv),
                    color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = "RESET (0.0)",
                color = if (abs(exposureCalibrationEv) > 0.05f) RawAmber else DimText,
                fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onChangeExposureCalibrationEv(0f) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        val evSteps = listOf(-2.0f, -1.7f, -1.4f, -1.1f, -0.8f, -0.5f, -0.2f, 0.0f, 0.3f, 0.6f, 0.9f, 1.2f, 1.5f, 1.8f, 2.0f)
        val evIndex = evSteps.indexOfFirst { abs(it - exposureCalibrationEv) < 0.15f }.let { if (it < 0) 7 else it }
        ThinCameraSlider(
            value = evIndex.toFloat(),
            onValueChange = { onChangeExposureCalibrationEv(evSteps[it.roundToInt().coerceIn(0, evSteps.lastIndex)]) },
            valueRange = 0f..evSteps.lastIndex.toFloat(),
            steps = evSteps.size - 2,
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("-2.0 EV", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Spacer(modifier = Modifier.weight(1f))
            Text("0.0 (Default)", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Spacer(modifier = Modifier.weight(1f))
            Text("+2.0 EV", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun HelpTab() {
    GuideCard(
        icon = Icons.Default.Settings,
        title = "Settings in detail",
        summary = HelpTexts.ALL.joinToString("\n\n") { (title, text) -> "$title: $text" }
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.CameraAlt,
        title = "What DNG Camera does",
        summary = "Saves single-frame RAW photos (.dng) from the sensor, without the phone's multi-frame processing, noise reduction and sharpening. Photos are in DCIM/DNG Camera.\n\nA DNG has no fixed look. Colors and contrast depend on the app that opens it, so the same photo can look different in Lightroom and in your gallery."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Lock,
        title = "Focus and exposure",
        summary = "• Tap the viewfinder: focuses on that spot and stays there. Exposure is measured there too, unless it is locked or set by hand.\n• Long-press the viewfinder: focuses on that spot and locks focus, exposure and white balance.\n• AUTO: clears all locks and manual values and returns to continuous autofocus.\n\nRing colors, the same for the focus ring and the 1:1 loupe: white = autofocus is searching, green = in focus, amber = locked by a long press or focused by hand with the ring, red = focus failed or the ring is pushed past the closest focus. Red on a plain surface is normal: the small focus area has nothing to lock onto."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Tune,
        title = "1:1 loupe and manual focus",
        summary = "Tap 1:1 next to the shutter to magnify a small part of the image. Lenses without autofocus don't have 1:1.\n\n• Turn the ring around the loupe: focuses by hand. A soft tick means the end of the range.\n• Tap inside the loupe: autofocus on the small area at its exact center, then the focus holds. Exposure is measured there too, unless it is locked or set by hand.\n• Hold, then drag the loupe: moves it to another subject.\n• Tap outside the loupe or tap 1:1 again: closes it. Your focus stays until you tap the viewfinder or press AUTO."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Tune,
        title = "ISO and shutter",
        summary = "Tap ISO or S to open a slider. Setting a value fixes it and the other one stays automatic, within the limits of the lens. Long-press ISO or S to return it to automatic. Manual values stay after restarting the app until you clear them.\n\nWhen a limit stops automatic exposure, the photo comes out darker and the EV value shows by how much.\n\nISO never goes above 3200, in Auto or set by hand."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Timer,
        title = "Shutter modes",
        summary = "Hold the shutter button to open the mode wheel, slide to a mode and keep your finger there for a moment: it vibrates and switches. You can also let go and tap.\n\n• Center: single photo\n• Right: AEB, 3 shots at different exposures\n• Left: Focus bracketing, 3 shots nearer, at and farther than the focus point. Needs a lens with autofocus.\n• Down: Burst, 2 to 5 shots\n• Up: Timelapse\n\nStep sizes and counts are in Settings > Modes. The volume buttons work like the shutter button."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Timer,
        title = "Self-timer",
        summary = "The stopwatch next to the flash adds a delay before the shot: tap to cycle Off, custom, 2s, 5s, 10s. Long-press turns it off. It works with single, AEB, Burst and Focus bracketing, so a whole series starts without touching the phone. Timelapse ignores it. Tap the shutter during the countdown to cancel.\n\nThe custom time is set in Settings > Modes. After restarting the app the timer is off."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Shield,
        title = "Limits",
        summary = "Settings > Exposure > Limits sets two values for each lens:\n\n• Max auto ISO: the highest ISO in automatic mode.\n• Slowest shutter: the anti-blur limit. Automatic mode stays at or faster than this and raises ISO up to Max auto ISO instead.\n\nLimits apply only to automatic values. Values you set by hand can go beyond them."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.FolderOpen,
        title = "Presets, profiles and backup",
        summary = "• Presets 1 to 6 (top of Settings): one tap applies the stored limits of all lenses. Presets store limits only. The ⋮ menu renames a preset, saves the current limits into it or resets all limits to Auto. Tapping an empty preset opens this menu. Hold and drag a preset to swap positions.\n• Limit profiles (Settings > Exposure): a named library of limits for all lenses. Edit, share or export them from the ⋮ menu.\n• Full backup (Settings > General > Backup): a file with all settings, lenses, presets and profiles. Save or share it, then restore it with Import file. Import also adds shared limit profiles."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.CameraAlt,
        title = "Lenses: what this tab is for",
        summary = "Phones can have more sensors than they show to apps, and they can switch lenses on their own. For example, a telephoto may quietly become a crop from the main camera at close range. This tab decides exactly which sensor each lens button uses.\n\nOn first start the app proposes a setup by itself. You usually need to change nothing."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.CameraAlt,
        title = "Lenses: how to use it",
        summary = "• Switch: shows or hides a lens in the viewfinder.\n• Tap a lens: rename it, change its sensor or remove it.\n• Closest focus (lenses with autofocus): how near the lens may focus. If autofocus ends nearer, the lens stops at this limit. The 1:1 ring stops here too. Phones often report a cautious value, so a lens can focus closer than declared. Test it, then set the value that gives you a sharp image. \"Use sensor value\" returns to the reported number.\n• Calibrate distances (lenses with autofocus): focus on the closest sharp point and on targets at 30 cm, 1 m and 5 m and enter the measured distances. The loupe then shows real distances and the closest point becomes the closest focus. Any step can be skipped. A new calibration replaces the previous one; Reset calibration returns to the phone values.\n• Scan sensors: lists the sensors this phone lets the app open, including some hidden ones. Tap one to add it.\n• + Add by ID: for a sensor the scan does not find.\n• Reset to automatic setup: discards your changes.\n\nIn the scan, DIRECT always uses that sensor. AUTO lets the phone switch lenses by itself, so prefer DIRECT. Focus distances marked ~ are the manufacturer's estimate, ≈ means a rough guide only."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Timer,
        title = "Timelapse",
        summary = "Takes RAW photos at a set interval, with exposure and focus fixed at the start. Set the interval and maximum duration in Settings > Modes. After 10 seconds the screen turns black to save the battery; tap to wake it. Press the shutter to stop. Recording also stops at 95 % storage use."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.FlashOn,
        title = "Flash and torch",
        summary = "Tap the flash icon to cycle Off, On and Torch. On fires with each photo. Torch stays lit (marked F). Long-press turns it off."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Settings,
        title = "General settings",
        summary = "• Min screen brightness: with the lock closed the screen stays at this value. With it open, the value applies only in the dark and automatic brightness works in daylight.\n• Dim and sleep after: without a touch the screen dims, 30 s later the camera sleeps to save the battery. Tap or press a volume button to wake it. Timelapse, the self-timer and running captures are never interrupted.\n• Sound and haptics: control vibration, focus ring vibration, shutter sound and screen flash switch separately.\n• Low-light shortcut: in the dark, a button in the viewfinder opens another camera app, for example for night mode.\n• Backup, Help and Logs are at the bottom of this tab."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.PhotoLibrary,
        title = "Checking and editing photos",
        summary = "Tap the thumbnail to open the last photo. Swipe left or right to browse the photos taken since you started the app. Tap or double-tap to zoom in, up to about 100 %, and back. Pinch to zoom and drag to move. The share button opens the DNG in Lightroom or another editor, the camera icon returns to the viewfinder. If you leave the app for more than a minute, it opens in the camera.\n\nThis preview is for checking focus and exposure. Its colors can differ from your editor.\n\nThe first opening of a photo can take a moment. The app prepares previews in the background while you are not shooting, so going back to a photo is fast. Timelapse frames are not prepared. Previews are deleted when you close the app; your DNG files stay."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Info,
        title = "Something does not work?",
        summary = "Open Settings > General > Logs and use Share to send the diagnostic log. If the preview stops, the app reopens the camera by itself."
    )
}

@Composable
private fun LogsTab() {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var logText by remember { mutableStateOf(CameraDiagnostics.getLogContent(context)) }
    var copiedNotice by remember { mutableStateOf(false) }

    SectionHeader("LAST CAPTURE CHECK", first = true)
    SettingsCard(verticalPadding = 10.dp) {
        Text(CameraDiagnostics.lastEvaluationSummary, color = RawAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace, lineHeight = 16.sp)
    }

    SectionHeader("DIAGNOSTIC LOG")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(RawDarkBackground)
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
            .padding(8.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(logText, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, lineHeight = 14.sp)
    }

    Spacer(modifier = Modifier.height(10.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsButton(
            onClick = {
                val currentLog = CameraDiagnostics.getLogContent(context)
                clipboardManager.setText(AnnotatedString(currentLog))
                logText = currentLog
                copiedNotice = true
            },
            colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f).height(36.dp)
        ) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = Color.Black, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (copiedNotice) "Copied!" else "Copy", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        SettingsButton(
            onClick = {
                val sendIntent = Intent().apply {
                    action = Intent.ACTION_SEND
                    putExtra(Intent.EXTRA_TEXT, CameraDiagnostics.getLogContent(context))
                    type = "text/plain"
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share Diagnostics Log"))
            },
            colors = ButtonDefaults.buttonColors(containerColor = RawSurfaceVariant),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f).height(36.dp)
        ) {
            Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Share", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        SettingsButton(
            onClick = {
                CameraDiagnostics.clearLogs(context)
                logText = CameraDiagnostics.getLogContent(context)
                copiedNotice = false
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color.Red.copy(alpha = 0.25f)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.height(36.dp)
        ) {
            Icon(Icons.Default.Delete, contentDescription = "Clear", tint = DangerText, modifier = Modifier.size(14.dp))
        }
    }
}

// =====================================================================
// Shared building blocks
// =====================================================================

@Composable
internal fun SectionHeader(text: String, first: Boolean = false) {
    if (!first) Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = text,
        color = DimText,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 1.sp
    )
    Spacer(modifier = Modifier.height(6.dp))
}

/** Red EV beyond the threshold and an optional simulation of the photo's exposure in the viewfinder. */
@Composable
private fun ExposureDisplaySection(
    sections: OpenSection,
    settings: ExposureDisplaySettings,
    onChange: (ExposureDisplaySettings) -> Unit
) {
    val steps = listOf(0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f)
    val index = steps.indexOfFirst { abs(it - settings.warningThresholdEv) < 0.01f }.let { if (it < 0) 1 else it }
    ExpandableSection(sections, "exposure_display", "Exposure warning", String.format(Locale.US, "±%.1f EV", settings.warningThresholdEv), help = HelpTexts.EXPOSURE_WARNING) {
        SettingsCard(verticalPadding = 10.dp) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Red EV beyond", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(String.format(Locale.US, "±%.1f EV", steps[index]), color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            ThinCameraSlider(
                value = index.toFloat(),
                onValueChange = { onChange(settings.copy(warningThresholdEv = steps[it.roundToInt().coerceIn(0, steps.lastIndex)])) },
                valueRange = 0f..steps.lastIndex.toFloat(),
                steps = steps.size - 2,
                modifier = Modifier.fillMaxWidth().height(28.dp)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("±0.5 EV", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Spacer(modifier = Modifier.weight(1f))
                Text("±3.0 EV", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(modifier = Modifier.height(6.dp))
            SwitchRow(
                "Viewfinder shows the photo's exposure",
                "Viewfinder and loupe show the photo's brightness",
                settings.simulateInViewfinder,
                { onChange(settings.copy(simulateInViewfinder = it)) },
                divider = false
            )
        }
    }
}

private val SHAKE_TOLERANCE_LABELS = mapOf(-2 to "Strict −1 EV", -1 to "−½ EV", 0 to "Normal", 1 to "+½ EV", 2 to "Lenient +1 EV")

/** Shake warning: on/off, tolerance with the resulting times for the lenses, and manual time. */
@Composable
private fun ShakeWarningSection(
    sections: OpenSection,
    lenses: List<CameraSensorInfo>,
    settings: ShakeWarningSettings,
    onChange: (ShakeWarningSettings) -> Unit
) {
    val summary = if (settings.enabled) SHAKE_TOLERANCE_LABELS[settings.toleranceHalfStops] ?: "On" else "Off"
    ExpandableSection(sections, "shake", "Shake warning", summary, help = HelpTexts.SHAKE) {
        Spacer(modifier = Modifier.height(6.dp))
        SettingsCard(verticalPadding = 6.dp) {
            SwitchRow("Show the warning", null, settings.enabled, { onChange(settings.copy(enabled = it)) }, divider = settings.enabled)
            if (settings.enabled) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tolerance", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(SHAKE_TOLERANCE_LABELS[settings.toleranceHalfStops] ?: "", color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
                ThinCameraSlider(
                    value = settings.toleranceHalfStops.toFloat(),
                    onValueChange = { onChange(settings.copy(toleranceHalfStops = it.roundToInt().coerceIn(-2, 2))) },
                    valueRange = -2f..2f,
                    steps = 3,
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text("Strict", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.weight(1f))
                    Text("Lenient", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
                val backLenses = lenses.filter { it.isVisible }
                if (backLenses.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        backLenses.forEach { lens ->
                            val safeNs = CameraUtils.safeHandheldNs(lens.equivalentMm, lens.hasOis, settings.toleranceHalfStops)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(RawDarkBackground)
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(lens.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(
                                    if (safeNs > 0L) CameraUtils.formatExposureSeconds(safeNs) else "-",
                                    color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                SwitchRow(
                    "Also for a time set by hand",
                    "Manual S or locked exposure",
                    settings.includeManual,
                    { onChange(settings.copy(includeManual = it)) },
                    divider = false
                )
            }
        }
    }
}

/**
 * Settings button: smaller padding than the default Material button (24 dp on the sides, 40 dp height),
 * so the label fits on one line even with larger text and the buttons aren't needlessly big.
 */
@Composable
internal fun SettingsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(8.dp),
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 36.dp),
        enabled = enabled,
        shape = shape,
        colors = colors,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        content = content
    )
}

/** "?" with help: a tap shows the explanation in a window (the same is in the guide). */
@Composable
internal fun HelpHint(title: String, text: String) {
    var open by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .padding(start = 6.dp)
            .size(22.dp)
            .clip(CircleShape)
            .border(1.dp, DimText, CircleShape)
            .clickable { open = true },
        contentAlignment = Alignment.Center
    ) {
        Text("?", color = DimText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
    if (open) {
        AppDialog(onDismissRequest = { open = false }) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(RawSurfaceDark)
                    .clickable { open = false }
                    .padding(18.dp)
            ) {
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

/** Row with a name and the current value; a tap shows the section's content. */
@Composable
private fun ExpandableSection(
    sections: OpenSection,
    id: String,
    title: String,
    value: String? = null,
    help: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isOpen = sections.id == id
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(RawSurfaceVariant)
                .clickable { sections.onToggle(id) }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = DimText,
                modifier = Modifier.size(20.dp).rotate(if (isOpen) 0f else -90f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            // With larger text a long name wraps instead of being cut off
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 16.sp, modifier = Modifier.weight(1f, fill = false))
                if (help != null) HelpHint(title, help)
            }
            if (value != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(value, color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (isOpen) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), content = content)
        }
    }
}

@Composable
internal fun SettingsCard(verticalPadding: Dp = 2.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RawSurfaceVariant)
            .padding(horizontal = 12.dp, vertical = verticalPadding),
        content = content
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    divider: Boolean = true
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (!subtitle.isNullOrEmpty()) {
                    Text(subtitle, color = DimText, fontSize = 10.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = RawAmber)
            )
        }
        if (divider) Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
    }
}

@Composable
private fun <T> ChipRow(
    items: List<T>,
    isSelected: (T) -> Boolean,
    label: (T) -> String,
    onClick: (T) -> Unit,
    scrollable: Boolean = false,
    spread: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        horizontalArrangement = if (spread) Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { item ->
            val on = isSelected(item)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (on) RawAmber else RawDarkBackground)
                    .border(1.dp, if (on) RawAmber else Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    .clickable { onClick(item) }
                    .padding(horizontal = if (spread) 8.dp else 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label(item), color = if (on) Color.Black else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
internal fun appTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = RawAmber,
    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
    focusedContainerColor = RawDarkBackground,
    unfocusedContainerColor = RawDarkBackground
)

@Composable
internal fun AppTextField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, fontSize = 11.sp, color = Color.Gray) },
        singleLine = true,
        colors = appTextFieldColors(),
        modifier = modifier
    )
}

@Composable
internal fun BottomSheetDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().clickable(onClick = onDismiss), contentAlignment = Alignment.BottomCenter) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF202026),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clickable(enabled = false) {}
            ) {
                Column(modifier = Modifier.padding(16.dp), content = content)
            }
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, title: String, subtitle: String, danger: Boolean = false, onClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (danger) DangerText else Color.White, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(title, color = if (danger) DangerText else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = DimText, fontSize = 10.sp)
        }
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {}
) {
    AppDialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(16.dp), color = RawSurfaceDark, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(message, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, lineHeight = 16.sp)
                Spacer(modifier = Modifier.height(10.dp))
                content()
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    SettingsButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = RawSurfaceVariant),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Cancel", color = Color.White, fontSize = 12.sp) }
                    if (secondaryLabel != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        SettingsButton(
                            onClick = onSecondary,
                            colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
                            shape = RoundedCornerShape(8.dp)
                        ) { Text(secondaryLabel, color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SettingsButton(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(containerColor = if (danger) Color(0xFFD84343) else RawAmber),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(confirmLabel, color = if (danger) Color.White else Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideCard(
    icon: ImageVector,
    title: String,
    summary: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RawSurfaceVariant)
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(RawDarkBackground),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = RawAmber, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(3.dp))
            Text(text = summary, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}