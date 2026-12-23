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
import com.example.data.remote.MediaUploadRepository
import com.example.data.remote.MediaUploadResult
import com.example.data.remote.PendingProfileOnboarding
import com.example.data.remote.RoleProfileDoc
import com.example.data.remote.UserAccountDoc
import com.example.data.remote.UserPostDoc
import com.example.data.remote.UserProfileRepository
import com.example.util.LocalNotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONObject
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
    val localProfilePhotoPaths: Map<AccountType, String> = emptyMap(),
    val activeAccountType: AccountType = AccountType.CLIENTE,
    val googleEmail: String = "",
    val isProfileSaving: Boolean = false,
    // Persistent User Media (Photos, Videos, Reels)
    val userPosts: List<UserMediaPost> = emptyList(),
    val isMediaUploading: Boolean = false,
    val mediaUploadProgress: Float = 0f,
    val mediaErrorMessage: String? = null,
    val profilePhotoError: String? = null,
    // AI-only autonomous arbiter state (no human admin)
    val showAiArbitrationSheet: Boolean = false,
    val aiArbitrationProjectId: String? = null,
    val aiArbitrationContractorId: String? = null,
    val isAiEvaluating: Boolean = false,
    val lastAiDisputeVerdict: AiDisputeVerdict? = null,
    val lastAiAppealVerdict: AiAppealVerdict? = null,
    val aiErrorMessage: String? = null,
    val clientRatings: Map<String, ClientProjectRating> = emptyMap(),
    val visitMeters: Map<String, VisitMeterState> = emptyMap(),
    val paymentProtections: Map<String, PaymentProtectionState> = emptyMap(),
    val startupError: String? = null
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
    // Lazy so Firebase Firestore / Storage / AI Logic are never instantiated during initial map preview render
    private val profileRepository by lazy { UserProfileRepository(getApplication()) }
    private val mediaRepository by lazy { MediaUploadRepository(getApplication()) }
    private val aiArbiter by lazy { AiArbiterService() }

    private val _uiState = MutableStateFlow(
        MainUiState(
            zones = SeedData.saltilloZones,
            tabulador = SeedData.tabuladorItems,
            contractors = SeedData.contractors,
            projects = SeedData.initialProjects,
            clientContacts = SeedData.clientContacts,
            alerts = SeedData.initialAlerts,
            offlineStatus = OfflineStatusSummary(
                cachedZonesCount = SeedData.saltilloZones.size,
                cachedContactsCount = SeedData.contractors.size + SeedData.clientContacts.size,
                cachedProjectsCount = SeedData.initialProjects.size
            )
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()
    private var hasPromptedTerms = false
    private var bannerDismissJob: Job? = null
    private var disputeTickerJob: Job? = null
    private var accountObserverJob: Job? = null
    private var profilesObserverJob: Job? = null
    private var postsObserverJob: Job? = null
    private var currentObservedUid: String? = null
    private val pendingOptimisticProjects = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, ActiveProject>>()
    private val notifiedDisputeThresholds = mutableMapOf<String, MutableSet<String>>()

    init {
        try {
            LocalNotificationHelper.ensureChannels(application)
        } catch (e: Throwable) {
            reportStartupError("Notificaciones: ${e.message ?: e::class.java.simpleName}")
        }
        viewModelScope.launch {
            try {
                repository.ensureSeeded()
            } catch (e: Throwable) {
                reportStartupError("Base de datos local: ${e.message ?: e::class.java.simpleName}")
            }
        }
        observeStreams()
        startDisputeCountdownTicker()
    }

    fun reportStartupError(message: String) {
        _uiState.update { it.copy(startupError = message) }
    }

    fun clearStartupError() {
        _uiState.update { it.copy(startupError = null) }
    }

    private fun observeStreams() {
        viewModelScope.launch {
            try {
                repository.zones.collect { zones ->
                    if (zones.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                zones = zones,
                                offlineStatus = it.offlineStatus.copy(cachedZonesCount = zones.size)
                            )
                        }
                    }
                }
            } catch (e: Throwable) {
                reportStartupError("Error cargando zonas: ${e.message ?: e::class.java.simpleName}")
            }
        }
        viewModelScope.launch {
            try {
                repository.tabulador.collect { items ->
                    if (items.isNotEmpty()) {
                        _uiState.update { it.copy(tabulador = items) }
                    }
                }
            } catch (_: Throwable) { }
        }
        viewModelScope.launch {
            try {
                repository.contractors.collect { pros ->
                    if (pros.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                contractors = pros,
                                offlineStatus = it.offlineStatus.copy(cachedContactsCount = pros.size + it.clientContacts.size)
                            )
                        }
                    }
                }
            } catch (e: Throwable) {
                reportStartupError("Error cargando perfiles: ${e.message ?: e::class.java.simpleName}")
            }
        }
        viewModelScope.launch {
            try {
                repository.clientContacts.collect { clients ->
                    if (clients.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                clientContacts = clients,
                                offlineStatus = it.offlineStatus.copy(cachedContactsCount = it.contractors.size + clients.size)
                            )
                        }
                    }
                }
            } catch (_: Throwable) { }
        }
        viewModelScope.launch {
            try {
                repository.projects.collect { projects ->
                    if (projects.isNotEmpty()) {
                        val now = System.currentTimeMillis()
                        val merged = projects.map { incoming ->
                            val pending = pendingOptimisticProjects[incoming.id]
                            if (pending != null) {
                                val (writtenAt, expected) = pending
                                val matches = incoming.visitUnpaidIncident == expected.visitUnpaidIncident &&
                                    incoming.disputeOutcome == expected.disputeOutcome &&
                                    incoming.clientReputation == expected.clientReputation
                                if (matches || now - writtenAt > 3000L) {
                                    pendingOptimisticProjects.remove(incoming.id)
                                    incoming
                                } else {
                                    expected
                                }
                            } else {
                                incoming
                            }
                        }
                        _uiState.update {
                            it.copy(
                                projects = merged,
                                offlineStatus = it.offlineStatus.copy(cachedProjectsCount = merged.size)
                            )
                        }
                    }
                }
            } catch (_: Throwable) { }
        }
        viewModelScope.launch {
            try {
                repository.allSyncQueue.collect { all ->
                    val pending = all.count { it.status != "SYNCED" }
                    _uiState.update {
                        it.copy(
                            syncQueue = all,
                            offlineStatus = it.offlineStatus.copy(pendingQueueCount = pending)
                        )
                    }
                }
            } catch (_: Throwable) { }
        }
        viewModelScope.launch {
            try {
                repository.metaMap.collect { meta ->
                    val accepted = meta[ConstructionRepository.KEY_TERMS_ACCEPTED]?.toBoolean() ?: false
                    val simOffline = meta[ConstructionRepository.KEY_SIMULATED_OFFLINE]?.toBoolean() ?: false
                    val lastSync = meta[ConstructionRepository.KEY_LAST_SYNC]?.toLongOrNull() ?: 0L
                    val version = meta[ConstructionRepository.KEY_MAP_VERSION] ?: "v2.4-saltillo"
                    val osNotif = meta[ConstructionRepository.KEY_OS_NOTIF_ENABLED]?.toBoolean() ?: false
                    val ratings = repository.decodeProjectRatings(meta)
                    val meters = repository.decodeVisitMeters(meta)
                    val payments = repository.decodePaymentProtections(meta)
                    val persistedDraft = repository.decodeQuoteDraft(meta)
                    _uiState.update {
                        val mergedMeters = it.visitMeters.toMutableMap().apply {
                            meters.forEach { (id, incoming) ->
                                val current = this[id]
                                if (current == null || incoming.updatedAtMillis >= current.updatedAtMillis) {
                                    this[id] = incoming
                                }
                            }
                        }
                        val mergedPayments = it.paymentProtections.toMutableMap().apply {
                            payments.forEach { (id, incoming) ->
                                val current = this[id]
                                if (current == null || incoming.updatedAtMillis >= current.updatedAtMillis) {
                                    this[id] = incoming
                                }
                            }
                        }
                        val mergedDraft = if (
                            persistedDraft != null &&
                            persistedDraft.lines.isNotEmpty() &&
                            persistedDraft.updatedAtMillis >= it.quoteDraft.updatedAtMillis
                        ) {
                            persistedDraft
                        } else {
                            it.quoteDraft
                        }
                        it.copy(
                            termsAccepted = accepted,
                            osNotificationsEnabled = osNotif && LocalNotificationHelper.hasNotificationPermission(getApplication()),
                            clientRatings = ratings,
                            visitMeters = mergedMeters,
                            paymentProtections = mergedPayments,
                            quoteDraft = mergedDraft,
                            offlineStatus = it.offlineStatus.copy(
                                simulatedOffline = simOffline,
                                lastSyncedAtMillis = lastSync,
                                mapCacheVersion = version
                            )
                        )
                    }
                }
            } catch (_: Throwable) { }
        }
        viewModelScope.launch {
            try {
                repository.alerts.collect { list ->
                    _uiState.update { it.copy(alerts = list) }
                }
            } catch (_: Throwable) { }
        }
        viewModelScope.launch {
            try {
                repository.userPosts.collect { posts ->
                    _uiState.update { it.copy(userPosts = posts) }
                }
            } catch (e: Throwable) {
                reportStartupError("Error cargando publicaciones: ${e.message ?: e::class.java.simpleName}")
            }
        }
        viewModelScope.launch {
            try {
                loadLocalProfileBackups()
            } catch (_: Throwable) { }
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
        postsObserverJob?.cancel()

        accountObserverJob = viewModelScope.launch {
            try {
                profileRepository.observeAccount(uid).collect { account ->
                    if (account != null) {
                        val accountType = account.accountTypeEnum
                        val nextRole = accountType.toAppRole()
                        val allowedTabs = tabsForRole(nextRole)
                        _uiState.update { current ->
                            val resolved = resolveCanonicalZone(current.zones, account.zoneId, account.zoneName)
                            val nextZoneId = resolved?.id ?: current.selectedZoneId
                            val nextZoneName = resolved?.name ?: current.quoteDraft.zoneName
                            current.copy(
                                userAccount = account,
                                activeAccountType = accountType,
                                role = nextRole,
                                selectedZoneId = nextZoneId,
                                quoteDraft = current.quoteDraft.copy(zoneName = nextZoneName),
                                selectedTab = if (current.selectedTab in allowedTabs) current.selectedTab else MainTab.MAPA
                            )
                        }
                    }
                }
            } catch (e: Throwable) {
                reportStartupError("Cuenta Firestore: ${e.message ?: e::class.java.simpleName}")
            }
        }
        profilesObserverJob = viewModelScope.launch {
            try {
                profileRepository.observeProfiles(uid).collect { profiles ->
                    if (profiles.isNotEmpty()) {
                        _uiState.update { current ->
                            val merged = current.roleProfiles + profiles
                            val activeProfile = merged[current.activeAccountType]
                            val resolved = if (activeProfile != null) {
                                resolveCanonicalZone(current.zones, activeProfile.zoneId, activeProfile.zoneName)
                            } else null
                            current.copy(
                                roleProfiles = merged,
                                selectedZoneId = resolved?.id ?: current.selectedZoneId,
                                quoteDraft = if (resolved != null) current.quoteDraft.copy(zoneName = resolved.name) else current.quoteDraft
                            )
                        }
                        val activeProfile = _uiState.value.roleProfiles[_uiState.value.activeAccountType]
                        if (activeProfile != null && activeProfile.typeEnum.isContractorSide) {
                            syncActiveProPinWithZone(activeProfile.typeEnum.toAppRole(), activeProfile.zoneId, activeProfile.zoneName)
                        }
                    }
                }
            } catch (e: Throwable) {
                reportStartupError("Perfiles Firestore: ${e.message ?: e::class.java.simpleName}")
            }
        }
        postsObserverJob = viewModelScope.launch {
            try {
                profileRepository.observePosts(uid).collect { cloudPosts ->
                    if (cloudPosts.isNotEmpty()) {
                        val domainPosts = cloudPosts.mapNotNull { doc ->
                            if (doc.mediaUrl.isBlank() || MediaUploadRepository.isTemporaryBlobUrl(doc.mediaUrl)) return@mapNotNull null
                            val existingLocal = _uiState.value.userPosts.firstOrNull { it.id == doc.id }?.localPath
                            UserMediaPost(
                                id = doc.id,
                                ownerId = doc.userId.ifBlank { uid },
                                authorName = doc.authorName,
                                authorRole = AccountType.fromString(doc.authorRole).toAppRole(),
                                type = runCatching { MediaPostType.valueOf(doc.type) }.getOrDefault(MediaPostType.POST),
                                title = doc.title,
                                description = doc.description,
                                mediaUrl = doc.mediaUrl,
                                localPath = existingLocal,
                                mimeType = doc.mimeType,
                                isVideo = doc.isVideo,
                                zoneName = doc.zoneName,
                                durationSec = doc.durationSec,
                                likes = doc.likes,
                                views = doc.views,
                                createdAtMillis = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                                syncState = SyncState.SYNCED,
                                uploadError = null
                            )
                        }
                        if (domainPosts.isNotEmpty()) {
                            repository.upsertUserPosts(domainPosts)
                        }
                    }
                }
            } catch (e: Throwable) {
                _uiState.update { it.copy(mediaErrorMessage = "Error sincronizando publicaciones: ${e.message ?: e::class.java.simpleName}") }
            }
        }

        if (pendingOnboarding != null) {
            viewModelScope.launch {
                try {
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
                } catch (e: Throwable) {
                    _uiState.update {
                        it.copy(
                            isProfileSaving = false,
                            toastMessage = "Error inicializando perfil: ${e.message ?: e::class.java.simpleName}"
                        )
                    }
                }
            }
        }
    }

    fun detachAuthenticatedUser() {
        currentObservedUid = null
        accountObserverJob?.cancel()
        profilesObserverJob?.cancel()
        postsObserverJob?.cancel()
        _uiState.update {
            it.copy(
                userAccount = null,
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
        val currentState = _uiState.value
        val selectedPro = when (nextRole) {
            AppRole.ARQUITECTO -> currentState.contractors.firstOrNull { it.isArchitect }
            AppRole.CONTRATISTA -> currentState.contractors.firstOrNull { it.id == currentState.activeProId && !it.isArchitect }
                ?: currentState.contractors.firstOrNull { !it.isArchitect }
            else -> currentState.contractors.firstOrNull { it.id == currentState.selectedContractorId }
        }
        val selectedProId = selectedPro?.id ?: currentState.selectedContractorId
        val roleProfile = currentState.roleProfiles[targetType]
        val resolvedZone = if (roleProfile != null) {
            resolveCanonicalZone(currentState.zones, roleProfile.zoneId, roleProfile.zoneName)
        } else if (nextRole != AppRole.CLIENTE && selectedPro != null) {
            resolveCanonicalZone(currentState.zones, selectedPro.zoneId, selectedPro.zoneName)
        } else {
            resolveCanonicalZone(currentState.zones, currentState.selectedZoneId, null)
        }
        val allowedTabs = tabsForRole(nextRole)
        _uiState.update {
            it.copy(
                activeAccountType = targetType,
                role = nextRole,
                selectedContractorId = selectedProId,
                activeProId = if (nextRole == AppRole.CONTRATISTA) selectedProId else it.activeProId,
                selectedZoneId = resolvedZone?.id ?: it.selectedZoneId,
                quoteDraft = if (resolvedZone != null) it.quoteDraft.copy(zoneName = resolvedZone.name) else it.quoteDraft,
                selectedTab = if (it.selectedTab in allowedTabs) it.selectedTab else MainTab.MAPA,
                toastMessage = "Cambiaste a perfil ${targetType.shortLabel}"
            )
        }
        if (roleProfile != null && targetType.isContractorSide && resolvedZone != null) {
            syncActiveProPinWithZone(nextRole, resolvedZone.id, resolvedZone.name)
        }
        viewModelScope.launch {
            runCatching { profileRepository.switchActiveAccountType(targetType) }
        }
    }

    fun saveUserProfile(profile: RoleProfileDoc) {
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isProfileSaving = true, profilePhotoError = null) }
                val type = profile.typeEnum
                val resolvedZone = resolveCanonicalZone(_uiState.value.zones, profile.zoneId, profile.zoneName)
                val normalizedProfile = if (resolvedZone != null) {
                    profile.copy(zoneId = resolvedZone.id, zoneName = resolvedZone.name)
                } else {
                    profile
                }
                val localPath = _uiState.value.localProfilePhotoPaths[type].orEmpty()
                // Always persist local backup immediately so edits survive offline/reload
                saveLocalProfileBackup(normalizedProfile, localPath)
                _uiState.update { current ->
                    current.copy(
                        roleProfiles = current.roleProfiles + (type to normalizedProfile),
                        selectedZoneId = resolvedZone?.id ?: normalizedProfile.zoneId.ifBlank { current.selectedZoneId },
                        quoteDraft = if (resolvedZone != null) {
                            current.quoteDraft.copy(zoneName = resolvedZone.name)
                        } else {
                            current.quoteDraft
                        }
                    )
                }
                if (type.isContractorSide && resolvedZone != null) {
                    syncActiveProPinWithZone(type.toAppRole(), resolvedZone.id, resolvedZone.name)
                }

                if (currentObservedUid == null) {
                    _uiState.update {
                        it.copy(
                            isProfileSaving = false,
                            toastMessage = "Perfil ${type.shortLabel} guardado en local. Inicia sesión con Google para sincronizar en Firebase."
                        )
                    }
                    return@launch
                }

                val result = profileRepository.saveProfile(normalizedProfile)
                _uiState.update {
                    it.copy(
                        isProfileSaving = false,
                        toastMessage = if (result.isSuccess) {
                            "Perfil ${type.shortLabel} guardado en Firebase"
                        } else {
                            "Guardado local OK · Error Firestore: ${result.exceptionOrNull()?.message ?: "Sin conexión"}"
                        }
                    )
                }
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        isProfileSaving = false,
                        toastMessage = "Error guardando perfil: ${e.message ?: e::class.java.simpleName}"
                    )
                }
            }
        }
    }

    fun uploadProfilePhoto(profile: RoleProfileDoc, pickedUri: String) {
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isProfileSaving = true, profilePhotoError = null) }
                val type = profile.typeEnum
                when (val upload = mediaRepository.uploadProfilePhoto(pickedUri)) {
                    is MediaUploadResult.ValidationError -> {
                        _uiState.update {
                            it.copy(
                                isProfileSaving = false,
                                profilePhotoError = upload.errorMessage,
                                toastMessage = upload.errorMessage
                            )
                        }
                    }
                    is MediaUploadResult.LocalFallbackWithError -> {
                        saveLocalProfileBackup(profile, upload.localPath)
                        _uiState.update { current ->
                            current.copy(
                                isProfileSaving = false,
                                localProfilePhotoPaths = current.localProfilePhotoPaths + (type to upload.localPath),
                                roleProfiles = current.roleProfiles + (type to profile),
                                profilePhotoError = upload.errorMessage,
                                toastMessage = "Foto guardada localmente (ver aviso de Firebase Storage)"
                            )
                        }
                    }
                    is MediaUploadResult.CloudSuccess -> {
                        val updatedProfile = profile.copy(photoUrl = upload.downloadUrl)
                        saveLocalProfileBackup(updatedProfile, upload.localPath)
                        val saveRes = profileRepository.saveProfile(updatedProfile)
                        _uiState.update { current ->
                            current.copy(
                                isProfileSaving = false,
                                localProfilePhotoPaths = current.localProfilePhotoPaths + (type to upload.localPath),
                                roleProfiles = current.roleProfiles + (type to updatedProfile),
                                profilePhotoError = saveRes.exceptionOrNull()?.let {
                                    "Foto subida a Storage, pero falló guardar URL en Firestore: ${it.message}"
                                },
                                toastMessage = if (saveRes.isSuccess) {
                                    "Foto de perfil guardada permanentemente en Firebase"
                                } else {
                                    "Foto subida · Error guardando URL en Firestore"
                                }
                            )
                        }
                    }
                }
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        isProfileSaving = false,
                        profilePhotoError = "Error subiendo foto: ${e.message ?: e::class.java.simpleName}"
                    )
                }
            }
        }
    }

    fun clearMediaErrors() {
        _uiState.update { it.copy(mediaErrorMessage = null, profilePhotoError = null) }
    }

    fun publishUserMediaPost(
        type: MediaPostType,
        title: String,
        description: String,
        pickedUri: String,
        isVideo: Boolean,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(
                        isMediaUploading = true,
                        mediaUploadProgress = 0.08f,
                        mediaErrorMessage = null
                    )
                }
                val postId = "post_${UUID.randomUUID().toString().take(8)}"
                val activeType = _uiState.value.activeAccountType
                val activeProfile = _uiState.value.roleProfiles[activeType]
                val authorName = activeProfile?.businessName?.ifBlank { activeProfile.fullName }
                    ?.ifBlank { _uiState.value.userAccount?.displayName.orEmpty() }
                    ?.ifBlank { "Usuario Saltillo" }
                    ?: _uiState.value.userAccount?.displayName?.ifBlank { "Usuario Saltillo" }
                    ?: "Usuario Saltillo"
                val zoneName = activeProfile?.zoneName?.ifBlank { "Saltillo" } ?: "Saltillo"

                val uploadResult = mediaRepository.uploadPostMedia(
                    sourceUriString = pickedUri,
                    requestedType = type,
                    postId = postId,
                    onProgress = { progress ->
                        _uiState.update { it.copy(mediaUploadProgress = progress) }
                    }
                )

                when (uploadResult) {
                    is MediaUploadResult.ValidationError -> {
                        _uiState.update {
                            it.copy(
                                isMediaUploading = false,
                                mediaUploadProgress = 0f,
                                mediaErrorMessage = uploadResult.errorMessage
                            )
                        }
                        onComplete(false)
                    }
                    is MediaUploadResult.LocalFallbackWithError -> {
                        val localPost = UserMediaPost(
                            id = postId,
                            ownerId = currentObservedUid ?: "local",
                            authorName = authorName,
                            authorRole = activeType.toAppRole(),
                            type = uploadResult.mediaType,
                            title = title.ifBlank { "Publicación de obra" },
                            description = description,
                            mediaUrl = "", // Never save blob:/ephemeral URI as cloud URL
                            localPath = uploadResult.localPath,
                            mimeType = uploadResult.mimeType,
                            isVideo = uploadResult.isVideo,
                            zoneName = zoneName,
                            durationSec = if (uploadResult.isVideo) 20 else 0,
                            createdAtMillis = System.currentTimeMillis(),
                            syncState = SyncState.LOCAL_ONLY,
                            uploadError = uploadResult.errorMessage
                        )
                        repository.saveUserPost(localPost)
                        _uiState.update {
                            it.copy(
                                isMediaUploading = false,
                                mediaUploadProgress = 0f,
                                mediaErrorMessage = uploadResult.errorMessage,
                                toastMessage = "Publicación guardada en local (falló Firebase Storage)"
                            )
                        }
                        onComplete(true)
                    }
                    is MediaUploadResult.CloudSuccess -> {
                        val postDoc = UserPostDoc(
                            id = postId,
                            userId = currentObservedUid.orEmpty(),
                            authorName = authorName,
                            authorRole = activeType.name,
                            type = uploadResult.mediaType.name,
                            title = title.ifBlank { "Publicación de obra" },
                            description = description,
                            mediaUrl = uploadResult.downloadUrl,
                            mimeType = uploadResult.mimeType,
                            zoneName = zoneName,
                            isVideo = uploadResult.isVideo,
                            durationSec = if (uploadResult.isVideo) 20 else 0,
                            likes = 0,
                            views = 1
                        )
                        val firestoreRes = profileRepository.savePost(postDoc)
                        val finalErr = firestoreRes.exceptionOrNull()?.let {
                            "Archivo subido a Storage, pero falló guardar en Firestore: ${it.message}"
                        }
                        val persistedPost = UserMediaPost(
                            id = postId,
                            ownerId = currentObservedUid ?: "local",
                            authorName = authorName,
                            authorRole = activeType.toAppRole(),
                            type = uploadResult.mediaType,
                            title = title.ifBlank { "Publicación de obra" },
                            description = description,
                            mediaUrl = uploadResult.downloadUrl,
                            localPath = uploadResult.localPath,
                            mimeType = uploadResult.mimeType,
                            isVideo = uploadResult.isVideo,
                            zoneName = zoneName,
                            durationSec = if (uploadResult.isVideo) 20 else 0,
                            views = 1,
                            createdAtMillis = System.currentTimeMillis(),
                            syncState = if (firestoreRes.isSuccess) SyncState.SYNCED else SyncState.PENDING_SYNC,
                            uploadError = finalErr
                        )
                        repository.saveUserPost(persistedPost)
                        _uiState.update {
                            it.copy(
                                isMediaUploading = false,
                                mediaUploadProgress = 0f,
                                mediaErrorMessage = finalErr,
                                toastMessage = if (firestoreRes.isSuccess) {
                                    "${uploadResult.mediaType.label} publicada en Firebase Storage + Firestore"
                                } else {
                                    "Archivo subido · Error guardando en Firestore (respaldo local activo)"
                                }
                            )
                        }
                        onComplete(true)
                    }
                }
            } catch (e: Throwable) {
                val msg = "Error inesperado al publicar: ${e.message ?: e::class.java.simpleName}"
                _uiState.update {
                    it.copy(
                        isMediaUploading = false,
                        mediaUploadProgress = 0f,
                        mediaErrorMessage = msg,
                        toastMessage = msg
                    )
                }
                onComplete(false)
            }
        }
    }

    fun deleteUserMediaPost(post: UserMediaPost) {
        viewModelScope.launch {
            try {
                repository.deleteUserPost(post.id)
                if (currentObservedUid != null && post.syncState == SyncState.SYNCED) {
                    val res = profileRepository.deletePost(post.id)
                    if (res.isFailure) {
                        showMessage("Eliminada en local · Error Firestore: ${res.exceptionOrNull()?.message}")
                        return@launch
                    }
                }
                showMessage("Publicación eliminada")
            } catch (e: Throwable) {
                showMessage("No se pudo eliminar: ${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    private suspend fun saveLocalProfileBackup(profile: RoleProfileDoc, localPhotoPath: String) {
        runCatching {
            val json = JSONObject().apply {
                put("profileType", profile.profileType)
                put("googleEmail", profile.googleEmail)
                put("contactEmail", profile.contactEmail)
                put("phone", profile.phone)
                put("fullName", profile.fullName)
                put("businessName", profile.businessName)
                put("trade", profile.trade)
                put("vehicle", profile.vehicle)
                put("zoneId", profile.zoneId)
                put("zoneName", profile.zoneName)
                put("clabe", profile.clabe)
                put("bio", profile.bio)
                put("photoUrl", profile.photoUrl)
                put("followersCount", profile.followersCount)
                put("projectsCount", profile.projectsCount)
                put("localPhotoPath", localPhotoPath)
            }.toString()
            repository.saveLocalProfileBackup(profile.profileType, json)
        }
    }

    private suspend fun loadLocalProfileBackups() {
        val loadedProfiles = mutableMapOf<AccountType, RoleProfileDoc>()
        val loadedPaths = mutableMapOf<AccountType, String>()
        AccountType.entries.forEach { type ->
            val raw = repository.getLocalProfileBackup(type.name) ?: return@forEach
            runCatching {
                val o = JSONObject(raw)
                val doc = RoleProfileDoc(
                    profileType = type.name,
                    googleEmail = o.optString("googleEmail"),
                    contactEmail = o.optString("contactEmail"),
                    phone = o.optString("phone"),
                    fullName = o.optString("fullName"),
                    businessName = o.optString("businessName"),
                    trade = o.optString("trade", Trade.ALBANILERIA.name),
                    vehicle = o.optString("vehicle", VehicleType.PICKUP_VAN.name),
                    zoneId = o.optString("zoneId", "z_sanpatricio"),
                    zoneName = o.optString("zoneName", "San Patricio"),
                    clabe = o.optString("clabe"),
                    bio = o.optString("bio"),
                    photoUrl = o.optString("photoUrl"),
                    followersCount = o.optInt("followersCount", 0),
                    projectsCount = o.optInt("projectsCount", 0),
                    profileCompleted = true
                )
                loadedProfiles[type] = doc
                val path = o.optString("localPhotoPath")
                if (path.isNotBlank()) loadedPaths[type] = path
            }
        }
        if (loadedProfiles.isNotEmpty() || loadedPaths.isNotEmpty()) {
            _uiState.update { current ->
                current.copy(
                    roleProfiles = loadedProfiles + current.roleProfiles,
                    localProfilePhotoPaths = loadedPaths + current.localProfilePhotoPaths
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
        val zone = resolveCanonicalZone(_uiState.value.zones, zoneId, null)
        _uiState.update { current ->
            current.copy(
                selectedZoneId = zone?.id ?: zoneId,
                destinationZoneId = zone?.id ?: zoneId,
                quoteDraft = if (zone != null) current.quoteDraft.copy(zoneName = zone.name) else current.quoteDraft
            )
        }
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
        viewModelScope.launch {
            runCatching { repository.markAlertRead(alertId) }
                .onFailure { showMessage("No se pudo actualizar la notificación.") }
        }
    }

    fun markAllAlertsRead() {
        viewModelScope.launch {
            runCatching { repository.markAllAlertsRead() }
                .onSuccess { showMessage("Todas las notificaciones marcadas como leídas") }
                .onFailure { showMessage("No se pudieron marcar las notificaciones.") }
        }
    }

    fun clearAlertHistory() {
        viewModelScope.launch {
            runCatching { repository.clearAlerts() }
                .onSuccess {
                    _uiState.update { it.copy(activeBannerAlert = null, alerts = emptyList()) }
                    showMessage("Historial de notificaciones limpiado")
                }
                .onFailure { showMessage("No se pudo limpiar el historial.") }
        }
    }

    fun handleAlertAction(alert: PushAlert) {
        dismissBanner()
        viewModelScope.launch { runCatching { repository.markAlertRead(alert.id) } }
        when (alert.targetTabName) {
            "AI_ARBITER" -> {
                val proj = _uiState.value.projects.firstOrNull { it.id == alert.projectId }
                    ?: _uiState.value.projects.firstOrNull { it.status == ProjectStatus.IMPAGO || it.disputeOutcome != null }
                openAiArbitration(proj?.id, proj?.contractorId)
                _uiState.update { it.copy(showNotificationSheet = false) }
            }
            "PERFILES" -> _uiState.update { it.copy(selectedTab = MainTab.PERFILES, showNotificationSheet = false) }
            else -> _uiState.update { it.copy(selectedTab = MainTab.OBRAS, showNotificationSheet = false) }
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

    private fun resolveCanonicalZone(
        zones: List<SaltilloZone>,
        zoneId: String?,
        zoneName: String?
    ): SaltilloZone? {
        if (!zoneId.isNullOrBlank()) {
            zones.firstOrNull { it.id == zoneId }?.let { return it }
        }
        if (!zoneName.isNullOrBlank()) {
            zones.firstOrNull { it.name.equals(zoneName.trim(), ignoreCase = true) }?.let { return it }
        }
        return null
    }

    private fun syncActiveProPinWithZone(proRole: AppRole, zoneId: String?, zoneName: String?) {
        val current = _uiState.value
        val zone = resolveCanonicalZone(current.zones, zoneId, zoneName) ?: return
        val pro = when (proRole) {
            AppRole.ARQUITECTO -> current.contractors.firstOrNull { it.isArchitect }
            AppRole.CONTRATISTA -> current.contractors.firstOrNull { it.id == current.activeProId && !it.isArchitect }
                ?: current.contractors.firstOrNull { !it.isArchitect }
            else -> null
        } ?: return
        if (pro.zoneId == zone.id &&
            pro.zoneName == zone.name &&
            kotlin.math.abs(pro.mapX - zone.mapX) <= 0.001f &&
            kotlin.math.abs(pro.mapY - zone.mapY) <= 0.001f
        ) {
            return
        }
        val updated = pro.copy(
            zoneId = zone.id,
            zoneName = zone.name,
            mapX = zone.mapX,
            mapY = zone.mapY
        )
        _uiState.update { st ->
            st.copy(contractors = st.contractors.map { if (it.id == updated.id) updated else it })
        }
        viewModelScope.launch {
            runCatching {
                repository.saveContractor(
                    updated,
                    "UPDATE_ZONE",
                    "Zona base de ${updated.businessName} → ${zone.name}"
                )
            }
        }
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

    private fun isProRole(): Boolean {
        val role = _uiState.value.role
        return role == AppRole.CONTRATISTA || role == AppRole.ARQUITECTO
    }

    private fun requireProRole(actionLabel: String): Boolean {
        if (!isProRole()) {
            showMessage("Acción bloqueada: $actionLabel solo está disponible para Contratista o Arquitecto.")
            return false
        }
        return true
    }

    fun updateProZone(contractorId: String, zoneId: String) {
        if (!requireProRole("cambiar zona base")) return
        val current = _uiState.value
        val pro = current.contractors.firstOrNull { it.id == contractorId } ?: return
        val zone = resolveCanonicalZone(current.zones, zoneId, null) ?: return
        val eta = com.example.data.model.estimateEtaMinutes(
            computeRouteDistanceKm(zone.id, current.selectedZoneId),
            pro.vehicle
        )
        val updated = pro.copy(
            zoneId = zone.id,
            zoneName = zone.name,
            mapX = zone.mapX,
            mapY = zone.mapY,
            etaMinutes = eta
        )
        val matchingAccountType = if (pro.isArchitect) AccountType.ARQUITECTO else AccountType.CONTRATISTA
        val existingProfile = current.roleProfiles[matchingAccountType]
        val updatedProfile = existingProfile?.copy(zoneId = zone.id, zoneName = zone.name)
        _uiState.update { st ->
            st.copy(
                contractors = st.contractors.map { if (it.id == updated.id) updated else it },
                roleProfiles = if (updatedProfile != null) st.roleProfiles + (matchingAccountType to updatedProfile) else st.roleProfiles
            )
        }
        viewModelScope.launch {
            repository.saveContractor(
                updated,
                "UPDATE_ZONE",
                "Zona base de ${pro.businessName} → ${zone.name}"
            )
            if (updatedProfile != null) {
                val localPath = _uiState.value.localProfilePhotoPaths[matchingAccountType].orEmpty()
                runCatching { saveLocalProfileBackup(updatedProfile, localPath) }
                if (currentObservedUid != null) {
                    runCatching { profileRepository.saveProfile(updatedProfile) }
                }
            }
            showMessage("Tu ubicación base ahora es ${zone.name} (CP ${zone.postalCode})")
        }
    }

    // Pro actions
    fun updateProAvailability(contractorId: String, status: AvailabilityStatus) {
        if (!requireProRole("actualizar disponibilidad")) return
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
        if (!requireProRole("cambiar vehículo")) return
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

    fun requestService(contractor: ContractorProfile, clientZoneId: String) {
        val zone = resolveCanonicalZone(_uiState.value.zones, clientZoneId, null)
        val zoneLabel = zone?.name ?: "Saltillo"
        incrementWhatsappClick(contractor.id)
        viewModelScope.launch {
            emitPushAlert(
                category = AlertCategory.MESSAGE,
                severity = AlertSeverity.INFO,
                title = "Solicitud enviada · ${contractor.businessName}",
                message = "Tu solicitud de ${contractor.trade.label} en Col. $zoneLabel quedó registrada. Continúa el trato directo por WhatsApp.",
                projectId = null,
                zoneName = zoneLabel,
                targetTabName = "PERFILES"
            )
            showMessage("Solicitud enviada a ${contractor.businessName} (${zoneLabel})")
        }
    }

    fun addPortfolioOrReel(contractorId: String, isReel: Boolean, title: String, photoUri: String?) {
        if (!requireProRole("publicar en estudio profesional")) return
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

    // Visit Booking (Pro-only: Client requests service via WhatsApp)
    fun scheduleVisit(
        contractor: ContractorProfile,
        clientZoneId: String,
        isUrgent2h: Boolean,
        paymentMethod: VisitPaymentMethod,
        title: String,
        receiptUri: String?,
        isRefundableIfHired: Boolean = true
    ) {
        if (!requireProRole("agendar visita técnica")) return
        val client = _uiState.value.activeClientContact
        val zone = _uiState.value.zones.firstOrNull { it.id == clientZoneId }
        val distanceKm = computeRouteDistanceKm(contractor.zoneId, clientZoneId)
        val isForeign = zone?.isForeign == true
        val effectivePayment = if (client?.cashBlocked == true) VisitPaymentMethod.TRANSFERENCIA_PREVIA else paymentMethod
        val fee = calculateVisitFee(contractor.vehicle, distanceKm, contractor.isArchitect, isForeign, isUrgent2h)
        val projectId = "pr_${UUID.randomUUID().toString().take(6)}"
        val meter = VisitMeterState(
            projectId = projectId,
            verificationPin = generateVisitPin(projectId),
            isRefundableIfHired = isRefundableIfHired,
            quoteDecision = QuoteDecision.PENDIENTE
        )

        val newProject = ActiveProject(
            id = projectId,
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
        _uiState.update {
            it.copy(
                selectedTab = MainTab.OBRAS,
                visitMeters = it.visitMeters + (projectId to meter),
                toastMessage = "Visita agendada · ${formatMxn(fee)} · PIN ${meter.verificationPin} (${if (isRefundableIfHired) "100% bonificable" else "no bonificable"})"
            )
        }
        viewModelScope.launch {
            try {
                repository.saveVisitMeter(meter)
                repository.saveProject(newProject, "SCHEDULE_VISIT", "Visita agendada con ${contractor.businessName} (${formatMxn(fee)})")
            } catch (e: Throwable) {
                showMessage("Error agendando visita: ${e.message ?: e::class.java.simpleName}")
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
        if (!requireProRole("iniciar ruta")) return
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
        if (!requireProRole("registrar llegada GPS")) return
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val now = System.currentTimeMillis()
        val updated = project.copy(gpsArrivedAtMillis = now)
        _uiState.update { current ->
            current.copy(
                projects = current.projects.map { if (it.id == projectId) updated else it },
                toastMessage = "Llegada GPS registrada — Ventana de espera de ${project.waitMinutesLimit} min iniciada"
            )
        }
        viewModelScope.launch {
            try {
                repository.saveProject(
                    updated,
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
            } catch (e: Throwable) {
                showMessage("Error registrando llegada GPS: ${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    private fun currentVisitMeter(projectId: String): VisitMeterState {
        return _uiState.value.visitMeters[projectId]
            ?: VisitMeterState(
                projectId = projectId,
                verificationPin = generateVisitPin(projectId)
            )
    }

    private fun persistVisitMeter(meter: VisitMeterState, toast: String? = null) {
        _uiState.update { current ->
            current.copy(
                visitMeters = current.visitMeters + (meter.projectId to meter),
                toastMessage = toast ?: current.toastMessage
            )
        }
        viewModelScope.launch {
            try {
                repository.saveVisitMeter(meter)
            } catch (e: Throwable) {
                showMessage("Error guardando taxímetro: ${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    private fun recalculateAndSaveProjectVisitFee(project: ActiveProject, meter: VisitMeterState, nowMillis: Long = System.currentTimeMillis()) {
        val pro = _uiState.value.contractors.firstOrNull { it.id == project.contractorId }
        val blocks = meter.billed30MinBlocks(nowMillis)
        val breakdown = calculateVisitBreakdown(
            vehicle = project.vehicle,
            distanceKm = project.distanceKm,
            isArchitect = pro?.isArchitect == true || project.trade == Trade.ARQUITECTURA,
            isForeign = project.isForeign,
            isUrgent2h = project.isUrgent2h,
            blocks30Min = blocks
        )
        val updated = project.copy(visitFeeMxn = breakdown.totalMxn)
        _uiState.update { current ->
            current.copy(projects = current.projects.map { if (it.id == project.id) updated else it })
        }
        viewModelScope.launch {
            try {
                repository.saveProject(
                    updated,
                    "UPDATE_VISIT_FEE",
                    "Tarifa de visita actualizada (${blocks} bloque(s) 30 min): ${formatMxn(breakdown.totalMxn)}"
                )
            } catch (_: Throwable) { }
        }
    }

    fun verifyVisitPinAndStartTimer(projectId: String, enteredPin: String) {
        if (!requireProRole("validar PIN e iniciar cronómetro")) return
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val meter = currentVisitMeter(projectId)
        val clean = enteredPin.filter { it.isDigit() }.take(4)
        if (clean.length != 4) {
            showMessage("Ingresa el PIN de 4 dígitos del cliente.")
            return
        }
        if (clean != meter.verificationPin) {
            showMessage("PIN incorrecto. Verifica los 4 dígitos con el cliente.")
            return
        }
        val now = System.currentTimeMillis()
        val updatedMeter = meter.copy(
            pinVerifiedAtMillis = meter.pinVerifiedAtMillis ?: now,
            timerRunning = true,
            lastStartedAtMillis = now,
            extra30MinBlocksOverride = maxOf(meter.extra30MinBlocksOverride, 1),
            updatedAtMillis = now
        )
        persistVisitMeter(updatedMeter, "PIN validado — Cronómetro en vivo iniciado (bloque de 30 min activo)")
        recalculateAndSaveProjectVisitFee(project, updatedMeter, now)
    }

    fun toggleVisitTimerRunning(projectId: String) {
        if (!requireProRole("controlar cronómetro de visita")) return
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val meter = currentVisitMeter(projectId)
        if (meter.pinVerifiedAtMillis == null) {
            showMessage("Valida primero el PIN de 4 dígitos del cliente para iniciar el cronómetro.")
            return
        }
        val now = System.currentTimeMillis()
        val updatedMeter = if (meter.timerRunning) {
            meter.copy(
                timerRunning = false,
                accumulatedSeconds = meter.currentElapsedSeconds(now),
                lastStartedAtMillis = null,
                updatedAtMillis = now
            )
        } else {
            meter.copy(
                timerRunning = true,
                lastStartedAtMillis = now,
                updatedAtMillis = now
            )
        }
        persistVisitMeter(
            updatedMeter,
            if (updatedMeter.timerRunning) "Cronómetro reanudado" else "Cronómetro en pausa"
        )
        recalculateAndSaveProjectVisitFee(project, updatedMeter, now)
    }

    fun addVisitHalfHourBlock(projectId: String) {
        if (!requireProRole("sumar bloque de 30 min")) return
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val meter = currentVisitMeter(projectId)
        if (meter.pinVerifiedAtMillis == null) {
            showMessage("Valida primero el PIN de 4 dígitos del cliente.")
            return
        }
        val now = System.currentTimeMillis()
        val nextBlocks = meter.billed30MinBlocks(now) + 1
        val updatedMeter = meter.copy(
            extra30MinBlocksOverride = nextBlocks,
            updatedAtMillis = now
        )
        persistVisitMeter(updatedMeter, "Bloque #$nextBlocks de 30 min agregado al taxímetro")
        recalculateAndSaveProjectVisitFee(project, updatedMeter, now)
    }

    fun toggleVisitBonusRefundable(projectId: String, refundable: Boolean) {
        if (!requireProRole("configurar bonificación de visita")) return
        val meter = currentVisitMeter(projectId)
        val updatedMeter = meter.copy(
            isRefundableIfHired = refundable,
            updatedAtMillis = System.currentTimeMillis()
        )
        persistVisitMeter(
            updatedMeter,
            if (refundable) "Visita marcada: SÍ (100% bonificable si contrata)"
            else "Visita marcada: NO bonificable (cargo fijo)"
        )
    }

    fun setVisitQuoteDecision(projectId: String, decision: QuoteDecision) {
        if (!requireProRole("actualizar resultado de cotización")) return
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val meter = currentVisitMeter(projectId)
        val now = System.currentTimeMillis()
        val shouldStopTimer = decision != QuoteDecision.PENDIENTE && meter.timerRunning
        val updatedMeter = meter.copy(
            quoteDecision = decision,
            timerRunning = if (shouldStopTimer) false else meter.timerRunning,
            accumulatedSeconds = if (shouldStopTimer) meter.currentElapsedSeconds(now) else meter.accumulatedSeconds,
            lastStartedAtMillis = if (shouldStopTimer) null else meter.lastStartedAtMillis,
            updatedAtMillis = now
        )
        val message = when (decision) {
            QuoteDecision.ACEPTADA ->
                if (updatedMeter.isRefundableIfHired) "Cliente contrató — Visita 100% bonificada en la obra"
                else "Cliente contrató — Visita registrada como no bonificable"
            QuoteDecision.RECHAZADA ->
                "Cotización rechazada — La visita queda cobrada SIN reembolso (${formatMxn(project.visitFeeMxn)})"
            QuoteDecision.PENDIENTE -> "Estado de cotización: pendiente"
        }
        persistVisitMeter(updatedMeter, message)
        recalculateAndSaveProjectVisitFee(project, updatedMeter, now)
    }

    fun reportClientNoShowOrUnpaid(projectId: String) {
        if (!requireProRole("reportar 'Cliente no se presentó / Sin pago'")) return
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val meter = currentVisitMeter(projectId)
        val now = System.currentTimeMillis()
        val updatedMeter = meter.copy(
            noShowReported = true,
            timerRunning = false,
            accumulatedSeconds = meter.currentElapsedSeconds(now),
            lastStartedAtMillis = null,
            updatedAtMillis = now
        )
        val updatedProject = project.copy(
            visitUnpaidIncident = true,
            status = ProjectStatus.IMPAGO,
            clientReputation = (project.clientReputation - 0.5).coerceAtLeast(1.0)
        )
        pendingOptimisticProjects[projectId] = now to updatedProject
        _uiState.update { current ->
            current.copy(
                projects = current.projects.map { if (it.id == projectId) updatedProject else it },
                visitMeters = current.visitMeters + (projectId to updatedMeter),
                toastMessage = "Reporte aplicado: 'Cliente no se presentó / Sin pago' en reputación de ${project.clientName} (${String.format("%.1f", updatedProject.clientReputation)}★)"
            )
        }
        viewModelScope.launch {
            try {
                repository.saveVisitMeter(updatedMeter)
                repository.saveProject(
                    updatedProject,
                    "CLIENT_NOSHOW_UNPAID",
                    "Cliente no se presentó / Sin pago reportado para ${project.clientName}"
                )
                repository.reportClientNoShowReputation(project.clientName, penaltyStars = 0.5)
                emitPushAlert(
                    category = AlertCategory.DISPUTE_48H,
                    severity = AlertSeverity.WARNING,
                    title = "Incidencia en visita · ${project.clientZoneName}",
                    message = "Se registró 'Cliente no se presentó / Sin pago' en reputación de ${project.clientName}.",
                    projectId = project.id,
                    zoneName = project.clientZoneName,
                    targetTabName = "OBRAS"
                )
            } catch (e: Throwable) {
                showMessage("Error registrando reporte: ${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    fun reportVisitUnpaid(projectId: String) {
        reportClientNoShowOrUnpaid(projectId)
    }

    fun reportContractorNoShow(projectId: String) {
        if (isProRole()) {
            showMessage("Acción bloqueada: solo el Cliente puede reportar un no-show del profesional.")
            return
        }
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
        if (!asClient && !requireProRole("confirmar cierre (Pro)")) return
        if (asClient && isProRole()) {
            showMessage("Acción bloqueada: usa 'Cerrar (Pro)' desde tu rol profesional.")
            return
        }
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        if (project.isCloseFrozenByDispute) {
            showMessage("Cierre definitivo congelado: existe una disputa 48 h activa en ${project.title}.")
            return
        }
        val updatedClient = if (asClient) true else project.clientConfirmedClose
        val updatedPro = if (!asClient) true else project.contractorConfirmedClose
        val bothDone = updatedClient && updatedPro
        val updated = project.copy(
            clientConfirmedClose = updatedClient,
            contractorConfirmedClose = updatedPro,
            status = if (bothDone) ProjectStatus.CONCLUIDO_PAGADO else project.status
        )
        viewModelScope.launch {
            try {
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
            } catch (e: Throwable) {
                showMessage("Error al guardar confirmación: ${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    fun confirmClientPayment(projectId: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val folio = computeQuoteIntegrityHash(project)
        val hasUnpaidApproved = project.annexes.any { it.approvedByClient == true && !it.paid }
        val updatedAnnexes = if (hasUnpaidApproved) {
            project.annexes.map { if (it.approvedByClient == true) it.copy(paid = true) else it }
        } else {
            project.annexes
        }
        val updated = project.copy(
            annexes = updatedAnnexes,
            // Never finalize close if dispute 48 h is active
            status = if (project.isCloseFrozenByDispute) project.status else project.status
        )
        viewModelScope.launch {
            try {
                repository.saveProject(
                    updated,
                    "CLIENT_CONFIRM_PAYMENT",
                    "Pago directo confirmado por cliente · Folio $folio"
                )
                emitPushAlert(
                    category = AlertCategory.PAYMENT_CONFIRMED,
                    severity = AlertSeverity.SUCCESS,
                    title = "Pago directo confirmado · ${project.clientZoneName}",
                    message = "Folio $folio · ${formatMxn(project.grandTotalMxn)} (${project.quoteLineItemsCountLabel}).",
                    projectId = project.id,
                    zoneName = project.clientZoneName,
                    targetTabName = "OBRAS"
                )
                showMessage(
                    if (project.isCloseFrozenByDispute) {
                        "Pago registrado (Folio $folio). El cierre definitivo sigue congelado por disputa 48 h activa."
                    } else {
                        "Pago directo confirmado · Folio $folio (${formatMxn(project.grandTotalMxn)})"
                    }
                )
            } catch (e: Throwable) {
                showMessage("Error confirmando pago: ${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    private fun currentPaymentProtection(project: ActiveProject): PaymentProtectionState {
        return _uiState.value.paymentProtections[project.id]
            ?: PaymentProtectionState(
                projectId = project.id,
                method = project.visitPaymentMethod
            )
    }

    private fun persistPaymentProtection(payment: PaymentProtectionState, toast: String) {
        _uiState.update { current ->
            current.copy(
                paymentProtections = current.paymentProtections + (payment.projectId to payment),
                toastMessage = toast
            )
        }
        viewModelScope.launch {
            try {
                repository.savePaymentProtection(payment)
            } catch (e: Throwable) {
                showMessage("Error guardando pago bilateral: ${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    fun confirmClientCashDelivered(projectId: String) {
        if (isProRole()) {
            showMessage("Acción bloqueada: solo el Cliente puede confirmar 'Entregué efectivo'.")
            return
        }
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val current = currentPaymentProtection(project)
        val now = System.currentTimeMillis()
        val zone = _uiState.value.zones.firstOrNull { it.id == project.clientZoneId }
        val bothDone = current.proCashReceived
        val receiptFolio = if (bothDone) current.receiptFolio ?: generateReceiptFolio(project.id, now) else current.receiptFolio
        val updated = current.copy(
            method = VisitPaymentMethod.EFECTIVO_AL_LLEGAR,
            clientCashDelivered = true,
            clientCashDeliveredAtMillis = now,
            receiptFolio = receiptFolio,
            receiptAmountMxn = if (bothDone) project.grandTotalMxn else current.receiptAmountMxn,
            receiptTimestampMillis = if (bothDone) now else current.receiptTimestampMillis,
            receiptGpsLabel = if (bothDone) zoneGpsLabel(zone, project.clientZoneName) else current.receiptGpsLabel,
            updatedAtMillis = now
        )
        persistPaymentProtection(
            updated,
            if (bothDone) "Doble confirmación completada · Recibo digital $receiptFolio emitido"
            else "Entrega registrada ('Entregué efectivo') — Falta confirmación del profesional"
        )
        if (bothDone) {
            viewModelScope.launch {
                runCatching {
                    emitPushAlert(
                        category = AlertCategory.PAYMENT_CONFIRMED,
                        severity = AlertSeverity.SUCCESS,
                        title = "Recibo digital emitido · ${project.clientZoneName}",
                        message = "Efectivo confirmado por ambas partes · Folio $receiptFolio (${formatMxn(project.grandTotalMxn)}).",
                        projectId = project.id,
                        zoneName = project.clientZoneName,
                        targetTabName = "OBRAS"
                    )
                }
            }
        }
    }

    fun confirmProCashReceived(projectId: String) {
        if (!requireProRole("confirmar 'Efectivo recibido'")) return
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val meter = currentVisitMeter(projectId)
        if (meter.pinVerifiedAtMillis == null) {
            showMessage("Valida primero el PIN de 4 dígitos del cliente antes de confirmar 'Efectivo recibido'.")
            return
        }
        val current = currentPaymentProtection(project)
        val now = System.currentTimeMillis()
        val zone = _uiState.value.zones.firstOrNull { it.id == project.clientZoneId }
        val bothDone = current.clientCashDelivered
        val receiptFolio = if (bothDone) current.receiptFolio ?: generateReceiptFolio(project.id, now) else current.receiptFolio
        val updated = current.copy(
            method = VisitPaymentMethod.EFECTIVO_AL_LLEGAR,
            proCashReceived = true,
            proCashReceivedAtMillis = now,
            receiptFolio = receiptFolio,
            receiptAmountMxn = if (bothDone) project.grandTotalMxn else current.receiptAmountMxn,
            receiptTimestampMillis = if (bothDone) now else current.receiptTimestampMillis,
            receiptGpsLabel = if (bothDone) zoneGpsLabel(zone, project.clientZoneName) else current.receiptGpsLabel,
            updatedAtMillis = now
        )
        persistPaymentProtection(
            updated,
            if (bothDone) "Doble confirmación completada · Recibo digital $receiptFolio emitido"
            else "Recepción registrada ('Efectivo recibido') — Falta confirmación del cliente"
        )
        if (bothDone) {
            viewModelScope.launch {
                runCatching {
                    emitPushAlert(
                        category = AlertCategory.PAYMENT_CONFIRMED,
                        severity = AlertSeverity.SUCCESS,
                        title = "Recibo digital emitido · ${project.clientZoneName}",
                        message = "Efectivo confirmado por ambas partes · Folio $receiptFolio (${formatMxn(project.grandTotalMxn)}).",
                        projectId = project.id,
                        zoneName = project.clientZoneName,
                        targetTabName = "OBRAS"
                    )
                }
            }
        }
    }

    fun submitTransferProof(
        projectId: String,
        proofUri: String?,
        amountText: String,
        reference: String
    ): TransferValidationResult {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId }
            ?: return TransferValidationResult.Invalid("Obra no encontrada.")
        val validation = validateTransferInput(
            amountText = amountText,
            proofUri = proofUri,
            pendingBalanceMxn = project.grandTotalMxn
        )
        if (validation is TransferValidationResult.Invalid) {
            showMessage(validation.message)
            return validation
        }
        val valid = validation as TransferValidationResult.Valid
        val now = System.currentTimeMillis()
        val zone = _uiState.value.zones.firstOrNull { it.id == project.clientZoneId }
        val current = currentPaymentProtection(project)
        val cleanRef = reference.trim().take(60)
        val folio = current.receiptFolio ?: generateReceiptFolio(project.id, now)
        val updated = current.copy(
            method = VisitPaymentMethod.TRANSFERENCIA_PREVIA,
            transferProofUri = proofUri,
            transferAmountMxn = valid.amountMxn,
            transferReference = cleanRef,
            transferStatus = TransferStatus.COMPROBANTE_ENVIADO,
            transferMismatchWarning = valid.mismatchWarning,
            transferSentAtMillis = now,
            receiptFolio = folio,
            receiptAmountMxn = valid.amountMxn,
            receiptTimestampMillis = now,
            receiptGpsLabel = zoneGpsLabel(zone, project.clientZoneName),
            updatedAtMillis = now
        )
        val updatedProject = project.copy(receiptPhotoUri = proofUri)
        _uiState.update { state ->
            state.copy(
                projects = state.projects.map { if (it.id == projectId) updatedProject else it },
                paymentProtections = state.paymentProtections + (projectId to updated),
                toastMessage = if (valid.mismatchWarning != null) {
                    "Comprobante enviado (${formatMxn(valid.amountMxn)}) · Revisa el aviso de diferencia de saldo"
                } else {
                    "Comprobante enviado (${formatMxn(valid.amountMxn)}) · Folio $folio"
                }
            )
        }
        viewModelScope.launch {
            try {
                repository.savePaymentProtection(updated)
                repository.saveProject(
                    updatedProject,
                    "TRANSFER_PROOF_SENT",
                    "Comprobante enviado por ${formatMxn(valid.amountMxn)}${if (cleanRef.isNotBlank()) " · Ref: $cleanRef" else ""}"
                )
                emitPushAlert(
                    category = AlertCategory.PAYMENT_CONFIRMED,
                    severity = if (valid.mismatchWarning != null) AlertSeverity.WARNING else AlertSeverity.SUCCESS,
                    title = "Comprobante enviado · ${project.clientZoneName}",
                    message = "Transferencia de ${formatMxn(valid.amountMxn)}${if (cleanRef.isNotBlank()) " (Ref. $cleanRef)" else ""} · Folio $folio.",
                    projectId = project.id,
                    zoneName = project.clientZoneName,
                    targetTabName = "OBRAS"
                )
            } catch (e: Throwable) {
                showMessage("Error guardando comprobante: ${e.message ?: e::class.java.simpleName}")
            }
        }
        return valid
    }

    fun submitClientRating(projectId: String, stars: Int, comment: String) {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        val payment = _uiState.value.paymentProtections[projectId]
        if (!payment.hasVerifiedPaymentForRating()) {
            showMessage("Calificación bloqueada: primero confirma el pago o sube un comprobante válido (monto > $0 MXN).")
            return
        }
        val clampedStars = stars.coerceIn(1, 5)
        val cleanComment = comment.trim().take(280)
        val rating = ClientProjectRating(
            projectId = projectId,
            stars = clampedStars,
            comment = cleanComment,
            createdAtMillis = System.currentTimeMillis()
        )
        _uiState.update { current ->
            current.copy(
                clientRatings = current.clientRatings + (projectId to rating),
                toastMessage = "Calificación guardada ($clampedStars★) para ${project.contractorName}"
            )
        }
        viewModelScope.launch {
            try {
                repository.saveProjectRating(rating)
            } catch (e: Throwable) {
                showMessage("Error guardando calificación: ${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    // Scope Change Annexes (Pro-only creation)
    fun addScopeAnnex(
        projectId: String,
        tabuladorItem: TabuladorItem,
        quantity: Double,
        extraDays: Int,
        paymentMethod: VisitPaymentMethod,
        note: String,
        photoUri: String?
    ) {
        if (!requireProRole("agregar anexo de cambio de alcance")) return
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
        openProjectDispute(projectId, "")
    }

    fun openProjectDisputeWithEvidence(
        projectId: String,
        selectedTags: List<String>,
        reasonNote: String,
        photoUris: List<String>
    ): Boolean {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return false
        val validPhotos = photoUris.filter { it.isNotBlank() }
        if (validPhotos.isEmpty()) {
            showMessage("Adjunta al menos 1 foto de evidencia para enviar la Disputa 48 h.")
            return false
        }
        val tagPrefix = if (selectedTags.isNotEmpty()) "[${selectedTags.joinToString(", ")}] " else ""
        val combinedNote = (tagPrefix + reasonNote.trim()).trim().take(280)
        openProjectDisputeInternal(
            project = project,
            reasonNote = combinedNote,
            evidenceUri = validPhotos.first()
        )
        return true
    }

    fun openProjectDispute(projectId: String, reasonNote: String = "") {
        val project = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return
        openProjectDisputeInternal(project = project, reasonNote = reasonNote, evidenceUri = null)
    }

    private fun openProjectDisputeInternal(
        project: ActiveProject,
        reasonNote: String,
        evidenceUri: String?
    ) {
        val projectId = project.id
        val folio = computeQuoteIntegrityHash(project)
        val cleanNote = reasonNote.trim().take(280)
        val disputedProject = project.copy(
            status = ProjectStatus.IMPAGO,
            disputeOutcome = DisputeOutcome.OPEN_48H,
            disputeRemainingHours = 48,
            disputeRemainingMinutes = 0,
            clientEvidenceNote = cleanNote.ifBlank { project.clientEvidenceNote },
            clientEvidenceUri = evidenceUri ?: project.clientEvidenceUri
        )
        notifiedDisputeThresholds[projectId] = mutableSetOf("48H")
        pendingOptimisticProjects[projectId] = System.currentTimeMillis() to disputedProject
        _uiState.update { current ->
            current.copy(
                projects = current.projects.map { if (it.id == projectId) disputedProject else it },
                toastMessage = "Disputa 48 h activa — Cierre definitivo congelado (Folio $folio)"
            )
        }
        viewModelScope.launch {
            try {
                repository.saveProject(
                    disputedProject,
                    "OPEN_DISPUTE",
                    "Disputa 48 h abierta (cierre congelado) · Folio $folio en ${project.title}"
                )
                emitPushAlert(
                    category = AlertCategory.DISPUTE_48H,
                    severity = AlertSeverity.WARNING,
                    title = "Disputa 48 h abierta · ${project.clientZoneName}",
                    message = "Cierre definitivo congelado (Folio $folio) entre ${project.clientName} y ${project.contractorName}.",
                    projectId = project.id,
                    zoneName = project.clientZoneName,
                    targetTabName = "AI_ARBITER",
                    countdownLabel = "48h 00m rest."
                )
            } catch (e: Throwable) {
                showMessage("Error abriendo disputa 48 h: ${e.message ?: e::class.java.simpleName}")
            }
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

    // Quoter Engine (Strictly Role-Separated)
    private fun persistQuoteDraft(updated: QuoteDraft, toast: String? = null) {
        val stamped = updated.copy(updatedAtMillis = System.currentTimeMillis())
        _uiState.update { current ->
            current.copy(
                quoteDraft = stamped,
                toastMessage = toast ?: current.toastMessage
            )
        }
        viewModelScope.launch {
            try {
                repository.saveQuoteDraft(stamped)
            } catch (e: Throwable) {
                showMessage("Error guardando cotización local: ${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    fun updateQuoteDraft(transform: (QuoteDraft) -> QuoteDraft) {
        if (!requireProRole("editar partidas, cantidades o precios de la cotización")) return
        val updated = transform(_uiState.value.quoteDraft)
        persistQuoteDraft(updated)
    }

    fun toggleQuoteClientView(clientView: Boolean) {
        if (_uiState.value.role == AppRole.CLIENTE && !clientView) {
            showMessage("Vista privada bloqueada: el Cliente solo puede revisar y Aprobar/Rechazar la cotización.")
            _uiState.update { it.copy(quoteClientView = true) }
            return
        }
        _uiState.update { it.copy(quoteClientView = clientView) }
    }

    fun addQuoteLineFromTabulador(item: TabuladorItem) {
        if (!requireProRole("agregar partidas a la cotización")) return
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
        persistQuoteDraft(draft.copy(lines = draft.lines + newLine), "Partida agregada: ${item.concept}")
    }

    fun removeQuoteLine(lineId: String) {
        if (!requireProRole("eliminar partidas de la cotización")) return
        val draft = _uiState.value.quoteDraft
        persistQuoteDraft(draft.copy(lines = draft.lines.filterNot { l -> l.id == lineId }), "Partida eliminada")
    }

    fun toggleLineDeliveryChecked(lineId: String, checked: Boolean) {
        if (!requireProRole("marcar checklist de entrega por partida")) return
        val draft = _uiState.value.quoteDraft
        val line = draft.lines.firstOrNull { it.id == lineId } ?: return
        val updatedLines = draft.lines.map {
            if (it.id == lineId) it.copy(deliveryChecked = checked) else it
        }
        val msg = when {
            checked && line.finalEvidencePhotoUri.isNullOrBlank() ->
                "Marcado '${line.concept}'. Adjunta la evidencia fotográfica final para completar la partida."
            checked ->
                "Entrega verificada en '${line.concept}' ✓"
            else ->
                "Checklist desmarcado en '${line.concept}'"
        }
        persistQuoteDraft(draft.copy(lines = updatedLines), msg)
    }

    fun attachLineDeliveryPhoto(lineId: String, photoUri: String) {
        if (!requireProRole("adjuntar evidencia fotográfica final por partida")) return
        val cleanUri = photoUri.trim()
        if (cleanUri.isBlank() || MediaUploadRepository.isTemporaryBlobUrl(cleanUri)) {
            showMessage("Enlace de foto inválido. Selecciona una imagen desde tu dispositivo.")
            return
        }
        val draft = _uiState.value.quoteDraft
        val line = draft.lines.firstOrNull { it.id == lineId } ?: return
        val updatedLines = draft.lines.map {
            if (it.id == lineId) it.copy(finalEvidencePhotoUri = cleanUri, deliveryChecked = true) else it
        }
        persistQuoteDraft(
            draft.copy(lines = updatedLines),
            "Evidencia final adjunta en '${line.concept}' (${line.quantity.toInt()} ${line.unit}) ✓"
        )
    }

    fun updateLineDeliveryNote(lineId: String, note: String) {
        if (!requireProRole("editar nota de entrega por partida")) return
        val draft = _uiState.value.quoteDraft
        val updatedLines = draft.lines.map {
            if (it.id == lineId) it.copy(deliveryNote = note.take(180)) else it
        }
        persistQuoteDraft(draft.copy(lines = updatedLines))
    }

    fun attachQuoteComparisonPhoto(isBefore: Boolean, photoUri: String) {
        if (!requireProRole("adjuntar foto comparativa Antes / Propuesta")) return
        val cleanUri = photoUri.trim()
        if (cleanUri.isBlank() || MediaUploadRepository.isTemporaryBlobUrl(cleanUri)) {
            showMessage("Enlace de foto inválido. Selecciona una imagen desde tu dispositivo.")
            return
        }
        val draft = _uiState.value.quoteDraft
        val updated = if (isBefore) {
            draft.copy(beforePhotoUri = cleanUri)
        } else {
            draft.copy(proposalPhotoUri = cleanUri)
        }
        persistQuoteDraft(
            updated,
            if (isBefore) "Foto 'Antes' guardada para el PDF ejecutivo ✓"
            else "Foto 'Propuesta' guardada para el PDF ejecutivo ✓"
        )
    }

    fun addDailySiteLog(
        dateLabel: String,
        progressPct: Int,
        photoUri: String?,
        note: String
    ): Boolean {
        if (!requireProRole("registrar entrada en la Bitácora Diaria de Obra")) return false
        val cleanPhoto = photoUri?.trim()?.takeIf { it.isNotBlank() }
        if (cleanPhoto != null && MediaUploadRepository.isTemporaryBlobUrl(cleanPhoto)) {
            showMessage("Enlace de foto inválido. Selecciona una imagen desde tu dispositivo.")
            return false
        }
        val cleanDate = dateLabel.trim().ifBlank { formatReceiptDate(System.currentTimeMillis()) }
        val cleanNote = note.trim().take(240)
        val entry = DailySiteLogEntry(
            id = "log_${UUID.randomUUID().toString().take(6)}",
            dateLabel = cleanDate,
            progressPct = progressPct.coerceIn(0, 100),
            photoUri = cleanPhoto,
            note = cleanNote
        )
        val draft = _uiState.value.quoteDraft
        persistQuoteDraft(
            draft.copy(dailyLogs = listOf(entry) + draft.dailyLogs),
            "Bitácora actualizada: $cleanDate (${entry.progressPct}% avance)"
        )
        return true
    }

    fun removeDailySiteLog(logId: String) {
        if (!requireProRole("eliminar entrada de la Bitácora Diaria de Obra")) return
        val draft = _uiState.value.quoteDraft
        persistQuoteDraft(
            draft.copy(dailyLogs = draft.dailyLogs.filterNot { it.id == logId }),
            "Entrada eliminada de la bitácora"
        )
    }

    fun approveCurrentQuote(): Boolean {
        if (_uiState.value.role != AppRole.CLIENTE) {
            showMessage("Acción bloqueada: solo el Cliente puede aprobar la cotización.")
            return false
        }
        val now = System.currentTimeMillis()
        val updated = _uiState.value.quoteDraft.copy(
            approvalStatus = QuoteApprovalStatus.APROBADA,
            approvalUpdatedAtMillis = now,
            rejectionReason = "",
            updatedAtMillis = now
        )
        persistQuoteDraft(updated, "Cotización aprobada por el Cliente ✓")
        viewModelScope.launch {
            try {
                emitPushAlert(
                    category = AlertCategory.PAYMENT_CONFIRMED,
                    severity = AlertSeverity.SUCCESS,
                    title = "Cotización aprobada · ${updated.zoneName}",
                    message = "El Cliente aprobó '${updated.projectTitle}' con ${updated.lines.size} partidas.",
                    projectId = _uiState.value.projects.firstOrNull { it.title == updated.projectTitle }?.id ?: "quote_draft",
                    zoneName = updated.zoneName,
                    targetTabName = "OBRAS"
                )
            } catch (_: Throwable) { }
        }
        return true
    }

    fun rejectCurrentQuote(reason: String = ""): Boolean {
        if (_uiState.value.role != AppRole.CLIENTE) {
            showMessage("Acción bloqueada: solo el Cliente puede rechazar la cotización.")
            return false
        }
        val now = System.currentTimeMillis()
        val cleanReason = reason.trim().take(240)
        val updated = _uiState.value.quoteDraft.copy(
            approvalStatus = QuoteApprovalStatus.RECHAZADA,
            approvalUpdatedAtMillis = now,
            rejectionReason = cleanReason,
            updatedAtMillis = now
        )
        persistQuoteDraft(
            updated,
            if (cleanReason.isNotBlank()) "Cotización rechazada: $cleanReason"
            else "Cotización rechazada por el Cliente"
        )
        viewModelScope.launch {
            try {
                emitPushAlert(
                    category = AlertCategory.DISPUTE_48H,
                    severity = AlertSeverity.WARNING,
                    title = "Cotización rechazada · ${updated.zoneName}",
                    message = if (cleanReason.isNotBlank()) "Motivo: $cleanReason"
                    else "El Cliente rechazó '${updated.projectTitle}'.",
                    projectId = _uiState.value.projects.firstOrNull { it.title == updated.projectTitle }?.id ?: "quote_draft",
                    zoneName = updated.zoneName,
                    targetTabName = "OBRAS"
                )
            } catch (_: Throwable) { }
        }
        return true
    }

    fun saveQuoteAsProject(subtotalMxn: Double, honestSeal: Boolean) {
        if (!requireProRole("emitir cotizaciones")) return
        val state = _uiState.value
        val draft = state.quoteDraft
        val pro = state.activePro ?: state.contractors.firstOrNull() ?: return
        val zone = resolveCanonicalZone(state.zones, state.selectedZoneId, draft.zoneName)
            ?: resolveCanonicalZone(state.zones, null, draft.zoneName)
        val zoneId = zone?.id ?: state.selectedZoneId
        val zoneName = zone?.name ?: draft.zoneName
        val distanceKm = computeRouteDistanceKm(pro.zoneId, zoneId)
        val newProject = ActiveProject(
            id = "pr_${UUID.randomUUID().toString().take(6)}",
            title = draft.projectTitle.ifBlank { "Cotización ${pro.trade.label}" },
            clientName = draft.clientName.ifBlank { "Cliente Saltillo" },
            clientZoneId = zoneId,
            clientZoneName = zoneName,
            clientPhone = "844 102 3344",
            clientReputation = 4.9,
            contractorId = pro.id,
            contractorName = pro.businessName,
            trade = pro.trade,
            vehicle = pro.vehicle,
            distanceKm = distanceKm,
            isForeign = zone?.isForeign == true,
            isUrgent2h = false,
            visitFeeMxn = draft.visitCreditMxn,
            visitPaymentMethod = VisitPaymentMethod.TRANSFERENCIA_PREVIA,
            quotedSubtotalMxn = subtotalMxn,
            includeIva = draft.includeIva,
            quoteHonestSeal = honestSeal,
            status = ProjectStatus.COTIZADO
        )
        viewModelScope.launch {
            try {
                repository.saveQuoteDraft(draft.copy(updatedAtMillis = System.currentTimeMillis()))
                repository.saveProject(newProject, "SAVE_QUOTE", "Cotización guardada: ${newProject.title} (${formatMxn(subtotalMxn)})")
                _uiState.update {
                    it.copy(
                        selectedTab = MainTab.OBRAS,
                        toastMessage = "Cotización emitida${if (honestSeal) " con Sello Honesto" else ""} (guardada local)"
                    )
                }
            } catch (e: Throwable) {
                showMessage("Error emitiendo cotización: ${e.message ?: e::class.java.simpleName}")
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
        postsObserverJob?.cancel()
        networkMonitor.unregister()
    }
}
