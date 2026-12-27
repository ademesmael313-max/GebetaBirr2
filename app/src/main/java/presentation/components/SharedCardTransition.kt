package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.OverlayClip
import androidx.compose.animation.core.animateDp
import androidx.compose.ui.geometry.Rect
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
import com.gebetabirr.ethiopia.presentation.theme.defaultSpatial
import com.gebetabirr.ethiopia.presentation.theme.fastEffects
import com.gebetabirr.ethiopia.presentation.theme.slowSpatial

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
    const val TRANSACTIONS = "transactions"
}

/** Transaction receipt pairs stay stable while rows are filtered, sorted, or recomposed. */
object TransactionReceiptSharedKeys {
    fun surface(transactionId: Long, namespace: String): String =
        "transaction_${namespace.lowercase()}_receipt_surface_$transactionId"

    fun logo(transactionId: Long, namespace: String): String =
        "transaction_${namespace.lowercase()}_receipt_logo_$transactionId"

    fun amount(transactionId: Long, namespace: String): String =
        "transaction_${namespace.lowercase()}_receipt_amount_$transactionId"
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

    val cornerRadiusSpec = slowSpatial<Dp>()
    val cornerRadius by transition.animatedVisibilityScope.transition.animateDp(
        transitionSpec = { cornerRadiusSpec },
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
    zIndexInOverlay: Float = 1f
): Modifier {
    if (transition == null) return this

    val boundsSpec = defaultSpatial<Rect>()
    val fadeInSpec = fastEffects<Float>()
    val fadeOutSpec = fastEffects<Float>()
    return with(transition.sharedTransitionScope) {
        this@sharedBoundsTransition.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = transition.animatedVisibilityScope,
            enter = fadeIn(animationSpec = fadeInSpec),
            exit = fadeOut(animationSpec = fadeOutSpec),
            boundsTransform = { _, _ -> boundsSpec },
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

    val boundsSpec = defaultSpatial<Rect>()
    return with(transition.sharedTransitionScope) {
        this@sharedElementTransition.sharedElement(
            state = rememberSharedContentState(key),
            animatedVisibilityScope = transition.animatedVisibilityScope,
            boundsTransform = { _, _ -> boundsSpec },
            zIndexInOverlay = zIndexInOverlay,
            clipInOverlayDuringTransition = OverlayClip(clipShape)
        ).clip(clipShape)
    }
}
