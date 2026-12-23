package com.example.data.model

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
    val foreignFee: Double
) {
    MOTO_COMPACTO("Moto / Auto compacto", "Moto / Auto", 80.0, 8.0, 70.0),
    PICKUP_VAN("Pickup / Van", "Pickup / Van", 150.0, 14.0, 120.0),
    CAMION_REMOLQUE("Camión / Remolque", "Camión", 320.0, 24.0, 250.0)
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
    val materialUnitCost: Double
) {
    val effectiveLaborUnit: Double get() = maxOf(enteredLaborPriceMxn, floorPriceMxn)
    val wasClampedToFloor: Boolean get() = enteredLaborPriceMxn < floorPriceMxn
    val laborTotal: Double get() = effectiveLaborUnit * quantity
    val materialTotal: Double get() = materialUnitCost * quantity
}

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
    val visitCreditMxn: Double = 290.0
)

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

fun calculateVisitFee(
    vehicle: VehicleType,
    distanceKm: Double,
    isArchitect: Boolean,
    isForeign: Boolean,
    isUrgent2h: Boolean
): Double {
    val technicalFee = if (isArchitect) 350.0 else 120.0
    val distanceCost = distanceKm * vehicle.perKmRate
    val foreignCost = if (isForeign) vehicle.foreignFee else 0.0
    val urgentCost = if (isUrgent2h) 180.0 else 0.0
    return vehicle.baseFee + distanceCost + foreignCost + urgentCost
}

fun estimateEtaMinutes(distanceKm: Double, vehicle: VehicleType): Int {
    val minutesPerKm = when (vehicle) {
        VehicleType.MOTO_COMPACTO -> 2.1
        VehicleType.PICKUP_VAN -> 2.6
        VehicleType.CAMION_REMOLQUE -> 3.3
    }
    return kotlin.math.round(6.0 + distanceKm * minutesPerKm).toInt().coerceIn(8, 65)
}

