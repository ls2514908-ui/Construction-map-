package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainUiState
import kotlinx.coroutines.delay

@Composable
fun ProjectsVisitsScreen(
    state: MainUiState,
    onAttachReceipt: (String, String) -> Unit,
    onStartRoute: (String) -> Unit,
    onRegisterGps: (String) -> Unit,
    onReportVisitUnpaid: (String) -> Unit,
    onReportNoShow: (String) -> Unit,
    onOpenAnnexModal: (ActiveProject) -> Unit,
    onRespondAnnex: (String, String, Boolean) -> Unit,
    onMarkAnnexPaid: (String, String) -> Unit,
    onOpenDispute: (String) -> Unit,
    onOpenAiArbiter: (ActiveProject) -> Unit,
    onConfirmBilateral: (String, Boolean) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var pendingReceiptProjectId by remember { mutableStateOf<String?>(null) }

    val receiptPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val pid = pendingReceiptProjectId
        if (uri != null && pid != null) {
            onAttachReceipt(pid, uri.toString())
        }
        pendingReceiptProjectId = null
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Golden rule banner: Zero escrow
        item {
            Surface(
                color = GraphiteDeep,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = EmeraldBright,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = "Regla de Oro: Cero Custodia de Dinero",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Text(
                            text = "Todos los pagos son directos entre cliente y profesional. Cada acción se guarda primero en Room (offline-first).",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCFD6DE)
                        )
                    }
                }
            }
        }

        if (state.projects.isEmpty()) {
            item {
                ArchitecturalCard {
                    Text("Aún no tienes obras o visitas registradas.", style = MaterialTheme.typography.titleSmall)
                    Text("Agenda una visita desde el Mapa de Saltillo.", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                }
            }
        } else {
            items(state.projects, key = { it.id }) { project ->
                val pro = state.contractors.firstOrNull { it.id == project.contractorId }
                ProjectCard(
                    project = project,
                    contractorClabe = pro?.clabe ?: "012078004512389014",
                    role = state.role,
                    onCopyClabe = { clabe ->
                        clipboard.setText(AnnotatedString(clabe))
                        onMessage("CLABE copiada al portapapeles")
                    },
                    onUploadReceipt = {
                        pendingReceiptProjectId = project.id
                        receiptPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onStartRoute = { onStartRoute(project.id) },
                    onRegisterGps = { onRegisterGps(project.id) },
                    onReportVisitUnpaid = { onReportVisitUnpaid(project.id) },
                    onReportNoShow = { onReportNoShow(project.id) },
                    onAddAnnex = { onOpenAnnexModal(project) },
                    onRespondAnnex = { annexId, approve -> onRespondAnnex(project.id, annexId, approve) },
                    onMarkAnnexPaid = { annexId -> onMarkAnnexPaid(project.id, annexId) },
                    onOpenDispute = { onOpenDispute(project.id) },
                    onOpenAiArbiter = { onOpenAiArbiter(project) },
                    onConfirmBilateral = { asClient -> onConfirmBilateral(project.id, asClient) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun ProjectCard(
    project: ActiveProject,
    contractorClabe: String,
    role: AppRole,
    onCopyClabe: (String) -> Unit,
    onUploadReceipt: () -> Unit,
    onStartRoute: () -> Unit,
    onRegisterGps: () -> Unit,
    onReportVisitUnpaid: () -> Unit,
    onReportNoShow: () -> Unit,
    onAddAnnex: () -> Unit,
    onRespondAnnex: (String, Boolean) -> Unit,
    onMarkAnnexPaid: (String) -> Unit,
    onOpenDispute: () -> Unit,
    onOpenAiArbiter: () -> Unit,
    onConfirmBilateral: (Boolean) -> Unit
) {
    // Live wait timer when GPS arrival is registered during visit
    var remainingSeconds by remember(project.gpsArrivedAtMillis, project.waitMinutesLimit) {
        mutableIntStateOf(
            if (project.gpsArrivedAtMillis != null) {
                val elapsed = ((System.currentTimeMillis() - project.gpsArrivedAtMillis) / 1000L).toInt()
                (project.waitMinutesLimit * 60 - elapsed).coerceAtLeast(0)
            } else 0
        )
    }

    LaunchedEffect(project.gpsArrivedAtMillis) {
        if (project.gpsArrivedAtMillis != null && (project.status == ProjectStatus.VISITA_AGENDADA || project.status == ProjectStatus.EN_RUTA)) {
            while (remainingSeconds > 0) {
                delay(1000L)
                remainingSeconds = (remainingSeconds - 1).coerceAtLeast(0)
            }
        }
    }

    val statusStyle = when (project.status) {
        ProjectStatus.VISITA_AGENDADA -> AgendaBlueContainer to AgendaBlue
        ProjectStatus.EN_RUTA -> CopperContainer to CopperDark
        ProjectStatus.COTIZADO -> SoftStoneSurface to GraphiteDeep
        ProjectStatus.EN_PROCESO -> EmeraldContainer to EmeraldVerified
        ProjectStatus.EN_PAUSA -> WarningAmberContainer to WarningAmber
        ProjectStatus.IMPAGO -> AlertCrimsonContainer to AlertCrimson
        ProjectStatus.CONCLUIDO_PAGADO -> EmeraldContainer to EmeraldVerified
    }

    ArchitecturalCard(
        borderColor = if (project.status == ProjectStatus.IMPAGO) AlertCrimson.copy(alpha = 0.7f) else SubtleOutline
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = project.title, style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
                Text(
                    text = "${project.contractorName} · ${project.clientName} (${project.clientZoneName})",
                    style = MaterialTheme.typography.bodySmall,
                    color = GraphiteMuted
                )
            }
            StatusBadge(
                text = project.status.label,
                containerColor = statusStyle.first,
                contentColor = statusStyle.second
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Sync + seals row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge(
                text = if (project.syncState == SyncState.PENDING_SYNC) "Pendiente sync" else "Sincronizado",
                containerColor = if (project.syncState == SyncState.PENDING_SYNC) WarningAmberContainer else EmeraldContainer,
                contentColor = if (project.syncState == SyncState.PENDING_SYNC) WarningAmber else EmeraldVerified,
                icon = if (project.syncState == SyncState.PENDING_SYNC) Icons.Rounded.CloudUpload else Icons.Rounded.CloudDone
            )
            if (project.quoteHonestSeal) {
                StatusBadge(
                    text = "Cotización Honesta",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified,
                    icon = Icons.Rounded.VerifiedUser
                )
            }
            if (project.isUrgent2h) {
                StatusBadge(
                    text = "Urgencia 2h",
                    containerColor = CopperContainer,
                    contentColor = CopperDark,
                    icon = Icons.Rounded.FlashOn
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Totals breakdown
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SoftStoneSurface)
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Visita (${project.vehicle.shortLabel})", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                Text(formatMxnCompact(project.visitFeeMxn), style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                Text(project.visitPaymentMethod.label, style = MaterialTheme.typography.labelSmall, color = CopperDark)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Total obra${if (project.includeIva) " + IVA" else ""}", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                Text(formatMxn(project.grandTotalMxn), style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
                Text("Visita 100% bonificada", style = MaterialTheme.typography.labelSmall, color = EmeraldVerified)
            }
        }

        // Visit CLABE / Transfer / GPS Check-in block
        if (project.status == ProjectStatus.VISITA_AGENDADA || project.status == ProjectStatus.EN_RUTA) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = SubtleOutline)
            Spacer(modifier = Modifier.height(8.dp))

            if (project.visitPaymentMethod == VisitPaymentMethod.TRANSFERENCIA_PREVIA) {
                Surface(
                    color = AgendaBlueContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("CLABE Transferencia Previa", style = MaterialTheme.typography.labelSmall, color = AgendaBlue)
                            Text(contractorClabe, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                        }
                        IconButton(onClick = { onCopyClabe(contractorClabe) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar CLABE", tint = AgendaBlue)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onUploadReceipt,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("upload_receipt_${project.id}"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (project.receiptPhotoUri != null) "Comprobante ✓" else "Subir ticket")
                    }
                    Button(
                        onClick = onStartRoute,
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("En camino")
                    }
                }
            } else {
                // Cash on arrival + GPS Check-in + 15 min timer
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRegisterGps,
                        colors = ButtonDefaults.buttonColors(containerColor = GraphiteDeep),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("gps_checkin_${project.id}"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Llegada GPS")
                    }
                    if (project.status == ProjectStatus.VISITA_AGENDADA) {
                        OutlinedButton(
                            onClick = onStartRoute,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Iniciar ruta")
                        }
                    }
                }
                if (project.gpsArrivedAtMillis != null) {
                    val mm = remainingSeconds / 60
                    val ss = remainingSeconds % 60
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "⏱ Temporizador de espera activo: ${String.format("%02d:%02d", mm, ss)} min",
                        style = MaterialTheme.typography.labelLarge,
                        color = CopperDark
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onReportVisitUnpaid,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColors(contentColor = AlertCrimson)
                ) {
                    Text("Impago en visita", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = onReportNoShow,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColors(contentColor = WarningAmber)
                ) {
                    Text("No-show / Strike", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Scope Change Annexes
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = SubtleOutline)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Anexos de Cambio de Alcance (${project.annexes.size})",
                style = MaterialTheme.typography.titleSmall,
                color = GraphiteDeep
            )
            if (project.status != ProjectStatus.CONCLUIDO_PAGADO) {
                TextButton(
                    onClick = onAddAnnex,
                    modifier = Modifier.testTag("add_annex_${project.id}")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Agregar Anexo")
                }
            }
        }

        project.annexes.forEach { annex ->
            Surface(
                color = when {
                    annex.approvedByClient == false -> UnavailableGrayContainer
                    annex.approvedByClient == true && annex.paid -> EmeraldContainer.copy(alpha = 0.6f)
                    annex.approvedByClient == true -> WarningAmberContainer.copy(alpha = 0.65f)
                    else -> SoftStoneSurface
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${annex.conceptName} · ${annex.quantity.toInt()} ${annex.unit}",
                            style = MaterialTheme.typography.titleSmall,
                            color = GraphiteDeep
                        )
                        Text(
                            text = formatMxnCompact(annex.totalMxn),
                            style = MaterialTheme.typography.titleSmall,
                            color = CopperDark
                        )
                    }
                    Text(
                        text = "${annex.note} · +${annex.extraDays} día(s) · ${annex.paymentMethod.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = GraphiteMuted
                    )
                    if (annex.sealedHash != null) {
                        Text(
                            text = "🔒 Sello inmutable: ${annex.sealedHash}" + if (annex.paid) " · Pagado" else " · Pago pendiente",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (annex.paid) EmeraldVerified else WarningAmber
                        )
                    }
                    if (annex.approvedByClient == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onRespondAnnex(annex.id, true) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Aprobar y sellar")
                            }
                            OutlinedButton(
                                onClick = { onRespondAnnex(annex.id, false) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Rechazar")
                            }
                        }
                    } else if (annex.approvedByClient == true && !annex.paid) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onMarkAnnexPaid(annex.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Confirmar pago")
                            }
                            OutlinedButton(
                                onClick = onOpenDispute,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson)
                            ) {
                                Text("Disputa 48 h")
                            }
                        }
                    }
                }
            }
        }

        // AI-only autonomous arbitration trigger for disputed/defaulted projects
        if (project.status == ProjectStatus.IMPAGO || project.disputeOutcome != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onOpenAiArbiter,
                colors = ButtonDefaults.buttonColors(containerColor = GraphiteDeep),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("open_ai_arbiter_${project.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = AmberHighlight,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (project.disputeOutcome == DisputeOutcome.OPEN_48H) {
                        "Árbitro IA · Solicitar decisión (${project.disputeRemainingHours}h rest.)"
                    } else {
                        "Ver dictamen del Árbitro IA"
                    }
                )
            }
        }

        // Bilateral Close section
        if (project.status != ProjectStatus.CONCLUIDO_PAGADO) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onConfirmBilateral(true) },
                    enabled = !project.clientConfirmedClose,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (project.clientConfirmedClose) "Cliente OK ✓" else "Cerrar (Cliente)")
                }
                OutlinedButton(
                    onClick = { onConfirmBilateral(false) },
                    enabled = !project.contractorConfirmedClose,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (project.contractorConfirmedClose) "Pro OK ✓" else "Cerrar (Pro)")
                }
            }
        } else {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "✓ Cierre bilateral completado — Ambas partes liberadas en el mapa.",
                style = MaterialTheme.typography.labelLarge,
                color = EmeraldVerified
            )
        }
    }
}
