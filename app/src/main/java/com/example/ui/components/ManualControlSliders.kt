package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camera.CameraUiState
import com.example.camera.CameraUtils
import com.example.camera.SliderMode
import com.example.ui.theme.RawAmber
import com.example.ui.theme.RawDarkBackground
import kotlin.math.roundToInt

// Tmavšia jantárová farba pre pásmo prekračujúce nastavený limit
private val DarkAmber = Color(0xFFB45309)

private val SliderLabelStyle = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)

/** Šírka najdlhšieho popisu slidera (1/8000) pri zvolenej veľkosti písma. */
@Composable
private fun sliderLabelWidth(): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(measurer, density) {
        with(density) { measurer.measure("1/8000", SliderLabelStyle, maxLines = 1, softWrap = false).size.width.toDp() }
    }
}

/** Šírka zvislého slidera na šírku: 44 dp, pri väčšom písme toľko, aby sa zmestilo 1/8000. Rovnaká pre ISO aj S. */
@Composable
fun verticalSliderSlotWidth(): Dp = maxOf(44.dp, sliderLabelWidth() + 8.dp)

@Composable
fun ManualControlSliders(
    uiState: CameraUiState,
    onSetManualIso: (Int) -> Unit,
    onUnlockIso: () -> Unit,
    onSetManualExposureTime: (Long) -> Unit,
    onUnlockExposureTime: () -> Unit,
    modifier: Modifier = Modifier,
    isVertical: Boolean = false
) {
    AnimatedVisibility(
        visible = uiState.activeSlider != SliderMode.NONE,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            modifier = if (isVertical) {
                Modifier
                    .fillMaxHeight(0.92f)
                    .width(verticalSliderSlotWidth())
                    .clip(RoundedCornerShape(22.dp))
                    .background(RawDarkBackground.copy(alpha = 0.85f))
                    .padding(vertical = 4.dp, horizontal = 2.dp)
            } else {
                Modifier
                    .fillMaxWidth(0.96f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(RawDarkBackground.copy(alpha = 0.85f))
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            },
            contentAlignment = Alignment.Center
        ) {
            when (uiState.activeSlider) {
                SliderMode.ISO -> {
                    IsoSliderContent(
                        uiState = uiState,
                        onSetManualIso = onSetManualIso,
                        isVertical = isVertical
                    )
                }
                SliderMode.EXPOSURE_TIME -> {
                    ExposureTimeSliderContent(
                        uiState = uiState,
                        onSetManualExposureTime = onSetManualExposureTime,
                        isVertical = isVertical
                    )
                }
                SliderMode.NONE -> {}
            }
        }
    }
}

@Composable
private fun IsoSliderContent(
    uiState: CameraUiState,
    onSetManualIso: (Int) -> Unit,
    isVertical: Boolean
) {
    // Rozsah ISO: minimum dynamicky podľa senzora (napr. 50 alebo 100), pevné maximum 3200
    val availableIso = remember(uiState.minIso) {
        CameraUtils.STANDARD_ISO_VALUES.filter { it >= uiState.minIso && it <= 3200 }
            .ifEmpty { listOf(50, 100, 200, 400, 800, 1600, 3200) }
    }

    val minLabel = availableIso.first().toString()
    val maxLabel = "3200"
    val maxIndex = availableIso.lastIndex

    val currentIso = uiState.manualIso ?: (uiState.iso ?: 100)
    val currentIndex = availableIso.indexOfFirst { it >= currentIso }.let {
        if (it == -1) maxIndex else it
    }.toFloat()

    // Výpočet zónovania stopy podľa Max Auto ISO limitu
    val limitIndex = if (uiState.maxAutoIsoLimit > 0) {
        availableIso.indexOfLast { it <= uiState.maxAutoIsoLimit }
    } else -1

    val limitFraction = if (limitIndex in 0 until maxIndex) {
        (limitIndex.toFloat() / maxIndex.toFloat()).coerceIn(0f, 1f)
    } else null

    // Indikácia prekročenia limitu: ak je ISO nad limitom, jazdec stmavne
    val isExceedingLimit = limitIndex >= 0 && currentIndex > limitIndex
    val activeThumbColor = if (isExceedingLimit) DarkAmber else RawAmber

    val labelWidth = sliderLabelWidth()
    if (isVertical) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(verticalSliderSlotWidth() - 4.dp),
            contentAlignment = Alignment.Center
        ) {
            // Maximum hore (3200)
            Text(
                text = maxLabel,
                color = Color.White.copy(alpha = 0.65f),
                style = SliderLabelStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp)
            )

            // Pevný, vystredený vertikálny posuvník s nemennou dĺžkou (78 % výšky)
            VerticalSlider(
                value = currentIndex,
                onValueChange = { floatVal ->
                    val idx = floatVal.roundToInt().coerceIn(0, maxIndex)
                    onSetManualIso(availableIso[idx])
                },
                valueRange = 0f..maxIndex.toFloat(),
                limitFraction = limitFraction,
                activeColor = activeThumbColor,
                testTag = "iso_slider_vertical",
                modifier = Modifier
                    .fillMaxHeight(0.78f)
                    .width(26.dp)
            )

            // Minimum dole (dynamicky podľa senzora, napr. 50)
            Text(
                text = minLabel,
                color = Color.White.copy(alpha = 0.65f),
                style = SliderLabelStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
            )
        }
    } else {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            // Minimum vľavo (posúva sa doľava podľa dĺžky)
            Text(
                text = minLabel,
                color = Color.White.copy(alpha = 0.65f),
                style = SliderLabelStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 2.dp)
            )

            // Pevný, vystredený posuvník s nemennou dĺžkou (78 % šírky oválu)
            ZonedSlider(
                value = currentIndex,
                onValueChange = { floatVal ->
                    val idx = floatVal.roundToInt().coerceIn(0, maxIndex)
                    onSetManualIso(availableIso[idx])
                },
                valueRange = 0f..maxIndex.toFloat(),
                limitFraction = limitFraction,
                activeColor = activeThumbColor,
                testTag = "iso_slider",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = labelWidth + 6.dp)
                    .height(26.dp)
            )

            // Maximum vpravo (posúva sa doprava)
            Text(
                text = maxLabel,
                color = Color.White.copy(alpha = 0.65f),
                style = SliderLabelStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp)
            )
        }
    }
}

