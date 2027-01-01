package com.gebetabirr.ethiopia.presentation.screens.propfirm

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.PropFirmRegistry
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.DateUtils
import com.gebetabirr.ethiopia.domain.model.PropFirmAccount
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountStatus
import com.gebetabirr.ethiopia.domain.model.PropFirmEvent
import com.gebetabirr.ethiopia.domain.model.PropFirmPaymentSource
import com.gebetabirr.ethiopia.domain.model.PropFirmPhase
import com.gebetabirr.ethiopia.presentation.components.GebetaCipherBalance
import com.gebetabirr.ethiopia.presentation.components.GebetaHoldToDeleteButton
import com.gebetabirr.ethiopia.presentation.components.GebetaOdometerText
import com.gebetabirr.ethiopia.presentation.components.PrimaryGlowingButton
import com.gebetabirr.ethiopia.presentation.components.pressScaleClickable
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropFirmScreen(
    viewModel: PropFirmViewModel = hiltViewModel(),
    onOpenImport: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showClearDialog by remember { mutableStateOf(false) }
    var showAccessibleClearConfirmation by remember { mutableStateOf(false) }
    var selectedFirmCode by rememberSaveable { mutableStateOf<String?>(null) }

    fun clearImportedPropFirmData() {
        state.certificates.forEach { certificate ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(certificate.uri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        viewModel.clearImportedData()
        selectedFirmCode = null
        showClearDialog = false
        showAccessibleClearConfirmation = false
    }

    fun openAccessibleClearConfirmation() {
        showClearDialog = false
        showAccessibleClearConfirmation = true
    }

    val certificatePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val firmCode = selectedFirmCode
            val displayName = documentDisplayName(context, uri)
            val mimeType = documentMimeType(context, uri, displayName)
            when {
                firmCode == null -> Unit
                mimeType == null -> Toast.makeText(
                    context,
                    R.string.prop_firm_certificate_unsupported,
                    Toast.LENGTH_LONG
                ).show()
                else -> {
                    val permissionSaved = runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }.isSuccess
                    if (permissionSaved) {
                        viewModel.addCertificate(firmCode, uri.toString(), displayName, mimeType)
                        Toast.makeText(
                            context,
                            R.string.prop_firm_certificate_imported,
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            R.string.prop_firm_certificate_permission_error,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }
    // Which dashboard section is open. Remembered across recomposition so a returning user lands
    // where they were rather than at the top of a long page.
    var tab by rememberSaveable { mutableStateOf(PropFirmTab.OVERVIEW) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.prop_firm_title), fontWeight = FontWeight.Bold)
                }
            )
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                !state.consentGranted -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) { item(key = "consent") { ConsentCard(onOpenImport = onOpenImport) } }

                !state.hasData -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    item(key = "empty") {
                        EmptyStateCard(
                            lastImportAt = state.lastImportAt,
                            onOpenImport = onOpenImport
                        )
                    }
                }

                else -> PropFirmDashboardBody(
                    state = state,
                    tab = tab,
                    onTabSelected = { tab = it },
                    onOpenImport = onOpenImport,
                    onSetAmount = { id, amount -> viewModel.setPurchaseAmount(id, amount) },
                    onCleanupUnverified = viewModel::cleanupUnverifiedFinancialRecords,
                    onClear = { showClearDialog = true },
                    onOpenFirm = { selectedFirmCode = it }
                )
            }
        }
    }

    selectedFirmCode?.let { firmCode ->
        ModalBottomSheet(
            onDismissRequest = { selectedFirmCode = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            PropFirmFirmDetailsSheet(
                firmCode = firmCode,
                state = state,
                onImportCertificate = {
                    certificatePicker.launch(arrayOf("application/pdf", "image/*"))
                },
                onOpenCertificate = { certificate ->
                    val viewIntent = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(Uri.parse(certificate.uri), certificate.mimeType)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    try {
                        context.startActivity(
                            Intent.createChooser(
                                viewIntent,
                                context.getString(R.string.prop_firm_certificate_open)
                            )
                        )
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(
                            context,
                            R.string.prop_firm_certificate_open_error,
                            Toast.LENGTH_LONG
                        ).show()
                    } catch (_: SecurityException) {
                        Toast.makeText(
                            context,
                            R.string.prop_firm_certificate_unavailable,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                onRemoveCertificate = { certificate ->
                    val stillAttached = state.certificates.any {
                        it.id != certificate.id && it.uri == certificate.uri
                    }
                    if (!stillAttached) {
                        runCatching {
                            context.contentResolver.releasePersistableUriPermission(
                                Uri.parse(certificate.uri),
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                    }
                    viewModel.removeCertificate(certificate.id)
                }
            )
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.prop_firm_clear_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.prop_firm_clear_confirm))
                    Text(
                        stringResource(R.string.prop_firm_clear_hold_instruction),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = ::openAccessibleClearConfirmation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.prop_firm_clear_confirmation_alternative))
                    }
                }
            },
            confirmButton = {
                GebetaHoldToDeleteButton(
                    label = stringResource(R.string.prop_firm_clear_hold_action),
                    accessibilityDescription = stringResource(
                        R.string.prop_firm_clear_hold_accessibility
                    ),
                    holdInstruction = stringResource(R.string.prop_firm_clear_hold_instruction),
                    accessibilityActionLabel = stringResource(
                        R.string.prop_firm_clear_confirmation_alternative
                    ),
                    progressStateDescription = { percent ->
                        context.getString(R.string.prop_firm_clear_hold_progress, percent)
                    },
                    onHoldComplete = ::clearImportedPropFirmData,
                    onAccessibleActivate = ::openAccessibleClearConfirmation,
                    modifier = Modifier
                        .widthIn(min = 144.dp, max = 190.dp)
                        .heightIn(min = 48.dp)
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.prop_firm_cancel))
                }
            }
        )
    }

    if (showAccessibleClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showAccessibleClearConfirmation = false },
            title = { Text(stringResource(R.string.prop_firm_clear_title)) },
            text = { Text(stringResource(R.string.prop_firm_clear_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = ::clearImportedPropFirmData,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        stringResource(R.string.prop_firm_clear),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAccessibleClearConfirmation = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.prop_firm_cancel))
                }
            }
        )
    }
}

