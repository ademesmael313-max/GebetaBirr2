package com.gebetabirr.ethiopia.presentation.screens.propfirm

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.DatedPropFirmValue
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountSummary
import com.gebetabirr.ethiopia.presentation.components.PageIndicator
import com.gebetabirr.ethiopia.util.DateUtils
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlin.math.abs

private const val GMAIL_READ_ONLY_SCOPE = "https://www.googleapis.com/auth/gmail.readonly"
private const val GOOGLE_ACCESS_SETTINGS_URL = "https://myaccount.google.com/permissions"
private const val GMAIL_AUTH_LOG_TAG = "GmailAuthorization"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropFirmTrackingScreen(
    viewModel: PropFirmTrackingViewModel = hiltViewModel(),
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val pagerState = rememberPagerState(pageCount = { state.accounts.size.coerceAtLeast(1) })
    val selectedAccount = state.accounts.getOrNull(pagerState.currentPage)
    val context = LocalContext.current
    val authorizationClient = remember(context) { Identity.getAuthorizationClient(context) }

    LaunchedEffect(state.accounts.size) {
        if (state.accounts.isNotEmpty() && pagerState.currentPage >= state.accounts.size) {
            pagerState.scrollToPage(state.accounts.lastIndex)
        }
    }
    var showAccessDisclosure by rememberSaveable { mutableStateOf(false) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var isAuthorizing by remember { mutableStateOf(false) }
    var retriedAfterEmptyResult by rememberSaveable { mutableStateOf(false) }

    val request = remember {
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(GMAIL_READ_ONLY_SCOPE)))
            .build()
    }

    fun reportAuthorizationFailure(error: Throwable) {
        isAuthorizing = false
        val diagnostic = (error as? ApiException)?.statusCode?.let { "status=$it" }
            ?: error.javaClass.simpleName
        Log.e(GMAIL_AUTH_LOG_TAG, "Prop-firm Gmail authorization failed ($diagnostic)")
        viewModel.reportAuthorizationError(gmailAuthorizationErrorMessage(context, error))
    }

    fun consumeAuthorizationIntent(data: Intent?) {
        if (data == null) {
            viewModel.reportAuthorizationError(context.getString(R.string.crypto_gmail_auth_failed))
            return
        }
        val accessToken = try {
            authorizationClient.getAuthorizationResultFromIntent(data).accessToken
        } catch (error: Exception) {
            reportAuthorizationFailure(error)
            return
        }
        isAuthorizing = false
        if (accessToken.isNullOrBlank()) {
            viewModel.reportAuthorizationError(context.getString(R.string.crypto_gmail_no_token))
        } else {
            viewModel.syncFromGmail(accessToken)
        }
    }

    fun beginGmailAuthorization(onResolution: (IntentSenderRequest) -> Unit) {
        try {
            authorizationClient.authorize(request)
                .addOnSuccessListener { result ->
                    try {
                        if (result.hasResolution()) {
                            val pendingIntent = result.pendingIntent
                            if (pendingIntent == null) {
                                isAuthorizing = false
                                viewModel.reportAuthorizationError(
                                    context.getString(R.string.crypto_gmail_auth_failed)
                                )
                            } else {
                                onResolution(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                            }
                        } else {
                            isAuthorizing = false
                            val accessToken = result.accessToken
                            if (accessToken.isNullOrBlank()) {
                                viewModel.reportAuthorizationError(
                                    context.getString(R.string.crypto_gmail_no_token)
                                )
                            } else {
                                viewModel.syncFromGmail(accessToken)
                            }
                        }
                    } catch (error: Exception) {
                        reportAuthorizationFailure(error)
                    }
                }
                .addOnFailureListener { error -> reportAuthorizationFailure(error) }
        } catch (error: Exception) {
            reportAuthorizationFailure(error)
        }
    }

    val retryAuthorizationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        isAuthorizing = false
        if (result.data != null) {
            consumeAuthorizationIntent(result.data)
        } else if (result.resultCode == Activity.RESULT_CANCELED) {
            Log.w(GMAIL_AUTH_LOG_TAG, "Prop-firm retry authorization closed (resultCode=${result.resultCode})")
            viewModel.reportAuthorizationError(
                context.getString(R.string.crypto_gmail_auth_cancelled, result.resultCode)
            )
        } else {
            Log.e(GMAIL_AUTH_LOG_TAG, "Prop-firm retry authorization returned no data (resultCode=${result.resultCode})")
            viewModel.reportAuthorizationError(
                context.getString(R.string.crypto_gmail_missing_result, result.resultCode)
            )
        }
    }

    val authorizationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        isAuthorizing = false
        when {
            result.data != null -> consumeAuthorizationIntent(result.data)
            result.resultCode == Activity.RESULT_CANCELED -> {
                Log.w(GMAIL_AUTH_LOG_TAG, "Prop-firm Gmail authorization closed (resultCode=${result.resultCode})")
                viewModel.reportAuthorizationError(
                    context.getString(R.string.crypto_gmail_auth_cancelled, result.resultCode)
                )
            }
            result.resultCode == Activity.RESULT_OK && !retriedAfterEmptyResult -> {
                retriedAfterEmptyResult = true
                isAuthorizing = true
                beginGmailAuthorization { retryAuthorizationLauncher.launch(it) }
            }
            else -> {
                Log.e(GMAIL_AUTH_LOG_TAG, "Prop-firm authorization returned no data (resultCode=${result.resultCode})")
                viewModel.reportAuthorizationError(
                    context.getString(R.string.crypto_gmail_missing_result, result.resultCode)
                )
            }
        }
    }

    fun authorizeAndScan() {
        retriedAfterEmptyResult = false
        isAuthorizing = true
        viewModel.clearSyncMessage()
        beginGmailAuthorization { authorizationLauncher.launch(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.prop_firm_tracking), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    if (state.accounts.isNotEmpty()) {
                        IconButton(onClick = { showClearDialog = true }) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.prop_firm_clear_local)
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                stringResource(R.string.prop_firm_gmail_heading),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.prop_firm_gmail_disclosure),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = { showAccessDisclosure = true },
                    enabled = !state.isSyncing && !isAuthorizing,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (state.isSyncing || isAuthorizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        stringResource(
                            if (state.accounts.isEmpty()) R.string.prop_firm_connect_scan
                            else R.string.prop_firm_scan_again
                        )
                    )
                }
            }

            if (state.emailsScanned != null && state.metricsFound != null && state.accountsFound != null) {
                item {
                    Text(
                        stringResource(
                            R.string.prop_firm_sync_complete,
                            state.accountsFound!!,
                            state.metricsFound!!,
                            state.emailsScanned!!
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            state.errorMessage?.takeIf(String::isNotBlank)?.let { error ->
                item {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            if (state.accounts.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                stringResource(R.string.prop_firm_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.prop_firm_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item(key = "prop-firm-account-carousel") {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        pageSpacing = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        state.accounts.getOrNull(page)?.let { account ->
                            val swipeOffset = (
                                pagerState.currentPage - page + pagerState.currentPageOffsetFraction
                            ).coerceIn(-1f, 1f)
                            PropFirmWalletCard(
                                account = account,
                                swipeOffset = swipeOffset,
                                isSelected = page == pagerState.currentPage
                            )
                        }
                    }
                }
                item(key = "prop-firm-account-page-indicator") {
                    PageIndicator(
                        pageCount = state.accounts.size,
                        currentPage = pagerState.currentPage,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                selectedAccount?.let { account ->
                    item(key = "prop-firm-account-details:${account.firmCode}:${account.accountKey}") {
                        PropFirmAccountDetailsCard(account)
                    }
                }
                item(key = "prop-firm-data-note") {
                    Text(
                        stringResource(R.string.prop_firm_data_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            item {
                TextButton(onClick = { openGoogleAccessSettings(context) }) {
                    Text(stringResource(R.string.crypto_manage_google_access))
                }
            }
        }
    }

    if (showAccessDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessDisclosure = false },
            title = { Text(stringResource(R.string.prop_firm_gmail_consent_title)) },
            text = { Text(stringResource(R.string.prop_firm_gmail_consent_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showAccessDisclosure = false
                    authorizeAndScan()
                }) { Text(stringResource(R.string.crypto_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { showAccessDisclosure = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.prop_firm_clear_local)) },
            text = { Text(stringResource(R.string.prop_firm_clear_local_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearLocalMetrics()
                    showClearDialog = false
                }) { Text(stringResource(R.string.crypto_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

private val PROP_FIRM_CARD_PALETTE = listOf(
    Color(0xFF173A68),
    Color(0xFF503578),
    Color(0xFF126257),
    Color(0xFF85471E),
    Color(0xFF67364E)
)

@Composable
private fun PropFirmWalletCard(
    account: PropFirmAccountSummary,
    swipeOffset: Float,
    isSelected: Boolean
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
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    listOf(brandColor, Color.Black.copy(alpha = 0.42f))
                )
            )
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = Color.White.copy(alpha = if (isSelected) 0.34f else 0.10f),
                shape = RoundedCornerShape(26.dp)
            )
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
                        text = primaryMetric?.value ?: "—",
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
                        text = account.profitLoss?.value ?: "—",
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

@Composable
private fun PropFirmAccountDetailsCard(account: PropFirmAccountSummary) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                account.firmName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                account.accountLabel.ifBlank { stringResource(R.string.prop_firm_unknown_account) },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            MetricRow(R.string.prop_firm_metric_balance, account.balance)
            MetricRow(R.string.prop_firm_metric_equity, account.equity)
            MetricRow(R.string.prop_firm_metric_profit_loss, account.profitLoss)
            MetricRow(R.string.prop_firm_metric_payout, account.payout)
            MetricRow(R.string.prop_firm_metric_stage, account.challengeStage)
            MetricRow(R.string.prop_firm_metric_challenge_progress, account.challengeProgress)
            MetricRow(R.string.prop_firm_metric_profit_target, account.profitTarget)
            MetricRow(R.string.prop_firm_metric_trading_days, account.tradingDays)
            MetricRow(R.string.prop_firm_metric_minimum_trading_days, account.minimumTradingDays)
            MetricRow(R.string.prop_firm_metric_daily_loss_limit, account.dailyLossLimit)
            MetricRow(R.string.prop_firm_metric_overall_loss_limit, account.overallLossLimit)
            MetricRow(R.string.prop_firm_metric_current_drawdown, account.currentDrawdown)
            MetricRow(R.string.prop_firm_metric_remaining_loss_room, account.remainingLossRoom)
        }
    }
}

@Composable
private fun MetricRow(labelResId: Int, metric: DatedPropFirmValue?) {
    if (metric == null) return
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(labelResId),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            Text(
                metric.value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
        }
        Text(
            stringResource(R.string.prop_firm_metric_as_of, DateUtils.formatDateTime(metric.asOfEpochMs)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
    }
}

private fun gmailAuthorizationErrorMessage(context: Context, error: Throwable): String {
    val statusCode = (error as? ApiException)?.statusCode
        ?: return context.getString(R.string.crypto_gmail_auth_failed)
    return when (statusCode) {
        CommonStatusCodes.DEVELOPER_ERROR -> context.getString(R.string.crypto_gmail_setup_required, statusCode)
        CommonStatusCodes.CANCELED, 12501 -> context.getString(R.string.crypto_gmail_auth_cancelled, statusCode)
        CommonStatusCodes.NETWORK_ERROR -> context.getString(R.string.crypto_gmail_network_error)
        CommonStatusCodes.INTERNAL_ERROR -> context.getString(R.string.crypto_gmail_internal_error)
        else -> context.getString(R.string.crypto_gmail_auth_error_code, statusCode)
    }
}

private fun openGoogleAccessSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GOOGLE_ACCESS_SETTINGS_URL)))
    }
}