@Composable
private fun ExposureTimeSliderContent(
    uiState: CameraUiState,
    onSetManualExposureTime: (Long) -> Unit,
    isVertical: Boolean
) {
    // Rozsah času: minimum dynamicky podľa senzora (napr. 1/8000), pevné maximum 30s
    val availableTimes = remember(uiState.minExposureTimeNs) {
        CameraUtils.STANDARD_EXPOSURE_TIMES_NS.filter { it >= uiState.minExposureTimeNs && it <= 30_000_000_000L }
            .ifEmpty {
                listOf(
                    125_000L, 250_000L, 500_000L, 1_000_000L, 2_000_000L, 4_000_000L,
                    8_000_000L, 16_666_667L, 33_333_333L, 66_666_667L, 125_000_000L,
                    250_000_000L, 500_000_000L, 700_000_000L, 1_000_000_000L,
                    2_000_000_000L, 5_000_000_000L, 10_000_000_000L, 30_000_000_000L
                )
            }
    }

    val minLabel = formatMinExposureLabel(availableTimes.first())
    val maxLabel = "30"
    val maxIndex = availableTimes.lastIndex

    val currentTimeNs = uiState.manualExposureTimeNs ?: (uiState.exposureTimeNs ?: 33_333_333L)
    val currentIndex = availableTimes.indexOfFirst { it >= currentTimeNs }.let {
        if (it == -1) maxIndex else it
    }.toFloat()

    // Výpočet zónovania stopy podľa Anti-Blur limitu času uzávierky
    val limitIndex = if (uiState.antiBlurMinShutterSpeedNs > 0L) {
        availableTimes.indexOfLast { it <= uiState.antiBlurMinShutterSpeedNs }
    } else -1

    val limitFraction = if (limitIndex in 0 until maxIndex) {
        (limitIndex.toFloat() / maxIndex.toFloat()).coerceIn(0f, 1f)
    } else null

    // Indikácia prekročenia limitu: ak je manuálny čas dlhší ako limit proti rozmazaniu, jazdec stmavne
    val isExceedingLimit = limitIndex >= 0 && currentIndex > limitIndex
    val activeThumbColor = if (isExceedingLimit) DarkAmber else RawAmber

    val labelWidth = sliderLabelWidth()
    if (isVertical) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(verticalSliderSlotWidth() - 4.dp),
            contentAlignment = Alignment.Center
        ) {
            // Maximum hore (30)
            Text(
                text = maxLabel,
                color = Color.White.copy(alpha = 0.65f),
                style = SliderLabelStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp)
            )

            // Pevný, vystredený vertikálny posuvník s nemennou dĺžkou (78 % výšky)
            VerticalSlider(
                value = currentIndex,
                onValueChange = { floatVal ->
                    val idx = floatVal.roundToInt().coerceIn(0, maxIndex)
                    onSetManualExposureTime(availableTimes[idx])
                },
                valueRange = 0f..maxIndex.toFloat(),
                limitFraction = limitFraction,
                activeColor = activeThumbColor,
                testTag = "exposure_time_slider_vertical",
                modifier = Modifier
                    .fillMaxHeight(0.78f)
                    .width(26.dp)
            )

            // Minimum dole (napr. 1/8000)
            Text(
                text = minLabel,
                color = Color.White.copy(alpha = 0.65f),
                style = SliderLabelStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
            )
        }
    } else {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            // Minimum vľavo (posúva sa doľava podľa dĺžky textu, napr. 1/8000)
            Text(
                text = minLabel,
                color = Color.White.copy(alpha = 0.65f),
                style = SliderLabelStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 2.dp)
            )

            // Pevný, vystredený posuvník s nemennou dĺžkou (78 % šírky oválu)
            ZonedSlider(
                value = currentIndex,
                onValueChange = { floatVal ->
                    val idx = floatVal.roundToInt().coerceIn(0, maxIndex)
                    onSetManualExposureTime(availableTimes[idx])
                },
                valueRange = 0f..maxIndex.toFloat(),
                limitFraction = limitFraction,
                activeColor = activeThumbColor,
                testTag = "exposure_time_slider",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = labelWidth + 6.dp)
                    .height(26.dp)
            )

            // Maximum vpravo (posúva sa doprava)
            Text(
                text = maxLabel,
                color = Color.White.copy(alpha = 0.65f),
                style = SliderLabelStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp)
            )
        }
    }
}

