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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
        val appCheckError = try {
            configureAppCheck(this, intent)
        } catch (e: Throwable) {
            "App Check: ${e.message ?: e::class.java.simpleName}"
        }

        enableEdgeToEdge()
        setContent {
            ConstructionMapTheme {
                ConstructionMapRoot(initialFirebaseError = appCheckError)
            }
        }
    }
}

@Composable
private fun ConstructionMapRoot(
    initialFirebaseError: String? = null,
    vm: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    var firebaseError by remember { mutableStateOf(initialFirebaseError) }

    val auth = remember(context) {
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            FirebaseAuth.getInstance()
        } catch (e: Throwable) {
            val msg = "Firebase Auth: ${e.message ?: e::class.java.simpleName}"
            firebaseError = listOfNotNull(firebaseError, msg).distinct().joinToString("\n")
            null
        }
    }
    var currentUser by remember(auth) { mutableStateOf<FirebaseUser?>(runCatching { auth?.currentUser }.getOrNull()) }
    var pendingOnboarding by remember { mutableStateOf<PendingProfileOnboarding?>(null) }
    val state by vm.uiState.collectAsStateWithLifecycle()

    DisposableEffect(auth) {
        if (auth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                try {
                    currentUser = firebaseAuth.currentUser
                } catch (e: Throwable) {
                    firebaseError = "Sesión Firebase: ${e.message ?: e::class.java.simpleName}"
                }
            }
            try {
                auth.addAuthStateListener(listener)
            } catch (e: Throwable) {
                firebaseError = "Listener Auth: ${e.message ?: e::class.java.simpleName}"
            }
            onDispose {
                runCatching { auth.removeAuthStateListener(listener) }
            }
        }
    }

    val user = currentUser
    LaunchedEffect(user?.uid) {
        if (user != null) {
            val onboarding = pendingOnboarding
            pendingOnboarding = null
            try {
                vm.attachAuthenticatedUser(
                    uid = user.uid,
                    email = user.email.orEmpty(),
                    pendingOnboarding = onboarding
                )
            } catch (e: Throwable) {
                vm.reportStartupError("Perfil Firestore: ${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    // Launch directly into the interactive local Saltillo map preview so users can pan, zoom,
    // filter trades, and inspect profiles immediately. Firestore reads/writes stay gated behind
    // real Google Sign-In (opened from Mi Perfil or the top-bar badge).
    ConstructionMapApp(
        vm = vm,
        isSignedIn = user != null,
        userEmail = user?.email.orEmpty(),
        zones = state.zones,
        visibleError = listOfNotNull(firebaseError, state.startupError).distinct().joinToString("\n").ifBlank { null },
        onDismissVisibleError = {
            firebaseError = null
            vm.clearStartupError()
        },
        onAuthenticated = { onboarding ->
            pendingOnboarding = onboarding
            val signedIn = runCatching { auth?.currentUser }.getOrNull()
            if (signedIn != null) {
                vm.attachAuthenticatedUser(
                    uid = signedIn.uid,
                    email = signedIn.email.orEmpty(),
                    pendingOnboarding = onboarding
                )
                currentUser = signedIn
            } else {
                firebaseError = "No se detectó sesión activa de Google tras autenticar."
            }
        },
        onSignedOut = {
            vm.detachAuthenticatedUser()
            currentUser = null
        }
    )
}

@Composable
fun ConstructionMapApp(
    vm: MainViewModel,
    isSignedIn: Boolean,
    userEmail: String,
    zones: List<com.example.data.model.SaltilloZone>,
    visibleError: String?,
    onDismissVisibleError: () -> Unit,
    onAuthenticated: (PendingProfileOnboarding) -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var visitDialogTarget by remember { mutableStateOf<Pair<ContractorProfile, Boolean>?>(null) }
    var annexDialogProject by remember { mutableStateOf<ActiveProject?>(null) }

    LaunchedEffect(state.role) {
        if (state.role == AppRole.CLIENTE) {
            visitDialogTarget = null
            annexDialogProject = null
        }
    }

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
                isSignedIn = isSignedIn,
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!visibleError.isNullOrBlank()) {
                Surface(
                    color = AlertCrimsonContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("startup_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = "Error de inicio",
                            tint = AlertCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = visibleError,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AlertCrimson,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissVisibleError,
                            modifier = Modifier.testTag("dismiss_startup_error_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar aviso",
                                tint = AlertCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
            when (state.selectedTab) {
                MainTab.MAPA -> MapHomeScreen(
                    state = state,
                    onTradeFilter = vm::setTradeFilter,
                    onToggleHighRated = vm::toggleHighRatedFilter,
                    onSelectZone = vm::setSelectedZone,
                    onSelectContractor = vm::selectMapContractor,
                    onOpenProfile = vm::openContractorProfile,
                    onScheduleVisitClick = { pro, urgent ->
                        if (state.role != AppRole.CLIENTE) {
                            visitDialogTarget = pro to urgent
                        } else {
                            vm.showMessage("Acción bloqueada: solo Contratista o Arquitecto puede agendar visitas.")
                        }
                    },
                    onRequestService = vm::requestService,
                    onWhatsappClick = { pro -> vm.incrementWhatsappClick(pro.id) },
                    onUpdateProAvailability = vm::updateProAvailability,
                    onUpdateProVehicle = vm::updateProVehicle,
                    onUpdateProZone = vm::updateProZone,
                    computeDistanceKm = vm::computeRouteDistanceKm
                )
                MainTab.OBRAS -> ProjectsVisitsScreen(
                    state = state,
                    onAttachReceipt = vm::attachVisitReceipt,
                    onStartRoute = vm::startRouteToVisit,
                    onRegisterGps = vm::registerGpsArrival,
                    onReportVisitUnpaid = vm::reportVisitUnpaid,
                    onReportNoShow = vm::reportContractorNoShow,
                    onOpenAnnexModal = { proj ->
                        if (state.role != AppRole.CLIENTE) {
                            annexDialogProject = proj
                        } else {
                            vm.showMessage("Acción bloqueada: solo Contratista o Arquitecto puede agregar anexos.")
                        }
                    },
                    onRespondAnnex = vm::respondToAnnex,
                    onMarkAnnexPaid = vm::markAnnexPaid,
                    onOpenDispute = vm::openAnnexDispute,
                    onOpenAiArbiter = { proj -> vm.openAiArbitration(proj.id, proj.contractorId) },
                    onConfirmBilateral = vm::confirmBilateralClose,
                    onMessage = vm::showMessage,
                    onConfirmPayment = vm::confirmClientPayment,
                    onSubmitRating = vm::submitClientRating,
                    onOpenDisputeWithNote = vm::openProjectDispute,
                    onVerifyVisitPin = vm::verifyVisitPinAndStartTimer,
                    onToggleVisitTimer = vm::toggleVisitTimerRunning,
                    onAddVisit30MinBlock = vm::addVisitHalfHourBlock,
                    onToggleVisitBonus = vm::toggleVisitBonusRefundable,
                    onSetVisitQuoteDecision = vm::setVisitQuoteDecision,
                    onClientCashDelivered = vm::confirmClientCashDelivered,
                    onProCashReceived = vm::confirmProCashReceived,
                    onSubmitTransferProof = vm::submitTransferProof,
                    onOpenDisputeWithEvidence = vm::openProjectDisputeWithEvidence,
                    onApproveQuote = vm::approveCurrentQuote,
                    onRejectQuote = vm::rejectCurrentQuote
                )
                MainTab.COTIZAR -> {
                    QuoterScreen(
                        state = state,
                        onUpdateDraft = vm::updateQuoteDraft,
                        onToggleClientView = vm::toggleQuoteClientView,
                        onAddLine = vm::addQuoteLineFromTabulador,
                        onRemoveLine = vm::removeQuoteLine,
                        onSaveQuote = vm::saveQuoteAsProject,
                        onMessage = vm::showMessage,
                        onToggleDeliveryCheck = vm::toggleLineDeliveryChecked,
                        onAttachDeliveryPhoto = vm::attachLineDeliveryPhoto,
                        onUpdateDeliveryNote = vm::updateLineDeliveryNote,
                        onAttachComparisonPhoto = vm::attachQuoteComparisonPhoto,
                        onAddDailyLog = vm::addDailySiteLog,
                        onRemoveDailyLog = vm::removeDailySiteLog,
                        onApproveQuote = vm::approveCurrentQuote,
                        onRejectQuote = vm::rejectCurrentQuote
                    )
                }
                MainTab.PERFILES -> ProfileReelsScreen(
                    state = state,
                    onSelectContractor = vm::selectMapContractor,
                    onWhatsappClick = vm::incrementWhatsappClick,
                    onScheduleVisit = { pro ->
                        if (state.role != AppRole.CLIENTE) {
                            visitDialogTarget = pro to false
                        } else {
                            vm.showMessage("Acción bloqueada: solo Contratista o Arquitecto puede agendar citas.")
                        }
                    },
                    onRequestService = vm::requestService,
                    onPublishMediaPost = vm::publishUserMediaPost,
                    onDeleteMediaPost = vm::deleteUserMediaPost,
                    onClearMediaErrors = vm::clearMediaErrors
                )
                MainTab.MI_PERFIL -> {
                    if (!isSignedIn) {
                        AuthScreen(
                            zones = zones,
                            onAuthenticated = onAuthenticated,
                            onExploreMapPreview = { vm.selectTab(MainTab.MAPA) },
                            applySafeInsets = false
                        )
                    } else {
                        UserProfileScreen(
                            account = state.userAccount,
                            profiles = state.roleProfiles,
                            localProfilePhotoPaths = state.localProfilePhotoPaths,
                            activeType = state.activeAccountType,
                            googleEmail = state.googleEmail.ifBlank { userEmail },
                            zones = state.zones,
                            isSaving = state.isProfileSaving,
                            clientJobsCount = state.projects.size,
                            clientCashBlocked = state.activeClientContact?.cashBlocked == true,
                            userPosts = state.userPosts,
                            isMediaUploading = state.isMediaUploading,
                            mediaUploadProgress = state.mediaUploadProgress,
                            mediaErrorMessage = state.mediaErrorMessage,
                            profilePhotoError = state.profilePhotoError,
                            onClearMediaErrors = vm::clearMediaErrors,
                            onSaveProfile = vm::saveUserProfile,
                            onUploadProfilePhoto = vm::uploadProfilePhoto,
                            onPublishMediaPost = vm::publishUserMediaPost,
                            onDeleteMediaPost = vm::deleteUserMediaPost,
                            onSwitchProfileType = vm::switchAccountType,
                            onSignOut = {
                                scope.launch {
                                    signOutGoogle(context)
                                    onSignedOut()
                                }
                            }
                        )
                    }
                }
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
            onMarkAlertRead = vm::markAlertRead,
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

    // Schedule Visit Dialog (Pro-only guard)
    val visitTarget = visitDialogTarget
    if (visitTarget != null && state.role != AppRole.CLIENTE) {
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
                onConfirm = { urgent, method, title, uri, refundable ->
                    vm.scheduleVisit(pro, zone.id, urgent, method, title, uri, refundable)
                    visitDialogTarget = null
                },
                onDismiss = { visitDialogTarget = null }
            )
        }
    }

    // Add Scope Change Annex Dialog (Pro-only guard)
    val annexProj = annexDialogProject
    if (annexProj != null && state.role != AppRole.CLIENTE) {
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
