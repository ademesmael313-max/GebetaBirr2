package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.OverlayClip
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Carries the nav destination's visibility scope into shared-card source and target composables. */
@OptIn(ExperimentalSharedTransitionApi::class)
data class SharedCardTransitionContext(
    val sharedTransitionScope: SharedTransitionScope,
    val animatedVisibilityScope: AnimatedVisibilityScope,
    val keyNamespace: String = SharedCardTransitionNamespaces.DEFAULT
)

object SharedCardTransitionNamespaces {
    const val DEFAULT = "default"
    const val HOME = "home"
    const val CRYPTO_BALANCES = "crypto_balances"
}

/** Stable, namespaced keys. Provider keys use account IDs so duplicate accounts at one institution
 * cannot register as competing shared elements; exchange keys include both their canonical exchange
 * code and the source route namespace so simultaneously composing NavHost entries cannot collide.
 */
object SharedCardKeys {
    fun providerCard(accountId: Long): String = "provider_card_$accountId"
    fun providerLogo(accountId: Long): String = "provider_logo_$accountId"
    fun providerName(accountId: Long): String = "provider_name_$accountId"
    fun providerMask(accountId: Long): String = "provider_mask_$accountId"
    fun providerBalance(accountId: Long): String = "provider_balance_$accountId"

    fun exchangeCard(
        exchangeCode: String,
        namespace: String = SharedCardTransitionNamespaces.DEFAULT
    ): String = "exchange_${namespace.lowercase()}_card_${exchangeCode.lowercase()}"

    fun exchangeLogo(
        exchangeCode: String,
        namespace: String = SharedCardTransitionNamespaces.DEFAULT
    ): String = "exchange_${namespace.lowercase()}_logo_${exchangeCode.lowercase()}"

    fun exchangeName(
        exchangeCode: String,
        namespace: String = SharedCardTransitionNamespaces.DEFAULT
    ): String = "exchange_${namespace.lowercase()}_name_${exchangeCode.lowercase()}"

    fun exchangeBalance(
        exchangeCode: String,
        asset: String,
        namespace: String = SharedCardTransitionNamespaces.DEFAULT
    ): String = "exchange_${namespace.lowercase()}_balance_${exchangeCode.lowercase()}_${asset.uppercase()}"
}

/**
 * The collapsed card remains generously rounded. The detail target animates its corners toward a
 * slightly tighter Material surface shape as it enters, then reverses to the card radius on back.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun sharedCardShape(
    transition: SharedCardTransitionContext?,
    expanded: Boolean,
    collapsedCornerRadius: Dp = 26.dp,
    expandedCornerRadius: Dp = 18.dp
): Shape {
    if (transition == null || !expanded) return RoundedCornerShape(collapsedCornerRadius)

    val cornerRadius by transition.animatedVisibilityScope.transition.animateDp(
        transitionSpec = {
            tween(durationMillis = 360, easing = FastOutSlowInEasing)
        },
        label = "shared-card-corner-radius"
    ) { state ->
        if (state == EnterExitState.Visible) expandedCornerRadius else collapsedCornerRadius
    }
    return RoundedCornerShape(cornerRadius)
}

/** Bounds are spring-driven; shape clipping is applied both to the on-screen content and overlay. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedBoundsTransition(
    transition: SharedCardTransitionContext?,
    key: Any,
    clipShape: Shape = RectangleShape,
    zIndexInOverlay: Float = 1f,
    boundsDampingRatio: Float = 0.86f,
    boundsStiffness: Float = 400f
): Modifier {
    if (transition == null) return this

    return with(transition.sharedTransitionScope) {
        this@sharedBoundsTransition.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = transition.animatedVisibilityScope,
            enter = fadeIn(animationSpec = tween(durationMillis = 150)),
            exit = fadeOut(animationSpec = tween(durationMillis = 110)),
            boundsTransform = { _, _ ->
                spring(dampingRatio = boundsDampingRatio, stiffness = boundsStiffness)
            },
            zIndexInOverlay = zIndexInOverlay,
            clipInOverlayDuringTransition = OverlayClip(clipShape)
        ).clip(clipShape)
    }
}

/**
 * For artwork that is identical at both endpoints. Use [sharedBoundsTransition] when the content
 * itself changes (for example, a compact balance row becoming a large account header).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedElementTransition(
    transition: SharedCardTransitionContext?,
    key: Any,
    clipShape: Shape = RectangleShape,
    zIndexInOverlay: Float = 1f
): Modifier {
    if (transition == null) return this

    return with(transition.sharedTransitionScope) {
        this@sharedElementTransition.sharedElement(
            state = rememberSharedContentState(key),
            animatedVisibilityScope = transition.animatedVisibilityScope,
            boundsTransform = { _, _ ->
                spring(dampingRatio = 0.88f, stiffness = 440f)
            },
            zIndexInOverlay = zIndexInOverlay,
            clipInOverlayDuringTransition = OverlayClip(clipShape)
        ).clip(clipShape)
    }
}
