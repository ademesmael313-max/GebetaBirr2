package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.theme.CreditGreen
import com.gebetabirr.ethiopia.presentation.theme.DebitRed
import com.gebetabirr.ethiopia.util.CurrencyUtils
import com.gebetabirr.ethiopia.util.DateUtils
import kotlinx.coroutines.delay

@Composable
fun TransactionItem(
    transaction: BankTransaction,
    modifier: Modifier = Modifier,
    isInternalTransfer: Boolean = false,
    onEdit: ((BankTransaction) -> Unit)? = null,
    spotlightOnLaunch: Boolean = false
) {
    val bankInfo = BankRegistry.findByCode(transaction.bankCode) ?: return
    val isCredit = transaction.type == TransactionType.CREDIT
    val amountColor = if (isCredit) CreditGreen else DebitRed
    val icon = if (isCredit) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward
    var showFullMessage by remember(transaction.id) { mutableStateOf(false) }
    var showEditDialog by remember(transaction.id) { mutableStateOf(false) }
    val fullMessage = transaction.smsBody.ifBlank { transaction.description }
    var isSpotlightExpanded by remember(transaction.id) { mutableStateOf(false) }
    var userInteracted by remember(transaction.id) { mutableStateOf(false) }
    val gestureThresholdPx = with(LocalDensity.current) { 40.dp.toPx() }

    LaunchedEffect(transaction.id, spotlightOnLaunch) {
        if (spotlightOnLaunch && !userInteracted) {
            isSpotlightExpanded = true
            delay(1_650L)
            if (!userInteracted) isSpotlightExpanded = false
        } else if (!spotlightOnLaunch && !userInteracted) {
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
            confirmLabel = stringResource(R.string.edit_transaction),
            onConfirm = { bankCode, type, amount, name, mask ->
                onEdit(
                    transaction.copy(
                        bankCode = bankCode,
                        type = type,
                        amount = amount,
                        counterpartyName = name,
                        counterpartyMask = mask
                    )
                )
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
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
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressScaleClickable(
                    role = Role.Button,
                    onClick = {
                        userInteracted = true
                        showFullMessage = true
                    }
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniBankLogo(bankInfo = bankInfo, size = 36.dp)

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bankInfo.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                // Prefer the transfer counterparty (sender/receiver) — it belongs to this
                // transaction — and fall back to the generic SMS description.
                val counterparty = transaction.counterpartyName ?: transaction.counterpartyMask
                Text(
                    text = if (counterparty != null) {
                        val direction = stringResource(
                            if (isCredit) R.string.tx_from else R.string.tx_to
                        )
                        val who = listOfNotNull(
                            transaction.counterpartyName,
                            transaction.counterpartyMask
                        ).joinToString(" • ")
                        "$direction $who"
                    } else {
                        transaction.description
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                if (isInternalTransfer) {
                    Text(
                        text = stringResource(R.string.internal_transfer),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = amountColor,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                    Text(
                        text = CurrencyUtils.formatSignedAmount(transaction.amount, transaction.type),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = amountColor
                    )
                }
                Text(
                    text = DateUtils.formatDateTime(transaction.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        AnimatedVisibility(
            visible = isSpotlightExpanded,
            enter = expandVertically(animationSpec = spring(dampingRatio = 0.76f, stiffness = 360f)) + fadeIn(),
            exit = shrinkVertically(animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)) + fadeOut()
        ) {
            TransactionSpotlight(
                bankName = bankInfo.name,
                counterparty = transaction.counterpartyName ?: transaction.counterpartyMask,
                description = transaction.description,
                timestamp = transaction.timestamp,
                amount = transaction.amount,
                type = transaction.type,
                onOpenFullMessage = {
                    userInteracted = true
                    showFullMessage = true
                }
            )
        }
    }
}
