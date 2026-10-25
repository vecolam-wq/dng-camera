package com.example.ui.components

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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.camera.CameraDiagnostics
import com.example.camera.CameraUtils
import com.example.camera.QuickPreset
import com.example.data.AppProfile
import com.example.data.ImportedFile
import com.example.data.LensLimitItem
import com.example.data.LimitsProfile
import com.example.model.CameraSensorInfo
import com.example.ui.theme.RawAmber
import com.example.ui.theme.RawDarkBackground
import com.example.ui.theme.RawSurfaceDark
import com.example.ui.theme.RawSurfaceVariant
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val DimText = Color.White.copy(alpha = 0.55f)
private val DangerText = Color(0xFFFF6B6B)

private enum class SettingsTab(val title: String, val icon: ImageVector) {
    LIMITS("Limits", Icons.Default.Tune),
    PROFILES("Profiles", Icons.Default.FolderOpen),
    MODES("Modes", Icons.Default.Timer),
    GENERAL("General", Icons.Default.Settings),
    HELP("Help", Icons.Default.Info),
    LOGS("Logs", Icons.Default.Description)
}

/** Krok v editore predvoľby: menu, premenovanie a potvrdenia. */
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
    isShutterVibrationEnabled: Boolean = false,
    isShutterFlashScreenEnabled: Boolean = false,
    isControlHapticsEnabled: Boolean = true,
    isFocusRingHapticsEnabled: Boolean = true,
    onToggleControlHaptics: (Boolean) -> Unit = {},
    onToggleFocusRingHaptics: (Boolean) -> Unit = {},
    timerDurationSeconds: Int = 5,
    isTimerBeepEnabled: Boolean = true,
    isTimerFlashBlinkEnabled: Boolean = true,
    bracketingEvStep: Float = 1.0f,
    timelapseIntervalSeconds: Int = 3,
    timelapseDurationMinutes: Int = 0,
    storageAvailableFormatted: String = "",
    currentLimitsProvider: () -> Map<String, LensLimitItem> = { emptyMap() },
    isUnderExposureShortcutEnabled: Boolean = true,
    underExposureEvThreshold: Float = -2.5f,
    underExposureDelaySeconds: Int = 2,
    onToggleUnderExposureShortcut: (Boolean) -> Unit = {},
    onChangeUnderExposureEvThreshold: (Float) -> Unit = {},
    onChangeUnderExposureDelaySeconds: (Int) -> Unit = {},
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
    onResetAllToDefaults: () -> Unit = {},
    onLoadQuickPreset: (Int) -> Unit = {},
    onSaveQuickPreset: (Int, String) -> Unit = { _, _ -> },
    onRenameQuickPreset: (Int, String) -> Unit = { _, _ -> },
    onToggleShutterVibration: (Boolean) -> Unit = {},
    onToggleShutterFlashScreen: (Boolean) -> Unit = {},
    onChangeTimerDuration: (Int) -> Unit = {},
    onToggleTimerBeep: (Boolean) -> Unit = {},
    onToggleTimerFlashBlink: (Boolean) -> Unit = {},
    onChangeBracketingEvStep: (Float) -> Unit = {},
    onChangeTimelapseInterval: (Int) -> Unit = {},
    onChangeTimelapseDuration: (Int) -> Unit = {},
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(SettingsTab.LIMITS) }
    var presetAction by remember { mutableStateOf<PresetAction?>(null) }

    val presets = quickPresets.ifEmpty { (1..6).map { QuickPreset(it, "Preset $it", emptyMap()) } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = RawSurfaceDark,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 760.dp)
                .padding(vertical = 16.dp)
        ) {
            Column {
                // ===== Pripnutá hlavička: názov, predvoľby, karty (nerolujú sa) =====
                Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp)) {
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

                    presets.chunked(3).forEachIndexed { rowIndex, rowPresets ->
                        if (rowIndex > 0) Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            rowPresets.forEach { preset ->
                                PresetTile(
                                    preset = preset,
                                    isActive = preset.slot == activeQuickPresetSlot,
                                    onTap = {
                                        // Prázdna predvoľba by pri načítaní vymazala limity, preto sa radšej otvorí editor
                                        if (preset.limits.isEmpty()) presetAction = PresetAction.Menu(preset.slot)
                                        else onLoadQuickPreset(preset.slot)
                                    },
                                    onMenu = { presetAction = PresetAction.Menu(preset.slot) },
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

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))

                // ===== Obsah karty (roluje sa) =====
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    when (selectedTab) {
                        SettingsTab.LIMITS -> LimitsTab(
                            lenses, selectedLens, onSelectLensForLimits,
                            currentMaxIso, currentAntiBlurShutterNs, onSelectMaxIso, onSelectAntiBlurShutter
                        )
                        SettingsTab.PROFILES -> ProfilesTab(
                            savedProfiles, activeProfileName, lenses,
                            onSaveProfile, onLoadProfile, onDeleteProfile,
                            onUpdateProfile, profileNameExists, nextFreeProfileName,
                            profileIo
                        )
                        SettingsTab.MODES -> ModesTab(
                            timelapseIntervalSeconds, timelapseDurationMinutes, storageAvailableFormatted,
                            onChangeTimelapseInterval, onChangeTimelapseDuration,
                            timerDurationSeconds, onChangeTimerDuration,
                            isTimerBeepEnabled, onToggleTimerBeep, isTimerFlashBlinkEnabled, onToggleTimerFlashBlink,
                            bracketingEvStep, onChangeBracketingEvStep
                        )
                        SettingsTab.GENERAL -> GeneralTab(
                            isControlHapticsEnabled, onToggleControlHaptics,
                            isFocusRingHapticsEnabled, onToggleFocusRingHaptics,
                            isShutterVibrationEnabled, onToggleShutterVibration,
                            isShutterFlashScreenEnabled, onToggleShutterFlashScreen,
                            lenses, onToggleVisibility,
                            isUnderExposureShortcutEnabled, onToggleUnderExposureShortcut,
                            underExposureEvThreshold, onChangeUnderExposureEvThreshold,
                            underExposureDelaySeconds, onChangeUnderExposureDelaySeconds
                        )
                        SettingsTab.HELP -> HelpTab()
                        SettingsTab.LOGS -> LogsTab()
                    }
                }
            }
        }
    }

    // Editor predvoľby sa vykreslí nad oknom nastavení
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
// Predvoľby: dlaždica a editor
// =====================================================================

