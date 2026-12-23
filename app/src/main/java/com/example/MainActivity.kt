package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.ActiveProject
import com.example.data.model.ContractorProfile
import com.example.ui.components.InAppPushBanner
import com.example.ui.components.NotificationSimulatorSheet
import com.example.ui.components.RoleSwitcherBar
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainTab
import com.example.ui.viewmodel.MainViewModel
import com.example.util.LocalNotificationHelper

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ConstructionMapTheme {
                ConstructionMapApp()
            }
        }
    }
}

@Composable
fun ConstructionMapApp(
    vm: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var visitDialogTarget by remember { mutableStateOf<Pair<ContractorProfile, Boolean>?>(null) }
    var annexDialogProject by remember { mutableStateOf<ActiveProject?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vm.setOsNotificationsEnabled(true)
            vm.showMessage("Notificaciones del sistema activadas")
        } else {
            vm.setOsNotificationsEnabled(false)
            vm.showMessage("Permiso denegado — Seguirás recibiendo alertas dentro de la app")
        }
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.clearToast()
        }
    }

    // Handle back navigation from secondary tabs back to Map
    if (state.selectedTab != MainTab.MAPA) {
        BackHandler { vm.selectTab(MainTab.MAPA) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            RoleSwitcherBar(
                currentRole = state.role,
                offlineStatus = state.offlineStatus,
                unreadAlertCount = state.unreadAlertCount,
                onRoleSelected = vm::switchRole,
                onSyncClick = { vm.setShowSyncSheet(true) },
                onContactsClick = { vm.setShowContactsSheet(true) },
                onNotificationsClick = { vm.setShowNotificationSheet(true) }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = PureSurface,
                contentColor = GraphiteDeep
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = state.selectedTab == tab
                    val icon = when (tab) {
                        MainTab.MAPA -> if (selected) Icons.Rounded.Map else Icons.Outlined.Map
                        MainTab.OBRAS -> if (selected) Icons.Rounded.Engineering else Icons.Outlined.Engineering
                        MainTab.COTIZAR -> if (selected) Icons.Rounded.Calculate else Icons.Outlined.Calculate
                        MainTab.PERFIL -> if (selected) Icons.Rounded.Storefront else Icons.Outlined.Storefront
                        MainTab.ADMIN -> if (selected) Icons.Rounded.AdminPanelSettings else Icons.Outlined.AdminPanelSettings
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { vm.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = CopperDark,
                            selectedTextColor = CopperDark,
                            indicatorColor = CopperContainer,
                            unselectedIconColor = GraphiteMuted,
                            unselectedTextColor = GraphiteMuted
                        ),
                        modifier = Modifier.testTag("bottom_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (state.selectedTab) {
                MainTab.MAPA -> MapHomeScreen(
                    state = state,
                    onTradeFilter = vm::setTradeFilter,
                    onToggleHighRated = vm::toggleHighRatedFilter,
                    onSelectZone = vm::setSelectedZone,
                    onSelectContractor = vm::selectMapContractor,
                    onOpenProfile = vm::openContractorProfile,
                    onScheduleVisitClick = { pro, urgent -> visitDialogTarget = pro to urgent },
                    onUpdateProAvailability = vm::updateProAvailability,
                    onUpdateProVehicle = vm::updateProVehicle,
                    computeDistanceKm = vm::computeRouteDistanceKm
                )
                MainTab.OBRAS -> ProjectsVisitsScreen(
                    state = state,
                    onAttachReceipt = vm::attachVisitReceipt,
                    onStartRoute = vm::startRouteToVisit,
                    onRegisterGps = vm::registerGpsArrival,
                    onReportVisitUnpaid = vm::reportVisitUnpaid,
                    onReportNoShow = vm::reportContractorNoShow,
                    onOpenAnnexModal = { annexDialogProject = it },
                    onRespondAnnex = vm::respondToAnnex,
                    onMarkAnnexPaid = vm::markAnnexPaid,
                    onOpenDispute = vm::openAnnexDispute,
                    onConfirmBilateral = vm::confirmBilateralClose,
                    onMessage = vm::showMessage
                )
                MainTab.COTIZAR -> QuoterScreen(
                    state = state,
                    onUpdateDraft = vm::updateQuoteDraft,
                    onToggleClientView = vm::toggleQuoteClientView,
                    onAddLine = vm::addQuoteLineFromTabulador,
                    onRemoveLine = vm::removeQuoteLine,
                    onSaveQuote = vm::saveQuoteAsProject,
                    onMessage = vm::showMessage
                )
                MainTab.PERFIL -> ProfileReelsScreen(
                    state = state,
                    onSelectContractor = vm::selectMapContractor,
                    onWhatsappClick = vm::incrementWhatsappClick,
                    onScheduleVisit = { pro -> visitDialogTarget = pro to false },
                    onUploadMedia = vm::addPortfolioOrReel
                )
                MainTab.ADMIN -> AdminModerationScreen(
                    state = state,
                    onApplyInflation = vm::applyInflation,
                    onResolveDispute = vm::resolveDispute,
                    onApproveAppeal = vm::approveQuarantineAppeal,
                    onOpenTermsModal = { vm.setShowTermsDialog(true) },
                    onOpenSyncCenter = { vm.setShowSyncSheet(true) }
                )
            }

            // Floating heads-up push notification banner
            InAppPushBanner(
                alert = state.activeBannerAlert,
                onActionClick = vm::handleAlertAction,
                onDismiss = vm::dismissBanner,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    // Real-Time Notification Simulator & Inbox Sheet
    if (state.showNotificationSheet) {
        NotificationSimulatorSheet(
            projects = state.projects,
            alerts = state.alerts,
            unreadCount = state.unreadAlertCount,
            selectedFilter = state.alertCategoryFilter,
            osNotificationsEnabled = state.osNotificationsEnabled,
            onToggleOsNotifications = { enable ->
                if (!enable) {
                    vm.setOsNotificationsEnabled(false)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !LocalNotificationHelper.hasNotificationPermission(context)
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    vm.setOsNotificationsEnabled(true)
                    vm.showMessage("Notificaciones del sistema activadas")
                }
            },
            onSelectFilter = vm::setAlertCategoryFilter,
            onSimulateGps = vm::simulateGpsArrival,
            onSimulatePayment = vm::simulatePaymentConfirmation,
            onSimulateDisputeStep = { pid, delta, crit -> vm.simulateDisputeStep(pid, delta, crit) },
            onAlertClick = vm::handleAlertAction,
            onMarkAllRead = vm::markAllAlertsRead,
            onClearHistory = vm::clearAlertHistory,
            onDismiss = { vm.setShowNotificationSheet(false) }
        )
    }

    // Pilot Terms Modal
    if (state.showTermsDialog) {
        PilotTermsDialog(
            onAccept = vm::acceptPilotTerms,
            onDismiss = { vm.setShowTermsDialog(false) }
        )
    }

    // Offline-First Sync Center Sheet
    if (state.showSyncSheet) {
        OfflineSyncCenterSheet(
            offlineStatus = state.offlineStatus,
            syncQueue = state.syncQueue,
            onToggleSimulatedOffline = vm::toggleSimulatedOffline,
            onSyncNow = vm::syncNow,
            onRefreshSaltilloMap = vm::refreshOfflineMap,
            onDismiss = { vm.setShowSyncSheet(false) }
        )
    }

    // Offline Contacts Directory Sheet
    if (state.showContactsSheet) {
        OfflineContactsSheet(
            contractors = state.contractors,
            clients = state.clientContacts,
            onOpenProfile = vm::openContractorProfile,
            onDismiss = { vm.setShowContactsSheet(false) }
        )
    }

    // Schedule Visit Dialog
    val visitTarget = visitDialogTarget
    if (visitTarget != null) {
        val (pro, urgentInit) = visitTarget
        val zone = state.zones.firstOrNull { it.id == state.selectedZoneId } ?: state.zones.firstOrNull()
        if (zone != null) {
            val dist = vm.computeRouteDistanceKm(pro.zoneId, zone.id)
            ScheduleVisitDialog(
                contractor = pro,
                clientZone = zone,
                distanceKm = dist,
                initialUrgent = urgentInit,
                cashBlocked = state.activeClientContact?.cashBlocked == true,
                onConfirm = { urgent, method, title, uri ->
                    vm.scheduleVisit(pro, zone.id, urgent, method, title, uri)
                    visitDialogTarget = null
                },
                onDismiss = { visitDialogTarget = null }
            )
        }
    }

    // Add Scope Change Annex Dialog
    val annexProj = annexDialogProject
    if (annexProj != null) {
        AddScopeAnnexDialog(
            project = annexProj,
            tabulador = state.tabulador,
            onConfirm = { item, qty, days, method, note, uri ->
                vm.addScopeAnnex(annexProj.id, item, qty, days, method, note, uri)
                annexDialogProject = null
            },
            onDismiss = { annexDialogProject = null }
        )
    }
}
