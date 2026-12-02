package com.vecolam.dngcamera.ui.components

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
import com.vecolam.dngcamera.camera.FocusRingState
import com.vecolam.dngcamera.ui.theme.RawAmber

/** The same colors for the focus ring and the loupe. */
fun focusRingColor(state: FocusRingState): Color = when (state) {
    FocusRingState.SEARCHING -> Color.White
    FocusRingState.FOCUSED -> Color(0xFF22C55E)
    FocusRingState.LOCKED -> RawAmber
    FocusRingState.FAILED -> Color(0xFFFF3B30)
}

@Composable
fun FocusIndicatorView(
    point: Offset,
    state: FocusRingState,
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
    val ringColor = focusRingColor(state)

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
            // Round viewfinder ring
            drawCircle(
                color = ringColor,
                radius = size.minDimension / 2f - strokeWidth,
                style = Stroke(width = strokeWidth)
            )
            // Center aiming dot
            drawCircle(
                color = ringColor,
                radius = 3.dp.toPx()
            )
        }
    }
}
