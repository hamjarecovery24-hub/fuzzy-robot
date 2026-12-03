package com.hamja.applocker.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates locked package state and temporary per-foreground-session unlocks
 * across the UI, AccessibilityService, and LockScreenActivity.
 */
object AppLockSessionManager {

    @Volatile
    private var initialized = false

    @Volatile
    private var storage: SecureStorage? = null

    private val _lockedPackages = MutableStateFlow<Set<String>>(emptySet())
    val lockedPackages: StateFlow<Set<String>> = _lockedPackages.asStateFlow()

    private val _isPinConfigured = MutableStateFlow(false)
    val isPinConfigured: StateFlow<Boolean> = _isPinConfigured.asStateFlow()

    private val _isBiometricEnabled = MutableStateFlow(true)
    val isBiometricEnabled: StateFlow<Boolean> = _isBiometricEnabled.asStateFlow()

    private val sessionState = AppLockSessionState()

    fun ensureInitialized(context: Context): SecureStorage {
        val existing = storage
        if (initialized && existing != null) return existing

        synchronized(this) {
            val current = storage
            if (initialized && current != null) return current
            val created = SecureStorage(context.applicationContext)
            storage = created
            _lockedPackages.value = created.getLockedPackages()
            _isPinConfigured.value = created.hasPin()
            _isBiometricEnabled.value = created.isBiometricEnabled()
            initialized = true
            return created
        }
    }

    fun setPackageLocked(context: Context, packageName: String, locked: Boolean) {
        val store = ensureInitialized(context)
        val updated = if (locked) {
            _lockedPackages.value + packageName
        } else {
            _lockedPackages.value - packageName
        }
        store.saveLockedPackages(updated)
        _lockedPackages.value = updated
        if (!locked && sessionState.currentUnlockedPackage() == packageName) {
            sessionState.clearUnlocked()
        }
    }

    fun savePin(context: Context, pin: String) {
        val store = ensureInitialized(context)
        store.savePin(pin)
        _isPinConfigured.value = true
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val store = ensureInitialized(context)
        return store.verifyPin(pin)
    }

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        val store = ensureInitialized(context)
        store.setBiometricEnabled(enabled)
        _isBiometricEnabled.value = enabled
    }

    fun onForegroundPackageChanged(
        packageName: String,
        isHomeOrLauncher: Boolean,
        nowElapsedMs: Long
    ): Boolean {
        return sessionState.onForegroundChanged(
            packageName = packageName,
            lockedPackages = _lockedPackages.value,
            isPinConfigured = _isPinConfigured.value,
            isHomeOrLauncher = isHomeOrLauncher,
            nowElapsedMs = nowElapsedMs
        )
    }

    fun markUnlocked(packageName: String) {
        sessionState.markUnlocked(packageName)
    }

    fun clearUnlocked() {
        sessionState.clearUnlocked()
    }
}

/**
 * Pure Kotlin state machine for foreground package transitions and prompt debouncing.
 * Separated from Android Context so it can be verified directly with JVM unit tests.
 */
class AppLockSessionState(
    private val promptDebounceMs: Long = 750L
) {
    private var unlockedPackage: String? = null
    private var lastPromptedPackage: String? = null
    private var lastPromptTimeMs: Long = 0L

    @Synchronized
    fun currentUnlockedPackage(): String? = unlockedPackage

    @Synchronized
    fun markUnlocked(packageName: String) {
        unlockedPackage = packageName
        lastPromptedPackage = null
        lastPromptTimeMs = 0L
    }

    @Synchronized
    fun clearUnlocked() {
        unlockedPackage = null
    }

    /**
     * Returns true if the authentication screen should be shown for [packageName].
     */
    @Synchronized
    fun onForegroundChanged(
        packageName: String,
        lockedPackages: Set<String>,
        isPinConfigured: Boolean,
        isHomeOrLauncher: Boolean,
        nowElapsedMs: Long
    ): Boolean {
        if (isHomeOrLauncher) {
            unlockedPackage = null
            lastPromptedPackage = null
            return false
        }

        if (unlockedPackage != null && unlockedPackage != packageName) {
            unlockedPackage = null
        }

        if (!isPinConfigured || packageName !in lockedPackages) {
            return false
        }

        if (unlockedPackage == packageName) {
            return false
        }

        val isDuplicateBurst = lastPromptedPackage == packageName &&
            (nowElapsedMs - lastPromptTimeMs) in 0L until promptDebounceMs
        if (isDuplicateBurst) {
            return false
        }

        lastPromptedPackage = packageName
        lastPromptTimeMs = nowElapsedMs
        return true
    }
}
