package com.example.data.model

import java.security.MessageDigest
import java.text.NumberFormat
import java.util.Locale

enum class AppRole(val label: String, val shortLabel: String) {
    CLIENTE("App Cliente", "Cliente"),
    ARQUITECTO("App Arquitecto", "Arquitecto"),
    CONTRATISTA("App Contratista", "Contratista")
}

enum class Trade(val label: String, val isSpecialist: Boolean = false) {
    ALBANILERIA("Albañilería"),
    PLOMERIA("Plomería"),
    ELECTRICIDAD("Electricidad"),
    PINTURA("Pintura"),
    TABLAROCA("Tablaroca"),
    HERRERIA("Herrería"),
    ARQUITECTURA("Arquitectura", isSpecialist = true)
}

enum class AvailabilityStatus(val label: String) {
    DISPONIBLE("Disponible hoy"),
    AGENDA("Solo agenda"),
    OCUPADO("No disponible")
}

enum class VehicleType(
    val label: String,
    val shortLabel: String,
    val baseFee: Double,
    val perKmRate: Double,
    val foreignFee: Double,
    val halfHourRate: Double
) {
    MOTO_COMPACTO("Moto / Auto compacto", "Moto / Auto", 80.0, 8.0, 70.0, 120.0),
    PICKUP_VAN("Pickup 4 / 6 cil", "Pickup 4/6 cil", 150.0, 14.0, 120.0, 160.0),
    CAMION_REMOLQUE("Pickup V8 / Carga", "Pickup V8", 240.0, 22.0, 180.0, 220.0)
}

enum class LaborRegime(val label: String, val description: String) {
    NOMINA("Nómina", "Factor carga social y ausentismo"),
    DESTAJO("Destajo", "Validado vs. tabulador piso + merma"),
    POR_HORA("Por hora", "Eficiencia operativa 75%–85%")
}

enum class VisitPaymentMethod(val label: String) {
    TRANSFERENCIA_PREVIA("Transferencia previa"),
    EFECTIVO_AL_LLEGAR("Efectivo al llegar")
}

enum class ProjectStatus(val label: String) {
    VISITA_AGENDADA("Visita agendada"),
    EN_RUTA("En ruta"),
    COTIZADO("Cotizado"),
    EN_PROCESO("En proceso"),
    EN_PAUSA("En pausa"),
    IMPAGO("Impago"),
    CONCLUIDO_PAGADO("Concluido y Pagado")
}

enum class SyncState(val label: String) {
    SYNCED("Sincronizado"),
    PENDING_SYNC("Pendiente de sync"),
    LOCAL_ONLY("Solo local")
}

enum class ChargeMode(val label: String) {
    UNITARIO("Por unidad / destajo"),
    JORNADA("Por jornada (2+ personas)")
}

enum class DisputeOutcome(val label: String) {
    OPEN_48H("Aclaración 48 h abierta"),
    CLIENT_DEFAULT_CONFIRMED("Impago de cliente confirmado"),
    CONTRACTOR_STRIKE("Strike y cuarentena a contratista"),
    SETTLED("Liquidado — bloqueo levantado")
}

enum class AlertCategory(val label: String) {
    GPS_ARRIVAL("GPS"),
    PAYMENT_CONFIRMED("Pagos"),
    DISPUTE_48H("Disputas"),
    SYSTEM_SYNC("Sync"),
    MESSAGE("Mensajes"),
    COMMENT("Comentarios"),
    FOLLOWER("Seguidores")
}

enum class MediaPostType(val label: String) {
    POST("Publicación"),
    VIDEO("Video"),
    REEL("Reel")
}

data class UserMediaPost(
    val id: String,
    val ownerId: String = "local",
    val authorName: String = "",
    val authorRole: AppRole = AppRole.CLIENTE,
    val type: MediaPostType = MediaPostType.POST,
    val title: String = "",
    val description: String = "",
    val mediaUrl: String = "", // Permanent https:// Firebase Storage downloadURL ONLY (never blob:)
    val localPath: String? = null, // App-internal cm_media file path fallback
    val resKey: String = "masonry",
    val mimeType: String = "image/jpeg",
    val isVideo: Boolean = false,
    val zoneName: String = "Saltillo",
    val durationSec: Int = 0,
    val likes: Int = 0,
    val views: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val syncState: SyncState = SyncState.LOCAL_ONLY,
    val uploadError: String? = null
)

