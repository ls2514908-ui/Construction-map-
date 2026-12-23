package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.model.*
import com.example.data.repository.ConstructionRepository
import com.example.data.repository.NetworkMonitor
import com.example.data.repository.SeedData
import com.example.data.remote.AccountType
import com.example.data.remote.AiAppealVerdict
import com.example.data.remote.AiArbiterService
import com.example.data.remote.AiDisputeVerdict
import com.example.data.remote.PendingProfileOnboarding
import com.example.data.remote.RoleProfileDoc
import com.example.data.remote.UserAccountDoc
import com.example.data.remote.UserProfileRepository
import com.example.util.LocalNotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.hypot

enum class MainTab(val label: String) {
    MAPA("Mapa"),
    OBRAS("Obras"),
    COTIZAR("Cotizar"),
    PERFILES("Perfiles"),
    MI_PERFIL("Mi Perfil")
}

fun tabsForRole(role: AppRole): List<MainTab> = when (role) {
    AppRole.CLIENTE -> listOf(MainTab.MAPA, MainTab.OBRAS, MainTab.PERFILES, MainTab.MI_PERFIL)
    AppRole.CONTRATISTA, AppRole.ARQUITECTO -> listOf(MainTab.MAPA, MainTab.OBRAS, MainTab.COTIZAR, MainTab.PERFILES, MainTab.MI_PERFIL)
}

