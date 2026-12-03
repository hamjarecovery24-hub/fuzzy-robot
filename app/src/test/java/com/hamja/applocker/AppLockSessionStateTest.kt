package com.hamja.applocker

import com.hamja.applocker.data.AppLockSessionState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockSessionStateTest {

    @Test
    fun lockedApp_promptsOnceAndSkipsWhileUnlockedUntilReturningHome() {
        val state = AppLockSessionState(promptDebounceMs = 750L)
        val locked = setOf("com.example.chat")

        // Initial launch of locked app triggers prompt
        assertTrue(
            state.onForegroundChanged(
                packageName = "com.example.chat",
                lockedPackages = locked,
                isPinConfigured = true,
                isHomeOrLauncher = false,
                nowElapsedMs = 1_000L
            )
        )

        // Rapid duplicate accessibility event within debounce window is suppressed
        assertFalse(
            state.onForegroundChanged(
                packageName = "com.example.chat",
                lockedPackages = locked,
                isPinConfigured = true,
                isHomeOrLauncher = false,
                nowElapsedMs = 1_200L
            )
        )

        // After authentication succeeds, re-entering same app does not re-prompt
        state.markUnlocked("com.example.chat")
        assertFalse(
            state.onForegroundChanged(
                packageName = "com.example.chat",
                lockedPackages = locked,
                isPinConfigured = true,
                isHomeOrLauncher = false,
                nowElapsedMs = 3_000L
            )
        )

        // Navigating to launcher clears unlocked session
        assertFalse(
            state.onForegroundChanged(
                packageName = "com.android.launcher3",
                lockedPackages = locked,
                isPinConfigured = true,
                isHomeOrLauncher = true,
                nowElapsedMs = 4_000L
            )
        )

        // Re-opening locked app after going home prompts again
        assertTrue(
            state.onForegroundChanged(
                packageName = "com.example.chat",
                lockedPackages = locked,
                isPinConfigured = true,
                isHomeOrLauncher = false,
                nowElapsedMs = 5_000L
            )
        )
    }

    @Test
    fun unlockedApp_isClearedWhenSwitchingToAnotherApp() {
        val state = AppLockSessionState(promptDebounceMs = 500L)
        val locked = setOf("com.example.bank")

        state.markUnlocked("com.example.bank")
        assertFalse(
            state.onForegroundChanged(
                packageName = "com.example.browser",
                lockedPackages = locked,
                isPinConfigured = true,
                isHomeOrLauncher = false,
                nowElapsedMs = 2_000L
            )
        )

        assertTrue(
            state.onForegroundChanged(
                packageName = "com.example.bank",
                lockedPackages = locked,
                isPinConfigured = true,
                isHomeOrLauncher = false,
                nowElapsedMs = 3_000L
            )
        )
    }
}