@Composable
private fun ConsentCard(onOpenImport: () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                stringResource(R.string.prop_firm_consent_heading),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.prop_firm_consent_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.prop_firm_how_handled),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Bullet(stringResource(R.string.prop_firm_bullet_local))
            Bullet(stringResource(R.string.prop_firm_bullet_deleted))
            Bullet(stringResource(R.string.prop_firm_bullet_only_mail))
            Bullet(stringResource(R.string.prop_firm_bullet_clear))
            Spacer(Modifier.height(14.dp))
            PrimaryGlowingButton(onClick = onOpenImport, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.prop_firm_review_opt_in))
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.padding(bottom = 4.dp)) {
        Text(
            "•",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyStateCard(lastImportAt: Long, onOpenImport: () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
    ) {
        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.AccountBalance,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.prop_firm_no_mail_title), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.prop_firm_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            PrimaryGlowingButton(onClick = onOpenImport) { Text(stringResource(R.string.prop_firm_import_data)) }
        }
    }
}

@Composable
internal fun PhaseBreakdownCard(state: PropFirmUiState) {
    val summary = state.summary
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.prop_firm_where_stand), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            PhaseBar(stringResource(R.string.prop_firm_phase1), summary.phase1Accounts, summary.totalAccounts, MaterialTheme.colorScheme.primary)
            PhaseBar(stringResource(R.string.prop_firm_phase2), summary.phase2Accounts, summary.totalAccounts, Color(0xFF7E57C2))
            PhaseBar(stringResource(R.string.prop_firm_funded), summary.fundedAccounts, summary.totalAccounts, Color(0xFF2E7D32))
            PhaseBar(stringResource(R.string.prop_firm_breached), summary.breachedAccounts, summary.totalAccounts, MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MiniStat(
                    stringResource(R.string.prop_firm_bought),
                    summary.boughtAccounts.toString(),
                    Icons.Default.ShoppingCart
                )
                MiniStat(
                    stringResource(R.string.prop_firm_active),
                    summary.activeAccounts.toString(),
                    Icons.Default.Timer
                )
                MiniStat(
                    stringResource(R.string.prop_firm_passed),
                    summary.passedAccounts.toString(),
                    Icons.Default.CheckCircle
                )
                MiniOdometerStat(
                    label = stringResource(R.string.prop_firm_payouts),
                    amount = summary.payoutsUsd,
                    isHidden = state.balancesHidden,
                    icon = Icons.Default.Paid,
                    staggerIndex = 3
                )
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun MiniOdometerStat(
    label: String,
    amount: Double,
    isHidden: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    staggerIndex: Int = 0
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        GebetaCipherBalance(
            formattedValue = amount.takeIf { it > 0.0 }?.let { usd(it) } ?: "—",
            isHidden = isHidden,
            hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            staggerIndex = staggerIndex,
            hapticOnLock = false
        )
    }
}

