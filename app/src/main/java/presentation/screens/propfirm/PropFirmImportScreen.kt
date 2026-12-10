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
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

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
                title = { Text("Import Gmail data", fontWeight = FontWeight.Bold) },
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
                    ErrorCard("Import cancelled. Nothing new was saved for this attempt.") {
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
                        Text(if (state.hasData) "Choose another export" else "Choose export file")
                    }
                }
            }

            if (state.hasData) {
                item(key = "view") {
                    Button(onClick = onViewDashboard, modifier = Modifier.fillMaxWidth()) {
                        Text("View prop-firm dashboard")
                    }
                }
            }
        }
    }

    if (showWithdrawDialog) {
        AlertDialog(
            onDismissRequest = { showWithdrawDialog = false },
            title = { Text("Withdraw consent?") },
            text = {
                Text(
                    "Turning this off stops future imports and deletes the prop-firm accounts, " +
                        "payments, and events already stored on this phone. Your export file and " +
                        "your Gmail account are untouched."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setConsent(false)
                    consentChecked = false
                    showWithdrawDialog = false
                }) { Text("Withdraw", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showWithdrawDialog = false }) { Text("Keep on") }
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
            Label("Step 1 · Export your Gmail")
            Spacer(Modifier.height(6.dp))
            Text(
                "You said you already exported your Gmail data, so you can use that file. If you " +
                    "need a fresh copy, request one from Google Takeout with only Mail selected, " +
                    "then download the .zip it emails a link to.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "GebetaBirr reads `Takeout/Mail/All mail Including Spam and Trash.mbox` inside the " +
                    "archive. You do not need to unzip it first.",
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
            Label("Step 2 · What gets read")
            Spacer(Modifier.height(6.dp))
            Text(
                "Only transactional prop-firm mail: purchase receipts, account credentials, " +
                    "phase results, rule breaches, and payout notices.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Marketing mail from the same firms is skipped, along with every non-prop-firm " +
                    "message in the archive. Attachments are not opened.",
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
                Label("Step 3 · Your consent")
            }
            Spacer(Modifier.height(10.dp))

            if (granted) {
                Text(
                    "Consent is on. You can pick an export file at any time; importing again only " +
                        "adds mail that is not already stored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onWithdraw) { Text("Withdraw consent") }
            } else {
                Text(
                    "I agree that GebetaBirr may read the prop-firm emails inside the export file " +
                        "I choose, on this device only, to build my prop-firm account tracker.",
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
                        "I understand this data stays on this phone.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onGrant,
                    enabled = consentChecked,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Agree and choose file")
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
                Text("Reading your export…", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(12.dp))
            val scanned = state.progress.messagesScanned
            Text(
                "$scanned messages scanned · ${state.progress.firmMessagesFound} prop-firm messages",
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
                "Large exports take a few minutes. Keep the screen open.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onCancel) { Text("Cancel import") }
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
                    "Import finished",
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
                "Matched ${result?.firmMessagesFound ?: 0} prop-firm messages out of " +
                    "${result?.messagesScanned ?: 0} read.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onViewDashboard) { Text("View dashboard") }
                TextButton(onClick = onDismiss) { Text("Done") }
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
                    "Import problem",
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
            TextButton(onClick = onDismiss) { Text("Dismiss") }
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
