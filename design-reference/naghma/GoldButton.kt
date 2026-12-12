package com.youssef.naghma.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.youssef.naghma.ui.theme.IosColors
import com.youssef.naghma.ui.theme.IosFonts
import com.youssef.naghma.ui.theme.hueGradient
import com.youssef.naghma.util.ClickSound

/**
 * iOS-style components from the user's HTML design (system grey, red accent,
 * pill shapes, grouped cards). All taps use a SOFT haptic tick.
 */

/**
 * Audible tap click. Every tap in the app goes through this function, so
 * swapping the implementation here changes the sound everywhere at once.
 * It now plays the bundled click asset (res/raw/click.wav) through
 * SoundPool: the old system click stayed silent when the phone's "touch
 * sounds" setting is off.
 */
fun playTapSound(view: android.view.View) {
    ClickSound.play()
}

/** A soft haptic tick for taps — light, like the HTML's vibrate(8). */
@Composable
fun softTap() {
    LocalHapticFeedback.current.performHapticFeedback(HapticFeedbackType.TextHandleMove)
}

/** The stronger confirm buzz, used only when a download finishes. */
@Composable
fun confirmTap() {
    LocalHapticFeedback.current.performHapticFeedback(HapticFeedbackType.LongPress)
}

/**
 * Glassy floating press — the one visible press effect for EVERY tappable
 * control in the app. While pressed, the control shrinks a little (0.95)
 * and a soft white glass veil appears over it, so the finger's place
 * shows like the download button's press does. Use it instead of a bare
 * clickable(indication = null), which shows nothing at all.
 */
@Composable
fun Modifier.glassyPress(
    shape: Shape,
    interactionSource: MutableInteractionSource,
    pressedVeil: Float = 0.12f,
    pressedScale: Float = 0.95f,
    onClick: () -> Unit
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(stiffness = 500f, dampingRatio = 0.7f),
        label = "glassPressScale"
    )
    val veil by animateFloatAsState(
        targetValue = if (pressed) pressedVeil else 0f,
        animationSpec = tween(120),
        label = "glassPressVeil"
    )
    return this
        .clip(shape)
        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = veil), shape)
        .graphicsLayer(scaleX = scale, scaleY = scale)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                // The click sound lives here, inside the one shared press
                // modifier, so every control that uses it sounds — no
                // call site can forget it (the format option had none).
                ClickSound.play()
                onClick()
            }
        )
}

/** iOS switch: 51x31, green when on, white 27 knob. */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(stiffness = 500f, dampingRatio = 0.8f),
        label = "switchKnob"
    )
    // Glass veil on press: the knob slide alone does not show the finger's
    // place, so a soft white veil appears over the track while pressed.
    val switchInteraction = remember { MutableInteractionSource() }
    val switchPressed by switchInteraction.collectIsPressedAsState()
    val switchVeil by animateFloatAsState(
        targetValue = if (switchPressed) 0.12f else 0f,
        animationSpec = tween(120),
        label = "switchVeil"
    )
    Box(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(CircleShape)
            .background(if (checked) IosColors.On else Color(0x3D767680))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = switchVeil), CircleShape)
            .clickable(
                interactionSource = switchInteraction,
                indication = null
            ) {
                playTapSound(view)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(start = knobOffset)
                .size(27.dp)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape)
        )
    }
}

/** Pill chip (library filters). */
@Composable
fun IosChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val chipInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                if (selected) IosColors.Accent
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .glassyPress(CircleShape, chipInteraction) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = IosFonts
        )
    }
}

/** One row inside a grouped card: label + value, 54dp min height. */
@Composable
fun IosRow(
    label: String,
    value: String = "",
    subLabel: String? = null,
    showDivider: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (RowScope.() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val rowInteraction = remember { MutableInteractionSource() }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp)
                    .height(0.5.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) Modifier.glassyPress(
                        RoundedCornerShape(12.dp),
                        rowInteraction
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    } else Modifier
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = IosFonts,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subLabel != null) {
                    Text(
                        text = subLabel,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontFamily = IosFonts
                    )
                }
            }
            if (value.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = value,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    fontFamily = IosFonts,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailing()
            }
        }
    }
}

/** The red pill CTA (58dp). Shows a dark progress fill while downloading. */
@Composable
fun IosCtaButton(
    text: String,
    enabled: Boolean,
    progress: Float = -1f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = spring(stiffness = 500f, dampingRatio = 0.7f),
        label = "ctaScale"
    )
    // Same glass veil as every other control, so the press looks the same
    // here as it does on the chips, rows and icon buttons.
    val veil by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.12f else 0f,
        animationSpec = tween(120),
        label = "ctaVeil"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(CircleShape)
            .background(
                if (enabled) IosColors.Accent
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            )
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = veil), CircleShape)
            .then(
                if (enabled) Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null
                ) {
                    playTapSound(view)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (progress >= 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(58.dp)
                    .align(Alignment.CenterStart)
                    .background(Color(0x4D000000))
            )
        }
        Text(
            text = text,
            color = if (enabled) Color.White
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = IosFonts,
            textAlign = TextAlign.Center
        )
    }
}

/** Square cover art: hue gradient + note icon, or the real thumbnail. */
@Composable
fun CoverArt(
    title: String,
    thumbnailUrl: String,
    size: Dp,
    corner: Dp = 14.dp,
    showNote: Boolean = true
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(hueGradient(title)),
        contentAlignment = Alignment.Center
    ) {
        if (thumbnailUrl.isNotEmpty()) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(corner)),
                contentScale = ContentScale.Crop
            )
        } else if (showNote) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(size * 0.4f)
            )
        }
    }
}

/** Section header above a group (13sp muted). */
@Composable
fun IosSectionHeader(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        fontFamily = IosFonts,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp)
    )
}

/** Press-scale wrapper for icon buttons (soft haptic on tap). */
@Composable
fun IosIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .glassyPress(CircleShape, interactionSource) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