enum class AlertSeverity {
    INFO,
    SUCCESS,
    WARNING,
    CRITICAL
}

data class PushAlert(
    val id: String,
    val category: AlertCategory,
    val severity: AlertSeverity,
    val title: String,
    val message: String,
    val projectId: String? = null,
    val zoneName: String = "Saltillo",
    val targetTabName: String = "OBRAS", // "OBRAS" or "AI_ARBITER"
    val countdownLabel: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val syncState: SyncState = SyncState.SYNCED
)

data class SaltilloZone(
    val id: String,
    val name: String,
    val postalCode: String,
    val mapX: Float, // 0f..1f normalized
    val mapY: Float, // 0f..1f normalized
    val isForeign: Boolean = false,
    val baseDistanceKmFromCenter: Double = 3.5,
    val cachedTileVersion: String = "v2.4-saltillo",
    val cachedAtMillis: Long = System.currentTimeMillis()
)

data class TabuladorItem(
    val id: String,
    val concept: String,
    val trade: Trade,
    val unit: String,
    val floorPriceMxn: Double,
    val initialFloorPriceMxn: Double,
    val suggestedMaterialCost: Double,
    val defaultMaterialBrand: String,
    val isArchitectConcept: Boolean = false
)

data class MaterialRef(
    val id: String,
    val brand: String,
    val product: String,
    val unit: String,
    val priceMxn: Double,
    val storeUrl: String,
    val storeName: String
)

data class PortfolioItem(
    val id: String,
    val title: String,
    val projectDate: String,
    val zoneName: String,
    val verifiedInApp: Boolean,
    val imageResKey: String, // "masonry", "interior", "plumbing", "architect"
    val beforeSummary: String,
    val afterSummary: String,
    val customPhotoUri: String? = null,
    val mediaUrl: String? = null,
    val isVideo: Boolean = false,
    val uploadError: String? = null,
    val syncState: SyncState = SyncState.SYNCED
)

data class ReelItem(
    val id: String,
    val contractorId: String,
    val title: String,
    val zoneName: String,
    val views: Int,
    val likes: Int,
    val durationSec: Int,
    val imageResKey: String,
    val customPhotoUri: String? = null,
    val mediaUrl: String? = null,
    val isVideo: Boolean = false,
    val uploadError: String? = null,
    val syncState: SyncState = SyncState.SYNCED
)

data class MonthlyMetric(
    val month: String,
    val quotedMxn: Double,
    val closedMxn: Double
)

