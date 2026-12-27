package com.gebetabirr.ethiopia.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import com.gebetabirr.ethiopia.presentation.theme.defaultEffects
import com.gebetabirr.ethiopia.presentation.theme.defaultSpatial
import com.gebetabirr.ethiopia.presentation.theme.fastEffects
import com.gebetabirr.ethiopia.presentation.theme.fastSpatial

/** Motion specs are sampled in composition and captured by NavHost's non-composable callbacks. */
internal data class GebetaNavTransitionSpecs(
    val fastEffects: FiniteAnimationSpec<Float>,
    val defaultEffects: FiniteAnimationSpec<Float>,
    val fadeThroughEnterEffects: FiniteAnimationSpec<Float>,
    val fastSpatial: FiniteAnimationSpec<Float>,
    val spatialOffset: FiniteAnimationSpec<IntOffset>
)

@Composable
internal fun rememberGebetaNavTransitionSpecs(): GebetaNavTransitionSpecs =
    GebetaNavTransitionSpecs(
        fastEffects = fastEffects<Float>(),
        defaultEffects = defaultEffects<Float>(),
        fadeThroughEnterEffects = defaultEffects<Float>(delayMillis = 70),
        fastSpatial = fastSpatial<Float>(),
        spatialOffset = defaultSpatial<IntOffset>()
    )

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.gebetaEnterTransition(
    offsetPx: Int,
    specs: GebetaNavTransitionSpecs
): EnterTransition = if (isTopLevelTabSwitch()) {
    fadeThroughEnter(specs)
} else {
    fadeIn(animationSpec = specs.defaultEffects) +
        slideIntoContainer(
            towards = AnimatedContentTransitionScope.SlideDirection.Start,
            animationSpec = specs.spatialOffset,
            initialOffset = { offsetPx }
        )
}

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.gebetaExitTransition(
    offsetPx: Int,
    specs: GebetaNavTransitionSpecs
): ExitTransition = if (isTopLevelTabSwitch()) {
    fadeOut(animationSpec = specs.fastEffects)
} else {
    fadeOut(animationSpec = specs.fastEffects) +
        slideOutOfContainer(
            towards = AnimatedContentTransitionScope.SlideDirection.Start,
            animationSpec = specs.spatialOffset,
            targetOffset = { offsetPx }
        )
}

/**
 * Navigation Compose 2.9.x seeks these regular pop transitions for system predictive back. Its
 * callbacks do not expose the swipe edge, so a detail-to-source pop keeps the source stationary and
 * lets shared bounds provide the direction-independent path to a matched source card. If the source
 * is not composed, the detail's scale/fade exit below is the fallback.
 */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.gebetaPopEnterTransition(
    offsetPx: Int,
    specs: GebetaNavTransitionSpecs
): EnterTransition = when {
    isTopLevelTabSwitch() -> fadeThroughEnter(specs)
    isPoppingSharedCardDetail() -> EnterTransition.None
    else -> fadeIn(animationSpec = specs.defaultEffects) +
        scaleIn(initialScale = 0.96f, animationSpec = specs.fastSpatial) +
        slideIntoContainer(
            towards = AnimatedContentTransitionScope.SlideDirection.End,
            animationSpec = specs.spatialOffset,
            initialOffset = { offsetPx }
        )
}

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.gebetaPopExitTransition(
    offsetPx: Int,
    specs: GebetaNavTransitionSpecs
): ExitTransition = when {
    isTopLevelTabSwitch() -> fadeOut(animationSpec = specs.fastEffects)
    isPoppingSharedCardDetail() -> fadeOut(animationSpec = specs.fastEffects) +
        scaleOut(targetScale = 0.92f, animationSpec = specs.fastSpatial)
    else -> fadeOut(animationSpec = specs.fastEffects) +
        scaleOut(targetScale = 0.92f, animationSpec = specs.fastSpatial) +
        slideOutOfContainer(
            towards = AnimatedContentTransitionScope.SlideDirection.End,
            animationSpec = specs.spatialOffset,
            targetOffset = { offsetPx }
        )
}

/** Theme-colored destination surface; detail exits expose the screen underneath with live corners. */
@Composable
internal fun GebetaPredictiveBackContainer(
    animatedVisibilityScope: AnimatedVisibilityScope,
    roundOnPredictivePop: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val cornerRadiusSpec = defaultSpatial<Dp>()
    val cornerRadius by animatedVisibilityScope.transition.animateDp(
        transitionSpec = { cornerRadiusSpec },
        label = "navigation-predictive-back-corner-radius"
    ) { state ->
        if (roundOnPredictivePop && state == EnterExitState.PostExit) 24.dp else 0.dp
    }
    val background = androidx.compose.material3.MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                shape = RoundedCornerShape(cornerRadius)
                clip = true
            }
            .background(background)
    ) {
        content()
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTopLevelTabSwitch(): Boolean =
    initialState.destination.route.isTopLevelRoute() &&
        targetState.destination.route.isTopLevelRoute() &&
        initialState.destination.route != targetState.destination.route

private fun String?.isTopLevelRoute(): Boolean = when (this) {
    Screen.Home.route,
    Screen.Transactions.route,
    Screen.CryptoBalances.route,
    Screen.PropFirm.route,
    Screen.Settings.route -> true
    else -> false
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isPoppingSharedCardDetail(): Boolean =
    initialState.destination.route.isSharedCardDetailRoute() &&
        initialState.destination.route != targetState.destination.route

private fun String?.isSharedCardDetailRoute(): Boolean = when (this) {
    Screen.Detail.route,
    Screen.CryptoExchangeDetail.route -> true
    else -> false
}

private fun fadeThroughEnter(specs: GebetaNavTransitionSpecs): EnterTransition =
    fadeIn(animationSpec = specs.fadeThroughEnterEffects) + scaleIn(
        initialScale = 0.98f,
        animationSpec = specs.fastSpatial
    )
