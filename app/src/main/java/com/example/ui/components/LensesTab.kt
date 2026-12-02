package com.example.ui.components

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
import com.example.data.DISTANCE_CALIBRATION_SLOTS
import com.example.data.FocusCalPoint
import com.example.data.LensConfig
import com.example.data.LensEntry
import com.example.data.SensorSpec
import com.example.model.CameraSensorInfo
import com.example.ui.theme.RawAmber
import com.example.ui.theme.RawDarkBackground
import com.example.ui.theme.RawSurfaceDark
import com.example.ui.theme.RawSurfaceVariant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Funkcie karty Lenses (spojené, aby dialóg nastavení nemal desiatky parametrov). */
class LensIo(
    val entries: () -> List<LensEntry> = { emptyList() },
    val scan: () -> List<SensorSpec> = { emptyList() },
    val specForId: (String) -> SensorSpec? = { null },
    val update: (LensEntry) -> Unit = {},
    val add: (SensorSpec, String) -> Unit = { _, _ -> },
    val remove: (String) -> Unit = {},
    val resetToAuto: () -> Unit = {},
    /** Kalibrácia vzdialeností objektívu: všetky body (slot = null) alebo iba jeden bod. */
    val calibrate: (String, Int?) -> Unit = { _, _ -> }
)

private sealed interface LensAction {
    data class Edit(val entry: LensEntry) : LensAction
    data class ScanResults(val sensors: List<SensorSpec>, val pickFor: LensEntry? = null) : LensAction
    data class Name(val sensor: SensorSpec) : LensAction
    data object AddById : LensAction
    data object ConfirmReset : LensAction
    /** Potvrdenie akcie, ktorá zmaže alebo prepíše kalibráciu (náhodné ťuknutie ju nesmie zničiť). */
    data class Confirm(val title: String, val message: String, val label: String, val danger: Boolean, val run: () -> Unit) : LensAction
}

/** Zastávky slidera najbližšieho ostrenia v centimetroch. */
private val CLOSE_FOCUS_STOPS_CM = listOf(5, 6, 7, 8, 9, 10, 12, 15, 20, 25, 30, 40, 50, 60, 80, 100)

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
    // Snímač bez RAW môže zamrznúť alebo dať zlé fotky: pred pridaním sa appka opýta
    fun afterRawCheck(sensor: SensorSpec, next: () -> LensAction) {
        action = if (sensor.hasRaw) next() else LensAction.Confirm(
            "Sensor ${sensor.id} doesn't report RAW",
            "DNG Camera takes only RAW photos. This sensor may give no image, freeze, or save wrong photos. Add it anyway?",
            "Add anyway", danger = true
        ) { action = next() }
    }

    // Hlavička a tlačidlá dole stoja, roluje iba zoznam objektívov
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
                        "Calibrate all points of ${lens.label}?", "All points of the current distance calibration are measured again.",
                        "Calibrate", danger = false
                    ) { io.calibrate(entry.key, null) }
                },
                onCalibratePoint = { slot ->
                    if (entry.distanceCalibration.none { it.slot == slot }) io.calibrate(entry.key, slot)
                    else action = LensAction.Confirm(
                        "Recalibrate point ${slot + 1} of ${lens.label}?", "Only this point is measured again, the others stay.",
                        "Calibrate", danger = false
                    ) { io.calibrate(entry.key, slot) }
                },
                onResetCalibration = {
                    action = LensAction.Confirm(
                        "Reset distances of ${lens.label}?", "The distance calibration of this lens is deleted.",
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
    onCalibratePoint: (Int) -> Unit,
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
                points = lens.distanceCalibration,
                onCalibrate = onCalibrate,
                onCalibratePoint = onCalibratePoint,
                onReset = onResetCalibration
            )
        }
        ExposurePreviewRow(scale = lens.exposureSimScale, onScale = onExposureSimScale)
    }
}

/**
 * Sila simulácie expozície v hľadáčiku pre tento objektív: niektoré telefóny tmavý signál zobrazia svetlejší, než
 * zodpovedá fotke. Mení sa iba ťahaním (ťuknutie na lištu nič nezmení), uloží sa po pustení.
 */