data class ContractorProfile(
    val id: String,
    val businessName: String,
    val ownerName: String,
    val trade: Trade,
    val isArchitect: Boolean,
    val phone: String,
    val whatsappDigits: String,
    val zoneId: String,
    val zoneName: String,
    val rating: Double,
    val completedWorks: Int,
    val availability: AvailabilityStatus,
    val vehicle: VehicleType,
    val activeWorksCount: Int,
    val maxConcurrentWorks: Int,
    val strikes: Int,
    val quarantined: Boolean,
    val suspended: Boolean,
    val mapX: Float,
    val mapY: Float,
    val etaMinutes: Int,
    val reelViewsTotal: Int,
    val whatsappClicksTotal: Int,
    val bio: String,
    val clabe: String,
    val avatarResKey: String,
    val emergencyAvailable: Boolean,
    val monthlyMetrics: List<MonthlyMetric>,
    val portfolio: List<PortfolioItem>,
    val reels: List<ReelItem>,
    val syncState: SyncState = SyncState.SYNCED,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class ScopeChangeAnnex(
    val id: String,
    val conceptName: String,
    val unit: String,
    val quantity: Double,
    val unitPriceMxn: Double,
    val extraDays: Int,
    val paymentMethod: VisitPaymentMethod,
    val note: String,
    val photoUri: String? = null,
    val approvedByClient: Boolean? = null, // null = pending, true = approved, false = rejected
    val paid: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val sealedHash: String? = null
) {
    val totalMxn: Double get() = quantity * unitPriceMxn
}

data class ActiveProject(
    val id: String,
    val title: String,
    val clientName: String,
    val clientZoneId: String,
    val clientZoneName: String,
    val clientPhone: String,
    val clientReputation: Double,
    val contractorId: String,
    val contractorName: String,
    val trade: Trade,
    val vehicle: VehicleType,
    val distanceKm: Double,
    val isForeign: Boolean,
    val isUrgent2h: Boolean,
    val visitFeeMxn: Double,
    val visitPaymentMethod: VisitPaymentMethod,
    val receiptPhotoUri: String? = null,
    val gpsArrivedAtMillis: Long? = null,
    val waitMinutesLimit: Int = 15,
    val visitUnpaidIncident: Boolean = false,
    val contractorNoShowIncident: Boolean = false,
    val quotedSubtotalMxn: Double,
    val includeIva: Boolean,
    val quoteHonestSeal: Boolean,
    val status: ProjectStatus,
    val clientConfirmedClose: Boolean = false,
    val contractorConfirmedClose: Boolean = false,
    val annexes: List<ScopeChangeAnnex> = emptyList(),
    val disputeOutcome: DisputeOutcome? = null,
    val disputeRemainingHours: Int = 48,
    val disputeRemainingMinutes: Int = 0,
    val clientEvidenceNote: String = "",
    val contractorEvidenceNote: String = "",
    val clientEvidenceUri: String? = null,
    val contractorEvidenceUri: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val syncState: SyncState = SyncState.SYNCED
) {
    val approvedAnnexesTotalMxn: Double
        get() = annexes.filter { it.approvedByClient == true }.sumOf { it.totalMxn }

    val baseAfterCreditMxn: Double
        get() = (quotedSubtotalMxn - visitFeeMxn).coerceAtLeast(0.0)

    val grandTotalMxn: Double
        get() {
            val base = baseAfterCreditMxn + approvedAnnexesTotalMxn
            return if (includeIva) base * 1.16 else base
        }

    val hasUnpaidApprovedAnnex: Boolean
        get() = annexes.any { it.approvedByClient == true && !it.paid }

    val isCloseFrozenByDispute: Boolean
        get() = disputeOutcome == DisputeOutcome.OPEN_48H || status == ProjectStatus.IMPAGO

    val quoteLineItemsCountLabel: String
        get() = if (annexes.isEmpty()) "1 partida base"
        else "1 base + ${annexes.size} anexo${if (annexes.size == 1) "" else "s"}"
}

data class ClientProjectRating(
    val projectId: String,
    val stars: Int,
    val comment: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

fun computeQuoteIntegrityHash(project: ActiveProject): String {
    val annexesFingerprint = project.annexes.joinToString(";") { a ->
        "${a.id}:${a.conceptName}:${a.quantity}:${a.unitPriceMxn}:${a.approvedByClient ?: "P"}"
    }
    val payload = buildString {
        append(project.id).append('|')
        append(project.contractorId).append('|')
        append(String.format(Locale.US, "%.2f", project.quotedSubtotalMxn)).append('|')
        append(project.includeIva).append('|')
        append(String.format(Locale.US, "%.2f", project.visitFeeMxn)).append('|')
        append(String.format(Locale.US, "%.2f", project.grandTotalMxn)).append('|')
        append(annexesFingerprint)
    }
    return runCatching {
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.take(4).joinToString("") { "%02X".format(it) }
        "CM-SLW-$hex"
    }.getOrElse {
        val fallback = (payload.hashCode().toUInt().toString(16)).uppercase().padStart(8, '0').take(8)
        "CM-SLW-$fallback"
    }
}

enum class QuoteApprovalStatus(val label: String) {
    PENDIENTE("Pendiente de aprobación"),
    APROBADA("Aprobada por Cliente"),
    RECHAZADA("Rechazada por Cliente")
}

data class QuoteLineItem(
    val id: String,
    val tabuladorId: String,
    val concept: String,
    val unit: String,
    val floorPriceMxn: Double,
    val enteredLaborPriceMxn: Double,
    val quantity: Double,
    val materialBrand: String,
    val materialUnitCost: Double,
    val deliveryChecked: Boolean = false,
    val finalEvidencePhotoUri: String? = null,
    val deliveryNote: String = ""
) {
    val effectiveLaborUnit: Double get() = maxOf(enteredLaborPriceMxn, floorPriceMxn)
    val wasClampedToFloor: Boolean get() = enteredLaborPriceMxn < floorPriceMxn
    val laborTotal: Double get() = effectiveLaborUnit * quantity
    val materialTotal: Double get() = materialUnitCost * quantity
    val isDeliveryComplete: Boolean get() = deliveryChecked && !finalEvidencePhotoUri.isNullOrBlank()
}

enum class PdfPaperFormat(
    val label: String,
    val widthPt: Int,
    val heightPt: Int
) {
    LETTER("Carta (8.5×11\")", 612, 792),
    A4("A4 (210×297 mm)", 595, 842)
}

data class DailySiteLogEntry(
    val id: String,
    val dateLabel: String,
    val progressPct: Int,
    val photoUri: String? = null,
    val note: String
)

data class ExecutiveQuoteLineRow(
    val index: Int,
    val concept: String,
    val quantityLabel: String,
    val materialBrand: String,
    val integratedUnitMxn: Double,
    val integratedTotalMxn: Double
)

data class ExecutiveQuoteBreakdown(
    val rows: List<ExecutiveQuoteLineRow>,
    val subtotalBeforeCreditMxn: Double,
    val visitCreditMxn: Double,
    val subtotalAfterCreditMxn: Double,
    val ivaAmountMxn: Double,
    val grandTotalMxn: Double,
    val milestone30StartMxn: Double,
    val milestone40ProgressMxn: Double,
    val milestone30DeliveryMxn: Double,
    val honestSealActive: Boolean,
    val folio: String,
    val verificationHash: String
)

data class QuoteDraft(
    val projectTitle: String = "Remodelación muro y fachada",
    val clientName: String = "Mariana Garza",
    val zoneName: String = "San Patricio",
    val lines: List<QuoteLineItem> = emptyList(),
    val regime: LaborRegime = LaborRegime.DESTAJO,
    val payrollLoadPct: Double = 24.0,
    val wastePct: Double = 8.0,
    val hourEfficiencyPct: Double = 80.0,
    val chargeMode: ChargeMode = ChargeMode.UNITARIO,
    val crewPlanned: Int = 2,
    val crewCheckedIn: Int = 2,
    val heavyMachineryCost: Double = 0.0,
    val heavyMachineryEvidenceUri: String? = null,
    val indirectPct: Double = 10.0,
    val contingencyPct: Double = 5.0,
    val profitPct: Double = 28.0,
    val includeIva: Boolean = false,
    val visitCreditMxn: Double = 290.0,
    val approvalStatus: QuoteApprovalStatus = QuoteApprovalStatus.PENDIENTE,
    val approvalUpdatedAtMillis: Long = 0L,
    val rejectionReason: String = "",
    val updatedAtMillis: Long = 0L,
    val beforePhotoUri: String? = null,
    val proposalPhotoUri: String? = null,
    val beforeLabel: String = "Estado actual del sitio",
    val proposalLabel: String = "Propuesta técnica",
    val validityDays: Int = 15,
    val dailyLogs: List<DailySiteLogEntry> = emptyList()
) {
    val completedDeliveriesCount: Int get() = lines.count { it.isDeliveryComplete }
}

/**
 * Computes client-safe integrated unit prices and totals WITHOUT exposing any private margins
 * (floor prices, waste %, payroll %, indirect %, contingency %, or profit %).
 */
fun computeExecutiveQuoteBreakdown(
    draft: QuoteDraft,
    contractor: ContractorProfile?
): ExecutiveQuoteBreakdown {
    val rawLaborCost = draft.lines.sumOf { it.laborTotal }
    val materialCost = draft.lines.sumOf { it.materialTotal }
    val regimeAdjustedLabor = when (draft.regime) {
        LaborRegime.NOMINA -> rawLaborCost * (1.0 + draft.payrollLoadPct / 100.0)
        LaborRegime.DESTAJO -> rawLaborCost * (1.0 + draft.wastePct / 100.0)
        LaborRegime.POR_HORA -> rawLaborCost / (draft.hourEfficiencyPct / 100.0).coerceIn(0.75, 0.85)
    }
    val crewMultiplier = if (draft.chargeMode == ChargeMode.JORNADA && draft.crewPlanned > 0) {
        (draft.crewCheckedIn.toDouble() / draft.crewPlanned.toDouble()).coerceIn(0.25, 1.0)
    } else 1.0
    val effectiveMachinery = if (draft.heavyMachineryEvidenceUri != null) draft.heavyMachineryCost else 0.0
    val directCost = (regimeAdjustedLabor * crewMultiplier) + materialCost + effectiveMachinery
    val indirectAmount = directCost * (draft.indirectPct / 100.0)
    val contingencyAmount = directCost * (draft.contingencyPct / 100.0)
    val baseBeforeProfit = directCost + indirectAmount + contingencyAmount
    val profitAmount = baseBeforeProfit * (draft.profitPct / 100.0)
    val subtotalBeforeCredit = baseBeforeProfit + profitAmount
    val subtotalAfterCredit = (subtotalBeforeCredit - draft.visitCreditMxn).coerceAtLeast(0.0)
    val ivaAmount = if (draft.includeIva) subtotalAfterCredit * 0.16 else 0.0
    val grandTotal = subtotalAfterCredit + ivaAmount

    val scaleFactor = if (directCost > 0.0) subtotalBeforeCredit / directCost else 1.0
    val rows = draft.lines.mapIndexed { idx, line ->
        val integratedUnit = (line.effectiveLaborUnit + line.materialUnitCost) * scaleFactor
        val integratedTotal = integratedUnit * line.quantity
        ExecutiveQuoteLineRow(
            index = idx + 1,
            concept = line.concept,
            quantityLabel = "${line.quantity.toInt()} ${line.unit}",
            materialBrand = line.materialBrand,
            integratedUnitMxn = integratedUnit,
            integratedTotalMxn = integratedTotal
        )
    }

    val isFloorRespected = draft.lines.all { !it.wasClampedToFloor }
    val noGhostMachinery = draft.heavyMachineryCost == 0.0 || draft.heavyMachineryEvidenceUri != null
    val brandMaterialsOk = draft.lines.all { it.materialBrand.isNotBlank() }
    val honestSeal = isFloorRespected && noGhostMachinery && brandMaterialsOk

    val payload = buildString {
        append(draft.projectTitle).append('|')
        append(draft.clientName).append('|')
        append(draft.zoneName).append('|')
        append(contractor?.id.orEmpty()).append('|')
        append(String.format(java.util.Locale.US, "%.2f", grandTotal)).append('|')
        append(draft.includeIva).append('|')
        draft.lines.forEach { l ->
            append(l.id).append(':').append(l.quantity).append(':')
                .append(String.format(java.util.Locale.US, "%.2f", l.effectiveLaborUnit)).append(';')
        }
    }
    val shortHex = runCatching {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        digest.take(4).joinToString("") { "%02X".format(it) }
    }.getOrElse {
        (payload.hashCode().toUInt().toString(16)).uppercase().padStart(8, '0').take(8)
    }
    val folio = "COT-SLW-${shortHex.take(6)}"
    val hash = "CM-SLW-$shortHex"

    return ExecutiveQuoteBreakdown(
        rows = rows,
        subtotalBeforeCreditMxn = subtotalBeforeCredit,
        visitCreditMxn = draft.visitCreditMxn,
        subtotalAfterCreditMxn = subtotalAfterCredit,
        ivaAmountMxn = ivaAmount,
        grandTotalMxn = grandTotal,
        milestone30StartMxn = grandTotal * 0.30,
        milestone40ProgressMxn = grandTotal * 0.40,
        milestone30DeliveryMxn = grandTotal * 0.30,
        honestSealActive = honestSeal,
        folio = folio,
        verificationHash = hash
    )
}

data class SyncQueueItem(
    val id: Long = 0,
    val operationType: String, // CREATE / UPDATE / APPROVE / DISPUTE / APPEAL
    val entityType: String,    // PROYECTO / CONTACTO / MAPA / TABULADOR / ANEXO
    val entityId: String,
    val summary: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val retryCount: Int = 0,
    val status: String = "PENDIENTE" // PENDIENTE / ERROR / SYNCED
)

data class OfflineStatusSummary(
    val deviceOnline: Boolean = true,
    val simulatedOffline: Boolean = false,
    val isSyncing: Boolean = false,
    val pendingQueueCount: Int = 0,
    val cachedZonesCount: Int = 0,
    val cachedContactsCount: Int = 0,
    val cachedProjectsCount: Int = 0,
    val lastSyncedAtMillis: Long = 0L,
    val mapCacheVersion: String = "v2.4-saltillo"
) {
    val isEffectivelyOnline: Boolean get() = deviceOnline && !simulatedOffline
}

data class ClientContact(
    val id: String,
    val name: String,
    val zoneName: String,
    val phone: String,
    val reputation: Double,
    val completedJobs: Int,
    val cashBlocked: Boolean,
    val debtFlag: Boolean
)

fun formatMxn(amount: Double): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale("es", "MX"))
    formatter.maximumFractionDigits = 0
    return formatter.format(amount) + " MXN"
}

