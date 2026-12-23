package com.example.data.repository

import com.example.data.local.*
import com.example.data.model.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject

class ConstructionRepository(
    private val dao: ConstructionMapDao,
    val networkMonitor: NetworkMonitor
) {
    val zones: Flow<List<SaltilloZone>> = dao.observeZones().map { list ->
        list.map { it.toDomain() }
    }

    val tabulador: Flow<List<TabuladorItem>> = dao.observeTabulador().map { list ->
        list.map { it.toDomain() }
    }

    val contractors: Flow<List<ContractorProfile>> = dao.observeContractors().map { list ->
        list.map { it.toDomain() }
    }

    val projects: Flow<List<ActiveProject>> = dao.observeProjects().map { list ->
        list.map { it.toDomain() }
    }

    val clientContacts: Flow<List<ClientContact>> = dao.observeClientContacts().map { list ->
        list.map { it.toDomain() }
    }

    val pendingSyncQueue: Flow<List<SyncQueueItem>> = dao.observePendingSyncQueue().map { list ->
        list.map { it.toDomain() }
    }

    val allSyncQueue: Flow<List<SyncQueueItem>> = dao.observeAllSyncQueue().map { list ->
        list.map { it.toDomain() }
    }

    val metaMap: Flow<Map<String, String>> = dao.observeMeta().map { list ->
        list.associate { it.key to it.value }
    }

    val alerts: Flow<List<PushAlert>> = dao.observeAlerts().map { list ->
        list.map { it.toDomain() }
    }

    val userPosts: Flow<List<UserMediaPost>> = dao.observeUserPosts().map { list ->
        list.map { it.toDomain() }
    }

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    suspend fun ensureSeeded() {
        val count = dao.countZones()
        if (count == 0) {
            dao.upsertZones(SeedData.saltilloZones.map { it.toEntity() })
            dao.upsertTabuladorItems(SeedData.tabuladorItems.map { it.toEntity() })
            dao.upsertContractors(SeedData.contractors.map { it.toEntity() })
            dao.upsertProjects(SeedData.initialProjects.map { it.toEntity() })
            dao.upsertClientContacts(SeedData.clientContacts.map { it.toEntity() })
            dao.upsertAlerts(SeedData.initialAlerts.map { it.toEntity() })
            dao.upsertMeta(AppMetaEntity(KEY_LAST_SYNC, System.currentTimeMillis().toString()))
            dao.upsertMeta(AppMetaEntity(KEY_SIMULATED_OFFLINE, "false"))
            dao.upsertMeta(AppMetaEntity(KEY_TERMS_ACCEPTED, "false"))
            dao.upsertMeta(AppMetaEntity(KEY_MAP_VERSION, "v2.4-saltillo"))
            dao.upsertMeta(AppMetaEntity(KEY_OS_NOTIF_ENABLED, "false"))
        } else {
            if (dao.countAlerts() == 0) {
                dao.upsertAlerts(SeedData.initialAlerts.map { it.toEntity() })
            }
            reconcileContractorZoneCoordinates()
        }
    }

    private suspend fun reconcileContractorZoneCoordinates() {
        val zoneList = dao.observeZones().first()
        if (zoneList.isEmpty()) return
        val zonesById = zoneList.associateBy { it.id }
        val zonesByName = zoneList.associateBy { it.name.lowercase() }
        val existingContractors = dao.observeContractors().first()
        val fixed = existingContractors.mapNotNull { pro ->
            val zone = zonesById[pro.zoneId] ?: zonesByName[pro.zoneName.lowercase()] ?: return@mapNotNull null
            val needsFix = pro.zoneId != zone.id ||
                pro.zoneName != zone.name ||
                kotlin.math.abs(pro.mapX - zone.mapX) > 0.001f ||
                kotlin.math.abs(pro.mapY - zone.mapY) > 0.001f
            if (needsFix) {
                pro.copy(
                    zoneId = zone.id,
                    zoneName = zone.name,
                    mapX = zone.mapX,
                    mapY = zone.mapY
                )
            } else {
                null
            }
        }
        if (fixed.isNotEmpty()) {
            dao.upsertContractors(fixed)
        }
    }

    suspend fun setSimulatedOffline(offline: Boolean) {
        dao.upsertMeta(AppMetaEntity(KEY_SIMULATED_OFFLINE, offline.toString()))
        if (!offline && networkMonitor.isOnline.value) {
            syncPendingChanges()
        }
    }

    suspend fun acceptTerms() {
        dao.upsertMeta(AppMetaEntity(KEY_TERMS_ACCEPTED, "true"))
        dao.enqueueSync(
            SyncQueueEntity(
                operationType = "ACCEPT_TERMS",
                entityType = "PILOTO",
                entityId = "saltillo_mx",
                summary = "Términos del piloto Saltillo aceptados",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        tryAutoSync()
    }

    suspend fun refreshOfflineSaltilloMap() {
        val now = System.currentTimeMillis()
        val version = "v2.5-saltillo"
        val updated = SeedData.saltilloZones.map {
            it.copy(cachedTileVersion = version, cachedAtMillis = now).toEntity()
        }
        dao.upsertZones(updated)
        dao.upsertMeta(AppMetaEntity(KEY_MAP_VERSION, version))
        dao.enqueueSync(
            SyncQueueEntity(
                operationType = "CACHE_MAP",
                entityType = "MAPA",
                entityId = "saltillo_tiles",
                summary = "Paquete offline Saltillo ($version · 11 zonas) actualizado",
                createdAtMillis = now
            )
        )
        tryAutoSync()
    }

    suspend fun saveProject(project: ActiveProject, operation: String, summary: String) {
        val localProject = project.copy(syncState = SyncState.PENDING_SYNC)
        dao.upsertProject(localProject.toEntity())
        dao.enqueueSync(
            SyncQueueEntity(
                operationType = operation,
                entityType = "PROYECTO",
                entityId = project.id,
                summary = summary,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        tryAutoSync()
    }

    suspend fun saveContractor(contractor: ContractorProfile, operation: String, summary: String) {
        val local = contractor.copy(syncState = SyncState.PENDING_SYNC, updatedAtMillis = System.currentTimeMillis())
        dao.upsertContractor(local.toEntity())
        dao.enqueueSync(
            SyncQueueEntity(
                operationType = operation,
                entityType = "CONTACTO",
                entityId = contractor.id,
                summary = summary,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        tryAutoSync()
    }

    suspend fun updateClientCashBlock(clientName: String, blocked: Boolean, debtFlag: Boolean) {
        val current = dao.observeClientContacts().first()
        val match = current.firstOrNull { it.name.equals(clientName, ignoreCase = true) }
        if (match != null) {
            dao.upsertClientContact(match.copy(cashBlocked = blocked, debtFlag = debtFlag))
            dao.enqueueSync(
                SyncQueueEntity(
                    operationType = "UPDATE_RULE",
                    entityType = "CONTACTO",
                    entityId = match.id,
                    summary = if (blocked) "Efectivo desactivado para $clientName" else "Bloqueo levantado para $clientName",
                    createdAtMillis = System.currentTimeMillis()
                )
            )
            tryAutoSync()
        }
    }

    suspend fun reportClientNoShowReputation(clientName: String, penaltyStars: Double = 0.5): ClientContact? {
        val current = dao.observeClientContacts().first()
        val match = current.firstOrNull { it.name.equals(clientName, ignoreCase = true) } ?: return null
        val updated = match.copy(
            reputation = (match.reputation - penaltyStars).coerceAtLeast(1.0),
            cashBlocked = true,
            debtFlag = true
        )
        dao.upsertClientContact(updated)
        dao.enqueueSync(
            SyncQueueEntity(
                operationType = "CLIENT_NOSHOW",
                entityType = "CONTACTO",
                entityId = match.id,
                summary = "Reporte 'No se presentó / Sin pago' en reputación de $clientName (${String.format("%.1f", updated.reputation)}★)",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        tryAutoSync()
        return updated.toDomain()
    }

    suspend fun applyInflationAdjustment(percentIncrease: Double): Boolean {
        if (percentIncrease <= 0.0) return false
        val current = dao.observeTabulador().first()
        val multiplier = 1.0 + (percentIncrease / 100.0)
        val raised = current.map { item ->
            val newPrice = kotlin.math.ceil(item.floorPriceMxn * multiplier)
            item.copy(floorPriceMxn = maxOf(item.floorPriceMxn, newPrice))
        }
        dao.upsertTabuladorItems(raised)
        dao.enqueueSync(
            SyncQueueEntity(
                operationType = "INFLATION_UP",
                entityType = "TABULADOR",
                entityId = "saltillo_floor",
                summary = "Ajuste anual +${String.format("%.1f", percentIncrease)}% al tabulador piso",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        tryAutoSync()
        return true
    }

    private suspend fun tryAutoSync() {
        val simOffline = dao.getMetaValue(KEY_SIMULATED_OFFLINE)?.toBoolean() ?: false
        if (networkMonitor.isOnline.value && !simOffline) {
            syncPendingChanges()
        }
    }

    suspend fun setOsNotificationsEnabled(enabled: Boolean) {
        dao.upsertMeta(AppMetaEntity(KEY_OS_NOTIF_ENABLED, enabled.toString()))
    }

    suspend fun saveAlert(alert: PushAlert, enqueue: Boolean = true) {
        val local = alert.copy(syncState = if (enqueue) SyncState.PENDING_SYNC else SyncState.SYNCED)
        dao.upsertAlert(local.toEntity())
        if (enqueue) {
            dao.enqueueSync(
                SyncQueueEntity(
                    operationType = "PUSH_ALERT",
                    entityType = "ALERTA",
                    entityId = alert.id,
                    summary = "${alert.category.label}: ${alert.title}",
                    createdAtMillis = alert.createdAtMillis
                )
            )
            tryAutoSync()
        }
    }

    suspend fun markAlertRead(id: String) {
        dao.markAlertRead(id)
    }

    suspend fun markAllAlertsRead() {
        dao.markAllAlertsRead()
    }

    suspend fun clearAlerts() {
        dao.clearAlerts()
    }

    suspend fun saveUserPost(post: UserMediaPost) {
        dao.upsertUserPost(post.toEntity())
        if (post.syncState != SyncState.SYNCED) {
            dao.enqueueSync(
                SyncQueueEntity(
                    operationType = "UPLOAD_${post.type.name}",
                    entityType = "MEDIA",
                    entityId = post.id,
                    summary = "${post.type.label}: ${post.title.ifBlank { "Sin título" }}",
                    createdAtMillis = post.createdAtMillis,
                    status = if (post.syncState == SyncState.LOCAL_ONLY) "ERROR" else "PENDIENTE"
                )
            )
        }
    }

    suspend fun upsertUserPosts(posts: List<UserMediaPost>) {
        dao.upsertUserPosts(posts.map { it.toEntity() })
    }

    suspend fun deleteUserPost(postId: String) {
        dao.deleteUserPost(postId)
    }

    suspend fun saveLocalProfileBackup(accountTypeName: String, json: String) {
        dao.upsertMeta(AppMetaEntity("${KEY_LOCAL_PROFILE_PREFIX}$accountTypeName", json))
    }

    suspend fun getLocalProfileBackup(accountTypeName: String): String? {
        return dao.getMetaValue("${KEY_LOCAL_PROFILE_PREFIX}$accountTypeName")
    }

    suspend fun saveProjectRating(rating: ClientProjectRating) {
        val json = JSONObject().apply {
            put("projectId", rating.projectId)
            put("stars", rating.stars.coerceIn(1, 5))
            put("comment", rating.comment)
            put("createdAtMillis", rating.createdAtMillis)
        }.toString()
        dao.upsertMeta(AppMetaEntity("${KEY_PROJECT_RATING_PREFIX}${rating.projectId}", json))
    }

    fun decodeProjectRatings(meta: Map<String, String>): Map<String, ClientProjectRating> {
        val result = mutableMapOf<String, ClientProjectRating>()
        meta.forEach { (key, value) ->
            if (key.startsWith(KEY_PROJECT_RATING_PREFIX)) {
                runCatching {
                    val obj = JSONObject(value)
                    val projectId = obj.optString("projectId").ifBlank {
                        key.removePrefix(KEY_PROJECT_RATING_PREFIX)
                    }
                    result[projectId] = ClientProjectRating(
                        projectId = projectId,
                        stars = obj.optInt("stars", 5).coerceIn(1, 5),
                        comment = obj.optString("comment", ""),
                        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                    )
                }
            }
        }
        return result
    }

    suspend fun saveVisitMeter(meter: VisitMeterState) {
        val json = JSONObject().apply {
            put("projectId", meter.projectId)
            put("verificationPin", meter.verificationPin)
            put("pinVerifiedAtMillis", meter.pinVerifiedAtMillis ?: JSONObject.NULL)
            put("timerRunning", meter.timerRunning)
            put("accumulatedSeconds", meter.accumulatedSeconds)
            put("lastStartedAtMillis", meter.lastStartedAtMillis ?: JSONObject.NULL)
            put("extra30MinBlocksOverride", meter.extra30MinBlocksOverride)
            put("isRefundableIfHired", meter.isRefundableIfHired)
            put("quoteDecision", meter.quoteDecision.name)
            put("noShowReported", meter.noShowReported)
            put("updatedAtMillis", meter.updatedAtMillis)
        }.toString()
        dao.upsertMeta(AppMetaEntity("${KEY_VISIT_METER_PREFIX}${meter.projectId}", json))
    }

    fun decodeVisitMeters(meta: Map<String, String>): Map<String, VisitMeterState> {
        val result = mutableMapOf<String, VisitMeterState>()
        meta.forEach { (key, value) ->
            if (key.startsWith(KEY_VISIT_METER_PREFIX)) {
                runCatching {
                    val obj = JSONObject(value)
                    val projectId = obj.optString("projectId").ifBlank {
                        key.removePrefix(KEY_VISIT_METER_PREFIX)
                    }
                    val pinVerified = if (obj.isNull("pinVerifiedAtMillis")) null else obj.optLong("pinVerifiedAtMillis")
                    val lastStarted = if (obj.isNull("lastStartedAtMillis")) null else obj.optLong("lastStartedAtMillis")
                    result[projectId] = VisitMeterState(
                        projectId = projectId,
                        verificationPin = obj.optString("verificationPin").ifBlank { generateVisitPin(projectId) },
                        pinVerifiedAtMillis = pinVerified,
                        timerRunning = obj.optBoolean("timerRunning", false),
                        accumulatedSeconds = obj.optLong("accumulatedSeconds", 0L),
                        lastStartedAtMillis = lastStarted,
                        extra30MinBlocksOverride = obj.optInt("extra30MinBlocksOverride", 0),
                        isRefundableIfHired = obj.optBoolean("isRefundableIfHired", true),
                        quoteDecision = runCatching { QuoteDecision.valueOf(obj.optString("quoteDecision", "PENDIENTE")) }
                            .getOrDefault(QuoteDecision.PENDIENTE),
                        noShowReported = obj.optBoolean("noShowReported", false),
                        updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                    )
                }
            }
        }
        return result
    }

    suspend fun savePaymentProtection(payment: PaymentProtectionState) {
        val json = JSONObject().apply {
            put("projectId", payment.projectId)
            put("method", payment.method.name)
            put("clientCashDelivered", payment.clientCashDelivered)
            put("clientCashDeliveredAtMillis", payment.clientCashDeliveredAtMillis ?: JSONObject.NULL)
            put("proCashReceived", payment.proCashReceived)
            put("proCashReceivedAtMillis", payment.proCashReceivedAtMillis ?: JSONObject.NULL)
            put("receiptFolio", payment.receiptFolio ?: JSONObject.NULL)
            put("receiptAmountMxn", payment.receiptAmountMxn ?: JSONObject.NULL)
            put("receiptTimestampMillis", payment.receiptTimestampMillis ?: JSONObject.NULL)
            put("receiptGpsLabel", payment.receiptGpsLabel ?: JSONObject.NULL)
            put("transferProofUri", payment.transferProofUri ?: JSONObject.NULL)
            put("transferAmountMxn", payment.transferAmountMxn ?: JSONObject.NULL)
            put("transferReference", payment.transferReference)
            put("transferStatus", payment.transferStatus.name)
            put("transferMismatchWarning", payment.transferMismatchWarning ?: JSONObject.NULL)
            put("transferSentAtMillis", payment.transferSentAtMillis ?: JSONObject.NULL)
            put("updatedAtMillis", payment.updatedAtMillis)
        }.toString()
        dao.upsertMeta(AppMetaEntity("${KEY_PAYMENT_PROTECTION_PREFIX}${payment.projectId}", json))
    }

    fun decodePaymentProtections(meta: Map<String, String>): Map<String, PaymentProtectionState> {
        val result = mutableMapOf<String, PaymentProtectionState>()
        meta.forEach { (key, value) ->
            if (key.startsWith(KEY_PAYMENT_PROTECTION_PREFIX)) {
                runCatching {
                    val obj = JSONObject(value)
                    val projectId = obj.optString("projectId").ifBlank {
                        key.removePrefix(KEY_PAYMENT_PROTECTION_PREFIX)
                    }
                    result[projectId] = PaymentProtectionState(
                        projectId = projectId,
                        method = runCatching { VisitPaymentMethod.valueOf(obj.optString("method")) }
                            .getOrDefault(VisitPaymentMethod.EFECTIVO_AL_LLEGAR),
                        clientCashDelivered = obj.optBoolean("clientCashDelivered", false),
                        clientCashDeliveredAtMillis = if (obj.isNull("clientCashDeliveredAtMillis")) null else obj.optLong("clientCashDeliveredAtMillis"),
                        proCashReceived = obj.optBoolean("proCashReceived", false),
                        proCashReceivedAtMillis = if (obj.isNull("proCashReceivedAtMillis")) null else obj.optLong("proCashReceivedAtMillis"),
                        receiptFolio = if (obj.isNull("receiptFolio")) null else obj.optString("receiptFolio").takeIf { it.isNotBlank() },
                        receiptAmountMxn = if (obj.isNull("receiptAmountMxn")) null else obj.optDouble("receiptAmountMxn"),
                        receiptTimestampMillis = if (obj.isNull("receiptTimestampMillis")) null else obj.optLong("receiptTimestampMillis"),
                        receiptGpsLabel = if (obj.isNull("receiptGpsLabel")) null else obj.optString("receiptGpsLabel").takeIf { it.isNotBlank() },
                        transferProofUri = if (obj.isNull("transferProofUri")) null else obj.optString("transferProofUri").takeIf { it.isNotBlank() },
                        transferAmountMxn = if (obj.isNull("transferAmountMxn")) null else obj.optDouble("transferAmountMxn"),
                        transferReference = obj.optString("transferReference", ""),
                        transferStatus = runCatching { TransferStatus.valueOf(obj.optString("transferStatus")) }
                            .getOrDefault(TransferStatus.SIN_COMPROBANTE),
                        transferMismatchWarning = if (obj.isNull("transferMismatchWarning")) null else obj.optString("transferMismatchWarning").takeIf { it.isNotBlank() },
                        transferSentAtMillis = if (obj.isNull("transferSentAtMillis")) null else obj.optLong("transferSentAtMillis"),
                        updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                    )
                }
            }
        }
        return result
    }

    suspend fun saveQuoteDraft(draft: QuoteDraft) {
        val linesArray = JSONArray().apply {
            draft.lines.forEach { line ->
                put(JSONObject().apply {
                    put("id", line.id)
                    put("tabuladorId", line.tabuladorId)
                    put("concept", line.concept)
                    put("unit", line.unit)
                    put("floorPriceMxn", line.floorPriceMxn)
                    put("enteredLaborPriceMxn", line.enteredLaborPriceMxn)
                    put("quantity", line.quantity)
                    put("materialBrand", line.materialBrand)
                    put("materialUnitCost", line.materialUnitCost)
                    put("deliveryChecked", line.deliveryChecked)
                    put("finalEvidencePhotoUri", line.finalEvidencePhotoUri ?: JSONObject.NULL)
                    put("deliveryNote", line.deliveryNote)
                })
            }
        }
        val logsArray = JSONArray().apply {
            draft.dailyLogs.forEach { entry ->
                put(JSONObject().apply {
                    put("id", entry.id)
                    put("dateLabel", entry.dateLabel)
                    put("progressPct", entry.progressPct)
                    put("photoUri", entry.photoUri ?: JSONObject.NULL)
                    put("note", entry.note)
                })
            }
        }
        val json = JSONObject().apply {
            put("projectTitle", draft.projectTitle)
            put("clientName", draft.clientName)
            put("zoneName", draft.zoneName)
            put("lines", linesArray)
            put("regime", draft.regime.name)
            put("payrollLoadPct", draft.payrollLoadPct)
            put("wastePct", draft.wastePct)
            put("hourEfficiencyPct", draft.hourEfficiencyPct)
            put("chargeMode", draft.chargeMode.name)
            put("crewPlanned", draft.crewPlanned)
            put("crewCheckedIn", draft.crewCheckedIn)
            put("heavyMachineryCost", draft.heavyMachineryCost)
            put("heavyMachineryEvidenceUri", draft.heavyMachineryEvidenceUri ?: JSONObject.NULL)
            put("indirectPct", draft.indirectPct)
            put("contingencyPct", draft.contingencyPct)
            put("profitPct", draft.profitPct)
            put("includeIva", draft.includeIva)
            put("visitCreditMxn", draft.visitCreditMxn)
            put("approvalStatus", draft.approvalStatus.name)
            put("approvalUpdatedAtMillis", draft.approvalUpdatedAtMillis)
            put("rejectionReason", draft.rejectionReason)
            put("updatedAtMillis", draft.updatedAtMillis)
            put("beforePhotoUri", draft.beforePhotoUri ?: JSONObject.NULL)
            put("proposalPhotoUri", draft.proposalPhotoUri ?: JSONObject.NULL)
            put("beforeLabel", draft.beforeLabel)
            put("proposalLabel", draft.proposalLabel)
            put("validityDays", draft.validityDays)
            put("dailyLogs", logsArray)
        }.toString()
        dao.upsertMeta(AppMetaEntity(KEY_QUOTE_DRAFT, json))
    }

    fun decodeQuoteDraft(meta: Map<String, String>): QuoteDraft? {
        val raw = meta[KEY_QUOTE_DRAFT] ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val linesArr = obj.optJSONArray("lines") ?: JSONArray()
            val lines = buildList {
                for (i in 0 until linesArr.length()) {
                    val l = linesArr.optJSONObject(i) ?: continue
                    add(
                        QuoteLineItem(
                            id = l.optString("id", "ql_$i"),
                            tabuladorId = l.optString("tabuladorId", ""),
                            concept = l.optString("concept", ""),
                            unit = l.optString("unit", "m²"),
                            floorPriceMxn = l.optDouble("floorPriceMxn", 0.0),
                            enteredLaborPriceMxn = l.optDouble("enteredLaborPriceMxn", 0.0),
                            quantity = l.optDouble("quantity", 1.0).coerceAtLeast(1.0),
                            materialBrand = l.optString("materialBrand", ""),
                            materialUnitCost = l.optDouble("materialUnitCost", 0.0),
                            deliveryChecked = l.optBoolean("deliveryChecked", false),
                            finalEvidencePhotoUri = if (l.isNull("finalEvidencePhotoUri")) null else l.optString("finalEvidencePhotoUri").takeIf { it.isNotBlank() },
                            deliveryNote = l.optString("deliveryNote", "")
                        )
                    )
                }
            }
            val logsArr = obj.optJSONArray("dailyLogs") ?: JSONArray()
            val dailyLogs = buildList {
                for (i in 0 until logsArr.length()) {
                    val e = logsArr.optJSONObject(i) ?: continue
                    add(
                        DailySiteLogEntry(
                            id = e.optString("id", "log_$i"),
                            dateLabel = e.optString("dateLabel", ""),
                            progressPct = e.optInt("progressPct", 0).coerceIn(0, 100),
                            photoUri = if (e.isNull("photoUri")) null else e.optString("photoUri").takeIf { it.isNotBlank() },
                            note = e.optString("note", "")
                        )
                    )
                }
            }
            QuoteDraft(
                projectTitle = obj.optString("projectTitle", "Remodelación muro y fachada"),
                clientName = obj.optString("clientName", "Mariana Garza"),
                zoneName = obj.optString("zoneName", "San Patricio"),
                lines = lines,
                regime = runCatching { LaborRegime.valueOf(obj.optString("regime")) }.getOrDefault(LaborRegime.DESTAJO),
                payrollLoadPct = obj.optDouble("payrollLoadPct", 24.0),
                wastePct = obj.optDouble("wastePct", 8.0),
                hourEfficiencyPct = obj.optDouble("hourEfficiencyPct", 80.0),
                chargeMode = runCatching { ChargeMode.valueOf(obj.optString("chargeMode")) }.getOrDefault(ChargeMode.UNITARIO),
                crewPlanned = obj.optInt("crewPlanned", 2),
                crewCheckedIn = obj.optInt("crewCheckedIn", 2),
                heavyMachineryCost = obj.optDouble("heavyMachineryCost", 0.0),
                heavyMachineryEvidenceUri = if (obj.isNull("heavyMachineryEvidenceUri")) null else obj.optString("heavyMachineryEvidenceUri").takeIf { it.isNotBlank() },
                indirectPct = obj.optDouble("indirectPct", 10.0),
                contingencyPct = obj.optDouble("contingencyPct", 5.0),
                profitPct = obj.optDouble("profitPct", 28.0),
                includeIva = obj.optBoolean("includeIva", false),
                visitCreditMxn = obj.optDouble("visitCreditMxn", 290.0),
                approvalStatus = runCatching { QuoteApprovalStatus.valueOf(obj.optString("approvalStatus")) }
                    .getOrDefault(QuoteApprovalStatus.PENDIENTE),
                approvalUpdatedAtMillis = obj.optLong("approvalUpdatedAtMillis", 0L),
                rejectionReason = obj.optString("rejectionReason", ""),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
                beforePhotoUri = if (obj.isNull("beforePhotoUri")) null else obj.optString("beforePhotoUri").takeIf { it.isNotBlank() },
                proposalPhotoUri = if (obj.isNull("proposalPhotoUri")) null else obj.optString("proposalPhotoUri").takeIf { it.isNotBlank() },
                beforeLabel = obj.optString("beforeLabel", "Estado actual del sitio"),
                proposalLabel = obj.optString("proposalLabel", "Propuesta técnica"),
                validityDays = obj.optInt("validityDays", 15).coerceIn(1, 90),
                dailyLogs = dailyLogs
            )
        }.getOrNull()
    }

    suspend fun syncPendingChanges(): Boolean {
        val simOffline = dao.getMetaValue(KEY_SIMULATED_OFFLINE)?.toBoolean() ?: false
        if (!networkMonitor.isOnline.value || simOffline) return false
        _isSyncing.value = true
        return try {
            delay(650) // Realistic brief sync handshake
            dao.markAllProjectsSynced()
            dao.markAllContractorsSynced()
            dao.markAllAlertsSynced()
            dao.markQueueSynced()
            dao.upsertMeta(AppMetaEntity(KEY_LAST_SYNC, System.currentTimeMillis().toString()))
            true
        } finally {
            _isSyncing.value = false
        }
    }

    companion object {
        const val KEY_LAST_SYNC = "last_sync_millis"
        const val KEY_SIMULATED_OFFLINE = "simulated_offline"
        const val KEY_TERMS_ACCEPTED = "terms_accepted"
        const val KEY_MAP_VERSION = "map_cache_version"
        const val KEY_OS_NOTIF_ENABLED = "os_notifications_enabled"
        const val KEY_LOCAL_PROFILE_PREFIX = "local_profile_"
        const val KEY_PROJECT_RATING_PREFIX = "project_rating_"
        const val KEY_VISIT_METER_PREFIX = "visit_meter_"
        const val KEY_PAYMENT_PROTECTION_PREFIX = "payment_protection_"
        const val KEY_QUOTE_DRAFT = "quote_draft_state"
    }
}

// --- Mappers ---
private fun SaltilloZoneEntity.toDomain() = SaltilloZone(
    id, name, postalCode, mapX, mapY, isForeign, baseDistanceKmFromCenter, cachedTileVersion, cachedAtMillis
)
private fun SaltilloZone.toEntity() = SaltilloZoneEntity(
    id, name, postalCode, mapX, mapY, isForeign, baseDistanceKmFromCenter, cachedTileVersion, cachedAtMillis
)

private fun TabuladorEntity.toDomain() = TabuladorItem(
    id, concept, Trade.valueOf(tradeName), unit, floorPriceMxn, initialFloorPriceMxn,
    suggestedMaterialCost, defaultMaterialBrand, isArchitectConcept
)
private fun TabuladorItem.toEntity() = TabuladorEntity(
    id, concept, trade.name, unit, floorPriceMxn, initialFloorPriceMxn,
    suggestedMaterialCost, defaultMaterialBrand, isArchitectConcept
)

private fun ClientContactEntity.toDomain() = ClientContact(
    id, name, zoneName, phone, reputation, completedJobs, cashBlocked, debtFlag
)
private fun ClientContact.toEntity() = ClientContactEntity(
    id, name, zoneName, phone, reputation, completedJobs, cashBlocked, debtFlag
)

private fun SyncQueueEntity.toDomain() = SyncQueueItem(
    id, operationType, entityType, entityId, summary, createdAtMillis, retryCount, status
)

private fun ContractorEntity.toDomain() = ContractorProfile(
    id = id,
    businessName = businessName,
    ownerName = ownerName,
    trade = Trade.valueOf(tradeName),
    isArchitect = isArchitect,
    phone = phone,
    whatsappDigits = whatsappDigits,
    zoneId = zoneId,
    zoneName = zoneName,
    rating = rating,
    completedWorks = completedWorks,
    availability = AvailabilityStatus.valueOf(availabilityName),
    vehicle = VehicleType.valueOf(vehicleName),
    activeWorksCount = activeWorksCount,
    maxConcurrentWorks = maxConcurrentWorks,
    strikes = strikes,
    quarantined = quarantined,
    suspended = suspended,
    mapX = mapX,
    mapY = mapY,
    etaMinutes = etaMinutes,
    reelViewsTotal = reelViewsTotal,
    whatsappClicksTotal = whatsappClicksTotal,
    bio = bio,
    clabe = clabe,
    avatarResKey = avatarResKey,
    emergencyAvailable = emergencyAvailable,
    monthlyMetrics = decodeMonthlyMetrics(monthlyMetricsJson),
    portfolio = decodePortfolio(portfolioJson),
    reels = decodeReels(reelsJson),
    syncState = runCatching { SyncState.valueOf(syncStateName) }.getOrDefault(SyncState.SYNCED),
    updatedAtMillis = updatedAtMillis
)

private fun ContractorProfile.toEntity() = ContractorEntity(
    id = id,
    businessName = businessName,
    ownerName = ownerName,
    tradeName = trade.name,
    isArchitect = isArchitect,
    phone = phone,
    whatsappDigits = whatsappDigits,
    zoneId = zoneId,
    zoneName = zoneName,
    rating = rating,
    completedWorks = completedWorks,
    availabilityName = availability.name,
    vehicleName = vehicle.name,
    activeWorksCount = activeWorksCount,
    maxConcurrentWorks = maxConcurrentWorks,
    strikes = strikes,
    quarantined = quarantined,
    suspended = suspended,
    mapX = mapX,
    mapY = mapY,
    etaMinutes = etaMinutes,
    reelViewsTotal = reelViewsTotal,
    whatsappClicksTotal = whatsappClicksTotal,
    bio = bio,
    clabe = clabe,
    avatarResKey = avatarResKey,
    emergencyAvailable = emergencyAvailable,
    monthlyMetricsJson = encodeMonthlyMetrics(monthlyMetrics),
    portfolioJson = encodePortfolio(portfolio),
    reelsJson = encodeReels(reels),
    syncStateName = syncState.name,
    updatedAtMillis = updatedAtMillis
)

private fun ProjectEntity.toDomain() = ActiveProject(
    id = id,
    title = title,
    clientName = clientName,
    clientZoneId = clientZoneId,
    clientZoneName = clientZoneName,
    clientPhone = clientPhone,
    clientReputation = clientReputation,
    contractorId = contractorId,
    contractorName = contractorName,
    trade = Trade.valueOf(tradeName),
    vehicle = VehicleType.valueOf(vehicleName),
    distanceKm = distanceKm,
    isForeign = isForeign,
    isUrgent2h = isUrgent2h,
    visitFeeMxn = visitFeeMxn,
    visitPaymentMethod = VisitPaymentMethod.valueOf(visitPaymentMethodName),
    receiptPhotoUri = receiptPhotoUri,
    gpsArrivedAtMillis = gpsArrivedAtMillis,
    waitMinutesLimit = waitMinutesLimit,
    visitUnpaidIncident = visitUnpaidIncident,
    contractorNoShowIncident = contractorNoShowIncident,
    quotedSubtotalMxn = quotedSubtotalMxn,
    includeIva = includeIva,
    quoteHonestSeal = quoteHonestSeal,
    status = ProjectStatus.valueOf(statusName),
    clientConfirmedClose = clientConfirmedClose,
    contractorConfirmedClose = contractorConfirmedClose,
    annexes = decodeAnnexes(annexesJson),
    disputeOutcome = disputeOutcomeName?.let { runCatching { DisputeOutcome.valueOf(it) }.getOrNull() },
    disputeRemainingHours = disputeRemainingHours,
    disputeRemainingMinutes = disputeRemainingMinutes,
    clientEvidenceNote = clientEvidenceNote,
    contractorEvidenceNote = contractorEvidenceNote,
    clientEvidenceUri = clientEvidenceUri,
    contractorEvidenceUri = contractorEvidenceUri,
    createdAtMillis = createdAtMillis,
    syncState = runCatching { SyncState.valueOf(syncStateName) }.getOrDefault(SyncState.SYNCED)
)

private fun ActiveProject.toEntity() = ProjectEntity(
    id = id,
    title = title,
    clientName = clientName,
    clientZoneId = clientZoneId,
    clientZoneName = clientZoneName,
    clientPhone = clientPhone,
    clientReputation = clientReputation,
    contractorId = contractorId,
    contractorName = contractorName,
    tradeName = trade.name,
    vehicleName = vehicle.name,
    distanceKm = distanceKm,
    isForeign = isForeign,
    isUrgent2h = isUrgent2h,
    visitFeeMxn = visitFeeMxn,
    visitPaymentMethodName = visitPaymentMethod.name,
    receiptPhotoUri = receiptPhotoUri,
    gpsArrivedAtMillis = gpsArrivedAtMillis,
    waitMinutesLimit = waitMinutesLimit,
    visitUnpaidIncident = visitUnpaidIncident,
    contractorNoShowIncident = contractorNoShowIncident,
    quotedSubtotalMxn = quotedSubtotalMxn,
    includeIva = includeIva,
    quoteHonestSeal = quoteHonestSeal,
    statusName = status.name,
    clientConfirmedClose = clientConfirmedClose,
    contractorConfirmedClose = contractorConfirmedClose,
    annexesJson = encodeAnnexes(annexes),
    disputeOutcomeName = disputeOutcome?.name,
    disputeRemainingHours = disputeRemainingHours,
    disputeRemainingMinutes = disputeRemainingMinutes,
    clientEvidenceNote = clientEvidenceNote,
    contractorEvidenceNote = contractorEvidenceNote,
    clientEvidenceUri = clientEvidenceUri,
    contractorEvidenceUri = contractorEvidenceUri,
    createdAtMillis = createdAtMillis,
    syncStateName = syncState.name
)

// JSON Serialization Helpers (zero external deps)
private fun encodeMonthlyMetrics(list: List<MonthlyMetric>): String = JSONArray().apply {
    list.forEach { m ->
        put(JSONObject().apply {
            put("month", m.month)
            put("quoted", m.quotedMxn)
            put("closed", m.closedMxn)
        })
    }
}.toString()

private fun decodeMonthlyMetrics(json: String): List<MonthlyMetric> = runCatching {
    val arr = JSONArray(json)
    List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        MonthlyMetric(o.getString("month"), o.getDouble("quoted"), o.getDouble("closed"))
    }
}.getOrDefault(emptyList())

private fun encodePortfolio(list: List<PortfolioItem>): String = JSONArray().apply {
    list.forEach { p ->
        put(JSONObject().apply {
            put("id", p.id)
            put("title", p.title)
            put("date", p.projectDate)
            put("zone", p.zoneName)
            put("verified", p.verifiedInApp)
            put("img", p.imageResKey)
            put("before", p.beforeSummary)
            put("after", p.afterSummary)
            put("uri", p.customPhotoUri ?: "")
            put("mediaUrl", p.mediaUrl ?: "")
            put("isVideo", p.isVideo)
            put("uploadError", p.uploadError ?: "")
            put("syncState", p.syncState.name)
        })
    }
}.toString()

private fun decodePortfolio(json: String): List<PortfolioItem> = runCatching {
    val arr = JSONArray(json)
    List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        val uri = o.optString("uri").takeIf { it.isNotBlank() }
        val mediaUrl = o.optString("mediaUrl").takeIf { it.isNotBlank() }
        val uploadErr = o.optString("uploadError").takeIf { it.isNotBlank() }
        PortfolioItem(
            o.getString("id"), o.getString("title"), o.getString("date"),
            o.getString("zone"), o.getBoolean("verified"), o.getString("img"),
            o.getString("before"), o.getString("after"), uri,
            mediaUrl = mediaUrl,
            isVideo = o.optBoolean("isVideo", false),
            uploadError = uploadErr,
            syncState = runCatching { SyncState.valueOf(o.optString("syncState", "SYNCED")) }.getOrDefault(SyncState.SYNCED)
        )
    }
}.getOrDefault(emptyList())

private fun encodeReels(list: List<ReelItem>): String = JSONArray().apply {
    list.forEach { r ->
        put(JSONObject().apply {
            put("id", r.id)
            put("cid", r.contractorId)
            put("title", r.title)
            put("zone", r.zoneName)
            put("views", r.views)
            put("likes", r.likes)
            put("dur", r.durationSec)
            put("img", r.imageResKey)
            put("uri", r.customPhotoUri ?: "")
            put("mediaUrl", r.mediaUrl ?: "")
            put("isVideo", r.isVideo)
            put("uploadError", r.uploadError ?: "")
            put("syncState", r.syncState.name)
        })
    }
}.toString()

private fun decodeReels(json: String): List<ReelItem> = runCatching {
    val arr = JSONArray(json)
    List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        val uri = o.optString("uri").takeIf { it.isNotBlank() }
        val mediaUrl = o.optString("mediaUrl").takeIf { it.isNotBlank() }
        val uploadErr = o.optString("uploadError").takeIf { it.isNotBlank() }
        ReelItem(
            o.getString("id"), o.getString("cid"), o.getString("title"),
            o.getString("zone"), o.getInt("views"), o.getInt("likes"),
            o.getInt("dur"), o.getString("img"), uri,
            mediaUrl = mediaUrl,
            isVideo = o.optBoolean("isVideo", false),
            uploadError = uploadErr,
            syncState = runCatching { SyncState.valueOf(o.optString("syncState", "SYNCED")) }.getOrDefault(SyncState.SYNCED)
        )
    }
}.getOrDefault(emptyList())

private fun encodeAnnexes(list: List<ScopeChangeAnnex>): String = JSONArray().apply {
    list.forEach { a ->
        put(JSONObject().apply {
            put("id", a.id)
            put("concept", a.conceptName)
            put("unit", a.unit)
            put("qty", a.quantity)
            put("price", a.unitPriceMxn)
            put("days", a.extraDays)
            put("pay", a.paymentMethod.name)
            put("note", a.note)
            put("uri", a.photoUri ?: "")
            put("approved", when (a.approvedByClient) { true -> "TRUE"; false -> "FALSE"; null -> "NULL" })
            put("paid", a.paid)
            put("ts", a.createdAtMillis)
            put("hash", a.sealedHash ?: "")
        })
    }
}.toString()

private fun decodeAnnexes(json: String): List<ScopeChangeAnnex> = runCatching {
    val arr = JSONArray(json)
    List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        ScopeChangeAnnex(
            id = o.getString("id"),
            conceptName = o.getString("concept"),
            unit = o.getString("unit"),
            quantity = o.getDouble("qty"),
            unitPriceMxn = o.getDouble("price"),
            extraDays = o.getInt("days"),
            paymentMethod = VisitPaymentMethod.valueOf(o.getString("pay")),
            note = o.getString("note"),
            photoUri = o.optString("uri").takeIf { it.isNotBlank() },
            approvedByClient = when (o.optString("approved")) {
                "TRUE" -> true
                "FALSE" -> false
                else -> null
            },
            paid = o.getBoolean("paid"),
            createdAtMillis = o.optLong("ts", System.currentTimeMillis()),
            sealedHash = o.optString("hash").takeIf { it.isNotBlank() }
        )
    }
}.getOrDefault(emptyList())

private fun PushAlertEntity.toDomain() = PushAlert(
    id = id,
    category = runCatching { AlertCategory.valueOf(categoryName) }.getOrDefault(AlertCategory.SYSTEM_SYNC),
    severity = runCatching { AlertSeverity.valueOf(severityName) }.getOrDefault(AlertSeverity.INFO),
    title = title,
    message = message,
    projectId = projectId,
    zoneName = zoneName,
    targetTabName = targetTabName,
    countdownLabel = countdownLabel,
    createdAtMillis = createdAtMillis,
    isRead = isRead,
    syncState = runCatching { SyncState.valueOf(syncStateName) }.getOrDefault(SyncState.SYNCED)
)

private fun PushAlert.toEntity() = PushAlertEntity(
    id = id,
    categoryName = category.name,
    severityName = severity.name,
    title = title,
    message = message,
    projectId = projectId,
    zoneName = zoneName,
    targetTabName = targetTabName,
    countdownLabel = countdownLabel,
    createdAtMillis = createdAtMillis,
    isRead = isRead,
    syncStateName = syncState.name
)

private fun UserPostEntity.toDomain() = UserMediaPost(
    id = id,
    ownerId = ownerId,
    authorName = authorName,
    authorRole = runCatching { AppRole.valueOf(authorRoleName) }.getOrDefault(AppRole.CLIENTE),
    type = runCatching { MediaPostType.valueOf(typeName) }.getOrDefault(MediaPostType.POST),
    title = title,
    description = description,
    mediaUrl = mediaUrl,
    localPath = localPath,
    resKey = resKey,
    mimeType = mimeType,
    isVideo = isVideo,
    zoneName = zoneName,
    durationSec = durationSec,
    likes = likes,
    views = views,
    createdAtMillis = createdAtMillis,
    syncState = runCatching { SyncState.valueOf(syncStateName) }.getOrDefault(SyncState.LOCAL_ONLY),
    uploadError = uploadError
)

private fun UserMediaPost.toEntity() = UserPostEntity(
    id = id,
    ownerId = ownerId,
    authorName = authorName,
    authorRoleName = authorRole.name,
    typeName = type.name,
    title = title,
    description = description,
    mediaUrl = mediaUrl,
    localPath = localPath,
    resKey = resKey,
    mimeType = mimeType,
    isVideo = isVideo,
    zoneName = zoneName,
    durationSec = durationSec,
    likes = likes,
    views = views,
    createdAtMillis = createdAtMillis,
    syncStateName = syncState.name,
    uploadError = uploadError
)
