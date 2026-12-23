package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.MonthlyCategoryBreakdownItem
import com.gebetabirr.ethiopia.domain.model.TransactionCategoryIds
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme

private val PreviewCustomTags = listOf(
    CustomTransactionTag("custom:coffee", "Coffee")
)

private val PopulatedBreakdown = listOf(
    MonthlyCategoryBreakdownItem(
        categoryId = TransactionCategoryIds.FOOD,
        customName = null,
        totalEtb = 450.0,
        transactionCount = 6,
        shareFraction = 0.56f
    ),
    MonthlyCategoryBreakdownItem(
        categoryId = TransactionCategoryIds.TRANSPORT,
        customName = null,
        totalEtb = 200.0,
        transactionCount = 4,
        shareFraction = 0.25f
    ),
    MonthlyCategoryBreakdownItem(
        categoryId = TransactionCategoryIds.RENT,
        customName = null,
        totalEtb = 150.0,
        transactionCount = 1,
        shareFraction = 0.19f
    )
)

private val UncategorizedBreakdown = listOf(
    MonthlyCategoryBreakdownItem(
        categoryId = TransactionCategoryIds.UNCATEGORIZED,
        customName = null,
        totalEtb = 325.0,
        transactionCount = 3,
        shareFraction = 1f
    )
)

@Composable
private fun CategoryPickerPreview(themeMode: String) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.padding(16.dp)) {
                GebetaCategoryTagPicker(
                    selectedCategoryId = TransactionCategoryIds.FOOD,
                    note = "Lunch with the team",
                    customTags = PreviewCustomTags,
                    onCategorySelected = {},
                    onNoteChanged = {},
                    onCreateCustomTag = {},
                    onRenameCustomTag = { _, _ -> },
                    onDeleteCustomTag = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CategoryBreakdownPreview(
    themeMode: String,
    items: List<MonthlyCategoryBreakdownItem>,
    hidden: Boolean = false
) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.padding(16.dp)) {
                GebetaCategoryBreakdownCard(
                    items = items,
                    customTags = PreviewCustomTags,
                    isBalanceHidden = hidden,
                    onCategoryClick = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Preview(name = "Category picker · Light", showBackground = true, widthDp = 393)
@Composable
private fun CategoryPickerLightPreview() = CategoryPickerPreview("light")

@Preview(name = "Category picker · Dark", showBackground = true, widthDp = 393)
@Composable
private fun CategoryPickerDarkPreview() = CategoryPickerPreview("dark")

@Preview(name = "Category spending · Populated · Light", showBackground = true, widthDp = 393)
@Composable
private fun CategoryBreakdownPopulatedLightPreview() =
    CategoryBreakdownPreview("light", PopulatedBreakdown)

@Preview(name = "Category spending · Populated · Dark", showBackground = true, widthDp = 393)
@Composable
private fun CategoryBreakdownPopulatedDarkPreview() =
    CategoryBreakdownPreview("dark", PopulatedBreakdown)

@Preview(name = "Category spending · Empty · Light", showBackground = true, widthDp = 393)
@Composable
private fun CategoryBreakdownEmptyLightPreview() =
    CategoryBreakdownPreview("light", emptyList())

@Preview(name = "Category spending · Empty · Dark", showBackground = true, widthDp = 393)
@Composable
private fun CategoryBreakdownEmptyDarkPreview() =
    CategoryBreakdownPreview("dark", emptyList())

@Preview(name = "Category spending · Uncategorized · Light", showBackground = true, widthDp = 393)
@Composable
private fun CategoryBreakdownUncategorizedLightPreview() =
    CategoryBreakdownPreview("light", UncategorizedBreakdown)

@Preview(name = "Category spending · Uncategorized · Dark", showBackground = true, widthDp = 393)
@Composable
private fun CategoryBreakdownUncategorizedDarkPreview() =
    CategoryBreakdownPreview("dark", UncategorizedBreakdown)

@Preview(name = "Category spending · Hidden balances · Light", showBackground = true, widthDp = 393)
@Composable
private fun CategoryBreakdownHiddenLightPreview() =
    CategoryBreakdownPreview("light", PopulatedBreakdown, hidden = true)

@Preview(name = "Category spending · Hidden balances · Dark", showBackground = true, widthDp = 393)
@Composable
private fun CategoryBreakdownHiddenDarkPreview() =
    CategoryBreakdownPreview("dark", PopulatedBreakdown, hidden = true)