data class MainUiState(
    val role: AppRole = AppRole.CLIENTE,
    val selectedTab: MainTab = MainTab.MAPA,
    val zones: List<SaltilloZone> = emptyList(),
    val tabulador: List<TabuladorItem> = emptyList(),
    val contractors: List<ContractorProfile> = emptyList(),
    val projects: List<ActiveProject> = emptyList(),
    val clientContacts: List<ClientContact> = emptyList(),
    val syncQueue: List<SyncQueueItem> = emptyList(),
    val offlineStatus: OfflineStatusSummary = OfflineStatusSummary(),
    val termsAccepted: Boolean = false,
    val showTermsDialog: Boolean = false,
    val showSyncSheet: Boolean = false,
    val showContactsSheet: Boolean = false,
    // Push alerts & real-time simulator
    val alerts: List<PushAlert> = emptyList(),
    val activeBannerAlert: PushAlert? = null,
    val showNotificationSheet: Boolean = false,
    val alertCategoryFilter: AlertCategory? = null,
    val osNotificationsEnabled: Boolean = false,
    // Map filters
    val selectedTradeFilter: Trade? = null,
    val onlyHighRatedFilter: Boolean = true,
    val selectedZoneId: String = "z_sanpatricio",
    val destinationZoneId: String = "z_republica",
    val selectedContractorId: String = "c_1",
    val activeProId: String = "c_1", // Switches to c_2 when role == ARQUITECTO
    // Quote draft
    val quoteDraft: QuoteDraft = QuoteDraft(
        lines = listOf(
            QuoteLineItem("ql_1", "t_block", "Muro de block", "m²", 260.0, 260.0, 28.0, "Cemex", 310.0),
            QuoteLineItem("ql_2", "t_aplanado", "Aplanado", "m²", 190.0, 195.0, 56.0, "Cemex", 95.0),
            QuoteLineItem("ql_3", "t_pintura", "Pintura vinílica", "m²", 85.0, 90.0, 56.0, "Comex", 72.0)
        )
    ),
    val quoteClientView: Boolean = false,
    val toastMessage: String? = null,
    // Authenticated account & separated Firestore profiles
    val userAccount: UserAccountDoc? = null,
    val roleProfiles: Map<AccountType, RoleProfileDoc> = emptyMap(),
    val activeAccountType: AccountType = AccountType.CLIENTE,
    val googleEmail: String = "",
    val isProfileSaving: Boolean = false,
    // AI-only autonomous arbiter state (no human admin)
    val showAiArbitrationSheet: Boolean = false,
    val aiArbitrationProjectId: String? = null,
    val aiArbitrationContractorId: String? = null,
    val isAiEvaluating: Boolean = false,
    val lastAiDisputeVerdict: AiDisputeVerdict? = null,
    val lastAiAppealVerdict: AiAppealVerdict? = null,
    val aiErrorMessage: String? = null
) {
    val selectedContractor: ContractorProfile?
        get() = contractors.firstOrNull { it.id == selectedContractorId } ?: contractors.firstOrNull()

    val activePro: ContractorProfile?
        get() = when (role) {
            AppRole.ARQUITECTO -> contractors.firstOrNull { it.isArchitect }
            else -> contractors.firstOrNull { it.id == activeProId && !it.isArchitect } ?: contractors.firstOrNull()
        }

    val filteredMapContractors: List<ContractorProfile>
        get() = contractors.filter { pro ->
            if (pro.suspended) return@filter false
            if (pro.quarantined && role == AppRole.CLIENTE) return@filter false
            if (onlyHighRatedFilter && pro.rating < 4.5) return@filter false
            if (selectedTradeFilter != null && pro.trade != selectedTradeFilter) return@filter false
            true
        }

    val activeClientContact: ClientContact?
        get() = clientContacts.firstOrNull { it.name == "Mariana Garza" } ?: clientContacts.firstOrNull()

    val unreadAlertCount: Int
        get() = alerts.count { !it.isRead }

    val filteredAlerts: List<PushAlert>
        get() = if (alertCategoryFilter == null) alerts else alerts.filter { it.category == alertCategoryFilter }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val networkMonitor = NetworkMonitor(application)
    private val repository = ConstructionRepository(db.dao(), networkMonitor)
    private val profileRepository = UserProfileRepository(application)
    private val aiArbiter = AiArbiterService()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()
    private var hasPromptedTerms = false
    private var bannerDismissJob: Job? = null
    private var disputeTickerJob: Job? = null
    private var accountObserverJob: Job? = null
    private var profilesObserverJob: Job? = null
    private var currentObservedUid: String? = null
    private val notifiedDisputeThresholds = mutableMapOf<String, MutableSet<String>>()

    init {
        LocalNotificationHelper.ensureChannels(application)
        viewModelScope.launch {
            repository.ensureSeeded()
        }
        observeStreams()
        startDisputeCountdownTicker()
    }

    private fun observeStreams() {
        viewModelScope.launch {
            repository.zones.collect { zones ->
                _uiState.update {
                    it.copy(
                        zones = zones,
                        offlineStatus = it.offlineStatus.copy(cachedZonesCount = zones.size)
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.tabulador.collect { items ->
                _uiState.update { it.copy(tabulador = items) }
            }
        }
        viewModelScope.launch {
            repository.contractors.collect { pros ->
                _uiState.update {
                    it.copy(
                        contractors = pros,
                        offlineStatus = it.offlineStatus.copy(cachedContactsCount = pros.size + it.clientContacts.size)
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.clientContacts.collect { clients ->
                _uiState.update {
                    it.copy(
                        clientContacts = clients,
                        offlineStatus = it.offlineStatus.copy(cachedContactsCount = it.contractors.size + clients.size)
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.projects.collect { projects ->
                _uiState.update {
                    it.copy(
                        projects = projects,
                        offlineStatus = it.offlineStatus.copy(cachedProjectsCount = projects.size)
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.allSyncQueue.collect { all ->
                val pending = all.count { it.status != "SYNCED" }
                _uiState.update {
                    it.copy(
                        syncQueue = all,
                        offlineStatus = it.offlineStatus.copy(pendingQueueCount = pending)
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.metaMap.collect { meta ->
                val accepted = meta[ConstructionRepository.KEY_TERMS_ACCEPTED]?.toBoolean() ?: false
                val simOffline = meta[ConstructionRepository.KEY_SIMULATED_OFFLINE]?.toBoolean() ?: false
                val lastSync = meta[ConstructionRepository.KEY_LAST_SYNC]?.toLongOrNull() ?: 0L
                val version = meta[ConstructionRepository.KEY_MAP_VERSION] ?: "v2.4-saltillo"
                val osNotif = meta[ConstructionRepository.KEY_OS_NOTIF_ENABLED]?.toBoolean() ?: false
                _uiState.update {
                    val shouldPrompt = !accepted && !hasPromptedTerms
                    if (shouldPrompt) hasPromptedTerms = true
                    it.copy(
                        termsAccepted = accepted,
                        showTermsDialog = if (shouldPrompt) true else it.showTermsDialog,
                        osNotificationsEnabled = osNotif && LocalNotificationHelper.hasNotificationPermission(getApplication()),
                        offlineStatus = it.offlineStatus.copy(
                            simulatedOffline = simOffline,
                            lastSyncedAtMillis = lastSync,
                            mapCacheVersion = version
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.alerts.collect { list ->
                _uiState.update { it.copy(alerts = list) }
            }
        }
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                _uiState.update {
                    it.copy(offlineStatus = it.offlineStatus.copy(deviceOnline = online))
                }
                if (online && !_uiState.value.offlineStatus.simulatedOffline) {
                    repository.syncPendingChanges()
                }
            }
        }
        viewModelScope.launch {
            repository.isSyncing.collect { syncing ->
                _uiState.update {
                    it.copy(offlineStatus = it.offlineStatus.copy(isSyncing = syncing))
                }
            }
        }
    }

    fun attachAuthenticatedUser(uid: String, email: String, pendingOnboarding: PendingProfileOnboarding?) {
        if (currentObservedUid == uid && pendingOnboarding == null) return
        currentObservedUid = uid
        _uiState.update { it.copy(googleEmail = email) }

        accountObserverJob?.cancel()
        profilesObserverJob?.cancel()

        accountObserverJob = viewModelScope.launch {
            profileRepository.observeAccount(uid).collect { account ->
                if (account != null) {
                    val accountType = account.accountTypeEnum
                    val nextRole = accountType.toAppRole()
                    val allowedTabs = tabsForRole(nextRole)
                    _uiState.update { current ->
                        current.copy(
                            userAccount = account,
                            activeAccountType = accountType,
                            role = nextRole,
                            selectedZoneId = account.zoneId.ifBlank { current.selectedZoneId },
                            selectedTab = if (current.selectedTab in allowedTabs) current.selectedTab else MainTab.MAPA
                        )
                    }
                }
            }
        }
        profilesObserverJob = viewModelScope.launch {
            profileRepository.observeProfiles(uid).collect { profiles ->
                _uiState.update { it.copy(roleProfiles = profiles) }
            }
        }

        if (pendingOnboarding != null) {
            viewModelScope.launch {
                _uiState.update { it.copy(isProfileSaving = true) }
                val nextRole = pendingOnboarding.accountType.toAppRole()
                _uiState.update {
                    it.copy(
                        activeAccountType = pendingOnboarding.accountType,
                        role = nextRole,
                        selectedTab = MainTab.MAPA
                    )
                }
                val result = profileRepository.ensureAccountAndProfile(pendingOnboarding)
                _uiState.update {
                    it.copy(
                        isProfileSaving = false,
                        toastMessage = result.exceptionOrNull()?.let { e -> "Perfil local activo · error nube: ${e.message}" }
                            ?: "Perfil ${pendingOnboarding.accountType.shortLabel} listo"
                    )
                }
            }
        }
    }

    fun detachAuthenticatedUser() {
        currentObservedUid = null
        accountObserverJob?.cancel()
        profilesObserverJob?.cancel()
        _uiState.update {
            it.copy(
                userAccount = null,
                roleProfiles = emptyMap(),
                googleEmail = "",
                activeAccountType = AccountType.CLIENTE,
                role = AppRole.CLIENTE,
                selectedTab = MainTab.MAPA,
                showAiArbitrationSheet = false
            )
        }
    }

    fun switchAccountType(targetType: AccountType) {
        val nextRole = targetType.toAppRole()
        val selectedProId = when (nextRole) {
            AppRole.ARQUITECTO -> _uiState.value.contractors.firstOrNull { it.isArchitect }?.id ?: "c_2"
            AppRole.CONTRATISTA -> _uiState.value.contractors.firstOrNull { !it.isArchitect }?.id ?: "c_1"
            else -> _uiState.value.selectedContractorId
        }
        val allowedTabs = tabsForRole(nextRole)
        _uiState.update {
            it.copy(
                activeAccountType = targetType,
                role = nextRole,
                selectedContractorId = selectedProId,
                selectedTab = if (it.selectedTab in allowedTabs) it.selectedTab else MainTab.MAPA,
                toastMessage = "Cambiaste a perfil ${targetType.shortLabel}"
            )
        }
        viewModelScope.launch {
            profileRepository.switchActiveAccountType(targetType)
        }
    }

    fun saveUserProfile(profile: RoleProfileDoc) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProfileSaving = true) }
            val result = profileRepository.saveProfile(profile)
            _uiState.update {
                it.copy(
                    isProfileSaving = false,
                    selectedZoneId = profile.zoneId.ifBlank { it.selectedZoneId },
                    toastMessage = if (result.isSuccess) {
                        "Perfil ${profile.typeEnum.shortLabel} guardado en la nube"
                    } else {
                        result.exceptionOrNull()?.message ?: "No se pudo guardar el perfil"
                    }
                )
            }
        }
    }

    fun selectTab(tab: MainTab) {
        val allowed = tabsForRole(_uiState.value.role)
        val safeTab = if (tab in allowed) tab else MainTab.MAPA
        _uiState.update { it.copy(selectedTab = safeTab) }
    }

    fun openContractorProfile(contractorId: String) {
        _uiState.update { it.copy(selectedContractorId = contractorId, selectedTab = MainTab.PERFILES) }
    }

    fun selectMapContractor(contractorId: String) {
        _uiState.update { it.copy(selectedContractorId = contractorId) }
    }

    fun setTradeFilter(trade: Trade?) {
        _uiState.update { it.copy(selectedTradeFilter = trade) }
    }

    fun toggleHighRatedFilter() {
        _uiState.update { it.copy(onlyHighRatedFilter = !it.onlyHighRatedFilter) }
    }

    fun setSelectedZone(zoneId: String) {
        _uiState.update { it.copy(selectedZoneId = zoneId) }
    }

    fun setDestinationZone(zoneId: String) {
        _uiState.update { it.copy(destinationZoneId = zoneId) }
    }

    fun setShowTermsDialog(show: Boolean) {
        _uiState.update { it.copy(showTermsDialog = show) }
    }

    fun setShowSyncSheet(show: Boolean) {
        _uiState.update { it.copy(showSyncSheet = show) }
    }

    fun setShowContactsSheet(show: Boolean) {
        _uiState.update { it.copy(showContactsSheet = show) }
    }

    fun setShowNotificationSheet(show: Boolean) {
        _uiState.update { it.copy(showNotificationSheet = show) }
    }

    fun setAlertCategoryFilter(category: AlertCategory?) {
        _uiState.update { it.copy(alertCategoryFilter = category) }
    }

    fun setOsNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setOsNotificationsEnabled(enabled)
            _uiState.update { it.copy(osNotificationsEnabled = enabled) }
        }
    }

    fun dismissBanner() {
        bannerDismissJob?.cancel()
        _uiState.update { it.copy(activeBannerAlert = null) }
    }

    fun markAlertRead(alertId: String) {
        viewModelScope.launch { repository.markAlertRead(alertId) }
    }

    fun markAllAlertsRead() {
        viewModelScope.launch {
            repository.markAllAlertsRead()
            showMessage("Todas las alertas marcadas como leídas")
        }
    }

    fun clearAlertHistory() {
        viewModelScope.launch {
            repository.clearAlerts()
            _uiState.update { it.copy(activeBannerAlert = null) }
            showMessage("Historial de alertas limpiado")
        }
    }

    fun handleAlertAction(alert: PushAlert) {
        dismissBanner()
        viewModelScope.launch { repository.markAlertRead(alert.id) }
        if (alert.targetTabName == "AI_ARBITER") {
            val proj = _uiState.value.projects.firstOrNull { it.id == alert.projectId }
                ?: _uiState.value.projects.firstOrNull { it.status == ProjectStatus.IMPAGO || it.disputeOutcome != null }
            openAiArbitration(proj?.id, proj?.contractorId)
            _uiState.update { it.copy(showNotificationSheet = false) }
        } else {
            _uiState.update { it.copy(selectedTab = MainTab.OBRAS, showNotificationSheet = false) }
        }
    }

    fun openAiArbitration(projectId: String?, contractorId: String?) {
        _uiState.update {
            it.copy(
                showAiArbitrationSheet = true,
                aiArbitrationProjectId = projectId,
                aiArbitrationContractorId = contractorId,
                lastAiDisputeVerdict = null,
                lastAiAppealVerdict = null,
                aiErrorMessage = null
            )
        }
    }

    fun dismissAiArbitrationSheet() {
        _uiState.update { it.copy(showAiArbitrationSheet = false, aiErrorMessage = null) }
    }

    fun requestAiDisputeDecision(project: ActiveProject) {
        if (_uiState.value.isAiEvaluating) return
        val pro = _uiState.value.contractors.firstOrNull { it.id == project.contractorId }
        viewModelScope.launch {
            _uiState.update { it.copy(isAiEvaluating = true, aiErrorMessage = null, lastAiDisputeVerdict = null) }
            val result = aiArbiter.evaluateDispute(project, pro)
            result.onSuccess { verdict ->
                _uiState.update { it.copy(isAiEvaluating = false, lastAiDisputeVerdict = verdict) }
                applyAiDisputeVerdict(project.id, verdict)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAiEvaluating = false,
                        aiErrorMessage = err.message ?: "Error al consultar al Árbitro IA."
                    )
                }
            }
        }
    }

    fun requestAiAppealDecision(contractor: ContractorProfile) {
        if (_uiState.value.isAiEvaluating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAiEvaluating = true, aiErrorMessage = null, lastAiAppealVerdict = null) }
            val result = aiArbiter.evaluateQuarantineAppeal(contractor)
            result.onSuccess { verdict ->
                _uiState.update { it.copy(isAiEvaluating = false, lastAiAppealVerdict = verdict) }
                if (verdict.approveAppeal) {
                    applyAiAppealApproval(contractor.id)
                } else {
                    showMessage("La IA mantuvo la cuarentena para ${contractor.businessName}")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAiEvaluating = false,
                        aiErrorMessage = err.message ?: "Error al evaluar la apelación con IA."
                    )
                }
            }
        }
    }

    fun acceptPilotTerms() {
        viewModelScope.launch {
            repository.acceptTerms()
            _uiState.update {
                it.copy(termsAccepted = true, showTermsDialog = false, toastMessage = "Términos del piloto aceptados")
            }
        }
    }

    fun toggleSimulatedOffline(offline: Boolean) {
        viewModelScope.launch {
            repository.setSimulatedOffline(offline)
            _uiState.update {
                it.copy(
                    toastMessage = if (offline) "Modo obra sin señal activado — Guardado local en Room"
                    else "Conexión restaurada — Sincronizando cambios pendientes"
                )
            }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            val ok = repository.syncPendingChanges()
            _uiState.update {
                it.copy(
                    toastMessage = if (ok) "Sincronización completada con éxito"
                    else "Sin conexión — Los cambios siguen protegidos en local"
                )
            }
        }
    }

    fun refreshOfflineMap() {
        viewModelScope.launch {
            repository.refreshOfflineSaltilloMap()
            _uiState.update {
                it.copy(toastMessage = "Mapa offline de Saltillo actualizado (11 zonas + rutas)")
            }
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun computeRouteDistanceKm(fromZoneId: String, toZoneId: String): Double {
        val zones = _uiState.value.zones
        val a = zones.firstOrNull { it.id == fromZoneId } ?: return 4.2
        val b = zones.firstOrNull { it.id == toZoneId } ?: return 4.2
        if (a.id == b.id) return 1.8
        val raw = hypot((a.mapX - b.mapX).toDouble(), (a.mapY - b.mapY).toDouble()) * 20.0
        val foreignBonus = if (a.isForeign || b.isForeign) 5.5 else 0.0
        return (raw + foreignBonus).coerceIn(1.8, 22.0).let { Math.round(it * 10.0) / 10.0 }
    }

    // Pro actions
    fun updateProAvailability(contractorId: String, status: AvailabilityStatus) {
        val pro = _uiState.value.contractors.firstOrNull { it.id == contractorId } ?: return
        viewModelScope.launch {
            repository.saveContractor(
                pro.copy(availability = status),
                "UPDATE_STATUS",
                "${pro.businessName} → ${status.label}"
            )
            showMessage("Estado actualizado: ${status.label}")
        }
    }

    fun updateProVehicle(contractorId: String, vehicle: VehicleType) {
        val pro = _uiState.value.contractors.firstOrNull { it.id == contractorId } ?: return
        viewModelScope.launch {
            repository.saveContractor(
                pro.copy(vehicle = vehicle),
                "UPDATE_VEHICLE",
                "Vehículo de ${pro.ownerName} → ${vehicle.shortLabel}"
            )
            showMessage("Vehículo activo: ${vehicle.label}")
        }
    }

    fun incrementWhatsappClick(contractorId: String) {
        val pro = _uiState.value.contractors.firstOrNull { it.id == contractorId } ?: return
        viewModelScope.launch {
            repository.saveContractor(
                pro.copy(whatsappClicksTotal = pro.whatsappClicksTotal + 1),
                "TRACK_WA",
                "Clic a WhatsApp en ${pro.businessName}"
            )
        }
    }

    fun addPortfolioOrReel(contractorId: String, isReel: Boolean, title: String, photoUri: String?) {
        val pro = _uiState.value.contractors.firstOrNull { it.id == contractorId } ?: return
        val updated = if (isReel) {
            val newReel = ReelItem(
                id = "r_${UUID.randomUUID().toString().take(6)}",
                contractorId = contractorId,
                title = title.ifBlank { "Avance de obra en ${pro.zoneName}" },
                zoneName = pro.zoneName,
                views = 1,
                likes = 0,
                durationSec = 24,
                imageResKey = pro.avatarResKey,
                customPhotoUri = photoUri
            )
            pro.copy(reels = listOf(newReel) + pro.reels, reelViewsTotal = pro.reelViewsTotal + 1)
        } else {
            val newItem = PortfolioItem(
                id = "p_${UUID.randomUUID().toString().take(6)}",
                title = title.ifBlank { "Obra reciente en ${pro.zoneName}" },
                projectDate = "Dic 2026",
                zoneName = pro.zoneName,
                verifiedInApp = false,
                imageResKey = pro.avatarResKey,
                beforeSummary = "Foto subida como referencia",
                afterSummary = "Pendiente de verificación de obra",
                customPhotoUri = photoUri
            )
            pro.copy(portfolio = listOf(newItem) + pro.portfolio)
        }
        viewModelScope.launch {
            repository.saveContractor(
                updated,
                if (isReel) "ADD_REEL" else "ADD_PORTFOLIO",
                if (isReel) "Nuevo Reel publicado: $title" else "Foto agregada al portafolio: $title"
            )
            showMessage(if (isReel) "Reel guardado (offline-first)" else "Foto agregada al portafolio")
        }
    }

    // Visit Booking
    fun scheduleVisit(
        contractor: ContractorProfile,
        clientZoneId: String,
        isUrgent2h: Boolean,
        paymentMethod: VisitPaymentMethod,
        title: String,
        receiptUri: String?
    ) {
        val client = _uiState.value.activeClientContact
        val zone = _uiState.value.zones.firstOrNull { it.id == clientZoneId }
        val distanceKm = computeRouteDistanceKm(contractor.zoneId, clientZoneId)
        val isForeign = zone?.isForeign == true
        val effectivePayment = if (client?.cashBlocked == true) VisitPaymentMethod.TRANSFERENCIA_PREVIA else paymentMethod
        val fee = calculateVisitFee(contractor.vehicle, distanceKm, contractor.isArchitect, isForeign, isUrgent2h)

        val newProject = ActiveProject(
            id = "pr_${UUID.randomUUID().toString().take(6)}",
            title = title.ifBlank { "Visita de levantamiento (${contractor.trade.label})" },
            clientName = client?.name ?: "Mariana Garza",
            clientZoneId = zone?.id ?: "z_centro",
            clientZoneName = zone?.name ?: "Centro",
            clientPhone = client?.phone ?: "844 102 3344",
            clientReputation = client?.reputation ?: 4.8,
            contractorId = contractor.id,
            contractorName = contractor.businessName,
            trade = contractor.trade,
            vehicle = contractor.vehicle,
            distanceKm = distanceKm,
            isForeign = isForeign,
            isUrgent2h = isUrgent2h,
            visitFeeMxn = fee,
            visitPaymentMethod = effectivePayment,
            receiptPhotoUri = receiptUri,
            quotedSubtotalMxn = if (contractor.isArchitect) 6800.0 else 4200.0,
            includeIva = false,
            quoteHonestSeal = true,
            status = ProjectStatus.VISITA_AGENDADA
        )
        viewModelScope.launch {
            repository.saveProject(newProject, "SCHEDULE_VISIT", "Visita agendada con ${contractor.businessName} (${formatMxn(fee)})")
            _uiState.update {
                it.copy(
                    selectedTab = MainTab.OBRAS,
                    toastMessage = "Visita agendada · ${formatMxn(fee)} (100% bonificable)"
                )
            }
        }
    }

    fun attachVisitReceipt(projectId: String, uri: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        viewModelScope.launch {
            repository.saveProject(
                project.copy(receiptPhotoUri = uri),
                "ATTACH_RECEIPT",
                "Comprobante de transferencia adjunto en ${project.title}"
            )
            emitPushAlert(
                category = AlertCategory.PAYMENT_CONFIRMED,
                severity = AlertSeverity.SUCCESS,
                title = "Comprobante recibido · ${project.clientZoneName}",
                message = "${project.clientName} adjuntó transferencia de ${formatMxnCompact(project.visitFeeMxn)} para iniciar ruta.",
                projectId = project.id,
                zoneName = project.clientZoneName,
                targetTabName = "OBRAS"
            )
            showMessage("Comprobante guardado — Ya puedes activar 'En ruta'")
        }
    }

    fun startRouteToVisit(projectId: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        if (project.visitPaymentMethod == VisitPaymentMethod.TRANSFERENCIA_PREVIA && project.receiptPhotoUri == null) {
            showMessage("Sube el comprobante de transferencia antes de salir")
            return
        }
        viewModelScope.launch {
            repository.saveProject(
                project.copy(status = ProjectStatus.EN_RUTA),
                "EN_RUTA",
                "Contratista en camino a ${project.clientZoneName}"
            )
            showMessage("Estado: En ruta hacia ${project.clientZoneName}")
        }
    }

    fun registerGpsArrival(projectId: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        viewModelScope.launch {
            repository.saveProject(
                project.copy(gpsArrivedAtMillis = System.currentTimeMillis()),
                "GPS_CHECKIN",
                "Llegada GPS registrada en ${project.clientZoneName}"
            )
            emitPushAlert(
                category = AlertCategory.GPS_ARRIVAL,
                severity = AlertSeverity.INFO,
                title = "Llegada GPS confirmada · ${project.clientZoneName}",
                message = "${project.contractorName} llegó al punto. Inicia espera de ${project.waitMinutesLimit} min.",
                projectId = project.id,
                zoneName = project.clientZoneName,
                targetTabName = "OBRAS",
                countdownLabel = "${project.waitMinutesLimit}:00 min"
            )
            showMessage("Llegada GPS registrada — Temporizador de 15 min iniciado")
        }
    }

    fun reportVisitUnpaid(projectId: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        viewModelScope.launch {
            repository.saveProject(
                project.copy(visitUnpaidIncident = true, status = ProjectStatus.IMPAGO),
                "VISIT_UNPAID",
                "Impago en visita reportado para ${project.clientName}"
            )
            repository.updateClientCashBlock(project.clientName, blocked = true, debtFlag = true)
            showMessage("Efectivo desactivado para ${project.clientName} — Solo transferencia previa")
        }
    }

    fun reportContractorNoShow(projectId: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val pro = _uiState.value.contractors.firstOrNull { it.id == project.contractorId }
        viewModelScope.launch {
            repository.saveProject(
                project.copy(
                    contractorNoShowIncident = true,
                    status = ProjectStatus.EN_PAUSA,
                    disputeOutcome = DisputeOutcome.CONTRACTOR_STRIKE
                ),
                "NO_SHOW",
                "No-show reportado para ${project.contractorName}"
            )
            if (pro != null) {
                val nextStrikes = pro.strikes + 1
                repository.saveContractor(
                    pro.copy(strikes = nextStrikes, quarantined = true, rating = (pro.rating - 0.5).coerceAtLeast(3.3)),
                    "STRIKE_PRO",
                    "Strike #$nextStrikes y cuarentena aplicada a ${pro.businessName}"
                )
            }
            showMessage("No-show registrado — Strike y cuarentena aplicados")
        }
    }

    fun confirmBilateralClose(projectId: String, asClient: Boolean) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val updatedClient = if (asClient) true else project.clientConfirmedClose
        val updatedPro = if (!asClient) true else project.contractorConfirmedClose
        val bothDone = updatedClient && updatedPro
        val updated = project.copy(
            clientConfirmedClose = updatedClient,
            contractorConfirmedClose = updatedPro,
            status = if (bothDone) ProjectStatus.CONCLUIDO_PAGADO else project.status
        )
        viewModelScope.launch {
            repository.saveProject(
                updated,
                "BILATERAL_CLOSE",
                if (bothDone) "Obra cerrada y pagada bilateralmente: ${project.title}"
                else "Confirmación parcial de cierre en ${project.title}"
            )
            if (bothDone) {
                val pro = _uiState.value.contractors.firstOrNull { it.id == project.contractorId }
                if (pro != null && pro.activeWorksCount > 0) {
                    repository.saveContractor(
                        pro.copy(activeWorksCount = pro.activeWorksCount - 1, completedWorks = pro.completedWorks + 1),
                        "RELEASE_PRO",
                        "Contratista liberado en mapa tras cierre bilateral"
                    )
                }
            }
            showMessage(if (bothDone) "Cierre bilateral completado — Ambas partes liberadas" else "Confirmación guardada — Falta la otra parte")
        }
    }

    // Scope Change Annexes
    fun addScopeAnnex(
        projectId: String,
        tabuladorItem: TabuladorItem,
        quantity: Double,
        extraDays: Int,
        paymentMethod: VisitPaymentMethod,
        note: String,
        photoUri: String?
    ) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val annex = ScopeChangeAnnex(
            id = "ax_${UUID.randomUUID().toString().take(6)}",
            conceptName = tabuladorItem.concept,
            unit = tabuladorItem.unit,
            quantity = quantity.coerceAtLeast(1.0),
            unitPriceMxn = tabuladorItem.floorPriceMxn,
            extraDays = extraDays,
            paymentMethod = paymentMethod,
            note = note.ifBlank { "Trabajo adicional solicitado en obra" },
            photoUri = photoUri,
            approvedByClient = null,
            paid = false
        )
        viewModelScope.launch {
            repository.saveProject(
                project.copy(annexes = project.annexes + annex),
                "CREATE_ANNEX",
                "Anexo propuesto: ${annex.conceptName} (${formatMxn(annex.totalMxn)})"
            )
            showMessage("Anexo creado — Esperando aprobación bilateral")
        }
    }

    fun respondToAnnex(projectId: String, annexId: String, approve: Boolean) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val updatedAnnexes = project.annexes.map { a ->
            if (a.id == annexId) {
                a.copy(
                    approvedByClient = approve,
                    sealedHash = if (approve) "CM-SLW-${UUID.randomUUID().toString().take(5).uppercase()}" else null
                )
            } else a
        }
        viewModelScope.launch {
            repository.saveProject(
                project.copy(annexes = updatedAnnexes),
                if (approve) "APPROVE_ANNEX" else "REJECT_ANNEX",
                if (approve) "Anexo sellado inmutablemente en ${project.title}" else "Anexo rechazado en ${project.title}"
            )
            showMessage(if (approve) "Anexo aprobado y sellado" else "Anexo rechazado — Se conserva alcance original")
        }
    }

    fun markAnnexPaid(projectId: String, annexId: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val annex = project.annexes.firstOrNull { it.id == annexId }
        val updatedAnnexes = project.annexes.map { a ->
            if (a.id == annexId) a.copy(paid = true) else a
        }
        viewModelScope.launch {
            repository.saveProject(
                project.copy(annexes = updatedAnnexes),
                "PAY_ANNEX",
                "Anexo liquidado en ${project.title}"
            )
            emitPushAlert(
                category = AlertCategory.PAYMENT_CONFIRMED,
                severity = AlertSeverity.SUCCESS,
                title = "Pago de anexo confirmado · ${project.clientZoneName}",
                message = "Se liquidó '${annex?.conceptName ?: "Anexo"}' por ${formatMxnCompact(annex?.totalMxn ?: 0.0)} en pago directo.",
                projectId = project.id,
                zoneName = project.clientZoneName,
                targetTabName = "OBRAS"
            )
            showMessage("Pago directo de anexo confirmado")
        }
    }

    fun openAnnexDispute(projectId: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        notifiedDisputeThresholds[projectId] = mutableSetOf("48H")
        viewModelScope.launch {
            repository.saveProject(
                project.copy(
                    status = ProjectStatus.IMPAGO,
                    disputeOutcome = DisputeOutcome.OPEN_48H,
                    disputeRemainingHours = 48,
                    disputeRemainingMinutes = 0
                ),
                "OPEN_DISPUTE",
                "Disputa 48 h abierta por impago de anexo en ${project.title}"
            )
            emitPushAlert(
                category = AlertCategory.DISPUTE_48H,
                severity = AlertSeverity.WARNING,
                title = "Disputa 48 h abierta · ${project.clientZoneName}",
                message = "Auditoría iniciada entre ${project.clientName} y ${project.contractorName}.",
                projectId = project.id,
                zoneName = project.clientZoneName,
                targetTabName = "AI_ARBITER",
                countdownLabel = "48h 00m rest."
            )
            showMessage("Estado Impago de Anexo — Árbitro IA listo para dictaminar")
        }
    }

    private fun applyAiDisputeVerdict(projectId: String, verdict: AiDisputeVerdict) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val pro = _uiState.value.contractors.firstOrNull { it.id == project.contractorId }
        viewModelScope.launch {
            when (verdict.outcome) {
                DisputeOutcome.CLIENT_DEFAULT_CONFIRMED -> {
                    repository.saveProject(
                        project.copy(disputeOutcome = verdict.outcome, status = ProjectStatus.IMPAGO),
                        "AI_DISPUTE_CLIENT_DEFAULT",
                        "IA confirmó impago de ${project.clientName} (${verdict.confidencePct}%)"
                    )
                    repository.updateClientCashBlock(project.clientName, blocked = true, debtFlag = true)
                    showMessage("Dictamen IA aplicado: efectivo bloqueado para ${project.clientName}")
                }
                DisputeOutcome.CONTRACTOR_STRIKE -> {
                    repository.saveProject(
                        project.copy(disputeOutcome = verdict.outcome, status = ProjectStatus.EN_PAUSA),
                        "AI_DISPUTE_PRO_STRIKE",
                        "IA aplicó strike y cuarentena a ${project.contractorName}"
                    )
                    if (pro != null) {
                        val strikes = pro.strikes + 1
                        val nextRating = (pro.rating - 0.8).coerceAtLeast(3.3)
                        repository.saveContractor(
                            pro.copy(
                                strikes = strikes,
                                rating = nextRating,
                                quarantined = true,
                                suspended = nextRating < 3.5 || strikes >= 3
                            ),
                            "QUARANTINE_PRO",
                            "${pro.businessName} entró en cuarentena por dictamen IA"
                        )
                    }
                    showMessage("Dictamen IA aplicado: strike y cuarentena a ${project.contractorName}")
                }
                DisputeOutcome.SETTLED -> {
                    val paidAnnexes = project.annexes.map { if (it.approvedByClient == true) it.copy(paid = true) else it }
                    repository.saveProject(
                        project.copy(disputeOutcome = verdict.outcome, annexes = paidAnnexes, status = ProjectStatus.CONCLUIDO_PAGADO),
                        "AI_LIFT_BLOCK",
                        "IA cerró disputa por liquidación en ${project.title}"
                    )
                    repository.updateClientCashBlock(project.clientName, blocked = false, debtFlag = false)
                    showMessage("Dictamen IA aplicado: disputa cerrada y bloqueo levantado")
                }
                DisputeOutcome.OPEN_48H -> Unit
            }
        }
    }

    private fun applyAiAppealApproval(contractorId: String) {
        val pro = _uiState.value.contractors.firstOrNull { it.id == contractorId } ?: return
        viewModelScope.launch {
            repository.saveContractor(
                pro.copy(quarantined = false, suspended = false, rating = maxOf(pro.rating, 4.5), availability = AvailabilityStatus.DISPONIBLE),
                "AI_APPEAL_APPROVED",
                "IA aprobó apelación de ${pro.businessName}"
            )
            showMessage("IA aprobó la apelación — ${pro.businessName} vuelve al mapa")
        }
    }

    fun applyInflation(percent: Double) {
        viewModelScope.launch {
            val ok = repository.applyInflationAdjustment(percent)
            showMessage(
                if (ok) "Tabulador piso elevado +${String.format("%.1f", percent)}% (solo al alza)"
                else "El tabulador piso está protegido: solo permite ajustes al alza"
            )
        }
    }

    // Quoter Engine
    fun updateQuoteDraft(transform: (QuoteDraft) -> QuoteDraft) {
        _uiState.update { it.copy(quoteDraft = transform(it.quoteDraft)) }
    }

    fun toggleQuoteClientView(clientView: Boolean) {
        _uiState.update { it.copy(quoteClientView = clientView) }
    }

    fun addQuoteLineFromTabulador(item: TabuladorItem) {
        val draft = _uiState.value.quoteDraft
        val newLine = QuoteLineItem(
            id = "ql_${UUID.randomUUID().toString().take(6)}",
            tabuladorId = item.id,
            concept = item.concept,
            unit = item.unit,
            floorPriceMxn = item.floorPriceMxn,
            enteredLaborPriceMxn = item.floorPriceMxn,
            quantity = 10.0,
            materialBrand = item.defaultMaterialBrand,
            materialUnitCost = item.suggestedMaterialCost
        )
        _uiState.update { it.copy(quoteDraft = draft.copy(lines = draft.lines + newLine)) }
    }

    fun removeQuoteLine(lineId: String) {
        _uiState.update {
            it.copy(quoteDraft = it.quoteDraft.copy(lines = it.quoteDraft.lines.filterNot { l -> l.id == lineId }))
        }
    }

    fun saveQuoteAsProject(subtotalMxn: Double, honestSeal: Boolean) {
        val draft = _uiState.value.quoteDraft
        val pro = _uiState.value.activePro ?: _uiState.value.contractors.firstOrNull() ?: return
        val newProject = ActiveProject(
            id = "pr_${UUID.randomUUID().toString().take(6)}",
            title = draft.projectTitle.ifBlank { "Cotización ${pro.trade.label}" },
            clientName = draft.clientName.ifBlank { "Cliente Saltillo" },
            clientZoneId = "z_sanpatricio",
            clientZoneName = draft.zoneName,
            clientPhone = "844 102 3344",
            clientReputation = 4.9,
            contractorId = pro.id,
            contractorName = pro.businessName,
            trade = pro.trade,
            vehicle = pro.vehicle,
            distanceKm = 4.6,
            isForeign = false,
            isUrgent2h = false,
            visitFeeMxn = draft.visitCreditMxn,
            visitPaymentMethod = VisitPaymentMethod.TRANSFERENCIA_PREVIA,
            quotedSubtotalMxn = subtotalMxn,
            includeIva = draft.includeIva,
            quoteHonestSeal = honestSeal,
            status = ProjectStatus.COTIZADO
        )
        viewModelScope.launch {
            repository.saveProject(newProject, "SAVE_QUOTE", "Cotización guardada: ${newProject.title} (${formatMxn(subtotalMxn)})")
            _uiState.update {
                it.copy(
                    selectedTab = MainTab.OBRAS,
                    toastMessage = "Cotización emitida${if (honestSeal) " con Sello Honesto" else ""} (guardada local)"
                )
            }
        }
    }

    // --- Real-Time Notification Simulation Panel & Ticker ---
    fun simulateGpsArrival(projectId: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val updated = project.copy(
            gpsArrivedAtMillis = System.currentTimeMillis(),
            status = if (project.status == ProjectStatus.VISITA_AGENDADA) ProjectStatus.EN_RUTA else project.status
        )
        viewModelScope.launch {
            repository.saveProject(
                updated,
                "SIM_GPS_ARRIVAL",
                "Simulación GPS: ${project.contractorName} llegó a ${project.clientZoneName}"
            )
            emitPushAlert(
                category = AlertCategory.GPS_ARRIVAL,
                severity = AlertSeverity.INFO,
                title = "GPS: ${project.contractorName} llegó",
                message = "Check-in en Col. ${project.clientZoneName}. Temporizador de espera (${project.waitMinutesLimit} min) iniciado.",
                projectId = project.id,
                zoneName = project.clientZoneName,
                targetTabName = "OBRAS",
                countdownLabel = "${project.waitMinutesLimit}:00 min"
            )
        }
    }

    fun simulatePaymentConfirmation(projectId: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val unpaidAnnex = project.annexes.firstOrNull { it.approvedByClient == true && !it.paid }
        viewModelScope.launch {
            if (unpaidAnnex != null) {
                val updatedAnnexes = project.annexes.map { if (it.id == unpaidAnnex.id) it.copy(paid = true) else it }
                repository.saveProject(
                    project.copy(annexes = updatedAnnexes),
                    "SIM_PAYMENT_ANNEX",
                    "Pago directo de anexo confirmado: ${formatMxnCompact(unpaidAnnex.totalMxn)}"
                )
                emitPushAlert(
                    category = AlertCategory.PAYMENT_CONFIRMED,
                    severity = AlertSeverity.SUCCESS,
                    title = "Pago confirmado · Anexo ${project.clientZoneName}",
                    message = "${project.clientName} liquidó '${unpaidAnnex.conceptName}' (${formatMxnCompact(unpaidAnnex.totalMxn)}) sin intermediación.",
                    projectId = project.id,
                    zoneName = project.clientZoneName,
                    targetTabName = "OBRAS"
                )
            } else {
                repository.saveProject(
                    project.copy(receiptPhotoUri = project.receiptPhotoUri ?: "sim://comprobante_spei_saltillo"),
                    "SIM_PAYMENT_VISIT",
                    "Transferencia previa verificada: ${formatMxnCompact(project.visitFeeMxn)}"
                )
                emitPushAlert(
                    category = AlertCategory.PAYMENT_CONFIRMED,
                    severity = AlertSeverity.SUCCESS,
                    title = "Pago de visita confirmado · ${project.clientZoneName}",
                    message = "SPEI directo por ${formatMxnCompact(project.visitFeeMxn)} recibido (100% bonificable en cotización).",
                    projectId = project.id,
                    zoneName = project.clientZoneName,
                    targetTabName = "OBRAS"
                )
            }
        }
    }

    fun simulateDisputeStep(projectId: String, deltaHours: Int?, setCritical: Boolean = false, openIfClosed: Boolean = true) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val wasOpen = project.disputeOutcome == DisputeOutcome.OPEN_48H || project.status == ProjectStatus.IMPAGO
        if (!wasOpen && !openIfClosed) return

        val (nextHours, nextMins) = when {
            !wasOpen -> 48 to 0
            setCritical -> 1 to 58
            deltaHours != null -> {
                val totalMin = (project.disputeRemainingHours * 60 + project.disputeRemainingMinutes + deltaHours * 60).coerceAtLeast(0)
                (totalMin / 60) to (totalMin % 60)
            }
            else -> project.disputeRemainingHours to project.disputeRemainingMinutes
        }
        val label = "${nextHours}h ${String.format("%02d", nextMins)}m rest."
        val severity = when {
            nextHours == 0 && nextMins == 0 -> AlertSeverity.CRITICAL
            nextHours < 6 -> AlertSeverity.CRITICAL
            else -> AlertSeverity.WARNING
        }
        val title = when {
            !wasOpen -> "Disputa 48 h abierta · ${project.clientZoneName}"
            nextHours == 0 && nextMins == 0 -> "Plazo de 48 h vencido · ${project.clientZoneName}"
            nextHours < 6 -> "Urgente: menos de 6 h · ${project.clientZoneName}"
            else -> "Conteo de disputa actualizado · ${project.clientZoneName}"
        }
        val message = when {
            !wasOpen -> "Auditoría bilateral abierta entre ${project.clientName} y ${project.contractorName}."
            nextHours == 0 && nextMins == 0 -> "El plazo de aclaración cerró. Resuelve en Admin para aplicar bloqueo o levantar sanción."
            nextHours < 6 -> "Quedan $label para resolver el impago en '${project.title}'."
            else -> "Ventana de aclaración en '${project.title}' ajustada a $label."
        }

        viewModelScope.launch {
            repository.saveProject(
                project.copy(
                    status = ProjectStatus.IMPAGO,
                    disputeOutcome = DisputeOutcome.OPEN_48H,
                    disputeRemainingHours = nextHours,
                    disputeRemainingMinutes = nextMins
                ),
                "SIM_DISPUTE_CLOCK",
                "$title ($label)"
            )
            emitPushAlert(
                category = AlertCategory.DISPUTE_48H,
                severity = severity,
                title = title,
                message = message,
                projectId = project.id,
                zoneName = project.clientZoneName,
                targetTabName = "AI_ARBITER",
                countdownLabel = label
            )
        }
    }

    private fun startDisputeCountdownTicker() {
        disputeTickerJob?.cancel()
        disputeTickerJob = viewModelScope.launch {
            while (true) {
                delay(60_000L) // Ticks every real minute
                val openDisputes = _uiState.value.projects.filter {
                    it.disputeOutcome == DisputeOutcome.OPEN_48H &&
                        (it.disputeRemainingHours > 0 || it.disputeRemainingMinutes > 0)
                }
                openDisputes.forEach { proj ->
                    val totalMin = (proj.disputeRemainingHours * 60 + proj.disputeRemainingMinutes - 1).coerceAtLeast(0)
                    val nextH = totalMin / 60
                    val nextM = totalMin % 60
                    repository.saveProject(
                        proj.copy(disputeRemainingHours = nextH, disputeRemainingMinutes = nextM),
                        "DISPUTE_TICK",
                        "Actualización automática de disputa (${nextH}h ${String.format("%02d", nextM)}m)"
                    )
                    val notified = notifiedDisputeThresholds.getOrPut(proj.id) { mutableSetOf() }
                    val label = "${nextH}h ${String.format("%02d", nextM)}m rest."
                    when {
                        totalMin == 0 && notified.add("0H") -> emitPushAlert(
                            AlertCategory.DISPUTE_48H, AlertSeverity.CRITICAL,
                            "Plazo 48 h vencido · ${proj.clientZoneName}",
                            "El Árbitro IA puede emitir dictamen final para '${proj.title}'.",
                            proj.id, proj.clientZoneName, "AI_ARBITER", label
                        )
                        nextH < 6 && notified.add("6H") -> emitPushAlert(
                            AlertCategory.DISPUTE_48H, AlertSeverity.CRITICAL,
                            "Alerta crítica (< 6 h) · ${proj.clientZoneName}",
                            "Quedan $label para revisión del Árbitro IA en '${proj.title}'.",
                            proj.id, proj.clientZoneName, "AI_ARBITER", label
                        )
                        nextH <= 24 && notified.add("24H") -> emitPushAlert(
                            AlertCategory.DISPUTE_48H, AlertSeverity.WARNING,
                            "Mitad de plazo (24 h) · ${proj.clientZoneName}",
                            "Recuerda subir evidencia fotográfica para la IA en '${proj.title}'.",
                            proj.id, proj.clientZoneName, "AI_ARBITER", label
                        )
                    }
                }
            }
        }
    }

    private suspend fun emitPushAlert(
        category: AlertCategory,
        severity: AlertSeverity,
        title: String,
        message: String,
        projectId: String?,
        zoneName: String,
        targetTabName: String,
        countdownLabel: String? = null
    ) {
        val alert = PushAlert(
            id = "al_${UUID.randomUUID().toString().take(8)}",
            category = category,
            severity = severity,
            title = title,
            message = message,
            projectId = projectId,
            zoneName = zoneName,
            targetTabName = targetTabName,
            countdownLabel = countdownLabel,
            createdAtMillis = System.currentTimeMillis(),
            isRead = false
        )
        repository.saveAlert(alert)
        if (_uiState.value.osNotificationsEnabled) {
            LocalNotificationHelper.showSystemNotification(getApplication(), alert)
        }
        _uiState.update { it.copy(activeBannerAlert = alert) }
        bannerDismissJob?.cancel()
        bannerDismissJob = viewModelScope.launch {
            delay(6500L)
            _uiState.update { current ->
                if (current.activeBannerAlert?.id == alert.id) current.copy(activeBannerAlert = null) else current
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        bannerDismissJob?.cancel()
        disputeTickerJob?.cancel()
        accountObserverJob?.cancel()
        profilesObserverJob?.cancel()
        networkMonitor.unregister()
    }
}
