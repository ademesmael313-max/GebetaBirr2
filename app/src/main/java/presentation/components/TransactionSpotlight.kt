package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.theme.CreditGreen
import com.gebetabirr.ethiopia.presentation.theme.DebitRed
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.CurrencyUtils
import com.gebetabirr.ethiopia.util.DateUtils
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role

@Composable
internal fun TransactionSpotlight(
    fromParty: String,
    toParty: String,
    description: String,
    timestamp: Long,
    amount: Double,
    type: TransactionType,
    isBalanceHidden: Boolean = false,
    onOpenFullMessage: () -> Unit
) {
    val isCredit = type == TransactionType.CREDIT
    val accentColor = if (isCredit) CreditGreen else DebitRed

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 60.dp, end = 16.dp, bottom = 10.dp)
            .clickable(role = Role.Button, onClick = onOpenFullMessage),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accentColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = stringResource(if (isCredit) R.string.income else R.string.expense),
                    color = accentColor,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
            Text(
                text = if (isBalanceHidden) {
                    stringResource(R.string.balance_hidden_placeholder)
                } else {
                    CurrencyUtils.formatSignedAmount(amount, type)
                },
                color = accentColor,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${stringResource(R.string.tx_from)} $fromParty",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${stringResource(R.string.tx_to)} $toParty",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = DateUtils.formatDateTime(
                    timestamp,
                    LocalCalendarSystem.current,
                    LocalCalendarLocale.current
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = stringResource(R.string.tx_spotlight_tap_message),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
