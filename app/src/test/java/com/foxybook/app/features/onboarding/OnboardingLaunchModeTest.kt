package com.foxybook.app.features.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingLaunchModeTest {

    @Test
    fun `fresh install opens full onboarding`() {
        val result = resolveOnboardingLaunchMode(
            lastSeenVersionCode = 0,
            currentVersionCode = 11,
            hasExistingPreferences = false
        )
        assertEquals(OnboardingLaunchMode.FULL_ONBOARDING, result)
    }

    @Test
    fun `upgrade from legacy version without seen marker opens whats new`() {
        val result = resolveOnboardingLaunchMode(
            lastSeenVersionCode = 0,
            currentVersionCode = 11,
            hasExistingPreferences = true
        )
        assertEquals(OnboardingLaunchMode.WHATS_NEW, result)
    }

    @Test
    fun `upgrade from older seen version opens whats new`() {
        val result = resolveOnboardingLaunchMode(
            lastSeenVersionCode = 10,
            currentVersionCode = 11,
            hasExistingPreferences = true
        )
        assertEquals(OnboardingLaunchMode.WHATS_NEW, result)
    }

    @Test
    fun `same version launches normally without onboarding`() {
        val result = resolveOnboardingLaunchMode(
            lastSeenVersionCode = 11,
            currentVersionCode = 11,
            hasExistingPreferences = true
        )
        assertEquals(OnboardingLaunchMode.NONE, result)
    }

    @Test
    fun `newer seen version or invalid version code launches normally`() {
        assertEquals(
            OnboardingLaunchMode.NONE,
            resolveOnboardingLaunchMode(lastSeenVersionCode = 12, currentVersionCode = 11, hasExistingPreferences = true)
        )
        assertEquals(
            OnboardingLaunchMode.NONE,
            resolveOnboardingLaunchMode(lastSeenVersionCode = 0, currentVersionCode = 0, hasExistingPreferences = false)
        )
    }
}
