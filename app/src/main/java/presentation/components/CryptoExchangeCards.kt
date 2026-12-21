package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import java.math.BigDecimal
import kotlin.math.abs
import kotlinx.coroutines.launch

internal data class CryptoAssetSnapshot(
    val asset: String,
    val amount: String,
    val asOfEpochMs: Long
)

/** The collapsed card and expanded exchange detail must format the same snapshot identically. */
internal fun summarizeCryptoBalances(
    balances: List<CryptoBalance>,
    exchange: CryptoExchange
): List<CryptoAssetSnapshot> = balances
    .asSequence()
    .filter { it.exchangeCode.equals(exchange.code, ignoreCase = true) }
    .groupBy { it.asset }
    .mapNotNull { (asset, snapshots) ->
        val total = snapshots
            .mapNotNull { it.amount.toBigDecimalOrNull() }
            .fold(BigDecimal.ZERO) { sum, amount -> sum + amount }
        if (total.signum() <= 0) {
            null
        } else {
            CryptoAssetSnapshot(
                asset = asset,
                amount = total.stripTrailingZeros().toPlainString(),
                asOfEpochMs = snapshots.maxOf { it.asOfEpochMs }
            )
        }
    }
    .sortedBy { it.asset }

/** A swipeable exchange-card carousel, styled to pair with the bank-account cards. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CryptoExchangeCards(
    balances: List<CryptoBalance>,
    hidden: Boolean,
    onExchangeClick: (CryptoExchange) -> Unit,
    modifier: Modifier = Modifier,
    connectedExchanges: Set<CryptoExchange> = emptySet(),
    sharedTransition: SharedCardTransitionContext? = null
) {
    val exchanges = remember { CryptoExchange.entries.sortedBy { it.displayName } }
    val pagerState = rememberPagerState(pageCount = { exchanges.size })
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current.density

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            key = { page -> exchanges.getOrNull(page)?.code ?: page },
            contentPadding = PaddingValues(horizontal = 12.dp),
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            exchanges.getOrNull(page)?.let { exchange ->
                val isCurrentPage = page == pagerState.currentPage
                val pageTransform = Modifier.graphicsLayer {
                    val pageOffset = (
                        pagerState.currentPage - page + pagerState.currentPageOffsetFraction
                    ).coerceIn(-1f, 1f)
                    rotationY = -pageOffset * 6f
                    val pageScale = 1f - abs(pageOffset) * 0.025f
                    scaleX = pageScale
                    scaleY = pageScale
                    cameraDistance = 28f * density
                }
                CryptoExchangePortfolioCard(
                    exchange = exchange,
                    balances = balances,
                    hidden = hidden,
                    connectedExchanges = connectedExchanges,
                    isSelected = isCurrentPage,
                    modifier = pageTransform,
                    sharedTransition = sharedTransition,
                    onClick = {
                        if (isCurrentPage) {
                            onExchangeClick(exchange)
                        } else {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(page)
                                withFrameNanos { }
                                onExchangeClick(exchange)
                            }
                        }
                    }
                )
            }
        }
        PageIndicator(
            pageCount = exchanges.size,
            currentPage = pagerState.currentPage,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CryptoExchangePortfolioCard(
    exchange: CryptoExchange,
    balances: List<CryptoBalance>,
    hidden: Boolean,
    connectedExchanges: Set<CryptoExchange>,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    sharedTransition: SharedCardTransitionContext? = null,
    onClick: () -> Unit
) {
    val assetBalances = remember(balances, exchange) {
        summarizeCryptoBalances(balances, exchange)
    }
    val logoBounce = rememberCardLogoBounce(exchange, isSelected)
    val cardShape = sharedCardShape(transition = sharedTransition, expanded = false)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(202.dp)
            .sharedBoundsTransition(
                transition = sharedTransition,
                key = SharedCardKeys.exchangeCard(
                    exchange.code,
                    sharedTransition?.keyNamespace ?: SharedCardTransitionNamespaces.DEFAULT
                ),
                clipShape = cardShape,
                zIndexInOverlay = 0f
            )
            .clip(cardShape)
            .background(exchangeGradient(exchange))
            .pressScaleClickable(onClick = onClick)
    ) {
        CardSelectionSheen(
            key = exchange,
            isSelected = isSelected,
            modifier = Modifier.matchParentSize()
        )
        Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = exchange.displayName,
                        modifier = Modifier.sharedBoundsTransition(
                            transition = sharedTransition,
                            key = SharedCardKeys.exchangeName(
                                exchange.code,
                                sharedTransition?.keyNamespace ?: SharedCardTransitionNamespaces.DEFAULT
                            )
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.16f))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.crypto_home_portfolio_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                CryptoExchangeLogoBadge(
                    exchange = exchange,
                    modifier = Modifier
                        .size(60.dp)
                        .graphicsLayer {
                            val bounce = logoBounce.value
                            scaleX = bounce
                            scaleY = bounce
                            rotationZ = (1f - bounce) * 5f
                        },
                    logoModifier = Modifier.sharedElementTransition(
                        transition = sharedTransition,
                        key = SharedCardKeys.exchangeLogo(
                            exchange.code,
                            sharedTransition?.keyNamespace ?: SharedCardTransitionNamespaces.DEFAULT
                        )
                    )
                )
            }

            Spacer(Modifier.weight(1f))

            if (assetBalances.isEmpty()) {
                Text(
                    text = if (exchange in connectedExchanges) {
                        stringResource(R.string.crypto_no_nonzero_balances)
                    } else {
                        stringResource(
                            R.string.crypto_home_exchange_connect_hint,
                            exchange.displayName
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                assetBalances.take(2).forEachIndexed { assetIndex, snapshot ->
                    key(snapshot.asset) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = snapshot.asset,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Spacer(Modifier.weight(1f))
                            GebetaOdometerText(
                                formattedValue = snapshot.amount,
                                isHidden = hidden,
                                hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                                modifier = Modifier.sharedBoundsTransition(
                                    transition = sharedTransition,
                                    key = SharedCardKeys.exchangeBalance(
                                        exchange.code,
                                        snapshot.asset,
                                        sharedTransition?.keyNamespace ?: SharedCardTransitionNamespaces.DEFAULT
                                    )
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color.White,
                                numericValue = snapshot.amount.toDoubleOrNull(),
                                staggerIndex = assetIndex
                            )
                        }
                    }
                }
                if (assetBalances.size > 2) {
                    Text(
                        stringResource(R.string.crypto_home_more_assets, assetBalances.size - 2),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                }
                Text(
                    stringResource(R.string.crypto_home_exchange_assets_summary, assetBalances.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun CryptoExchangeLogoBadge(
    exchange: CryptoExchange,
    modifier: Modifier = Modifier,
    logoModifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF111820))
            .border(1.dp, Color.White.copy(alpha = 0.56f), shape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = exchangeLogoRes(exchange)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(4.dp).then(logoModifier)
        )
    }
}

private fun exchangeLogoRes(exchange: CryptoExchange): Int = when (exchange) {
    CryptoExchange.BINANCE -> R.drawable.ic_exchange_binance
    CryptoExchange.COINBASE -> R.drawable.ic_exchange_coinbase
    CryptoExchange.KRAKEN -> R.drawable.ic_exchange_kraken
    CryptoExchange.BYBIT -> R.drawable.ic_exchange_bybit
    CryptoExchange.OKX -> R.drawable.ic_exchange_okx
}

private fun exchangeGradient(exchange: CryptoExchange): Brush {
    val colors = when (exchange) {
        CryptoExchange.BINANCE -> listOf(Color(0xFF665000), Color(0xFF382D12), Color(0xFF171E2C))
        CryptoExchange.COINBASE -> listOf(Color(0xFF185ADB), Color(0xFF123A81), Color(0xFF10253F))
        CryptoExchange.KRAKEN -> listOf(Color(0xFF593CA6), Color(0xFF34275F), Color(0xFF191D39))
        CryptoExchange.BYBIT -> listOf(Color(0xFF604500), Color(0xFF342A16), Color(0xFF1A202B))
        CryptoExchange.OKX -> listOf(Color(0xFF44505E), Color(0xFF2B3038), Color(0xFF171B21))
    }
    return Brush.linearGradient(colors)
}
