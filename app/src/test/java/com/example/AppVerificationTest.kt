package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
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
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class AppVerificationTest {

    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain
        .outerRule(object : ExternalResource() {
            override fun before() {
                com.example.data.local.AppDatabase.closeAndClearForTesting()
                com.example.data.local.AppDatabase.dbNameOverrideForTesting =
                    "cm_test_${java.util.UUID.randomUUID()}.db"
            }

            override fun after() {
                com.example.data.local.AppDatabase.closeAndClearForTesting()
                com.example.data.local.AppDatabase.dbNameOverrideForTesting = null
            }
        })
        .around(rule)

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

    @Test
    fun strictRoleSeparationEnforcedInUiAndHandlers() {
        rule.waitForIdle()

        // 1) CLIENTE on MapHomeScreen: WhatsApp / Solicitar servicio shown; Agendar Visita & Urgencia 2h absent
        rule.onNodeWithTag("whatsapp_contact_button").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("request_service_button").performScrollTo().assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Agendar Visita").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Urgencia 2h").fetchSemanticsNodes().isEmpty())

        // 2) CLIENTE on ProfileReelsScreen: Solicitar servicio shown; Agendar Cita absent
        rule.onNodeWithTag("bottom_tab_perfiles").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("profile_request_service_button").performScrollTo().assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Agendar Cita").fetchSemanticsNodes().isEmpty())

        // 3) CLIENTE on ProjectsVisitsScreen: ONLY "Confirmar pago" and "Calificar" on every card
        rule.onNodeWithTag("bottom_tab_obras").performClick()
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("Cerrar (Cliente)").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Cerrar (Pro)").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Cliente OK ✓").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Pro OK ✓").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Agregar Anexo").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Disputa 48 h").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Llegada GPS").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Iniciar ruta").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Impago en visita").fetchSemanticsNodes().isEmpty())

        rule.onNodeWithTag("obras_list").performScrollToNode(hasTestTag("quote_hash_badge_pr_101"))
        rule.onNodeWithTag("quote_hash_badge_pr_101").assertIsDisplayed()
        rule.onNodeWithTag("obras_list").performScrollToNode(hasTestTag("client_confirm_payment_pr_101"))
        rule.onNodeWithTag("client_confirm_payment_pr_101").assertIsDisplayed()
        rule.onNodeWithTag("client_rate_button_pr_101").assertIsDisplayed()

        // Open "Calificar" modal -> contains antifraud hash, locked rating before payment, and always-enabled "Disputa 48 h"
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[com.example.ui.viewmodel.MainViewModel::class.java]
        rule.onNodeWithTag("client_rate_button_pr_101").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("rate_project_dialog").assertIsDisplayed()
        rule.onNodeWithTag("rating_locked_notice").assertIsDisplayed()
        rule.onNodeWithTag("submit_rating_button").assertIsNotEnabled()
        rule.onNodeWithTag("modal_dispute_48h_button").performScrollTo().assertIsDisplayed().assertIsEnabled()

        // Confirm valid transfer proof (amount > 0) to unlock rating persistence
        rule.runOnUiThread {
            vm.submitTransferProof("pr_101", "content://proof/transfer_ok.jpg", "1250", "REF-7711")
        }
        rule.waitForIdle()
        rule.onNodeWithTag("rate_star_4").performScrollTo().performClick()
        rule.onNodeWithTag("submit_rating_button").performScrollTo().assertIsEnabled().performClick()
        rule.waitForIdle()
        assertTrue(vm.uiState.value.clientRatings["pr_101"]?.stars == 4)

        // Trigger "Disputa 48 h" with required photo evidence -> freezes final close without blank screen
        rule.runOnUiThread {
            val ok = vm.openProjectDisputeWithEvidence(
                projectId = "pr_101",
                selectedTags = listOf("Trabajo incompleto"),
                reasonNote = "Pendiente resane en muro",
                photoUris = listOf("content://evidence/muro_1.jpg")
            )
            assertTrue(ok)
        }
        rule.waitForIdle()
        rule.onNodeWithTag("obras_list").performScrollToNode(hasTestTag("dispute_frozen_banner_pr_101"))
        rule.onNodeWithTag("dispute_frozen_banner_pr_101").assertIsDisplayed()
        assertTrue(vm.uiState.value.projects.first { it.id == "pr_101" }.isCloseFrozenByDispute)

        // Deterministic antifraud hash format check
        val pr101 = vm.uiState.value.projects.first { it.id == "pr_101" }
        val hash = com.example.data.model.computeQuoteIntegrityHash(pr101)
        assertTrue(hash.startsWith("CM-SLW-") && hash.length == 15)

        // 4) Direct ViewModel handler calls are blocked in CLIENTE role (zero trust) and close is frozen
        val initialProjectsCount = vm.uiState.value.projects.size
        val pro = vm.uiState.value.contractors.first()
        val tabItem = vm.uiState.value.tabulador.first()

        rule.runOnUiThread {
            vm.confirmBilateralClose("pr_101", asClient = true)
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("congelado", ignoreCase = true))

        rule.runOnUiThread {
            vm.scheduleVisit(pro, "z_centro", false, com.example.data.model.VisitPaymentMethod.EFECTIVO_AL_LLEGAR, "Intento bloqueado", null)
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.projects.size == initialProjectsCount)
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("bloqueada", ignoreCase = true))

        rule.runOnUiThread {
            vm.registerGpsArrival("pr_102")
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("bloqueada", ignoreCase = true))

        rule.runOnUiThread {
            vm.startRouteToVisit("pr_102")
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("bloqueada", ignoreCase = true))

        rule.runOnUiThread {
            vm.addScopeAnnex("pr_101", tabItem, 5.0, 1, com.example.data.model.VisitPaymentMethod.TRANSFERENCIA_PREVIA, "Bloqueado", null)
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("bloqueada", ignoreCase = true))

        rule.runOnUiThread {
            vm.confirmBilateralClose("pr_101", asClient = false)
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("bloqueada", ignoreCase = true))
        assertFalse(vm.uiState.value.projects.first { it.id == "pr_101" }.contractorConfirmedClose)

        rule.runOnUiThread {
            vm.saveQuoteAsProject(5000.0, true)
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.projects.size == initialProjectsCount)
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("bloqueada", ignoreCase = true))

        // 5) CONTRATISTA role retains agenda, fuel/vehicle panel, annexes, and pro-side close
        rule.runOnUiThread {
            vm.switchAccountType(com.example.data.remote.AccountType.CONTRATISTA)
        }
        rule.waitForIdle()
        rule.onNodeWithTag("bottom_tab_mapa").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("vehicle_pick_pickup_van").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("map_home_list").performScrollToNode(hasTestTag("schedule_visit_button"))
        rule.onNodeWithTag("schedule_visit_button").assertIsDisplayed()
        rule.onNodeWithTag("bottom_tab_obras").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("obras_list").performScrollToNode(hasTestTag("add_annex_pr_101"))
        rule.onNodeWithTag("add_annex_pr_101").assertIsDisplayed()
        rule.onNodeWithTag("obras_list").performScrollToNode(hasTestTag("pro_close_button_pr_101"))
        rule.onNodeWithTag("pro_close_button_pr_101").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Cerrar (Cliente)").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun uberVisitMeterEngineWorksEndToEndForProOnly() {
        // 1) Breakdown math for all 3 vehicle tiers + survey base + 30-min blocks
        val moto = com.example.data.model.calculateVisitBreakdown(
            vehicle = com.example.data.model.VehicleType.MOTO_COMPACTO,
            distanceKm = 5.0,
            isArchitect = false,
            isForeign = false,
            isUrgent2h = false,
            blocks30Min = 2
        )
        assertTrue(moto.travelCostMxn == 40.0)       // 5 km * $8
        assertTrue(moto.surveyBaseFeeMxn == 200.0)   // $80 vehicle base + $120 technical
        assertTrue(moto.timeBlocksCostMxn == 240.0)  // 2 * $120
        assertTrue(moto.totalMxn == 480.0)

        val pickupV8 = com.example.data.model.calculateVisitBreakdown(
            vehicle = com.example.data.model.VehicleType.CAMION_REMOLQUE,
            distanceKm = 10.0,
            isArchitect = true,
            isForeign = false,
            isUrgent2h = false,
            blocks30Min = 1
        )
        assertTrue(pickupV8.travelCostMxn == 220.0)      // 10 km * $22
        assertTrue(pickupV8.surveyBaseFeeMxn == 590.0)   // $240 vehicle base + $350 architect
        assertTrue(pickupV8.timeBlocksCostMxn == 220.0)  // 1 * $220
        assertTrue(pickupV8.totalMxn == 1030.0)

        // 2) CLIENTE sees read-only 4-digit PIN, zero Pro taximeter controls, and handlers are blocked
        rule.waitForIdle()
        rule.onNodeWithTag("bottom_tab_obras").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("obras_list").performScrollToNode(hasTestTag("client_visit_pin_badge_pr_102"))
        rule.onNodeWithTag("client_visit_pin_badge_pr_102").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Taxímetro de Visita (Pro)").fetchSemanticsNodes().isEmpty())

        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[com.example.ui.viewmodel.MainViewModel::class.java]
        val pin102 = com.example.data.model.generateVisitPin("pr_102")
        assertTrue(pin102.length == 4 && pin102.all { it.isDigit() })

        rule.runOnUiThread {
            vm.verifyVisitPinAndStartTimer("pr_102", pin102)
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("bloqueada", ignoreCase = true))

        // 3) CONTRATISTA validates PIN (rejects wrong, accepts right), adds 30-min block, toggles bonus & rejects quote
        rule.runOnUiThread {
            vm.switchAccountType(com.example.data.remote.AccountType.CONTRATISTA)
        }
        rule.waitForIdle()
        rule.onNodeWithTag("obras_list").performScrollToNode(hasTestTag("visit_meter_panel_pr_102"))
        rule.onNodeWithTag("visit_meter_panel_pr_102").assertIsDisplayed()

        // Wrong PIN rejected
        rule.runOnUiThread {
            vm.verifyVisitPinAndStartTimer("pr_102", if (pin102 == "0000") "9999" else "0000")
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("incorrecto", ignoreCase = true))

        // Right PIN starts live timer and bills block #1
        rule.runOnUiThread {
            vm.verifyVisitPinAndStartTimer("pr_102", pin102)
        }
        rule.waitForIdle()
        val meterAfterStart = vm.uiState.value.visitMeters["pr_102"]!!
        assertTrue(meterAfterStart.timerRunning)
        assertTrue(meterAfterStart.billed30MinBlocks() == 1)
        assertTrue(meterAfterStart.isRefundableIfHired)
        val feeWith1Block = vm.uiState.value.projects.first { it.id == "pr_102" }.visitFeeMxn

        // Add another 30-min block -> total rises by vehicle.halfHourRate
        rule.runOnUiThread {
            vm.addVisitHalfHourBlock("pr_102")
        }
        rule.waitForIdle()
        val feeWith2Blocks = vm.uiState.value.projects.first { it.id == "pr_102" }.visitFeeMxn
        assertTrue(feeWith2Blocks > feeWith1Block)

        // Toggle SÍ/NO refundable bonus
        rule.runOnUiThread {
            vm.toggleVisitBonusRefundable("pr_102", false)
        }
        rule.waitForIdle()
        assertFalse(vm.uiState.value.visitMeters["pr_102"]!!.isRefundableIfHired)
        rule.runOnUiThread {
            vm.toggleVisitBonusRefundable("pr_102", true)
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.visitMeters["pr_102"]!!.isRefundableIfHired)

        // Reject quote -> visit charged with NO refund
        rule.runOnUiThread {
            vm.setVisitQuoteDecision("pr_102", com.example.data.model.QuoteDecision.RECHAZADA)
        }
        rule.waitForIdle()
        assertFalse(vm.uiState.value.visitMeters["pr_102"]!!.isBonusCredited)
        assertTrue(vm.uiState.value.visitMeters["pr_102"]!!.bonusStatusLabel.contains("sin reembolso", ignoreCase = true))

        // 4) Report "Cliente no se presentó / Sin pago" impacts client reputation
        val repBefore = vm.uiState.value.projects.first { it.id == "pr_102" }.clientReputation
        rule.runOnUiThread {
            vm.reportClientNoShowOrUnpaid("pr_102")
        }
        rule.waitForIdle()
        val prAfterNoShow = vm.uiState.value.projects.first { it.id == "pr_102" }
        assertTrue(prAfterNoShow.visitUnpaidIncident)
        assertTrue(prAfterNoShow.clientReputation < repBefore)
        assertTrue(vm.uiState.value.visitMeters["pr_102"]!!.noShowReported)
    }

    @Test
    fun bilateralPaymentProtectionCashAndTransferWork() {
        // 1) TRANSFERENCIA validation: strictly rejects missing file, empty, 0, negative, NaN; accepts > 0 with non-blocking warning
        val balance = 1000.0
        assertTrue(com.example.data.model.validateTransferInput("1000", null, balance) is com.example.data.model.TransferValidationResult.Invalid)
        assertTrue(com.example.data.model.validateTransferInput("", "content://proof/1", balance) is com.example.data.model.TransferValidationResult.Invalid)
        assertTrue(com.example.data.model.validateTransferInput("0", "content://proof/1", balance) is com.example.data.model.TransferValidationResult.Invalid)
        assertTrue(com.example.data.model.validateTransferInput("-250", "content://proof/1", balance) is com.example.data.model.TransferValidationResult.Invalid)
        assertTrue(com.example.data.model.validateTransferInput("NaN", "content://proof/1", balance) is com.example.data.model.TransferValidationResult.Invalid)
        assertTrue(com.example.data.model.validateTransferInput("abc", "content://proof/1", balance) is com.example.data.model.TransferValidationResult.Invalid)
        assertTrue(com.example.data.model.validateTransferInput("Infinity", "content://proof/1", balance) is com.example.data.model.TransferValidationResult.Invalid)

        val partialOk = com.example.data.model.validateTransferInput("500", "content://proof/1", balance)
        assertTrue(partialOk is com.example.data.model.TransferValidationResult.Valid)
        assertNotNull((partialOk as com.example.data.model.TransferValidationResult.Valid).mismatchWarning)

        val exactOk = com.example.data.model.validateTransferInput("1000", "content://proof/1", balance)
        assertTrue(exactOk is com.example.data.model.TransferValidationResult.Valid)
        assertTrue((exactOk as com.example.data.model.TransferValidationResult.Valid).mismatchWarning == null)

        // 2) CLIENTE sees secret 4-digit PIN inside "Confirmar pago" modal & confirms "Entregué efectivo"
        rule.waitForIdle()
        rule.onNodeWithTag("bottom_tab_obras").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("obras_list").performScrollToNode(hasTestTag("client_confirm_payment_pr_102"))
        rule.onNodeWithTag("client_confirm_payment_pr_102").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("payment_protection_dialog").assertIsDisplayed()
        rule.onNodeWithTag("payment_client_only_pin_box").assertIsDisplayed()

        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[com.example.ui.viewmodel.MainViewModel::class.java]
        val pin102 = com.example.data.model.generateVisitPin("pr_102")
        rule.onNodeWithTag("client_delivered_cash_button").performClick()
        rule.waitForIdle()
        assertTrue(vm.uiState.value.paymentProtections["pr_102"]?.clientCashDelivered == true)
        assertFalse(vm.uiState.value.paymentProtections["pr_102"]?.isCashDoubleConfirmed == true)

        // Submit transfer proof via ViewModel (with non-blocking mismatch warning)
        val transferRes = vm.submitTransferProof("pr_101", "content://proof/transfer.jpg", "500", "REF-9910")
        assertTrue(transferRes is com.example.data.model.TransferValidationResult.Valid)
        val pr101Pay = vm.uiState.value.paymentProtections["pr_101"]!!
        assertTrue(pr101Pay.transferStatus == com.example.data.model.TransferStatus.COMPROBANTE_ENVIADO)
        assertTrue(pr101Pay.transferReference == "REF-9910")
        assertNotNull(pr101Pay.transferMismatchWarning)

        rule.onNodeWithTag("payment_dialog_close_button").performClick()
        rule.waitForIdle()

        // 3) PRO does NOT see the PIN anywhere, cannot confirm cash before PIN validation, then emits digital receipt
        rule.runOnUiThread {
            vm.switchAccountType(com.example.data.remote.AccountType.CONTRATISTA)
        }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText(pin102, substring = true).fetchSemanticsNodes().isEmpty())

        // Attempt cash received BEFORE validating PIN -> blocked
        rule.runOnUiThread {
            vm.confirmProCashReceived("pr_102")
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("PIN", ignoreCase = true))
        assertFalse(vm.uiState.value.paymentProtections["pr_102"]?.proCashReceived == true)

        // Validate PIN -> confirm "Efectivo recibido" -> digital receipt emitted with folio/monto/GPS
        rule.runOnUiThread {
            vm.verifyVisitPinAndStartTimer("pr_102", pin102)
            vm.confirmProCashReceived("pr_102")
        }
        rule.waitForIdle()
        val finalCash = vm.uiState.value.paymentProtections["pr_102"]!!
        assertTrue(finalCash.isCashDoubleConfirmed)
        assertTrue(finalCash.receiptFolio.orEmpty().startsWith("REC-CM-"))
        assertNotNull(finalCash.receiptAmountMxn)
        assertNotNull(finalCash.receiptTimestampMillis)
        assertTrue(finalCash.receiptGpsLabel.orEmpty().contains("Saltillo"))
    }

    @Test
    fun calificarModalLocksRatingKeepsDisputeOpenAndRequiresPhoto() {
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[com.example.ui.viewmodel.MainViewModel::class.java]

        // 1) Go to CLIENTE Obras tab and open "Calificar" on pr_101 without payment
        rule.onNodeWithTag("bottom_tab_obras").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("obras_list").performScrollToNode(hasTestTag("client_rate_button_pr_101"))
        rule.onNodeWithTag("client_rate_button_pr_101").performClick()
        rule.waitForIdle()

        // 2) Rating is locked while "Disputa 48 h" stays enabled
        rule.onNodeWithTag("rate_project_dialog").assertIsDisplayed()
        rule.onNodeWithTag("rating_locked_notice").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("submit_rating_button").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithTag("modal_dispute_48h_button").performScrollTo().assertIsEnabled()

        // Direct ViewModel rating call without payment must be blocked
        rule.runOnUiThread {
            vm.submitClientRating("pr_101", 5, "Intento sin pago")
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.clientRatings["pr_101"] == null)
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("bloqueada", ignoreCase = true))

        // 3) Selecting 2 stars auto-expands "Disputa 48 h" with suggestion banner and all 4 tags
        rule.onNodeWithTag("rate_star_2").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dispute_48h_panel").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("dispute_auto_suggest_banner").performScrollTo().assertIsDisplayed()
        com.example.data.model.DISPUTE_REASON_TAGS.forEachIndexed { idx, label ->
            rule.onNodeWithTag("dispute_tag_$idx").performScrollTo().assertIsDisplayed()
            assertTrue(rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty())
        }

        // Select two tags
        rule.onNodeWithTag("dispute_tag_1").performScrollTo().performClick() // "Trabajo incompleto"
        rule.onNodeWithTag("dispute_tag_3").performScrollTo().performClick() // "Cobro distinto"

        // 4) Submitting dispute with 0 photos is rejected in UI and ViewModel
        rule.onNodeWithTag("submit_dispute_48h_button").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dispute_photo_error_banner").performScrollTo().assertIsDisplayed()
        assertFalse(vm.uiState.value.projects.first { it.id == "pr_101" }.isCloseFrozenByDispute)

        var rejectedNoPhoto = true
        rule.runOnUiThread {
            rejectedNoPhoto = vm.openProjectDisputeWithEvidence("pr_101", listOf("Mala calidad"), "Sin foto", emptyList())
        }
        rule.waitForIdle()
        assertFalse(rejectedNoPhoto)
        assertFalse(vm.uiState.value.projects.first { it.id == "pr_101" }.isCloseFrozenByDispute)

        // 5) Submitting dispute with >= 1 photo freezes close and records tags + photo URI
        var acceptedWithPhoto = false
        rule.runOnUiThread {
            acceptedWithPhoto = vm.openProjectDisputeWithEvidence(
                projectId = "pr_101",
                selectedTags = listOf("Trabajo incompleto", "Cobro distinto"),
                reasonNote = "Cobro mayor al folio aprobado",
                photoUris = listOf("content://evidence/comprobante_obra.jpg")
            )
        }
        rule.waitForIdle()
        assertTrue(acceptedWithPhoto)
        val disputedPr = vm.uiState.value.projects.first { it.id == "pr_101" }
        assertTrue(disputedPr.isCloseFrozenByDispute)
        assertTrue(disputedPr.clientEvidenceNote.orEmpty().contains("Trabajo incompleto"))
        assertTrue(disputedPr.clientEvidenceNote.orEmpty().contains("Cobro distinto"))
        assertTrue(disputedPr.clientEvidenceUri == "content://evidence/comprobante_obra.jpg")

        // 6) Invalid transfer amount (0) keeps rating locked; valid amount (> 0) unlocks rating and saves cleanly
        rule.runOnUiThread {
            vm.submitTransferProof("pr_101", "content://proof/zero.jpg", "0", "REF-ZERO")
        }
        rule.waitForIdle()
        rule.onNodeWithTag("submit_rating_button").performScrollTo().assertIsNotEnabled()

        rule.runOnUiThread {
            vm.submitTransferProof("pr_101", "content://proof/valid.jpg", "850", "REF-OK")
        }
        rule.waitForIdle()
        rule.onNodeWithTag("submit_rating_button").performScrollTo().assertIsEnabled().performClick()
        rule.waitForIdle()
        assertTrue(vm.uiState.value.clientRatings["pr_101"]?.stars == 2)
    }

    @Test
    fun quoterChecklistLocksClientEditAndHidesApproveFromPro() {
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[com.example.ui.viewmodel.MainViewModel::class.java]

        // 1) PRO (CONTRATISTA): keeps protected floor, waste, private margins, and delivery checklist
        rule.runOnUiThread {
            vm.switchAccountType(com.example.data.remote.AccountType.CONTRATISTA)
        }
        rule.waitForIdle()
        rule.onNodeWithTag("bottom_tab_cotizar").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("quoter_list").performScrollToNode(hasTestTag("delivery_checklist_pro_card"))
        rule.onNodeWithTag("delivery_checklist_pro_card").assertIsDisplayed()
        rule.onNodeWithTag("delivery_check_ql_1").assertIsDisplayed()
        rule.onNodeWithTag("delivery_photo_button_ql_1").assertIsDisplayed()
        rule.onNodeWithTag("quoter_list").performScrollToNode(androidx.compose.ui.test.hasText("Márgenes Privados (Ocultos al Cliente)"))
        rule.onNodeWithText("Márgenes Privados (Ocultos al Cliente)").assertIsDisplayed()

        // Reject temporary blob: URL for delivery photo
        rule.runOnUiThread {
            vm.attachLineDeliveryPhoto("ql_1", "blob:http://localhost/temp-photo")
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.quoteDraft.lines.first { it.id == "ql_1" }.finalEvidencePhotoUri == null)
        assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("inválido", ignoreCase = true))

        // Attach real image URI -> marks line complete
        rule.runOnUiThread {
            vm.attachLineDeliveryPhoto("ql_1", "content://evidence/muro_final.jpg")
        }
        rule.waitForIdle()
        val ql1 = vm.uiState.value.quoteDraft.lines.first { it.id == "ql_1" }
        assertTrue(ql1.isDeliveryComplete)
        assertTrue(vm.uiState.value.quoteDraft.completedDeliveriesCount == 1)

        // Switch Pro to "Vista Cliente (PDF)": MUST HIDE "Aprobar Cotización" and keep private margins hidden
        rule.onNodeWithTag("quoter_list").performScrollToNode(hasTestTag("quote_client_view_tab"))
        rule.onNodeWithTag("quote_client_view_tab").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("quoter_list").performScrollToNode(hasTestTag("pro_preview_no_approve_notice"))
        rule.onNodeWithTag("pro_preview_no_approve_notice").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Aprobar Cotización").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Márgenes Privados (Ocultos al Cliente)").fetchSemanticsNodes().isEmpty())

        // Direct Pro calls to approve/reject MUST be blocked
        var proApproveOk = true
        var proRejectOk = true
        rule.runOnUiThread {
            proApproveOk = vm.approveCurrentQuote()
            proRejectOk = vm.rejectCurrentQuote("Pro intento")
        }
        rule.waitForIdle()
        assertFalse(proApproveOk)
        assertFalse(proRejectOk)
        assertTrue(vm.uiState.value.quoteDraft.approvalStatus == com.example.data.model.QuoteApprovalStatus.PENDIENTE)

        // 2) CLIENTE: total editing lock in handlers + read-only modal from Obras with Approve/Reject ONLY
        rule.runOnUiThread {
            vm.switchAccountType(com.example.data.remote.AccountType.CLIENTE)
        }
        rule.waitForIdle()

        val initialCount = vm.uiState.value.quoteDraft.lines.size
        val initialQty = vm.uiState.value.quoteDraft.lines.first { it.id == "ql_1" }.quantity
        val tabItem = vm.uiState.value.tabulador.first()

        rule.runOnUiThread {
            vm.updateQuoteDraft { it.copy(lines = it.lines.map { l -> l.copy(quantity = 999.0) }) }
            vm.addQuoteLineFromTabulador(tabItem)
            vm.removeQuoteLine("ql_1")
            vm.toggleLineDeliveryChecked("ql_2", true)
            vm.attachLineDeliveryPhoto("ql_2", "content://evidence/hack.jpg")
            vm.toggleQuoteClientView(false)
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.quoteDraft.lines.size == initialCount)
        assertTrue(vm.uiState.value.quoteDraft.lines.first { it.id == "ql_1" }.quantity == initialQty)
        assertFalse(vm.uiState.value.quoteDraft.lines.first { it.id == "ql_2" }.deliveryChecked)
        assertTrue(vm.uiState.value.quoteClientView)

        // Open read-only Quote review modal from Obras tab
        rule.onNodeWithTag("bottom_tab_obras").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("obras_list").performScrollToNode(hasTestTag("open_client_quote_button"))
        rule.onNodeWithTag("open_client_quote_button").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("client_quote_modal").assertIsDisplayed()
        rule.onNodeWithTag("client_readonly_quote_banner").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Vista Privada (Pro)").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Márgenes Privados (Ocultos al Cliente)").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Merma operativa").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Agregar").fetchSemanticsNodes().isEmpty())

        // Read-only delivery checklist shows final photo status
        rule.onNodeWithTag("quoter_list").performScrollToNode(hasTestTag("delivery_client_photo_status_ql_1"))
        rule.onNodeWithTag("delivery_client_photo_status_ql_1").assertIsDisplayed()

        // Client approves quote
        rule.onNodeWithTag("quoter_list").performScrollToNode(hasTestTag("client_approve_quote_button"))
        rule.onNodeWithTag("client_approve_quote_button").assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertTrue(vm.uiState.value.quoteDraft.approvalStatus == com.example.data.model.QuoteApprovalStatus.APROBADA)

        // Client can reject quote with optional reason
        rule.onNodeWithTag("quoter_list").performScrollToNode(hasTestTag("client_reject_quote_button"))
        rule.onNodeWithTag("client_reject_quote_button").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("reject_quote_dialog").assertIsDisplayed()
        rule.onNodeWithTag("confirm_reject_quote_button").performClick()
        rule.waitForIdle()
        assertTrue(vm.uiState.value.quoteDraft.approvalStatus == com.example.data.model.QuoteApprovalStatus.RECHAZADA)
    }

    @Test
    fun executivePdfGeneratorAndPreviewWorkWithoutPrivateMargins() {
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[com.example.ui.viewmodel.MainViewModel::class.java]

        // 1) Breakdown math: folio, SHA-256 hash, visit bonus, 30/40/30 milestones sum == grandTotal
        val initialDraft = vm.uiState.value.quoteDraft
        val pro = vm.uiState.value.contractors.first()
        val breakdown = com.example.data.model.computeExecutiveQuoteBreakdown(initialDraft, pro)
        assertTrue(breakdown.folio.startsWith("COT-SLW-"))
        assertTrue(breakdown.verificationHash.startsWith("CM-SLW-"))
        assertTrue(breakdown.rows.size == initialDraft.lines.size)
        val milestoneSum = breakdown.milestone30StartMxn + breakdown.milestone40ProgressMxn + breakdown.milestone30DeliveryMxn
        assertTrue(kotlin.math.abs(milestoneSum - breakdown.grandTotalMxn) < 0.05)
        assertTrue(breakdown.subtotalAfterCreditMxn <= breakdown.subtotalBeforeCreditMxn)

        // 2) Role lock on Antes/Propuesta and Bitácora Diaria: Client is blocked
        rule.runOnUiThread {
            vm.attachQuoteComparisonPhoto(true, "content://hack/before.jpg")
            vm.addDailySiteLog("23/12/2026", 50, null, "Intento cliente")
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.quoteDraft.beforePhotoUri == null)
        assertTrue(vm.uiState.value.quoteDraft.dailyLogs.isEmpty())

        // 3) Switch to PRO: rejects blob:, accepts valid URIs and adds Bitácora entry
        rule.runOnUiThread {
            vm.switchAccountType(com.example.data.remote.AccountType.CONTRATISTA)
        }
        rule.waitForIdle()
        rule.runOnUiThread {
            vm.attachQuoteComparisonPhoto(true, "blob:http://localhost/temp-before")
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.quoteDraft.beforePhotoUri == null)

        rule.runOnUiThread {
            vm.attachQuoteComparisonPhoto(true, "content://photos/antes_obra.jpg")
            vm.attachQuoteComparisonPhoto(false, "content://photos/propuesta_obra.jpg")
            val added = vm.addDailySiteLog("23/12/2026", 45, "content://photos/dia1.jpg", "Avance de enjarre en fachada")
            assertTrue(added)
        }
        rule.waitForIdle()
        assertTrue(vm.uiState.value.quoteDraft.beforePhotoUri == "content://photos/antes_obra.jpg")
        assertTrue(vm.uiState.value.quoteDraft.proposalPhotoUri == "content://photos/propuesta_obra.jpg")
        assertTrue(vm.uiState.value.quoteDraft.dailyLogs.size == 1)

        // 4) Real PDF file generation (Letter & A4)
        val draftWithExtras = vm.uiState.value.quoteDraft
        val letterRes = com.example.util.ExecutiveQuotePdfGenerator.generate(
            context = rule.activity,
            draft = draftWithExtras,
            contractor = pro,
            format = com.example.data.model.PdfPaperFormat.LETTER
        )
        assertTrue("Letter PDF failed: ${letterRes.exceptionOrNull()}", letterRes.isSuccess)
        val letterPdf = letterRes.getOrThrow()
        assertTrue(letterPdf.file.exists())
        assertTrue(letterPdf.pageCount >= 2)
        assertTrue(letterPdf.folio.startsWith("COT-SLW-"))
        val letterContent = letterPdf.file.readText(Charsets.ISO_8859_1)
        assertTrue(letterContent.startsWith("%PDF-"))
        assertTrue(letterContent.contains("%%EOF"))
        assertTrue(letterContent.contains("/MediaBox [0 0 612 792]"))
        assertFalse(letterContent.contains("/AcroForm"))
        assertFalse(letterContent.contains("Márgenes Privados"))
        assertFalse(letterContent.contains("Merma operativa"))

        val a4Res = com.example.util.ExecutiveQuotePdfGenerator.generate(
            context = rule.activity,
            draft = draftWithExtras,
            contractor = pro,
            format = com.example.data.model.PdfPaperFormat.A4
        )
        assertTrue("A4 PDF failed: ${a4Res.exceptionOrNull()}", a4Res.isSuccess)
        val a4Pdf = a4Res.getOrThrow()
        assertTrue(a4Pdf.file.exists())
        assertTrue(a4Pdf.pageCount >= 2)
        val a4Content = a4Pdf.file.readText(Charsets.ISO_8859_1)
        assertTrue(a4Content.startsWith("%PDF-"))
        assertTrue(a4Content.contains("/MediaBox [0 0 595 842]"))
        assertFalse(a4Content.contains("/AcroForm"))

        // 5) WhatsApp text explicitly states it accompanies the real PDF file
        val waText = com.example.util.ExecutiveQuotePdfGenerator.buildWhatsappAccompanimentText(
            draft = draftWithExtras,
            contractor = pro,
            breakdown = breakdown,
            format = com.example.data.model.PdfPaperFormat.LETTER
        )
        assertTrue(waText.contains(breakdown.folio))
        assertTrue(waText.contains("acompana", ignoreCase = true) || waText.contains("acompaña", ignoreCase = true))

        // 6) UI preview modal: opens cleanly, switches Carta/A4, exposes NO private margins
        rule.onNodeWithTag("bottom_tab_cotizar").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("quoter_list").performScrollToNode(hasTestTag("open_executive_pdf_button"))
        rule.onNodeWithTag("open_executive_pdf_button").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("executive_pdf_preview_dialog").assertIsDisplayed()
        rule.onNodeWithTag("pdf_open_button").assertIsDisplayed()
        rule.onNodeWithTag("pdf_print_button").assertIsDisplayed()
        rule.onNodeWithTag("pdf_share_button").assertIsDisplayed()

        // Switch format to A4
        rule.onNodeWithTag("pdf_format_a4").performClick()
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("A4", substring = true).fetchSemanticsNodes().isNotEmpty())

        // Zero private margins leaked inside the PDF preview dialog itself
        val inDialog = androidx.compose.ui.test.hasAnyAncestor(hasTestTag("executive_pdf_preview_dialog"))
        assertTrue(rule.onAllNodes(inDialog and androidx.compose.ui.test.hasText("Márgenes Privados", substring = true)).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodes(inDialog and androidx.compose.ui.test.hasText("Merma operativa", substring = true)).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodes(inDialog and androidx.compose.ui.test.hasText("Utilidad neta objetivo", substring = true)).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodes(inDialog and androidx.compose.ui.test.hasText("Piso protegido", substring = true)).fetchSemanticsNodes().isEmpty())

        rule.onNodeWithTag("pdf_preview_close_button").performClick()
        rule.waitForIdle()
    }
}




