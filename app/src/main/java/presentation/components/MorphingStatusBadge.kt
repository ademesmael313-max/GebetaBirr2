package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.MutableCubic
import androidx.graphics.shapes.RoundedPolygon
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.LocalGebetaMotionScheme
import kotlin.math.roundToInt

enum class MorphingBadgeState {
    Idle,
    Syncing,
    Success,
    Error
}

/**
 * Reusable expressive status badge. Material 3 is pinned to 1.2.1 in this app, before the
 * MaterialShapes/Morph expressive API, so the outline uses the stable graphics-shapes Morph API.
 * Its two normalized RoundedPolygons, Compose Path, MutableCubic, and path-writer callback are
 * remembered once; each draw rewinds and refills the same path without allocating Cubics or Paths.
 *
 * Only the outline morphs and rotates. The icon is composed independently so checks and other
 * glyphs retain their original proportions. When Android's animator scale is zero, the badge
 * resolves directly to a static state-specific shape and icon.
 */
@Composable
fun MorphingStatusBadge(
    state: MorphingBadgeState,
    accessibilityDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    idleIcon: ImageVector = Icons.Default.Refresh,
    syncingIcon: ImageVector = idleIcon,
    successIcon: ImageVector = Icons.Default.Check,
    errorIcon: ImageVector = Icons.Default.Close,
    containerColorOverride: Color? = null,
    iconColorOverride: Color? = null,
    hapticOnConfirmation: Boolean = false
) {
    val motion = LocalGebetaMotionScheme.current
    val colorScheme = MaterialTheme.colorScheme
    val targetContainerColor = containerColorOverride ?: when (state) {
        MorphingBadgeState.Idle -> colorScheme.primaryContainer
        MorphingBadgeState.Syncing -> colorScheme.primary
        MorphingBadgeState.Success -> colorScheme.tertiaryContainer
        MorphingBadgeState.Error -> colorScheme.errorContainer
    }
    val targetIconColor = iconColorOverride ?: when (state) {
        MorphingBadgeState.Idle -> colorScheme.onPrimaryContainer
        MorphingBadgeState.Syncing -> colorScheme.onPrimary
        MorphingBadgeState.Success -> colorScheme.onTertiaryContainer
        MorphingBadgeState.Error -> colorScheme.onErrorContainer
    }
    val containerColor = animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = motion.defaultEffects(),
        label = "morphing-badge-container-color"
    )
    val iconColor = animateColorAsState(
        targetValue = targetIconColor,
        animationSpec = motion.defaultEffects(),
        label = "morphing-badge-icon-color"
    )
    val targetMorphProgress = when (state) {
        MorphingBadgeState.Idle -> 0.04f
        MorphingBadgeState.Syncing -> 0.52f
        MorphingBadgeState.Success -> 0.96f
        MorphingBadgeState.Error -> 0.20f
    }
    val baseMorphProgress = animateFloatAsState(
        targetValue = targetMorphProgress,
        animationSpec = motion.defaultSpatial(),
        label = "morphing-badge-state-morph"
    )

    val isAnimatedSync = state == MorphingBadgeState.Syncing && motion.animationsEnabled
    val activeTransition = if (isAnimatedSync) {
        rememberInfiniteTransition(label = "morphing-badge-sync-transition")
    } else {
        null
    }
    val pulseState: State<Float> = if (activeTransition != null) {
        val cycleMillis = (1_050f * motion.systemAnimatorDurationScale)
            .roundToInt()
            .coerceIn(1, 12_000)
        activeTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = cycleMillis,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "morphing-badge-sync-pulse"
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }

    val morph = remember {
        Morph(
            start = RoundedPolygon(
                numVertices = 8,
                radius = 0.47f,
                centerX = 0.5f,
                centerY = 0.5f,
                rounding = CornerRounding(radius = 0.11f, smoothing = 0.22f)
            ),
            end = RoundedPolygon(
                numVertices = 6,
                radius = 0.47f,
                centerX = 0.5f,
                centerY = 0.5f,
                rounding = CornerRounding(radius = 0.18f, smoothing = 0.42f)
            )
        )
    }
    val reusablePath = remember { Path() }
    val reusableCubic = remember { MutableCubic() }
    val pathWriter = remember(reusablePath) { ReusableMorphPathWriter(reusablePath) }
    val haptics = LocalHapticFeedback.current
    val previousState = remember { mutableStateOf(state) }
    LaunchedEffect(state, hapticOnConfirmation) {
        if (
            hapticOnConfirmation &&
            state == MorphingBadgeState.Success &&
            previousState.value != state
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        previousState.value = state
    }

    Box(
        modifier = modifier
            .size(size)
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityDescription
                if (state == MorphingBadgeState.Syncing || state == MorphingBadgeState.Success) {
                    liveRegion = LiveRegionMode.Polite
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = if (isAnimatedSync) (pulseState.value - 0.5f) * 14f else 0f
                }
        ) {
            val pulse = if (isAnimatedSync) pulseState.value else 0.5f
            val progress = (
                baseMorphProgress.value +
                    if (isAnimatedSync) (pulse - 0.5f) * 0.16f else 0f
                ).coerceIn(0f, 1f)
            pathWriter.rewind()
            morph.forEachCubic(progress, reusableCubic, pathWriter.onCubic)
            pathWriter.close()

            val canvasSize = this.size
            val badgeSide = canvasSize.minDimension * 0.92f
            val inset = (canvasSize.minDimension - badgeSide) / 2f
            withTransform({
                translate(left = inset, top = inset)
                scale(scaleX = badgeSide, scaleY = badgeSide, pivot = Offset.Zero)
            }) {
                drawPath(path = reusablePath, color = containerColor.value)
            }
        }

        AnimatedContent(
            targetState = state,
            transitionSpec = {
                (
                    fadeIn(animationSpec = motion.fastEffects()) +
                        scaleIn(
                            initialScale = 0.72f,
                            animationSpec = motion.fastSpatial()
                        )
                    ) togetherWith (
                    fadeOut(animationSpec = motion.fastEffects()) +
                        scaleOut(
                            targetScale = 0.72f,
                            animationSpec = motion.fastSpatial()
                        )
                    )
            },
            contentAlignment = Alignment.Center,
            label = "morphing-badge-icon-transition"
        ) { iconState ->
            val icon = when (iconState) {
                MorphingBadgeState.Idle -> idleIcon
                MorphingBadgeState.Syncing -> syncingIcon
                MorphingBadgeState.Success -> successIcon
                MorphingBadgeState.Error -> errorIcon
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor.value,
                modifier = Modifier.size(size * 0.43f)
            )
        }
    }
}

