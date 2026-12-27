package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.DateUtils
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.PropFirmCertificate
import com.gebetabirr.ethiopia.domain.model.PropFirmEvent
import com.gebetabirr.ethiopia.domain.model.PropFirmEventKind
import com.gebetabirr.ethiopia.domain.model.PropFirmPayment
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentKind
import com.gebetabirr.ethiopia.presentation.components.GebetaPrivacyBalanceText
import java.util.Locale

@Composable
internal fun PropFirmFirmDetailsSheet(
    firmCode: String,
    state: PropFirmUiState,
    onImportCertificate: () -> Unit,
    onOpenCertificate: (PropFirmCertificate) -> Unit,
    onRemoveCertificate: (PropFirmCertificate) -> Unit
) {
    val firmName = stringResource(PropFirmRegistry.displayNameResId(firmCode))
    val accounts = state.accounts.filter { it.firmCode == firmCode }
    val payments = state.payments.filter { it.firmCode == firmCode }
        .sortedByDescending { it.occurredAt }
    val events = state.events.filter { it.firmCode == firmCode }
        .sortedByDescending { it.occurredAt }
    val certificates = state.certificates.filter { it.firmCode == firmCode }
    val result = state.insights.firms.firstOrNull { it.firmCode == firmCode }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f),
        contentPadding = PaddingValues(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "firm-header") {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GebetaPropFirmLogo(firmCode = firmCode, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            firmName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.prop_firm_details_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                result?.let { FirmResultDetails(result = it, isHidden = state.balancesHidden) }
            }
        }

        item(key = "accounts-heading") {
            SectionTitle(stringResource(R.string.prop_firm_details_accounts), Icons.Default.AccountBalance)
        }
        if (accounts.isEmpty()) {
            item(key = "accounts-empty") { DetailEmptyText(R.string.prop_firm_details_accounts_empty) }
        } else {
            itemsIndexed(accounts, key = { _, account -> "firm-account-${account.id}" }) { index, account ->
                AccountRow(account = account, staggerIndex = index)
            }
        }

        item(key = "payments-heading") {
            SectionTitle(stringResource(R.string.prop_firm_details_money), Icons.Default.AccountBalance)
        }
        if (payments.isEmpty()) {
            item(key = "payments-empty") { DetailEmptyText(R.string.prop_firm_details_money_empty) }
        } else {
            itemsIndexed(payments, key = { _, payment -> "firm-payment-${payment.id}" }) { _, payment ->
                FirmPaymentDetailRow(payment = payment, isHidden = state.balancesHidden)
            }
        }

        item(key = "events-heading") {
            SectionTitle(stringResource(R.string.prop_firm_details_activity), Icons.Default.History)
        }
        if (events.isEmpty()) {
            item(key = "events-empty") { DetailEmptyText(R.string.prop_firm_details_activity_empty) }
        } else {
            itemsIndexed(events, key = { _, event -> "firm-event-${event.id}" }) { _, event ->
                FirmEventDetailRow(event = event)
            }
        }

        item(key = "certificates-heading") {
            SectionTitle(stringResource(R.string.prop_firm_certificates), Icons.Default.Description)
        }
        item(key = "certificates-note") {
            Text(
                stringResource(R.string.prop_firm_certificate_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (certificates.isEmpty()) {
            item(key = "certificates-empty") {
                DetailEmptyText(R.string.prop_firm_certificates_empty)
            }
        } else {
            itemsIndexed(
                certificates,
                key = { _, certificate -> "firm-certificate-${certificate.id}" }
            ) { _, certificate ->
                FirmCertificateRow(
                    certificate = certificate,
                    onOpen = { onOpenCertificate(certificate) },
                    onRemove = { onRemoveCertificate(certificate) }
                )
            }
        }
        item(key = "certificate-import") {
            OutlinedButton(onClick = onImportCertificate, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.prop_firm_import_certificate))
            }
        }
    }
}

