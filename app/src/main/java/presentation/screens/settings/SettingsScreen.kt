package com.gebetabirr.ethiopia.presentation.screens.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContactMail
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.presentation.components.GebetaMarkBadge
import com.gebetabirr.ethiopia.presentation.screens.lock.PinSetupDialog
import java.util.Locale

private const val INSTAGRAM_URL = "https://www.instagram.com/adem_44474"
private const val INSTAGRAM_HANDLE = "@adem_44474"
private const val GITHUB_URL = "https://github.com/ademesmael313-max"
private const val GITHUB_HANDLE = "ademesmael313-max"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenCrypto: () -> Unit,
    onManageCryptoConnections: () -> Unit,
    onOpenPropFirmTracker: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var showThemeDialog by remember { mutableStateOf(false) }
    var showLangDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var enableLockAfterPinSetup by remember { mutableStateOf(false) }

    fun requestAppLockChange(enabled: Boolean) {
        if (enabled && !state.pinCode.isValidFourDigitPin()) {
            enableLockAfterPinSetup = true
            showPinSetupDialog = true
        } else {
            viewModel.setAppLockEnabled(enabled)
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let { viewModel.exportCsv(it) }
    }
    var notificationAccessGranted by remember(context) {
        mutableStateOf(
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        )
    }
    val notificationSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        notificationAccessGranted = NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
        viewModel.setNotificationCaptureEnabled(notificationAccessGranted)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAccessGranted = NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)
                if (!notificationAccessGranted) viewModel.setNotificationCaptureEnabled(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestNotificationCaptureChange(enabled: Boolean) {
        if (!enabled) {
            viewModel.setNotificationCaptureEnabled(false)
        } else if (NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)) {
            notificationAccessGranted = true
            viewModel.setNotificationCaptureEnabled(true)
        } else {
            try {
                viewModel.setNotificationCaptureEnabled(true)
                notificationSettingsLauncher.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                viewModel.setNotificationCaptureEnabled(false)
                Toast.makeText(context, R.string.notification_access_unavailable, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings), fontWeight = FontWeight.Bold) },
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
                .padding(padding)
        ) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GebetaMarkBadge(
                            size = 52.dp,
                            cornerRadius = 16.dp
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.greeting_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.appearance)) {
                    SettingsRow(
                        icon = Icons.Default.DarkMode,
                        title = stringResource(R.string.theme),
                        subtitle = when (state.themeMode) {
                            "dark" -> "Dark"
                            "light" -> "Light"
                            else -> "System"
                        },
                        onClick = { showThemeDialog = true }
                    )
                    SettingsRow(
                        icon = Icons.Default.Language,
                        title = stringResource(R.string.language),
                        subtitle = if (state.languageCode == "am") "አማርኛ" else "English",
                        onClick = { showLangDialog = true }
                    )
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.features)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setCryptoEnabled(!state.cryptoEnabled) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.crypto_feature_title),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                stringResource(
                                    if (state.cryptoEnabled) {
                                        R.string.crypto_feature_enabled_desc
                                    } else {
                                        R.string.crypto_feature_disabled_desc
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.cryptoEnabled,
                            onCheckedChange = viewModel::setCryptoEnabled
                        )
                    }
                    if (state.cryptoEnabled) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        SettingsRow(
                            icon = Icons.Default.AccountBalanceWallet,
                            title = stringResource(R.string.crypto_balances),
                            subtitle = stringResource(R.string.crypto_open_desc),
                            onClick = onOpenCrypto
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setPropFirmTrackingEnabled(!state.propFirmTrackingEnabled) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.prop_firm_feature_title),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                stringResource(
                                    if (state.propFirmTrackingEnabled) {
                                        R.string.prop_firm_feature_enabled_desc
                                    } else {
                                        R.string.prop_firm_feature_disabled_desc
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.propFirmTrackingEnabled,
                            onCheckedChange = viewModel::setPropFirmTrackingEnabled
                        )
                    }
                    if (state.propFirmTrackingEnabled) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        SettingsRow(
                            icon = Icons.Default.AccountBalanceWallet,
                            title = stringResource(R.string.prop_firm_tracking),
                            subtitle = stringResource(R.string.prop_firm_open_desc),
                            onClick = onOpenPropFirmTracker
                        )
                    }
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.connections)) {
                    SettingsRow(
                        icon = Icons.Default.VpnKey,
                        title = stringResource(R.string.crypto_api_connections),
                        subtitle = stringResource(R.string.crypto_api_connections_desc),
                        onClick = onManageCryptoConnections
                    )
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.security)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { requestAppLockChange(!state.appLockEnabled) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.app_lock), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.app_lock_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.appLockEnabled,
                            onCheckedChange = { requestAppLockChange(it) }
                        )
                    }
                    SettingsRow(
                        icon = Icons.Default.Lock,
                        title = stringResource(R.string.change_pin),
                        subtitle = stringResource(
                            if (state.pinCode.isValidFourDigitPin()) R.string.pin_is_set else R.string.pin_not_set
                        ),
                        onClick = {
                            enableLockAfterPinSetup = false
                            showPinSetupDialog = true
                        }
                    )
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.data)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                requestNotificationCaptureChange(
                                    !(state.notificationCaptureEnabled && notificationAccessGranted)
                                )
                            }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.notification_capture_title), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.notification_capture_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.notificationCaptureEnabled && notificationAccessGranted,
                            onCheckedChange = { enabled -> requestNotificationCaptureChange(enabled) }
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsRow(
                        icon = Icons.Default.Refresh,
                        title = stringResource(R.string.rescan_sms),
                        subtitle = "${state.accountCount} accounts, ${state.transactionCount} transactions",
                        onClick = { viewModel.rescanInbox() }
                    )
                    SettingsRow(
                        icon = Icons.Default.Download,
                        title = stringResource(R.string.export_csv),
                        subtitle = stringResource(R.string.export_csv_desc),
                        onClick = { csvLauncher.launch("gebeta_birr_export.csv") }
                    )
                    SettingsRow(
                        icon = Icons.Default.Science,
                        title = stringResource(R.string.load_demo),
                        subtitle = stringResource(R.string.load_demo_desc),
                        onClick = { viewModel.loadDemoData() }
                    )
                    SettingsRow(
                        icon = Icons.Default.CleaningServices,
                        title = stringResource(R.string.clear_data),
                        subtitle = stringResource(R.string.clear_data_desc),
                        onClick = { showClearDialog = true }
                    )
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.contact)) {
                    SettingsRow(
                        icon = Icons.Default.ContactMail,
                        title = stringResource(R.string.contact_builder),
                        subtitle = stringResource(R.string.contact_builder_desc),
                        onClick = { showContactDialog = true }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text(stringResource(R.string.theme)) },
            text = {
                Column {
                    listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setThemeMode(value)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.themeMode == value,
                                onClick = {
                                    viewModel.setThemeMode(value)
                                    showThemeDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("OK") }
            }
        )
    }

    if (showLangDialog) {
        AlertDialog(
            onDismissRequest = { showLangDialog = false },
            title = { Text(stringResource(R.string.language)) },
            text = {
                Column {
                    listOf("en" to "English", "am" to "አማርኛ").forEach { (code, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setLanguageCode(code)
                                    setLocale(context, code)
                                    showLangDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.languageCode == code,
                                onClick = {
                                    viewModel.setLanguageCode(code)
                                    setLocale(context, code)
                                    showLangDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLangDialog = false }) { Text("OK") }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.clear_data)) },
            text = { Text(stringResource(R.string.clear_data_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAllData()
                    showClearDialog = false
                }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showContactDialog) {
        AlertDialog(
            onDismissRequest = { showContactDialog = false },
            title = { Text(stringResource(R.string.contact_builder)) },
            text = {
                Column {
                    ContactOptionRow(
                        iconRes = R.drawable.ic_instagram,
                        title = stringResource(R.string.contact_instagram),
                        subtitle = INSTAGRAM_HANDLE,
                        onClick = {
                            showContactDialog = false
                            openUrl(context, INSTAGRAM_URL)
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    ContactOptionRow(
                        iconRes = R.drawable.ic_github,
                        title = stringResource(R.string.contact_github),
                        subtitle = GITHUB_HANDLE,
                        onClick = {
                            showContactDialog = false
                            openUrl(context, GITHUB_URL)
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showContactDialog = false }) { Text("OK") }
            }
        )
    }

    if (showPinSetupDialog) {
        PinSetupDialog(
            dismissible = true,
            onDismissRequest = {
                showPinSetupDialog = false
                enableLockAfterPinSetup = false
            },
            onPinSaved = { pin ->
                if (enableLockAfterPinSetup) {
                    viewModel.setPinCodeAndEnableAppLock(pin)
                } else {
                    viewModel.setPinCode(pin)
                }
                showPinSetupDialog = false
                enableLockAfterPinSetup = false
            }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ContactOptionRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Default.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, context.getString(R.string.contact_no_browser), Toast.LENGTH_SHORT).show()
    }
}

private fun setLocale(context: Context, languageCode: String) {
    val locale = Locale(languageCode)
    Locale.setDefault(locale)
    val config = Configuration(context.resources.configuration)
    config.setLocale(locale)
    context.resources.updateConfiguration(config, context.resources.displayMetrics)
    val activity = context as? Activity
    activity?.recreate()
}

private fun String.isValidFourDigitPin(): Boolean =
    length == 4 && all { it in '0'..'9' }