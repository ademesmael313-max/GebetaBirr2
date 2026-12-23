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
import com.gebetabirr.ethiopia.domain.model.BudgetProgress
import com.gebetabirr.ethiopia.domain.model.BudgetThreshold
import com.gebetabirr.ethiopia.domain.model.BudgetUiState
import com.gebetabirr.ethiopia.domain.model.MonthlyBudgetTargets
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme

private fun budgetPreviewState(spent: Double, threshold: BudgetThreshold): BudgetUiState {
    val limit = 1_000.0
    val ratio = spent / limit
    return BudgetUiState(
        overall = BudgetProgress(
            providerCode = null,
            spentEtb = spent,
            limitEtb = limit,
            remainingEtb = limit - spent,
            progressFraction = ratio.coerceIn(0.0, 1.0).toFloat(),
            percentage = (ratio * 100.0).toInt(),
            threshold = threshold,
            debitCount = 8
        ),
        targets = MonthlyBudgetTargets(overallLimitEtb = limit)
    )
}

@Composable
private fun BudgetCardPreview(themeMode: String, state: BudgetUiState, hidden: Boolean = false) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.padding(16.dp)) {
                GebetaBudgetProgressCard(
                    state = state,
                    balancesHidden = hidden,
                    onEdit = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Preview(name = "Budget · Normal 45% · Light", showBackground = true, widthDp = 393)
@Composable
private fun BudgetNormalLightPreview() =
    BudgetCardPreview("light", budgetPreviewState(450.0, BudgetThreshold.NORMAL))

@Preview(name = "Budget · Normal 45% · Dark", showBackground = true, widthDp = 393)
@Composable
private fun BudgetNormalDarkPreview() =
    BudgetCardPreview("dark", budgetPreviewState(450.0, BudgetThreshold.NORMAL))

@Preview(name = "Budget · Warning 85% · Light", showBackground = true, widthDp = 393)
@Composable
private fun BudgetWarningLightPreview() =
    BudgetCardPreview("light", budgetPreviewState(850.0, BudgetThreshold.WARNING))

@Preview(name = "Budget · Warning 85% · Dark", showBackground = true, widthDp = 393)
@Composable
private fun BudgetWarningDarkPreview() =
    BudgetCardPreview("dark", budgetPreviewState(850.0, BudgetThreshold.WARNING))

@Preview(name = "Budget · Exceeded 112% · Light", showBackground = true, widthDp = 393)
@Composable
private fun BudgetExceededLightPreview() =
    BudgetCardPreview("light", budgetPreviewState(1_120.0, BudgetThreshold.EXCEEDED))

@Preview(name = "Budget · Exceeded 112% · Dark", showBackground = true, widthDp = 393)
@Composable
private fun BudgetExceededDarkPreview() =
    BudgetCardPreview("dark", budgetPreviewState(1_120.0, BudgetThreshold.EXCEEDED))

@Preview(name = "Budget · Hidden balance · Light", showBackground = true, widthDp = 393)
@Composable
private fun BudgetHiddenLightPreview() =
    BudgetCardPreview("light", budgetPreviewState(850.0, BudgetThreshold.WARNING), hidden = true)

@Preview(name = "Budget · Hidden balance · Dark", showBackground = true, widthDp = 393)
@Composable
private fun BudgetHiddenDarkPreview() =
    BudgetCardPreview("dark", budgetPreviewState(850.0, BudgetThreshold.WARNING), hidden = true)
