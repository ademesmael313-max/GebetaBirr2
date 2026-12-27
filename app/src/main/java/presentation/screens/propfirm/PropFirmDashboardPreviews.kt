package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.PropFirmAccount
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountStatus
import com.gebetabirr.ethiopia.domain.model.PropFirmEmailClassification
import com.gebetabirr.ethiopia.domain.model.PropFirmPayment
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPhase
import com.gebetabirr.ethiopia.domain.model.PropFirmSummary
import com.gebetabirr.ethiopia.domain.util.PropFirmEquityPoint
import com.gebetabirr.ethiopia.domain.util.PropFirmFirmResult
import com.gebetabirr.ethiopia.domain.util.PropFirmInsights
import com.gebetabirr.ethiopia.domain.util.PropFirmMonth
import com.gebetabirr.ethiopia.domain.util.PropFirmSpending
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme

private const val PREVIEW_MONTH_1 = 1_728_000_000_000L
private const val PREVIEW_MONTH_2 = 1_730_678_400_000L
private const val PREVIEW_MONTH_3 = 1_733_356_800_000L
private const val PREVIEW_MONTH_4 = 1_736_035_200_000L
private const val PREVIEW_MONTH_5 = 1_738_713_600_000L
private const val PREVIEW_MONTH_6 = 1_741_392_000_000L

@Composable
private fun dashboardPreviewState(): PropFirmUiState {
    val payoutSubject = androidx.compose.ui.res.stringResource(R.string.prop_firm_payouts)
    val announcedPayoutSubject = androidx.compose.ui.res.stringResource(
        R.string.prop_firm_unconfirmed_payouts
    )
    val accounts = listOf(
        PropFirmAccount(
            id = 1,
            firmCode = "FTMO",
            accountRef = "FT-2041",
            program = null,
            phase = PropFirmPhase.FUNDED,
            status = PropFirmAccountStatus.PASSED,
            breachRule = null,
            sizeUsd = 100_000.0,
            openedAt = PREVIEW_MONTH_2,
            lastEventAt = PREVIEW_MONTH_6,
            emailCount = 5
        ),
        PropFirmAccount(
            id = 2,
            firmCode = "FUNDINGPIPS",
            accountRef = "FP-8824",
            program = null,
            phase = PropFirmPhase.PHASE_2,
            status = PropFirmAccountStatus.IN_PROGRESS,
            breachRule = null,
            sizeUsd = 50_000.0,
            openedAt = PREVIEW_MONTH_4,
            lastEventAt = PREVIEW_MONTH_6,
            emailCount = 3
        )
    )
    val payments = listOf(
        PropFirmPayment(
            id = 1,
            firmCode = "FTMO",
            accountRef = "FT-2041",
            kind = PropFirmPaymentKind.PURCHASE,
            amountUsd = 320.0,
            occurredAt = PREVIEW_MONTH_1,
            description = "Challenge purchase",
            sourceSubject = "Order confirmation",
            sourceEmailKey = "preview-ftmo-order",
            emailClassification = PropFirmEmailClassification.PURCHASE_OR_FEE,
            confidence = 0.99f
        ),
        PropFirmPayment(
            id = 2,
            firmCode = "FUNDINGPIPS",
            accountRef = "FP-8824",
            kind = PropFirmPaymentKind.PURCHASE,
            amountUsd = 29.03,
            occurredAt = PREVIEW_MONTH_4,
            description = "Challenge purchase from receipt",
            sourceSubject = "Order confirmation",
            sourceEmailKey = "preview-fp-order",
            emailClassification = PropFirmEmailClassification.PURCHASE_OR_FEE,
            confidence = 0.99f
        ),
        PropFirmPayment(
            id = 3,
            firmCode = "FTMO",
            accountRef = "FT-2041",
            kind = PropFirmPaymentKind.PAYOUT,
            amountUsd = 1_250.0,
            occurredAt = PREVIEW_MONTH_6,
            description = payoutSubject,
            sourceSubject = payoutSubject,
            sourceEmailKey = "preview-ftmo-payout",
            emailClassification = PropFirmEmailClassification.REAL_PAYOUT,
            confidence = 0.99f
        ),
        PropFirmPayment(
            id = 4,
            firmCode = "FUNDINGPIPS",
            accountRef = "FP-8824",
            kind = PropFirmPaymentKind.PAYOUT,
            amountUsd = 800.0,
            occurredAt = PREVIEW_MONTH_6,
            description = announcedPayoutSubject,
            sourceSubject = announcedPayoutSubject,
            sourceEmailKey = "preview-fp-announcement",
            amountUnconfirmed = true,
            emailClassification = PropFirmEmailClassification.PAYOUT_REQUESTED_OR_PENDING,
            confidence = 0.90f
        )
    )
    val firmResults = listOf(
        PropFirmFirmResult(
            firmCode = "FTMO",
            spentUsd = 320.0,
            payoutsUsd = 1_250.0,
            accountsBought = 1,
            accountsFunded = 1,
            accountsBreached = 0,
            passRate = 1.0
        ),
        PropFirmFirmResult(
            firmCode = "FUNDINGPIPS",
            spentUsd = 29.03,
            payoutsUsd = 0.0,
            accountsBought = 1,
            accountsFunded = 0,
            accountsBreached = 0,
            passRate = 0.0
        )
    )
    val months = listOf(
        PropFirmMonth(PREVIEW_MONTH_1, spentUsd = 320.0, payoutsUsd = 0.0, purchases = 1),
        PropFirmMonth(PREVIEW_MONTH_2, spentUsd = 0.0, payoutsUsd = 0.0, purchases = 0),
        PropFirmMonth(PREVIEW_MONTH_3, spentUsd = 0.0, payoutsUsd = 0.0, purchases = 0),
        PropFirmMonth(PREVIEW_MONTH_4, spentUsd = 29.03, payoutsUsd = 0.0, purchases = 1),
        PropFirmMonth(PREVIEW_MONTH_5, spentUsd = 0.0, payoutsUsd = 0.0, purchases = 0),
        PropFirmMonth(PREVIEW_MONTH_6, spentUsd = 0.0, payoutsUsd = 1_250.0, purchases = 0)
    )

    return PropFirmUiState(
        consentGranted = true,
        lastImportAt = PREVIEW_MONTH_6,
        accounts = accounts,
        payments = payments,
        summary = PropFirmSummary(
            totalAccounts = 2,
            boughtAccounts = 2,
            passedAccounts = 1,
            activeAccounts = 1,
            phase2Accounts = 1,
            fundedAccounts = 1,
            spentUsd = 349.03,
            payoutsUsd = 1_250.0,
            purchasesMissingAmount = 0
        ),
        insights = PropFirmInsights(
            netUsd = 900.97,
            firms = firmResults,
            costPerFundedAccount = 349.03,
            accountsInPlay = 1,
            bestPayoutUsd = 1_250.0,
            bestPayoutFirm = "FTMO"
        ),
        equityCurve = listOf(
            PropFirmEquityPoint(PREVIEW_MONTH_1, -320.0),
            PropFirmEquityPoint(PREVIEW_MONTH_4, -349.03),
            PropFirmEquityPoint(PREVIEW_MONTH_6, 900.97)
        ),
        spending = PropFirmSpending(
            months = months,
            monthsWithoutPayout = 0,
            losingStreakMonths = 0,
            totalShortfallUsd = 349.03,
            worstMonth = months[0]
        )
    )
}

