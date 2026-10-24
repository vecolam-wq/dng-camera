package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    val visualSize = 180.dp
    val touchAreaSize = 220.dp
    val touchRadiusPx = with(density) { (touchAreaSize / 2).toPx() }

    var lastAngle by remember { mutableFloatStateOf(0f) }
    var ringRotationAngle by remember { mutableFloatStateOf(0f) }
    var currentDistanceDiopters by remember(initialFocusDistance) { mutableFloatStateOf(initialFocusDistance) }
    // Haptika na hranici sa spustí raz pri dosiahnutí hranice, znova až po odchode od nej
    var isAtLimit by remember { mutableStateOf(false) }

    fun formatDistanceLabel(dpt: Float): String {
        return if (dpt <= 0.05f) {
            "∞ Nekonečno"
        } else {
            val meters = 1.0f / dpt
            when {
                meters < 0.20f -> "${(meters * 1000).toInt()} mm"
                meters < 1.0f -> "${(meters * 100).toInt()} cm"
                else -> String.format(Locale.US, "%.2f m", meters)
            }
        }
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
            // Čisté uhlové rotovanie bez kmitania
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val dx = startOffset.x - touchRadiusPx
                        val dy = startOffset.y - touchRadiusPx
                        val dist = sqrt(dx * dx + dy * dy)
                        // Mŕtva zóna v strede (aby nevznikol 180° skok)
                        if (dist > touchRadiusPx * 0.3f) {
                            lastAngle = atan2(dy, dx)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val currentPos = change.position
                        val dx = currentPos.x - touchRadiusPx
                        val dy = currentPos.y - touchRadiusPx
                        val dist = sqrt(dx * dx + dy * dy)

                        if (dist > touchRadiusPx * 0.3f) {
                            val currentAngle = atan2(dy, dx)
                            var deltaAngle = currentAngle - lastAngle

                            if (deltaAngle > PI) deltaAngle -= (2 * PI).toFloat()
                            if (deltaAngle < -PI) deltaAngle += (2 * PI).toFloat()

                            // Ochrana pred veľkými skokmi a šumom
                            if (abs(deltaAngle) in 0.015f..0.8f) {
                                // Čistý tangenciálny krok zaostrenia
                                val diopterStep = (deltaAngle / (PI / 6f).toFloat()) * 0.18f
                                val newDist = onAdjustFocus(diopterStep)

                                // Na hranici rozsahu (∞ alebo min. vzdialenosť) sa prstenec ďalej neotáča
                                val applied = newDist - currentDistanceDiopters
                                if (abs(applied) > 0.0001f) {
                                    val ratio = (applied / diopterStep).coerceIn(0f, 1f)
                                    val deltaDegrees = Math.toDegrees(deltaAngle.toDouble()).toFloat() * ratio
                                    ringRotationAngle = (ringRotationAngle + deltaDegrees) % 360f
                                }
                                val hitLimit = abs(applied) < abs(diopterStep) - 0.0001f
                                if (hitLimit && !isAtLimit) onLimitReached()
                                isAtLimit = hitLimit
                                currentDistanceDiopters = newDist
                                lastAngle = currentAngle
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Vizuálne 180 dp okno
        Box(
            modifier = Modifier.requiredSize(visualSize),
            contentAlignment = Alignment.Center
        ) {
            // 1. Živý 1:1 výrez zo senzora
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(RawDarkBackground)
                    .border(2.dp, RawAmber, CircleShape),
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
                    )
                }

                // Stredový optický zameriavač [ + ]
                Canvas(modifier = Modifier.requiredSize(visualSize)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val crossSize = 7.dp.toPx()
                    drawLine(
                        color = RawAmber.copy(alpha = 0.85f),
                        start = Offset(center.x - crossSize, center.y),
                        end = Offset(center.x + crossSize, center.y),
                        strokeWidth = 1.5.dp.toPx()
                    )
                    drawLine(
                        color = RawAmber.copy(alpha = 0.85f),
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
                        color = if (isMajor) RawAmber else RawAmber.copy(alpha = 0.45f),
                        start = Offset(startX, startY),
                        end = Offset(endX, endY),
                        strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // 3. Číselný štítok so vzdialenosťou v HORNEJ VNÚTORNEJ ČASTI KRUHU
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(RawDarkBackground.copy(alpha = 0.85f))
                    .border(1.dp, RawAmber, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = formatDistanceLabel(currentDistanceDiopters),
                    color = RawAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}