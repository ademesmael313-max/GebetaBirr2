package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.InternalTransferSuggestion
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.util.CurrencyUtils

@Composable
fun GebetaTransferPairCard(
    suggestion: InternalTransferSuggestion,
    isBalanceHidden: Boolean,
    isLinked: Boolean,
    onLink: () -> Unit,
    onNotTransfer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val debitProviderCode = suggestion.debit.bankCode
    val creditProviderCode = suggestion.credit.bankCode
    val debitName = stringResource(budgetProviderNameResource(debitProviderCode))
    val creditName = stringResource(budgetProviderNameResource(creditProviderCode))
    val directionDescription = stringResource(
        R.string.transfer_pair_direction_accessibility,
        debitName,
        creditName
    )
    val amount = if (isBalanceHidden) {
        stringResource(R.string.balance_hidden_placeholder)
    } else {
        stringResource(
            R.string.transfer_pair_amount,
            CurrencyUtils.formatAmount(suggestion.debit.amount)
        )
    }
    val amountDescription = if (isBalanceHidden) {
        stringResource(R.string.transfer_pair_amount_hidden_accessibility)
    } else {
        stringResource(R.string.transfer_pair_amount_accessibility, amount)
    }
    val deltaMinutes = (suggestion.timestampDeltaMillis / MILLIS_PER_MINUTE)
        .coerceAtLeast(1L)
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()
    val deltaText = when {
        deltaMinutes < MINUTES_PER_HOUR ->
            stringResource(R.string.transfer_pair_delta_minutes, deltaMinutes)
        deltaMinutes % MINUTES_PER_HOUR == 0 ->
            stringResource(R.string.transfer_pair_delta_hours, deltaMinutes / MINUTES_PER_HOUR)
        else -> stringResource(
            R.string.transfer_pair_delta_hours_minutes,
            deltaMinutes / MINUTES_PER_HOUR,
            deltaMinutes % MINUTES_PER_HOUR
        )
    }
    val hapticFeedback = LocalHapticFeedback.current
    val animatedGap by animateDpAsState(
        targetValue = if (isLinked) 7.dp else 20.dp,
        animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
        label = "transfer-provider-snap-gap"
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (isLinked) 1.06f else 1f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "transfer-provider-pulse"
    )
    val connectorColor by animateColorAsState(
        targetValue = if (isLinked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
        animationSpec = tween(durationMillis = 300),
        label = "transfer-connector-color"
    )
    val arrowMotion = rememberInfiniteTransition(label = "transfer-arrow-motion")
    val arrowOffset by arrowMotion.animateFloat(
        initialValue = -1.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "transfer-arrow-offset"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.transfer_pair_suggestion_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.transfer_pair_local_only_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics { contentDescription = directionDescription },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransferProviderNode(
                    bankCode = debitProviderCode,
                    label = debitName,
                    scale = animatedScale
                )
                Spacer(Modifier.width(animatedGap))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = connectorColor,
                    modifier = Modifier.offset(x = arrowOffset.dp)
                )
                Spacer(Modifier.width(animatedGap))
                TransferProviderNode(
                    bankCode = creditProviderCode,
                    label = creditName,
                    scale = animatedScale
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = amount,
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = amountDescription
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = deltaText,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedContent(
                targetState = isLinked,
                transitionSpec = {
                    (scaleIn(animationSpec = tween(190), initialScale = 0.84f) + fadeIn(tween(190)))
                        .togetherWith(scaleOut(animationSpec = tween(140), targetScale = 0.84f) + fadeOut(tween(140)))
                },
                label = "transfer-link-confirmation"
            ) { linked ->
                if (linked) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .animateContentSize(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = stringResource(R.string.transfer_pair_linked),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onLink()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.transfer_pair_link))
                        }
                        OutlinedButton(
                            onClick = onNotTransfer,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.transfer_pair_not_transfer))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferProviderNode(
    bankCode: String,
    label: String,
    scale: Float
) {
    val bankInfo = BankRegistry.findByCode(bankCode)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.widthIn(max = 122.dp)
    ) {
        if (bankInfo != null) {
            MiniBankLogo(
                bankInfo = bankInfo,
                size = 40.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
            )
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
            ) {
                Box(modifier = Modifier.padding(9.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60
