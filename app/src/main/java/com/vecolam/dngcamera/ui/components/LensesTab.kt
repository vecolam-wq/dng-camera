package com.vecolam.dngcamera.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vecolam.dngcamera.data.DISTANCE_CALIBRATION_SLOTS
import com.vecolam.dngcamera.data.FocusCalPoint
import com.vecolam.dngcamera.data.LensConfig
import com.vecolam.dngcamera.data.LensEntry
import com.vecolam.dngcamera.data.SensorSpec
import com.vecolam.dngcamera.model.CameraSensorInfo
import com.vecolam.dngcamera.ui.theme.RawAmber
import com.vecolam.dngcamera.ui.theme.RawDarkBackground
import com.vecolam.dngcamera.ui.theme.RawSurfaceDark
import com.vecolam.dngcamera.ui.theme.RawSurfaceVariant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Functions of the Lenses tab (grouped so the settings dialog doesn't have dozens of parameters). */
class LensIo(
    val entries: () -> List<LensEntry> = { emptyList() },
    val scan: () -> List<SensorSpec> = { emptyList() },
    val specForId: (String) -> SensorSpec? = { null },
    val update: (LensEntry) -> Unit = {},
    val add: (SensorSpec, String) -> Unit = { _, _ -> },
    val remove: (String) -> Unit = {},
    val resetToAuto: () -> Unit = {},
    /** Distance calibration of a lens: all points (slot = null) or just one point. */
    val calibrate: (String, Int?) -> Unit = { _, _ -> }
)

private sealed interface LensAction {
    data class Edit(val entry: LensEntry) : LensAction
    data class ScanResults(val sensors: List<SensorSpec>, val pickFor: LensEntry? = null) : LensAction
    data class Name(val sensor: SensorSpec) : LensAction
    data object AddById : LensAction
    data object ConfirmReset : LensAction
    /** Confirmation of an action that deletes or overwrites a calibration (a stray tap must not destroy it). */
    data class Confirm(val title: String, val message: String, val label: String, val danger: Boolean, val run: () -> Unit) : LensAction
}

/** Stops of the closest focus slider in centimeters. */
private val CLOSE_FOCUS_STOPS_CM = listOf(2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 17, 20, 25, 30, 40, 50, 60, 80, 100)

private fun cmLabel(dpt: Float): String = if (dpt > 0f) "${(100f / dpt).roundToInt()} cm" else "fixed"

@Composable
internal fun LensesTab(
    lenses: List<CameraSensorInfo>,
    onToggleVisibility: (String, Boolean) -> Unit,
    io: LensIo,
    sections: OpenSection,
    scrollState: ScrollState,
    modifier: Modifier = Modifier
) {
    var action by remember { mutableStateOf<LensAction?>(null) }
    val entries = remember(lenses) { io.entries() }
    // A sensor without RAW may freeze or give bad photos: the app asks before adding it
    fun afterRawCheck(sensor: SensorSpec, next: () -> LensAction) {
        action = if (sensor.hasRaw) next() else LensAction.Confirm(
            "Sensor ${sensor.id} doesn't report RAW",
            "DNG Camera takes only RAW photos. This sensor may give no image, freeze, or save wrong photos. Add it anyway?",
            "Add anyway", danger = true
        ) { action = next() }
    }

    // The header and the buttons at the bottom stay put, only the lens list scrolls
    Column(modifier = modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionHeader("MY LENSES", first = true)
        HelpHint("Lenses", HelpTexts.LENSES)
    }
    Column(
        modifier = Modifier.weight(1f, fill = false).verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        lenses.forEach { lens ->
            val entry = entries.find { it.key == lens.uniqueKey } ?: return@forEach
            val sectionId = "lens_${lens.uniqueKey}"
            LensCard(
                lens = lens,
                isOpen = sections.id == sectionId,
                onOpenToggle = { sections.onToggle(sectionId) },
                onToggle = { onToggleVisibility(lens.uniqueKey, it) },
                onEdit = { action = LensAction.Edit(entry) },
                onCloseFocusChange = { cm -> io.update(entry.copy(closeFocusCm = cm)) },
                onCalibrate = {
                    if (entry.distanceCalibration.isEmpty()) io.calibrate(entry.key, null)
                    else action = LensAction.Confirm(
                        "Measure closest focus of ${lens.label} again?", "The current measurement is replaced.",
                        "Measure", danger = false
                    ) { io.calibrate(entry.key, null) }
                },
                onResetCalibration = {
                    action = LensAction.Confirm(
                        "Reset closest focus of ${lens.label}?", "The measured closest focus of this lens is deleted.",
                        "Reset", danger = true
                    ) { io.update(entry.copy(distanceCalibration = emptyList())) }
                },
                onExposureSimScale = { scale -> io.update(entry.copy(exposureSimScale = scale.takeIf { abs(it - 1f) >= 0.01f })) }
            )
        }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsButton(
            onClick = { action = LensAction.ScanResults(io.scan()) },
            colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f)
        ) { Text("Scan sensors", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        SettingsButton(
            onClick = { action = LensAction.AddById },
            colors = ButtonDefaults.buttonColors(containerColor = RawDarkBackground),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f)
        ) { Text("+ Add by ID", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
    }
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "Reset to automatic setup",
        color = DangerText,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable { action = LensAction.ConfirmReset }
            .padding(vertical = 8.dp)
    )
    }

    when (val a = action) {
        null -> Unit
        is LensAction.Edit -> LensEditDialog(
            entry = a.entry,
            sensor = remember(a) { io.specForId(a.entry.cameraId) },
            canRemove = entries.size > 1,
            onChangeSensor = { action = LensAction.ScanResults(io.scan(), pickFor = a.entry) },
            onSave = { io.update(it); action = null },
            onRemove = { io.remove(a.entry.key); action = null },
            onClose = { action = null }
        )
        is LensAction.ScanResults -> ScanResultsDialog(
            sensors = a.sensors,
            usedIds = entries.map { it.cameraId }.toSet(),
            isPicking = a.pickFor != null,
            onPick = { sensor ->
                val target = a.pickFor
                afterRawCheck(sensor) {
                    if (target != null) LensAction.Edit(target.copy(cameraId = sensor.id, parentId = sensor.parentId))
                    else LensAction.Name(sensor)
                }
            },
            onClose = { action = a.pickFor?.let { LensAction.Edit(it) } }
        )
        is LensAction.Name -> {
            var name by remember(a) { mutableStateOf("") }
            ConfirmDialog(
                title = "Add sensor ${a.sensor.id}",
                message = LensConfig.describe(a.sensor) + ". The name appears on the lens button.",
                confirmLabel = "Add",
                onConfirm = {
                    io.add(a.sensor, name.trim().ifEmpty { "ID ${a.sensor.id}" })
                    action = null
                },
                onDismiss = { action = null }
            ) {
                AppTextField(value = name, onValueChange = { name = it.take(6) }, placeholder = "e.g. 3x, Macro")
            }
        }
        LensAction.AddById -> {
            var idText by remember { mutableStateOf("") }
            var error by remember { mutableStateOf<String?>(null) }
            ConfirmDialog(
                title = "Add sensor by ID",
                message = "For sensors the scan does not find. Enter the camera ID number.",
                confirmLabel = "Find",
                onConfirm = {
                    val sensor = io.specForId(idText)
                    if (sensor != null) afterRawCheck(sensor) { LensAction.Name(sensor) }
                    else error = "This phone has no sensor with ID “${idText.trim()}”."
                },
                onDismiss = { action = null }
            ) {
                AppTextField(value = idText, onValueChange = { idText = it; error = null }, placeholder = "Camera ID")
                error?.let { Text(it, color = DangerText, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
        LensAction.ConfirmReset -> ConfirmDialog(
            title = "Reset lens setup?",
            message = "Your lens names, sensors and closest-focus values are replaced by an automatic setup for this phone.",
            confirmLabel = "Reset",
            danger = true,
            onConfirm = { io.resetToAuto(); action = null },
            onDismiss = { action = null }
        )
        is LensAction.Confirm -> ConfirmDialog(
            title = a.title,
            message = a.message,
            confirmLabel = a.label,
            danger = a.danger,
            onConfirm = { action = null; a.run() },
            onDismiss = { action = null }
        )
    }
}

@Composable
private fun LensCard(
    lens: CameraSensorInfo,
    isOpen: Boolean,
    onOpenToggle: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onCloseFocusChange: (Int?) -> Unit,
    onCalibrate: () -> Unit,
    onResetCalibration: () -> Unit,
    onExposureSimScale: (Float) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RawSurfaceVariant)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenToggle),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = DimText,
                modifier = Modifier.size(20.dp).rotate(if (isOpen) 0f else -90f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .heightIn(min = 30.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(RawDarkBackground)
                    .border(1.dp, RawAmber, RoundedCornerShape(15.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(lens.label, color = RawAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(lens.details, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                val via = lens.logicalParentId?.let { " · via camera $it" } ?: ""
                val calibration = when (lens.focusCalibration) {
                    2 -> " · calibrated"
                    1 -> " · approx."
                    else -> " · uncalibrated"
                }.takeIf { lens.sensorMinFocusDpt > 0f } ?: ""
                Text(String.format(Locale.US, "≈ %.0f mm equiv.%s%s", lens.equivalentMm, via, calibration), color = DimText, fontSize = 10.sp)
            }
            Switch(
                checked = lens.isVisible,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = RawAmber)
            )
        }
        if (!isOpen) return@Column
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(RawDarkBackground)
                .clickable(onClick = onEdit)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Name and sensor", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("Edit", color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        if (lens.sensorMinFocusDpt > 0f) {
            CloseFocusControl(
                closeFocusCm = lens.closeFocusCm,
                sensorMinDpt = lens.sensorMinFocusDpt,
                onChange = onCloseFocusChange
            )
            DistanceCalibrationRow(
                isCalibrated = lens.distanceCalibration.isNotEmpty(),
                onCalibrate = onCalibrate,
                onReset = onResetCalibration
            )
        }
        ExposurePreviewRow(scale = lens.exposureSimScale, onScale = onExposureSimScale)
    }
}

/**
 * Exposure simulation strength in the viewfinder for this lens: some phones show a dark signal brighter than
 * the photo will be. It changes only by dragging (a tap on the bar changes nothing) and is saved on release.
 */
@Composable
private fun ExposurePreviewRow(scale: Float, onScale: (Float) -> Unit) {
    var dragScale by remember(scale) { mutableStateOf(scale) }
    // Number of changes during one touch: a tap on the bar gives at most two, dragging more
    var changeCount by remember { mutableIntStateOf(0) }
    val isPhysical = abs(dragScale - 1f) < 0.01f
    Spacer(modifier = Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Exposure preview", color = Color.White, fontSize = 11.sp)
        HelpHint("Exposure preview", HelpTexts.EXPOSURE_PREVIEW)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = if (isPhysical) "1.0× (physical)" else String.format(Locale.US, "%.1f×", dragScale),
            color = if (isPhysical) DimText else RawAmber,
            fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
        )
    }
    ThinCameraSlider(
        value = dragScale,
        onValueChange = { changeCount++; dragScale = (it * 10f).roundToInt() / 10f },
        onValueChangeFinished = {
            if (changeCount > 2) onScale(dragScale) else dragScale = scale
            changeCount = 0
        },
        valueRange = ExposureSimulation.MIN_SCALE..ExposureSimulation.MAX_SCALE,
        steps = ((ExposureSimulation.MAX_SCALE - ExposureSimulation.MIN_SCALE) * 10f).roundToInt() - 1,
        modifier = Modifier.fillMaxWidth().height(28.dp)
    )
}

/** Measuring the closest focus in the loupe (the manual focus limit and the flower end of the loupe scale). */
@Composable
private fun DistanceCalibrationRow(
    isCalibrated: Boolean,
    onCalibrate: () -> Unit,
    onReset: () -> Unit
) {
    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsButton(
            onClick = onCalibrate,
            colors = ButtonDefaults.buttonColors(containerColor = RawDarkBackground),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f)
        ) { Text(if (isCalibrated) "Measure again" else "Measure closest focus", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        if (isCalibrated) {
            SettingsButton(
                onClick = onReset,
                colors = ButtonDefaults.buttonColors(containerColor = RawDarkBackground),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) { Text("Reset measurement", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Closest focus: slider with stops in cm and a way back to the sensor value. */
@Composable
private fun CloseFocusControl(closeFocusCm: Int?, sensorMinDpt: Float, onChange: (Int?) -> Unit) {
    val sensorLabel = cmLabel(sensorMinDpt)
    val usesSensor = closeFocusCm == null
    val haptic = LocalHapticFeedback.current
    val shownCm = closeFocusCm ?: (100f / sensorMinDpt).roundToInt()
    val index = CLOSE_FOCUS_STOPS_CM.indices.minBy { abs(CLOSE_FOCUS_STOPS_CM[it] - shownCm) }
    var dragIndex by remember(closeFocusCm, sensorMinDpt) { mutableStateOf(index) }
    // Only by dragging: a tap on the bar gives at most two changes and doesn't change the value
    var changeCount by remember { mutableIntStateOf(0) }

    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Closest focus", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(
            // A calibrated value between two stops is shown exactly until the slider is moved
            text = when {
                usesSensor -> "Sensor: $sensorLabel"
                dragIndex == index -> "$closeFocusCm cm"
                else -> "${CLOSE_FOCUS_STOPS_CM[dragIndex]} cm"
            },
            color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
        )
    }
    // The same slider as the others in the settings
    ThinCameraSlider(
        value = dragIndex.toFloat(),
        onValueChange = {
            changeCount++
            val next = it.roundToInt().coerceIn(0, CLOSE_FOCUS_STOPS_CM.lastIndex)
            if (next != dragIndex && changeCount > 2 && SliderHaptics.enabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            dragIndex = next
        },
        // A change reopens the camera, so it is saved only when the slider is released
        onValueChangeFinished = {
            if (changeCount > 2) onChange(CLOSE_FOCUS_STOPS_CM[dragIndex]) else dragIndex = index
            changeCount = 0
        },
        valueRange = 0f..CLOSE_FOCUS_STOPS_CM.lastIndex.toFloat(),
        modifier = Modifier.fillMaxWidth().height(28.dp)
    )
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${CLOSE_FOCUS_STOPS_CM.first()} cm", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        Spacer(modifier = Modifier.weight(1f))
        if (!usesSensor) {
            Text(
                text = "Use sensor value ($sensorLabel)",
                color = RawAmber,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onChange(null) }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
            Spacer(modifier = Modifier.weight(1f))
        }
        Text("1 m", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun LensEditDialog(
    entry: LensEntry,
    sensor: SensorSpec?,
    canRemove: Boolean,
    onChangeSensor: () -> Unit,
    onSave: (LensEntry) -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit
) {
    var label by remember(entry) { mutableStateOf(entry.label) }
    BottomSheetDialog(onDismiss = onClose) {
        Text("Edit lens", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Name on the lens button", color = DimText, fontSize = 10.sp)
        AppTextField(value = label, onValueChange = { label = it.take(6) }, placeholder = "e.g. 3x")
        Spacer(modifier = Modifier.height(10.dp))
        Text("Sensor", color = DimText, fontSize = 10.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(RawDarkBackground)
                .clickable(onClick = onChangeSensor)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val text = sensor?.let { "ID ${it.id} · ${LensConfig.describe(it)}" } ?: "ID ${entry.cameraId} · not available"
            Text(text, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("Change", color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (canRemove) {
                Text(
                    text = "Remove",
                    color = DangerText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onRemove).padding(8.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            SettingsButton(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = RawSurfaceVariant),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Cancel", color = Color.White, fontSize = 12.sp) }
            Spacer(modifier = Modifier.width(8.dp))
            SettingsButton(
                onClick = { onSave(entry.copy(label = label.trim().ifEmpty { entry.label })) },
                colors = ButtonDefaults.buttonColors(containerColor = RawAmber),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Save", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ScanResultsDialog(
    sensors: List<SensorSpec>,
    usedIds: Set<String>,
    isPicking: Boolean,
    onPick: (SensorSpec) -> Unit,
    onClose: () -> Unit
) {
    AppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = RawSurfaceDark,
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 720.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Scan results", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("IDs 0–99 · ${sensors.size} sensors found", color = RawAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "DIRECT = always this sensor. AUTO = the phone may silently switch to another lens. " +
                        if (isPicking) "Tap a sensor to use it." else "Tap a sensor to add it.",
                    color = DimText, fontSize = 10.sp, lineHeight = 14.sp
                )
                Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    listOf(false to "BACK", true to "FRONT").forEach { (front, title) ->
                        val group = sensors.filter { it.isFront == front }.sortedBy { it.equivalentMm }
                        if (group.isNotEmpty()) {
                            SectionHeader(title)
                            SettingsCard {
                                group.forEachIndexed { i, sensor ->
                                    SensorRow(sensor, inUse = sensor.id in usedIds, onClick = { onPick(sensor) })
                                    if (i < group.lastIndex) {
                                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    SettingsButton(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(containerColor = RawSurfaceVariant),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Close", color = Color.White, fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun SensorRow(sensor: SensorSpec, inUse: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(sensor.id, color = RawAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.width(34.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                String.format(Locale.US, "%.1f mm · ≈ %.0f mm equiv.", sensor.focalMm, sensor.equivalentMm),
                color = Color.White, fontSize = 11.sp
            )
            val details = buildList {
                add(if (sensor.hasRaw) "RAW ${sensor.rawWidth}×${sensor.rawHeight}" else "no RAW")
                add(if (sensor.hasFocus) "focus ${cmLabel(sensor.minFocusDpt)}" else "fixed focus")
                if (sensor.parentId != null) add("via camera ${sensor.parentId}")
                if (!sensor.isPublic && sensor.parentId == null) add("hidden")
                if (inUse) add("in use")
            }
            Text(details.joinToString(" · "), color = DimText, fontSize = 10.sp)
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (sensor.switchesLenses) "AUTO" else "DIRECT",
            color = if (sensor.switchesLenses) RawAmber else Color(0xFF22C55E),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
