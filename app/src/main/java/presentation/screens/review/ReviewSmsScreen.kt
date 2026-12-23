package com.gebetabirr.ethiopia.presentation.screens.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.components.GebetaSmsReviewDeck
import com.gebetabirr.ethiopia.presentation.components.TransactionCorrectionDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSmsScreen(
    viewModel: ReviewSmsViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var selectedItem by remember { mutableStateOf<SmsReviewItem?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.review_sms), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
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
            item(key = "review-intro") {
                Text(
                    text = stringResource(R.string.review_sms_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            item(key = "review-deck") {
                GebetaSmsReviewDeck(
                    pendingItems = state.items,
                    onApprove = { item -> viewModel.approveSuggestedSms(item) },
                    onDismiss = { item -> viewModel.dismiss(item.id) },
                    onCorrect = { item -> selectedItem = item },
                    snackbarHostState = snackbarHostState,
                    canApprove = viewModel::canApproveSuggestedSms,
                    onUndo = { item -> viewModel.undoLastReviewAction(item.id) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item(key = "review-bottom-space") {
                Spacer(modifier = Modifier.height(24.dp))
            }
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
            customTags = state.customTags,
            onCreateCustomTag = viewModel::createCustomTransactionTag,
            onRenameCustomTag = viewModel::renameCustomTransactionTag,
            onDeleteCustomTag = viewModel::deleteCustomTransactionTag,
            requireTypeSelection = item.suggestedType == null ||
                item.reason.contains("direction", ignoreCase = true),
            confirmLabel = stringResource(R.string.import_transaction),
            onConfirm = { bank, type, amount, name, mask, categoryId, note ->
                snackbarHostState.currentSnackbarData?.dismiss()
                viewModel.importReviewed(item.id, bank, type, amount, name, mask, categoryId, note)
                selectedItem = null
            },
            onDismiss = { selectedItem = null }
        )
    }
}
