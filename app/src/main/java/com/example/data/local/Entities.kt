package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saltillo_zones")
data class SaltilloZoneEntity(
    @PrimaryKey val id: String,
    val name: String,
    val postalCode: String,
    val mapX: Float,
    val mapY: Float,
    val isForeign: Boolean,
    val baseDistanceKmFromCenter: Double,
    val cachedTileVersion: String,
    val cachedAtMillis: Long
)

@Entity(tableName = "tabulador_items")
data class TabuladorEntity(
    @PrimaryKey val id: String,
    val concept: String,
    val tradeName: String,
    val unit: String,
    val floorPriceMxn: Double,
    val initialFloorPriceMxn: Double,
    val suggestedMaterialCost: Double,
    val defaultMaterialBrand: String,
    val isArchitectConcept: Boolean
)

@Entity(tableName = "contractors")
data class ContractorEntity(
    @PrimaryKey val id: String,
    val businessName: String,
    val ownerName: String,
    val tradeName: String,
    val isArchitect: Boolean,
    val phone: String,
    val whatsappDigits: String,
    val zoneId: String,
    val zoneName: String,
    val rating: Double,
    val completedWorks: Int,
    val availabilityName: String,
    val vehicleName: String,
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
    val monthlyMetricsJson: String,
    val portfolioJson: String,
    val reelsJson: String,
    val syncStateName: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val clientName: String,
    val clientZoneId: String,
    val clientZoneName: String,
    val clientPhone: String,
    val clientReputation: Double,
    val contractorId: String,
    val contractorName: String,
    val tradeName: String,
    val vehicleName: String,
    val distanceKm: Double,
    val isForeign: Boolean,
    val isUrgent2h: Boolean,
    val visitFeeMxn: Double,
    val visitPaymentMethodName: String,
    val receiptPhotoUri: String?,
    val gpsArrivedAtMillis: Long?,
    val waitMinutesLimit: Int,
    val visitUnpaidIncident: Boolean,
    val contractorNoShowIncident: Boolean,
    val quotedSubtotalMxn: Double,
    val includeIva: Boolean,
    val quoteHonestSeal: Boolean,
    val statusName: String,
    val clientConfirmedClose: Boolean,
    val contractorConfirmedClose: Boolean,
    val annexesJson: String,
    val disputeOutcomeName: String?,
    val disputeRemainingHours: Int,
    val disputeRemainingMinutes: Int = 0,
    val clientEvidenceNote: String,
    val contractorEvidenceNote: String,
    val clientEvidenceUri: String?,
    val contractorEvidenceUri: String?,
    val createdAtMillis: Long,
    val syncStateName: String
)

@Entity(tableName = "client_contacts")
data class ClientContactEntity(
    @PrimaryKey val id: String,
    val name: String,
    val zoneName: String,
    val phone: String,
    val reputation: Double,
    val completedJobs: Int,
    val cashBlocked: Boolean,
    val debtFlag: Boolean
)

@Entity(tableName = "sync_queue")
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val operationType: String,
    val entityType: String,
    val entityId: String,
    val summary: String,
    val createdAtMillis: Long,
    val retryCount: Int = 0,
    val status: String = "PENDIENTE"
)

@Entity(tableName = "app_meta")
data class AppMetaEntity(
    @PrimaryKey val key: String,
    val value: String
)

@Entity(tableName = "push_alerts")
data class PushAlertEntity(
    @PrimaryKey val id: String,
    val categoryName: String,
    val severityName: String,
    val title: String,
    val message: String,
    val projectId: String?,
    val zoneName: String,
    val targetTabName: String,
    val countdownLabel: String?,
    val createdAtMillis: Long,
    val isRead: Boolean,
    val syncStateName: String
)

@Entity(tableName = "user_posts")
data class UserPostEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val authorName: String,
    val authorRoleName: String,
    val typeName: String,
    val title: String,
    val description: String,
    val mediaUrl: String,
    val localPath: String?,
    val resKey: String,
    val mimeType: String,
    val isVideo: Boolean,
    val zoneName: String,
    val durationSec: Int,
    val likes: Int,
    val views: Int,
    val createdAtMillis: Long,
    val syncStateName: String,
    val uploadError: String?
)
