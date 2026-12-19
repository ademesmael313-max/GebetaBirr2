package com.gebetabirr.ethiopia.presentation.screens.transactions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.components.TransactionItem
import com.gebetabirr.ethiopia.presentation.components.staggeredEntrance

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TransactionsScreen(
    viewModel: TransactionsViewModel,
    onReviewSms: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.transactions), fontWeight = FontWeight.Bold) },
                actions = {
                    TextButton(onClick = onReviewSms) {
                        Text(
                            if (state.pendingReviewCount > 0) {
                                stringResource(R.string.review_sms_count, state.pendingReviewCount)
                            } else {
                                stringResource(R.string.review_sms)
                            }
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
        ) {
            item {
                SearchBar(
                    query = state.searchQuery,
                    onQueryChange = { viewModel.setSearchQuery(it) },
                    onSearch = {},
                    active = false,
                    onActiveChange = {},
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.search_transactions)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {}
            }

            item {
                LazyRow(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = state.typeFilter == null,
                            onClick = { viewModel.setTypeFilter(null) },
                            label = { Text(stringResource(R.string.tab_all)) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.sortByAmountDescending,
                            onClick = { viewModel.toggleAmountSort() },
                            label = { Text(stringResource(R.string.largest_first)) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.typeFilter == TransactionType.CREDIT,
                            onClick = {
                                viewModel.setTypeFilter(
                                    if (state.typeFilter == TransactionType.CREDIT) null
                                    else TransactionType.CREDIT
                                )
                            },
                            label = { Text(stringResource(R.string.income)) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.typeFilter == TransactionType.DEBIT,
                            onClick = {
                                viewModel.setTypeFilter(
                                    if (state.typeFilter == TransactionType.DEBIT) null
                                    else TransactionType.DEBIT
                                )
                            },
                            label = { Text(stringResource(R.string.expense)) }
                        )
                    }

                    val uniqueBanks = state.allTransactions.map { it.bankCode }.distinct()
                    items(uniqueBanks) { code ->
                        val info = BankRegistry.findByCode(code)
                        FilterChip(
                            selected = state.bankFilter == code,
                            onClick = {
                                viewModel.setBankFilter(
                                    if (state.bankFilter == code) null else code
                                )
                            },
                            label = { Text(info?.name ?: code) }
                        )
                    }
                }
            }

            itemsIndexed(
                items = state.filteredTransactions,
                key = { _, transaction -> transaction.id }
            ) { index, tx ->
                val entrance = if (index < 8) {
                    Modifier.staggeredEntrance(itemKey = tx.id, index = index)
                } else {
                    Modifier
                }
                TransactionItem(
                    modifier = Modifier.animateItemPlacement().then(entrance),
                    transaction = tx,
                    isInternalTransfer = tx.id in state.internalTransferIds,
                    onEdit = { viewModel.updateTransaction(it) }
                )
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }
}
