package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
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
import com.example.data.model.AppRole
import com.example.data.model.ContractorProfile
import com.example.data.remote.PendingProfileOnboarding
import com.example.ui.auth.configureAppCheck
import com.example.ui.auth.signOutGoogle
import com.example.ui.components.InAppPushBanner
import com.example.ui.components.NotificationSimulatorSheet
import com.example.ui.components.RoleSwitcherBar
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainTab
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.tabsForRole
import com.example.util.LocalNotificationHelper
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check before UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            ConstructionMapTheme {
                ConstructionMapRoot()
            }
        }
    }
}

@Composable
private fun ConstructionMapRoot(
    vm: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val auth = remember(context) {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            FirebaseAuth.getInstance()
        }.getOrNull()
    }
    var currentUser by remember(auth) { mutableStateOf<FirebaseUser?>(auth?.currentUser) }
    var pendingOnboarding by remember { mutableStateOf<PendingProfileOnboarding?>(null) }
    val state by vm.uiState.collectAsStateWithLifecycle()

    DisposableEffect(auth) {
        if (auth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                currentUser = firebaseAuth.currentUser
            }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            zones = state.zones,
            onAuthenticated = { onboarding ->
                pendingOnboarding = onboarding
                auth?.currentUser?.let { signedIn ->
                    vm.attachAuthenticatedUser(
                        uid = signedIn.uid,
                        email = signedIn.email.orEmpty(),
                        pendingOnboarding = onboarding
                    )
                    currentUser = signedIn
                }
            }
        )
    } else {
        LaunchedEffect(user.uid) {
            val onboarding = pendingOnboarding
            pendingOnboarding = null
            vm.attachAuthenticatedUser(
                uid = user.uid,
                email = user.email.orEmpty(),
                pendingOnboarding = onboarding
            )
        }
        key(user.uid) {
            ConstructionMapApp(
                vm = vm,
                userEmail = user.email.orEmpty(),
                onSignedOut = {
                    vm.detachAuthenticatedUser()
                }
            )
        }
    }
}

@Composable
fun ConstructionMapApp(
    vm: MainViewModel,
    userEmail: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var visitDialogTarget by remember { mutableStateOf<Pair<ContractorProfile, Boolean>?>(null) }
    var annexDialogProject by remember { mutableStateOf<ActiveProject?>(null) }

    val visibleTabs = remember(state.role) { tabsForRole(state.role) }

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
                displayName = state.userAccount?.displayName.orEmpty(),
                offlineStatus = state.offlineStatus,
                unreadAlertCount = state.unreadAlertCount,
                onProfileBadgeClick = { vm.selectTab(MainTab.MI_PERFIL) },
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
                visibleTabs.forEach { tab ->
                    val selected = state.selectedTab == tab
                    val label = when {
                        state.role != AppRole.CLIENTE && tab == MainTab.MAPA -> "Despacho"
                        state.role != AppRole.CLIENTE && tab == MainTab.PERFILES -> "Estudio"
                        else -> tab.label
                    }
                    val icon = when (tab) {
                        MainTab.MAPA -> if (selected) Icons.Rounded.Map else Icons.Outlined.Map
                        MainTab.OBRAS -> if (selected) Icons.Rounded.Engineering else Icons.Outlined.Engineering
                        MainTab.COTIZAR -> if (selected) Icons.Rounded.Calculate else Icons.Outlined.Calculate
                        MainTab.PERFILES -> if (selected) Icons.Rounded.Storefront else Icons.Outlined.Storefront
                        MainTab.MI_PERFIL -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { vm.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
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
                    onOpenAiArbiter = { proj -> vm.openAiArbitration(proj.id, proj.contractorId) },
                    onConfirmBilateral = vm::confirmBilateralClose,
                    onMessage = vm::showMessage
                )
                MainTab.COTIZAR -> {
                    if (state.role != AppRole.CLIENTE) {
                        QuoterScreen(
                            state = state,
                            onUpdateDraft = vm::updateQuoteDraft,
                            onToggleClientView = vm::toggleQuoteClientView,
                            onAddLine = vm::addQuoteLineFromTabulador,
                            onRemoveLine = vm::removeQuoteLine,
                            onSaveQuote = vm::saveQuoteAsProject,
                            onMessage = vm::showMessage
                        )
                    } else {
                        MapHomeScreen(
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
                    }
                }
                MainTab.PERFILES -> ProfileReelsScreen(
                    state = state,
                    onSelectContractor = vm::selectMapContractor,
                    onWhatsappClick = vm::incrementWhatsappClick,
                    onScheduleVisit = { pro -> visitDialogTarget = pro to false },
                    onUploadMedia = vm::addPortfolioOrReel
                )
                MainTab.MI_PERFIL -> UserProfileScreen(
                    account = state.userAccount,
                    profiles = state.roleProfiles,
                    activeType = state.activeAccountType,
                    googleEmail = state.googleEmail.ifBlank { userEmail },
                    zones = state.zones,
                    isSaving = state.isProfileSaving,
                    clientJobsCount = state.projects.size,
                    clientCashBlocked = state.activeClientContact?.cashBlocked == true,
                    onSaveProfile = vm::saveUserProfile,
                    onSwitchProfileType = vm::switchAccountType,
                    onSignOut = {
                        scope.launch {
                            signOutGoogle(context)
                            onSignedOut()
                        }
                    }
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

    // AI-Only Autonomous Arbitration Sheet (no human admin override)
    if (state.showAiArbitrationSheet) {
        val targetProject = state.projects.firstOrNull { it.id == state.aiArbitrationProjectId }
            ?: state.projects.firstOrNull { it.status == com.example.data.model.ProjectStatus.IMPAGO || it.disputeOutcome != null }
        val targetContractor = state.contractors.firstOrNull { it.id == (state.aiArbitrationContractorId ?: targetProject?.contractorId) }
        AiArbitrationSheet(
            project = targetProject,
            contractor = targetContractor,
            isEvaluating = state.isAiEvaluating,
            lastDisputeVerdict = state.lastAiDisputeVerdict,
            lastAppealVerdict = state.lastAiAppealVerdict,
            errorMessage = state.aiErrorMessage,
            onRequestDisputeDecision = vm::requestAiDisputeDecision,
            onRequestAppealDecision = vm::requestAiAppealDecision,
            onDismiss = vm::dismissAiArbitrationSheet
        )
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
