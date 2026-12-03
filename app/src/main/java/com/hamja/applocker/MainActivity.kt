package com.hamja.applocker

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.hamja.applocker.ui.AppUnlockScreen
import com.hamja.applocker.ui.BiometricHelper
import com.hamja.applocker.ui.MainDashboardScreen
import com.hamja.applocker.ui.MainViewModel
import com.hamja.applocker.ui.PinSetupFlowScreen
import com.hamja.applocker.ui.theme.HamjaAppLockerTheme

class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var isSelfUnlocked by mutableStateOf(false)
    private var isChangingPin by mutableStateOf(false)
    private var returningFromSettings = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            HamjaAppLockerTheme {
                val uiState by viewModel.uiState.collectAsState()
                val biometricsAvailable = BiometricHelper.canUseBiometrics(this)

                when {
                    !uiState.isPinConfigured || isChangingPin -> {
                        PinSetupFlowScreen(
                            isChangingPin = isChangingPin,
                            onCancel = if (isChangingPin) {
                                { isChangingPin = false }
                            } else {
                                null
                            },
                            onPinCreated = { newPin ->
                                if (viewModel.savePin(newPin)) {
                                    isChangingPin = false
                                    isSelfUnlocked = true
                                }
                            }
                        )
                    }

                    !isSelfUnlocked -> {
                        val showBio = biometricsAvailable && uiState.isBiometricEnabled
                        AppUnlockScreen(
                            title = "Hamja App Locker",
                            subtitle = "Authenticate to manage locked apps",
                            showBiometricButton = showBio,
                            autoTriggerBiometrics = showBio,
                            onVerifyPin = { pin -> viewModel.verifyPin(pin) },
                            onTriggerBiometrics = {
                                BiometricHelper.authenticate(
                                    activity = this,
                                    title = "Unlock Hamja App Locker",
                                    subtitle = "Confirm your identity to manage app locks",
                                    onSuccess = { isSelfUnlocked = true },
                                    onErrorOrCancelled = {}
                                )
                            },
                            onUnlocked = { isSelfUnlocked = true }
                        )
                    }

                    else -> {
                        MainDashboardScreen(
                            uiState = uiState,
                            biometricsAvailable = biometricsAvailable,
                            onSearchQueryChanged = viewModel::onSearchQueryChanged,
                            onToggleShowLockedOnly = viewModel::onToggleShowLockedOnly,
                            onToggleAppLocked = viewModel::onToggleAppLocked,
                            onOpenAccessibilitySettings = {
                                returningFromSettings = true
                                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            },
                            onRefreshApps = viewModel::refreshInstalledApps,
                            onToggleBiometric = viewModel::setBiometricEnabled,
                            onRequestChangePin = { isChangingPin = true },
                            loadIcon = viewModel::loadIcon
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAccessibilityStatus()
        returningFromSettings = false
    }

    override fun onStop() {
        super.onStop()
        if (!returningFromSettings && !isChangingConfigurations) {
            isSelfUnlocked = false
        }
    }
}
