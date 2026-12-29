package com.palantir.client.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PillShape = RoundedCornerShape(50)
private val PillBg = Color(0xFF161B22)
private val PillBorder = Color(0xFF262F3A)
private val PillActive = Color(0xFF38BDF8)
private val PillActiveText = Color(0xFF0D1117)
private val PillIdleText = Color(0xFF8B949E)

@Composable
fun SegmentedPillToggle(
    leftLabel: String,
    rightLabel: String,
    leftSelected: Boolean,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(PillShape)
            .background(PillBg)
            .border(1.dp, PillBorder, PillShape)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SegmentedPillItem(
            label = leftLabel,
            selected = leftSelected,
            onClick = onLeftClick,
        )
        SegmentedPillItem(
            label = rightLabel,
            selected = !leftSelected,
            onClick = onRightClick,
        )
    }
}

@Composable
private fun SegmentedPillItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background by animateColorAsState(
        targetValue = if (selected) PillActive else Color.Transparent,
        animationSpec = tween(220),
        label = "pillBg",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) PillActiveText else PillIdleText,
        animationSpec = tween(220),
        label = "pillText",
    )
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .clip(PillShape)
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            softWrap = false,
        )
    }
}
