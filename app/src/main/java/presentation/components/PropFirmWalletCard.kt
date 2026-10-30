package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountSummary
import kotlin.math.abs

private val PROP_FIRM_CARD_PALETTE = listOf(
    Color(0xFF173A68),
    Color(0xFF503578),
    Color(0xFF126257),
    Color(0xFF85471E),
    Color(0xFF67364E)
)

@Composable
fun PropFirmWalletCard(
    account: PropFirmAccountSummary,
    swipeOffset: Float,
    isSelected: Boolean,
    hidden: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val brandColor = remember(account.firmCode) {
        PROP_FIRM_CARD_PALETTE[account.firmCode.hashCode().ushr(1) % PROP_FIRM_CARD_PALETTE.size]
    }
    val primaryMetric = account.equity ?: account.balance
    val primaryLabel = if (account.equity != null) {
        R.string.prop_firm_metric_equity
    } else {
        R.string.prop_firm_metric_balance
    }
    val cardShape = RoundedCornerShape(26.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(202.dp)
            .graphicsLayer {
                val pageScale = 1f - abs(swipeOffset) * 0.025f
                scaleX = pageScale
                scaleY = pageScale
                rotationY = -swipeOffset * 5f
            }
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    listOf(brandColor, Color.Black.copy(alpha = 0.42f))
                )
            )
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = Color.White.copy(alpha = if (isSelected) 0.34f else 0.10f),
                shape = cardShape
            )
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 52.dp, y = 62.dp)
                .size(176.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.07f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 26.dp, y = (-66).dp)
                .size(124.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.045f))
        )

        Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.firmName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = account.accountLabel.ifBlank {
                            stringResource(R.string.prop_firm_unknown_account)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1.2f)) {
                    Text(
                        text = stringResource(primaryLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.74f)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (hidden) "••••••" else primaryMetric?.value ?: "—",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(
                    modifier = Modifier.weight(0.8f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = stringResource(R.string.prop_firm_metric_profit_loss),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.74f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (hidden) "••••••" else account.profitLoss?.value ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