@Composable
private fun ExposurePreviewRow(scale: Float, onScale: (Float) -> Unit) {
    var dragScale by remember(scale) { mutableStateOf(scale) }
    // Počet zmien počas jedného dotyku: ťuknutie na lištu dá najviac dve, ťahanie viac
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

/**
 * Kalibrácia vzdialeností: body s trvalým číslom (1 = najbližšie ostrenie). Ťuknutie na bod prekalibruje iba ten bod,
 * „Calibrate all“ všetky. Samotná kalibrácia beží v hľadáčiku.
 */
@Composable
private fun DistanceCalibrationRow(
    points: List<FocusCalPoint>,
    onCalibrate: () -> Unit,
    onCalibratePoint: (Int) -> Unit,
    onReset: () -> Unit
) {
    val isCalibrated = points.isNotEmpty()
    Spacer(modifier = Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Distances", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
        if (!isCalibrated) Text("Not calibrated", color = DimText, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
    if (isCalibrated) {
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (0 until DISTANCE_CALIBRATION_SLOTS).forEach { slot ->
                val point = points.find { it.slot == slot }
                val label = point?.takeIf { it.realDpt > 0f }?.let { formatCalibrationCm((1000f / it.realDpt).roundToInt() / 10f) } ?: "—"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(RawDarkBackground)
                        .border(1.dp, if (point != null) RawAmber.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                        .clickable { onCalibratePoint(slot) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Číslo bodu tlmene, vzdialenosť výrazne; bez oddeľovača, aby sa zmestilo aj „1.65 m“
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = DimText, fontWeight = FontWeight.Normal)) { append("${slot + 1} ") }
                            append(label)
                        },
                        color = if (point != null) RawAmber else DimText,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false
                    )
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsButton(
            onClick = onCalibrate,
            colors = ButtonDefaults.buttonColors(containerColor = RawDarkBackground),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f)
        ) { Text(if (isCalibrated) "Calibrate all" else "Calibrate distances", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        if (isCalibrated) {
            SettingsButton(
                onClick = onReset,
                colors = ButtonDefaults.buttonColors(containerColor = RawDarkBackground),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) { Text("Reset calibration", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Najbližšie ostrenie: slider so zastávkami v cm a návrat na hodnotu snímača. */
@Composable
private fun CloseFocusControl(closeFocusCm: Int?, sensorMinDpt: Float, onChange: (Int?) -> Unit) {
    val sensorLabel = cmLabel(sensorMinDpt)
    val usesSensor = closeFocusCm == null
    val haptic = LocalHapticFeedback.current
    val shownCm = closeFocusCm ?: (100f / sensorMinDpt).roundToInt()
    val index = CLOSE_FOCUS_STOPS_CM.indices.minBy { abs(CLOSE_FOCUS_STOPS_CM[it] - shownCm) }
    var dragIndex by remember(closeFocusCm, sensorMinDpt) { mutableStateOf(index) }
    // Iba ťahaním: ťuknutie na lištu dá najviac dve zmeny a hodnotu nezmení
    var changeCount by remember { mutableIntStateOf(0) }

    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Closest focus", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(
            text = if (usesSensor) "Sensor: $sensorLabel" else "${CLOSE_FOCUS_STOPS_CM[dragIndex]} cm",
            color = RawAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
        )
    }
    // Rovnaký slider ako ostatné v nastaveniach
    ThinCameraSlider(
        value = dragIndex.toFloat(),
        onValueChange = {
            changeCount++
            val next = it.roundToInt().coerceIn(0, CLOSE_FOCUS_STOPS_CM.lastIndex)
            if (next != dragIndex && changeCount > 2 && SliderHaptics.enabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            dragIndex = next
        },
        // Zmena otvorí kameru znova, preto sa uloží až po pustení slidera
        onValueChangeFinished = {
            if (changeCount > 2) onChange(CLOSE_FOCUS_STOPS_CM[dragIndex]) else dragIndex = index
            changeCount = 0
        },
        valueRange = 0f..CLOSE_FOCUS_STOPS_CM.lastIndex.toFloat(),
        modifier = Modifier.fillMaxWidth().height(28.dp)
    )
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("5 cm", color = DimText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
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
