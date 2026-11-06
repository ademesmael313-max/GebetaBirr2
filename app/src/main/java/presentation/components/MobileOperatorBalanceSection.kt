package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.MobileBalanceFeedback
import com.gebetabirr.ethiopia.domain.model.MobileBalanceKind
import com.gebetabirr.ethiopia.domain.model.MobileBalanceMetric
import com.gebetabirr.ethiopia.domain.model.MobileBalanceSnapshot
import com.gebetabirr.ethiopia.domain.model.MobileNetwork
import com.gebetabirr.ethiopia.util.DateUtils
import java.util.Locale

@Composable
fun MobileOperatorBalanceSection(
    snapshots: List<MobileBalanceSnapshot>,
    hidden: Boolean,
    checkingNetwork: MobileNetwork?,
    feedback: MobileBalanceFeedback?,
    onCheck: (MobileNetwork) -> Unit,
    onDialManually: (MobileNetwork) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = stringResource(R.string.mobile_balances_title),
            subtitle = stringResource(R.string.mobile_balances_subtitle)
        )
        Text(
            text = stringResource(R.string.mobile_balances_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MobileNetwork.entries.forEach { network ->
                val snapshot = snapshots.firstOrNull { it.network == network }
                MobileBalanceCard(
                    network = network,
                    snapshot = snapshot,
                    hidden = hidden,
                    checking = checkingNetwork == network,
                    anyChecking = checkingNetwork != null,
                    onCheck = { onCheck(network) },
                    onDialManually = { onDialManually(network) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        feedback?.let { message ->
            val messageRes = when (message) {
                MobileBalanceFeedback.PERMISSION_REQUIRED -> R.string.mobile_balance_permission_denied
                MobileBalanceFeedback.UNSUPPORTED -> R.string.mobile_balance_ussd_unsupported
                MobileBalanceFeedback.UNAVAILABLE -> R.string.mobile_balance_ussd_unavailable
                MobileBalanceFeedback.REQUEST_FAILED -> R.string.mobile_balance_ussd_failed
                MobileBalanceFeedback.UNRECOGNIZED_RESPONSE -> R.string.mobile_balance_unrecognized
                MobileBalanceFeedback.MANUAL_DIAL -> R.string.mobile_balance_manual_dial_hint
            }
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun MobileBalanceCard(
    network: MobileNetwork,
    snapshot: MobileBalanceSnapshot?,
    hidden: Boolean,
    checking: Boolean,
    anyChecking: Boolean,
    onCheck: () -> Unit,
    onDialManually: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = when (network) {
        MobileNetwork.ETHIO_TELECOM -> stringResource(R.string.mobile_network_ethio_telecom)
        MobileNetwork.SAFARICOM -> stringResource(R.string.mobile_network_safaricom)
    }
    val brandColor = when (network) {
        MobileNetwork.ETHIO_TELECOM -> Color(0xFF12834B)
        MobileNetwork.SAFARICOM -> Color(0xFF2A8A47)
    }
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val balanceAccent = if (darkTheme) Color(0xFF9BE8B2) else brandColor
    val mainCredit = snapshot?.metrics?.firstOrNull { it.kind == MobileBalanceKind.AIRTIME }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, brandColor.copy(alpha = if (darkTheme) 0.32f else 0.18f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.size(34.dp).background(brandColor.copy(alpha = 0.13f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (network == MobileNetwork.ETHIO_TELECOM) "E" else "S",
                        color = balanceAccent,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.mobile_balance_airtime_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = when {
                        hidden && mainCredit != null -> "••••"
                        mainCredit != null -> formatBalance(mainCredit.amount)
                        else -> stringResource(R.string.mobile_balance_not_checked)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (mainCredit != null) balanceAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!hidden && mainCredit != null) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = mainCredit.unit.symbol,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
            val otherMetrics = snapshot?.metrics.orEmpty().filterNot {
                it.kind == MobileBalanceKind.AIRTIME
            }
            if (otherMetrics.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                otherMetrics.forEach { metric ->
                    Text(
                        text = formatMetric(metric, hidden),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = snapshot?.let {
                    stringResource(
                        R.string.mobile_balance_updated,
                        DateUtils.formatDateTime(it.updatedAtEpochMs)
                    )
                } ?: stringResource(R.string.mobile_balance_not_checked),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onCheck,
                enabled = !anyChecking,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(stringResource(R.string.mobile_balance_check))
                }
            }
            TextButton(
                onClick = onDialManually,
                modifier = Modifier.fillMaxWidth(),
                enabled = !anyChecking
            ) {
                Text(
                    text = stringResource(R.string.mobile_balance_dial_manually, network.ussdCode),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun formatMetric(metric: MobileBalanceMetric, hidden: Boolean): String {
    val label = when (metric.kind) {
        MobileBalanceKind.AIRTIME -> stringResource(R.string.mobile_balance_airtime_label)
        MobileBalanceKind.DATA -> stringResource(R.string.mobile_balance_data_label)
        MobileBalanceKind.VOICE -> stringResource(R.string.mobile_balance_voice_label)
        MobileBalanceKind.SMS -> stringResource(R.string.mobile_balance_sms_label)
        MobileBalanceKind.BONUS -> stringResource(R.string.mobile_balance_bonus_label)
    }
    val value = if (hidden) "••••" else formatBalance(metric.amount)
    return "$label: $value ${metric.unit.symbol}"
}

private fun formatBalance(amount: Double): String =
    String.format(Locale.getDefault(), "%,.2f", amount).trimEnd('0').trimEnd('.')
