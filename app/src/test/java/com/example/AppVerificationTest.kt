package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.model.AppRole
import com.example.data.repository.SeedData
import com.example.security.AppLockVault
import com.example.ui.auth.checkBiometricAvailability
import com.example.ui.viewmodel.MainTab
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.tabsForRole
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppVerificationTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivity_rendersAuthScreenAndSwitchesRoles() {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1200L)
        rule.waitForIdle()

        assertNotNull(rule.activity)
        val vault = AppLockVault(rule.activity)
        assertNotNull(vault.getStatus())
        assertNotNull(checkBiometricAvailability(rule.activity))

        rule.onNodeWithText("CONSTRUCTION MAP").assertIsDisplayed()
        rule.onNodeWithTag("auth_role_contractor").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Continuar con Google como Contratista").assertIsDisplayed()

        rule.onNodeWithTag("auth_role_architect").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Continuar con Google como Arquitecto").performScrollTo().assertIsDisplayed()

        rule.onNodeWithTag("auth_role_client").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Continuar con Google como Cliente").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun clientAndContractorMenusAreStrictlySeparatedAndNoAdminExists() {
        val clientTabs = tabsForRole(AppRole.CLIENTE)
        val contractorTabs = tabsForRole(AppRole.CONTRATISTA)
        val architectTabs = tabsForRole(AppRole.ARQUITECTO)

        assertFalse(clientTabs.contains(MainTab.COTIZAR))
        assertTrue(contractorTabs.contains(MainTab.COTIZAR))
        assertTrue(architectTabs.contains(MainTab.COTIZAR))
        assertFalse(AppRole.entries.any { it.name.contains("ADMIN", ignoreCase = true) })
        assertFalse(MainTab.entries.any { it.name.contains("ADMIN", ignoreCase = true) })

        // Verify seed data loads cleanly with expected Saltillo records
        val state = MainUiState(
            zones = SeedData.saltilloZones,
            contractors = SeedData.contractors,
            projects = SeedData.initialProjects,
            tabulador = SeedData.tabuladorItems
        )
        assertTrue(state.zones.isNotEmpty())
        assertTrue(state.contractors.isNotEmpty())
    }
}
