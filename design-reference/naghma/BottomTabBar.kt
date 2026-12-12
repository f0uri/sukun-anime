package com.youssef.naghma.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.naghma.ui.theme.IosColors
import com.youssef.naghma.ui.theme.IosFonts

/** The three tabs of the app, matching the HTML's bottom bar. */
enum class NaghmaTab { HOME, LIBRARY, SETTINGS }

/**
 * Floating glass pill tab bar (HTML .bar): translucent material, 3 tabs,
 * sliding fill thumb, active tab in red. Soft haptic on every tap.
 */
@Composable
fun BottomTabBar(
    current: NaghmaTab,
    hasUpdate: Boolean,
    onTabSelected: (NaghmaTab) -> Unit,
    modifier: Modifier = Modifier,
    retapTick: Int = 0
) {
    val haptic = LocalHapticFeedback.current
    val tabs = listOf(
        Triple(NaghmaTab.HOME, Icons.Filled.Download, "تنزيل"),
        Triple(NaghmaTab.LIBRARY, Icons.Filled.MusicNote, "المكتبة"),
        Triple(NaghmaTab.SETTINGS, Icons.Filled.Settings, "الإعدادات")
    )
    val selectedIndex = tabs.indexOfFirst { it.first == current }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            // Transparent glass: the content behind the bar shows through.
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
            .padding(5.dp)
    ) {
        // Thumb: one third of the inner width; in RTL it slides left.
        val thumbWidth = (maxWidth - 10.dp) / 3
        val thumbX by animateDpAsState(
            targetValue = thumbWidth * -selectedIndex.toFloat(),
            animationSpec = spring(stiffness = 300f, dampingRatio = 0.8f),
            label = "tabThumb"
        )
        // absoluteOffset, NOT offset: offset is RTL-mirrored, and this app
        // is forced RTL, so a negative x pushed the thumb off the right
        // edge instead of sliding it left — the thumb vanished on the
        // Library/Settings tabs and only ever showed on Download.
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .absoluteOffset(x = thumbX)
                .size(width = thumbWidth, height = 52.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            tabs.forEach { (tab, icon, label) ->
                TabItem(
                    selected = tab == current,
                    icon = icon,
                    label = label,
                    showBadge = tab == NaghmaTab.SETTINGS && hasUpdate,
                    retapTick = retapTick,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTabSelected(tab)
                    }
                )
            }
        }
    }
}

@Composable
private fun RowScope.TabItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    showBadge: Boolean,
    onClick: () -> Unit,
    retapTick: Int = 0
) {
    val tabInteraction = remember { MutableInteractionSource() }
    // Re-tap pulse: tapping the tab you are already on changes no screen,
    // so the selected tab briefly shrinks and springs back instead.
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(retapTick) {
        if (selected && retapTick > 0) {
            pulse.animateTo(0.93f, tween(90))
            pulse.animateTo(1f, spring(stiffness = 500f, dampingRatio = 0.7f))
        }
    }
    Box(
        modifier = Modifier
            .weight(1f)
            // The selected tab sits on the grey thumb pill, so its press
            // needs a stronger veil and shrink to read clearly against it.
            .glassyPress(
                RoundedCornerShape(16.dp),
                tabInteraction,
                pressedVeil = if (selected) 0.22f else 0.12f,
                pressedScale = if (selected) 0.93f else 0.95f
            ) {
                onClick()
            }
            .graphicsLayer(scaleX = pulse.value, scaleY = pulse.value)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) IosColors.Accent
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.size(24.dp)
                )
                if (showBadge) {
                    Box(
                        modifier = Modifier
                            .offset(x = 4.dp, y = (-2).dp)
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(IosColors.On)
                    )
                }
            }
            Text(
                text = label,
                color = if (selected) IosColors.Accent
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = IosFonts
            )
        }
    }
}
