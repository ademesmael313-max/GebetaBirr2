package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.components.PrimaryGlowingButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropFirmImportScreen(
    viewModel: PropFirmViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onViewDashboard: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var consentChecked by rememberSaveable { mutableStateOf(false) }
    var showWithdrawDialog by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.startImport(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.prop_firm_import_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "step1") { StepOneCard() }
            item(key = "step2") { StepTwoCard() }
            item(key = "optin") {
                OptInCard(
                    granted = state.consentGranted,
                    consentChecked = consentChecked,
                    onCheckedChange = { consentChecked = it },
                    onGrant = {
                        viewModel.setConsent(true)
                        picker.launch(arrayOf("application/zip", "application/gzip", "message/rfc822", "*/*"))
                    },
                    onWithdraw = { showWithdrawDialog = true }
                )
            }

            when (state.importPhase) {
                PropFirmImportPhase.IMPORTING -> item(key = "progress") {
                    ImportProgressCard(state) { viewModel.cancelImport() }
                }

                PropFirmImportPhase.COMPLETED -> item(key = "result") {
                    ImportResultCard(state, onViewDashboard = onViewDashboard) {
                        viewModel.dismissResult()
                    }
                }

                PropFirmImportPhase.FAILED -> item(key = "failed") {
                    ErrorCard(state.errorMessage ?: "The import failed.") {
                        viewModel.dismissResult()
                    }
                }

                PropFirmImportPhase.CANCELLED -> item(key = "cancelled") {
                    ErrorCard(stringResource(R.string.prop_firm_cancelled)) {
                        viewModel.dismissResult()
                    }
                }

                PropFirmImportPhase.IDLE -> Unit
            }

            if (state.consentGranted && state.importPhase != PropFirmImportPhase.IMPORTING) {
                item(key = "pick") {
                    OutlinedButton(
                        onClick = {
                            picker.launch(
                                arrayOf("application/zip", "application/gzip", "message/rfc822", "*/*")
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(
                                if (state.hasData) R.string.prop_firm_choose_another
                                else R.string.prop_firm_choose_file
                            )
                        )
                    }
                }
            }

            if (state.hasData) {
                item(key = "view") {
                    PrimaryGlowingButton(onClick = onViewDashboard, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.prop_firm_open_dashboard))
                    }
                }
            }
        }
    }

    if (showWithdrawDialog) {
        AlertDialog(
            onDismissRequest = { showWithdrawDialog = false },
            title = { Text(stringResource(R.string.prop_firm_withdraw_consent_title)) },
            text = {
                Text(
                    stringResource(R.string.prop_firm_withdraw_body)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setConsent(false)
                    consentChecked = false
                    showWithdrawDialog = false
                }) { Text(stringResource(R.string.prop_firm_withdraw), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showWithdrawDialog = false }) { Text(stringResource(R.string.prop_firm_keep_on)) }
            }
        )
    }
}

@Composable
private fun StepOneCard() {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Label(stringResource(R.string.prop_firm_step1))
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.prop_firm_step1_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.prop_firm_step1_body2),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StepTwoCard() {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Label(stringResource(R.string.prop_firm_step2))
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.prop_firm_step2_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.prop_firm_step2_body2),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OptInCard(
    granted: Boolean,
    consentChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onGrant: () -> Unit,
    onWithdraw: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (granted) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (granted) Icons.Default.CheckCircle else Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Label(stringResource(R.string.prop_firm_step3))
            }
            Spacer(Modifier.height(10.dp))

            if (granted) {
                Text(
                    stringResource(R.string.prop_firm_consent_on),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onWithdraw) { Text(stringResource(R.string.prop_firm_withdraw_consent)) }
            } else {
                Text(
                    stringResource(R.string.prop_firm_consent_agree),
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(checked = consentChecked, onCheckedChange = onCheckedChange)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.prop_firm_consent_stays),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(10.dp))
                PrimaryGlowingButton(
                    onClick = onGrant,
                    enabled = consentChecked,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.prop_firm_agree_choose))
                }
            }
        }
    }
}

@Composable
private fun ImportProgressCard(state: PropFirmUiState, onCancel: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.prop_firm_reading_export), fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(12.dp))
            val scanned = state.progress.messagesScanned
            Text(
                stringResource(
                    R.string.prop_firm_progress_counts,
                    scanned,
                    state.progress.firmMessagesFound
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.prop_firm_keep_screen_open),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onCancel) { Text(stringResource(R.string.prop_firm_cancel_import)) }
        }
    }
}

@Composable
private fun ImportResultCard(
    state: PropFirmUiState,
    onViewDashboard: () -> Unit,
    onDismiss: () -> Unit
) {
    val result = state.lastResult
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.prop_firm_import_finished),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "${result?.newEvents ?: 0} new events · ${result?.newPayments ?: 0} payments · " +
                    "${result?.accountsRebuilt ?: 0} accounts rebuilt",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    R.string.prop_firm_result_matched,
                    result?.firmMessagesFound ?: 0,
                    result?.messagesScanned ?: 0
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryGlowingButton(onClick = onViewDashboard) { Text(stringResource(R.string.prop_firm_view_dashboard)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.prop_firm_done)) }
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String, onDismiss: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.prop_firm_import_problem),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.prop_firm_dismiss)) }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
