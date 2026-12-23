package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.MonthlyBudgetTargets
import com.gebetabirr.ethiopia.util.CurrencyUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GebetaBudgetEditSheet(
    targets: MonthlyBudgetTargets,
    balancesHidden: Boolean,
    onSave: (providerCode: String?, amountEtb: Double?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedProviderCode by rememberSaveable { mutableStateOf<String?>(null) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var amountEdited by rememberSaveable { mutableStateOf(false) }
    var providerMenuExpanded by remember { mutableStateOf(false) }
    val hapticFeedback = LocalHapticFeedback.current
    val currentLimit = if (selectedProviderCode == null) {
        targets.overallLimitEtb
    } else {
        targets.providerLimitsEtb[selectedProviderCode]
    }
    val selectedTargetLabel = if (selectedProviderCode == null) {
        stringResource(R.string.budget_overall_target)
    } else {
        stringResource(budgetProviderNameResource(selectedProviderCode.orEmpty()))
    }
    val parsedLimit = amountText.replace(",", "").trim().toDoubleOrNull()
        ?.takeIf { it.isFinite() && it > 0.0 }

    LaunchedEffect(
        selectedProviderCode,
        targets.overallLimitEtb,
        targets.providerLimitsEtb,
        balancesHidden
    ) {
        amountText = if (balancesHidden) {
            ""
        } else {
            currentLimit?.let { CurrencyUtils.formatAmount(it) }.orEmpty()
        }
        amountEdited = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.budget_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.budget_target_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                OutlinedButton(
                    onClick = { providerMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = selectedTargetLabel,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = null
                    )
                }
                DropdownMenu(
                    expanded = providerMenuExpanded,
                    onDismissRequest = { providerMenuExpanded = false },
                    modifier = Modifier.heightIn(max = 360.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.budget_overall_target)) },
                        onClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedProviderCode = null
                            providerMenuExpanded = false
                        }
                    )
                    BankRegistry.allBanks.forEach { bank ->
                        DropdownMenuItem(
                            text = {
                                Text(stringResource(budgetProviderNameResource(bank.code)))
                            },
                            onClick = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedProviderCode = bank.code
                                providerMenuExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = if (balancesHidden && !amountEdited) "" else amountText,
                onValueChange = {
                    amountText = sanitizeLimitInput(it)
                    amountEdited = true
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.budget_amount_label)) },
                placeholder = { Text(stringResource(R.string.budget_amount_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = amountText.isNotBlank() && parsedLimit == null,
                singleLine = true
            )
            if (balancesHidden && currentLimit != null) {
                Text(
                    text = stringResource(R.string.budget_saved_limit_hidden),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (amountText.isNotBlank() && parsedLimit == null) {
                Text(
                    text = stringResource(R.string.budget_limit_validation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentLimit != null) {
                    TextButton(
                        onClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSave(selectedProviderCode, null)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.budget_clear_limit))
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.budget_cancel))
                }
                Button(
                    onClick = {
                        val amount = parsedLimit ?: return@Button
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSave(selectedProviderCode, amount)
                    },
                    enabled = parsedLimit != null,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.budget_save))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun sanitizeLimitInput(input: String): String {
    val filtered = input.filter { it.isDigit() || it == '.' }
    val decimalIndex = filtered.indexOf('.')
    return if (decimalIndex < 0) filtered else {
        filtered.take(decimalIndex + 1) + filtered.substring(decimalIndex + 1).replace(".", "")
    }
}
