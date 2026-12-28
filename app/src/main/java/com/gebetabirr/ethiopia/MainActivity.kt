package com.gebetabirr.ethiopia

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.hilt.navigation.compose.hiltViewModel
import com.gebetabirr.ethiopia.data.local.datastore.AppLockSettings
import com.gebetabirr.ethiopia.data.local.datastore.PinVerificationResult
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.presentation.calendar.calendarLocaleForLanguage
import com.gebetabirr.ethiopia.presentation.components.AppLockUiState
import com.gebetabirr.ethiopia.presentation.components.GebetaLocaleContextProvider
import com.gebetabirr.ethiopia.presentation.components.GebetaLocaleTransitionContainer
import com.gebetabirr.ethiopia.presentation.components.GebetaVaultLockScreen
import com.gebetabirr.ethiopia.presentation.navigation.AppNavGraph
import com.gebetabirr.ethiopia.presentation.screens.lock.PinSetupDialog
import com.gebetabirr.ethiopia.presentation.screens.onboarding.OnboardingScreen
import com.gebetabirr.ethiopia.presentation.feedback.TransactionArrivalFeedbackViewModel
import com.gebetabirr.ethiopia.presentation.screens.startup.StartupAnimationScreen
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import com.gebetabirr.ethiopia.presentation.theme.LocalGebetaMotionScheme
import com.gebetabirr.ethiopia.presentation.theme.ThemeTransitionHost
import com.gebetabirr.ethiopia.presentation.widget.shouldDeliverWidgetManualEntry
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val widgetManualEntryRequests = MutableStateFlow(0L)

    @Inject
    lateinit var userPreferences: UserPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { userPreferences.migrateLegacyPinIfNeeded() }
            runCatching { userPreferences.clearRetiredFeaturePreferences() }
        }
        widgetManualEntryRequests.value = savedInstanceState?.getLong(
            STATE_WIDGET_MANUAL_ENTRY_REQUEST_ID,
            0L
        ) ?: 0L
        if (savedInstanceState == null && intent?.action == ACTION_OPEN_MANUAL_ENTRY_FROM_WIDGET) {
            widgetManualEntryRequests.update { it + 1L }
        }

        setContent {
            val arrivalFeedbackViewModel: TransactionArrivalFeedbackViewModel = hiltViewModel()
            val widgetManualEntryRequestId by widgetManualEntryRequests.collectAsState()
            var handledWidgetManualEntryRequestId by rememberSaveable {
                mutableStateOf(0L)
            }
            val themeMode by userPreferences.themeMode.collectAsState(initial = "system")
            val languageCode by userPreferences.languageCode.collectAsState(initial = "en")
            val calendarSystem by userPreferences.calendarSystem.collectAsState(
                initial = CalendarSystem.GREGORIAN
            )
            val calendarLocale = remember(languageCode) {
                calendarLocaleForLanguage(languageCode)
            }
            val onboardingDone by userPreferences.isOnboardingComplete.collectAsState(initial = false)
            val cryptoEnabled by userPreferences.isCryptoEnabled.collectAsState(initial = true)
            val lockSettingsState = produceState<AppLockSettings?>(initialValue = null) {
                userPreferences.appLockSettings.collect { value = it }
            }
            val lockSettings = lockSettingsState.value

            var isUnlocked by remember { mutableStateOf(false) }
            var enteredPin by remember { mutableStateOf("") }
            var appLockUiState by remember {
                mutableStateOf<AppLockUiState>(AppLockUiState.EnteringPin(0))
            }
            var pinVerifierUnavailable by remember { mutableStateOf(false) }
            var pinRecoveryAuthorized by remember { mutableStateOf(false) }
            val lockedSettings = lockSettings?.takeIf { it.enabled && !isUnlocked }
            var showStartupAnimation by rememberSaveable { mutableStateOf(true) }
            val lifecycleOwner = LocalLifecycleOwner.current
            val isBiometricAvailable = remember {
                BiometricManager.from(this@MainActivity).canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
                ) == BiometricManager.BIOMETRIC_SUCCESS
            }

            LaunchedEffect(lockSettings?.enabled) {
                lockSettings?.let { settings ->
                    isUnlocked = !settings.enabled
                    enteredPin = ""
                    if (!settings.enabled) {
                        pinVerifierUnavailable = false
                        pinRecoveryAuthorized = false
                    }
                    appLockUiState = if (settings.enabled && !settings.pinIsSet) {
                        pinVerifierUnavailable = true
                        AppLockUiState.PinVerifierUnavailable
                    } else {
                        AppLockUiState.EnteringPin(0)
                    }
                }
            }

            LaunchedEffect(lockSettings?.enabled, lockSettings?.pinIsSet, isUnlocked) {
                if (lockSettings?.enabled == true && !lockSettings.pinIsSet && !isUnlocked) {
                    pinVerifierUnavailable = true
                    appLockUiState = AppLockUiState.PinVerifierUnavailable
                }
            }

            LaunchedEffect(appLockUiState) {
                if (appLockUiState == AppLockUiState.IncorrectPin) {
                    delay(420)
                    if (appLockUiState == AppLockUiState.IncorrectPin) {
                        enteredPin = ""
                        val remainingMillis = runCatching {
                            userPreferences.pinLockoutStatus().remainingMillis
                        }.getOrDefault(0L)
                        appLockUiState = when {
                            pinVerifierUnavailable -> AppLockUiState.PinVerifierUnavailable
                            remainingMillis > 0L -> AppLockUiState.LockedOut(remainingMillis.ceilSeconds())
                            else -> AppLockUiState.EnteringPin(0)
                        }
                    }
                }
            }

            LaunchedEffect(lockSettings?.enabled, isUnlocked) {
                if (lockSettings?.enabled != true || isUnlocked) return@LaunchedEffect
                while (true) {
                    val remainingMillis = runCatching {
                        userPreferences.pinLockoutStatus().remainingMillis
                    }.getOrDefault(0L)
                    when {
                        remainingMillis > 0L && !pinVerifierUnavailable &&
                            appLockUiState !is AppLockUiState.IncorrectPin &&
                            appLockUiState != AppLockUiState.VerifyingPin -> {
                            appLockUiState = AppLockUiState.LockedOut(remainingMillis.ceilSeconds())
                        }
                        remainingMillis <= 0L && appLockUiState is AppLockUiState.LockedOut -> {
                            appLockUiState = if (pinVerifierUnavailable) {
                                AppLockUiState.PinVerifierUnavailable
                            } else {
                                AppLockUiState.EnteringPin(0)
                            }
                        }
                    }
                    delay(1_000L)
                }
            }

            LaunchedEffect(languageCode) {
                updateActivityLocale(languageCode)
            }

            fun completeUnlock() {
                enteredPin = ""
                pinRecoveryAuthorized = false
                appLockUiState = AppLockUiState.Unlocking
                isUnlocked = true
            }

            fun handlePinDigit(digit: Int) {
                if (appLockUiState !is AppLockUiState.EnteringPin || enteredPin.length >= 4) return
                val nextPin = enteredPin + digit
                if (nextPin.length < 4) {
                    enteredPin = nextPin
                    appLockUiState = AppLockUiState.EnteringPin(nextPin.length)
                    return
                }

                enteredPin = ""
                appLockUiState = AppLockUiState.VerifyingPin
                lifecycleScope.launch {
                    val result = try {
                        withContext(Dispatchers.IO) { userPreferences.verifyPin(nextPin) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        PinVerificationResult.KeyUnavailable
                    }
                    when (result) {
                        PinVerificationResult.Verified -> {
                            pinVerifierUnavailable = false
                            completeUnlock()
                        }
                        PinVerificationResult.Incorrect -> {
                            appLockUiState = AppLockUiState.IncorrectPin
                        }
                        is PinVerificationResult.LockedOut -> {
                            appLockUiState = AppLockUiState.LockedOut(result.remainingMillis.ceilSeconds())
                        }
                        PinVerificationResult.KeyUnavailable -> {
                            pinVerifierUnavailable = true
                            appLockUiState = AppLockUiState.PinVerifierUnavailable
                        }
                    }
                }
            }

            fun handlePinBackspace() {
                if (appLockUiState !is AppLockUiState.EnteringPin || enteredPin.isEmpty()) return
                val shortenedPin = enteredPin.dropLast(1)
                enteredPin = shortenedPin
                appLockUiState = AppLockUiState.EnteringPin(shortenedPin.length)
            }

            DisposableEffect(lifecycleOwner, lockSettings?.enabled) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP && lockSettings?.enabled == true) {
                        isUnlocked = false
                        pinRecoveryAuthorized = false
                        enteredPin = ""
                        appLockUiState = if (pinVerifierUnavailable) {
                            AppLockUiState.PinVerifierUnavailable
                        } else {
                            AppLockUiState.EnteringPin(0)
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val rootContentTarget = when {
                lockSettings == null -> RootContentTarget.LOADING
                pinRecoveryAuthorized -> RootContentTarget.PIN_RECOVERY
                lockedSettings != null -> RootContentTarget.LOCK
                !onboardingDone -> RootContentTarget.ONBOARDING
                else -> RootContentTarget.HOME
            }
            val deliverWidgetManualEntryRequestId = widgetManualEntryRequestId.takeIf { requestId ->
                rootContentTarget == RootContentTarget.HOME &&
                    shouldDeliverWidgetManualEntry(
                        requestId = requestId,
                        lastHandledRequestId = handledWidgetManualEntryRequestId,
                        appLockEnabled = lockSettings?.enabled == true,
                        isUnlocked = isUnlocked,
                        onboardingComplete = onboardingDone
                    )
            } ?: 0L
            LaunchedEffect(rootContentTarget) {
                if (rootContentTarget != RootContentTarget.HOME) {
                    arrivalFeedbackViewModel.setActiveDestination(null, isStarted = false)
                }
            }

            GebetaBirrTheme(themeMode = themeMode) {
                ThemeTransitionHost(themeMode = themeMode) {
                    val motion = LocalGebetaMotionScheme.current
                    GebetaLocaleContextProvider(languageTag = languageCode) {
                        CompositionLocalProvider(
                            LocalCalendarSystem provides calendarSystem,
                            LocalCalendarLocale provides calendarLocale
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background
                            ) {
                                if (showStartupAnimation) {
                                    GebetaLocaleTransitionContainer(
                                        languageTag = languageCode,
                                        modifier = Modifier.fillMaxSize()
                                    ) { _ ->
                                        StartupAnimationScreen(onFinished = {
                                            showStartupAnimation = false
                                        })
                                    }
                                } else {
                                    AnimatedContent(
                                        targetState = rootContentTarget,
                                        modifier = Modifier.fillMaxSize(),
                                        transitionSpec = {
                                            if (
                                                motion.animationsEnabled &&
                                                initialState == RootContentTarget.LOCK &&
                                                targetState in setOf(
                                                    RootContentTarget.ONBOARDING,
                                                    RootContentTarget.HOME
                                                )
                                            ) {
                                                fadeIn(motion.slowEffects()) togetherWith (
                                                    fadeOut(motion.slowEffects()) + scaleOut(
                                                        targetScale = 1.04f,
                                                        animationSpec = motion.defaultSpatial()
                                                    )
                                                )
                                            } else if (motion.animationsEnabled) {
                                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                            } else {
                                                EnterTransition.None togetherWith ExitTransition.None
                                            }
                                        },
                                        contentAlignment = Alignment.Center,
                                        label = "vault-unlock-screen-transition"
                                    ) { target ->
                                        when (target) {
                                            RootContentTarget.LOADING -> LocaleTransitionRoot(languageCode) {
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    CircularProgressIndicator()
                                                }
                                            }

                                            RootContentTarget.PIN_RECOVERY -> LocaleTransitionRoot(languageCode) {
                                                PinSetupDialog(
                                                    dismissible = false,
                                                    recovery = true,
                                                    onDismissRequest = {},
                                                    onPinSaved = { pin ->
                                                        lifecycleScope.launch {
                                                            try {
                                                                withContext(Dispatchers.IO) {
                                                                    userPreferences.setPinAndEnableAppLock(
                                                                        pin,
                                                                        replaceLostKey = true
                                                                    )
                                                                }
                                                                pinVerifierUnavailable = false
                                                                completeUnlock()
                                                            } catch (cancelled: CancellationException) {
                                                                throw cancelled
                                                            } catch (_: Exception) {
                                                                Toast.makeText(
                                                                    this@MainActivity,
                                                                    R.string.save_pin_failed,
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            }
                                                        }
                                                    }
                                                )
                                            }

                                            RootContentTarget.LOCK -> LocaleTransitionRoot(languageCode) {
                                                GebetaVaultLockScreen(
                                                    uiState = appLockUiState,
                                                    onDigitClick = { digit -> handlePinDigit(digit) },
                                                    onBackspaceClick = { handlePinBackspace() },
                                                    onBiometricClick = {
                                                        authenticateWithBiometrics {
                                                            lifecycleScope.launch {
                                                                try {
                                                                    withContext(Dispatchers.IO) {
                                                                        userPreferences.recordBiometricUnlock()
                                                                    }
                                                                } catch (cancelled: CancellationException) {
                                                                    throw cancelled
                                                                } catch (_: Exception) {
                                                                    // Biometric success remains an unlock even if retry metadata cannot be reset.
                                                                }
                                                                if (pinVerifierUnavailable ||
                                                                    lockSettings?.pinIsSet != true
                                                                ) {
                                                                    pinRecoveryAuthorized = true
                                                                } else {
                                                                    completeUnlock()
                                                                }
                                                            }
                                                        }
                                                    },
                                                    isBiometricAvailable = isBiometricAvailable
                                                )
                                            }

                                            RootContentTarget.ONBOARDING -> LocaleTransitionRoot(languageCode) {
                                                OnboardingScreen(
                                                    onPermissionGranted = { saveOnboardingCompletion() },
                                                    onPermissionDenied = { saveOnboardingCompletion() },
                                                    onLoadDemo = {
                                                        // Demo loading is handled by HomeViewModel
                                                    }
                                                )
                                            }

                                            RootContentTarget.HOME -> AppNavGraph(
                                                cryptoEnabled = cryptoEnabled,
                                                playLaunchMotion = false,
                                                languageTag = languageCode,
                                                arrivalFeedbackViewModel = arrivalFeedbackViewModel,
                                                widgetManualEntryRequestId = deliverWidgetManualEntryRequestId,
                                                onWidgetManualEntryRequestConsumed = { requestId ->
                                                    handledWidgetManualEntryRequestId = maxOf(
                                                        handledWidgetManualEntryRequestId,
                                                        requestId
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_OPEN_MANUAL_ENTRY_FROM_WIDGET) {
            widgetManualEntryRequests.update { it + 1L }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(
            STATE_WIDGET_MANUAL_ENTRY_REQUEST_ID,
            widgetManualEntryRequests.value
        )
    }

    @Suppress("DEPRECATION")
    private fun updateActivityLocale(languageTag: String) {
        val locale = calendarLocaleForLanguage(languageTag)
        Locale.setDefault(locale)
        val configuration = Configuration(resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        resources.updateConfiguration(configuration, resources.displayMetrics)
    }

    private fun authenticateWithBiometrics(onSuccess: () -> Unit) {
        val manager = BiometricManager.from(this)
        val canAuthenticate = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        if (canAuthenticate != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, R.string.biometric_unavailable, Toast.LENGTH_SHORT).show()
            return
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .setTitle(getString(R.string.biometric_prompt_title))
            .setSubtitle(getString(R.string.biometric_prompt_subtitle))
            .setNegativeButtonText(getString(R.string.use_pin))
            .build()
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                    }
                }

                // An unsuccessful scan deliberately leaves the app locked and the prompt available
                // for another attempt. Only onAuthenticationSucceeded can unlock it.
                override fun onAuthenticationFailed() = Unit
            }
        )
        prompt.authenticate(promptInfo)
    }

    private fun saveOnboardingCompletion() {
        lifecycleScope.launch {
            try {
                userPreferences.setOnboardingComplete(true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Keep onboarding visible and avoid crashing if preferences cannot be written.
                Log.e("MainActivity", "Could not save onboarding completion", error)
            }
        }
    }

    companion object {
        const val ACTION_OPEN_MANUAL_ENTRY_FROM_WIDGET =
            "com.gebetabirr.ethiopia.action.OPEN_MANUAL_ENTRY_FROM_WIDGET"
        private const val STATE_WIDGET_MANUAL_ENTRY_REQUEST_ID =
            "widget_manual_entry_request_id"
    }
}

@Composable
private fun LocaleTransitionRoot(
    languageTag: String,
    content: @Composable () -> Unit
) {
    GebetaLocaleTransitionContainer(
        languageTag = languageTag,
        modifier = Modifier.fillMaxSize()
    ) {
        content()
    }
}

private enum class RootContentTarget {
    LOADING,
    PIN_RECOVERY,
    LOCK,
    ONBOARDING,
    HOME
}

private fun Long.ceilSeconds(): Int =
    ((this + 999L) / 1_000L).coerceAtLeast(1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