fun formatMxnCompact(amount: Double): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale("es", "MX"))
    formatter.maximumFractionDigits = 0
    return formatter.format(amount)
}

enum class QuoteDecision(val label: String) {
    PENDIENTE("Cotización pendiente"),
    ACEPTADA("Contratada"),
    RECHAZADA("Rechazada (sin reembolso)")
}

data class VisitFeeBreakdown(
    val distanceKm: Double,
    val perKmRateMxn: Double,
    val travelCostMxn: Double,
    val surveyBaseFeeMxn: Double,
    val foreignSurchargeMxn: Double,
    val urgentSurchargeMxn: Double,
    val blocks30Min: Int,
    val ratePer30MinMxn: Double,
    val timeBlocksCostMxn: Double
) {
    val totalMxn: Double
        get() = travelCostMxn + surveyBaseFeeMxn + foreignSurchargeMxn + urgentSurchargeMxn + timeBlocksCostMxn
}

data class VisitMeterState(
    val projectId: String,
    val verificationPin: String,
    val pinVerifiedAtMillis: Long? = null,
    val timerRunning: Boolean = false,
    val accumulatedSeconds: Long = 0L,
    val lastStartedAtMillis: Long? = null,
    val extra30MinBlocksOverride: Int = 0,
    val isRefundableIfHired: Boolean = true,
    val quoteDecision: QuoteDecision = QuoteDecision.PENDIENTE,
    val noShowReported: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun currentElapsedSeconds(nowMillis: Long = System.currentTimeMillis()): Long {
        val runningExtra = if (timerRunning && lastStartedAtMillis != null) {
            ((nowMillis - lastStartedAtMillis) / 1000L).coerceAtLeast(0L)
        } else 0L
        return (accumulatedSeconds + runningExtra).coerceAtLeast(0L)
    }

    fun billed30MinBlocks(nowMillis: Long = System.currentTimeMillis()): Int {
        if (pinVerifiedAtMillis == null && extra30MinBlocksOverride <= 0) return 0
        val elapsed = currentElapsedSeconds(nowMillis)
        val fromTime = if (elapsed > 0L) ((elapsed + 1799L) / 1800L).toInt() else 1
        return maxOf(fromTime, extra30MinBlocksOverride).coerceAtLeast(1)
    }

    val isBonusCredited: Boolean
        get() = isRefundableIfHired && quoteDecision != QuoteDecision.RECHAZADA

    val bonusStatusLabel: String
        get() = when {
            quoteDecision == QuoteDecision.RECHAZADA -> "Visita cobrada sin reembolso (cotización rechazada)"
            !isRefundableIfHired -> "Visita NO bonificable (cargo fijo)"
            quoteDecision == QuoteDecision.ACEPTADA -> "100% bonificada en la obra contratada"
            else -> "100% bonificable si contrata"
        }
}

