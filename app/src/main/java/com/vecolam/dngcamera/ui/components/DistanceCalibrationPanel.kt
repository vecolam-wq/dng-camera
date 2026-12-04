package com.vecolam.dngcamera.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.vecolam.dngcamera.R
import com.vecolam.dngcamera.camera.DISTANCE_CALIBRATION_TARGETS_CM
import com.vecolam.dngcamera.camera.DistanceCalibrationSession
import com.vecolam.dngcamera.ui.theme.RawAmber
import com.vecolam.dngcamera.ui.theme.RawDarkBackground
import kotlinx.coroutines.delay
import java.util.Locale

/** Distance calibration: replaces the controls below the viewfinder, so the image and the loupe stay free. */
@Composable
fun DistanceCalibrationPanel(
    session: DistanceCalibrationSession,
    readReportedDpt: () -> Float?,
    onSavePoint: (Float) -> Unit,
    onSkip: () -> Unit,
    onCancel: () -> Unit,
    onRedo: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    var reportedDpt by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            reportedDpt = readReportedDpt()
            delay(150)
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (session.isSummary) {
            CalibrationSummary(session, onCancel, onRedo, onFinish)
        } else {
            CalibrationStep(session, reportedDpt, onSavePoint, onSkip, onCancel)
        }
    }
}

@Composable
private fun CalibrationStep(
    session: DistanceCalibrationSession,
    reportedDpt: Float?,
    onSavePoint: (Float) -> Unit,
    onSkip: () -> Unit,
    onCancel: () -> Unit
) {
    val target = DISTANCE_CALIBRATION_TARGETS_CM[session.step]
    // When a single point is recalibrated, its current distance is offered
    val initialCm = session.results.getOrNull(session.step)?.realCm ?: target
    if (session.results.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        session.results.indices.forEach { i ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (session.singleSlot?.let { it == i } ?: (i <= session.step)) RawAmber else Color.White.copy(alpha = 0.15f))
            )
        }
    }
    val closestWord = stringResource(R.string.calibration_closest_word)
    Text(
        text = if (session.results.size == 1) stringResource(R.string.calibration_closest_title, session.lensLabel)
            else stringResource(
                R.string.calibration_point_title,
                session.step + 1,
                if (target == null) closestWord else formatCalibrationCm(initialCm ?: target),
                session.lensLabel
            ),
        color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold
    )
    Text(
        text = if (target == null) {
            stringResource(R.string.calibration_closest_instruction)
        } else {
            stringResource(R.string.calibration_target_instruction, formatCalibrationCm(target))
        },
        color = DimText, fontSize = 11.sp, lineHeight = 15.sp
    )
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.calibration_phone_says), color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(
            text = reportedDpt?.let { String.format(Locale.US, "%.2f dpt", it) } ?: "--",
            color = RawAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
        )
    }
    var input by remember(session.step) { mutableStateOf(initialCm?.let { formatCalibrationInput(it) } ?: "") }
    val measuredCm = input.replace(',', '.').toFloatOrNull()?.takeIf { it in 1f..10_000f }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.calibration_measured), color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
        OutlinedTextField(
            value = input,
            onValueChange = { value -> input = value.filter { it.isDigit() || it == '.' || it == ',' }.take(6) },
            singleLine = true,
            suffix = { Text("cm", color = DimText, fontSize = 12.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            colors = appTextFieldColors(),
            textStyle = TextStyle(fontSize = 14.sp, fontFamily = FontFamily.Monospace, color = Color.White),
            modifier = Modifier.width(130.dp).heightIn(min = 52.dp)
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        PanelButton(stringResource(R.string.action_cancel), primary = false, modifier = Modifier.weight(1f), onClick = onCancel)
        if (session.singleSlot == null) PanelButton(stringResource(R.string.action_skip), primary = false, modifier = Modifier.weight(1f), onClick = onSkip)
    }
    PanelButton(
        text = stringResource(R.string.calibration_save_point),
        primary = true,
        enabled = measuredCm != null && reportedDpt != null,
        modifier = Modifier.fillMaxWidth(),
        onClick = { measuredCm?.let(onSavePoint) }
    )
    session.error?.let { Text(it, color = DangerText, fontSize = 11.sp) }
}

@Composable
private fun CalibrationSummary(
    session: DistanceCalibrationSession,
    onCancel: () -> Unit,
    onRedo: () -> Unit,
    onFinish: () -> Unit
) {
    Text(stringResource(R.string.calibration_summary_title, session.lensLabel), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.calibration_summary_real), color = DimText, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.calibration_summary_phone_said), color = DimText, fontSize = 11.sp)
    }
    val closestWordCap = stringResource(R.string.calibration_closest_word_cap)
    val skippedLabel = stringResource(R.string.calibration_summary_skipped)
    session.results.forEachIndexed { i, result ->
        val target = DISTANCE_CALIBRATION_TARGETS_CM[i]
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = result?.let { formatCalibrationCm(it.realCm) } ?: target?.let { formatCalibrationCm(it) } ?: closestWordCap,
                color = if (result != null) Color.White else DimText,
                fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = result?.let { String.format(Locale.US, "%.2f dpt", it.reportedDpt) } ?: skippedLabel,
                color = if (result != null) RawAmber else DimText,
                fontSize = 12.sp, fontFamily = FontFamily.Monospace
            )
        }
    }
    val minCm = session.results.firstOrNull()?.realCm
    Text(
        text = if (minCm != null) {
            stringResource(R.string.calibration_summary_new_min, formatCalibrationCm(minCm))
        } else {
            stringResource(R.string.calibration_summary_keep_min)
        },
        color = DimText, fontSize = 11.sp, lineHeight = 15.sp
    )
    session.error?.let { Text(it, color = DangerText, fontSize = 11.sp) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        PanelButton(stringResource(R.string.action_cancel), primary = false, modifier = Modifier.weight(1f), onClick = onCancel)
        PanelButton(stringResource(R.string.action_redo), primary = false, modifier = Modifier.weight(1f), onClick = onRedo)
        PanelButton(stringResource(R.string.action_save), primary = true, modifier = Modifier.weight(1.4f), onClick = onFinish)
    }
}

@Composable
private fun PanelButton(
    text: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(if (primary && enabled) RawAmber else RawDarkBackground)
            .border(1.dp, if (primary) RawAmber.copy(alpha = if (enabled) 1f else 0.4f) else Color.White.copy(alpha = 0.2f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = when {
                primary && enabled -> Color.Black
                primary -> RawAmber.copy(alpha = 0.5f)
                else -> Color.White
            },
            fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1
        )
    }
}

internal fun formatCalibrationCm(cm: Float): String = when {
    cm >= 100f && cm % 100f == 0f -> "${(cm / 100f).toInt()} m"
    cm >= 100f -> String.format(Locale.US, "%.2f m", cm / 100f)
    cm % 1f == 0f -> "${cm.toInt()} cm"
    else -> String.format(Locale.US, "%.1f cm", cm)
}

private fun formatCalibrationInput(cm: Float): String =
    if (cm % 1f == 0f) cm.toInt().toString() else String.format(Locale.US, "%.1f", cm)