@Composable
private fun FirmResultDetails(
    result: com.gebetabirr.ethiopia.domain.util.PropFirmFirmResult,
    isHidden: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                stringResource(R.string.prop_firm_details_results),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            DetailMoneyRow(
                label = stringResource(R.string.prop_firm_net_result),
                amount = moneyText(result.netUsd, signed = true),
                isHidden = isHidden,
                color = if (result.isProfit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            DetailMoneyRow(
                label = stringResource(R.string.prop_firm_total_spent),
                amount = moneyText(result.spentUsd),
                isHidden = isHidden
            )
            DetailMoneyRow(
                label = stringResource(R.string.prop_firm_total_payouts),
                amount = moneyText(result.payoutsUsd),
                isHidden = isHidden
            )
            Spacer(Modifier.height(5.dp))
            Text(
                stringResource(
                    R.string.prop_firm_details_account_counts,
                    result.accountsBought,
                    result.accountsFunded,
                    result.accountsBreached
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DetailMoneyRow(
    label: String,
    amount: String,
    isHidden: Boolean,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        GebetaPrivacyBalanceText(
            text = amount,
            isHidden = isHidden,
            hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = color
        )
    }
}

@Composable
private fun FirmPaymentDetailRow(payment: PropFirmPayment, isHidden: Boolean) {
    val calendarSystem = LocalCalendarSystem.current
    val calendarLocale = LocalCalendarLocale.current
    val title = when (payment.kind) {
        PropFirmPaymentKind.PURCHASE -> stringResource(R.string.prop_firm_bought)
        PropFirmPaymentKind.RESET -> stringResource(R.string.prop_firm_reset)
        PropFirmPaymentKind.PAYOUT -> stringResource(R.string.prop_firm_payouts)
    }
    val amount = payment.amountUsd
    val amountText = when {
        amount == null -> stringResource(R.string.prop_firm_amount_not_stated)
        payment.amountUnconfirmed || payment.isPendingPayoutReview ->
            stringResource(R.string.prop_firm_payout_announced_amount, moneyText(amount))
        payment.kind == PropFirmPaymentKind.PAYOUT -> moneyText(amount, signed = true)
        else -> moneyText(amount)
    }
    val amountHidden = when {
        amount == null -> stringResource(R.string.prop_firm_amount_not_stated)
        payment.amountUnconfirmed || payment.isPendingPayoutReview ->
            stringResource(
                R.string.prop_firm_payout_announced_amount,
                stringResource(R.string.balance_hidden_placeholder)
            )
        else -> stringResource(R.string.balance_hidden_placeholder)
    }
    val paymentStatus = when {
        payment.isPendingPayoutReview || payment.amountUnconfirmed ->
            stringResource(R.string.prop_firm_pending)
        !payment.countsTowardFinancialTotals -> stringResource(R.string.prop_firm_details_review_only)
        else -> null
    }
    val paymentMeta = buildString {
        append(formatFirmDate(payment.occurredAt, calendarSystem, calendarLocale))
        paymentStatus?.let { append(" · ").append(it) }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    payment.accountRef?.let { stringResource(R.string.prop_firm_account_ref, it) }
                        ?: if (isHidden) title else payment.sourceSubject,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
                Text(
                    paymentMeta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            GebetaPrivacyBalanceText(
                text = amountText,
                isHidden = isHidden,
                hiddenPlaceholder = amountHidden,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun FirmEventDetailRow(event: PropFirmEvent) {
    val calendarSystem = LocalCalendarSystem.current
    val calendarLocale = LocalCalendarLocale.current
    val accountLabel = event.accountRef?.let {
        stringResource(R.string.prop_firm_account_ref, it)
    }
    val eventMeta = buildString {
        append(formatFirmDate(event.occurredAt, calendarSystem, calendarLocale))
        accountLabel?.let { append(" · ").append(it) }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
    ) {
        Column(Modifier.padding(13.dp)) {
            Text(
                eventKindLabel(event.kind),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(3.dp))
            Text(event.subject, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                eventMeta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!event.sender.isBlank()) {
                Text(event.sender, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            event.ruleName?.let {
                Text(
                    stringResource(R.string.prop_firm_breached_rule, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun eventKindLabel(kind: PropFirmEventKind): String = when (kind) {
    PropFirmEventKind.PURCHASE -> stringResource(R.string.prop_firm_event_purchase)
    PropFirmEventKind.ACCOUNT_CREATED -> stringResource(R.string.prop_firm_event_account_created)
    PropFirmEventKind.PHASE_PASSED -> stringResource(R.string.prop_firm_event_phase_passed)
    PropFirmEventKind.PHASE_FAILED -> stringResource(R.string.prop_firm_event_phase_failed)
    PropFirmEventKind.BREACH -> stringResource(R.string.prop_firm_event_breach)
    PropFirmEventKind.PAYOUT -> stringResource(R.string.prop_firm_event_payout)
    PropFirmEventKind.AD -> stringResource(R.string.prop_firm_event_marketing)
    PropFirmEventKind.OTHER -> stringResource(R.string.prop_firm_event_other)
}

@Composable
private fun FirmCertificateRow(
    certificate: PropFirmCertificate,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    val calendarSystem = LocalCalendarSystem.current
    val calendarLocale = LocalCalendarLocale.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        certificate.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                    Text(
                        "${certificate.mimeType} · ${formatFirmDate(certificate.importedAt, calendarSystem, calendarLocale)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onOpen) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.prop_firm_certificate_open))
                }
                TextButton(onClick = onRemove) {
                    Icon(
                        Icons.Default.RemoveCircleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.prop_firm_certificate_remove), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun DetailEmptyText(stringRes: Int) {
    Text(
        stringResource(stringRes),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun formatFirmDate(
    epochMs: Long,
    calendarSystem: CalendarSystem,
    locale: Locale
): String = DateUtils.formatLongDate(epochMs, calendarSystem, locale)