fun generateVisitPin(projectId: String): String {
    val raw = (projectId.hashCode() and 0x7FFFFFFF) % 9000 + 1000
    return raw.toString()
}

fun calculateVisitBreakdown(
    vehicle: VehicleType,
    distanceKm: Double,
    isArchitect: Boolean,
    isForeign: Boolean,
    isUrgent2h: Boolean,
    blocks30Min: Int = 0
): VisitFeeBreakdown {
    val safeKm = distanceKm.coerceAtLeast(0.0)
    val safeBlocks = blocks30Min.coerceAtLeast(0)
    val travelCost = safeKm * vehicle.perKmRate
    val technicalBase = if (isArchitect) 350.0 else 120.0
    val surveyBaseFee = vehicle.baseFee + technicalBase
    val foreignCost = if (isForeign) vehicle.foreignFee else 0.0
    val urgentCost = if (isUrgent2h) 180.0 else 0.0
    val timeCost = safeBlocks * vehicle.halfHourRate
    return VisitFeeBreakdown(
        distanceKm = safeKm,
        perKmRateMxn = vehicle.perKmRate,
        travelCostMxn = travelCost,
        surveyBaseFeeMxn = surveyBaseFee,
        foreignSurchargeMxn = foreignCost,
        urgentSurchargeMxn = urgentCost,
        blocks30Min = safeBlocks,
        ratePer30MinMxn = vehicle.halfHourRate,
        timeBlocksCostMxn = timeCost
    )
}

