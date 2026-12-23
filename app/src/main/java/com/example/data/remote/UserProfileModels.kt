package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.model.AppRole
import com.example.data.model.Trade
import com.example.data.model.VehicleType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AccountType(val label: String, val shortLabel: String) {
    CLIENTE("Cliente", "Cliente"),
    CONTRATISTA("Contratista / Empresa", "Contratista"),
    ARQUITECTO("Arquitecto / Especialista", "Arquitecto");

    fun toAppRole(): AppRole = when (this) {
        CLIENTE -> AppRole.CLIENTE
        CONTRATISTA -> AppRole.CONTRATISTA
        ARQUITECTO -> AppRole.ARQUITECTO
    }

    val isContractorSide: Boolean
        get() = this == CONTRATISTA || this == ARQUITECTO

    companion object {
        fun fromString(value: String?): AccountType = when (value) {
            "CONTRATISTA" -> CONTRATISTA
            "ARQUITECTO" -> ARQUITECTO
            else -> CLIENTE
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserAccountDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val activeAccountType: String = AccountType.CLIENTE.name,
    val googleEmail: String = "",
    val displayName: String = "",
    val contactEmail: String = "",
    val phone: String = "",
    val zoneId: String = "z_sanpatricio",
    val zoneName: String = "San Patricio",
    val photoUrl: String = "",
    val followersCount: Int = 0,
    val clientProfileReady: Boolean = false,
    val contractorProfileReady: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val accountTypeEnum: AccountType
        get() = AccountType.fromString(activeAccountType)
}

@Keep
@IgnoreExtraProperties
data class RoleProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val profileType: String = AccountType.CLIENTE.name,
    val googleEmail: String = "",
    val contactEmail: String = "",
    val phone: String = "",
    val fullName: String = "",
    val businessName: String = "",
    val trade: String = Trade.ALBANILERIA.name,
    val vehicle: String = VehicleType.PICKUP_VAN.name,
    val zoneId: String = "z_sanpatricio",
    val zoneName: String = "San Patricio",
    val clabe: String = "",
    val bio: String = "",
    val photoUrl: String = "",
    val followersCount: Int = 0,
    val projectsCount: Int = 0,
    val profileCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val typeEnum: AccountType
        get() = AccountType.fromString(profileType)

    val tradeEnum: Trade
        get() = Trade.entries.firstOrNull { it.name == trade } ?: Trade.ALBANILERIA

    val vehicleEnum: VehicleType
        get() = VehicleType.entries.firstOrNull { it.name == vehicle } ?: VehicleType.PICKUP_VAN
}

@Keep
@IgnoreExtraProperties
data class UserPostDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorRole: String = AccountType.CLIENTE.name,
    val type: String = "POST", // POST | VIDEO | REEL
    val title: String = "",
    val description: String = "",
    val mediaUrl: String = "", // Permanent Firebase Storage https:// downloadUrl only
    val mimeType: String = "image/jpeg",
    val zoneName: String = "Saltillo",
    val isVideo: Boolean = false,
    val durationSec: Int = 0,
    val likes: Int = 0,
    val views: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PendingProfileOnboarding(
    val accountType: AccountType = AccountType.CLIENTE,
    val contactEmail: String = "",
    val phone: String = "",
    val fullName: String = "",
    val businessName: String = "",
    val trade: Trade = Trade.ALBANILERIA,
    val vehicle: VehicleType = VehicleType.PICKUP_VAN,
    val zoneId: String = "z_sanpatricio",
    val zoneName: String = "San Patricio"
)
