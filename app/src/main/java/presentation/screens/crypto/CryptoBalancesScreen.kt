package com.gebetabirr.ethiopia.presentation.screens.crypto

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.util.DateUtils
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope

private const val GMAIL_READ_ONLY_SCOPE = "https://www.googleapis.com/auth/gmail.readonly"
private const val GOOGLE_ACCESS_SETTINGS_URL = "https://myaccount.google.com/permissions"
private const val GMAIL_AUTH_LOG_TAG = "GmailAuthorization"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CryptoBalancesScreen(
    viewModel: CryptoBalancesViewModel = hiltViewModel(),
    onBack: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val authorizationClient = remember(context) { Identity.getAuthorizationClient(context) }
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
        Log.e(GMAIL_AUTH_LOG_TAG, "Google authorization failed ($diagnostic)")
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
            Log.w(GMAIL_AUTH_LOG_TAG, "Retry authorization closed without intent data (resultCode=${result.resultCode})")
            viewModel.reportAuthorizationError(
                context.getString(R.string.crypto_gmail_auth_cancelled, result.resultCode)
            )
        } else {
            Log.e(GMAIL_AUTH_LOG_TAG, "Retry authorization returned no intent data (resultCode=${result.resultCode})")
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
                Log.w(GMAIL_AUTH_LOG_TAG, "Authorization closed without intent data (resultCode=${result.resultCode})")
                viewModel.reportAuthorizationError(
                    context.getString(R.string.crypto_gmail_auth_cancelled, result.resultCode)
                )
            }
            result.resultCode == Activity.RESULT_OK && !retriedAfterEmptyResult -> {
                // Some account-picker resolutions return RESULT_OK without an intent payload.
                // Re-request authorization once so Google can return the granted access token.
                Log.w(GMAIL_AUTH_LOG_TAG, "Authorization returned RESULT_OK without intent data; retrying once")
                retriedAfterEmptyResult = true
                isAuthorizing = true
                beginGmailAuthorization { retryAuthorizationLauncher.launch(it) }
            }
            else -> {
                Log.e(GMAIL_AUTH_LOG_TAG, "Authorization returned no intent data (resultCode=${result.resultCode})")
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
                title = { Text(stringResource(R.string.crypto_balances), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    if (state.balances.isNotEmpty()) {
                        IconButton(onClick = { showClearDialog = true }) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.crypto_clear_local)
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
                                text = stringResource(R.string.crypto_gmail_heading),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.crypto_gmail_disclosure),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.crypto_email_balance_note),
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
                    Text(stringResource(if (state.balances.isEmpty()) R.string.crypto_connect_and_scan else R.string.crypto_scan_again))
                }
            }

            if (state.emailsScanned != null && state.balancesFound != null) {
                item {
                    val resultText = if (state.balancesFound == 0) {
                        stringResource(R.string.crypto_no_snapshots, state.emailsScanned!!)
                    } else {
                        stringResource(R.string.crypto_sync_complete, state.balancesFound!!, state.emailsScanned!!)
                    }
                    Text(
                        resultText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            state.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                item {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            if (state.balances.isEmpty()) {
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
                                stringResource(R.string.crypto_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.crypto_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                val groups = state.balances.groupBy { it.exchangeCode }
                    .values
                    .sortedBy { group -> group.firstOrNull()?.exchangeName.orEmpty() }
                items(groups) { group ->
                    ExchangeBalanceCard(group)
                }
                item {
                    Text(
                        text = stringResource(R.string.crypto_last_updated_note),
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
            title = { Text(stringResource(R.string.crypto_gmail_consent_title)) },
            text = { Text(stringResource(R.string.crypto_gmail_consent_body)) },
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
            title = { Text(stringResource(R.string.crypto_clear_local)) },
            text = { Text(stringResource(R.string.crypto_clear_local_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearLocalBalances()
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

@Composable
private fun ExchangeBalanceCard(balances: List<CryptoBalance>) {
    val exchangeName = balances.firstOrNull()?.exchangeName.orEmpty()
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(exchangeName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            balances.sortedBy { it.asset }.forEach { balance ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(balance.asset, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        balance.amount,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    stringResource(R.string.crypto_email_as_of, DateUtils.formatDateTime(balance.asOfEpochMs)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun gmailAuthorizationErrorMessage(
    context: android.content.Context,
    error: Throwable
): String {
    val statusCode = (error as? ApiException)?.statusCode
        ?: return context.getString(R.string.crypto_gmail_auth_failed)

    return when (statusCode) {
        CommonStatusCodes.DEVELOPER_ERROR -> context.getString(
            R.string.crypto_gmail_setup_required,
            statusCode
        )
        CommonStatusCodes.CANCELED, 12501 -> context.getString(
            R.string.crypto_gmail_auth_cancelled,
            statusCode
        )
        CommonStatusCodes.NETWORK_ERROR -> context.getString(R.string.crypto_gmail_network_error)
        CommonStatusCodes.INTERNAL_ERROR -> context.getString(R.string.crypto_gmail_internal_error)
        else -> context.getString(R.string.crypto_gmail_auth_error_code, statusCode)
    }
}

private fun openGoogleAccessSettings(context: android.content.Context) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GOOGLE_ACCESS_SETTINGS_URL)))
    }
}
