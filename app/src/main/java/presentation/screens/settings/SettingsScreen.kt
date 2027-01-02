package com.gebetabirr.ethiopia.presentation.screens.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContactMail
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.backup.BackupAuthenticationException
import com.gebetabirr.ethiopia.data.backup.BackupPreview
import com.gebetabirr.ethiopia.data.backup.BackupRestoreMode
import com.gebetabirr.ethiopia.data.backup.InvalidBackupFileException
import com.gebetabirr.ethiopia.data.backup.UnsupportedBackupVersionException
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.presentation.components.ExportUiState
import com.gebetabirr.ethiopia.presentation.components.GebetaExportStatusButton
import com.gebetabirr.ethiopia.presentation.components.GebetaHoldToDeleteButton
import com.gebetabirr.ethiopia.presentation.components.GebetaLanguageToggle
import com.gebetabirr.ethiopia.presentation.components.GebetaLiquidSwitch
import com.gebetabirr.ethiopia.presentation.components.GebetaMarkBadge
import com.gebetabirr.ethiopia.presentation.components.GebetaWavyLinearProgress
import com.gebetabirr.ethiopia.presentation.components.pressScaleClickable
import com.gebetabirr.ethiopia.presentation.screens.lock.PinSetupDialog
import com.gebetabirr.ethiopia.presentation.theme.LocalGebetaMotionScheme
import com.gebetabirr.ethiopia.presentation.theme.LocalThemeTransitionActions
import com.gebetabirr.ethiopia.presentation.theme.THEME_SWITCH_MORPH_DURATION_MILLIS
import com.gebetabirr.ethiopia.util.ExportFileActions
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val INSTAGRAM_URL = "https://www.instagram.com/adem_44474"
private const val INSTAGRAM_HANDLE = "@adem_44474"
private const val GITHUB_URL = "https://github.com/ademesmael313-max"
private const val GITHUB_HANDLE = "ademesmael313-max"
private const val CSV_EXPORT_MIME_TYPE = "text/csv"
private const val BACKUP_MIME_TYPE = "application/vnd.gebetabirr.backup"

private enum class BackupPasswordAction {
    EXPORT,
    RESTORE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenCrypto: () -> Unit,
    onManageCryptoConnections: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val themeTransitionActions = LocalThemeTransitionActions.current
    var themeSwitchCenterOnScreen by remember { mutableStateOf(Offset.Unspecified) }
    var themeSwitchBoundsOnScreen by remember { mutableStateOf<Rect?>(null) }

    fun selectThemeMode(value: String) {
        val selectWithTransition = themeTransitionActions?.selectThemeMode
        if (selectWithTransition != null) {
            selectWithTransition(
                value,
                themeSwitchCenterOnScreen,
                themeSwitchBoundsOnScreen,
                viewModel::setThemeMode
            )
        } else {
            viewModel.setThemeMode(value)
        }
    }