private class ReusableMorphPathWriter(private val path: Path) {
    private var hasStarted = false

    val onCubic: (MutableCubic) -> Unit = { cubic ->
        if (!hasStarted) {
            path.moveTo(cubic.anchor0X, cubic.anchor0Y)
            hasStarted = true
        }
        path.cubicTo(
            cubic.control0X,
            cubic.control0Y,
            cubic.control1X,
            cubic.control1Y,
            cubic.anchor1X,
            cubic.anchor1Y
        )
    }

    fun rewind() {
        path.rewind()
        hasStarted = false
    }

    fun close() {
        if (hasStarted) path.close()
    }
}

@Composable
private fun MorphingBadgePreview(themeMode: String, state: MorphingBadgeState) {
    val description = stringResource(
        when (state) {
            MorphingBadgeState.Idle -> R.string.morph_badge_preview_idle_accessibility
            MorphingBadgeState.Syncing -> R.string.morph_badge_preview_syncing_accessibility
            MorphingBadgeState.Success -> R.string.morph_badge_preview_success_accessibility
            MorphingBadgeState.Error -> R.string.vault_badge_error_accessibility
        }
    )
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                MorphingStatusBadge(
                    state = state,
                    accessibilityDescription = description,
                    size = 64.dp
                )
            }
        }
    }
}

@Preview(name = "Morphing badge · Idle · Light", showBackground = true)
@Composable
private fun MorphingBadgeIdleLightPreview() =
    MorphingBadgePreview("light", MorphingBadgeState.Idle)

@Preview(name = "Morphing badge · Syncing · Light", showBackground = true)
@Composable
private fun MorphingBadgeSyncingLightPreview() =
    MorphingBadgePreview("light", MorphingBadgeState.Syncing)

@Preview(name = "Morphing badge · Success · Light", showBackground = true)
@Composable
private fun MorphingBadgeSuccessLightPreview() =
    MorphingBadgePreview("light", MorphingBadgeState.Success)

@Preview(name = "Morphing badge · Idle · Dark", showBackground = true)
@Composable
private fun MorphingBadgeIdleDarkPreview() =
    MorphingBadgePreview("dark", MorphingBadgeState.Idle)

@Preview(name = "Morphing badge · Syncing · Dark", showBackground = true)
@Composable
private fun MorphingBadgeSyncingDarkPreview() =
    MorphingBadgePreview("dark", MorphingBadgeState.Syncing)

@Preview(name = "Morphing badge · Success · Dark", showBackground = true)
@Composable
private fun MorphingBadgeSuccessDarkPreview() =
    MorphingBadgePreview("dark", MorphingBadgeState.Success)
