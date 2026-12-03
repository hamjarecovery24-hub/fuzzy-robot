package com.hamja.applocker.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import com.hamja.applocker.LockScreenActivity
import com.hamja.applocker.data.AppLockSessionManager

/**
 * Monitors foreground window transitions using TYPE_WINDOW_STATE_CHANGED
 * without reading window contents or requesting SYSTEM_ALERT_WINDOW.
 */
class AppLockAccessibilityService : AccessibilityService() {

    private var homePackages: Set<String> = emptySet()
    private var imePackages: Set<String> = emptySet()

    override fun onServiceConnected() {
        super.onServiceConnected()
        AppLockSessionManager.ensureInitialized(this)
        homePackages = queryHomePackages()
        imePackages = queryImePackages()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return
        }

        val pkg = event.packageName?.toString()?.trim().orEmpty()
        if (pkg.isEmpty() || pkg == packageName) {
            return
        }

        // Do not reset unlocked state when transient SystemUI shades or keyboards appear.
        if (pkg == SYSTEM_UI_PACKAGE || pkg in imePackages) {
            return
        }

        AppLockSessionManager.ensureInitialized(this)

        val isHome = pkg in homePackages
        val shouldPrompt = AppLockSessionManager.onForegroundPackageChanged(
            packageName = pkg,
            isHomeOrLauncher = isHome,
            nowElapsedMs = SystemClock.elapsedRealtime()
        )

        if (shouldPrompt) {
            launchLockScreen(pkg)
        }
    }

    override fun onInterrupt() {
        // No long-running resources held.
    }

    private fun launchLockScreen(targetPackage: String) {
        val intent = Intent(this, LockScreenActivity::class.java).apply {
            putExtra(LockScreenActivity.EXTRA_TARGET_PACKAGE, targetPackage)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        }
        try {
            startActivity(intent)
        } catch (_: SecurityException) {
            // Blocked by OEM background launch policy; handled gracefully without crashing.
        } catch (_: IllegalStateException) {
            // Service not active or background start rejected by OS.
        }
    }

    private fun queryHomePackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }
        return infos.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun queryImePackages(): Set<String> {
        val imm = getSystemService(InputMethodManager::class.java) ?: return emptySet()
        return imm.enabledInputMethodList.mapNotNull { it.packageName }.toSet()
    }

    companion object {
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"

        fun isServiceEnabled(context: Context): Boolean {
            val expectedComponent = ComponentName(context, AppLockAccessibilityService::class.java)
            val am = context.getSystemService(AccessibilityManager::class.java)
            if (am != null && am.isEnabled) {
                val runningServices = am.getEnabledAccessibilityServiceList(
                    android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
                )
                if (runningServices.any {
                        val svcInfo = it.resolveInfo?.serviceInfo
                        svcInfo != null &&
                            svcInfo.packageName == expectedComponent.packageName &&
                            svcInfo.name == expectedComponent.className
                    }
                ) {
                    return true
                }
            }

            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false

            val flatName = expectedComponent.flattenToString()
            val shortName = expectedComponent.flattenToShortString()
            return enabled.split(':').any {
                it.equals(flatName, ignoreCase = true) ||
                    it.equals(shortName, ignoreCase = true)
            }
        }
    }
}
