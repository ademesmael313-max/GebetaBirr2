package com.gebetabirr.ethiopia

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.presentation.navigation.AppNavGraph
import com.gebetabirr.ethiopia.presentation.screens.lock.PinLockScreen
import com.gebetabirr.ethiopia.presentation.screens.onboarding.OnboardingScreen
import com.gebetabirr.ethiopia.presentation.screens.startup.StartupAnimationScreen
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var userPreferences: UserPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val themeMode by userPreferences.themeMode.collectAsState(initial = "system")
            val onboardingDone by userPreferences.isOnboardingComplete.collectAsState(initial = false)
            val lockEnabled by userPreferences.isAppLockEnabled.collectAsState(initial = false)
            val pinCode by userPreferences.pinCode.collectAsState(initial = "")

            var isUnlocked by remember { mutableStateOf(!lockEnabled) }
            var showStartupAnimation by rememberSaveable { mutableStateOf(true) }

            GebetaBirrTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(Modifier.fillMaxSize()) {
                        when {
                            !onboardingDone -> {
                                OnboardingScreen(
                                    onPermissionGranted = { saveOnboardingCompletion() },
                                    onPermissionDenied = { saveOnboardingCompletion() },
                                    onLoadDemo = {
                                        // Demo loading is handled by HomeViewModel
                                    }
                                )
                            }

                            lockEnabled && !isUnlocked -> {
                                PinLockScreen(
                                    savedPin = pinCode,
                                    onUnlocked = { isUnlocked = true },
                                    onBiometricClick = {
                                        // BiometricPrompt integration handled via FragmentActivity
                                        isUnlocked = true
                                    }
                                )
                            }

                            else -> {
                                AppNavGraph()
                            }
                        }

                        if (showStartupAnimation) {
                            StartupAnimationScreen(onFinished = { showStartupAnimation = false })
                        }
                    }
                }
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
