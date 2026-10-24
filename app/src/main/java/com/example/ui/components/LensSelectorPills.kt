package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CameraSensorInfo
import com.example.ui.theme.RawAmber
import com.example.ui.theme.RawDarkBackground

@Composable
fun LensSelectorPills(
    lenses: List<CameraSensorInfo>,
    selectedLens: CameraSensorInfo?,
    onSelectLens: (CameraSensorInfo) -> Unit,
    isCapturing: Boolean = false,
    modifier: Modifier = Modifier
) {
    val visibleLenses = lenses.filter { it.isVisible }
    if (visibleLenses.isEmpty()) return

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(RawDarkBackground.copy(alpha = 0.75f))
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleLenses.forEach { lens ->
                val isSelected = lens.uniqueKey == selectedLens?.uniqueKey
                val backgroundColor = if (isSelected) RawAmber else Color.Transparent
                val textColor = if (isSelected) Color.Black else if (isCapturing) Color.White.copy(alpha = 0.4f) else Color.White
                val borderColor = if (isSelected) RawAmber else Color.White.copy(alpha = 0.2f)

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .background(backgroundColor)
                        .border(1.dp, borderColor, CircleShape)
                        .clickable(enabled = !isCapturing) { onSelectLens(lens) }
                        .testTag("lens_pill_${lens.label}")
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lens.label,
                        color = textColor,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
