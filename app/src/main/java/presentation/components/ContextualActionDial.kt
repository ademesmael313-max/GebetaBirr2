package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme

/** Page-specific action rendered in the expanding quick-action dial. */
data class QuickDialAction(
    val key: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun GebetaEntryActionPill(
    action: QuickDialAction,
    onClick: () -> Unit,
    sharedTransition: SharedCardTransitionContext? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.sharedBoundsTransition(
            transition = sharedTransition,
            key = MorphingEntrySheetKeys.forAction(action.key),
            clipShape = RectangleShape,
            boundsDampingRatio = 0.78f,
            boundsStiffness = 360f
        ),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier
                .widthIn(min = 132.dp, max = 160.dp)
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Icon(
                imageVector = action.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = action.label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ContextualActionDial(
    actions: List<QuickDialAction>,
    onAction: (String) -> Unit,
    sharedTransition: SharedCardTransitionContext? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val iconRotation by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = tween(180),
        label = "action-dial-rotation"
    )
    val fabGlowElevation by animateDpAsState(
        targetValue = if (expanded) 11.dp else 7.dp,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 520f),
        label = "action-dial-glow"
    )
    val arcOffsets = listOf(
        (-150).dp to (-58).dp,
        (-72).dp to (-126).dp,
        (-150).dp to (-194).dp
    )

    Box(modifier = Modifier.size(300.dp), contentAlignment = Alignment.BottomEnd) {
        actions.take(3).forEachIndexed { index, action ->
            val (offsetX, offsetY) = arcOffsets[index]
            AnimatedVisibility(
                visible = expanded,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = offsetX, y = offsetY),
                enter = fadeIn(tween(180, delayMillis = index * 26)) +
                    scaleIn(
                        animationSpec = tween(220, delayMillis = index * 26),
                        initialScale = 0.78f,
                        transformOrigin = TransformOrigin(1f, 1f)
                    ) +
                    slideInVertically(
                        animationSpec = tween(220, delayMillis = index * 26),
                        initialOffsetY = { it / 2 }
                    ),
                exit = fadeOut(tween(110)) +
                    scaleOut(
                        animationSpec = tween(110),
                        targetScale = 0.82f,
                        transformOrigin = TransformOrigin(1f, 1f)
                    ) + slideOutVertically(tween(110), targetOffsetY = { it / 3 })
            ) {
                val sourceTransition = sharedTransition?.let { transition ->
                    SharedCardTransitionContext(
                        sharedTransitionScope = transition.sharedTransitionScope,
                        animatedVisibilityScope = this,
                        keyNamespace = transition.keyNamespace
                    )
                }
                GebetaEntryActionPill(
                    action = action,
                    sharedTransition = sourceTransition,
                    onClick = {
                        expanded = false
                        onAction(action.key)
                    }
                )
            }
        }

        FloatingActionButton(
            onClick = { expanded = !expanded },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .shadow(
                    elevation = fabGlowElevation,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                )
                .pointerInput(Unit) {
                    var dragDistance = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragDistance = 0f },
                        onVerticalDrag = { change, deltaY ->
                            dragDistance += deltaY
                            if (dragDistance < -32f) expanded = true
                            if (dragDistance > 32f && expanded) expanded = false
                            change.consume()
                        },
                        onDragEnd = { dragDistance = 0f },
                        onDragCancel = { dragDistance = 0f }
                    )
                },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Icon(
                imageVector = if (expanded) Icons.Rounded.Close else Icons.Rounded.Add,
                contentDescription = stringResource(
                    if (expanded) R.string.close_quick_actions else R.string.open_quick_actions
                ),
                modifier = Modifier.rotate(iconRotation)
            )
        }
    }
}

@Preview(showBackground = true, name = "Entry action pill · Collapsed")
@Composable
private fun CollapsedEntryActionPillPreview() {
    GebetaBirrTheme(themeMode = "light") {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.padding(24.dp)) {
                GebetaEntryActionPill(
                    action = QuickDialAction(
                        key = MorphingEntryActionTypes.MANUAL,
                        label = stringResource(R.string.add_manual_entry),
                        icon = Icons.Rounded.Edit
                    ),
                    onClick = {}
                )
            }
        }
    }
}
