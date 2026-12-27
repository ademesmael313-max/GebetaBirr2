package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.theme.CreditGreen
import com.gebetabirr.ethiopia.presentation.theme.DebitRed
import com.gebetabirr.ethiopia.presentation.theme.fastSpatial
import com.gebetabirr.ethiopia.presentation.theme.isGebetaMotionEnabled
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.CurrencyUtils
import com.gebetabirr.ethiopia.util.DateUtils
import kotlinx.coroutines.delay

@Composable
fun TransactionItem(
    transaction: BankTransaction,
    modifier: Modifier = Modifier,
    isInternalTransfer: Boolean = false,
    isBalanceHidden: Boolean = false,
    onReceiptClick: ((BankTransaction) -> Unit)? = null,
    sharedTransition: SharedCardTransitionContext? = null,
    onEdit: ((BankTransaction) -> Unit)? = null,
    customTags: List<CustomTransactionTag> = emptyList(),
    onCreateCustomTag: ((String) -> Unit)? = null,
    onRenameCustomTag: ((String, String) -> Unit)? = null,
    onDeleteCustomTag: ((String) -> Unit)? = null,
    spotlightOnLaunch: Boolean = false,
    arrivalAnimationKey: Long? = null,
    linkedTransferPeerBankCode: String? = null,
    onUnlinkTransfer: (() -> Unit)? = null
) {
    val bankInfo = BankRegistry.findByCode(transaction.bankCode) ?: return
    val isCredit = transaction.type == TransactionType.CREDIT
    val amountColor = if (isCredit) CreditGreen else DebitRed
    val cardColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
    val arrivalMotionEnabled = isGebetaMotionEnabled()
    val arrivalProgress = remember(transaction.id) {
        Animatable(if (arrivalAnimationKey != null && arrivalMotionEnabled) 0f else 1f)
    }
    val arrivalSpatialSpec = fastSpatial<Float>()
    LaunchedEffect(transaction.id, arrivalAnimationKey, arrivalMotionEnabled) {
        if (arrivalAnimationKey != null && arrivalMotionEnabled) {
            arrivalProgress.snapTo(0f)
            arrivalProgress.animateTo(1f, animationSpec = arrivalSpatialSpec)
        } else {
            arrivalProgress.snapTo(1f)
        }
    }
    val arrivalFraction = arrivalProgress.value.coerceIn(0f, 1f)
    val icon = if (isCredit) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward
    val receiptNamespace = sharedTransition?.keyNamespace
        ?: SharedCardTransitionNamespaces.TRANSACTIONS
    val receiptSurfaceShape = RoundedCornerShape(18.dp)
    val amountText = if (isBalanceHidden) {
        stringResource(R.string.balance_hidden_placeholder)
    } else {
        CurrencyUtils.formatSignedAmount(transaction.amount, transaction.type)
    }
    var showFullMessage by remember(transaction.id) { mutableStateOf(false) }
    var showEditDialog by remember(transaction.id) { mutableStateOf(false) }
    val fullMessage = transaction.smsBody.ifBlank { transaction.description }
    var isSpotlightExpanded by remember(transaction.id) { mutableStateOf(false) }
    var userInteracted by remember(transaction.id) { mutableStateOf(false) }
    val gestureThresholdPx = with(LocalDensity.current) { 40.dp.toPx() }
    val ownAccountName = transaction.accountHolderName
        ?.trim()
        ?.takeIf(String::isNotBlank)
    val ownAccountMask = transaction.accountMask
        .takeIf { it.isNotBlank() && it != "****0000" }
    val ownAccount = when {
        ownAccountName != null && ownAccountMask != null -> "$ownAccountName • $ownAccountMask"
        ownAccountName != null -> ownAccountName
        ownAccountMask != null -> "${bankInfo.name} • $ownAccountMask"
        else -> bankInfo.name
    }
    val counterpartyParts = listOfNotNull(
        transaction.counterpartyName?.trim()?.takeIf(String::isNotBlank),
        transaction.counterpartyMask?.trim()?.takeIf { it.isNotBlank() && it != "****0000" }
    ).distinct()
    val counterparty = if (counterpartyParts.isEmpty()) {
        stringResource(R.string.tx_unknown_party)
    } else {
        counterpartyParts.joinToString(" • ")
    }
    val hasCounterpartyDetails = counterpartyParts.isNotEmpty()
    val fromParty = if (isCredit) counterparty else ownAccount
    val toParty = if (isCredit) ownAccount else counterparty

    LaunchedEffect(transaction.id, spotlightOnLaunch, arrivalMotionEnabled) {
        val shouldSpotlight = spotlightOnLaunch && arrivalMotionEnabled
        if (shouldSpotlight && !userInteracted) {
            isSpotlightExpanded = true
            delay(1_650L)
            if (!userInteracted) isSpotlightExpanded = false
        } else if (!shouldSpotlight && !userInteracted) {
            isSpotlightExpanded = false
        }
    }

    if (showFullMessage) {
        AlertDialog(
            onDismissRequest = { showFullMessage = false },
            title = { Text(stringResource(R.string.full_sms_message)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.transaction_category),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    GebetaCategoryTagBadge(
                        categoryId = transaction.categoryId,
                        customTags = customTags,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    if (!transaction.note.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.transaction_note),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = transaction.note.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = stringResource(R.string.full_sms_message),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                    )
                    SelectionContainer {
                        Text(
                            text = fullMessage,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFullMessage = false }) {
                    Text(stringResource(R.string.close))
                }
            },
            dismissButton = {
                if (onEdit != null) {
                    TextButton(onClick = {
                        showFullMessage = false
                        showEditDialog = true
                    }) {
                        Text(stringResource(R.string.edit_transaction))
                    }
                }
            }
        )
    }

    if (showEditDialog && onEdit != null) {
        TransactionCorrectionDialog(
            title = stringResource(R.string.edit_transaction),
            smsBody = fullMessage,
            initialBankCode = transaction.bankCode,
            initialType = transaction.type,
            initialAmount = transaction.amount,
            initialCounterpartyName = transaction.counterpartyName,
            initialCounterpartyMask = transaction.counterpartyMask,
            initialCategoryId = transaction.categoryId,
            initialNote = transaction.note,
            customTags = customTags,
            onCreateCustomTag = onCreateCustomTag ?: {},
            onRenameCustomTag = onRenameCustomTag ?: { _, _ -> },
            onDeleteCustomTag = onDeleteCustomTag ?: {},
            confirmLabel = stringResource(R.string.edit_transaction),
            onConfirm = { bankCode, type, amount, name, mask, categoryId, note ->
                onEdit(
                    transaction.copy(
                        bankCode = bankCode,
                        type = type,
                        amount = amount,
                        counterpartyName = name,
                        counterpartyMask = mask,
                        categoryId = categoryId,
                        note = note
                    )
                )
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false }
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = arrivalFraction
                val scale = 0.98f + arrivalFraction * 0.02f
                scaleX = scale
                scaleY = scale
                translationY = (1f - arrivalFraction) * 8.dp.toPx()
            }
            .pointerInput(transaction.id, gestureThresholdPx) {
                var totalDrag = 0f
                var handled = false
                detectHorizontalDragGestures(
                    onDragStart = {
                        totalDrag = 0f
                        handled = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        totalDrag += dragAmount
                        if (!handled && totalDrag >= gestureThresholdPx) {
                            userInteracted = true
                            isSpotlightExpanded = true
                            handled = true
                        } else if (!handled && totalDrag <= -gestureThresholdPx) {
                            userInteracted = true
                            isSpotlightExpanded = false
                            handled = true
                        }
                    }
                )
            }
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .then(
                if (onReceiptClick != null) {
                    Modifier.sharedBoundsTransition(
                        transition = sharedTransition,
                        key = TransactionReceiptSharedKeys.surface(
                            transactionId = transaction.id,
                            namespace = receiptNamespace
                        ),
                        clipShape = receiptSurfaceShape,
                        zIndexInOverlay = 2f
                    )
                } else {
                    Modifier
                }
            ),
        shape = receiptSurfaceShape,
        color = cardColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScaleClickable(
                        role = Role.Button,
                        onClick = {
                            userInteracted = true
                            if (onReceiptClick != null) {
                                onReceiptClick(transaction)
                            } else {
                                showFullMessage = true
                            }
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    MiniBankLogo(
                        bankInfo = bankInfo,
                        size = 40.dp,
                        modifier = Modifier.sharedElementTransition(
                            transition = if (onReceiptClick != null) sharedTransition else null,
                            key = TransactionReceiptSharedKeys.logo(
                                transactionId = transaction.id,
                                namespace = receiptNamespace
                            ),
                            clipShape = RoundedCornerShape(11.dp),
                            zIndexInOverlay = 4f
                        )
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(20.dp),
                        shape = CircleShape,
                        color = amountColor,
                        border = BorderStroke(2.dp, cardColor)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bankInfo.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${stringResource(R.string.tx_from)} $fromParty",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${stringResource(R.string.tx_to)} $toParty",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!hasCounterpartyDetails && transaction.description.isNotBlank()) {
                        Text(
                            text = transaction.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (transaction.linkedTransferGroupId != null) {
                        val fromProviderCode = if (isCredit) {
                            linkedTransferPeerBankCode
                        } else {
                            transaction.bankCode
                        }
                        val toProviderCode = if (isCredit) {
                            transaction.bankCode
                        } else {
                            linkedTransferPeerBankCode
                        }
                        GebetaLinkedTransferBadge(
                            fromProviderCode = fromProviderCode,
                            toProviderCode = toProviderCode,
                            onUnlink = onUnlinkTransfer
                        )
                    } else if (isInternalTransfer) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.internal_transfer),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GebetaCategoryTagBadge(
                            categoryId = transaction.categoryId,
                            customTags = customTags
                        )
                        if (!transaction.note.isNullOrBlank()) {
                            Text(
                                text = stringResource(
                                    R.string.transaction_note_preview,
                                    transaction.note.orEmpty()
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = amountColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = amountText,
                            modifier = Modifier
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                                .sharedElementTransition(
                                    transition = if (onReceiptClick != null) sharedTransition else null,
                                    key = TransactionReceiptSharedKeys.amount(
                                        transactionId = transaction.id,
                                        namespace = receiptNamespace
                                    ),
                                    clipShape = RoundedCornerShape(8.dp),
                                    zIndexInOverlay = 4f
                                ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = amountColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = DateUtils.formatDateTime(
                            transaction.timestamp,
                            LocalCalendarSystem.current,
                            LocalCalendarLocale.current
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            AnimatedVisibility(
                visible = isSpotlightExpanded,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 360f)
                ) + fadeIn(),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)
                ) + fadeOut()
            ) {
                TransactionSpotlight(
                    fromParty = fromParty,
                    toParty = toParty,
                    description = transaction.description,
                    timestamp = transaction.timestamp,
                    amount = transaction.amount,
                    type = transaction.type,
                    isBalanceHidden = isBalanceHidden,
                    onOpenFullMessage = {
                        userInteracted = true
                        showFullMessage = true
                    }
                )
            }
        }
    }
}
