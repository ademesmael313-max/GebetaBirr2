package com.gebetabirr.ethiopia.presentation.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.theme.CreditGreen
import com.gebetabirr.ethiopia.presentation.theme.DebitRed
import com.gebetabirr.ethiopia.presentation.theme.defaultEffects
import com.gebetabirr.ethiopia.presentation.theme.defaultSpatial
import com.gebetabirr.ethiopia.presentation.theme.fastEffects
import com.gebetabirr.ethiopia.presentation.theme.fastSpatial
import com.gebetabirr.ethiopia.presentation.theme.slowSpatial
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.CurrencyUtils
import com.gebetabirr.ethiopia.util.DateUtils

/** Local overlay for a selected transaction. The list remains composed beneath this sheet. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun TransactionReceiptSheet(
    transaction: BankTransaction?,
    visibleState: MutableTransitionState<Boolean>,
    shareWithOriginatingRow: Boolean,
    sharedTransition: SharedCardTransitionContext?,
    isBalanceHidden: Boolean,
    isInternalTransfer: Boolean,
    linkedTransferPeerBankCode: String?,
    customTags: List<CustomTransactionTag>,
    onEdit: (BankTransaction) -> Unit,
    onCreateCustomTag: (String) -> Unit,
    onRenameCustomTag: (String, String) -> Unit,
    onDeleteCustomTag: (String) -> Unit,
    onUnlinkTransfer: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dismissDescription = stringResource(R.string.transaction_receipt_dismiss)
    val receiptTitle = stringResource(R.string.transaction_receipt_title)
    val closeLabel = stringResource(R.string.close)
    val returnToRow = shareWithOriginatingRow && sharedTransition != null
    val visibilityIsActive = visibleState.currentState || visibleState.targetState

    BackHandler(enabled = visibilityIsActive, onBack = onDismiss)

    AnimatedVisibility(
        visibleState = visibleState,
        modifier = modifier.fillMaxSize(),
        enter = if (returnToRow) {
            fadeIn(animationSpec = defaultEffects())
        } else {
            fadeIn(animationSpec = defaultEffects()) +
                scaleIn(animationSpec = fastSpatial(), initialScale = 0.96f)
        },
        exit = if (returnToRow) {
            fadeOut(animationSpec = fastEffects())
        } else {
            fadeOut(animationSpec = fastEffects()) +
                scaleOut(animationSpec = fastSpatial(), targetScale = 0.96f)
        },
        label = "transaction-receipt-overlay"
    ) {
        val sheetTransition = if (returnToRow) {
            SharedCardTransitionContext(
                sharedTransitionScope = sharedTransition!!.sharedTransitionScope,
                animatedVisibilityScope = this,
                keyNamespace = sharedTransition.keyNamespace
            )
        } else {
            null
        }
        val receiptSurfaceShape = transactionReceiptShape(sheetTransition)
        val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.94f
        val scrollState = rememberScrollState()
        val bankInfo = transaction?.let { BankRegistry.findByCode(it.bankCode) }
        val logoKey = transaction?.let {
            TransactionReceiptSharedKeys.logo(it.id, sharedTransition?.keyNamespace.orEmpty())
        }
        val amountKey = transaction?.let {
            TransactionReceiptSharedKeys.amount(it.id, sharedTransition?.keyNamespace.orEmpty())
        }
        val surfaceKey = transaction?.let {
            TransactionReceiptSharedKeys.surface(it.id, sharedTransition?.keyNamespace.orEmpty())
        }
        val amountColor = when (transaction?.type) {
            TransactionType.CREDIT -> CreditGreen
            TransactionType.DEBIT -> DebitRed
            null -> MaterialTheme.colorScheme.primary
        }
        val hiddenAmountText = stringResource(R.string.balance_hidden_placeholder)
        val amountText = transaction?.let {
            if (isBalanceHidden) hiddenAmountText
            else CurrencyUtils.formatSignedAmount(it.amount, it.type)
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.48f))
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .semantics { contentDescription = dismissDescription }
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .then(
                        if (transaction != null && surfaceKey != null) {
                            Modifier.sharedBoundsTransition(
                                transition = sheetTransition,
                                key = surfaceKey,
                                clipShape = receiptSurfaceShape,
                                zIndexInOverlay = 3f
                            )
                        } else {
                            Modifier
                        }
                    ),
                shape = receiptSurfaceShape,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)),
                shadowElevation = 20.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxSheetHeight)
                        .semantics {
                            paneTitle = receiptTitle
                            isTraversalGroup = true
                        }
                ) {
                    ReceiptSheetHandle(
                        closeLabel = closeLabel,
                        onDismiss = onDismiss
                    )

                    if (transaction != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(scrollState)
                                .padding(horizontal = 22.dp)
                                .padding(bottom = 18.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp, bottom = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (bankInfo != null && logoKey != null) {
                                    BankLogoImage(
                                        bankInfo = bankInfo,
                                        size = 56.dp,
                                        modifier = Modifier.sharedElementTransition(
                                            transition = sheetTransition,
                                            key = logoKey,
                                            clipShape = RoundedCornerShape(15.dp),
                                            zIndexInOverlay = 4f
                                        )
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                if (amountText != null && amountKey != null) {
                                    Text(
                                        text = amountText,
                                        modifier = Modifier.sharedElementTransition(
                                            transition = sheetTransition,
                                            key = amountKey,
                                            clipShape = RoundedCornerShape(8.dp),
                                            zIndexInOverlay = 4f
                                        ),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = amountColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn(animationSpec = defaultEffects(delayMillis = 150)),
                                exit = fadeOut(animationSpec = fastEffects()),
                                label = "transaction-receipt-details"
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    ReceiptDetails(
                                        transaction = transaction,
                                        isInternalTransfer = isInternalTransfer,
                                        linkedTransferPeerBankCode = linkedTransferPeerBankCode,
                                        customTags = customTags,
                                        onEdit = onEdit,
                                        onCreateCustomTag = onCreateCustomTag,
                                        onRenameCustomTag = onRenameCustomTag,
                                        onDeleteCustomTag = onDeleteCustomTag,
                                        onUnlinkTransfer = onUnlinkTransfer,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OriginalSmsSection(
                                        transaction = transaction,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = receiptTitle,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptSheetHandle(
    closeLabel: String,
    onDismiss: () -> Unit
) {
    val dragThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(dragThresholdPx) {
                var draggedDistance = 0f
                detectVerticalDragGestures(
                    onDragStart = { draggedDistance = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        if (dragAmount > 0f) {
                            draggedDistance += dragAmount
                            change.consume()
                        }
                    },
                    onDragEnd = {
                        if (draggedDistance >= dragThresholdPx) currentOnDismiss()
                    },
                    onDragCancel = { draggedDistance = 0f }
                )
            }
            .padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.weight(1f).height(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.size(width = 34.dp, height = 4.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
            ) {}
        }
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = closeLabel,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReceiptDetails(
    transaction: BankTransaction,
    isInternalTransfer: Boolean,
    linkedTransferPeerBankCode: String?,
    customTags: List<CustomTransactionTag>,
    onEdit: (BankTransaction) -> Unit,
    onCreateCustomTag: (String) -> Unit,
    onRenameCustomTag: (String, String) -> Unit,
    onDeleteCustomTag: (String) -> Unit,
    onUnlinkTransfer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bankInfo = BankRegistry.findByCode(transaction.bankCode)
    val isCredit = transaction.type == TransactionType.CREDIT
    val directionColor = if (isCredit) CreditGreen else DebitRed
    val ownAccountName = transaction.accountHolderName
        ?.trim()
        ?.takeIf(String::isNotBlank)
    val ownAccountMask = transaction.accountMask
        .takeIf { it.isNotBlank() && it != "****0000" }
    val ownAccount = when {
        ownAccountName != null && ownAccountMask != null -> "$ownAccountName • $ownAccountMask"
        ownAccountName != null -> ownAccountName
        ownAccountMask != null -> "${bankInfo?.name ?: transaction.bankCode} • $ownAccountMask"
        else -> bankInfo?.name ?: transaction.bankCode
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
    val fromParty = if (isCredit) counterparty else ownAccount
    val toParty = if (isCredit) ownAccount else counterparty
    val description = transaction.description.trim()
        .takeUnless { it.isBlank() || it == transaction.smsBody.trim() }
        .orEmpty()
    var showEditDialog by remember(transaction.id) { mutableStateOf(false) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = bankInfo?.name ?: transaction.bankCode,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = DateUtils.formatDateTime(
                transaction.timestamp,
                LocalCalendarSystem.current,
                LocalCalendarLocale.current
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = directionColor.copy(alpha = 0.12f)
        ) {
            Text(
                text = stringResource(if (isCredit) R.string.income else R.string.expense),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = directionColor,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.transaction_receipt_details),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        ReceiptDetailLine(label = stringResource(R.string.tx_from), value = fromParty)
        ReceiptDetailLine(label = stringResource(R.string.tx_to), value = toParty)

        if (description.isNotBlank()) {
            ReceiptDetailLine(
                label = stringResource(R.string.description),
                value = description
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.transaction_category),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GebetaCategoryTagBadge(
                categoryId = transaction.categoryId,
                customTags = customTags
            )
        }

        if (!transaction.note.isNullOrBlank()) {
            ReceiptDetailLine(
                label = stringResource(R.string.transaction_note),
                value = transaction.note.orEmpty()
            )
        }

        if (transaction.linkedTransferGroupId != null) {
            val fromProviderCode = if (isCredit) linkedTransferPeerBankCode else transaction.bankCode
            val toProviderCode = if (isCredit) transaction.bankCode else linkedTransferPeerBankCode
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
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        TextButton(
            onClick = { showEditDialog = true },
            modifier = Modifier.align(Alignment.Start)
        ) {
            Icon(imageVector = Icons.Filled.Edit, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.edit_transaction))
        }
    }

    if (showEditDialog) {
        TransactionCorrectionDialog(
            title = stringResource(R.string.edit_transaction),
            smsBody = "",
            initialBankCode = transaction.bankCode,
            initialType = transaction.type,
            initialAmount = transaction.amount,
            initialCounterpartyName = transaction.counterpartyName,
            initialCounterpartyMask = transaction.counterpartyMask,
            initialCategoryId = transaction.categoryId,
            initialNote = transaction.note,
            customTags = customTags,
            onCreateCustomTag = onCreateCustomTag,
            onRenameCustomTag = onRenameCustomTag,
            onDeleteCustomTag = onDeleteCustomTag,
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
}

@Composable
private fun ReceiptDetailLine(
    label: String,
    value: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun OriginalSmsSection(
    transaction: BankTransaction,
    modifier: Modifier = Modifier
) {
    var expanded by remember(transaction.id) { mutableStateOf(false) }
    val fullMessage = transaction.smsBody.ifBlank { transaction.description }
    val toggleLabel = stringResource(
        if (expanded) R.string.transaction_receipt_hide_sms
        else R.string.transaction_receipt_show_sms
    )

    Column(modifier = modifier) {
        TextButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null
            )
            Spacer(Modifier.width(8.dp))
            Text(text = toggleLabel, modifier = Modifier.weight(1f))
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = defaultSpatial()) +
                fadeIn(animationSpec = defaultEffects()),
            exit = shrinkVertically(animationSpec = defaultSpatial()) +
                fadeOut(animationSpec = fastEffects()),
            label = "transaction-receipt-original-sms"
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
            ) {
                SelectionContainer {
                    Text(
                        text = fullMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun transactionReceiptShape(transition: SharedCardTransitionContext?): Shape {
    if (transition == null) {
        return RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    }
    val radiusSpec = slowSpatial<Dp>()
    val radius by transition.animatedVisibilityScope.transition.animateDp(
        transitionSpec = { radiusSpec },
        label = "transaction-receipt-corner-radius"
    ) { state ->
        if (state == EnterExitState.Visible) 26.dp else 18.dp
    }
    return RoundedCornerShape(topStart = radius, topEnd = radius)
}
