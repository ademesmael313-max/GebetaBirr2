package com.gebetabirr.ethiopia

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.gebetabirr.ethiopia.data.local.datastore.AppLockSettings
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.presentation.navigation.AppNavGraph
import com.gebetabirr.ethiopia.presentation.screens.home.HomeLaunchMotion
import com.gebetabirr.ethiopia.presentation.screens.lock.PinLockScreen
import com.gebetabirr.ethiopia.presentation.screens.lock.PinSetupDialog
import com.gebetabirr.ethiopia.presentation.screens.onboarding.OnboardingScreen
import com.gebetabirr.ethiopia.presentation.screens.startup.StartupAnimationScreen
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var userPreferences: UserPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val themeMode by userPreferences.themeMode.collectAsState(initial = "system")
            val onboardingDone by userPreferences.isOnboardingComplete.collectAsState(initial = false)
            val cryptoEnabled by userPreferences.isCryptoEnabled.collectAsState(initial = true)
            val propFirmTrackingEnabled by userPreferences.isPropFirmTrackingEnabled.collectAsState(initial = false)
            val lockSettingsState = produceState<AppLockSettings?>(initialValue = null) {
                userPreferences.appLockSettings.collect { value = it }
            }
            val lockSettings = lockSettingsState.value

            var isUnlocked by remember { mutableStateOf(false) }
            val lockedSettings = lockSettings?.takeIf { it.enabled && !isUnlocked }
            var showStartupAnimation by rememberSaveable { mutableStateOf(true) }
            var playLaunchMotion by rememberSaveable { mutableStateOf(false) }
            var launchMotionStarted by rememberSaveable { mutableStateOf(false) }
            var appInForeground by remember { mutableStateOf(true) }
            val launchMotionName = rememberSaveable {
                mutableStateOf(HomeLaunchMotion.entries.random().name)
            }
            val lifecycleOwner = LocalLifecycleOwner.current

            LaunchedEffect(lockSettings?.enabled) {
                lockSettings?.let { isUnlocked = !it.enabled }
            }

            LaunchedEffect(
                appInForeground,
                showStartupAnimation,
                onboardingDone,
                lockSettings,
                lockedSettings,
                launchMotionStarted
            ) {
                if (
                    appInForeground && !showStartupAnimation && onboardingDone &&
                    lockSettings != null && lockedSettings == null && !launchMotionStarted
                ) {
                    launchMotionName.value = HomeLaunchMotion.entries.random().name
                    launchMotionStarted = true
                    playLaunchMotion = true
                }
            }

            LaunchedEffect(playLaunchMotion) {
                if (playLaunchMotion) {
                    delay(4_500L)
                    playLaunchMotion = false
                }
            }

            DisposableEffect(lifecycleOwner, lockSettings?.enabled) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> appInForeground = true
                        Lifecycle.Event.ON_STOP -> {
                            appInForeground = false
                            launchMotionStarted = false
                            playLaunchMotion = false
                            if (lockSettings?.enabled == true) isUnlocked = false
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            GebetaBirrTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(Modifier.fillMaxSize()) {
                        when {
                            // Do not render the app behind the lock until DataStore has emitted the
                            // persisted setting. This avoids a brief unlocked frame on cold launch.
                            lockSettings == null -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }

                            lockedSettings != null -> {
                                if (!lockedSettings.hasValidPin()) {
                                    PinSetupDialog(
                                        dismissible = false,
                                        recovery = true,
                                        onDismissRequest = {},
                                        onPinSaved = ::saveRecoveryPin
                                    )
                                } else {
                                    PinLockScreen(
                                        savedPin = lockedSettings.pinCode,
                                        onUnlocked = { isUnlocked = true },
                                        onBiometricClick = {
                                            authenticateWithBiometrics { isUnlocked = true }
                                        }
                                    )
                                }
                            }

                            !onboardingDone -> {
                                OnboardingScreen(
                                    onPermissionGranted = { saveOnboardingCompletion() },
                                    onPermissionDenied = { saveOnboardingCompletion() },
                                    onLoadDemo = {
                                        // Demo loading is handled by HomeViewModel
                                    }
                                )
                            }

                            else -> {
                                AppNavGraph(
                                    cryptoEnabled = cryptoEnabled,
                                    propFirmTrackingEnabled = propFirmTrackingEnabled,
                                    launchMotion = HomeLaunchMotion.valueOf(launchMotionName.value),
                                    playLaunchMotion = playLaunchMotion,
                                    animateTotalOnLaunch = launchMotionStarted
                                )
                            }
                        }

                        if (showStartupAnimation) {
                            StartupAnimationScreen(onFinished = {
                                showStartupAnimation = false
                            })
                        }
                    }
                }
            }
        }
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

    private fun saveRecoveryPin(pin: String) {
        lifecycleScope.launch {
            try {
                userPreferences.setPinCodeAndEnableAppLock(pin)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("MainActivity", "Could not save recovery PIN", error)
                Toast.makeText(this@MainActivity, R.string.save_pin_failed, Toast.LENGTH_SHORT).show()
            }
        }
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
}

private fun AppLockSettings.hasValidPin(): Boolean =
    pinCode.length == 4 && pinCode.all { it in '0'..'9' }
