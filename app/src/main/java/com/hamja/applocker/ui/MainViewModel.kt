package com.hamja.applocker.ui

import android.app.Application
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hamja.applocker.data.AppLockSessionManager
import com.hamja.applocker.data.InstalledApp
import com.hamja.applocker.data.InstalledAppsRepository
import com.hamja.applocker.data.PinCrypto
import com.hamja.applocker.service.AppLockAccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val isLoadingApps: Boolean = true,
    val searchQuery: String = "",
    val showLockedOnly: Boolean = false,
    val apps: List<InstalledApp> = emptyList(),
    val lockedPackages: Set<String> = emptySet(),
    val isPinConfigured: Boolean = false,
    val isBiometricEnabled: Boolean = true,
    val isAccessibilityEnabled: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val appsRepository = InstalledAppsRepository(appContext)

    private val allApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val isLoadingApps = MutableStateFlow(true)
    private val searchQuery = MutableStateFlow("")
    private val showLockedOnly = MutableStateFlow(false)
    private val isAccessibilityEnabled = MutableStateFlow(false)

    init {
        AppLockSessionManager.ensureInitialized(appContext)
        refreshAccessibilityStatus()
        refreshInstalledApps()
    }

    val uiState: StateFlow<MainUiState> = combine(
        isLoadingApps,
        searchQuery,
        showLockedOnly,
        allApps,
        AppLockSessionManager.lockedPackages,
        AppLockSessionManager.isPinConfigured,
        AppLockSessionManager.isBiometricEnabled,
        isAccessibilityEnabled
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val loading = values[0] as Boolean
        val query = values[1] as String
        val lockedOnly = values[2] as Boolean
        @Suppress("UNCHECKED_CAST")
        val apps = values[3] as List<InstalledApp>
        @Suppress("UNCHECKED_CAST")
        val locked = values[4] as Set<String>
        val pinConfigured = values[5] as Boolean
        val biometricEnabled = values[6] as Boolean
        val accessibilityEnabled = values[7] as Boolean

        val trimmed = query.trim()
        val filtered = apps.filter { app ->
            val matchesQuery = trimmed.isEmpty() ||
                app.label.contains(trimmed, ignoreCase = true) ||
                app.packageName.contains(trimmed, ignoreCase = true)
            val matchesLocked = !lockedOnly || app.packageName in locked
            matchesQuery && matchesLocked
        }

        MainUiState(
            isLoadingApps = loading,
            searchQuery = query,
            showLockedOnly = lockedOnly,
            apps = filtered,
            lockedPackages = locked,
            isPinConfigured = pinConfigured,
            isBiometricEnabled = biometricEnabled,
            isAccessibilityEnabled = accessibilityEnabled
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState()
    )

    fun refreshAccessibilityStatus() {
        isAccessibilityEnabled.value = AppLockAccessibilityService.isServiceEnabled(appContext)
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            isLoadingApps.value = true
            allApps.value = appsRepository.loadInstalledApps()
            isLoadingApps.value = false
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onToggleShowLockedOnly() {
        showLockedOnly.value = !showLockedOnly.value
    }

    fun onToggleAppLocked(packageName: String, locked: Boolean) {
        AppLockSessionManager.setPackageLocked(appContext, packageName, locked)
    }

    fun savePin(pin: String): Boolean {
        if (!PinCrypto.isValidPinFormat(pin)) return false
        AppLockSessionManager.savePin(appContext, pin)
        return true
    }

    fun verifyPin(pin: String): Boolean {
        return AppLockSessionManager.verifyPin(appContext, pin)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        AppLockSessionManager.setBiometricEnabled(appContext, enabled)
    }

    suspend fun loadIcon(packageName: String, sizePx: Int): ImageBitmap? {
        return appsRepository.loadAppIcon(packageName, sizePx)
    }
}
