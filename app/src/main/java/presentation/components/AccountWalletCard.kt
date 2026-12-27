package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.presentation.theme.defaultEffects
import com.gebetabirr.ethiopia.presentation.theme.fastEffects
import com.gebetabirr.ethiopia.presentation.theme.fastSpatial
import com.gebetabirr.ethiopia.presentation.theme.isGebetaMotionEnabled
import com.gebetabirr.ethiopia.presentation.theme.slowEffects
import com.gebetabirr.ethiopia.util.CurrencyUtils
import kotlin.math.abs

internal fun displayAccountMask(accountMask: String): String? = when {
    accountMask == "****0000" -> null
    accountMask.startsWith("****") && accountMask.length >= 8 ->
        "•••• ${accountMask.takeLast(4)}"
    else -> accountMask.takeIf { it.isNotBlank() }
}

/**
 * Big, colourful wallet card used in the accounts carousel.
 */
@Composable
fun AccountWalletCard(
    account: BankAccount,
    hidden: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pageOffset: Float = 0f,
    isSelected: Boolean = false,
    playBalanceReveal: Boolean = false,
    sharedTransition: SharedCardTransitionContext? = null,
    deckTransition: SharedCardTransitionContext? = null,
    clickEnabled: Boolean = true,
    staggerIndex: Int = 0,
    arrivalPulse: AccountArrivalPulse? = null
) {
    val bankInfo = BankRegistry.findByCode(account.bankCode) ?: return
    val clipboard = LocalClipboardManager.current
    val motionEnabled = isGebetaMotionEnabled()
    val normalizedPageOffset = if (motionEnabled) pageOffset.coerceIn(-1f, 1f) else 0f
    val logoFocus = 1f - abs(normalizedPageOffset)
    val logoBounce = rememberCardLogoBounce(account.id, isSelected)
    val density = LocalDensity.current
    val balancePulse = remember(account.id) { Animatable(0f) }
    val balanceRevealSpec = slowEffects<Float>()
    val balanceSettleSpec = defaultEffects<Float>()
    val arrivalPulseProgress = remember(account.id) { Animatable(0f) }
    val arrivalPulseSpec = fastEffects<Float>()
    val displayedBalance = rememberArrivalDisplayBalance(account, hidden, arrivalPulse, motionEnabled)

    LaunchedEffect(account.id, arrivalPulse?.updateId, motionEnabled) {
        if (arrivalPulse != null && motionEnabled) {
            arrivalPulseProgress.snapTo(0f)
            arrivalPulseProgress.animateTo(1f, animationSpec = arrivalPulseSpec)
            arrivalPulseProgress.animateTo(0f, animationSpec = arrivalPulseSpec)
        } else {
            arrivalPulseProgress.snapTo(0f)
        }
    }

    LaunchedEffect(account.id, playBalanceReveal, motionEnabled) {
        if (playBalanceReveal && motionEnabled) {
            balancePulse.snapTo(0f)
            balancePulse.animateTo(targetValue = 1f, animationSpec = balanceRevealSpec)
            balancePulse.animateTo(targetValue = 0f, animationSpec = balanceSettleSpec)
        } else {
            balancePulse.snapTo(0f)
        }
    }

    val brand = try {
        Color(android.graphics.Color.parseColor(bankInfo.brandColorHex))
    } catch (e: Exception) {
        MaterialTheme.colorScheme.primary
    }
    val gradient = Brush.linearGradient(
        listOf(lerp(brand, Color.Black, 0.24f), lerp(brand, Color.Black, 0.56f))
    )
    val displayName = when (bankInfo.code) {
        "CBE" -> stringResource(R.string.bank_display_cbe)
        "TELEBIRR" -> stringResource(R.string.bank_display_telebirr)
        "MPESA" -> stringResource(R.string.bank_display_mpesa)
        "CBEBIRR" -> stringResource(R.string.bank_display_cbe_birr)
        else -> bankInfo.name
    }
    val displayMask = displayAccountMask(account.accountMask)
    val cardShape = sharedCardShape(
        transition = sharedTransition,
        expanded = false,
        collapsedCornerRadius = 24.dp
    )
    val deckCardShape = RoundedCornerShape(24.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(202.dp)
            .shadow(elevation = 2.dp, shape = deckCardShape, clip = false)
            .accountPageDepth(
                pageOffset = normalizedPageOffset,
                motionEnabled = motionEnabled,
                cameraDistancePx = 28f * density.density
            )
            .sharedBoundsTransition(
                transition = sharedTransition,
                key = SharedCardKeys.providerCard(account.id),
                clipShape = cardShape,
                zIndexInOverlay = 0f
            )
            .sharedBoundsTransition(
                transition = deckTransition,
                key = AccountDeckFanOutKeys.card(account.id),
                clipShape = deckCardShape,
                zIndexInOverlay = 1f
            )
            .clip(deckCardShape)
            .background(gradient)
            .border(1.dp, Color.White.copy(alpha = 0.12f), deckCardShape)
            .pressScaleClickable(onClick = onClick, enabled = clickEnabled)
            .drawAccountArrivalPulse(
                type = arrivalPulse?.type,
                progress = arrivalPulseProgress.value,
                cornerRadius = 24.dp
            )
    ) {
        val cardWidthPx = with(density) {
            if (maxWidth.value.isFinite()) maxWidth.toPx() else 0f
        }
        val parallaxSheenTint = MaterialTheme.colorScheme.onSurface
        val parallaxSheenBrush = remember(parallaxSheenTint) {
            Brush.linearGradient(
                listOf(
                    Color.Transparent,
                    parallaxSheenTint.copy(alpha = 0.12f),
                    Color.Transparent
                )
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .accountParallaxX(
                    pageOffset = normalizedPageOffset,
                    cardWidthPx = cardWidthPx,
                    shiftFraction = 0.18f,
                    motionEnabled = motionEnabled
                )
                .background(parallaxSheenBrush)
        )
        CardSelectionSheen(
            key = account.id,
            isSelected = isSelected,
            modifier = Modifier.matchParentSize()
        )
        Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        modifier = Modifier.sharedBoundsTransition(
                            transition = sharedTransition,
                            key = SharedCardKeys.providerName(account.id)
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.verified_account_for_bank, displayName),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .accountParallaxX(
                            pageOffset = normalizedPageOffset,
                            cardWidthPx = cardWidthPx,
                            shiftFraction = -0.08f,
                            motionEnabled = motionEnabled
                        )
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(
                            width = 1.dp,
                            color = brand.copy(alpha = 0.08f + logoFocus * 0.22f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .graphicsLayer {
                            val bounce = logoBounce.value
                            val focusScale = 0.96f + logoFocus * 0.04f
                            scaleX = focusScale * bounce
                            scaleY = focusScale * bounce
                            rotationZ = -normalizedPageOffset * 6f + (1f - bounce) * 3f
                            translationY = if (motionEnabled) -logoFocus * 3.dp.toPx() else 0f
                            alpha = 1f
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = bankInfo.logoResId),
                        contentDescription = bankInfo.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .sharedElementTransition(
                                transition = sharedTransition,
                                key = SharedCardKeys.providerLogo(account.id)
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (displayMask != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .accountParallaxX(
                                pageOffset = normalizedPageOffset,
                                cardWidthPx = cardWidthPx,
                                shiftFraction = 0.04f,
                                motionEnabled = motionEnabled
                            )
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                clipboard.setText(AnnotatedString(account.accountMask))
                            }
                            .sharedBoundsTransition(
                                transition = sharedTransition,
                                key = SharedCardKeys.providerMask(account.id),
                                clipShape = RoundedCornerShape(50)
                            )
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.18f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = displayMask,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.9f))
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.via_sms),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .accountParallaxX(
                            pageOffset = normalizedPageOffset,
                            cardWidthPx = cardWidthPx,
                            shiftFraction = 0.04f,
                            motionEnabled = motionEnabled
                        )
                ) {
                    Text(
                        text = stringResource(R.string.available_balance),
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.8.sp,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = balancePulse.value * 0.2f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                .graphicsLayer {
                                    val scale = 1f + balancePulse.value * 0.07f
                                    scaleX = scale
                                    scaleY = scale
                                }
                        ) {
                            key(account.id) {
                                GebetaOdometerText(
                                    formattedValue = CurrencyUtils.formatAmount(displayedBalance),
                                    isHidden = hidden,
                                    hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                                    modifier = Modifier.sharedBoundsTransition(
                                        transition = sharedTransition,
                                        key = SharedCardKeys.providerBalance(account.id)
                                    ),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    ),
                                    color = Color.White,
                                    numericValue = displayedBalance,
                                    previousNumericValue = arrivalPulse
                                        ?.takeIf { !hidden && it.newBalance == account.balance }
                                        ?.previousBalance,
                                    animateDigits = motionEnabled,
                                    staggerIndex = staggerIndex
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.currency_etb_code),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .clickable(enabled = clickEnabled, onClick = onClick)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.view_detail),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact white row used when the user taps "View All" on the accounts section.
 */
@Composable
fun AccountListRow(
    account: BankAccount,
    hidden: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sharedTransition: SharedCardTransitionContext? = null,
    deckTransition: SharedCardTransitionContext? = null,
    lastUpdatedLabel: String? = null,
    clickEnabled: Boolean = true,
    staggerIndex: Int = 0,
    arrivalPulse: AccountArrivalPulse? = null
) {
    val bankInfo = BankRegistry.findByCode(account.bankCode) ?: return
    val visibleMask = displayAccountMask(account.accountMask)
    val rowShape = RoundedCornerShape(16.dp)
    val deckShape = if (deckTransition != null) {
        sharedCardShape(
            transition = deckTransition,
            expanded = true,
            collapsedCornerRadius = 24.dp,
            expandedCornerRadius = 16.dp
        )
    } else {
        rowShape
    }
    val updatedLabelSpatialSpec = fastSpatial<IntOffset>()
    val updatedLabelFadeInSpec = fastEffects<Float>()
    val updatedLabelFadeOutSpec = fastEffects<Float>()
    val motionEnabled = isGebetaMotionEnabled()
    val arrivalPulseProgress = remember(account.id) { Animatable(0f) }
    val arrivalPulseSpec = fastEffects<Float>()
    val displayedBalance = rememberArrivalDisplayBalance(account, hidden, arrivalPulse, motionEnabled)

    LaunchedEffect(account.id, arrivalPulse?.updateId, motionEnabled) {
        if (arrivalPulse != null && motionEnabled) {
            arrivalPulseProgress.snapTo(0f)
            arrivalPulseProgress.animateTo(1f, animationSpec = arrivalPulseSpec)
            arrivalPulseProgress.animateTo(0f, animationSpec = arrivalPulseSpec)
        } else {
            arrivalPulseProgress.snapTo(0f)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .pressScaleClickable(onClick = onClick, enabled = clickEnabled)
            .sharedBoundsTransition(
                transition = sharedTransition,
                key = SharedCardKeys.providerCard(account.id),
                clipShape = rowShape,
                zIndexInOverlay = 0f
            )
            .sharedBoundsTransition(
                transition = deckTransition,
                key = AccountDeckFanOutKeys.card(account.id),
                clipShape = deckShape,
                zIndexInOverlay = 1f
            )
            .clip(deckShape)
            .background(MaterialTheme.colorScheme.surface, deckShape)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                shape = deckShape
            )
            .drawAccountArrivalPulse(
                type = arrivalPulse?.type,
                progress = arrivalPulseProgress.value,
                cornerRadius = 16.dp
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BankLogoImage(
            bankInfo = bankInfo,
            size = 40.dp,
            imageModifier = Modifier.sharedElementTransition(
                transition = sharedTransition,
                key = SharedCardKeys.providerLogo(account.id)
            )
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bankInfo.name,
                modifier = Modifier.sharedBoundsTransition(
                    transition = sharedTransition,
                    key = SharedCardKeys.providerName(account.id)
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (visibleMask != null) {
                Text(
                    text = visibleMask,
                    modifier = Modifier.sharedBoundsTransition(
                        transition = sharedTransition,
                        key = SharedCardKeys.providerMask(account.id)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedContent(
                targetState = lastUpdatedLabel,
                transitionSpec = {
                    (
                        fadeIn(animationSpec = updatedLabelFadeInSpec) +
                            slideInVertically(animationSpec = updatedLabelSpatialSpec) { height -> height / 2 }
                    ) togetherWith (
                        fadeOut(animationSpec = updatedLabelFadeOutSpec) +
                            slideOutVertically(animationSpec = updatedLabelSpatialSpec) { height -> -height / 2 }
                    )
                },
                label = "account-last-updated-${account.id}"
            ) { updatedLabel ->
                if (updatedLabel != null) {
                    Text(
                        text = updatedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        key(account.id) {
            GebetaOdometerText(
                formattedValue = CurrencyUtils.formatAmount(displayedBalance),
                isHidden = hidden,
                hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                modifier = Modifier
                    .widthIn(max = 120.dp)
                    .sharedBoundsTransition(
                        transition = sharedTransition,
                        key = SharedCardKeys.providerBalance(account.id)
                    ),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                numericValue = displayedBalance,
                previousNumericValue = arrivalPulse
                    ?.takeIf { !hidden && it.newBalance == account.balance }
                    ?.previousBalance,
                animateDigits = motionEnabled,
                staggerIndex = staggerIndex
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp)
        )
    }
}