@Composable
private fun PhaseBar(label: String, count: Int, total: Int, color: Color) {
    val fraction = if (total == 0) 0f else count.toFloat() / total
    Column(Modifier.padding(vertical = 3.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                count.toString(),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = color,
            trackColor = color.copy(alpha = 0.16f)
        )
    }
}

@Composable
internal fun SectionTitle(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun PurchaseRow(
    payment: com.gebetabirr.ethiopia.domain.model.PropFirmPayment,
    onSetAmount: (Double?) -> Unit,
    isHidden: Boolean = false,
    staggerIndex: Int = 0
) {
    var showDialog by remember { mutableStateOf(false) }
    LaunchedEffect(isHidden) {
        if (isHidden) showDialog = false
    }
    var amountText by remember(payment.amountUsd) {
        mutableStateOf(payment.amountUsd?.let { formatPlain(it) } ?: "")
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
        modifier = if (isHidden) Modifier else Modifier.pressScaleClickable(
            onClick = { showDialog = true }
        )
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GebetaPropFirmLogo(
                firmCode = payment.firmCode,
                staggerIndex = staggerIndex,
                size = 36.dp
            )
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(PropFirmRegistry.displayNameResId(payment.firmCode)),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    payment.accountRef?.let { stringResource(R.string.prop_firm_account_ref, it) }
                        ?: if (isHidden) stringResource(R.string.prop_firm_bought) else payment.sourceSubject,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                val amount = payment.amountUsd
                if (amount == null) {
                    Text(
                        stringResource(R.string.prop_firm_add_price),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    GebetaOdometerText(
                        formattedValue = usd(amount),
                        isHidden = isHidden,
                        hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        numericValue = amount,
                        staggerIndex = staggerIndex
                    )
                }
                Text(
                    formatDate(payment.occurredAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // Say when the price was read automatically from the attached receipt, so a
                // machine reading is never mistaken for a figure the firm or the user stated.
                if (payment.amountSource == PropFirmPaymentSource.RECEIPT &&
                    payment.amountUsd != null
                ) {
                    Text(
                        stringResource(R.string.prop_firm_amount_from_receipt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showDialog && !isHidden) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.prop_firm_amount_paid_title)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.prop_firm_amount_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text(stringResource(R.string.prop_firm_amount_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetAmount(amountText.toDoubleOrNull())
                    showDialog = false
                }) { Text(stringResource(R.string.prop_firm_save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        amountText = ""
                        onSetAmount(null)
                        showDialog = false
                    }) { Text(stringResource(R.string.prop_firm_clear)) }
                    TextButton(onClick = { showDialog = false }) { Text(stringResource(R.string.prop_firm_cancel)) }
                }
            }
        )
    }
}

@Composable
internal fun PayoutRow(
    payment: com.gebetabirr.ethiopia.domain.model.PropFirmPayment,
    isHidden: Boolean = false,
    staggerIndex: Int = 0
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Color(0xFF2E7D32).copy(alpha = 0.28f))
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GebetaPropFirmLogo(
                firmCode = payment.firmCode,
                staggerIndex = staggerIndex,
                size = 36.dp
            )
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(PropFirmRegistry.displayNameResId(payment.firmCode)),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (isHidden) {
                        stringResource(
                            if (payment.isPendingPayoutReview) {
                                R.string.prop_firm_unconfirmed_payouts
                            } else {
                                R.string.prop_firm_payouts
                            }
                        )
                    } else {
                        payment.sourceSubject
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                val amount = payment.amountUsd
                if ((payment.isPendingPayoutReview || payment.amountUnconfirmed) && amount != null) {
                    Text(
                        if (isHidden) stringResource(R.string.balance_hidden_placeholder)
                        else stringResource(R.string.prop_firm_payout_announced_amount, usd(amount)),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (amount == null) {
                    Text(
                        stringResource(R.string.prop_firm_payout_amount_not_stated),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    GebetaCipherBalance(
                        formattedValue = "+${usd(amount)}",
                        isHidden = isHidden,
                        hiddenPlaceholder = stringResource(R.string.balance_hidden_placeholder),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color(0xFF2E7D32),
                        staggerIndex = staggerIndex,
                        hapticOnLock = false
                    )
                }
                Text(
                    formatDate(payment.occurredAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun MarketingOnlyCard(
    firms: List<String>,
    onFirmClick: (String) -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
        )
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.MarkEmailRead,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.prop_firm_marketing_only_title),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.prop_firm_marketing_only_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            firms.forEach { firmCode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { onFirmClick(firmCode) }
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GebetaPropFirmLogo(firmCode = firmCode, size = 28.dp)
                    Spacer(Modifier.width(9.dp))
                    Text(
                        stringResource(PropFirmRegistry.displayNameResId(firmCode)),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun AdRow(ad: PropFirmEvent, staggerIndex: Int = 0) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GebetaPropFirmLogo(
            firmCode = ad.firmCode,
            staggerIndex = staggerIndex,
            size = 24.dp
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                ad.subject,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                stringResource(PropFirmRegistry.displayNameResId(ad.firmCode)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            formatDate(ad.occurredAt),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun AccountRow(account: PropFirmAccount, staggerIndex: Int = 0) {
    val accountRefPrefix = stringResource(R.string.prop_firm_account_prefix)
    val statusColor = when (account.status) {
        PropFirmAccountStatus.BREACHED -> MaterialTheme.colorScheme.error
        PropFirmAccountStatus.PASSED -> Color(0xFF2E7D32)
        PropFirmAccountStatus.CLOSED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.24f))
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GebetaPropFirmLogo(
                    firmCode = account.firmCode,
                    staggerIndex = staggerIndex,
                    size = 34.dp
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    stringResource(PropFirmRegistry.displayNameResId(account.firmCode)),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    phaseLabel(account.phase),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                buildString {
                    account.accountRef?.let { append(accountRefPrefix).append(it) }
                    account.sizeUsd?.let {
                        if (isNotEmpty()) append(" · ")
                        append(usd(it))
                    }
                    account.program?.let {
                        if (isNotEmpty()) append(" · ")
                        append(it)
                    }
                }.ifEmpty { stringResource(R.string.prop_firm_no_ref) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (account.breachRule != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.prop_firm_breached_rule, account.breachRule),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    R.string.prop_firm_account_meta,
                    statusLabel(account),
                    account.emailCount,
                    stringResource(
                        if (account.emailCount == 1) R.string.prop_firm_email_one
                        else R.string.prop_firm_email_many
                    )
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun phaseLabel(phase: PropFirmPhase): String = when (phase) {
    PropFirmPhase.PHASE_1 -> stringResource(R.string.prop_firm_phase1)
    PropFirmPhase.PHASE_2 -> stringResource(R.string.prop_firm_phase2)
    PropFirmPhase.FUNDED -> stringResource(R.string.prop_firm_funded)
    PropFirmPhase.UNKNOWN -> "—"
}

@Composable
private fun statusLabel(account: PropFirmAccount): String = when (account.status) {
    PropFirmAccountStatus.BREACHED -> stringResource(R.string.prop_firm_status_breached)
    PropFirmAccountStatus.PASSED -> stringResource(R.string.prop_firm_status_passed)
    PropFirmAccountStatus.CLOSED -> stringResource(R.string.prop_firm_status_closed)
    PropFirmAccountStatus.IN_PROGRESS -> stringResource(R.string.prop_firm_status_in_progress)
}

private fun usd(value: Double): String = NumberFormat.getCurrencyInstance(Locale.US)
    .apply { maximumFractionDigits = if (value % 1.0 == 0.0) 0 else 2 }
    .format(value)

private fun signedUsd(value: Double): String =
    (if (value > 0) "+" else if (value < 0) "-" else "") + usd(kotlin.math.abs(value))

private fun formatPlain(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

private fun documentDisplayName(context: Context, uri: Uri): String {
    val providerName = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex >= 0) cursor.getString(nameIndex) else null
        }
    }.getOrNull()
    return providerName?.takeIf(String::isNotBlank)
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf(String::isNotBlank)
        ?: "certificate"
}

private fun documentMimeType(context: Context, uri: Uri, displayName: String): String? {
    val providerMime = runCatching { context.contentResolver.getType(uri) }
        .getOrNull()
        ?.substringBefore(';')
        ?.lowercase(Locale.ROOT)
    if (providerMime == "application/pdf" || providerMime?.startsWith("image/") == true) {
        return providerMime
    }
    return when (displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        else -> null
    }
}

@Composable
private fun formatDate(epochMs: Long): String =
    DateUtils.formatLongDate(epochMs, LocalCalendarSystem.current, LocalCalendarLocale.current)
