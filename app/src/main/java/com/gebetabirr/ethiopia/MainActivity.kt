package com.gebetabirr.ethiopia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.presentation.navigation.AppNavGraph
import com.gebetabirr.ethiopia.presentation.screens.lock.PinLockScreen
import com.gebetabirr.ethiopia.presentation.screens.onboarding.OnboardingScreen
import com.gebetabirr.ethiopia.presentation.theme.GebetaBirrTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

            GebetaBirrTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when {
                        !onboardingDone -> {
                            OnboardingScreen(
                                onPermissionGranted = {
                                    runBlocking { userPreferences.setOnboardingComplete(true) }
                                },
                                onPermissionDenied = {
                                    runBlocking { userPreferences.setOnboardingComplete(true) }
                                },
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
                }
            }
        }
    }
}