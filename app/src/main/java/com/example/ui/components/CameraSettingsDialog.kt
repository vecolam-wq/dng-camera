package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.camera.CameraDiagnostics
import com.example.camera.CameraUtils
import com.example.camera.QuickPreset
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
    onToggleVisibility: (String, Boolean) -> Unit,
    onSelectMaxIso: (Int) -> Unit,
    onSelectAntiBlurShutter: (Long) -> Unit,
    onSaveProfile: (String) -> Unit = {},
    onLoadProfile: (String) -> Unit = {},
    onDeleteProfile: (String) -> Unit = {},
    onResetAllToDefaults: () -> Unit = {},
    onLoadQuickPreset: (Int) -> Unit = {},
    onSaveQuickPreset: (Int, String) -> Unit = { _, _ -> },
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
    val scrollState = rememberScrollState()
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Limity & Objektívy, 1: Režimy & Časozber, 2: Návod, 3: Diagnostika
    var profileNameInput by remember { mutableStateOf("") }
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var logText by remember { mutableStateOf(CameraDiagnostics.getLogContent(context)) }
    var copiedNotice by remember { mutableStateOf(false) }

    // Dialog for saving / renaming a quick preset slot
    var editingPresetSlot by remember { mutableStateOf<Int?>(null) }
    var editingPresetName by remember { mutableStateOf("") }

    // Numeric self-timer input
    var timerInput by remember(timerDurationSeconds) { mutableStateOf(timerDurationSeconds.toString()) }


    if (editingPresetSlot != null) {
        Dialog(onDismissRequest = { editingPresetSlot = null }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = RawSurfaceDark,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Save Limits to Preset ${editingPresetSlot}",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Current safety limits of all lenses will be saved to this slot.",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = editingPresetName,
                        onValueChange = { editingPresetName = it },
                        placeholder = { Text("Name (e.g. Night, Action, Studio)", fontSize = 11.sp, color = Color.Gray) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = RawAmber,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                            focusedContainerColor = RawDarkBackground,
                            unfocusedContainerColor = RawDarkBackground
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { editingPresetSlot = null },
                            colors = ButtonDefaults.buttonColors(containerColor = RawSurfaceVariant),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Cancel", color = Color.White, fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val slot = editingPresetSlot ?: 1
                                onSaveQuickPreset(slot, editingPresetName)
                                editingPresetSlot = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Save", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = RawSurfaceDark,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(scrollState)
            ) {
                // 1. Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Camera Settings",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Lens: ${selectedLens?.label ?: "1x"}",
                            color = RawAmber,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp).testTag("close_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // ==========================================
                // 2. 3 QUICK PRESETS AT THE VERY TOP
                // ==========================================
                val effectivePresets = if (quickPresets.isNotEmpty()) quickPresets else listOf(
                    QuickPreset(1, "Preset 1", emptyMap()),
                    QuickPreset(2, "Preset 2", emptyMap()),
                    QuickPreset(3, "Preset 3", emptyMap())
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    effectivePresets.forEach { preset ->
                        val isActive = preset.slot == activeQuickPresetSlot
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isActive) RawAmber else RawSurfaceVariant)
                                .border(
                                    1.5.dp,
                                    if (isActive) RawAmber else Color.White.copy(alpha = 0.2f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onLoadQuickPreset(preset.slot) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${preset.slot}: ${preset.name}",
                                    color = if (isActive) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        editingPresetSlot = preset.slot
                                        editingPresetName = preset.name
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit preset",
                                        tint = if (isActive) Color.Black else Color.White.copy(alpha = 0.6f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // ==========================================
                // 3. TAB SELECTOR: Limity, Režimy, Návod, Logy
                // ==========================================
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(RawDarkBackground)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Tab 0: Limity & Objektívy
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selectedTab == 0) RawAmber else Color.Transparent)
                            .clickable { selectedTab = 0 }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Limity",
                            color = if (selectedTab == 0) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }

                    // Tab 1: Režimy & Časozber
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selectedTab == 1) RawAmber else Color.Transparent)
                            .clickable { selectedTab = 1 }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Režimy",
                            color = if (selectedTab == 1) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }

                    // Tab 2: User Guide
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selectedTab == 2) RawAmber else Color.Transparent)
                            .clickable { selectedTab = 2 }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Návod",
                            color = if (selectedTab == 2) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }

                    // Tab 3: Diagnostics & Logs
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selectedTab == 3) RawAmber else Color.Transparent)
                            .clickable {
                                selectedTab = 3
                                logText = CameraDiagnostics.getLogContent(context)
                            }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Logy",
                            color = if (selectedTab == 3) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // ==========================================
                // TAB 0: LIMITS, MODES & HARDWARE CONTROLS
                // ==========================================
                if (selectedTab == 0) {
                    // Lens Selection
                    Text(
                        text = "LENS SELECTION",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        lenses.filter { it.isVisible }.forEach { lens ->
                            val isCurrent = lens.uniqueKey == selectedLens?.uniqueKey
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isCurrent) RawAmber else RawSurfaceVariant)
                                    .border(
                                        1.dp,
                                        if (isCurrent) RawAmber else Color.White.copy(alpha = 0.2f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectLensForLimits(lens) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lens.label,
                                    color = if (isCurrent) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 1. Minimalist Slider: Max Auto ISO (up to 3200)
                    val isoSteps = CameraUtils.STANDARD_ISO_VALUES.filter { it <= 3200 }
                    val isAutoIso = currentMaxIso <= 0
                    val currentIsoIndex = if (isAutoIso) {
                        isoSteps.indexOf(1600).coerceAtLeast(0)
                    } else {
                        isoSteps.indexOfLast { it <= currentMaxIso }.let { if (it == -1) isoSteps.indexOf(1600) else it }
                    }.toFloat()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAutoIso) "Max Auto ISO: Auto (No Limit)" else "Max Auto ISO: ISO $currentMaxIso",
                            color = if (isAutoIso) Color.White.copy(alpha = 0.6f) else RawAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "AUTO",
                            color = if (isAutoIso) RawAmber else Color.White.copy(alpha = 0.5f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clickable {
                                    if (isAutoIso) onSelectMaxIso(1600) else onSelectMaxIso(0)
                                }
                                .padding(4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(RawDarkBackground.copy(alpha = 0.85f))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "50",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(28.dp)
                            )

                            Slider(
                                value = currentIsoIndex,
                                onValueChange = { floatVal ->
                                    val idx = floatVal.roundToInt().coerceIn(0, isoSteps.lastIndex)
                                    onSelectMaxIso(isoSteps[idx])
                                },
                                valueRange = 0f..(isoSteps.size - 1).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = if (isAutoIso) Color.Gray else RawAmber,
                                    activeTrackColor = if (isAutoIso) Color.Gray.copy(alpha = 0.4f) else RawAmber,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                                    .alpha(if (isAutoIso) 0.45f else 1f)
                            )

                            Text(
                                text = "3200",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(32.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 2. Minimalist Slider: Anti-Blur Shutter Speed (up to 30s)
                    val shutterSteps = CameraUtils.STANDARD_EXPOSURE_TIMES_NS
                    val isAutoShutter = currentAntiBlurShutterNs <= 0L
                    val currentShutterIndex = if (isAutoShutter) {
                        shutterSteps.indexOf(125_000_000L).coerceAtLeast(0)
                    } else {
                        shutterSteps.indexOfFirst { it >= currentAntiBlurShutterNs }.let {
                            if (it == -1) shutterSteps.indexOf(125_000_000L) else it
                        }
                    }.toFloat()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val shutterLabel = if (isAutoShutter) {
                            "Anti-Blur Limit: Auto (No Limit)"
                        } else {
                            "Anti-Blur Limit: ${CameraUtils.formatExposureSeconds(currentAntiBlurShutterNs)}"
                        }
                        Text(
                            text = shutterLabel,
                            color = if (isAutoShutter) Color.White.copy(alpha = 0.6f) else RawAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "AUTO",
                            color = if (isAutoShutter) RawAmber else Color.White.copy(alpha = 0.5f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clickable {
                                    if (isAutoShutter) onSelectAntiBlurShutter(125_000_000L) else onSelectAntiBlurShutter(0L)
                                }
                                .padding(4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(RawDarkBackground.copy(alpha = 0.85f))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "1/8k",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(32.dp)
                            )

                            Slider(
                                value = currentShutterIndex,
                                onValueChange = { floatVal ->
                                    val idx = floatVal.roundToInt().coerceIn(0, shutterSteps.lastIndex)
                                    onSelectAntiBlurShutter(shutterSteps[idx])
                                },
                                valueRange = 0f..(shutterSteps.size - 1).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = if (isAutoShutter) Color.Gray else RawAmber,
                                    activeTrackColor = if (isAutoShutter) Color.Gray.copy(alpha = 0.4f) else RawAmber,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                                    .alpha(if (isAutoShutter) 0.45f else 1f)
                            )

                            Text(
                                text = "30s",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(28.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 3. Reset Button directly beneath limits
                    Button(
                        onClick = onResetAllToDefaults,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red.copy(alpha = 0.2f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .testTag("reset_all_limits_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Reset limits",
                            tint = Color(0xFFFF6B6B),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reset All Limits to Defaults (Auto)",
                            color = Color(0xFFFF6B6B),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 7. Active Sensors / Lenses
                    Text(
                        text = "ACTIVE SENSORS",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        lenses.forEach { lens ->
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = RawSurfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${lens.label} • ${lens.details}",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )

                                    Switch(
                                        checked = lens.isVisible,
                                        onCheckedChange = { onToggleVisibility(lens.uniqueKey, it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = RawAmber)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 9. JSON Profiles
                    Text(
                        text = "JSON LIMIT PROFILES",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = RawSurfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Save Current Limits Configuration", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = profileNameInput,
                                    onValueChange = { profileNameInput = it },
                                    placeholder = { Text("Profile Name", fontSize = 11.sp, color = Color.Gray) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = RawAmber,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                        focusedContainerColor = RawDarkBackground,
                                        unfocusedContainerColor = RawDarkBackground
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        val name = profileNameInput.trim().ifEmpty {
                                            "Profile_${SimpleDateFormat("MMM_dd_HH_mm", Locale.US).format(Date())}"
                                        }
                                        onSaveProfile(name)
                                        profileNameInput = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Save, contentDescription = "Save", tint = Color.Black, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Save", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (savedProfiles.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            savedProfiles.forEach { profile ->
                                val isActive = profile.name == activeProfileName
                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = RawSurfaceVariant),
                                    modifier = Modifier.fillMaxWidth().border(
                                        width = if (isActive) 1.5.dp else 0.dp,
                                        color = if (isActive) RawAmber else Color.Transparent,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(profile.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            val dateStr = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US).format(Date(profile.timestamp))
                                            Text("Saved: $dateStr", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Button(
                                                onClick = { onLoadProfile(profile.name) },
                                                colors = ButtonDefaults.buttonColors(containerColor = if (isActive) RawDarkBackground else RawAmber),
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text(if (isActive) "Loaded" else "Load", color = if (isActive) RawAmber else Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }

                                            Spacer(modifier = Modifier.width(4.dp))

                                            IconButton(onClick = { onDeleteProfile(profile.name) }, modifier = Modifier.size(30.dp)) {
                                                Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ==========================================
                // TAB 1: REŽIMY (Timelapse, Self-Timer, AEB, Feedback)
                // ==========================================
                if (selectedTab == 1) {
                    Text(
                        text = "RAW TIMELAPSE & INTERVALOMETER",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = RawSurfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Storage & 95% Limit Safety",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = storageAvailableFormatted.ifEmpty { "Calculating..." },
                                    color = RawAmber,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "RAW DNG sequence preserves flicker-free exposure & focus lock. Max storage capped at 95% usage to protect device integrity.",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Interval between shots: ${timelapseIntervalSeconds}s",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                (3..10).forEach { sec ->
                                    val isSelected = timelapseIntervalSeconds == sec
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSelected) RawAmber else RawDarkBackground)
                                            .border(1.dp, if (isSelected) RawAmber else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                            .clickable { onChangeTimelapseInterval(sec) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${sec}s",
                                            color = if (isSelected) Color.Black else Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = "Max Duration Limit",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val durations = listOf(0, 5, 15, 30, 60, 120)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                durations.forEach { mins ->
                                    val isSelected = timelapseDurationMinutes == mins
                                    val label = if (mins == 0) "∞" else "${mins}m"
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSelected) RawAmber else RawDarkBackground)
                                            .border(1.dp, if (isSelected) RawAmber else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                            .clickable { onChangeTimelapseDuration(mins) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (isSelected) Color.Black else Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "SELF-TIMER",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = RawSurfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Countdown: ${timerDurationSeconds}s",
                                    color = RawAmber,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )

                                OutlinedTextField(
                                    value = timerInput,
                                    onValueChange = { newVal ->
                                        timerInput = newVal.filter { it.isDigit() }.take(2)
                                        val num = timerInput.toIntOrNull()
                                        if (num != null && num in 1..60) {
                                            onChangeTimerDuration(num)
                                        }
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = RawAmber,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                                        focusedContainerColor = RawDarkBackground,
                                        unfocusedContainerColor = RawDarkBackground
                                    ),
                                    modifier = Modifier.width(64.dp).height(46.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Slider(
                                value = timerDurationSeconds.toFloat(),
                                onValueChange = { floatVal ->
                                    val sec = floatVal.roundToInt().coerceIn(1, 60)
                                    onChangeTimerDuration(sec)
                                    timerInput = sec.toString()
                                },
                                valueRange = 1f..60f,
                                colors = SliderDefaults.colors(
                                    thumbColor = RawAmber,
                                    activeTrackColor = RawAmber,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                                ),
                                modifier = Modifier.fillMaxWidth().height(26.dp)
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Audio Countdown Beeps", color = Color.White, fontSize = 11.sp)
                                Switch(
                                    checked = isTimerBeepEnabled,
                                    onCheckedChange = { onToggleTimerBeep(it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = RawAmber)
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("LED Torch Blinking with Beeps", color = Color.White, fontSize = 11.sp)
                                Switch(
                                    checked = isTimerFlashBlinkEnabled,
                                    onCheckedChange = { onToggleTimerFlashBlink(it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = RawAmber)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "AUTO EXPOSURE BRACKETING (AEB)",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = RawSurfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Exposure Step (3-shot sequence: -EV, 0, +EV):",
                                color = Color.White,
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val bracketingSteps = listOf(0.3f, 0.7f, 1.0f, 1.5f, 2.0f, 3.0f)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                bracketingSteps.forEach { step ->
                                    val isSelected = abs(bracketingEvStep - step) < 0.05f
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSelected) RawAmber else RawDarkBackground)
                                            .border(1.dp, if (isSelected) RawAmber else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                            .clickable { onChangeBracketingEvStep(step) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "±${step}",
                                            color = if (isSelected) Color.Black else Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "SHUTTER & FEEDBACK",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = RawSurfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Shutter Vibration", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Disabling prevents micro-shake during capture", color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp)
                                }
                                Switch(
                                    checked = isShutterVibrationEnabled,
                                    onCheckedChange = { onToggleShutterVibration(it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = RawAmber)
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("White Screen Exposure Flash", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Visual feedback upon shutter release", color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp)
                                }
                                Switch(
                                    checked = isShutterFlashScreenEnabled,
                                    onCheckedChange = { onToggleShutterFlashScreen(it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = RawAmber)
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Control Haptics", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Vibration for sliders and buttons", color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp)
                                }
                                Switch(
                                    checked = isControlHapticsEnabled,
                                    onCheckedChange = { onToggleControlHaptics(it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = RawAmber)
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Focus Ring Haptics", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Soft tick when the 1:1 focus ring hits its limit", color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp)
                                }
                                Switch(
                                    checked = isFocusRingHapticsEnabled,
                                    onCheckedChange = { onToggleFocusRingHaptics(it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = RawAmber)
                                )
                            }
                        }
                    }
                }

                // ==========================================
                // TAB 2: USER GUIDE & QUICK REFERENCE
                // ==========================================
                if (selectedTab == 2) {
                    GuideCard(
                        icon = Icons.Default.CameraAlt,
                        title = "Pure RAW Photography",
                        summary = "Uncompressed, single-frame 16-bit DNG capture directly from the hardware sensor. PureRAW bypasses Samsung multi-frame noise reduction, artificial smoothing, and tone mapping."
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

                // ==========================================
                // TAB 3: DIAGNOSTICS & SYSTEM LOGS
                // ==========================================
                if (selectedTab == 3) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = RawSurfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Last Exposure Hardware Evaluation", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(CameraDiagnostics.lastEvaluationSummary, color = RawAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace, lineHeight = 16.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = RawDarkBackground),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(220.dp).padding(8.dp).verticalScroll(rememberScrollState())
                        ) {
                            Text(logText, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, lineHeight = 14.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                            Icon(imageVector = Icons.Default.ContentCopy, contentDescription = "Copy", tint = Color.Black, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (copiedNotice) "Copied!" else "Copy", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                val currentLog = CameraDiagnostics.getLogContent(context)
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, currentLog)
                                    type = "text/plain"
                                }
                                val shareIntent = Intent.createChooser(sendIntent, "Share Diagnostics Log")
                                context.startActivity(shareIntent)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RawSurfaceVariant),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.size(14.dp))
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
                            Icon(imageVector = Icons.Default.Delete, contentDescription = "Clear", tint = Color(0xFFFF6B6B), modifier = Modifier.size(14.dp))
                        }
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
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = RawSurfaceVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(RawDarkBackground),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = RawAmber,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = summary,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}