package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.presentation.theme.CreditGreen
import com.gebetabirr.ethiopia.presentation.theme.DebitRed
import com.gebetabirr.ethiopia.presentation.theme.fastEffects

/** The account-card portion of one delivered arrival batch. */
data class AccountArrivalPulse(
    val updateId: Long,
    val type: TransactionType,
    val previousBalance: Double?,
    val newBalance: Double?
)

/** Draws one restrained direction-colored pulse without changing layout or pointer behavior. */
internal fun Modifier.drawAccountArrivalPulse(
    type: TransactionType?,
    progress: Float,
    cornerRadius: Dp
): Modifier {
    if (type == null) return this
    val tint = if (type == TransactionType.CREDIT) CreditGreen else DebitRed
    return drawWithContent {
        drawContent()
        val fraction = progress.coerceIn(0f, 1f)
        if (fraction <= 0f) return@drawWithContent
        val corner = CornerRadius(cornerRadius.toPx())
        drawRoundRect(
            color = tint.copy(alpha = 0.09f * fraction),
            cornerRadius = corner
        )
        drawRoundRect(
            color = tint.copy(alpha = 0.82f * fraction),
            cornerRadius = corner,
            style = Stroke(width = 2.dp.toPx())
        )
    }
}

/**
 * Seeds a newly composed card from the event's prior balance, then changes it to the Room value
 * once. The number remains behind GebetaOdometerText's privacy curtain while hidden.
 */
@Composable
internal fun rememberArrivalDisplayBalance(
    account: BankAccount,
    hidden: Boolean,
    pulse: AccountArrivalPulse?,
    motionEnabled: Boolean
): Double {
    val initialPulse = pulse
    val initialBalance = initialPulse?.previousBalance?.takeIf {
        !hidden && it.isFinite() && initialPulse.newBalance == account.balance
    } ?: account.balance
    var displayedBalance by remember(account.id) { mutableDoubleStateOf(initialBalance) }
    var handledUpdateId by remember(account.id) { mutableLongStateOf(Long.MIN_VALUE) }

    LaunchedEffect(account.id, account.balance, hidden, pulse?.updateId, motionEnabled) {
        val currentPulse = pulse
        val previousBalance = currentPulse?.previousBalance
        val targetsCurrentBalance = currentPulse?.newBalance == account.balance
        val priorIsUsable = previousBalance != null && previousBalance.isFinite()

        when {
            currentPulse != null && targetsCurrentBalance && hidden -> {
                // Do not defer an old roll until the user reveals balances again.
                handledUpdateId = currentPulse.updateId
                displayedBalance = account.balance
            }
            currentPulse != null && targetsCurrentBalance && priorIsUsable &&
                currentPulse.updateId != handledUpdateId -> {
                handledUpdateId = currentPulse.updateId
                displayedBalance = previousBalance!!
                if (motionEnabled) withFrameNanos { }
                displayedBalance = account.balance
            }
            else -> displayedBalance = account.balance
        }
    }

    return displayedBalance
}