    var showCalendarDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showAccessibleClearConfirmation by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }

    fun clearAllLocalData() {
        viewModel.clearAllData()
        showClearDialog = false
        showAccessibleClearConfirmation = false
    }

    fun openAccessibleClearConfirmation() {
        showClearDialog = false
        showAccessibleClearConfirmation = true
    }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var enableLockAfterPinSetup by remember { mutableStateOf(false) }

    fun requestAppLockChange(enabled: Boolean) {
        if (enabled && !state.pinIsSet) {
            enableLockAfterPinSetup = true
            showPinSetupDialog = true
        } else {
            viewModel.setAppLockEnabled(enabled)
        }
    }

    val csvExportSuggestedName = stringResource(R.string.csv_export_filename)
    var csvExportState by remember { mutableStateOf<ExportUiState>(ExportUiState.Idle) }
    var csvExportUri by remember { mutableStateOf<Uri?>(null) }
    var csvExportFileName by remember(csvExportSuggestedName) {
        mutableStateOf(csvExportSuggestedName)
    }
    val backupSuggestedName = stringResource(R.string.backup_suggested_filename)
    var backupExportUri by remember { mutableStateOf<Uri?>(null) }
    var backupImportUri by remember { mutableStateOf<Uri?>(null) }
    var backupPasswordAction by remember { mutableStateOf<BackupPasswordAction?>(null) }
    var backupPassword by remember { mutableStateOf("") }
    var backupPasswordConfirmation by remember { mutableStateOf("") }
    var backupPasswordError by remember { mutableStateOf<Int?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    var backupPreview by remember { mutableStateOf<BackupPreview?>(null) }
    var showReplaceRestoreConfirmation by remember { mutableStateOf(false) }
    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(CSV_EXPORT_MIME_TYPE)
    ) { uri ->
        uri?.let { selectedUri ->
            csvExportUri = null
            csvExportState = ExportUiState.Exporting
            viewModel.exportCsv(selectedUri, csvExportSuggestedName) { result ->
                result.fold(
                    onSuccess = { fileName ->
                        csvExportFileName = fileName
                        csvExportUri = selectedUri
                        csvExportState = ExportUiState.Success(
                            csvExportFileName,
                            CSV_EXPORT_MIME_TYPE
                        )
                    },
                    onFailure = { error ->
                        Log.e("SettingsScreen", "Could not export CSV", error)
                        csvExportState = ExportUiState.Error(R.string.export_failed)
                    }
                )
            }
        }
    }
    val backupCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            backupExportUri = uri
            backupImportUri = null
            backupPasswordAction = BackupPasswordAction.EXPORT
            backupPassword = ""
            backupPasswordConfirmation = ""
            backupPasswordError = null
        }
    }
    val backupOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            backupImportUri = uri
            backupExportUri = null
            backupPasswordAction = BackupPasswordAction.RESTORE
            backupPassword = ""
            backupPasswordConfirmation = ""
            backupPasswordError = null
        }
    }

    fun launchBackupCreation() {
        backupCreateLauncher.launch(backupSuggestedName)
    }

    fun launchBackupRestore() {
        backupOpenLauncher.launch(arrayOf("*/*"))
    }

    fun dismissBackupPasswordDialog() {
        backupPasswordAction = null
        backupPassword = ""
        backupPasswordConfirmation = ""
        backupPasswordError = null
        backupExportUri = null
        backupImportUri = null
    }

    fun submitBackupPassword() {
        val action = backupPasswordAction ?: return
        if (backupBusy) return
        if (backupPassword.length < 8 || backupPassword.length > 1024) {
            backupPasswordError = R.string.backup_password_length_error
            return
        }
        if (action == BackupPasswordAction.EXPORT &&
            backupPassword != backupPasswordConfirmation
        ) {
            backupPasswordError = R.string.backup_password_mismatch
            return
        }

        val passwordChars = backupPassword.toCharArray()
        backupPassword = ""
        backupPasswordConfirmation = ""
        backupPasswordError = null
        backupBusy = true
        if (action == BackupPasswordAction.EXPORT) {
            val uri = backupExportUri ?: run {
                backupBusy = false
                passwordChars.fill('\u0000')
                return
            }
            viewModel.exportEncryptedBackup(uri, passwordChars, backupSuggestedName) { result ->
                backupBusy = false
                result.fold(
                    onSuccess = { fileName ->
                        backupPasswordAction = null
                        backupExportUri = null
                        Toast.makeText(
                            context,
                            context.getString(R.string.backup_export_success, fileName),
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    onFailure = { error -> backupPasswordError = backupErrorResource(error) }
                )
            }
        } else {
            val uri = backupImportUri ?: run {
                backupBusy = false
                passwordChars.fill('\u0000')
                return
            }
            viewModel.prepareEncryptedRestore(uri, passwordChars) { result ->
                backupBusy = false
                result.fold(
                    onSuccess = { preview ->
                        backupPasswordAction = null
                        backupImportUri = null
                        backupPreview = preview
                    },
                    onFailure = { error -> backupPasswordError = backupErrorResource(error) }
                )
            }
        }
    }

    fun applyBackupRestore(mode: BackupRestoreMode) {
        if (backupBusy) return
        backupBusy = true
        viewModel.applyPendingRestore(mode) { result ->
            backupBusy = false
            result.fold(
                onSuccess = {
                    backupPreview = null
                    showReplaceRestoreConfirmation = false
                    Toast.makeText(context, R.string.backup_restore_success, Toast.LENGTH_LONG).show()
                },
                onFailure = { error ->
                    Toast.makeText(
                        context,
                        backupErrorResource(error),
                        Toast.LENGTH_LONG
                    ).show()
                }
            )
        }
    }

    fun launchCsvPicker() {
        csvLauncher.launch(csvExportSuggestedName)
    }

    fun openSavedCsv() {
        val success = csvExportState as? ExportUiState.Success ?: return
        val uri = csvExportUri ?: return
        if (!ExportFileActions.open(context, uri, success.mimeType)) {
            Toast.makeText(context, R.string.export_open_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    fun shareSavedCsv() {
        val success = csvExportState as? ExportUiState.Success ?: return
        val uri = csvExportUri ?: return
        val chooserTitle = context.getString(R.string.export_share_chooser_title)
        if (!ExportFileActions.share(context, uri, success.mimeType, chooserTitle)) {
            Toast.makeText(context, R.string.export_share_unavailable, Toast.LENGTH_SHORT).show()
        }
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
    DisposableEffect(lifecycleOwner, context, themeTransitionActions) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                themeTransitionActions?.cancel?.invoke()
            }
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAccessGranted = NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)
                if (!notificationAccessGranted) viewModel.setNotificationCaptureEnabled(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            themeTransitionActions?.cancel?.invoke()
        }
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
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
                .padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "settings-hero") {
                SettingsEntrance(delayMillis = 0L) {
                    SettingsHeroCard(
                        themeSummary = stringResource(
                            when (state.themeMode) {
                                "dark" -> R.string.theme_dark
                                "light" -> R.string.theme_light
                                else -> R.string.theme_system
                            }
                        ),
                        languageSummary = stringResource(
                            if (state.languageCode == "am") {
                                R.string.language_amharic_name
                            } else {
                                R.string.language_english_name
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            item(key = "settings-appearance") {
                SettingsEntrance(delayMillis = 40L) {
                    SettingsSection(title = stringResource(R.string.appearance)) {
                        SettingsThemeRow(
                            title = stringResource(R.string.theme),
                            subtitle = stringResource(
                                when (state.themeMode) {
                                    "dark" -> R.string.theme_dark
                                    "light" -> R.string.theme_light
                                    else -> R.string.theme_system
                                }
                            ),
                            themeMode = state.themeMode,
                            systemIsDark = isSystemInDarkTheme(),
                            onSystemClick = { selectThemeMode("system") },
                            onAppearanceChange = { isDark ->
                                selectThemeMode(if (isDark) "dark" else "light")
                            },
                            onPillBoundsChanged = { bounds ->
                                themeSwitchBoundsOnScreen = bounds
                                themeSwitchCenterOnScreen = bounds.center
                            }
                        )
                        SettingsLanguageSelector(
                            languageTag = state.languageCode,
                            onLanguageSelected = viewModel::setLanguageCode
                        )
                        SettingsRow(
                            icon = Icons.Default.DateRange,
                            title = stringResource(R.string.calendar_system),
                            subtitle = stringResource(
                                if (state.calendarSystem == CalendarSystem.ETHIOPIAN) {
                                    R.string.calendar_ethiopian
                                } else {
                                    R.string.calendar_gregorian
                                }
                            ),
                            onClick = { showCalendarDialog = true }
                        )
                        SettingsToggleRow(
                            icon = Icons.Default.Refresh,
                            title = stringResource(R.string.playful_refresh_title),
                            subtitle = stringResource(
                                if (state.playfulRefreshEnabled) {
                                    R.string.playful_refresh_enabled_desc
                                } else {
                                    R.string.playful_refresh_disabled_desc
                                }
                            ),
                            checked = state.playfulRefreshEnabled,
                            onCheckedChange = viewModel::setPlayfulRefreshEnabled
                        )
                    }
                }
            }

            item(key = "settings-features") {
                SettingsEntrance(delayMillis = 80L) {
                    SettingsSection(title = stringResource(R.string.features)) {
                        SettingsToggleRow(
                            icon = Icons.Default.AccountBalanceWallet,
                            title = stringResource(R.string.crypto_feature_title),
                            subtitle = stringResource(
                                if (state.cryptoEnabled) R.string.crypto_feature_enabled_desc
                                else R.string.crypto_feature_disabled_desc
                            ),
                            checked = state.cryptoEnabled,
                            onCheckedChange = viewModel::setCryptoEnabled
                        )
                        AnimatedVisibility(
                            visible = state.cryptoEnabled,
                            enter = expandVertically(
                                expandFrom = Alignment.Top,
                                animationSpec = tween(240)
                            ) + fadeIn(animationSpec = tween(180)),
                            exit = shrinkVertically(
                                shrinkTowards = Alignment.Top,
                                animationSpec = tween(200)
                            ) + fadeOut(animationSpec = tween(140))
                        ) {
                            Column {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                                SettingsRow(
                                    icon = Icons.Default.AccountBalanceWallet,
                                    title = stringResource(R.string.crypto_balances),
                                    subtitle = stringResource(R.string.crypto_open_desc),
                                    onClick = onOpenCrypto
                                )
                            }
                        }
                    }
                }
            }

            item(key = "settings-connections") {
                SettingsEntrance(delayMillis = 120L) {
                    SettingsSection(title = stringResource(R.string.connections)) {
                        SettingsRow(
                            icon = Icons.Default.VpnKey,
                            title = stringResource(R.string.crypto_api_connections),
                            subtitle = stringResource(R.string.crypto_api_connections_desc),
                            onClick = onManageCryptoConnections
                        )
                    }
                }
            }

            item(key = "settings-security") {
                SettingsEntrance(delayMillis = 160L) {
                    SettingsSection(title = stringResource(R.string.security)) {
                        SettingsToggleRow(
                            icon = Icons.Default.Lock,
                            title = stringResource(R.string.app_lock),
                            subtitle = stringResource(R.string.app_lock_desc),
                            checked = state.appLockEnabled,
                            onCheckedChange = { enabled -> requestAppLockChange(enabled) }
                        )
                        SettingsToggleRow(
                            icon = Icons.Default.AccountBalanceWallet,
                            title = stringResource(R.string.daily_spending_widget_amount_title),
                            subtitle = stringResource(R.string.daily_spending_widget_amount_warning),
                            checked = state.dailySpendingWidgetAmountVisible,
                            onCheckedChange = viewModel::setDailySpendingWidgetAmountVisible
                        )
                        SettingsRow(
                            icon = Icons.Default.Lock,
                            title = stringResource(R.string.change_pin),
                            subtitle = stringResource(
                                if (state.pinIsSet) R.string.pin_is_set
                                else R.string.pin_not_set
                            ),
                            onClick = {
                                enableLockAfterPinSetup = false
                                showPinSetupDialog = true
                            }
                        )
                    }
                }
            }

            item(key = "settings-data") {
                SettingsEntrance(delayMillis = 200L) {
                    SettingsSection(title = stringResource(R.string.data)) {
                        SettingsToggleRow(
                            icon = Icons.Default.Notifications,
                            title = stringResource(R.string.notification_capture_title),
                            subtitle = stringResource(R.string.notification_capture_desc),
                            checked = state.notificationCaptureEnabled && notificationAccessGranted,
                            onCheckedChange = { enabled -> requestNotificationCaptureChange(enabled) }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp))
                        SettingsRow(
                            icon = Icons.Default.Refresh,
                            title = stringResource(R.string.rescan_sms),
                            subtitle = if (state.isRescanningInbox) {
                                stringResource(
                                    R.string.sms_scan_matched_status,
                                    state.smsScanMatchedCount
                                )
                            } else {
                                stringResource(
                                    R.string.settings_sms_scan_summary,
                                    state.accountCount,
                                    state.transactionCount
                                )
                            },
                            onClick = { viewModel.rescanInbox() },
                            progressContent = if (
                                state.isRescanningInbox || state.smsScanProgress != null
                            ) {
                                {
                                    GebetaWavyLinearProgress(
                                        progress = state.smsScanProgress,
                                        isCompleted = !state.isRescanningInbox &&
                                            state.smsScanProgress == 1f,
                                        accessibilityLabel = stringResource(
                                            R.string.sms_scan_progress_accessibility,
                                            state.smsScanMatchedCount
                                        ),
                                        completionDescription = stringResource(
                                            R.string.sms_scan_complete_accessibility,
                                            state.smsScanMatchedCount
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 7.dp)
                                    )
                                }
                            } else {
                                null
                            }
                        )
                        GebetaExportStatusButton(
                            state = csvExportState,
                            exportLabel = stringResource(R.string.export_csv),
                            supportingText = stringResource(R.string.export_csv_desc),
                            onExportClick = ::launchCsvPicker,
                            onOpenClick = ::openSavedCsv,
                            onShareClick = ::shareSavedCsv,
                            onRetryClick = ::launchCsvPicker,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                        SettingsRow(
                            icon = Icons.Default.Lock,
                            title = stringResource(R.string.encrypted_backup_title),
                            subtitle = stringResource(R.string.encrypted_backup_desc),
                            onClick = ::launchBackupCreation
                        )
                        SettingsRow(
                            icon = Icons.Default.Lock,
                            title = stringResource(R.string.restore_backup_title),
                            subtitle = stringResource(R.string.restore_backup_desc),
                            onClick = ::launchBackupRestore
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
            }

            item(key = "settings-contact") {
                SettingsEntrance(delayMillis = 240L) {
                    SettingsSection(title = stringResource(R.string.contact)) {
                        SettingsRow(
                            icon = Icons.Default.ContactMail,
                            title = stringResource(R.string.contact_builder),
                            subtitle = stringResource(R.string.contact_builder_desc),
                            onClick = { showContactDialog = true }
                        )
                    }
                }
            }
        }
    }

    if (backupPasswordAction != null) {
        val action = backupPasswordAction
        AlertDialog(
            onDismissRequest = { if (!backupBusy) dismissBackupPasswordDialog() },
            title = {
                Text(
                    stringResource(
                        if (action == BackupPasswordAction.EXPORT) {
                            R.string.backup_password_title
                        } else {
                            R.string.restore_password_title
                        }
                    )
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    if (action == BackupPasswordAction.EXPORT) {
                        Text(
                            stringResource(R.string.backup_format_description),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            stringResource(R.string.backup_contents_description),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        stringResource(
                            if (action == BackupPasswordAction.EXPORT) {
                                R.string.backup_password_warning
                            } else {
                                R.string.restore_password_help
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = backupPassword,
                        onValueChange = { backupPassword = it.take(1024) },
                        label = { Text(stringResource(R.string.backup_password_label)) },
                        singleLine = true,
                        enabled = !backupBusy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    if (action == BackupPasswordAction.EXPORT) {
                        OutlinedTextField(
                            value = backupPasswordConfirmation,
                            onValueChange = { backupPasswordConfirmation = it.take(1024) },
                            label = { Text(stringResource(R.string.backup_password_confirm_label)) },
                            singleLine = true,
                            enabled = !backupBusy,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                        )
                    }
                    backupPasswordError?.let { errorId ->
                        Text(
                            text = stringResource(errorId),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = ::submitBackupPassword, enabled = !backupBusy) {
                    Text(
                        stringResource(
                            if (action == BackupPasswordAction.EXPORT) {
                                R.string.create_encrypted_backup
                            } else {
                                R.string.preview_backup
                            }
                        )
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = ::dismissBackupPasswordDialog,
                    enabled = !backupBusy
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    backupPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = {
                if (!backupBusy) {
                    backupPreview = null
                    viewModel.cancelPendingRestore()
                }
            },
            title = { Text(stringResource(R.string.backup_preview_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .height(420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    BackupPreviewCount(R.string.backup_preview_schema, preview.schemaVersion)
                    BackupPreviewCount(R.string.backup_preview_accounts, preview.bankAccountCount)
                    BackupPreviewCount(R.string.backup_preview_transactions, preview.transactionCount)
                    BackupPreviewCount(R.string.backup_preview_tags, preview.customTagCount)
                    BackupPreviewCount(R.string.backup_preview_reviews, preview.pendingReviewCount)
                    BackupPreviewCount(R.string.backup_preview_crypto_balances, preview.cryptoBalanceCount)
                    BackupPreviewCount(R.string.backup_preview_crypto_transactions, preview.cryptoTransactionCount)
                    BackupPreviewCount(R.string.backup_preview_prop_accounts, preview.propFirmAccountCount)
                    BackupPreviewCount(R.string.backup_preview_prop_events, preview.propFirmEventCount)
                    BackupPreviewCount(R.string.backup_preview_prop_payments, preview.propFirmPaymentCount)
                    BackupPreviewCount(R.string.backup_preview_prop_certificates, preview.propFirmCertificateCount)
                    Text(
                        stringResource(R.string.backup_certificate_reference_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    BackupPreviewCount(R.string.backup_preview_budgets, preview.budgetTargetCount)
                    Text(
                        stringResource(
                            if (preview.propFirmImportConsentGranted) {
                                R.string.backup_preview_consent_granted
                            } else {
                                R.string.backup_preview_consent_not_granted
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(R.string.backup_merge_explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(R.string.backup_replace_explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { applyBackupRestore(BackupRestoreMode.MERGE) },
                        enabled = !backupBusy
                    ) {
                        Text(stringResource(R.string.backup_merge))
                    }
                    TextButton(
                        onClick = { showReplaceRestoreConfirmation = true },
                        enabled = !backupBusy
                    ) {
                        Text(
                            stringResource(R.string.backup_replace),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (!backupBusy) {
                            backupPreview = null
                            viewModel.cancelPendingRestore()
                        }
                    },
                    enabled = !backupBusy
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showReplaceRestoreConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!backupBusy) showReplaceRestoreConfirmation = false },
            title = { Text(stringResource(R.string.backup_replace_confirm_title)) },
            text = { Text(stringResource(R.string.backup_replace_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = { applyBackupRestore(BackupRestoreMode.REPLACE) },
                    enabled = !backupBusy
                ) {
                    Text(
                        stringResource(R.string.backup_replace),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showReplaceRestoreConfirmation = false },
                    enabled = !backupBusy
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showCalendarDialog) {
        AlertDialog(
            onDismissRequest = { showCalendarDialog = false },
            title = { Text(stringResource(R.string.calendar_system)) },
            text = {
                Column {
                    listOf(
                        CalendarSystem.GREGORIAN to stringResource(R.string.calendar_gregorian),
                        CalendarSystem.ETHIOPIAN to stringResource(R.string.calendar_ethiopian)
                    ).forEach { (calendarSystem, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressScaleClickable(
                                    role = Role.Button,
                                    onClick = {
                                        viewModel.setCalendarSystem(calendarSystem)
                                        showCalendarDialog = false
                                    }
                                )
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.calendarSystem == calendarSystem,
                                onClick = {
                                    viewModel.setCalendarSystem(calendarSystem)
                                    showCalendarDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCalendarDialog = false }) { Text("OK") }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.clear_data)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.clear_data_confirm))
                    Text(
                        stringResource(R.string.clear_data_hold_instruction),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = ::openAccessibleClearConfirmation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.clear_data_confirmation_alternative))
                    }
                }
            },
            confirmButton = {
                GebetaHoldToDeleteButton(
                    label = stringResource(R.string.clear_data_hold_action),
                    accessibilityDescription = stringResource(R.string.clear_data_hold_accessibility),
                    holdInstruction = stringResource(R.string.clear_data_hold_instruction),
                    accessibilityActionLabel = stringResource(
                        R.string.clear_data_confirmation_alternative
                    ),
                    progressStateDescription = { percent ->
                        context.getString(R.string.clear_data_hold_progress, percent)
                    },
                    onHoldComplete = ::clearAllLocalData,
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
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showAccessibleClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showAccessibleClearConfirmation = false },
            title = { Text(stringResource(R.string.clear_data)) },
            text = { Text(stringResource(R.string.clear_data_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = ::clearAllLocalData,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        stringResource(R.string.clear_data),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAccessibleClearConfirmation = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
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
                val onSaved = { saved: Boolean ->
                    if (saved) {
                        showPinSetupDialog = false
                        enableLockAfterPinSetup = false
                    } else {
                        Toast.makeText(context, R.string.save_pin_failed, Toast.LENGTH_SHORT).show()
                    }
                }
                if (enableLockAfterPinSetup) {
                    viewModel.setPinAndEnableAppLock(pin, onSaved)
                } else {
                    viewModel.setPin(pin, onSaved)
                }
            }
        )
    }
}

@Composable
private fun BackupPreviewCount(labelRes: Int, count: Int) {
    Text(
        text = stringResource(labelRes, count),
        style = MaterialTheme.typography.bodyMedium
    )
}

private fun backupErrorResource(error: Throwable): Int = when (error) {
    is BackupAuthenticationException -> R.string.backup_password_or_file_invalid
    is UnsupportedBackupVersionException -> R.string.backup_version_unsupported
    is InvalidBackupFileException -> R.string.backup_file_damaged
    else -> R.string.backup_operation_failed
}

@Composable
private fun SettingsEntrance(
    delayMillis: Long,
    content: @Composable () -> Unit
) {
    var hasEntered by rememberSaveable { mutableStateOf(false) }
    var visible by remember { mutableStateOf(hasEntered) }

    LaunchedEffect(delayMillis) {
        if (!hasEntered) {
            if (delayMillis > 0L) delay(delayMillis)
            visible = true
            hasEntered = true
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(260)) +
            expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(300, easing = FastOutSlowInEasing)
            ) +
            slideInVertically(
                animationSpec = tween(320, easing = FastOutSlowInEasing),
                initialOffsetY = { height -> height / 12 }
            )
    ) {
        content()
    }
}

@Composable
private fun SettingsHeroCard(
    themeSummary: String,
    languageSummary: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val heroEnd = androidx.compose.ui.graphics.lerp(colors.primary, colors.secondary, 0.18f)

    Box(
        modifier = modifier
            .shadow(8.dp, RoundedCornerShape(28.dp))
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(colors.primary, heroEnd)))
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 30.dp, y = (-42).dp)
                .size(142.dp)
                .clip(CircleShape)
                .background(colors.onPrimary.copy(alpha = 0.08f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-56).dp, y = 42.dp)
                .size(90.dp)
                .clip(CircleShape)
                .background(colors.onPrimary.copy(alpha = 0.06f))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.onPrimary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                GebetaMarkBadge(size = 50.dp, cornerRadius = 15.dp)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimary
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.dashboard_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onPrimary.copy(alpha = 0.82f)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    SettingsHeroChip(Icons.Default.DarkMode, themeSummary)
                    SettingsHeroChip(Icons.Default.Language, languageSummary)
                }
            }
        }
    }
}

@Composable
private fun SettingsHeroChip(
    icon: ImageVector,
    label: String
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.13f))
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 5.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(
                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                ),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsIconBadge(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val hapticFeedback = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScaleClickable(onClick = {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            })
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconBadge(icon)
        Spacer(modifier = Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            AnimatedContent(
                targetState = subtitle,
                transitionSpec = {
                    fadeIn(animationSpec = tween(150)) togetherWith
                        fadeOut(animationSpec = tween(110))
                },
                label = "settings-toggle-subtitle"
            ) { currentSubtitle ->
                Text(
                    text = currentSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        GebetaLiquidSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            contentDescription = title
        )
    }
}

@Composable
private fun SettingsLanguageSelector(
    languageTag: String,
    onLanguageSelected: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsIconBadge(Icons.Default.Language)
            Spacer(modifier = Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.language),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(
                        if (languageTag == "am") R.string.language_amharic_name
                        else R.string.language_english_name
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        GebetaLanguageToggle(
            selectedLanguageTag = languageTag,
            onLanguageSelected = onLanguageSelected,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SettingsThemeRow(
    title: String,
    subtitle: String,
    themeMode: String,
    systemIsDark: Boolean,
    onSystemClick: () -> Unit,
    onAppearanceChange: (Boolean) -> Unit,
    onPillBoundsChanged: (Rect) -> Unit
) {
    val normalizedMode = when (themeMode) {
        "light" -> "light"
        "dark" -> "dark"
        else -> "system"
    }
    val resolvedDark = when (normalizedMode) {
        "light" -> false
        "dark" -> true
        else -> systemIsDark
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconBadge(Icons.Default.DarkMode)
        Spacer(modifier = Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        ThemeSystemChoice(
            selected = normalizedMode == "system",
            onClick = onSystemClick
        )
        Spacer(modifier = Modifier.width(6.dp))
        ThemeAppearancePill(
            isDark = resolvedDark,
            onValueChange = onAppearanceChange,
            onBoundsChanged = onPillBoundsChanged
        )
    }
}

@Composable
private fun ThemeSystemChoice(
    selected: Boolean,
    onClick: () -> Unit
) {
    val background = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(background)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 9.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.theme_system),
            style = MaterialTheme.typography.labelSmall,
            color = content,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ThemeAppearancePill(
    isDark: Boolean,
    onValueChange: (Boolean) -> Unit,
    onBoundsChanged: (Rect) -> Unit
) {
    val view = LocalView.current
    val motion = LocalGebetaMotionScheme.current
    val lightLabel = stringResource(R.string.theme_light)
    val darkLabel = stringResource(R.string.theme_dark)
    val appearanceLabel = if (isDark) darkLabel else lightLabel
    val accessibilityLabel = "${stringResource(R.string.theme)} $appearanceLabel"
    val thumbPosition by animateFloatAsState(
        targetValue = if (isDark) 1f else 0f,
        animationSpec = if (motion.animationsEnabled) {
            tween(
                durationMillis = (
                    THEME_SWITCH_MORPH_DURATION_MILLIS * motion.systemAnimatorDurationScale
                ).roundToInt().coerceAtLeast(1),
                easing = FastOutSlowInEasing
            )
        } else {
            snap()
        },
        label = "theme-appearance-pill"
    )

    Box(
        modifier = Modifier
            .width(66.dp)
            .height(36.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .onGloballyPositioned { coordinates ->
                val topLeftInWindow = coordinates.localToWindow(Offset.Zero)
                val bottomRightInWindow = coordinates.localToWindow(
                    Offset(
                        x = coordinates.size.width.toFloat(),
                        y = coordinates.size.height.toFloat()
                    )
                )
                val viewLocationOnScreen = IntArray(2)
                view.getLocationOnScreen(viewLocationOnScreen)
                onBoundsChanged(
                    Rect(
                        left = topLeftInWindow.x + viewLocationOnScreen[0],
                        top = topLeftInWindow.y + viewLocationOnScreen[1],
                        right = bottomRightInWindow.x + viewLocationOnScreen[0],
                        bottom = bottomRightInWindow.y + viewLocationOnScreen[1]
                    )
                )
            }
            .semantics {
                contentDescription = accessibilityLabel
                stateDescription = appearanceLabel
            }
            .toggleable(
                value = isDark,
                role = Role.Switch,
                onValueChange = onValueChange
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = 30.dp * thumbPosition)
                .size(30.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.LightMode,
                    contentDescription = null,
                    tint = if (isDark) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DarkMode,
                    contentDescription = null,
                    tint = if (isDark) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    progressContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressScaleClickable(onClick = onClick, role = Role.Button)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconBadge(icon)
            Spacer(modifier = Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp)
            )
        }
        progressContent?.let { content ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 70.dp, end = 14.dp, bottom = 12.dp)
            ) {
                content()
            }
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
            .pressScaleClickable(onClick = onClick, role = Role.Button)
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