fun calculateVisitFee(
    vehicle: VehicleType,
    distanceKm: Double,
    isArchitect: Boolean,
    isForeign: Boolean,
    isUrgent2h: Boolean
): Double = calculateVisitBreakdown(
    vehicle = vehicle,
    distanceKm = distanceKm,
    isArchitect = isArchitect,
    isForeign = isForeign,
    isUrgent2h = isUrgent2h,
    blocks30Min = 0
).totalMxn

fun estimateEtaMinutes(distanceKm: Double, vehicle: VehicleType): Int {
    val minutesPerKm = when (vehicle) {
        VehicleType.MOTO_COMPACTO -> 2.1
        VehicleType.PICKUP_VAN -> 2.6
        VehicleType.CAMION_REMOLQUE -> 3.3
    }
    return kotlin.math.round(6.0 + distanceKm * minutesPerKm).toInt().coerceIn(8, 65)
}

enum class TransferStatus(val label: String) {
    SIN_COMPROBANTE("Sin comprobante"),
    COMPROBANTE_ENVIADO("Comprobante enviado")
}

data class PaymentProtectionState(
    val projectId: String,
    val method: VisitPaymentMethod = VisitPaymentMethod.EFECTIVO_AL_LLEGAR,
    val clientCashDelivered: Boolean = false,
    val clientCashDeliveredAtMillis: Long? = null,
    val proCashReceived: Boolean = false,
    val proCashReceivedAtMillis: Long? = null,
    val receiptFolio: String? = null,
    val receiptAmountMxn: Double? = null,
    val receiptTimestampMillis: Long? = null,
    val receiptGpsLabel: String? = null,
    val transferProofUri: String? = null,
    val transferAmountMxn: Double? = null,
    val transferReference: String = "",
    val transferStatus: TransferStatus = TransferStatus.SIN_COMPROBANTE,
    val transferMismatchWarning: String? = null,
    val transferSentAtMillis: Long? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val isCashDoubleConfirmed: Boolean
        get() = clientCashDelivered && proCashReceived && !receiptFolio.isNullOrBlank()
}