@Composable
private fun PresetTile(
    preset: QuickPreset,
    isActive: Boolean,
    onTap: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isEmpty = preset.limits.isEmpty()
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isActive) RawAmber else RawSurfaceVariant)
            .border(1.5.dp, if (isActive) RawAmber else Color.White.copy(alpha = if (isEmpty) 0.1f else 0.18f), RoundedCornerShape(10.dp))
            .clickable(onClick = onTap)
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (isEmpty) "${preset.slot} Empty" else "${preset.slot} ${preset.name}",
            color = when {
                isActive -> Color.Black
                isEmpty -> DimText
                else -> Color.White
            },
            fontSize = 11.sp,
            fontWeight = if (isEmpty) FontWeight.Medium else FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size(30.dp, 38.dp)
                .clickable(onClick = onMenu),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = "Preset options",
                tint = if (isActive) Color.Black else Color.White.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp)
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
                AppTextField(value = name, onValueChange = { name = it }, placeholder = "Preset name")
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
                AppTextField(value = name, onValueChange = { name = it }, placeholder = "Preset name (e.g. Night, Street)")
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

/** Prehľad zmien limitov pre každý objektív (stará → nová hodnota). */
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
                    // Stará hodnota tlmene, nová zvýraznene – každá na vlastnom riadku, bez zalamovania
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
    onSelectAntiBlurShutter: (Long) -> Unit
) {
    SectionHeader("LENS", first = true)
    ChipRow(
        items = lenses.filter { it.isVisible },
        isSelected = { it.uniqueKey == selectedLens?.uniqueKey },
        label = { it.label },
        onClick = onSelectLens,
        scrollable = true
    )

    SectionHeader("AUTO EXPOSURE LIMITS · ${selectedLens?.label ?: "1x"}")

    // Max Auto ISO (do 3200)
    val isoSteps = CameraUtils.STANDARD_ISO_VALUES.filter { it <= 3200 }
    val isAutoIso = currentMaxIso <= 0
    val isoIndex = if (isAutoIso) isoSteps.indexOf(1600).coerceAtLeast(0)
    else isoSteps.indexOfLast { it <= currentMaxIso }.let { if (it == -1) isoSteps.indexOf(1600) else it }
    LimitSliderCard(
        title = "Max auto ISO",
        valueLabel = if (isAutoIso) "Auto" else "ISO $currentMaxIso",
        isAuto = isAutoIso,
        onToggleAuto = { if (isAutoIso) onSelectMaxIso(1600) else onSelectMaxIso(0) },
        value = isoIndex.toFloat(),
        steps = isoSteps.size,
        minLabel = "50",
        maxLabel = "3200",
        onValueChange = { idx -> onSelectMaxIso(isoSteps[idx]) }
    )

    Spacer(modifier = Modifier.height(8.dp))

    // Anti-blur: najpomalší povolený čas (do 30 s)
    val shutterSteps = CameraUtils.STANDARD_EXPOSURE_TIMES_NS
    val isAutoShutter = currentAntiBlurShutterNs <= 0L
    val shutterIndex = if (isAutoShutter) shutterSteps.indexOf(125_000_000L).coerceAtLeast(0)
    else shutterSteps.indexOfFirst { it >= currentAntiBlurShutterNs }.let { if (it == -1) shutterSteps.indexOf(125_000_000L) else it }
    LimitSliderCard(
        title = "Slowest shutter (anti-blur)",
        valueLabel = if (isAutoShutter) "Auto" else CameraUtils.formatExposureSeconds(currentAntiBlurShutterNs),
        isAuto = isAutoShutter,
        onToggleAuto = { if (isAutoShutter) onSelectAntiBlurShutter(125_000_000L) else onSelectAntiBlurShutter(0L) },
        value = shutterIndex.toFloat(),
        steps = shutterSteps.size,
        minLabel = "1/8k",
        maxLabel = "30s",
        onValueChange = { idx -> onSelectAntiBlurShutter(shutterSteps[idx]) }
    )

    Spacer(modifier = Modifier.height(8.dp))
    Text(
        "In auto mode the camera keeps the shutter at or faster than this limit and raises ISO only up to Max auto ISO. " +
            "Limits are stored per lens. Reset to clean Auto is in the preset menu (⋮).",
        color = DimText, fontSize = 10.sp, lineHeight = 14.sp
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
        Slider(
            value = value,
            onValueChange = { onValueChange(it.roundToInt().coerceIn(0, steps - 1)) },
            valueRange = 0f..(steps - 1).toFloat(),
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
                text = if (isAuto) "AUTO ●" else "AUTO ○",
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

/** Funkcie pre profily aplikácie, súbory a zálohu (spojené, aby dialóg nemal desiatky parametrov). */
class ProfileIo(
    val appProfiles: List<AppProfile> = emptyList(),
    val activeAppProfileName: String? = null,
    val saveAppProfile: (String) -> Unit = {},
    val loadAppProfile: (String) -> Unit = {},
    val renameAppProfile: (String, String) -> Boolean = { _, _ -> false },
    val deleteAppProfile: (String) -> Unit = {},
    val appProfileNameExists: (String) -> Boolean = { false },
    val nextFreeAppProfileName: (String) -> String = { it },
    val exportLimitsProfile: (String) -> String? = { null },
    val exportAppProfile: (String) -> String? = { null },
    val exportBackup: () -> String = { "" },
    val parseImport: (String) -> ImportedFile = { ImportedFile.Invalid("Not available") },
    val addImportedLimitsProfile: (LimitsProfile, String) -> Unit = { _, _ -> },
    val addImportedAppProfile: (AppProfile, String) -> Unit = { _, _ -> },
    val restoreBackup: (ImportedFile.BackupFile) -> Unit = {}
)

/** Krok v práci s profilmi: konflikty názvov, úpravy, mazanie, import a obnova. */
private sealed interface ProfileAction {
    data class NameTaken(val name: String) : ProfileAction
    data class Edit(val profile: LimitsProfile) : ProfileAction
    data class LimitsMenu(val profile: LimitsProfile) : ProfileAction
    data class ConfirmDelete(val name: String) : ProfileAction
    data class AppNameTaken(val name: String) : ProfileAction
    data class AppMenu(val profile: AppProfile) : ProfileAction
    data class AppRename(val profile: AppProfile) : ProfileAction
    data class AppConfirmLoad(val profile: AppProfile) : ProfileAction
    data class AppConfirmUpdate(val profile: AppProfile) : ProfileAction
    data class AppConfirmDelete(val profile: AppProfile) : ProfileAction
    data class ImportLimits(val profile: LimitsProfile) : ProfileAction
    data class ImportApp(val profile: AppProfile) : ProfileAction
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
    io: ProfileIo
) {
    val context = LocalContext.current
    var profileNameInput by remember { mutableStateOf("") }
    var appNameInput by remember { mutableStateOf("") }
    var action by remember { mutableStateOf<ProfileAction?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var pendingExport by remember { mutableStateOf<String?>(null) }

    // Zápis exportu do súboru, ktorý si používateľ vybral (Storage Access Framework)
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
            is ImportedFile.AppProfileFile -> {
                if (io.appProfileNameExists(parsed.profile.name)) action = ProfileAction.ImportApp(parsed.profile)
                else {
                    io.addImportedAppProfile(parsed.profile, parsed.profile.name)
                    statusText = "Imported app profile “${parsed.profile.name}”."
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

    fun trySaveApp() {
        val name = appNameInput.trim().ifEmpty { "Setup ${SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())}" }
        if (io.appProfileNameExists(name)) action = ProfileAction.AppNameTaken(name)
        else {
            io.saveAppProfile(name)
            appNameInput = ""
        }
    }

    // ===== Profily limitov =====
    SectionHeader("LIMIT PROFILES", first = true)
    Text(
        "Max auto ISO and the anti-blur limit of every lens.",
        color = DimText, fontSize = 10.sp, lineHeight = 14.sp
    )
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

    // ===== Profily aplikácie =====
    SectionHeader("APP PROFILES")
    Text(
        "Everything at once: haptics, modes, shutter feedback, visible lenses, current limits and presets 1–6.",
        color = DimText, fontSize = 10.sp, lineHeight = 14.sp
    )
    Spacer(modifier = Modifier.height(6.dp))
    SaveNameRow(value = appNameInput, onValueChange = { appNameInput = it }, placeholder = "New app profile name", onSave = { trySaveApp() })
    Spacer(modifier = Modifier.height(6.dp))
    if (io.appProfiles.isEmpty()) Text("No app profiles yet.", color = DimText, fontSize = 11.sp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        io.appProfiles.forEach { profile ->
            ProfileRow(
                name = profile.name,
                timestamp = profile.timestamp,
                isActive = profile.name == io.activeAppProfileName,
                onLoad = { action = ProfileAction.AppConfirmLoad(profile) },
                onMenu = { action = ProfileAction.AppMenu(profile) }
            )
        }
    }

    // ===== Súbory a záloha =====
    SectionHeader("FILES & BACKUP")
    SettingsCard(verticalPadding = 10.dp) {
        Text(
            "A full backup contains all settings, presets and both profile libraries. Import recognises limit profiles, app profiles and backups.",
            color = DimText, fontSize = 10.sp, lineHeight = 14.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                colors = ButtonDefaults.buttonColors(containerColor = RawDarkBackground),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Import file", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { export("pureraw-backup-${fileStamp()}.json", io.exportBackup()) },
                colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Full backup", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        statusText?.let {
            Spacer(modifier = Modifier.height(6.dp))
            Text(it, color = RawAmber, fontSize = 11.sp)
        }
    }

    // ===== Dialógy =====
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
            SheetAction(Icons.Default.Edit, "Edit", "Name and limits of every lens") { action = ProfileAction.Edit(a.profile) }
            SheetAction(Icons.Default.Share, "Export to file", "Save as a .json file (backup, other phone)") {
                action = null
                export("pureraw-limits-${safeFileName(a.profile.name)}.json", io.exportLimitsProfile(a.profile.name))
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
        is ProfileAction.Edit -> ProfileEditorDialog(
            profile = a.profile,
            lenses = lenses,
            isLoaded = a.profile.name == activeProfileName,
            onSave = { newName, limits -> onUpdateProfile(a.profile.name, newName, limits) },
            onClose = { action = null }
        )
        is ProfileAction.AppNameTaken -> {
            val newName = remember(a) { io.nextFreeAppProfileName(a.name) }
            ConfirmDialog(
                title = "“${a.name}” already exists",
                message = "Overwrite the saved app profile with the current settings, or keep it and save a new one as “$newName”?",
                confirmLabel = "Overwrite",
                danger = true,
                onConfirm = { io.saveAppProfile(a.name); appNameInput = ""; action = null },
                onDismiss = { action = null },
                secondaryLabel = "Save as new",
                onSecondary = { io.saveAppProfile(newName); appNameInput = ""; action = null }
            )
        }
        is ProfileAction.AppMenu -> BottomSheetDialog(onDismiss = { action = null }) {
            Text(a.profile.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("App profile", color = DimText, fontSize = 10.sp)
            Spacer(modifier = Modifier.height(6.dp))
            SheetAction(Icons.Default.Edit, "Rename", "Changes only the name") { action = ProfileAction.AppRename(a.profile) }
            SheetAction(Icons.Default.Save, "Save current settings here", "Asks before overwriting “${a.profile.name}”") { action = ProfileAction.AppConfirmUpdate(a.profile) }
            SheetAction(Icons.Default.Share, "Export to file", "Save as a .json file (backup, other phone)") {
                action = null
                export("pureraw-setup-${safeFileName(a.profile.name)}.json", io.exportAppProfile(a.profile.name))
            }
            SheetAction(Icons.Default.Delete, "Delete", "Asks for confirmation", danger = true) { action = ProfileAction.AppConfirmDelete(a.profile) }
        }
        is ProfileAction.AppRename -> {
            var name by remember(a) { mutableStateOf(a.profile.name) }
            var error by remember(a) { mutableStateOf<String?>(null) }
            ConfirmDialog(
                title = "Rename app profile",
                message = "Only the name changes. The stored settings stay as they are.",
                confirmLabel = "Rename",
                onConfirm = {
                    when {
                        name.isBlank() -> error = "The name can't be empty."
                        io.renameAppProfile(a.profile.name, name) -> action = null
                        else -> error = "Another app profile is already called “${name.trim()}”."
                    }
                },
                onDismiss = { action = null }
            ) {
                AppTextField(value = name, onValueChange = { name = it; error = null }, placeholder = "App profile name")
                error?.let { Text(it, color = DangerText, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
        is ProfileAction.AppConfirmLoad -> ConfirmDialog(
            title = "Load “${a.profile.name}”?",
            message = "All current settings, limits and presets 1–6 are replaced by this app profile. Save the current setup first if you want to keep it.",
            confirmLabel = "Load",
            onConfirm = { io.loadAppProfile(a.profile.name); action = null },
            onDismiss = { action = null }
        )
        is ProfileAction.AppConfirmUpdate -> ConfirmDialog(
            title = "Overwrite “${a.profile.name}”?",
            message = "The app profile will store the current settings, limits and presets instead of the saved ones.",
            confirmLabel = "Overwrite",
            danger = true,
            onConfirm = { io.saveAppProfile(a.profile.name); action = null },
            onDismiss = { action = null }
        )
        is ProfileAction.AppConfirmDelete -> ConfirmDialog(
            title = "Delete “${a.profile.name}”?",
            message = "The app profile is removed. Current settings are not changed.",
            confirmLabel = "Delete",
            danger = true,
            onConfirm = { io.deleteAppProfile(a.profile.name); action = null },
            onDismiss = { action = null }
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
        is ProfileAction.ImportApp -> {
            val newName = remember(a) { io.nextFreeAppProfileName(a.profile.name) }
            ConfirmDialog(
                title = "“${a.profile.name}” already exists",
                message = "Replace your app profile with the one from the file, or import it as “$newName”?",
                confirmLabel = "Replace",
                danger = true,
                onConfirm = { io.addImportedAppProfile(a.profile, a.profile.name); statusText = "Imported app profile “${a.profile.name}”."; action = null },
                onDismiss = { action = null },
                secondaryLabel = "Import as new",
                onSecondary = { io.addImportedAppProfile(a.profile, newName); statusText = "Imported app profile “$newName”."; action = null }
            )
        }
        is ProfileAction.ConfirmRestore -> {
            val created = if (a.backup.created > 0) SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US).format(Date(a.backup.created)) else "unknown date"
            ConfirmDialog(
                title = "Restore full backup?",
                message = "Backup from $created with ${a.backup.limitsProfiles.size} limit profiles and ${a.backup.appProfiles.size} app profiles. " +
                    "It replaces ALL current settings, presets and profiles. Export a backup of the current state first if you may need it.",
                confirmLabel = "Restore",
                danger = true,
                onConfirm = { io.restoreBackup(a.backup); statusText = "Backup restored."; action = null },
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
        Button(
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
            Text("Saved $dateStr", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        Button(
            onClick = onLoad,
            colors = ButtonDefaults.buttonColors(containerColor = if (isActive) RawDarkBackground else RawAmber),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.height(30.dp)
        ) {
            Text(if (isActive) "Loaded" else "Load", color = if (isActive) RawAmber else Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = onMenu, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Default.MoreVert, contentDescription = "Profile options", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        }
    }
}

/** Editor profilu: názov a limity každého objektívu. */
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

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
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
                        val isoIndex = if (isAutoIso) isoSteps.indexOf(1600).coerceAtLeast(0)
                        else isoSteps.indexOfLast { it <= item.maxAutoIso }.let { if (it == -1) isoSteps.indexOf(1600) else it }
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
                        val shutterIndex = if (isAutoShutter) shutterSteps.indexOf(125_000_000L).coerceAtLeast(0)
                        else shutterSteps.indexOfFirst { it >= item.antiBlurMinShutterNs }.let { if (it == -1) shutterSteps.indexOf(125_000_000L) else it }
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
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(containerColor = RawSurfaceVariant),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Cancel", color = Color.White, fontSize = 12.sp) }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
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
    onChangeBracketingEvStep: (Float) -> Unit
) {
    var timerInput by remember(timerDurationSeconds) { mutableStateOf(timerDurationSeconds.toString()) }

    SectionHeader("TIMELAPSE", first = true)
    SettingsCard(verticalPadding = 10.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Free storage", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(storageAvailableFormatted.ifEmpty { "Calculating…" }, color = RawAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
        Text("Each frame is a RAW DNG with locked exposure and focus. Recording stops at 95 % storage use.", color = DimText, fontSize = 10.sp, lineHeight = 14.sp)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Interval between shots", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(6.dp))
        ChipRow(items = (3..10).toList(), isSelected = { it == timelapseIntervalSeconds }, label = { "${it}s" }, onClick = onChangeTimelapseInterval, spread = true)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Maximum duration", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(6.dp))
        ChipRow(items = listOf(0, 5, 15, 30, 60, 120), isSelected = { it == timelapseDurationMinutes }, label = { if (it == 0) "∞" else "${it}m" }, onClick = onChangeTimelapseDuration, spread = true)
    }

    SectionHeader("SELF-TIMER")
    SettingsCard(verticalPadding = 10.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Countdown (seconds)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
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
        Slider(
            value = timerDurationSeconds.toFloat(),
            onValueChange = { floatVal ->
                val sec = floatVal.roundToInt().coerceIn(1, 60)
                onChangeTimerDuration(sec)
                timerInput = sec.toString()
            },
            valueRange = 1f..60f,
            colors = SliderDefaults.colors(thumbColor = RawAmber, activeTrackColor = RawAmber, inactiveTrackColor = Color.White.copy(alpha = 0.15f)),
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
        SwitchRow("Countdown beeps", "Audio beep every second", isTimerBeepEnabled, onToggleTimerBeep)
        SwitchRow("Torch blinks with beeps", "LED flashes along with the countdown", isTimerFlashBlinkEnabled, onToggleTimerFlashBlink, divider = false)
    }

    SectionHeader("EXPOSURE BRACKETING (AEB)")
    SettingsCard(verticalPadding = 10.dp) {
        Text("Step between the 3 shots (−EV, 0, +EV)", color = Color.White, fontSize = 11.sp)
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

@Composable
private fun ColumnScope.GeneralTab(
    isControlHapticsEnabled: Boolean,
    onToggleControlHaptics: (Boolean) -> Unit,
    isFocusRingHapticsEnabled: Boolean,
    onToggleFocusRingHaptics: (Boolean) -> Unit,
    isShutterVibrationEnabled: Boolean,
    onToggleShutterVibration: (Boolean) -> Unit,
    isShutterFlashScreenEnabled: Boolean,
    onToggleShutterFlashScreen: (Boolean) -> Unit,
    lenses: List<CameraSensorInfo>,
    onToggleVisibility: (String, Boolean) -> Unit,
    isUnderExposureShortcutEnabled: Boolean,
    onToggleUnderExposureShortcut: (Boolean) -> Unit,
    underExposureEvThreshold: Float,
    onChangeUnderExposureEvThreshold: (Float) -> Unit,
    underExposureDelaySeconds: Int,
    onChangeUnderExposureDelaySeconds: (Int) -> Unit
) {
    val context = LocalContext.current

    SectionHeader("HAPTICS", first = true)
    SettingsCard {
        SwitchRow("Control haptics", "Sliders and buttons", isControlHapticsEnabled, onToggleControlHaptics)
        SwitchRow("Focus ring haptics", "Soft tick at the 1:1 focus ring limits", isFocusRingHapticsEnabled, onToggleFocusRingHaptics, divider = false)
    }

    SectionHeader("SHUTTER FEEDBACK")
    SettingsCard {
        SwitchRow("Shutter vibration", "Off = no micro-shake during capture", isShutterVibrationEnabled, onToggleShutterVibration)
        SwitchRow("Screen flash", "Black flash (darken) when the photo is taken", isShutterFlashScreenEnabled, onToggleShutterFlashScreen, divider = false)
    }

    SectionHeader("LENSES IN VIEWFINDER")
    SettingsCard {
        lenses.forEachIndexed { i, lens ->
            SwitchRow(
                title = lens.label,
                subtitle = lens.details,
                checked = lens.isVisible,
                onCheckedChange = { onToggleVisibility(lens.uniqueKey, it) },
                divider = i < lenses.lastIndex
            )
        }
    }

    SectionHeader("LOW-LIGHT CAMERA SHORTCUT")
    SettingsCard {
        SwitchRow(
            title = "Otvoriť inú kameru pri podexpozícii",
            subtitle = "Zobrazí skratku v hľadáčiku pri nedostatku svetla",
            checked = isUnderExposureShortcutEnabled,
            onCheckedChange = onToggleUnderExposureShortcut,
            divider = isUnderExposureShortcutEnabled
        )
        if (isUnderExposureShortcutEnabled) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Prah EV odchýlky", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
                    Text("Oneskorenie zobrazenia", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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

    Spacer(modifier = Modifier.height(12.dp))
    val versionText = remember {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val installed = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(info.lastUpdateTime))
            "PureRAW Camera ${info.versionName} · installed $installed"
        } catch (_: Exception) {
            "PureRAW Camera"
        }
    }
    Text(versionText, color = DimText, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
}

@Composable
private fun HelpTab() {
    GuideCard(
        icon = Icons.Default.CameraAlt,
        title = "Pure RAW Photography",
        summary = "Uncompressed, single-frame 16-bit DNG capture directly from the hardware sensor. PureRAW bypasses computational multi-frame noise reduction, artificial smoothing, and tone mapping."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Lock,
        title = "Focus & AE/AF Lock",
        summary = "• Tap viewfinder: Spot autofocus and spot metering.\n• Long-press viewfinder: Locks Focus Distance and Auto-Exposure (AE/AF LOCK badge).\n• Tap viewfinder or tap AUTO: Clears lock and restores continuous metering."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Tune,
        title = "Manual Exposure Sliders",
        summary = "• Tap ISO or S (Shutter) in the control panel to open fine-tuning sliders.\n• Amber zone represents values inside your safety limits; values beyond your preset limit darken as an advisory.\n• Tap the lock icon or long-press to lock values in place.\n• Tap AUTO anytime to instantly reset back to full 30 FPS dynamic auto-metering."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Timer,
        title = "Shutter Modes & Self-Timer",
        summary = "• Long-press the shutter button to switch between:\n  1. Normal: Instant single-frame RAW DNG capture.\n  2. Self-Timer: 1 to 60s countdown with audio beeps and synchronized LED torch pulses.\n  3. AEB Bracketing: Fires 3 consecutive RAW frames (-EV, 0, +EV) with locked focus distance for high-dynamic-range scenes."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Shield,
        title = "Handheld Anti-Blur Limits",
        summary = "• Set your slowest allowed shutter speed (e.g. 1/125s) and Max Auto ISO for each lens.\n• In dynamic auto mode, the camera prioritizes your shutter limit before raising ISO, guaranteeing razor-sharp handheld captures."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.PhotoLibrary,
        title = "100% Pixel Inspection (1:1 Zoom)",
        summary = "• Tap the lower-right thumbnail to open the built-in fullscreen viewer.\n• Double-tap anywhere to inspect critical focus at true 1:1 pixel resolution (100% zoom) without compression.\n• Pinch to zoom and drag to pan freely across the entire sensor frame."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.FlashOn,
        title = "Flash & Torch Modes",
        summary = "• Tap the flash icon to cycle between Off, Auto, On, and Torch (continuous light).\n• In Torch mode, an 'F' badge indicates continuous illumination.\n• Long-press flash icon to instantly turn flash Off."
    )
    Spacer(modifier = Modifier.height(10.dp))
    GuideCard(
        icon = Icons.Default.Info,
        title = "Adobe Lightroom & RAW Workflow",
        summary = "• Tap the Share button in the fullscreen viewer to send the raw DNG directly to Adobe Lightroom Mobile or Snapseed.\n• Custom XMP metadata embeds your chosen profile name for instant, natural color grading."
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
        Button(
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
        Button(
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
        Button(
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
// Spoločné stavebné prvky (jednotný vzhľad nastavení)
// =====================================================================

@Composable
private fun SectionHeader(text: String, first: Boolean = false) {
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

@Composable
private fun SettingsCard(verticalPadding: Dp = 2.dp, content: @Composable ColumnScope.() -> Unit) {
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
                    Text(subtitle, color = DimText, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
private fun appTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = RawAmber,
    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
    focusedContainerColor = RawDarkBackground,
    unfocusedContainerColor = RawDarkBackground
)

@Composable
private fun AppTextField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, fontSize = 11.sp, color = Color.Gray) },
        singleLine = true,
        colors = appTextFieldColors(),
        modifier = modifier
    )
}

/** Spodný panel s akciami (editor predvoľby). */
@Composable
private fun BottomSheetDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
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
private fun ConfirmDialog(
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
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(16.dp), color = RawSurfaceDark, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(message, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, lineHeight = 16.sp)
                Spacer(modifier = Modifier.height(10.dp))
                content()
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = RawSurfaceVariant),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Cancel", color = Color.White, fontSize = 12.sp) }
                    if (secondaryLabel != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onSecondary,
                            colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
                            shape = RoundedCornerShape(8.dp)
                        ) { Text(secondaryLabel, color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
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
