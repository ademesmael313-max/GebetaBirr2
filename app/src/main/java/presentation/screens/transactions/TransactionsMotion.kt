package com.gebetabirr.ethiopia.presentation.screens.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.components.BankLogoImage
import com.gebetabirr.ethiopia.presentation.theme.defaultEffects
import com.gebetabirr.ethiopia.presentation.theme.defaultSpatial
import com.gebetabirr.ethiopia.presentation.theme.fastEffects
import com.gebetabirr.ethiopia.presentation.theme.fastSpatial

private data class TransactionFilterOption(
    val type: TransactionType?,
    val labelRes: Int
)

private val TransactionFilterOptions = listOf(
    TransactionFilterOption(type = null, labelRes = R.string.tab_all),
    TransactionFilterOption(type = TransactionType.CREDIT, labelRes = R.string.income),
    TransactionFilterOption(type = TransactionType.DEBIT, labelRes = R.string.expense)
)

/** Compact, mutually-exclusive transaction direction rail with a spring-sliding selection pill. */
@Composable
fun GebetaTransactionFilterRail(
    selectedType: TransactionType?,
    onTypeSelected: (TransactionType?) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = TransactionFilterOptions.indexOfFirst { it.type == selectedType }
        .coerceAtLeast(0)
    val scheme = MaterialTheme.colorScheme
    val indicatorColorTarget = when (selectedType) {
        TransactionType.CREDIT -> scheme.secondary
        TransactionType.DEBIT -> scheme.tertiary
        null -> scheme.primary
    }
    val indicatorColor by animateColorAsState(
        targetValue = indicatorColorTarget,
        animationSpec = defaultEffects(),
        label = "transaction-filter-indicator-color"
    )
    val activeLabel = stringResource(TransactionFilterOptions[selectedIndex].labelRes)
    val activeFilterAnnouncement = stringResource(
        R.string.transactions_filter_active,
        activeLabel
    )
    val haptics = LocalHapticFeedback.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.62f))
            .padding(4.dp)
            .semantics {
                stateDescription = activeFilterAnnouncement
                liveRegion = LiveRegionMode.Polite
            }
    ) {
        val optionWidth = maxWidth / TransactionFilterOptions.size.toFloat()
        val indicatorOffset by animateDpAsState(
            targetValue = optionWidth * selectedIndex.toFloat(),
            animationSpec = defaultSpatial(),
            label = "transaction-filter-indicator-position"
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(optionWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
                .background(indicatorColor)
        )

        Row(Modifier.fillMaxSize().selectableGroup()) {
            TransactionFilterOptions.forEach { option ->
                val isSelected = option.type == selectedType
                val interactionSource = remember(option.type) { MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (isPressed) 0.95f else 1f,
                    animationSpec = fastSpatial(),
                    label = "transaction-filter-press-scale-${option.type}"
                )
                val contentColorTarget = if (isSelected) {
                    when (option.type) {
                        TransactionType.CREDIT -> scheme.onSecondary
                        TransactionType.DEBIT -> scheme.onTertiary
                        null -> scheme.onPrimary
                    }
                } else {
                    scheme.onSurfaceVariant
                }
                val contentColor by animateColorAsState(
                    targetValue = contentColorTarget,
                    animationSpec = fastEffects(),
                    label = "transaction-filter-content-color-${option.type}"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .selectable(
                            selected = isSelected,
                            onClick = {
                                if (!isSelected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onTypeSelected(option.type)
                            },
                            role = Role.RadioButton,
                            interactionSource = interactionSource,
                            indication = null
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(option.labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Newest-first / amount-high-to-low action with a spring-flipping sort glyph and changing label. */
@Composable
fun GebetaSortToggleChip(
    isAmountSort: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(
        if (isAmountSort) {
            R.string.transactions_sort_amount_high_low
        } else {
            R.string.transactions_sort_newest_first
        }
    )
    val announcement = stringResource(R.string.transactions_sort_accessibility, label)
    val rotation by animateFloatAsState(
        targetValue = if (isAmountSort) 180f else 0f,
        animationSpec = defaultSpatial(),
        label = "transaction-sort-icon-flip"
    )

    OutlinedButton(
        onClick = onToggle,
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics {
                stateDescription = announcement
                liveRegion = LiveRegionMode.Polite
            }
    ) {
        Icon(
            imageVector = Icons.Default.Sort,
            contentDescription = null,
            modifier = Modifier
                .size(18.dp)
                .rotate(rotation)
        )
        Spacer(Modifier.width(8.dp))
        Crossfade(
            targetState = isAmountSort,
            animationSpec = defaultEffects(),
            label = "transaction-sort-label"
        ) { amountSort ->
            Text(
                text = stringResource(
                    if (amountSort) {
                        R.string.transactions_sort_amount_high_low
                    } else {
                        R.string.transactions_sort_newest_first
                    }
                ),
                maxLines = 1
            )
        }
    }
}

/** A provider chip that makes the selected bank and its clear action explicit. */
@Composable
internal fun TransactionProviderChip(
    bankCode: String,
    selected: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bankInfo = remember(bankCode) { BankRegistry.findByCode(bankCode) }
    val providerName = bankInfo?.name ?: bankCode
    val scheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (selected) scheme.secondaryContainer
        else scheme.surfaceVariant.copy(alpha = 0.42f),
        animationSpec = defaultEffects(),
        label = "provider-chip-container-$bankCode"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        animationSpec = defaultEffects(),
        label = "provider-chip-label-$bankCode"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.outline.copy(alpha = 0.48f),
        animationSpec = defaultEffects(),
        label = "provider-chip-border-$bankCode"
    )
    val selectionStateDescription = stringResource(
        if (selected) {
            R.string.transactions_provider_filter_selected
        } else {
            R.string.transactions_provider_filter_not_selected
        }
    )
    val clearDescription = stringResource(
        R.string.transactions_clear_provider_filter,
        providerName
    )
    val chipShape = RoundedCornerShape(24.dp)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .animateContentSize(animationSpec = defaultSpatial())
                .clip(chipShape)
                .background(containerColor, chipShape)
                .border(BorderStroke(1.dp, borderColor), chipShape)
                .selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = onClick
                )
                .semantics { stateDescription = selectionStateDescription }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (bankInfo != null) {
                BankLogoImage(
                    bankInfo = bankInfo,
                    size = 24.dp,
                    imageModifier = Modifier.clearAndSetSemantics { }
                )
            } else {
                Icon(
                    imageVector = Icons.Default.AccountBalance,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = providerName,
                style = MaterialTheme.typography.labelMedium,
                color = labelColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 148.dp)
            )
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(fastEffects()) +
                    scaleIn(animationSpec = fastSpatial(), initialScale = 0.72f),
                exit = fadeOut(fastEffects()) +
                    scaleOut(animationSpec = fastSpatial(), targetScale = 0.72f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = labelColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(fastEffects()) +
                scaleIn(animationSpec = fastSpatial(), initialScale = 0.72f),
            exit = fadeOut(fastEffects()) +
                scaleOut(animationSpec = fastSpatial(), targetScale = 0.72f)
        ) {
            IconButton(
                onClick = onClear,
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = clearDescription }
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun TransactionNoResults(
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.transactions_no_results_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.transactions_no_results_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        OutlinedButton(
            onClick = onResetFilters,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(stringResource(R.string.transactions_reset_filters))
        }
    }
}
