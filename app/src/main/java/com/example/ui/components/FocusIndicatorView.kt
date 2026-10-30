package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.RawAmber

@Composable
fun FocusIndicatorView(
    point: Offset,
    isAeLocked: Boolean,
    isAfLocked: Boolean,
    isFocused: Boolean = false,
    isFocusFailed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scale = remember { Animatable(1.35f) }

    LaunchedEffect(point) {
        scale.snapTo(1.35f)
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    val boxSize = 72.dp
    // Pri zaostrení (isFocused) je kruh zelený (0xFF22C55E).
    // Pri zlyhaní zaostrenia (isFocusFailed) je kruh červený (0xFFFF3B30).
    // Ak sa meria s AE lockom, je oranžový (RawAmber), inak pri hľadaní biely.
    val ringColor = when {
        isFocusFailed -> Color(0xFFFF3B30)
        isFocused -> Color(0xFF22C55E)
        isAeLocked -> RawAmber
        else -> Color.White
    }

    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    x = (point.x - (boxSize.toPx() / 2)).toInt(),
                    y = (point.y - (boxSize.toPx() / 2)).toInt()
                )
            }
            .size(boxSize)
            .scale(scale.value),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(boxSize)) {
            val strokeWidth = 2.5.dp.toPx()
            // Kruhový hľadáčik
            drawCircle(
                color = ringColor,
                radius = size.minDimension / 2f - strokeWidth,
                style = Stroke(width = strokeWidth)
            )
            // Stredový zameriavací bod
            drawCircle(
                color = ringColor,
                radius = 3.dp.toPx()
            )
        }
    }
}
