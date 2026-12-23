package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    onConfirmPayment: (String) -> Unit = {},
    onSubmitRating: (String, Int, String) -> Unit = { _, _, _ -> },
    onOpenDisputeWithNote: (String, String) -> Unit = { id, _ -> onOpenDispute(id) },
    onOpenDisputeWithEvidence: (String, List<String>, String, List<String>) -> Boolean = { _, _, _, _ -> false },
    onVerifyVisitPin: (String, String) -> Unit = { _, _ -> },
    onToggleVisitTimer: (String) -> Unit = {},
    onAddVisit30MinBlock: (String) -> Unit = {},
    onToggleVisitBonus: (String, Boolean) -> Unit = { _, _ -> },
    onSetVisitQuoteDecision: (String, QuoteDecision) -> Unit = { _, _ -> },
    onClientCashDelivered: (String) -> Unit = {},
    onProCashReceived: (String) -> Unit = {},
    onSubmitTransferProof: (String, String?, String, String) -> TransferValidationResult = { _, _, _, _ -> TransferValidationResult.Invalid("No configurado") },
    onApproveQuote: () -> Boolean = { false },
    onRejectQuote: (String) -> Boolean = { false },
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var pendingReceiptProjectId by remember { mutableStateOf<String?>(null) }
    var ratingDialogProject by remember { mutableStateOf<ActiveProject?>(null) }
    var paymentDialogProject by remember { mutableStateOf<ActiveProject?>(null) }
    var showClientQuoteDialog by remember { mutableStateOf(false) }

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
            .background(MaterialTheme.colorScheme.background)
            .testTag("obras_list"),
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

        if (state.role == AppRole.CLIENTE && state.quoteDraft.lines.isNotEmpty()) {
            item {
                val qStatus = state.quoteDraft.approvalStatus
                val badgeBg = when (qStatus) {
                    QuoteApprovalStatus.APROBADA -> EmeraldContainer
                    QuoteApprovalStatus.RECHAZADA -> AlertCrimsonContainer
                    QuoteApprovalStatus.PENDIENTE -> WarningAmberContainer
                }
                val badgeFg = when (qStatus) {
                    QuoteApprovalStatus.APROBADA -> EmeraldVerified
                    QuoteApprovalStatus.RECHAZADA -> AlertCrimson
                    QuoteApprovalStatus.PENDIENTE -> WarningAmber
                }
                ArchitecturalCard(
                    borderColor = badgeFg.copy(alpha = 0.45f),
                    modifier = Modifier.testTag("client_quote_review_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Cotización recibida",
                                style = MaterialTheme.typography.titleSmall,
                                color = GraphiteDeep
                            )
                            Text(
                                text = "${state.quoteDraft.projectTitle} · ${state.quoteDraft.lines.size} partidas · Checklist ${state.quoteDraft.completedDeliveriesCount}/${state.quoteDraft.lines.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GraphiteMuted
                            )
                        }
                        StatusBadge(
                            text = when (qStatus) {
                                QuoteApprovalStatus.APROBADA -> "Aprobada"
                                QuoteApprovalStatus.RECHAZADA -> "Rechazada"
                                QuoteApprovalStatus.PENDIENTE -> "Por revisar"
                            },
                            containerColor = badgeBg,
                            contentColor = badgeFg
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { showClientQuoteDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = GraphiteDeep),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_client_quote_button")
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Revisar cotización (solo lectura)")
                    }
                }
            }
        }

        if (state.projects.isEmpty()) {
            item {
                val isProMode = state.role != AppRole.CLIENTE
                ArchitecturalCard {
                    Text("Aún no tienes obras o visitas registradas.", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (isProMode) "Agenda una visita desde Despacho o emite una cotización."
                        else "Solicita un servicio desde el Mapa de Saltillo o por WhatsApp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GraphiteMuted
                    )
                }
            }
        } else {
            items(state.projects, key = { it.id }) { project ->
                val pro = state.contractors.firstOrNull { it.id == project.contractorId }
                val rating = state.clientRatings[project.id]
                val meter = state.visitMeters[project.id] ?: VisitMeterState(
                    projectId = project.id,
                    verificationPin = generateVisitPin(project.id)
                )
                ProjectCard(
                    project = project,
                    contractorClabe = pro?.clabe ?: "012078004512389014",
                    isArchitectPro = pro?.isArchitect == true || project.trade == Trade.ARQUITECTURA,
                    role = state.role,
                    clientRating = rating,
                    visitMeter = meter,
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
                    onConfirmBilateral = { asClient -> onConfirmBilateral(project.id, asClient) },
                    onConfirmPayment = { paymentDialogProject = project },
                    onOpenRateModal = { ratingDialogProject = project },
                    onVerifyVisitPin = { pin -> onVerifyVisitPin(project.id, pin) },
                    onToggleVisitTimer = { onToggleVisitTimer(project.id) },
                    onAddVisit30MinBlock = { onAddVisit30MinBlock(project.id) },
                    onToggleVisitBonus = { refundable -> onToggleVisitBonus(project.id, refundable) },
                    onSetVisitQuoteDecision = { decision -> onSetVisitQuoteDecision(project.id, decision) },
                    onOpenPaymentModal = { paymentDialogProject = project },
                    paymentProtection = state.paymentProtections[project.id]
                )
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }

    paymentDialogProject?.let { dialogProject ->
        val latestProject = state.projects.firstOrNull { it.id == dialogProject.id } ?: dialogProject
        val pro = state.contractors.firstOrNull { it.id == latestProject.contractorId }
        val meter = state.visitMeters[latestProject.id] ?: VisitMeterState(
            projectId = latestProject.id,
            verificationPin = generateVisitPin(latestProject.id)
        )
        val payment = state.paymentProtections[latestProject.id] ?: PaymentProtectionState(
            projectId = latestProject.id,
            method = latestProject.visitPaymentMethod
        )
        PaymentProtectionDialog(
            project = latestProject,
            role = state.role,
            visitMeter = meter,
            payment = payment,
            contractorClabe = pro?.clabe ?: "012078004512389014",
            onVerifyPin = { pin -> onVerifyVisitPin(latestProject.id, pin) },
            onClientCashDelivered = { onClientCashDelivered(latestProject.id) },
            onProCashReceived = { onProCashReceived(latestProject.id) },
            onSubmitTransfer = { uri, amountText, ref ->
                onSubmitTransferProof(latestProject.id, uri, amountText, ref)
            },
            onDismiss = { paymentDialogProject = null }
        )
    }

    ratingDialogProject?.let { dialogProject ->
        val latestProject = state.projects.firstOrNull { it.id == dialogProject.id } ?: dialogProject
        val existingRating = state.clientRatings[latestProject.id]
        val paymentProtection = state.paymentProtections[latestProject.id]
        RateProjectDialog(
            project = latestProject,
            existingRating = existingRating,
            paymentProtection = paymentProtection,
            onSubmitRating = { stars, comment ->
                onSubmitRating(latestProject.id, stars, comment)
                ratingDialogProject = null
            },
            onOpenDisputeWithEvidence = { tags, comment, photos ->
                val ok = onOpenDisputeWithEvidence(latestProject.id, tags, comment, photos)
                if (ok) {
                    ratingDialogProject = null
                }
                ok
            },
            onDismiss = { ratingDialogProject = null }
        )
    }

    if (showClientQuoteDialog && state.role == AppRole.CLIENTE) {
        Dialog(
            onDismissRequest = { showClientQuoteDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("client_quote_modal")
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        color = PureSurface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cotización (Solo lectura)",
                                style = MaterialTheme.typography.titleMedium,
                                color = GraphiteDeep
                            )
                            IconButton(
                                onClick = { showClientQuoteDialog = false },
                                modifier = Modifier.testTag("client_quote_modal_close_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cerrar cotización")
                            }
                        }
                    }
                    QuoterScreen(
                        state = state,
                        onUpdateDraft = { onMessage("Acción bloqueada: el Cliente no puede editar la cotización.") },
                        onToggleClientView = {},
                        onAddLine = { onMessage("Acción bloqueada: el Cliente no puede agregar partidas.") },
                        onRemoveLine = { onMessage("Acción bloqueada: el Cliente no puede eliminar partidas.") },
                        onSaveQuote = { _, _ -> onMessage("Acción bloqueada: solo el Pro puede emitir cotizaciones.") },
                        onMessage = onMessage,
                        onApproveQuote = onApproveQuote,
                        onRejectQuote = onRejectQuote,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectCard(
    project: ActiveProject,
    contractorClabe: String,
    isArchitectPro: Boolean,
    role: AppRole,
    clientRating: ClientProjectRating?,
    visitMeter: VisitMeterState,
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
    onConfirmBilateral: (Boolean) -> Unit,
    onConfirmPayment: () -> Unit,
    onOpenRateModal: () -> Unit,
    onVerifyVisitPin: (String) -> Unit,
    onToggleVisitTimer: () -> Unit,
    onAddVisit30MinBlock: () -> Unit,
    onToggleVisitBonus: (Boolean) -> Unit,
    onSetVisitQuoteDecision: (QuoteDecision) -> Unit,
    onOpenPaymentModal: () -> Unit = {},
    paymentProtection: PaymentProtectionState? = null
) {
    val isProMode = role == AppRole.CONTRATISTA || role == AppRole.ARQUITECTO
    val quoteFolioHash = remember(
        project.id,
        project.contractorId,
        project.quotedSubtotalMxn,
        project.includeIva,
        project.visitFeeMxn,
        project.annexes
    ) {
        computeQuoteIntegrityHash(project)
    }

    // Live wait timer when GPS arrival is registered during visit (Pro view)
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
        borderColor = if (project.isCloseFrozenByDispute) AlertCrimson.copy(alpha = 0.7f) else SubtleOutline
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

        Spacer(modifier = Modifier.height(8.dp))

        // Antifraud Quote Folio / Hash linked to total and line items
        Surface(
            color = EmeraldContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, EmeraldVerified.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .testTag("quote_hash_badge_${project.id}")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Folio antifraude",
                    tint = EmeraldVerified,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Folio antifraude: $quoteFolioHash",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = GraphiteDeep
                    )
                    Text(
                        text = "Ligado a ${formatMxn(project.grandTotalMxn)} · ${project.quoteLineItemsCountLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldVerified
                    )
                }
            }
        }

        // Dispute-frozen banner (prevents final close without blank screen)
        if (project.isCloseFrozenByDispute) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = AlertCrimsonContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AlertCrimson.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .testTag("dispute_frozen_banner_${project.id}")
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ReportProblem,
                        contentDescription = "Cierre congelado",
                        tint = AlertCrimson,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Cierre definitivo congelado por disputa 48 h activa",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = AlertCrimson
                        )
                        Text(
                            text = "Tiempo restante: ${project.disputeRemainingHours}h ${String.format("%02d", project.disputeRemainingMinutes)}m · Folio protegido $quoteFolioHash",
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteDeep
                        )
                    }
                }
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
                Text(
                    text = visitMeter.bonusStatusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        visitMeter.quoteDecision == QuoteDecision.RECHAZADA -> AlertCrimson
                        visitMeter.isBonusCredited -> EmeraldVerified
                        else -> WarningAmber
                    }
                )
            }
        }

        if (!isProMode) {
            // Read-only 4-digit PIN for client to share when the specialist arrives (zero extra buttons)
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = AgendaBlueContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("client_visit_pin_badge_${project.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (visitMeter.pinVerifiedAtMillis != null) "PIN validado · Visita en curso"
                            else "Tu PIN de visita (4 dígitos)",
                            style = MaterialTheme.typography.labelSmall,
                            color = AgendaBlue
                        )
                        Text(
                            text = "Compártelo al llegar el especialista para iniciar el cronómetro.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteMuted
                        )
                    }
                    Text(
                        text = visitMeter.verificationPin,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = GraphiteDeep
                    )
                }
            }

            // Read-only summary of CLABE (no extra button on CLIENTE card)
            if (project.visitPaymentMethod == VisitPaymentMethod.TRANSFERENCIA_PREVIA) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = AgendaBlueContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text("CLABE Transferencia Directa", style = MaterialTheme.typography.labelSmall, color = AgendaBlue)
                        Text(contractorClabe, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                    }
                }
            }

            // Read-only annexes summary (no extra buttons on CLIENTE card)
            if (project.annexes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = SubtleOutline)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Partidas adicionales (${project.annexes.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = GraphiteDeep
                )
                project.annexes.forEach { annex ->
                    Surface(
                        color = SoftStoneSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${annex.conceptName} · ${annex.quantity.toInt()} ${annex.unit}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = GraphiteDeep
                                )
                                Text(
                                    text = formatMxnCompact(annex.totalMxn),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CopperDark
                                )
                            }
                            val statusText = when {
                                annex.approvedByClient == false -> "Rechazado"
                                annex.approvedByClient == true && annex.paid -> "Aprobado · Pagado"
                                annex.approvedByClient == true -> "Aprobado · Pago pendiente"
                                else -> "Pendiente de revisión"
                            }
                            Text(
                                text = "${annex.note} · $statusText",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (annex.paid) EmeraldVerified else GraphiteMuted
                            )
                        }
                    }
                }
            }

            // Existing saved client rating display (read-only)
            if (clientRating != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = SoftStoneSurface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = AmberHighlight,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Tu calificación: ${clientRating.stars}/5" +
                                if (clientRating.comment.isNotBlank()) " · \"${clientRating.comment}\"" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteDeep
                        )
                    }
                }
            }

            // Read-only digital receipt / transfer proof status on CLIENTE card
            if (paymentProtection != null && (paymentProtection.isCashDoubleConfirmed || paymentProtection.transferStatus == TransferStatus.COMPROBANTE_ENVIADO)) {
                Spacer(modifier = Modifier.height(8.dp))
                StatusBadge(
                    text = if (paymentProtection.isCashDoubleConfirmed) {
                        "Recibo digital: ${paymentProtection.receiptFolio}"
                    } else {
                        "Comprobante enviado · ${formatMxnCompact(paymentProtection.transferAmountMxn ?: 0.0)}"
                    },
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified,
                    icon = Icons.Rounded.ReceiptLong
                )
            }

            // STRICT CLIENTE CARD ACTIONS: ONLY "Confirmar pago" and "Calificar"
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onConfirmPayment,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("client_confirm_payment_${project.id}"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Confirmar pago", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenRateModal,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("client_rate_button_${project.id}"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Calificar", maxLines = 1)
                }
            }
        } else {
            // PRO (CONTRATISTA / ARQUITECTO) VIEW: Uber-style Visit Meter Engine
            Spacer(modifier = Modifier.height(10.dp))
            VisitMeterProPanel(
                project = project,
                isArchitect = isArchitectPro,
                meter = visitMeter,
                onVerifyPin = onVerifyVisitPin,
                onToggleTimer = onToggleVisitTimer,
                onAdd30MinBlock = onAddVisit30MinBlock,
                onToggleBonusRefundable = onToggleVisitBonus,
                onSetQuoteDecision = onSetVisitQuoteDecision,
                onRegisterGps = onRegisterGps,
                onReportNoShowOrUnpaid = onReportVisitUnpaid,
                onOpenBilateralPayment = onOpenPaymentModal
            )

            // Route / CLABE dispatch controls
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
                        Button(
                            onClick = onStartRoute,
                            colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("start_route_${project.id}"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("En camino")
                        }
                    }
                } else if (project.status == ProjectStatus.VISITA_AGENDADA) {
                    OutlinedButton(
                        onClick = onStartRoute,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("start_route_${project.id}"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Iniciar ruta")
                    }
                }
            }

            // Scope Change Annexes (Pro view)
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

            // AI-only autonomous arbitration trigger for disputed/defaulted projects (Pro view)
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

            // Pro-side Bilateral Close (frozen if disputed)
            if (project.status != ProjectStatus.CONCLUIDO_PAGADO) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = { onConfirmBilateral(false) },
                        enabled = !project.contractorConfirmedClose && !project.isCloseFrozenByDispute,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("pro_close_button_${project.id}"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            when {
                                project.isCloseFrozenByDispute -> "Cierre congelado (Disputa 48 h)"
                                project.contractorConfirmedClose -> "Pro OK ✓"
                                else -> "Cerrar (Pro)"
                            }
                        )
                    }
                    if (project.clientConfirmedClose && !project.isCloseFrozenByDispute) {
                        Text(
                            text = "El cliente ya registró su confirmación de cierre.",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldVerified
                        )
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
}

