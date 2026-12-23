package com.gebetabirr.ethiopia.presentation.screens.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.components.GebetaCategoryBreakdownCard
import com.gebetabirr.ethiopia.presentation.components.GebetaCategoryFilterRail
import com.gebetabirr.ethiopia.presentation.components.GebetaTransferPairCard
import com.gebetabirr.ethiopia.presentation.components.TransactionItem
import com.gebetabirr.ethiopia.presentation.components.staggeredEntrance

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TransactionsScreen(
    viewModel: TransactionsViewModel,
    onReviewSms: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    // Provider chips only change when the transaction history changes, not on every query/sort.
    val providerCodes = remember(state.allTransactions) {
        state.allTransactions.asSequence()
            .map { it.bankCode }
            .filter(String::isNotBlank)
            .distinct()
            .toList()
    }
    val providerListState = rememberLazyListState()
    val transactionListState = rememberLazyListState()
    val clearSearchDescription = stringResource(R.string.transactions_clear_search)
    val transferSuggestions = remember(state.transferSuggestions, state.recentlyLinkedSuggestion) {
        val feedback = state.recentlyLinkedSuggestion
        state.transferSuggestions
            .filterNot { it.pairKey == feedback?.pairKey } + listOfNotNull(feedback)
    }

    LaunchedEffect(state.bankFilter, providerCodes) {
        val selectedCode = state.bankFilter ?: return@LaunchedEffect
        val selectedIndex = providerCodes.indexOf(selectedCode)
        if (selectedIndex < 0) return@LaunchedEffect

        val layoutInfo = providerListState.layoutInfo
        val selectedItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        val selectedItemIsFullyVisible = selectedItem != null &&
            selectedItem.offset >= layoutInfo.viewportStartOffset &&
            selectedItem.offset + selectedItem.size <= layoutInfo.viewportEndOffset
        if (!selectedItemIsFullyVisible) {
            providerListState.animateScrollToItem(selectedIndex)
        }
    }

    LaunchedEffect(state.categoryFilter, providerCodes, transferSuggestions.size) {
        if (state.categoryFilter != null) {
            val firstTransactionIndex =
                6 + (if (providerCodes.isNotEmpty()) 1 else 0) + transferSuggestions.size
            val targetIndex = if (state.filteredTransactions.isEmpty()) {
                firstTransactionIndex - 1
            } else {
                firstTransactionIndex
            }
            transactionListState.animateScrollToItem(targetIndex)
        }
    }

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
            state = transactionListState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            item(key = "transactions-search", contentType = "search") {
                SearchBar(
                    query = state.searchQuery,
                    onQueryChange = viewModel::setSearchQuery,
                    onSearch = {},
                    active = false,
                    onActiveChange = {},
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        AnimatedVisibility(
                            visible = state.searchQuery.isNotEmpty(),
                            enter = fadeIn(tween(150)) + scaleIn(
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
                                initialScale = 0.76f
                            ),
                            exit = fadeOut(tween(120)) + scaleOut(
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
                                targetScale = 0.76f
                            )
                        ) {
                            IconButton(
                                onClick = { viewModel.setSearchQuery("") },
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics {
                                        contentDescription = clearSearchDescription
                                    }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null)
                            }
                        }
                    },
                    placeholder = { Text(stringResource(R.string.search_transactions)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {}
            }

            item(key = "transactions-type-filter", contentType = "filter-rail") {
                GebetaTransactionFilterRail(
                    selectedType = state.typeFilter,
                    onTypeSelected = viewModel::setTypeFilter,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            item(key = "transactions-category-filter", contentType = "category-filter-rail") {
                GebetaCategoryFilterRail(
                    selectedCategoryId = state.categoryFilter,
                    customTags = state.customTags,
                    onCategorySelected = viewModel::setCategoryFilter,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }

            if (providerCodes.isNotEmpty()) {
                item(key = "transactions-provider-filters", contentType = "provider-filters") {
                    LazyRow(
                        state = providerListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = providerCodes,
                            key = { code -> "provider-$code" },
                            contentType = { "provider-chip" }
                        ) { code ->
                            val isSelected = state.bankFilter == code
                            TransactionProviderChip(
                                bankCode = code,
                                selected = isSelected,
                                onClick = {
                                    viewModel.setBankFilter(if (isSelected) null else code)
                                },
                                onClear = { viewModel.setBankFilter(null) }
                            )
                        }
                    }
                }
            }

            item(key = "transactions-category-breakdown", contentType = "category-breakdown") {
                GebetaCategoryBreakdownCard(
                    items = state.monthlyCategoryBreakdown,
                    customTags = state.customTags,
                    isBalanceHidden = state.isBalanceHidden,
                    onCategoryClick = viewModel::setCategoryFilter,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            item(key = "transactions-sort", contentType = "sort-toggle") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GebetaSortToggleChip(
                        isAmountSort = state.sortByAmountDescending,
                        onToggle = viewModel::toggleAmountSort
                    )
                }
            }

            items(
                items = transferSuggestions,
                key = { suggestion -> "transfer-pair-${suggestion.pairKey}" },
                contentType = { "transfer-pair-suggestion" }
            ) { suggestion ->
                GebetaTransferPairCard(
                    suggestion = suggestion,
                    isBalanceHidden = state.isBalanceHidden,
                    isLinked = state.recentlyLinkedSuggestion?.pairKey == suggestion.pairKey,
                    onLink = { viewModel.linkInternalTransferPair(suggestion) },
                    onNotTransfer = {
                        viewModel.dismissInternalTransferSuggestion(suggestion)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            item(key = "transactions-empty-state", contentType = "empty-state") {
                Crossfade(
                    targetState = state.filteredTransactions.isEmpty(),
                    animationSpec = tween(durationMillis = 210),
                    label = "transactions-empty-results-crossfade"
                ) { showEmptyState ->
                    if (showEmptyState) {
                        TransactionNoResults(
                            onResetFilters = viewModel::resetFilters,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    } else {
                        Spacer(Modifier.fillMaxWidth().height(0.dp))
                    }
                }
            }

            itemsIndexed(
                items = state.filteredTransactions,
                key = { _, transaction -> transaction.id },
                contentType = { _, _ -> "transaction" }
            ) { index, transaction ->
                val entrance = if (index < 8) {
                    Modifier.staggeredEntrance(itemKey = transaction.id, index = index)
                } else {
                    Modifier
                }
                TransactionItem(
                    modifier = Modifier
                        .animateItem(
                            fadeInSpec = tween(durationMillis = 180),
                            placementSpec = spring<IntOffset>(
                                dampingRatio = 0.8f,
                                stiffness = 360f
                            ),
                            fadeOutSpec = tween(durationMillis = 140)
                        )
                        .then(entrance),
                    transaction = transaction,
                    isInternalTransfer = transaction.id in state.internalTransferIds,
                    onEdit = viewModel::updateTransaction,
                    customTags = state.customTags,
                    onCreateCustomTag = viewModel::createCustomTransactionTag,
                    onRenameCustomTag = viewModel::renameCustomTransactionTag,
                    onDeleteCustomTag = viewModel::deleteCustomTransactionTag,
                    linkedTransferPeerBankCode = state.linkedPeerProviderCodes[transaction.id],
                    onUnlinkTransfer = {
                        viewModel.unlinkInternalTransferPair(transaction.id)
                    }
                )
            }

            item(key = "transactions-bottom-spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }
}
