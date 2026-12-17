package com.prathyushin.musicgallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Accessible compact icon button with an outer 48 x 48 dp semantics and touch target
 * wrapping a compact centered visual circle (e.g. 36 dp or 38 dp).
 *
 * Ensures TalkBack focus rectangles and AccessibilityValidator pass Android's 48 dp
 * minimum touch-target requirement without inflating compact visual proportions.
 */
@Composable
fun CompactTactileIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    visualSize: Dp = 36.dp,
    containerColor: Color = Color.Transparent,
    stateDescriptionText: String? = null,
    onClickLabel: String? = null,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
                if (stateDescriptionText != null) {
                    this.stateDescription = stateDescriptionText
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = onClickLabel,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .clip(CircleShape)
                .background(containerColor)
                .indication(interactionSource, ripple(bounded = true, radius = visualSize / 2)),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}
