package com.gebetabirr.ethiopia.presentation.screens.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.components.PrimaryGlowingButton
import com.gebetabirr.ethiopia.presentation.components.TransactionCorrectionDialog
import com.gebetabirr.ethiopia.util.DateUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSmsScreen(
    viewModel: ReviewSmsViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var selectedItem by remember { mutableStateOf<SmsReviewItem?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.review_sms), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.review_sms_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            if (state.items.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.no_sms_review),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            } else {
                items(state.items, key = { it.id }) { item ->
                    ReviewSmsCard(
                        item = item,
                        onReview = { selectedItem = item },
                        onIgnore = { viewModel.dismiss(item.id) }
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    selectedItem?.let { item ->
        val initialBank = item.suggestedBankCode
            ?.takeIf { BankRegistry.findByCode(it) != null }
            .orEmpty()
        TransactionCorrectionDialog(
            title = stringResource(R.string.correct_transaction),
            smsBody = item.body,
            initialBankCode = initialBank,
            initialType = item.suggestedType ?: TransactionType.DEBIT,
            initialAmount = item.suggestedAmount,
            initialCounterpartyName = null,
            initialCounterpartyMask = null,
            requireTypeSelection = item.suggestedType == null || item.reason.contains("direction", ignoreCase = true),
            confirmLabel = stringResource(R.string.import_transaction),
            onConfirm = { bank, type, amount, name, mask ->
                viewModel.importReviewed(item.id, bank, type, amount, name, mask)
                selectedItem = null
            },
            onDismiss = { selectedItem = null }
        )
    }
}

@Composable
private fun ReviewSmsCard(
    item: SmsReviewItem,
    onReview: () -> Unit,
    onIgnore: () -> Unit
) {
    val bankName = item.suggestedBankCode?.let { BankRegistry.findByCode(it)?.name } ?: item.sender
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(bankName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                DateUtils.formatDateTime(item.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                item.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                item.body,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryGlowingButton(onClick = onReview) { Text(stringResource(R.string.correct_transaction)) }
                OutlinedButton(onClick = onIgnore) { Text(stringResource(R.string.ignore_sms)) }
            }
        }
    }
}
