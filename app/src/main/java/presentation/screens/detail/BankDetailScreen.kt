package com.gebetabirr.ethiopia.presentation.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.presentation.components.BankLogoImage
import com.gebetabirr.ethiopia.presentation.components.TransactionItem
import com.gebetabirr.ethiopia.presentation.theme.CreditGreen
import com.gebetabirr.ethiopia.presentation.theme.DebitRed
import com.gebetabirr.ethiopia.util.CurrencyUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankDetailScreen(
    viewModel: BankDetailViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val bankInfo = BankRegistry.findByCode(state.selectedAccount?.bankCode ?: "") ?: return

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(bankInfo.name, fontWeight = FontWeight.Bold) },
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
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BankLogoImage(bankInfo = bankInfo, size = 72.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = state.selectedAccount?.accountMask ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = CurrencyUtils.formatBalance(
                            state.selectedAccount?.balance ?: 0.0,
                            state.hidden
                        ),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = CreditGreen.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Credited", style = MaterialTheme.typography.labelSmall, color = CreditGreen)
                            Text(
                                "+${CurrencyUtils.formatAmount(state.monthCredit)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = CreditGreen
                            )
                        }
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = DebitRed.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Debited", style = MaterialTheme.typography.labelSmall, color = DebitRed)
                            Text(
                                "-${CurrencyUtils.formatAmount(state.monthDebit)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = DebitRed
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.transaction_history),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(16.dp)
                )
            }

            items(state.transactions) { tx ->
                TransactionItem(
                    transaction = tx,
                    isInternalTransfer = tx.id in state.internalTransferIds,
                    onEdit = { viewModel.updateTransaction(it) }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }
}
