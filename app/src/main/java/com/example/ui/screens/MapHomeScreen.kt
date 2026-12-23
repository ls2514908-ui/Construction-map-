package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.example.data.model.*
import com.example.data.repository.SeedData
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainUiState

@Composable
fun MapHomeScreen(
    state: MainUiState,
    onTradeFilter: (Trade?) -> Unit,
    onToggleHighRated: () -> Unit,
    onSelectZone: (String) -> Unit,
    onSelectContractor: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onScheduleVisitClick: (ContractorProfile, Boolean) -> Unit,
    onRequestService: (ContractorProfile, String) -> Unit = { _, _ -> },
    onWhatsappClick: (ContractorProfile) -> Unit = {},
    onUpdateProAvailability: (String, AvailabilityStatus) -> Unit,
    onUpdateProVehicle: (String, VehicleType) -> Unit,
    onUpdateProZone: (String, String) -> Unit = { _, _ -> },
    computeDistanceKm: (String, String) -> Double,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isProMode = state.role == AppRole.CONTRATISTA || state.role == AppRole.ARQUITECTO
    val selectedContractor = state.selectedContractor
    val clientZone = state.zones.firstOrNull { it.id == state.selectedZoneId }
    val activePro = state.activePro
    val proBaseZone = activePro?.let { pro -> state.zones.firstOrNull { it.id == pro.zoneId } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("map_home_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Offline / Pilot reminder strip
        if (!state.offlineStatus.isEffectivelyOnline) {
            item {
                Surface(
                    color = WarningAmberContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, WarningAmber.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = "Sin conexión",
                            tint = WarningAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Modo obra sin señal: usando mapa de Saltillo y contactos cacheados en Room.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = WarningAmber
                        )
                    }
                }
            }
        }

        // Pro mode controls: Semáforo de Cuadrilla + Availability + Real Vehicle + Base Zone
        if (isProMode && activePro != null) {
            item {
                ProDispatchPanel(
                    pro = activePro,
                    zones = state.zones,
                    onStatusChange = { onUpdateProAvailability(activePro.id, it) },
                    onVehicleChange = { onUpdateProVehicle(activePro.id, it) },
                    onZoneChange = { onUpdateProZone(activePro.id, it) }
                )
            }
        }

        // Client header & filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (isProMode) "Mapa de Solicitudes · Saltillo" else "Especialistas cerca de ti",
                            style = MaterialTheme.typography.headlineSmall,
                            color = GraphiteDeep
                        )
                        Text(
                            text = if (isProMode && activePro != null) {
                                "Tu base: ${proBaseZone?.name ?: activePro.zoneName} (CP ${proBaseZone?.postalCode ?: "25000"}) · Obra: ${clientZone?.name ?: "Centro"}"
                            } else {
                                "Tu zona: ${clientZone?.name ?: "Centro"} (CP ${clientZone?.postalCode ?: "25000"}) · ${state.filteredMapContractors.size} perfiles"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                    }
                    FilterChip(
                        selected = state.onlyHighRatedFilter,
                        onClick = onToggleHighRated,
                        label = { Text("4.5★–5★", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldContainer,
                            selectedLabelColor = EmeraldVerified,
                            selectedLeadingIconColor = EmeraldVerified
                        ),
                        modifier = Modifier.testTag("filter_high_rated_chip")
                    )
                }

                // Trade filter row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = state.selectedTradeFilter == null,
                        onClick = { onTradeFilter(null) },
                        label = { Text("Todos") },
                        modifier = Modifier.testTag("trade_filter_all")
                    )
                    Trade.entries.forEach { trade ->
                        FilterChip(
                            selected = state.selectedTradeFilter == trade,
                            onClick = { onTradeFilter(if (state.selectedTradeFilter == trade) null else trade) },
                            label = { Text(trade.label) },
                            modifier = Modifier.testTag("trade_filter_${trade.name.lowercase()}")
                        )
                    }
                }

                // Zone picker (Saltillo colonias + Ramos Arizpe / Arteaga)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isProMode) "ZONA DE OBRA:" else "TU ZONA:",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = GraphiteMuted
                    )
                    state.zones.forEach { zone ->
                        val selected = zone.id == state.selectedZoneId
                        Surface(
                            onClick = { onSelectZone(zone.id) },
                            shape = RoundedCornerShape(50),
                            color = when {
                                selected && zone.isForeign -> CopperDark
                                selected -> CopperPrimary
                                zone.isForeign -> CopperContainer
                                else -> SoftStoneSurface
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("zone_chip_${zone.id}")
                        ) {
                            Text(
                                text = if (zone.isForeign) "${zone.name} (Foráneo)" else "${zone.name} · ${zone.postalCode}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = when {
                                    selected -> Color.White
                                    zone.isForeign -> CopperDark
                                    else -> GraphiteDeep
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Interactive Saltillo Map Canvas
        item {
            val routeFrom = selectedContractor?.zoneId
            SaltilloMapCanvas(
                zones = state.zones,
                contractors = state.filteredMapContractors,
                selectedContractorId = state.selectedContractorId,
                routeFromZoneId = routeFrom,
                routeToZoneId = state.selectedZoneId,
                isOfflineCached = true,
                mapVersion = state.offlineStatus.mapCacheVersion,
                onContractorSelected = { onSelectContractor(it.id) },
                onZoneSelected = { onSelectZone(it.id) },
                isProMode = isProMode,
                activeProZoneId = if (isProMode) activePro?.zoneId else null
            )
        }

        // Selected Contractor Bottom Card (Uber-style summary)
        if (selectedContractor != null) {
            item {
                val distKm = computeDistanceKm(selectedContractor.zoneId, state.selectedZoneId)
                val isForeign = clientZone?.isForeign == true
                val sameZone = selectedContractor.zoneId == state.selectedZoneId
                val liveEta = estimateEtaMinutes(distKm, selectedContractor.vehicle)
                val visitFee = calculateVisitFee(
                    selectedContractor.vehicle,
                    distKm,
                    selectedContractor.isArchitect,
                    isForeign,
                    false
                )
                val destName = clientZone?.name ?: "Centro"
                SelectedContractorSheetCard(
                    contractor = selectedContractor,
                    destinationZone = destName,
                    sameZone = sameZone,
                    distanceKm = distKm,
                    etaMinutes = liveEta,
                    isForeign = isForeign,
                    isProMode = isProMode,
                    estimatedVisitFee = visitFee,
                    cashBlocked = state.activeClientContact?.cashBlocked == true,
                    onOpenProfile = { onOpenProfile(selectedContractor.id) },
                    onWhatsappContact = {
                        onWhatsappClick(selectedContractor)
                        openWhatsApp(
                            context,
                            selectedContractor.whatsappDigits,
                            "Hola ${selectedContractor.ownerName}, te contacto desde Construction Map (Saltillo). Necesito un servicio de ${selectedContractor.trade.label} en Col. $destName."
                        )
                    },
                    onRequestService = {
                        onRequestService(selectedContractor, state.selectedZoneId)
                        openWhatsApp(
                            context,
                            selectedContractor.whatsappDigits,
                            "Hola ${selectedContractor.ownerName}, quiero solicitar un servicio de ${selectedContractor.trade.label} en Col. $destName desde Construction Map."
                        )
                    },
                    onScheduleVisit = { onScheduleVisitClick(selectedContractor, false) },
                    onEmergency2h = { onScheduleVisitClick(selectedContractor, true) }
                )
            }
        }

        // Nearby directory list (quick selection even offline)
        item {
            Text(
                text = if (isProMode) "Otros profesionales en red Saltillo" else "Disponibles en tu ruta",
                style = MaterialTheme.typography.titleMedium,
                color = GraphiteDeep,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(state.filteredMapContractors, key = { it.id }) { pro ->
            val distKm = computeDistanceKm(pro.zoneId, state.selectedZoneId)
            ContractorCompactRow(
                contractor = pro,
                distanceKm = distKm,
                selected = pro.id == state.selectedContractorId,
                onClick = { onSelectContractor(pro.id) },
                onOpenProfile = { onOpenProfile(pro.id) }
            )
        }

        // Footer spacer
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun ProDispatchPanel(
    pro: ContractorProfile,
    zones: List<SaltilloZone>,
    onStatusChange: (AvailabilityStatus) -> Unit,
    onVehicleChange: (VehicleType) -> Unit,
    onZoneChange: (String) -> Unit
) {
    ArchitecturalCard(
        containerColor = GraphiteDeep,
        borderColor = Color(0xFF39424D)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pro.businessName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Semáforo de Cuadrilla: ${pro.activeWorksCount}/${pro.maxConcurrentWorks} obras activas",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCFD6DE)
                )
            }
            val semColor = when {
                pro.activeWorksCount >= pro.maxConcurrentWorks -> AlertCrimson
                pro.activeWorksCount == pro.maxConcurrentWorks - 1 -> WarningAmber
                else -> EmeraldBright
            }
            StatusBadge(
                text = when {
                    pro.activeWorksCount >= pro.maxConcurrentWorks -> "Al límite"
                    pro.activeWorksCount == pro.maxConcurrentWorks - 1 -> "Media carga"
                    else -> "Cupo libre"
                },
                containerColor = semColor.copy(alpha = 0.22f),
                contentColor = Color.White,
                icon = Icons.Rounded.Traffic
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AvailabilityStatus.entries.forEach { st ->
                val selected = pro.availability == st
                val accent = when (st) {
                    AvailabilityStatus.DISPONIBLE -> EmeraldVerified
                    AvailabilityStatus.AGENDA -> AgendaBlue
                    AvailabilityStatus.OCUPADO -> UnavailableGray
                }
                Surface(
                    onClick = { onStatusChange(st) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) accent else GraphiteSurface,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pro_status_${st.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Text(
                            text = when (st) {
                                AvailabilityStatus.DISPONIBLE -> "Disponible"
                                AvailabilityStatus.AGENDA -> "Solo Agenda"
                                AvailabilityStatus.OCUPADO -> "Ocupado"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "VEHÍCULO REAL DE SALIDA (INDEPENDIENTE DEL OFICIO):",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF9AA4B2)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VehicleType.entries.forEach { v ->
                val selected = pro.vehicle == v
                Surface(
                    onClick = { onVehicleChange(v) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) CopperPrimary else GraphiteSurface,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(1.dp, if (selected) CopperPrimary else Color(0xFF39424D), RoundedCornerShape(10.dp))
                        .testTag("vehicle_pick_${v.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = v.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1
                        )
                        Text(
                            text = "${formatMxnCompact(v.baseFee)}+${v.perKmRate.toInt()}/km",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) Color(0xFFFFEDE0) else Color(0xFFB5BDC7),
                            maxLines = 1
                        )
                        Text(
                            text = "${formatMxnCompact(v.halfHourRate)}/30m",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) Color(0xFFFFEDE0) else Color(0xFF9AA4B2),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "TU ZONA BASE EN EL MAPA (UBICACIÓN DEL PIN):",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF9AA4B2)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            zones.forEach { zone ->
                val selected = zone.id == pro.zoneId
                Surface(
                    onClick = { onZoneChange(zone.id) },
                    shape = RoundedCornerShape(50),
                    color = if (selected) EmeraldVerified else GraphiteSurface,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .border(
                            1.dp,
                            if (selected) EmeraldBright else Color(0xFF39424D),
                            RoundedCornerShape(50)
                        )
                        .testTag("pro_zone_chip_${zone.id}")
                ) {
                    Text(
                        text = "${zone.name} · ${zone.postalCode}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (selected) Color.White else Color(0xFFCFD6DE),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedContractorSheetCard(
    contractor: ContractorProfile,
    destinationZone: String,
    sameZone: Boolean,
    distanceKm: Double,
    etaMinutes: Int,
    isForeign: Boolean,
    isProMode: Boolean,
    estimatedVisitFee: Double,
    cashBlocked: Boolean,
    onOpenProfile: () -> Unit,
    onWhatsappContact: () -> Unit,
    onRequestService: () -> Unit,
    onScheduleVisit: () -> Unit,
    onEmergency2h: () -> Unit
) {
    ArchitecturalCard(borderColor = CopperPrimary.copy(alpha = 0.55f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(14.dp))
            ) {
                ProjectArtwork(
                    resKey = contractor.avatarResKey,
                    contentDescription = contractor.businessName,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = contractor.businessName,
                        style = MaterialTheme.typography.titleMedium,
                        color = GraphiteDeep,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = "Verificado",
                        tint = EmeraldVerified,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = if (sameZone) {
                        "${contractor.trade.label} · Misma zona: ${contractor.zoneName} (${String.format("%.1f", distanceKm)} km)"
                    } else {
                        "${contractor.trade.label} · ${contractor.zoneName} → $destinationZone (${String.format("%.1f", distanceKm)} km)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = GraphiteMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBadge(
                        text = String.format("%.2f ★", contractor.rating),
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldVerified
                    )
                    StatusBadge(
                        text = "ETA $etaMinutes min",
                        containerColor = AgendaBlueContainer,
                        contentColor = AgendaBlue
                    )
                    if (isForeign) {
                        StatusBadge(
                            text = "Foráneo",
                            containerColor = CopperContainer,
                            contentColor = CopperDark
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = SubtleOutline)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                if (isProMode) {
                    val baseTech = if (contractor.isArchitect) 350.0 else 120.0
                    Text(
                        text = "Visita ${contractor.vehicle.shortLabel} (100% bonificable si contrata)",
                        style = MaterialTheme.typography.labelSmall,
                        color = GraphiteMuted
                    )
                    Text(
                        text = formatMxn(estimatedVisitFee),
                        style = MaterialTheme.typography.titleLarge,
                        color = GraphiteDeep
                    )
                    Text(
                        text = "Base ${formatMxnCompact(contractor.vehicle.baseFee + baseTech)} + ${String.format("%.1f", distanceKm)} km×${formatMxnCompact(contractor.vehicle.perKmRate)} + ${formatMxnCompact(contractor.vehicle.halfHourRate)}/30m",
                        style = MaterialTheme.typography.labelSmall,
                        color = CopperDark
                    )
                } else {
                    Text(
                        text = "Contacto directo · Cero comisiones",
                        style = MaterialTheme.typography.labelSmall,
                        color = GraphiteMuted
                    )
                    Text(
                        text = if (contractor.availability == AvailabilityStatus.DISPONIBLE) "Disponible hoy" else contractor.availability.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldVerified
                    )
                }
            }
            TextButton(
                onClick = onOpenProfile,
                modifier = Modifier.testTag("open_contractor_profile_button")
            ) {
                Text("Ver perfil")
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }

        if (cashBlocked && isProMode) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Cuenta de cliente en modo Solo Transferencia Previa por historial de impago.",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = AlertCrimson
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isProMode) {
                Button(
                    onClick = onScheduleVisit,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("schedule_visit_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = GraphiteDeep),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.EventAvailable, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Agendar Visita")
                }
                if (contractor.emergencyAvailable) {
                    Button(
                        onClick = onEmergency2h,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("emergency_visit_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Urgencia 2h")
                    }
                }
            } else {
                Button(
                    onClick = onWhatsappContact,
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 48.dp)
                        .testTag("whatsapp_contact_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Contactar por WhatsApp", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onRequestService,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("request_service_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CopperDark)
                ) {
                    Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Solicitar servicio", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ContractorCompactRow(
    contractor: ContractorProfile,
    distanceKm: Double,
    selected: Boolean,
    onClick: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val dotColor = when {
        contractor.quarantined -> AlertCrimson
        contractor.availability == AvailabilityStatus.DISPONIBLE -> EmeraldVerified
        contractor.availability == AvailabilityStatus.AGENDA -> AgendaBlue
        else -> UnavailableGray
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) CopperContainer.copy(alpha = 0.45f) else PureSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (selected) CopperPrimary else SubtleOutline, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contractor.businessName,
                    style = MaterialTheme.typography.titleSmall,
                    color = GraphiteDeep,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${contractor.trade.label} · ${contractor.vehicle.shortLabel} · ${String.format("%.1f", distanceKm)} km",
                    style = MaterialTheme.typography.bodySmall,
                    color = GraphiteMuted
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format("%.2f ★", contractor.rating),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (contractor.rating >= 4.5) EmeraldVerified else WarningAmber
                )
                Text(
                    text = "${contractor.completedWorks} obras",
                    style = MaterialTheme.typography.labelSmall,
                    color = GraphiteMuted
                )
            }
            IconButton(onClick = onOpenProfile) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Abrir perfil",
                    tint = GraphiteMuted
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MapHomeScreenPreview() {
    ConstructionMapTheme {
        MapHomeScreen(
            state = MainUiState(
                zones = SeedData.saltilloZones,
                contractors = SeedData.contractors,
                clientContacts = SeedData.clientContacts,
                projects = SeedData.initialProjects,
                tabulador = SeedData.tabuladorItems
            ),
            onTradeFilter = {},
            onToggleHighRated = {},
            onSelectZone = {},
            onSelectContractor = {},
            onOpenProfile = {},
            onScheduleVisitClick = { _, _ -> },
            onUpdateProAvailability = { _, _ -> },
            onUpdateProVehicle = { _, _ -> },
            computeDistanceKm = { _, _ -> 4.2 }
        )
    }
}
