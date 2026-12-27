package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.LocalGebetaMotionScheme
import com.gebetabirr.ethiopia.util.CurrencyUtils
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.DateUtils
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The current review flow uses its domain item directly as the presentation model. */
typealias SmsReviewUiModel = SmsReviewItem

enum class SmsReviewDeckAction {
    APPROVE,
    DISMISS
}

/**
 * A reusable, undoable review deck. Only the top card is draggable; the two cards below it are
 * promoted with a spring as soon as a swipe or action button commits the top card.
 */
@Composable
fun GebetaSmsReviewDeck(
    pendingItems: List<SmsReviewUiModel>,
    onApprove: (SmsReviewUiModel) -> Unit,
    onDismiss: (SmsReviewUiModel) -> Unit,
    onCorrect: (SmsReviewUiModel) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null,
    canApprove: (SmsReviewUiModel) -> Boolean = { true },
    onUndo: (SmsReviewUiModel) -> Unit = {}
) {
    val localSnackbarHostState = remember { SnackbarHostState() }
    val activeSnackbarHostState = snackbarHostState ?: localSnackbarHostState
    Box(modifier = modifier) {
        SmsReviewDeckContent(
            pendingItems = pendingItems,
            onApprove = onApprove,
            onDismiss = onDismiss,
            onCorrect = onCorrect,
            modifier = Modifier.fillMaxWidth(),
            snackbarHostState = activeSnackbarHostState,
            canApprove = canApprove,
            onUndo = onUndo,
            previewDragFraction = null,
            previewInteractionsEnabled = true
        )
        if (snackbarHostState == null) {
            SnackbarHost(
                hostState = activeSnackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun SmsReviewDeckContent(
    pendingItems: List<SmsReviewUiModel>,
    onApprove: (SmsReviewUiModel) -> Unit,
    onDismiss: (SmsReviewUiModel) -> Unit,
    onCorrect: (SmsReviewUiModel) -> Unit,
    modifier: Modifier,
    snackbarHostState: SnackbarHostState,
    canApprove: (SmsReviewUiModel) -> Boolean,
    onUndo: (SmsReviewUiModel) -> Unit,
    previewDragFraction: Float?,
    previewInteractionsEnabled: Boolean
) {
    var locallyRemovedIds by remember { mutableStateOf(emptySet<Long>()) }
    var outgoingItem by remember { mutableStateOf<SmsReviewUiModel?>(null) }
    var outgoingAction by remember { mutableStateOf<SmsReviewDeckAction?>(null) }
    var outgoingVelocity by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val confirmationHaptics = LocalHapticFeedback.current
    val latestOnApprove by rememberUpdatedState(onApprove)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnCorrect by rememberUpdatedState(onCorrect)
    val latestOnUndo by rememberUpdatedState(onUndo)
    val latestCanApprove by rememberUpdatedState(canApprove)

    // Once Room reflects a committed mutation, discard its local optimistic-hide marker.
    LaunchedEffect(pendingItems) {
        val currentIds = pendingItems.mapTo(mutableSetOf()) { it.id }
        locallyRemovedIds = locallyRemovedIds.intersect(currentIds)
    }

    val availableItems = remember(pendingItems, locallyRemovedIds, outgoingItem?.id) {
        pendingItems.filterNot { item ->
            item.id in locallyRemovedIds || item.id == outgoingItem?.id
        }
    }
    val hasCards = outgoingItem != null || availableItems.isNotEmpty()
    val topItem = outgoingItem ?: availableItems.firstOrNull()
    val topAction = outgoingAction
    val baseLayers = if (outgoingItem != null) {
        availableItems.take(2).mapIndexed { index, item -> item to index }
    } else {
        availableItems.drop(1).take(2).mapIndexed { index, item -> item to index + 1 }
    }

    val approveSnackbar = stringResource(R.string.sms_review_approved_snackbar)
    val dismissSnackbar = stringResource(R.string.sms_review_dismissed_snackbar)
    val undoLabel = stringResource(R.string.sms_review_undo)

    val requestPeel: (SmsReviewUiModel, SmsReviewDeckAction, Float) -> Boolean =
        { item, action, velocity ->
            if (outgoingItem != null) {
                false
            } else if (action == SmsReviewDeckAction.APPROVE && !latestCanApprove(item)) {
                snackbarHostState.currentSnackbarData?.dismiss()
                latestOnCorrect(item)
                false
            } else {
                snackbarHostState.currentSnackbarData?.dismiss()
                locallyRemovedIds = locallyRemovedIds + item.id
                outgoingItem = item
                outgoingAction = action
                outgoingVelocity = velocity
                true
            }
        }

    val finishPeel: (SmsReviewUiModel, SmsReviewDeckAction) -> Unit = { item, action ->
        if (outgoingItem?.id == item.id && outgoingAction == action) {
            outgoingItem = null
            outgoingAction = null
            when (action) {
                SmsReviewDeckAction.APPROVE -> latestOnApprove(item)
                SmsReviewDeckAction.DISMISS -> latestOnDismiss(item)
            }
            confirmationHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = if (action == SmsReviewDeckAction.APPROVE) {
                        approveSnackbar
                    } else {
                        dismissSnackbar
                    },
                    actionLabel = undoLabel,
                    withDismissAction = true,
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    locallyRemovedIds = locallyRemovedIds - item.id
                    latestOnUndo(item)
                }
            }
        }
    }

    AnimatedContent(
        targetState = hasCards,
        modifier = modifier,
        contentAlignment = Alignment.TopCenter,
        transitionSpec = {
            (fadeIn(tween(220)) + scaleIn(initialScale = 0.97f, animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = 380f
            ))) togetherWith fadeOut(tween(150)) using SizeTransform(clip = false)
        },
        label = "sms-review-deck-empty-transition"
    ) { showCards ->
        if (showCards) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 342.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    baseLayers.asReversed().forEach { (item, depth) ->
                        androidx.compose.runtime.key(item.id) {
                            StackedSmsReviewCard(
                                item = item,
                                depth = depth,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    if (topItem != null) {
                        androidx.compose.runtime.key(topItem.id) {
                            SwipeableSmsReviewCard(
                                item = topItem,
                                isLeaving = outgoingItem?.id == topItem.id,
                                leaveAction = topAction,
                                initialVelocity = outgoingVelocity,
                                previewDragFraction = previewDragFraction,
                                swipeEnabled = previewInteractionsEnabled && outgoingItem == null,
                                onPeelRequested = requestPeel,
                                onPeelFinished = finishPeel
                            )
                        }
                    }
                }
                if (topItem != null && outgoingItem == null) {
                    Text(
                        text = stringResource(R.string.sms_banner_swipe_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                    )
                    ReviewDeckActionButtons(
                        onDismiss = {
                            requestPeel(topItem, SmsReviewDeckAction.DISMISS, 0f)
                        },
                        onCorrect = {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            latestOnCorrect(topItem)
                        },
                        onApprove = {
                            requestPeel(topItem, SmsReviewDeckAction.APPROVE, 0f)
                        }
                    )
                }
            }
        } else {
            SmsReviewEmptyState(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ReviewDeckActionButtons(
    onDismiss: () -> Unit,
    onCorrect: () -> Unit,
    onApprove: () -> Unit
) {
    val dismissLabel = stringResource(R.string.sms_review_dismiss)
    val correctLabel = stringResource(R.string.sms_review_correct)
    val approveLabel = stringResource(R.string.sms_review_approve)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReviewDeckActionButton(
            label = dismissLabel,
            icon = { Icon(Icons.Filled.Close, contentDescription = null) },
            onClick = onDismiss,
            tint = MaterialTheme.colorScheme.error
        )
        ReviewDeckActionButton(
            label = correctLabel,
            icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
            onClick = onCorrect,
            tint = MaterialTheme.colorScheme.primary
        )
        ReviewDeckActionButton(
            label = approveLabel,
            icon = { Icon(Icons.Filled.Check, contentDescription = null) },
            onClick = onApprove,
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun ReviewDeckActionButton(
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(52.dp)
                .semantics { contentDescription = label }
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides tint
            ) {
                icon()
            }
        }
        Text(
            text = label,
            modifier = Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SwipeableSmsReviewCard(
    item: SmsReviewUiModel,
    isLeaving: Boolean,
    leaveAction: SmsReviewDeckAction?,
    initialVelocity: Float,
    previewDragFraction: Float?,
    swipeEnabled: Boolean,
    onPeelRequested: (SmsReviewUiModel, SmsReviewDeckAction, Float) -> Boolean,
    onPeelFinished: (SmsReviewUiModel, SmsReviewDeckAction) -> Unit
) {
    val offsetX = remember(item.id) { Animatable(0f) }
    val cardWidthPx = remember(item.id) { mutableFloatStateOf(1f) }
    var expandedOriginal by remember(item.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val latestWidth by rememberUpdatedState(cardWidthPx.floatValue)
    val latestPeelRequest by rememberUpdatedState(onPeelRequested)
    val latestPeelFinished by rememberUpdatedState(onPeelFinished)
    val commitThresholdPx = (latestWidth * 0.35f).coerceAtLeast(1f)
    val accountSwipeDescription = stringResource(R.string.sms_banner_swipe_hint)

    val draggableState = rememberDraggableState { delta ->
        val nextOffset = (offsetX.value + delta).coerceIn(-latestWidth * 1.5f, latestWidth * 1.5f)
        scope.launch { offsetX.snapTo(nextOffset) }
    }

    LaunchedEffect(isLeaving, leaveAction, item.id, latestWidth) {
        if (isLeaving && leaveAction != null) {
            val direction = if (leaveAction == SmsReviewDeckAction.APPROVE) 1f else -1f
            val startVelocity = if (initialVelocity * direction > 0f) initialVelocity else 0f
            offsetX.animateTo(
                targetValue = direction * latestWidth * 1.45f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 255f),
                initialVelocity = startVelocity
            )
            latestPeelFinished(item, leaveAction)
        }
    }

    val cardShape = RoundedCornerShape(24.dp)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .onSizeChanged { cardWidthPx.floatValue = it.width.coerceAtLeast(1).toFloat() }
            .graphicsLayer {
                val x = previewDragFraction?.times(cardWidthPx.floatValue) ?: offsetX.value
                val width = cardWidthPx.floatValue.coerceAtLeast(1f)
                translationX = x
                rotationZ = (x / width * 12f).coerceIn(-12f, 12f)
                transformOrigin = TransformOrigin(0.5f, 1f)
                alpha = (1f - abs(x) / width).coerceIn(0f, 1f)
            }
            .then(
                if (swipeEnabled) {
                    Modifier.draggable(
                        state = draggableState,
                        orientation = Orientation.Horizontal,
                        onDragStopped = { velocity ->
                            val currentOffset = offsetX.value
                            if (abs(currentOffset) >= commitThresholdPx) {
                                val action = if (currentOffset > 0f) {
                                    SmsReviewDeckAction.APPROVE
                                } else {
                                    SmsReviewDeckAction.DISMISS
                                }
                                val peelStarted = latestPeelRequest(item, action, velocity)
                                if (!peelStarted) {
                                    scope.launch {
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.7f,
                                                stiffness = 380f
                                            )
                                        )
                                    }
                                }
                            } else {
                                scope.launch {
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.7f, stiffness = 380f)
                                    )
                                }
                            }
                        }
                    )
                } else {
                    Modifier
                }
            )
            .semantics { contentDescription = accountSwipeDescription },
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            SmsReviewCardFace(
                item = item,
                expandedOriginal = expandedOriginal,
                onToggleOriginal = { expandedOriginal = !expandedOriginal },
                modifier = Modifier.fillMaxWidth()
            )
            SwipeActionStampOverlay(
                readOffset = { offsetX.value },
                cardWidthPx = latestWidth,
                previewDragFraction = previewDragFraction
            )
        }
    }
}

@Composable
private fun StackedSmsReviewCard(
    item: SmsReviewUiModel,
    depth: Int,
    modifier: Modifier = Modifier
) {
    val clampedDepth = depth.coerceIn(0, 2)
    val scaleTarget = when (clampedDepth) {
        0 -> 1f
        1 -> 0.95f
        else -> 0.90f
    }
    val scale = animateFloatAsState(
        targetValue = scaleTarget,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 380f),
        label = "sms-review-stack-scale-${item.id}"
    )
    val verticalOffset = animateDpAsState(
        targetValue = (clampedDepth * 12).dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 380f),
        label = "sms-review-stack-offset-${item.id}"
    )
    val alphaTarget = when (clampedDepth) {
        0 -> 1f
        1 -> 0.92f
        else -> 0.78f
    }
    val alpha = animateFloatAsState(
        targetValue = alphaTarget,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 380f),
        label = "sms-review-stack-alpha-${item.id}"
    )
    val cardShape = RoundedCornerShape(24.dp)
    Card(
        modifier = modifier
            .padding(horizontal = 8.dp)
            .graphicsLayer {
                translationY = verticalOffset.value.toPx()
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
            .clearAndSetSemantics {},
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (clampedDepth == 2) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = when (clampedDepth) {
            0 -> 8.dp
            1 -> 5.dp
            else -> 2.dp
        })
    ) {
        SmsReviewCardFace(
            item = item,
            expandedOriginal = false,
            onToggleOriginal = null,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SmsReviewCardFace(
    item: SmsReviewUiModel,
    expandedOriginal: Boolean,
    onToggleOriginal: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val bankInfo = remember(item.suggestedBankCode, item.sender) {
        item.suggestedBankCode?.let(BankRegistry::findByCode)
            ?: BankRegistry.findBySender(item.sender)
    }
    val providerName = bankInfo?.name ?: item.sender
    val receivedTime = DateUtils.formatDateTime(
        item.timestamp,
        LocalCalendarSystem.current,
        LocalCalendarLocale.current
    )
    val accountMask = remember(item.body) { extractAccountMask(item.body) }
    val amount = item.suggestedAmount?.takeIf { it.isFinite() && it > 0.0 }
    val directionLabel = when (item.suggestedType) {
        TransactionType.CREDIT -> stringResource(R.string.sms_review_credit)
        TransactionType.DEBIT -> stringResource(R.string.sms_review_debit)
        null -> stringResource(R.string.sms_review_direction_unknown)
    }
    val directionContainerColor = when (item.suggestedType) {
        TransactionType.CREDIT -> MaterialTheme.colorScheme.primaryContainer
        TransactionType.DEBIT -> MaterialTheme.colorScheme.errorContainer
        null -> MaterialTheme.colorScheme.surfaceVariant
    }
    val directionContentColor = when (item.suggestedType) {
        TransactionType.CREDIT -> MaterialTheme.colorScheme.onPrimaryContainer
        TransactionType.DEBIT -> MaterialTheme.colorScheme.onErrorContainer
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val providerUnknown = stringResource(R.string.sms_review_provider_unknown)
    val providerLogoDescription = stringResource(
        R.string.sms_review_provider_logo_accessibility,
        providerName
    )
    val bodyPreview = item.body.replace(Regex("\\s+"), " ").trim()
    val accountMaskUnavailable = stringResource(R.string.sms_review_account_mask_unavailable)
    val currencyAmount = amount?.let {
        stringResource(R.string.sms_review_currency_amount, CurrencyUtils.formatAmount(it))
    }
    val cardDescription = stringResource(
        R.string.sms_review_card_accessibility,
        providerName,
        directionLabel,
        currencyAmount ?: stringResource(R.string.sms_review_amount_unknown)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f), RoundedCornerShape(24.dp))
            .semantics { contentDescription = cardDescription }
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bankInfo != null) {
                BankLogoImage(
                    bankInfo = bankInfo,
                    size = 48.dp,
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = providerLogoDescription
                    }
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .semantics { contentDescription = providerUnknown },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalance,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = providerName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.sms_review_received_time, receivedTime),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = CircleShape,
                color = directionContainerColor
            ) {
                Text(
                    text = directionLabel,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = directionContentColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (currencyAmount != null) {
            Text(
                text = currencyAmount,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = stringResource(R.string.sms_review_amount_unknown),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.sms_review_account_mask_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = accountMask ?: accountMaskUnavailable,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.full_sms_message),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = bodyPreview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expandedOriginal) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis
            )
            if (onToggleOriginal != null) {
                TextButton(
                    onClick = onToggleOriginal,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .align(Alignment.End)
                ) {
                    Text(
                        text = stringResource(
                            if (expandedOriginal) R.string.sms_review_hide_original
                            else R.string.sms_review_show_original
                        )
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun BoxScope.SwipeActionStampOverlay(
    readOffset: () -> Float,
    cardWidthPx: Float,
    previewDragFraction: Float?
) {
    val width = cardWidthPx.coerceAtLeast(1f)
    val visibleOffset = previewDragFraction?.let { it * width } ?: readOffset()
    val commitThresholdPx = width * 0.35f
    val stampStartPx = commitThresholdPx * 0.35f
    val progress = ((abs(visibleOffset) - stampStartPx) /
        (commitThresholdPx - stampStartPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val action = when {
        visibleOffset > 0f -> SmsReviewDeckAction.APPROVE
        visibleOffset < 0f -> SmsReviewDeckAction.DISMISS
        else -> null
    }
    if (action != null && progress > 0f) {
        ReviewActionStamp(
            action = action,
            progress = progress,
            modifier = Modifier
                .align(
                    if (action == SmsReviewDeckAction.APPROVE) {
                        Alignment.TopStart
                    } else {
                        Alignment.TopEnd
                    }
                )
                .padding(14.dp)
        )
    }
}

@Composable
private fun ReviewActionStamp(
    action: SmsReviewDeckAction,
    progress: Float,
    modifier: Modifier = Modifier
) {
    val stampLabel = stringResource(
        if (action == SmsReviewDeckAction.APPROVE) {
            R.string.sms_review_approved_stamp
        } else {
            R.string.sms_review_dismissed_stamp
        }
    )
    val badgeAccessibilityDescription = stringResource(
        if (action == SmsReviewDeckAction.APPROVE) {
            R.string.sms_review_approved_accessibility
        } else {
            R.string.sms_review_dismissed_accessibility
        }
    )
    val stampColor = if (action == SmsReviewDeckAction.APPROVE) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }
    val motion = LocalGebetaMotionScheme.current
    val animatedColor by animateColorAsState(
        targetValue = stampColor,
        animationSpec = motion.defaultEffects(),
        label = "sms-review-stamp-color"
    )
    Row(
        modifier = modifier
            .graphicsLayer {
                val clamped = progress.coerceIn(0f, 1f)
                alpha = clamped
                scaleX = 0.82f + clamped * 0.18f
                scaleY = 0.82f + clamped * 0.18f
                rotationZ = if (action == SmsReviewDeckAction.APPROVE) -7f else 7f
                shadowElevation = 10.dp.toPx() * clamped
                shape = RoundedCornerShape(10.dp)
                clip = false
            }
            .clip(RoundedCornerShape(10.dp))
            .background(animatedColor.copy(alpha = 0.13f))
            .border(1.5.dp, animatedColor.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        MorphingStatusBadge(
            state = MorphingBadgeState.Success,
            accessibilityDescription = badgeAccessibilityDescription,
            modifier = Modifier.size(18.dp),
            size = 18.dp,
            successIcon = if (action == SmsReviewDeckAction.APPROVE) {
                Icons.Filled.Check
            } else {
                Icons.Filled.Close
            },
            containerColorOverride = if (action == SmsReviewDeckAction.APPROVE) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            },
            iconColorOverride = if (action == SmsReviewDeckAction.APPROVE) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            }
        )
        Text(
            text = stampLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = animatedColor
        )
    }
}

@Composable
private fun SmsReviewEmptyState(modifier: Modifier = Modifier) {
    val emptyAccessibilityDescription = stringResource(R.string.sms_review_empty_accessibility)
    Column(
        modifier = modifier
            .heightIn(min = 300.dp)
            .padding(horizontal = 28.dp, vertical = 30.dp)
            .semantics { contentDescription = emptyAccessibilityDescription },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.sms_review_all_caught_up),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.sms_review_empty_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun extractAccountMask(body: String): String? {
    val existingMask = Regex("""(?i)(?:\*{2,}|x{2,}|•{2,})[\s-]*(\d{3,4})""")
        .find(body)
        ?.groupValues
        ?.getOrNull(1)
    if (!existingMask.isNullOrBlank()) return "****${existingMask.takeLast(4)}"

    val labeledAccount = Regex(
        """(?i)(?:account|acct|a\s*/\s*c|wallet|phone(?:\s*(?:number|no\.?))?)\D{0,18}((?:\d[\s-]*){4,})"""
    ).find(body)?.groupValues?.getOrNull(1)
    val digits = labeledAccount?.filter(Char::isDigit).orEmpty()
    return digits.takeIf { it.length >= 4 }?.let { "****${it.takeLast(4)}" }
}

private val previewSmsReviews = listOf(
    SmsReviewItem(
        id = 481L,
        sender = "CBE",
        body = "CBE alert: ETB 1,250.00 debited from account number 1000123456. Your available balance is 8,300.00 ETB.",
        timestamp = System.currentTimeMillis() - 8 * 60_000L,
        suggestedBankCode = "CBE",
        suggestedType = TransactionType.DEBIT,
        suggestedAmount = 1250.0,
        reason = "Transaction details need review"
    ),
    SmsReviewItem(
        id = 482L,
        sender = "BOA",
        body = "Bank of Abyssinia: 750.00 ETB received to account number 1000456789.",
        timestamp = System.currentTimeMillis() - 27 * 60_000L,
        suggestedBankCode = "BOA",
        suggestedType = TransactionType.CREDIT,
        suggestedAmount = 750.0,
        reason = "Transaction details need review"
    ),
    SmsReviewItem(
        id = 483L,
        sender = "127",
        body = "Wallet transaction received. Account ending 3210. Please confirm the direction.",
        timestamp = System.currentTimeMillis() - 55 * 60_000L,
        suggestedBankCode = "TELEBIRR",
        suggestedType = null,
        suggestedAmount = 325.0,
        reason = "Direction needs review"
    )
)

@Composable
private fun SmsReviewDeckPreview(
    themeMode: String,
    previewItems: List<SmsReviewUiModel>,
    dragFraction: Float? = null
) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.background) {
            SmsReviewDeckContent(
                pendingItems = previewItems,
                onApprove = {},
                onDismiss = {},
                onCorrect = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                snackbarHostState = remember { SnackbarHostState() },
                canApprove = { true },
                onUndo = {},
                previewDragFraction = dragFraction,
                previewInteractionsEnabled = false
            )
        }
    }
}

@Preview(showBackground = true, name = "Review deck · Idle · Light")
@Composable
private fun SmsReviewDeckIdleLightPreview() {
    SmsReviewDeckPreview("light", previewSmsReviews)
}

@Preview(showBackground = true, name = "Review deck · Idle · Dark")
@Composable
private fun SmsReviewDeckIdleDarkPreview() {
    SmsReviewDeckPreview("dark", previewSmsReviews)
}

@Preview(showBackground = true, name = "Review deck · Approve stamp · Light")
@Composable
private fun SmsReviewDeckApproveLightPreview() {
    SmsReviewDeckPreview("light", previewSmsReviews, dragFraction = 0.25f)
}

@Preview(showBackground = true, name = "Review deck · Approve stamp · Dark")
@Composable
private fun SmsReviewDeckApproveDarkPreview() {
    SmsReviewDeckPreview("dark", previewSmsReviews, dragFraction = 0.25f)
}

@Preview(showBackground = true, name = "Review deck · Dismiss stamp · Light")
@Composable
private fun SmsReviewDeckDismissLightPreview() {
    SmsReviewDeckPreview("light", previewSmsReviews, dragFraction = -0.25f)
}

@Preview(showBackground = true, name = "Review deck · Dismiss stamp · Dark")
@Composable
private fun SmsReviewDeckDismissDarkPreview() {
    SmsReviewDeckPreview("dark", previewSmsReviews, dragFraction = -0.25f)
}

@Preview(showBackground = true, name = "Review deck · Empty · Light")
@Composable
private fun SmsReviewDeckEmptyLightPreview() {
    SmsReviewDeckPreview("light", emptyList())
}

@Preview(showBackground = true, name = "Review deck · Empty · Dark")
@Composable
private fun SmsReviewDeckEmptyDarkPreview() {
    SmsReviewDeckPreview("dark", emptyList())
}
