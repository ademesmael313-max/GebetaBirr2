package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.components.GebetaImportProgressRibbon
import com.gebetabirr.ethiopia.presentation.components.PrimaryGlowingButton
import com.gebetabirr.ethiopia.presentation.components.TakeoutImportUiState

private val TakeoutDocumentMimeTypes = arrayOf(
    "application/zip",
    "application/gzip",
    "message/rfc822",
    "*/*"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropFirmImportScreen(
    viewModel: PropFirmViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onViewDashboard: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val importUiState = state.takeoutImportUiState
    var consentChecked by rememberSaveable { mutableStateOf(false) }
    var showWithdrawDialog by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.startImport(it) }
    }
    val launchPicker = { picker.launch(TakeoutDocumentMimeTypes) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.prop_firm_import_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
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
            item(key = "progress-ribbon") {
                GebetaImportProgressRibbon(
                    state = importUiState,
                    onCancel = viewModel::cancelImport,
                    onRetry = launchPicker,
                    onViewDashboard = onViewDashboard,
                    onReimport = launchPicker
                )
            }
            item(key = "optin") {
                OptInCard(
                    granted = state.consentGranted,
                    consentChecked = consentChecked,
                    onCheckedChange = { consentChecked = it },
                    onGrant = {
                        if (consentChecked) {
                            viewModel.setConsent(true)
                            launchPicker()
                        }
                    },
                    onWithdraw = { showWithdrawDialog = true }
                )
            }

            if (state.consentGranted && importUiState is TakeoutImportUiState.Ready) {
                item(key = "pick") {
                    OutlinedButton(
                        onClick = launchPicker,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            Icons.Default.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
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

            if (state.hasData && importUiState !is TakeoutImportUiState.Completed) {
                item(key = "view") {
                    PrimaryGlowingButton(
                        onClick = onViewDashboard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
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
            text = { Text(stringResource(R.string.prop_firm_withdraw_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setConsent(false)
                        consentChecked = false
                        showWithdrawDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        stringResource(R.string.prop_firm_withdraw),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showWithdrawDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text(stringResource(R.string.prop_firm_keep_on)) }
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
    val hapticFeedback = LocalHapticFeedback.current
    val unlockPulse = remember { Animatable(0f) }
    LaunchedEffect(consentChecked) {
        if (consentChecked) {
            unlockPulse.snapTo(0f)
            unlockPulse.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing)
            )
            unlockPulse.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
            )
        } else {
            unlockPulse.snapTo(0f)
        }
    }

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
                OutlinedButton(
                    onClick = onWithdraw,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.prop_firm_withdraw_consent))
                }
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
                    Checkbox(
                        checked = consentChecked,
                        onCheckedChange = { checked ->
                            onCheckedChange(checked)
                            if (checked) {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.prop_firm_consent_stays),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(10.dp))
                val pulse = unlockPulse.value
                val buttonShape = RoundedCornerShape(16.dp)
                PrimaryGlowingButton(
                    onClick = onGrant,
                    enabled = consentChecked,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .shadow(
                            elevation = ((if (consentChecked) 2f else 0f) + pulse * 6f).dp,
                            shape = buttonShape
                        )
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(
                                alpha = if (consentChecked) 0.24f + pulse * 0.52f else 0.12f
                            ),
                            shape = buttonShape
                        )
                ) {
                    Icon(
                        Icons.Default.CloudUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.prop_firm_agree_choose))
                }
            }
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