sealed interface TransferValidationResult {
    data class Valid(
        val amountMxn: Double,
        val mismatchWarning: String?
    ) : TransferValidationResult

    data class Invalid(
        val message: String
    ) : TransferValidationResult
}

fun validateTransferInput(
    amountText: String,
    proofUri: String?,
    pendingBalanceMxn: Double
): TransferValidationResult {
    if (proofUri.isNullOrBlank()) {
        return TransferValidationResult.Invalid("Adjunta el archivo del comprobante antes de enviar.")
    }
    val cleaned = amountText.trim().replace(",", "").replace("$", "")
    if (cleaned.isEmpty()) {
        return TransferValidationResult.Invalid("Ingresa el monto numérico de la transferencia (mayor a 0).")
    }
    if (cleaned.equals("NaN", ignoreCase = true) || cleaned.equals("Infinity", ignoreCase = true) || cleaned.equals("-Infinity", ignoreCase = true)) {
        return TransferValidationResult.Invalid("Monto inválido (NaN/no numérico). Ingresa una cantidad válida mayor a 0.")
    }
    val parsed = cleaned.toDoubleOrNull()
    if (parsed == null || parsed.isNaN() || !parsed.isFinite()) {
        return TransferValidationResult.Invalid("Monto inválido. Escribe solo números mayores a 0.")
    }
    if (parsed <= 0.0) {
        return TransferValidationResult.Invalid("El monto debe ser estrictamente mayor a $0 MXN.")
    }
    val warning = if (pendingBalanceMxn > 0.0 && kotlin.math.abs(parsed - pendingBalanceMxn) > 0.5) {
        "Aviso: el monto ingresado (${formatMxn(parsed)}) difiere del saldo pendiente (${formatMxn(pendingBalanceMxn)}). Puedes continuar si se trata de un abono o ajuste."
    } else null
    return TransferValidationResult.Valid(amountMxn = parsed, mismatchWarning = warning)
}

