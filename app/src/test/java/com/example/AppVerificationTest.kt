package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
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
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class AppVerificationTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivity_opensSaltilloMapPreviewAndNavigatesToAuth() {
        rule.waitForIdle()
        assertNotNull(rule.activity)

        // Immediate map preview is visible with interactive Saltillo canvas and pins
        rule.onNodeWithText("CONSTRUCTION MAP").assertIsDisplayed()
        rule.onNodeWithText("Especialistas cerca de ti").assertIsDisplayed()
        rule.onNodeWithTag("saltillo_map_canvas").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("saltillo_map_canvas").performTouchInput { swipeLeft() }
        rule.waitForIdle()

        // Navigate to Mi Perfil (AuthScreen when signed out) and switch separated roles
        rule.onNodeWithTag("bottom_tab_mi_perfil").performClick()
        rule.waitForIdle()

        val vault = AppLockVault(rule.activity)
        assertNotNull(vault.getStatus())
        assertNotNull(checkBiometricAvailability(rule.activity))

        rule.onNodeWithTag("auth_role_contractor").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Continuar con Google como Contratista").performScrollTo().assertIsDisplayed()

        rule.onNodeWithTag("auth_role_architect").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Continuar con Google como Arquitecto").performScrollTo().assertIsDisplayed()

        rule.onNodeWithTag("auth_role_client").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Continuar con Google como Cliente").performScrollTo().assertIsDisplayed()

        // Return to interactive map preview
        rule.onNodeWithTag("auth_back_to_map_button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("saltillo_map_canvas").performScrollTo().assertIsDisplayed()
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

        val state = MainUiState(
            zones = SeedData.saltilloZones,
            contractors = SeedData.contractors,
            projects = SeedData.initialProjects,
            tabulador = SeedData.tabuladorItems
        )
        assertTrue(state.zones.isNotEmpty())
        assertTrue(state.contractors.isNotEmpty())
    }

    @Test
    fun notificationsInboxAndMediaComposerWorkWithoutCrashing() {
        rule.waitForIdle()

        // 1) Notifications bell opens real notifications inbox (not simulator first) and closes cleanly
        rule.onNodeWithTag("notifications_bell_button").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Notificaciones").assertIsDisplayed()
        rule.onNodeWithTag("notif_tab_history").assertIsDisplayed()
        rule.onNodeWithTag("notif_tab_simulate").assertIsDisplayed()
        rule.onNodeWithTag("notif_mark_all_read_button").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("notifications_close_button").performClick()
        rule.waitForIdle()

        // 2) Perfiles screen shows Publicaciones / Videos / Reels tabs and opens composer with validation
        rule.onNodeWithTag("bottom_tab_perfiles").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("profile_subtab_0").assertIsDisplayed()
        rule.onNodeWithTag("profile_subtab_1").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("profile_subtab_2").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("upload_reel_button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("composer_publish_button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("composer_error_banner").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("composer_close_button").performClick()
        rule.waitForIdle()

        // 3) Reject temporary blob: URLs permanently
        assertTrue(com.example.data.remote.MediaUploadRepository.isTemporaryBlobUrl("blob:http://localhost/abc"))
        assertFalse(com.example.data.remote.MediaUploadRepository.isTemporaryBlobUrl("https://firebasestorage.googleapis.com/v0/b/x/o/y.mp4"))
    }

    @Test
    fun zonesAndContractorPinsMatchAndMapSelectionUpdatesZone() {
        val zonesById = SeedData.saltilloZones.associateBy { it.id }

        // Every contractor pin must sit strictly on its assigned SaltilloZone coordinate
        SeedData.contractors.forEach { pro ->
            val zone = zonesById[pro.zoneId]
            assertNotNull("Zona faltante para ${pro.businessName}: ${pro.zoneId}", zone)
            assertTrue("Nombre de zona no coincide para ${pro.businessName}", pro.zoneName == zone!!.name)
            assertTrue(
                "Coordenada X desfasada para ${pro.businessName}: ${pro.mapX} != ${zone.mapX}",
                kotlin.math.abs(pro.mapX - zone.mapX) < 0.0001f
            )
            assertTrue(
                "Coordenada Y desfasada para ${pro.businessName}: ${pro.mapY} != ${zone.mapY}",
                kotlin.math.abs(pro.mapY - zone.mapY) < 0.0001f
            )
        }

        // Every seeded project must match exact distance between contractor zone and client zone
        val prosById = SeedData.contractors.associateBy { it.id }
        SeedData.initialProjects.forEach { project ->
            val clientZone = zonesById[project.clientZoneId]
            val pro = prosById[project.contractorId]
            val proZone = pro?.let { zonesById[it.zoneId] }
            assertNotNull(clientZone)
            assertNotNull(proZone)
            assertTrue(project.clientZoneName == clientZone!!.name)
            val raw = kotlin.math.hypot(
                (proZone!!.mapX - clientZone.mapX).toDouble(),
                (proZone.mapY - clientZone.mapY).toDouble()
            ) * 20.0
            val expectedKm = Math.round(raw.coerceIn(1.8, 22.0) * 10.0) / 10.0
            assertTrue(
                "Distancia desfasada en ${project.id}: ${project.distanceKm} != $expectedKm",
                kotlin.math.abs(project.distanceKm - expectedKm) <= 0.1
            )
        }

        // Clicking a zone chip updates the header badge and map route target
        rule.waitForIdle()
        rule.onNodeWithTag("zone_chip_z_centro").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Tu zona: Centro (CP 25000)", substring = true).assertIsDisplayed()

        // Selecting a zone directly on the Saltillo map canvas also updates the header badge
        rule.onNodeWithTag("map_zone_z_alpes").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Tu zona: Alpes (CP 25270)", substring = true).assertIsDisplayed()
    }
}

