package com.hamja.applocker

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.hamja.applocker.data.AppLockSessionManager
import com.hamja.applocker.data.InstalledAppsRepository
import com.hamja.applocker.ui.AppUnlockScreen
import com.hamja.applocker.ui.BiometricHelper
import com.hamja.applocker.ui.theme.HamjaAppLockerTheme

/**
 * Full-screen authentication activity launched by AppLockAccessibilityService
 * without requiring SYSTEM_ALERT_WINDOW.
 */
class LockScreenActivity : FragmentActivity() {

    private var targetPackage by mutableStateOf("")
    private var targetAppLabel by mutableStateOf("Protected App")
    private var biometricAttemptedForPackage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()

        AppLockSessionManager.ensureInitialized(this)
        updateTargetFromIntent(intent)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    navigateHomeAndFinish()
                }
            }
        )

        setContent {
            HamjaAppLockerTheme {
                val biometricEnabled by AppLockSessionManager.isBiometricEnabled.collectAsState()
                val biometricsAvailable = BiometricHelper.canUseBiometrics(this)
                val showBiometrics = biometricsAvailable && biometricEnabled
                val shouldAutoTrigger = showBiometrics && biometricAttemptedForPackage != targetPackage

                AppUnlockScreen(
                    title = targetAppLabel,
                    subtitle = "Enter your PIN or use biometrics to continue",
                    showBiometricButton = showBiometrics,
                    autoTriggerBiometrics = shouldAutoTrigger,
                    onVerifyPin = { pin ->
                        AppLockSessionManager.verifyPin(this, pin)
                    },
                    onTriggerBiometrics = {
                        biometricAttemptedForPackage = targetPackage
                        BiometricHelper.authenticate(
                            activity = this,
                            title = "Unlock $targetAppLabel",
                            subtitle = "Verify your identity to open this app",
                            onSuccess = { completeUnlock() },
                            onErrorOrCancelled = {}
                        )
                    },
                    onUnlocked = { completeUnlock() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateTargetFromIntent(intent)
    }

    private fun updateTargetFromIntent(intent: Intent?) {
        val pkg = intent?.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty()
        if (pkg.isEmpty()) {
            navigateHomeAndFinish()
            return
        }
        targetPackage = pkg
        targetAppLabel = InstalledAppsRepository(this).getAppLabel(pkg)
    }

    private fun completeUnlock() {
        val pkg = targetPackage
        if (pkg.isNotEmpty()) {
            AppLockSessionManager.markUnlocked(pkg)
        }
        finish()
        disableExitTransition()
    }

    private fun navigateHomeAndFinish() {
        AppLockSessionManager.clearUnlocked()
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(homeIntent)
        finish()
        disableExitTransition()
    }

    private fun disableExitTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
    }
}
