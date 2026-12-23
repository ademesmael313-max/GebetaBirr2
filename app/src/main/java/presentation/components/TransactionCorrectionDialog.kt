package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.TransactionType

@Composable
fun TransactionCorrectionDialog(
    title: String,
    smsBody: String,
    initialBankCode: String,
    initialType: TransactionType,
    initialAmount: Double?,
    initialCounterpartyName: String?,
    initialCounterpartyMask: String?,
    initialCategoryId: String? = null,
    initialNote: String? = null,
    customTags: List<CustomTransactionTag> = emptyList(),
    onCreateCustomTag: (String) -> Unit = {},
    onRenameCustomTag: (String, String) -> Unit = { _, _ -> },
    onDeleteCustomTag: (String) -> Unit = {},
    requireTypeSelection: Boolean = false,
    confirmLabel: String,
    onConfirm: (String, TransactionType, Double, String?, String?, String?, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var bankCode by remember(initialBankCode) { mutableStateOf(initialBankCode) }
    var type by remember(initialType) { mutableStateOf(initialType) }
    var typeConfirmed by remember(initialType, requireTypeSelection) {
        mutableStateOf(!requireTypeSelection)
    }
    var amountText by remember(initialAmount) {
        mutableStateOf(initialAmount?.takeIf { it > 0.0 }?.toString().orEmpty())
    }
    var counterpartyName by remember(initialCounterpartyName) {
        mutableStateOf(initialCounterpartyName.orEmpty())
    }
    var counterpartyMask by remember(initialCounterpartyMask) {
        mutableStateOf(initialCounterpartyMask.orEmpty())
    }
    var categoryId by remember(initialCategoryId) { mutableStateOf(initialCategoryId) }
    var note by remember(initialNote) { mutableStateOf(initialNote.orEmpty()) }
    var bankMenuExpanded by remember { mutableStateOf(false) }

    val amount = amountText.trim().replace(",", "").toDoubleOrNull()
    val selectedBank = BankRegistry.findByCode(bankCode)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (smsBody.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.full_sms_message),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    SelectionContainer {
                        Text(
                            text = smsBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Box {
                    OutlinedButton(
                        onClick = { bankMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(selectedBank?.name ?: stringResource(R.string.select_bank))
                    }
                    DropdownMenu(
                        expanded = bankMenuExpanded,
                        onDismissRequest = { bankMenuExpanded = false },
                        modifier = Modifier.heightIn(max = 360.dp)
                    ) {
                        BankRegistry.allBanks.forEach { bank ->
                            DropdownMenuItem(
                                text = { Text(bank.name) },
                                onClick = {
                                    bankCode = bank.code
                                    bankMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(stringResource(R.string.amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.transaction_type),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = typeConfirmed && type == TransactionType.CREDIT,
                        onClick = {
                            type = TransactionType.CREDIT
                            typeConfirmed = true
                        },
                        label = { Text(stringResource(R.string.income)) }
                    )
                    FilterChip(
                        selected = typeConfirmed && type == TransactionType.DEBIT,
                        onClick = {
                            type = TransactionType.DEBIT
                            typeConfirmed = true
                        },
                        label = { Text(stringResource(R.string.expense)) }
                    )
                }

                GebetaCategoryTagPicker(
                    selectedCategoryId = categoryId,
                    note = note,
                    customTags = customTags,
                    onCategorySelected = { categoryId = it },
                    onNoteChanged = { note = it },
                    onCreateCustomTag = onCreateCustomTag,
                    onRenameCustomTag = onRenameCustomTag,
                    onDeleteCustomTag = onDeleteCustomTag,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = counterpartyName,
                    onValueChange = { counterpartyName = it },
                    label = { Text(stringResource(R.string.counterparty_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = counterpartyMask,
                    onValueChange = { counterpartyMask = it },
                    label = { Text(stringResource(R.string.counterparty_mask)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedBank != null && amount != null && amount > 0.0 && typeConfirmed,
                onClick = {
                    amount?.let { validAmount ->
                        onConfirm(
                            bankCode,
                            type,
                            validAmount,
                            counterpartyName.trim().takeIf { it.isNotEmpty() },
                            counterpartyMask.trim().takeIf { it.isNotEmpty() },
                            categoryId,
                            note.trim().takeIf { it.isNotEmpty() }
                        )
                    }
                }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}