/**
 * Prevod nanosekúnd na kompaktný fotografický text minima (napr. "1/8000", "1/4000").
 */
private fun formatMinExposureLabel(nanoseconds: Long): String {
    val seconds = nanoseconds / 1_000_000_000.0
    return if (seconds < 1.0) {
        val fraction = (1.0 / seconds).roundToInt()
        "1/$fraction"
    } else {
        "${seconds.roundToInt()}"
    }
}

/**
 * Posuvník s dvojfarebnou 8dp stopou (bezpečná jantárová zóna vs. tmavá výstražná zóna s čiernym predelom limitu)
 * a pôvodným štandardným jazdcom, ktorého farba sa dynamicky mení podľa aktuálnej polohy voči limitu.
 */
@Composable
private fun ZonedSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    limitFraction: Float?,
    activeColor: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
        ) {
            val trackHeight = 8.dp.toPx()
            val thumbRadius = 10.dp.toPx()
            val trackStart = thumbRadius
            val trackEnd = size.width - thumbRadius
            val trackLength = (trackEnd - trackStart).coerceAtLeast(0f)
            val centerY = size.height / 2f

            if (trackLength > 0f) {
                if (limitFraction != null && limitFraction in 0.01f..0.99f) {
                    val limitX = trackStart + trackLength * limitFraction

                    // 1. Bezpečná zóna (pod limitom) - žiarivá jantárová, presne zrezaná na hrane limitu limitX
                    if (limitX > trackStart) {
                        clipRect(left = 0f, top = 0f, right = limitX, bottom = size.height) {
                            drawLine(
                                color = RawAmber,
                                start = Offset(trackStart, centerY),
                                end = Offset(limitX + trackHeight, centerY),
                                strokeWidth = trackHeight,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // 2. Výstražná zóna (nad limitom) - tmavá jantárová, presne zrezaná zľava na hrane limitX
                    if (trackEnd > limitX) {
                        clipRect(left = limitX, top = 0f, right = size.width, bottom = size.height) {
                            drawLine(
                                color = DarkAmber,
                                start = Offset(limitX - trackHeight, centerY),
                                end = Offset(trackEnd, centerY),
                                strokeWidth = trackHeight,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // 3. Vizuálny predel na hodnote limitu (čierny ostrý predel s rovnými hranami)
                    val dividerHeight = 14.dp.toPx()
                    drawLine(
                        color = Color.Black,
                        start = Offset(limitX, centerY - dividerHeight / 2f),
                        end = Offset(limitX, centerY + dividerHeight / 2f),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Butt
                    )
                } else {
                    // Bez nastaveného limitu: celá stopa jantárová
                    drawLine(
                        color = RawAmber,
                        start = Offset(trackStart, centerY),
                        end = Offset(trackEnd, centerY),
                        strokeWidth = trackHeight,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // Pôvodný jazdec s priehľadnou základnou stopou (aby vynikla naša dvojfarebná stopa)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = activeColor,
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .testTag(testTag)
        )
    }
}

/**
 * Vertikálny posuvník prispôsobený na šírku (landscape), s presným 80% roztiahnutím výšky,
 * dvojfarebnou stopou a pôvodným jazdcom.
 */
@Composable
private fun VerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    limitFraction: Float?,
    activeColor: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    rotationZ = 270f
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(
                        Constraints(
                            minWidth = constraints.minHeight,
                            maxWidth = constraints.maxHeight,
                            minHeight = constraints.minWidth,
                            maxHeight = constraints.maxWidth
                        )
                    )
                    layout(placeable.height, placeable.width) {
                        placeable.place(
                            -(placeable.width - placeable.height) / 2,
                            -(placeable.height - placeable.width) / 2
                        )
                    }
                }
        ) {
            ZonedSlider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                limitFraction = limitFraction,
                activeColor = activeColor,
                testTag = testTag,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            )
        }
    }
}