@Composable
private fun RateProjectDialog(
    project: ActiveProject,
    existingRating: ClientProjectRating?,
    paymentProtection: PaymentProtectionState?,
    onSubmitRating: (Int, String) -> Unit,
    onOpenDisputeWithEvidence: (List<String>, String, List<String>) -> Boolean,
    onDismiss: () -> Unit
) {
    var selectedStars by remember(project.id, existingRating) {
        mutableIntStateOf(existingRating?.stars ?: 5)
    }
    var comment by remember(project.id, existingRating) {
        mutableStateOf(existingRating?.comment.orEmpty())
    }
    var disputeExpanded by remember(project.id) {
        mutableStateOf(project.isCloseFrozenByDispute)
    }
    var selectedTags by remember(project.id) {
        mutableStateOf(setOf<String>())
    }
    var evidencePhotoUris by remember(project.id) {
        mutableStateOf(
            listOfNotNull(project.clientEvidenceUri?.takeIf { it.isNotBlank() })
        )
    }
    var showPhotoError by remember(project.id) {
        mutableStateOf(false)
    }
    var pickerError by remember(project.id) {
        mutableStateOf<String?>(null)
    }

    val canSubmitRating = paymentProtection.hasVerifiedPaymentForRating()

    LaunchedEffect(selectedStars) {
        if (selectedStars <= 2) {
            disputeExpanded = true
        }
    }

    val evidencePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val uriStr = uri.toString()
            if (uriStr.isNotBlank() && uriStr !in evidencePhotoUris) {
                evidencePhotoUris = evidencePhotoUris + uriStr
            }
            showPhotoError = false
            pickerError = null
        }
    }

    val quoteFolioHash = remember(
        project.id,
        project.contractorId,
        project.quotedSubtotalMxn,
        project.includeIva,
        project.visitFeeMxn,
        project.annexes
    ) {
        computeQuoteIntegrityHash(project)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp)
                .testTag("rate_project_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Calificar obra",
                    style = MaterialTheme.typography.titleLarge,
                    color = GraphiteDeep
                )
                Text(
                    text = "${project.title}\n${project.contractorName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = GraphiteMuted
                )

                // Antifraud folio/hash summary inside modal
                Surface(
                    color = EmeraldContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, EmeraldVerified.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Folio antifraude: $quoteFolioHash",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            ),
                            color = GraphiteDeep
                        )
                        Text(
                            text = "Total aprobado: ${formatMxn(project.grandTotalMxn)} · ${project.quoteLineItemsCountLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldVerified
                        )
                    }
                }

                if (project.isCloseFrozenByDispute) {
                    Surface(
                        color = AlertCrimsonContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Cierre definitivo congelado por disputa 48 h activa (${project.disputeRemainingHours}h rest.).",
                            style = MaterialTheme.typography.labelSmall,
                            color = AlertCrimson,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (!canSubmitRating) {
                    Surface(
                        color = WarningAmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, WarningAmber.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .testTag("rating_locked_notice")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Calificación bloqueada",
                                tint = WarningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Calificación bloqueada hasta confirmar el pago o subir un comprobante válido (monto > $0 MXN). Puedes abrir Disputa 48 h en cualquier momento.",
                                style = MaterialTheme.typography.labelSmall,
                                color = GraphiteDeep
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    (1..5).forEach { star ->
                        IconButton(
                            onClick = { selectedStars = star },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rate_star_$star")
                        ) {
                            Icon(
                                imageVector = if (star <= selectedStars) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "$star estrellas",
                                tint = if (star <= selectedStars) AmberHighlight else GraphiteMuted,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Comentario o motivo (opcional)") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rate_comment_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            if (canSubmitRating) {
                                onSubmitRating(selectedStars, comment)
                            }
                        },
                        enabled = canSubmitRating,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldVerified,
                            disabledContainerColor = SubtleOutline,
                            disabledContentColor = GraphiteMuted
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("submit_rating_button")
                    ) {
                        Text("Enviar calificación", maxLines = 1)
                    }
                }

                HorizontalDivider(color = SubtleOutline)

                // Always enabled even when "Calificar" is locked
                OutlinedButton(
                    onClick = { disputeExpanded = !disputeExpanded },
                    enabled = true,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("modal_dispute_48h_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ReportProblem,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (project.isCloseFrozenByDispute) "Disputa 48 h activa (cierre congelado)"
                        else "Disputa 48 h"
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (disputeExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (disputeExpanded) "Contraer disputa" else "Expandir disputa",
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = disputeExpanded) {
                    Surface(
                        color = AlertCrimsonContainer.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AlertCrimson.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .testTag("dispute_48h_panel")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (selectedStars <= 2) {
                                Surface(
                                    color = AlertCrimsonContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("dispute_auto_suggest_banner")
                                ) {
                                    Text(
                                        text = "Con $selectedStars★ te sugerimos abrir una Disputa 48 h para proteger tu obra y congelar el cierre definitivo.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = AlertCrimson,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Motivo de la disputa (elige uno o más):",
                                style = MaterialTheme.typography.labelLarge,
                                color = GraphiteDeep
                            )

                            // Clean 2-column chip rows compatible across compact widths
                            DISPUTE_REASON_TAGS.chunked(2).forEachIndexed { rowIdx, pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEachIndexed { colIdx, tag ->
                                        val globalIdx = rowIdx * 2 + colIdx
                                        val isSelected = tag in selectedTags
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = {
                                                selectedTags = if (isSelected) {
                                                    selectedTags - tag
                                                } else {
                                                    selectedTags + tag
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = tag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 2
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = AlertCrimsonContainer,
                                                selectedLabelColor = AlertCrimson
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("dispute_tag_$globalIdx")
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    try {
                                        evidencePicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } catch (e: Throwable) {
                                        pickerError = "No se pudo abrir la galería: ${e.message ?: "error inesperado"}"
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("dispute_pick_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddAPhoto,
                                    contentDescription = "Adjuntar foto de evidencia",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (evidencePhotoUris.isEmpty()) "Adjuntar foto obligatoria"
                                    else "Agregar otra foto (${evidencePhotoUris.size})"
                                )
                            }

                            if (evidencePhotoUris.isNotEmpty()) {
                                Text(
                                    text = "Evidencia adjunta: ${evidencePhotoUris.size} foto(s) ✓",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = EmeraldVerified,
                                    modifier = Modifier.testTag("dispute_photo_count_label")
                                )
                            }

                            if (showPhotoError) {
                                Surface(
                                    color = AlertCrimsonContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("dispute_photo_error_banner")
                                ) {
                                    Text(
                                        text = "Adjunta al menos 1 foto de evidencia para enviar la Disputa 48 h.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = AlertCrimson,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }

                            pickerError?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AlertCrimson
                                )
                            }

                            Button(
                                onClick = {
                                    if (evidencePhotoUris.isEmpty()) {
                                        showPhotoError = true
                                    } else {
                                        showPhotoError = false
                                        val ok = onOpenDisputeWithEvidence(
                                            selectedTags.toList(),
                                            comment,
                                            evidencePhotoUris
                                        )
                                        if (!ok) {
                                            showPhotoError = true
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AlertCrimson,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("submit_dispute_48h_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Gavel,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Enviar Disputa 48 h")
                            }
                        }
                    }
                }
            }
        }
    }
}
