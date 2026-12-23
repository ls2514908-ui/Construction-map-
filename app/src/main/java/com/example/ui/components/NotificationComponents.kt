package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InAppPushBanner(
    alert: PushAlert?,
    onActionClick: (PushAlert) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = alert != null,
        enter = slideInVertically(
            initialOffsetY = { -it - 40 },
            animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)
        ) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it - 40 }) + fadeOut(),
        modifier = modifier
    ) {
        if (alert != null) {
            val (accentBg, accentColor, icon) = when (alert.category) {
                AlertCategory.GPS_ARRIVAL -> Triple(EmeraldContainer, EmeraldVerified, Icons.Rounded.MyLocation)
                AlertCategory.PAYMENT_CONFIRMED -> Triple(AgendaBlueContainer, AgendaBlue, Icons.Rounded.Payments)
                AlertCategory.DISPUTE_48H -> if (alert.severity == AlertSeverity.CRITICAL) {
                    Triple(AlertCrimsonContainer, AlertCrimson, Icons.Rounded.Timer)
                } else {
                    Triple(WarningAmberContainer, WarningAmber, Icons.Rounded.Gavel)
                }
                AlertCategory.SYSTEM_SYNC -> Triple(SoftStoneSurface, GraphiteDeep, Icons.Rounded.Sync)
                AlertCategory.MESSAGE -> Triple(AgendaBlueContainer, AgendaBlue, Icons.Rounded.ChatBubbleOutline)
                AlertCategory.COMMENT -> Triple(CopperContainer, CopperDark, Icons.Rounded.ModeComment)
                AlertCategory.FOLLOWER -> Triple(EmeraldContainer, EmeraldVerified, Icons.Rounded.PersonAdd)
            }
            val borderColor = if (alert.severity == AlertSeverity.CRITICAL) AlertCrimson else accentColor.copy(alpha = 0.7f)

            Surface(
                color = GraphiteDeep,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .shadow(10.dp, RoundedCornerShape(16.dp))
                    .border(1.5.dp, borderColor, RoundedCornerShape(16.dp))
                    .clickable { onActionClick(alert) }
                    .testTag("in_app_push_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accentBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!alert.countdownLabel.isNullOrBlank()) {
                                Surface(
                                    color = if (alert.severity == AlertSeverity.CRITICAL) AlertCrimson else CopperPrimary,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = alert.countdownLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = alert.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD5DBE2),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (alert.targetTabName == "AI_ARBITER") "Toca para abrir Árbitro IA →" else "Toca para ver en Obras →",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AmberHighlight
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cerrar alerta",
                            tint = Color(0xFFB5BDC7),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSimulatorSheet(
    projects: List<ActiveProject>,
    alerts: List<PushAlert>,
    unreadCount: Int,
    selectedFilter: AlertCategory?,
    osNotificationsEnabled: Boolean,
    onToggleOsNotifications: (Boolean) -> Unit,
    onSelectFilter: (AlertCategory?) -> Unit,
    onSimulateGps: (String) -> Unit,
    onSimulatePayment: (String) -> Unit,
    onSimulateDisputeStep: (projectId: String, deltaHours: Int?, setCritical: Boolean) -> Unit,
    onAlertClick: (PushAlert) -> Unit,
    onMarkAlertRead: (String) -> Unit = {},
    onMarkAllRead: () -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    var activeSubTab by remember { mutableIntStateOf(0) } // 0 = Notificaciones (lista real), 1 = Simular Push
    var selectedProjectId by remember(projects) {
        mutableStateOf(projects.firstOrNull()?.id ?: "")
    }
    val selectedProject = projects.firstOrNull { it.id == selectedProjectId } ?: projects.firstOrNull()
    val filteredAlerts = remember(alerts, selectedFilter) {
        if (selectedFilter == null) alerts else alerts.filter { it.category == selectedFilter }
    }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale("es", "MX")) }

    val pulseTransition = rememberInfiniteTransition(label = "critical_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "critical_alpha"
    )

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureSurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header with explicit Close button for mobile & desktop
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Notificaciones",
                        style = MaterialTheme.typography.headlineSmall,
                        color = GraphiteDeep
                    )
                    Text(
                        text = "Mensajes, comentarios, obras y alertas · Guardado local",
                        style = MaterialTheme.typography.bodySmall,
                        color = GraphiteMuted
                    )
                }
                StatusBadge(
                    text = if (unreadCount > 0) "$unreadCount sin leer" else "Al día",
                    containerColor = if (unreadCount > 0) AlertCrimsonContainer else EmeraldContainer,
                    contentColor = if (unreadCount > 0) AlertCrimson else EmeraldVerified
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("notifications_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar notificaciones", tint = GraphiteDeep)
                }
            }

            // Segmented Tabs: Notificaciones | Simular Push
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SoftStoneSurface)
                    .padding(4.dp)
            ) {
                listOf(0 to "Bandeja (${alerts.size})", 1 to "Simular Push").forEach { (idx, label) ->
                    val active = activeSubTab == idx
                    Surface(
                        onClick = { activeSubTab = idx },
                        color = if (active) GraphiteDeep else Color.Transparent,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag(if (idx == 0) "notif_tab_history" else "notif_tab_simulate")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) Color.White else GraphiteMuted
                            )
                        }
                    }
                }
            }

            if (activeSubTab == 1) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    // Android OS Notifications switch
                    item {
                        Surface(
                            color = SoftStoneSurface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Notificaciones del sistema Android",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = GraphiteDeep
                                    )
                                    Text(
                                        text = "Además del banner interno, envía alerta real a la bandeja (POST_NOTIFICATIONS).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GraphiteMuted
                                    )
                                }
                                Switch(
                                    checked = osNotificationsEnabled,
                                    onCheckedChange = onToggleOsNotifications,
                                    modifier = Modifier.testTag("os_notifications_switch")
                                )
                            }
                        }
                    }

                    // Project selector
                    item {
                        Text(
                            text = "OBRA OBJETIVO (SALTILLO):",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = GraphiteMuted
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            projects.forEach { proj ->
                                val selected = proj.id == selectedProject?.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedProjectId = proj.id },
                                    label = { Text("${proj.clientZoneName} · ${proj.title.take(16)}", style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CopperContainer,
                                        selectedLabelColor = CopperDark
                                    )
                                )
                            }
                        }
                    }

                    if (selectedProject != null) {
                        // Scenario 1: GPS Arrival
                        item {
                            SimulatorActionCard(
                                title = "Llegada GPS a obra",
                                subtitle = "Registra check-in de ${selectedProject.contractorName} e inicia espera de ${selectedProject.waitMinutesLimit} min.",
                                buttonLabel = "Disparar Llegada GPS",
                                containerColor = EmeraldContainer.copy(alpha = 0.6f),
                                accentColor = EmeraldVerified,
                                icon = Icons.Rounded.MyLocation,
                                testTag = "simulate_gps_button",
                                onClick = { onSimulateGps(selectedProject.id) }
                            )
                        }

                        // Scenario 2: Direct Payment Confirmation
                        item {
                            val unpaidAnnex = selectedProject.annexes.firstOrNull { it.approvedByClient == true && !it.paid }
                            val desc = if (unpaidAnnex != null) {
                                "Confirma pago directo del anexo '${unpaidAnnex.conceptName}' (${formatMxnCompact(unpaidAnnex.totalMxn)})."
                            } else {
                                "Confirma SPEI de visita previa por ${formatMxnCompact(selectedProject.visitFeeMxn)} (100% bonificable)."
                            }
                            SimulatorActionCard(
                                title = "Confirmación de pago directo",
                                subtitle = desc,
                                buttonLabel = if (unpaidAnnex != null) "Liquidar Anexo" else "Confirmar SPEI Visita",
                                containerColor = AgendaBlueContainer.copy(alpha = 0.65f),
                                accentColor = AgendaBlue,
                                icon = Icons.Rounded.Payments,
                                testTag = "simulate_payment_button",
                                onClick = { onSimulatePayment(selectedProject.id) }
                            )
                        }

                        // Scenario 3: 48-Hour Dispute Countdown Accelerator
                        item {
                            val isDisputeOpen = selectedProject.disputeOutcome == DisputeOutcome.OPEN_48H || selectedProject.status == ProjectStatus.IMPAGO
                            val isCritical = isDisputeOpen && selectedProject.disputeRemainingHours < 6
                            Surface(
                                color = if (isCritical) AlertCrimsonContainer else WarningAmberContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        if (isCritical) AlertCrimson.copy(alpha = 0.65f) else WarningAmber.copy(alpha = 0.5f),
                                        RoundedCornerShape(14.dp)
                                    )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .alpha(if (isCritical) pulseAlpha else 1f)
                                                    .clip(CircleShape)
                                                    .background(if (isCritical) AlertCrimson else WarningAmber)
                                            )
                                            Text(
                                                text = "Conteo regresivo Disputa 48 h",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = GraphiteDeep
                                            )
                                        }
                                        Text(
                                            text = if (isDisputeOpen) {
                                                "${selectedProject.disputeRemainingHours}h ${String.format("%02d", selectedProject.disputeRemainingMinutes)}m"
                                            } else {
                                                "Inactiva"
                                            },
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (isCritical) AlertCrimson else WarningAmber
                                        )
                                    }
                                    Text(
                                        text = if (isDisputeOpen) {
                                            "Acelera el reloj para probar alertas de advertencia (≤ 24 h) y alerta crítica (< 6 h)."
                                        } else {
                                            "Abre una disputa de aclaración de 48 h en esta obra para probar el temporizador."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GraphiteMuted
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (!isDisputeOpen) {
                                            Button(
                                                onClick = { onSimulateDisputeStep(selectedProject.id, null, false) },
                                                colors = ButtonDefaults.buttonColors(containerColor = WarningAmber),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("simulate_dispute_open_button"),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text("Abrir disputa 48 h")
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { onSimulateDisputeStep(selectedProject.id, -12, false) },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 4.dp)
                                            ) {
                                                Text("-12 h", style = MaterialTheme.typography.labelMedium)
                                            }
                                            OutlinedButton(
                                                onClick = { onSimulateDisputeStep(selectedProject.id, -24, false) },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 4.dp)
                                            ) {
                                                Text("-24 h", style = MaterialTheme.typography.labelMedium)
                                            }
                                            Button(
                                                onClick = { onSimulateDisputeStep(selectedProject.id, null, true) },
                                                colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                                                modifier = Modifier
                                                    .weight(1.3f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("simulate_dispute_critical_button"),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) {
                                                Text("Crítico < 2 h", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // History tab
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { onSelectFilter(null) },
                        label = { Text("Todas") }
                    )
                    listOf(
                        AlertCategory.GPS_ARRIVAL,
                        AlertCategory.PAYMENT_CONFIRMED,
                        AlertCategory.DISPUTE_48H,
                        AlertCategory.MESSAGE,
                        AlertCategory.COMMENT,
                        AlertCategory.FOLLOWER
                    ).forEach { cat ->
                        FilterChip(
                            selected = selectedFilter == cat,
                            onClick = { onSelectFilter(if (selectedFilter == cat) null else cat) },
                            label = { Text(cat.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = onMarkAllRead,
                        enabled = unreadCount > 0,
                        modifier = Modifier.testTag("notif_mark_all_read_button")
                    ) {
                        Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Marcar leídas")
                    }
                    TextButton(
                        onClick = onClearHistory,
                        enabled = alerts.isNotEmpty(),
                        colors = ButtonDefaults.textButtonColors(contentColor = AlertCrimson),
                        modifier = Modifier.testTag("notif_clear_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Limpiar")
                    }
                }
                if (filteredAlerts.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp)
                            .testTag("notifications_empty_state"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.NotificationsNone, contentDescription = null, tint = GraphiteMuted, modifier = Modifier.size(44.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No hay notificaciones por ahora", style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                        Text("Aquí aparecerán mensajes, comentarios, actualizaciones de obra y nuevos seguidores.", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(filteredAlerts, key = { it.id }) { alert ->
                            val (bg, fg, icon) = when (alert.category) {
                                AlertCategory.GPS_ARRIVAL -> Triple(EmeraldContainer, EmeraldVerified, Icons.Rounded.MyLocation)
                                AlertCategory.PAYMENT_CONFIRMED -> Triple(AgendaBlueContainer, AgendaBlue, Icons.Rounded.Payments)
                                AlertCategory.DISPUTE_48H -> if (alert.severity == AlertSeverity.CRITICAL) {
                                    Triple(AlertCrimsonContainer, AlertCrimson, Icons.Rounded.Timer)
                                } else {
                                    Triple(WarningAmberContainer, WarningAmber, Icons.Rounded.Gavel)
                                }
                                AlertCategory.SYSTEM_SYNC -> Triple(SoftStoneSurface, GraphiteDeep, Icons.Rounded.Sync)
                                AlertCategory.MESSAGE -> Triple(AgendaBlueContainer, AgendaBlue, Icons.Rounded.ChatBubbleOutline)
                                AlertCategory.COMMENT -> Triple(CopperContainer, CopperDark, Icons.Rounded.ModeComment)
                                AlertCategory.FOLLOWER -> Triple(EmeraldContainer, EmeraldVerified, Icons.Rounded.PersonAdd)
                            }
                            Surface(
                                onClick = { runCatching { onAlertClick(alert) } },
                                color = if (alert.isRead) PureSurface else bg.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, if (alert.isRead) SubtleOutline else fg.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(bg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = alert.title,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = if (alert.isRead) FontWeight.Medium else FontWeight.Bold
                                                ),
                                                color = GraphiteDeep,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = timeFormat.format(Date(alert.createdAtMillis)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GraphiteMuted
                                            )
                                        }
                                        Text(alert.message, style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (!alert.countdownLabel.isNullOrBlank()) {
                                                Text(alert.countdownLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = fg)
                                            }
                                            Text(
                                                text = if (alert.syncState == SyncState.PENDING_SYNC) "Pend. sync" else "Room OK",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (alert.syncState == SyncState.PENDING_SYNC) WarningAmber else EmeraldVerified
                                            )
                                            if (!alert.isRead) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(CopperPrimary)
                                                )
                                                TextButton(
                                                    onClick = { onMarkAlertRead(alert.id) },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                                ) {
                                                    Text("Marcar leída", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimulatorActionCard(
    title: String,
    subtitle: String,
    buttonLabel: String,
    containerColor: Color,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(testTag),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(buttonLabel)
            }
        }
    }
}
