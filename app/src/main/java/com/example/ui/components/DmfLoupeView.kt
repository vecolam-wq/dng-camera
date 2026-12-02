package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import com.example.ui.components.ExposureSimulation.exposureSimulation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import android.hardware.camera2.CameraMetadata
import com.example.camera.CameraUtils
import com.example.camera.FocusRingState
import com.example.data.FocusCalPoint
import com.example.data.LensConfig
import com.example.ui.theme.RawAmber
import com.example.ui.theme.RawDarkBackground
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun DmfLoupeView(
    focusPoint: Offset,
    cropBitmap: Bitmap?,
    initialFocusDistance: Float,
    onAdjustFocus: (Float) -> Float,
    onLimitReached: () -> Unit = {},
    onMoveLoupe: ((Offset) -> Unit)? = null,
    onTapRefocus: (() -> Unit)? = null,
    loupeSize: Dp = 180.dp,
    exposureSimulationEv: Float = 0f,
    onLongPressLock: (() -> Unit)? = null,
    ringState: FocusRingState = FocusRingState.LOCKED,
    focusCalibration: Int = 1,
    equivalentMm: Float = 24f,
    distanceCalibration: List<FocusCalPoint> = emptyList(),
    /** Skutočná poloha šošovky z telefónu (aj pri automatickom ostrení); null = zatiaľ neznáma. */
    lensFocusDiopters: Float? = null,
    /** Najbližšie ostrenie v tých istých jednotkách; 0 = pevné ostrenie, ukazovateľ sa neukáže. */
    maxFocusDiopters: Float = 0f,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    // pointerInput(Unit) sa nespúšťa znova: bez tohto by gestá volali funkcie z prvého vykreslenia
    // (ťuknutie by ostrilo na pôvodnú polohu lupy, aj keď bola presunutá)
    val currentOnAdjustFocus by rememberUpdatedState(onAdjustFocus)
    val currentOnLimitReached by rememberUpdatedState(onLimitReached)
    val currentOnMoveLoupe by rememberUpdatedState(onMoveLoupe)
    val currentOnTapRefocus by rememberUpdatedState(onTapRefocus)
    val currentOnLongPressLock by rememberUpdatedState(onLongPressLock)
    val currentEquivalentMm by rememberUpdatedState(equivalentMm)

    // Okno lupy a plocha na dotyk rastú spolu (pôvodne 180 a 220 dp)
    val visualSize = loupeSize
    val touchAreaSize = loupeSize * (220f / 180f)
    val touchRadiusPx = with(density) { (touchAreaSize / 2).toPx() }

    var lastAngle by remember { mutableFloatStateOf(0f) }
    // Prstenec sa otáča podľa skutočného pohybu šošovky (ručne aj automatikou), v rovnakom pomere ako pri točení prstom
    var ringTargetAngle by remember { mutableFloatStateOf(0f) }
    var lastLensDpt by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(lensFocusDiopters) {
        val now = lensFocusDiopters ?: return@LaunchedEffect
        val prev = lastLensDpt
        lastLensDpt = now
        if (prev != null) {
            val dptPer30Deg = CameraUtils.MANUAL_FOCUS_STEP_DPT * CameraUtils.manualFocusStepScale(currentEquivalentMm, now)
            if (dptPer30Deg > 0f) ringTargetAngle += (now - prev) / dptPer30Deg * 30f
        }
    }
    val ringRotationAngle by animateFloatAsState(
        targetValue = ringTargetAngle,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "focusRing"
    )
    // Poloha na stupnici: 0 = nekonečno (hory), 1 = najbližšie ostrenie (kvet)
    val focusFraction = if (maxFocusDiopters > 0f && lensFocusDiopters != null) (lensFocusDiopters / maxFocusDiopters).coerceIn(0f, 1f) else null
    val shownFraction by animateFloatAsState(
        targetValue = focusFraction ?: 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "focusScale"
    )
    var currentDistanceDiopters by remember(initialFocusDistance) { mutableFloatStateOf(initialFocusDistance) }
    var isAtLimit by remember { mutableStateOf(false) }
    var isTryingPastNearLimit by remember { mutableStateOf(false) }

    LaunchedEffect(initialFocusDistance) {
        currentDistanceDiopters = initialFocusDistance
    }

    val ringColor = when {
        // Tlačenie krúžkom za limit objektívu je červené hneď, ostatné farby sú spoločné s kruhom zaostrenia
        isTryingPastNearLimit -> focusRingColor(FocusRingState.FAILED)
        else -> focusRingColor(ringState)
    }


    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    x = (focusPoint.x - touchRadiusPx).toInt(),
                    y = (focusPoint.y - touchRadiusPx).toInt()
                )
            }
            .requiredSize(touchAreaSize)
            .zIndex(60f)
            // Vonkajší prstenec: tangenciálne otáčanie zaostrenia zostáva 100% zachované
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val dx = startOffset.x - touchRadiusPx
                        val dy = startOffset.y - touchRadiusPx
                        val dist = sqrt(dx * dx + dy * dy)
                        if (dist > touchRadiusPx * 0.35f) {
                            lastAngle = atan2(dy, dx)
                        }
                    },
                    onDragEnd = {
                        isTryingPastNearLimit = false
                    },
                    onDragCancel = {
                        isTryingPastNearLimit = false
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val currentPos = change.position
                        val dx = currentPos.x - touchRadiusPx
                        val dy = currentPos.y - touchRadiusPx
                        val dist = sqrt(dx * dx + dy * dy)

                        if (dist > touchRadiusPx * 0.35f) {
                            val currentAngle = atan2(dy, dx)
                            var deltaAngle = currentAngle - lastAngle

                            if (deltaAngle > PI) deltaAngle -= (2 * PI).toFloat()
                            if (deltaAngle < -PI) deltaAngle += (2 * PI).toFloat()

                            if (abs(deltaAngle) in 0.015f..0.8f) {
                                val diopterStep = (deltaAngle / (PI / 6f).toFloat()) * CameraUtils.MANUAL_FOCUS_STEP_DPT *
                                    CameraUtils.manualFocusStepScale(currentEquivalentMm, currentDistanceDiopters)
                                val newDist = currentOnAdjustFocus(diopterStep)

                                val applied = newDist - currentDistanceDiopters
                                val hitLimit = abs(applied) < abs(diopterStep) - 0.0001f
                                if (hitLimit && !isAtLimit) currentOnLimitReached()
                                isAtLimit = hitLimit

                                // Červená iba ak sme na doraze a snažíme sa ostriť ešte bližšie (diopterStep > 0)
                                isTryingPastNearLimit = hitLimit && diopterStep > 0f

                                currentDistanceDiopters = newDist
                                lastAngle = currentAngle
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Vizuálne 180 dp okno lupy
        Box(
            modifier = Modifier
                .requiredSize(visualSize)
                // Zjednotený detektor pre okno lupy: krátky ťuk = preostrenie, nehybné podržanie + potiahnutie = posun lupy
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startPos = down.position
                        val startTime = System.currentTimeMillis()
                        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                        var isLongPressMode = false
                        var movedLoupe = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.find { it.id == down.id } ?: break

                            if (!isLongPressMode) {
                                val elapsed = System.currentTimeMillis() - startTime
                                val dist = (change.position - startPos).getDistance()

                                if (elapsed >= longPressTimeout && dist < viewConfiguration.touchSlop * 2) {
                                    isLongPressMode = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                } else if (dist > viewConfiguration.touchSlop) {
                                    // Začal sa rýchly pohyb bez podržania -> prenechávame točeniu prstenca
                                    break
                                }
                            }

                            if (isLongPressMode) {
                                val dragDelta = change.positionChange()
                                if (dragDelta != Offset.Zero) {
                                    change.consume()
                                    if ((change.position - startPos).getDistance() > viewConfiguration.touchSlop) movedLoupe = true
                                    currentOnMoveLoupe?.invoke(dragDelta)
                                }
                            }

                            if (!change.pressed && change.previousPressed) {
                                if (!isLongPressMode && (System.currentTimeMillis() - startTime) < longPressTimeout) {
                                    // Bol to čistý krátky ťuk do lupy -> spustíme preostrenie na stred lupy
                                    change.consume()
                                    currentOnTapRefocus?.invoke()
                                } else if (isLongPressMode && !movedLoupe) {
                                    // Podržanie bez posunu: zámok ostrenia, expozície a bielej ako mimo lupy
                                    change.consume()
                                    currentOnLongPressLock?.invoke()
                                }
                                break
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // 1. Živý 1:1 výrez zo senzora
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(RawDarkBackground)
                    .border(2.dp, ringColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (cropBitmap != null) {
                    Image(
                        bitmap = cropBitmap.asImageBitmap(),
                        contentDescription = "1:1 focus loupe",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            // Lupa ukazuje rovnakú expozíciu ako hľadáčik (simulácia sa dá vypnúť v nastaveniach)
                            .exposureSimulation(exposureSimulationEv)
                    )
                }

                // Stredový optický zameriavač [ + ]
                Canvas(modifier = Modifier.requiredSize(visualSize)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val crossSize = 7.dp.toPx()
                    drawLine(
                        color = ringColor.copy(alpha = 0.85f),
                        start = Offset(center.x - crossSize, center.y),
                        end = Offset(center.x + crossSize, center.y),
                        strokeWidth = 1.5.dp.toPx()
                    )
                    drawLine(
                        color = ringColor.copy(alpha = 0.85f),
                        start = Offset(center.x, center.y - crossSize),
                        end = Offset(center.x, center.y + crossSize),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }

            // 2. Fyzicky sa otáčajúce dieliky prstenca
            Canvas(
                modifier = Modifier
                    .requiredSize(visualSize)
                    .graphicsLayer { rotationZ = ringRotationAngle }
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerR = size.width / 2f
                val tickLength = 7.dp.toPx()

                for (i in 0 until 24) {
                    val angle = (i * (360f / 24f)) * (PI / 180f).toFloat()
                    val isMajor = i % 4 == 0

                    val startR = outerR - (if (isMajor) tickLength * 1.5f else tickLength)
                    val startX = center.x + startR * cos(angle)
                    val startY = center.y + startR * sin(angle)
                    val endX = center.x + (outerR - 2.dp.toPx()) * cos(angle)
                    val endY = center.y + (outerR - 2.dp.toPx()) * sin(angle)

                    drawLine(
                        color = if (isMajor) ringColor else ringColor.copy(alpha = 0.45f),
                        start = Offset(startX, startY),
                        end = Offset(endX, endY),
                        strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // 3. Stupnica ostrenia: kvet = najbližšie ostrenie, hory = nekonečno (bez čísel, tie telefóny nehlásia presne)
            if (focusFraction != null) {
                FocusScale(
                    fraction = shownFraction,
                    color = ringColor,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .width(visualSize * 0.62f)
                )
            }
        }
    }
}
/** Tenká stupnica medzi kvetom (blízko) a horami (ďaleko) s bodom na aktuálnej polohe šošovky. */
@Composable
private fun FocusScale(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(RawDarkBackground.copy(alpha = 0.7f))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.LocalFlorist, contentDescription = "Close", tint = color, modifier = Modifier.size(12.dp))
        Canvas(modifier = Modifier.weight(1f).height(10.dp).padding(horizontal = 5.dp)) {
            val y = size.height / 2f
            drawLine(color.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            // Kvet je vľavo: blízko = 1 -> ľavý okraj
            drawCircle(color, radius = 3.5.dp.toPx(), center = Offset(size.width * (1f - fraction), y))
        }
        Icon(Icons.Outlined.Landscape, contentDescription = "Far", tint = color, modifier = Modifier.size(12.dp))
    }
}