fun generateReceiptFolio(projectId: String, timestampMillis: Long): String {
    val seed = "${projectId}_$timestampMillis"
    val code = runCatching {
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        digest.take(4).joinToString("") { "%02X".format(it) }
    }.getOrElse {
        (seed.hashCode().toUInt().toString(16)).uppercase().padStart(8, '0').take(8)
    }
    return "REC-CM-$code"
}

fun formatReceiptDate(timestampMillis: Long): String {
    val sdf = java.text.SimpleDateFormat("dd/MM/yyyy", Locale("es", "MX"))
    return sdf.format(java.util.Date(timestampMillis))
}

fun formatReceiptTime(timestampMillis: Long): String {
    val sdf = java.text.SimpleDateFormat("HH:mm:ss", Locale("es", "MX"))
    return sdf.format(java.util.Date(timestampMillis))
}

fun zoneGpsLabel(zone: SaltilloZone?, fallbackZoneName: String): String {
    val lat = 25.49 - ((zone?.mapY ?: 0.45f) * 0.14)
    val lon = -101.07 + ((zone?.mapX ?: 0.52f) * 0.18)
    val name = zone?.name ?: fallbackZoneName
    return String.format(Locale.US, "%.4f, %.4f", lat, lon) + " ($name, Saltillo)"
}

val DISPUTE_REASON_TAGS: List<String> = listOf(
    "No se presentó",
    "Trabajo incompleto",
    "Mala calidad",
    "Cobro distinto"
)

fun PaymentProtectionState?.hasVerifiedPaymentForRating(): Boolean {
    if (this == null) return false
    val cashConfirmed = isCashDoubleConfirmed || clientCashDelivered
    val transferValid = transferStatus == TransferStatus.COMPROBANTE_ENVIADO &&
        !transferProofUri.isNullOrBlank() &&
        (transferAmountMxn ?: 0.0) > 0.0
    return cashConfirmed || transferValid
}