@Composable
private fun PropFirmDashboardPreview(themeMode: String, tab: PropFirmTab) {
    GebetaBirrTheme(themeMode = themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            PropFirmDashboardBody(
                state = dashboardPreviewState(),
                tab = tab,
                onTabSelected = {},
                onOpenImport = {},
                onSetAmount = { _, _ -> },
                onCleanupUnverified = {},
                onClear = {}
            )
        }
    }
}

@Preview(name = "Overview · Light", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun PropFirmOverviewLightPreview() =
    PropFirmDashboardPreview("light", PropFirmTab.OVERVIEW)

@Preview(name = "Overview · Dark", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun PropFirmOverviewDarkPreview() =
    PropFirmDashboardPreview("dark", PropFirmTab.OVERVIEW)

@Preview(name = "Firms · Light", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun PropFirmFirmsLightPreview() =
    PropFirmDashboardPreview("light", PropFirmTab.FIRMS)

@Preview(name = "Firms · Dark", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun PropFirmFirmsDarkPreview() =
    PropFirmDashboardPreview("dark", PropFirmTab.FIRMS)

@Preview(name = "Money · Light", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun PropFirmMoneyLightPreview() =
    PropFirmDashboardPreview("light", PropFirmTab.MONEY)

@Preview(name = "Money · Dark", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun PropFirmMoneyDarkPreview() =
    PropFirmDashboardPreview("dark", PropFirmTab.MONEY)
