package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.data.repository.SeedData
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainUiState

@Composable
fun QuoterScreen(
    state: MainUiState,
    onUpdateDraft: ((QuoteDraft) -> QuoteDraft) -> Unit,
    onToggleClientView: (Boolean) -> Unit,
    onAddLine: (TabuladorItem) -> Unit,
    onRemoveLine: (String) -> Unit,
    onSaveQuote: (Double, Boolean) -> Unit,
    onMessage: (String) -> Unit,
    onToggleDeliveryCheck: (String, Boolean) -> Unit = { _, _ -> },
    onAttachDeliveryPhoto: (String, String) -> Unit = { _, _ -> },
    onUpdateDeliveryNote: (String, String) -> Unit = { _, _ -> },
    onApproveQuote: () -> Boolean = { false },
    onRejectQuote: (String) -> Boolean = { false },
    onAttachComparisonPhoto: (Boolean, String) -> Unit = { _, _ -> },
    onAddDailyLog: (String, Int, String?, String) -> Boolean = { _, _, _, _ -> false },
    onRemoveDailyLog: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val draft = state.quoteDraft
    val isClientRole = state.role == AppRole.CLIENTE
    val showClientSheet = isClientRole || state.quoteClientView
    var showAddConceptDialog by remember { mutableStateOf(false) }
    var showRejectDialog by remember { mutableStateOf(false) }
    var showExecutivePdfDialog by remember { mutableStateOf(false) }
    var showAddDailyLogDialog by remember { mutableStateOf(false) }
    var rejectReason by remember { mutableStateOf(draft.rejectionReason) }
    var pendingDeliveryPhotoLineId by remember { mutableStateOf<String?>(null) }
    var pendingComparisonIsBefore by remember { mutableStateOf<Boolean?>(null) }
    var pendingDailyLogPhotoUri by remember { mutableStateOf<String?>(null) }

    val machineryEvidencePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && !isClientRole) {
            onUpdateDraft { it.copy(heavyMachineryEvidenceUri = uri.toString(), heavyMachineryCost = 1450.0) }
            onMessage("Evidencia/ticket de maquinaria adjunto ($1,450 MXN)")
        }
    }

    val deliveryPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val lineId = pendingDeliveryPhotoLineId
        if (uri != null && lineId != null && !isClientRole) {
            onAttachDeliveryPhoto(lineId, uri.toString())
        }
        pendingDeliveryPhotoLineId = null
    }

    val comparisonPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val isBefore = pendingComparisonIsBefore
        if (uri != null && isBefore != null && !isClientRole) {
            onAttachComparisonPhoto(isBefore, uri.toString())
        }
        pendingComparisonIsBefore = null
    }

    val dailyLogPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && !isClientRole) {
            pendingDailyLogPhotoUri = uri.toString()
        }
    }

    // Core Math — Protected Floor + Multi-Regime + 3 Honesty Locks
    val rawLaborCost = draft.lines.sumOf { it.laborTotal }
    val materialCost = draft.lines.sumOf { it.materialTotal }
    val regimeAdjustedLabor = when (draft.regime) {
        LaborRegime.NOMINA -> rawLaborCost * (1.0 + draft.payrollLoadPct / 100.0)
        LaborRegime.DESTAJO -> rawLaborCost * (1.0 + draft.wastePct / 100.0)
        LaborRegime.POR_HORA -> rawLaborCost / (draft.hourEfficiencyPct / 100.0).coerceIn(0.75, 0.85)
    }
    // Check-in de Cuadrilla recalculation when charged per Jornada (2+ people)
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

    val isFloorRespected = draft.lines.all { !it.wasClampedToFloor }
    val noGhostMachinery = draft.heavyMachineryCost == 0.0 || draft.heavyMachineryEvidenceUri != null
    val brandMaterialsOk = draft.lines.all { it.materialBrand.isNotBlank() }
    val honestSeal = isFloorRespected && noGhostMachinery && brandMaterialsOk
    val lowProfitWarning = draft.profitPct < 20.0

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("quoter_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Dual View Toggle (Pro only; Client is strictly locked to read-only sheet)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cotizador Blindado", style = MaterialTheme.typography.headlineSmall, color = GraphiteDeep)
                        Text(
                            if (isClientRole) "Revisión de cotización (solo lectura)"
                            else "Tabulador piso Saltillo protegido al alza",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                    }
                    if (honestSeal) {
                        StatusBadge(
                            text = "Cotización Honesta",
                            containerColor = EmeraldContainer,
                            contentColor = EmeraldVerified,
                            icon = Icons.Rounded.VerifiedUser
                        )
                    }
                }

                if (isClientRole) {
                    Surface(
                        color = SoftStoneSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, GraphiteDeep.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                            .testTag("client_readonly_quote_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Solo lectura",
                                tint = GraphiteDeep,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Modo Cliente: partidas, cantidades y precios bloqueados contra edición. Solo puedes Aprobar o Rechazar.",
                                style = MaterialTheme.typography.labelSmall,
                                color = GraphiteDeep
                            )
                        }
                    }
                } else {
                    // Segmented view toggle (Pro only)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SoftStoneSurface)
                            .padding(4.dp)
                    ) {
                        listOf(false to "Vista Privada (Pro)", true to "Vista Cliente (PDF)").forEach { (isClient, label) ->
                            val active = state.quoteClientView == isClient
                            Surface(
                                onClick = { onToggleClientView(isClient) },
                                color = if (active) GraphiteDeep else Color.Transparent,
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag(if (isClient) "quote_client_view_tab" else "quote_private_view_tab")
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
                }
            }
        }

        if (!showClientSheet) {
            // --- VISTA PRIVADA (CONTRATISTA / ARQUITECTO) ---
            item {
                ArchitecturalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Partidas (Piso Protegido MXN)", style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                        TextButton(
                            onClick = { showAddConceptDialog = true },
                            modifier = Modifier.testTag("add_quote_concept_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Agregar")
                        }
                    }
                    draft.lines.forEach { line ->
                        QuoteLineEditorRow(
                            line = line,
                            onChangeQty = { newQty ->
                                onUpdateDraft { d ->
                                    d.copy(lines = d.lines.map { if (it.id == line.id) it.copy(quantity = newQty.coerceAtLeast(1.0)) else it })
                                }
                            },
                            onAttemptLowerPrice = { delta ->
                                val attempted = line.enteredLaborPriceMxn + delta
                                if (attempted < line.floorPriceMxn) {
                                    onMessage("Bloqueado: ${line.concept} no puede bajar de ${formatMxnCompact(line.floorPriceMxn)}/${line.unit}")
                                }
                                onUpdateDraft { d ->
                                    d.copy(lines = d.lines.map {
                                        if (it.id == line.id) it.copy(enteredLaborPriceMxn = maxOf(attempted, it.floorPriceMxn)) else it
                                    })
                                }
                            },
                            onRemove = { onRemoveLine(line.id) }
                        )
                        HorizontalDivider(color = SubtleOutline, modifier = Modifier.padding(vertical = 6.dp))
                    }
                }
            }

            // Checklist de entrega por partida (Pro editable con foto final obligatoria)
            item {
                DeliveryChecklistCard(
                    lines = draft.lines,
                    isEditableByPro = true,
                    onToggleCheck = onToggleDeliveryCheck,
                    onPickFinalPhoto = { lineId ->
                        pendingDeliveryPhotoLineId = lineId
                        try {
                            deliveryPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } catch (e: Throwable) {
                            onMessage("No se pudo abrir la galería: ${e.message ?: "error inesperado"}")
                        }
                    },
                    onUpdateNote = onUpdateDeliveryNote
                )
            }

            // Comparativa Visual Antes / Propuesta (Pro editable)
            item {
                BeforeProposalComparisonCard(
                    draft = draft,
                    isEditableByPro = true,
                    onPickBefore = {
                        pendingComparisonIsBefore = true
                        try {
                            comparisonPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } catch (e: Throwable) {
                            onMessage("No se pudo abrir la galería: ${e.message ?: "error inesperado"}")
                        }
                    },
                    onPickProposal = {
                        pendingComparisonIsBefore = false
                        try {
                            comparisonPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } catch (e: Throwable) {
                            onMessage("No se pudo abrir la galería: ${e.message ?: "error inesperado"}")
                        }
                    },
                    onUpdateLabel = { isBefore, label ->
                        onUpdateDraft { d ->
                            if (isBefore) d.copy(beforeLabel = label.take(60))
                            else d.copy(proposalLabel = label.take(60))
                        }
                    }
                )
            }

            // Bitácora Diaria de Obra (Pro editable)
            item {
                DailySiteLogCard(
                    logs = draft.dailyLogs,
                    isEditableByPro = true,
                    onAddClick = {
                        pendingDailyLogPhotoUri = null
                        showAddDailyLogDialog = true
                    },
                    onRemove = onRemoveDailyLog
                )
            }

            // Multi-Regime Labor Engine
            item {
                ArchitecturalCard {
                    Text("Motor Mano de Obra Multi-Régimen", style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LaborRegime.entries.forEach { reg ->
                            FilterChip(
                                selected = draft.regime == reg,
                                onClick = { onUpdateDraft { it.copy(regime = reg) } },
                                label = { Text(reg.label) }
                            )
                        }
                    }
                    Text(draft.regime.description, style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                    Spacer(modifier = Modifier.height(6.dp))
                    when (draft.regime) {
                        LaborRegime.NOMINA -> SliderControl("Factor carga / ausentismo", draft.payrollLoadPct, 10.0, 40.0, "%") { v ->
                            onUpdateDraft { it.copy(payrollLoadPct = v) }
                        }
                        LaborRegime.DESTAJO -> SliderControl("Merma operativa", draft.wastePct, 0.0, 18.0, "%") { v ->
                            onUpdateDraft { it.copy(wastePct = v) }
                        }
                        LaborRegime.POR_HORA -> SliderControl("Eficiencia operativa", draft.hourEfficiencyPct, 75.0, 85.0, "%") { v ->
                            onUpdateDraft { it.copy(hourEfficiencyPct = v) }
                        }
                    }
                }
            }

            // 3 Candados de Honestidad
            item {
                ArchitecturalCard(borderColor = EmeraldVerified.copy(alpha = 0.55f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = EmeraldVerified, modifier = Modifier.size(18.dp))
                        Text("3 Candados de Honestidad", style = MaterialTheme.typography.titleSmall, color = EmeraldVerified)
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    // Candado 1: Unitario vs Jornada
                    Text("1. Modalidad de cobro:", style = MaterialTheme.typography.labelMedium, color = GraphiteDeep)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChargeMode.entries.forEach { cm ->
                            FilterChip(
                                selected = draft.chargeMode == cm,
                                onClick = { onUpdateDraft { it.copy(chargeMode = cm) } },
                                label = { Text(cm.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    if (draft.chargeMode == ChargeMode.JORNADA) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Check-in Cuadrilla: ${draft.crewCheckedIn}/${draft.crewPlanned} presentes", style = MaterialTheme.typography.bodySmall, color = CopperDark)
                            Row {
                                IconButton(onClick = { onUpdateDraft { it.copy(crewCheckedIn = (it.crewCheckedIn - 1).coerceAtLeast(1)) } }) {
                                    Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Menos personal")
                                }
                                IconButton(onClick = { onUpdateDraft { it.copy(crewCheckedIn = (it.crewCheckedIn + 1).coerceAtMost(it.crewPlanned)) } }) {
                                    Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Más personal")
                                }
                            }
                        }
                        if (draft.crewCheckedIn < draft.crewPlanned) {
                            Text(
                                "⚠ Recálculo automático aplicado (${(crewMultiplier * 100).toInt()}% de la jornada).",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    // Candado 2: Maquinaria especial $0 por defecto
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("2. Maquinaria especial: ${formatMxnCompact(effectiveMachinery)}", style = MaterialTheme.typography.labelMedium, color = GraphiteDeep)
                            Text("Herramienta menor ya incluida. Maquinaria exige foto/ticket.", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                        }
                        OutlinedButton(
                            onClick = {
                                if (draft.heavyMachineryEvidenceUri != null) {
                                    onUpdateDraft { it.copy(heavyMachineryCost = 0.0, heavyMachineryEvidenceUri = null) }
                                } else {
                                    machineryEvidencePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (draft.heavyMachineryEvidenceUri != null) "Quitar" else "Ticket renta")
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("3. Sello 'Cotización Honesta': ${if (honestSeal) "ACTIVO ✓" else "Revisa candados"}", style = MaterialTheme.typography.labelMedium, color = if (honestSeal) EmeraldVerified else AlertCrimson)
                }
            }

            // Indirects, Contingency, Profit, IVA sliders
            item {
                ArchitecturalCard {
                    Text("Márgenes Privados (Ocultos al Cliente)", style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                    SliderControl("Gastos indirectos", draft.indirectPct, 5.0, 25.0, "%") { v ->
                        onUpdateDraft { it.copy(indirectPct = v) }
                    }
                    SliderControl("Imprevistos", draft.contingencyPct, 0.0, 15.0, "%") { v ->
                        onUpdateDraft { it.copy(contingencyPct = v) }
                    }
                    SliderControl("Utilidad neta objetivo", draft.profitPct, 12.0, 65.0, "%") { v ->
                        onUpdateDraft { it.copy(profitPct = v) }
                    }
                    if (lowProfitWarning) {
                        Text(
                            "⚠ Alerta: utilidad menor al 20% mínimo recomendado para obra en Saltillo.",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AlertCrimson
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Incluir IVA 16% (si pide factura)", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = draft.includeIva,
                            onCheckedChange = { checked -> onUpdateDraft { it.copy(includeIva = checked) } }
                        )
                    }
                }
            }

            // Summary Profit Card
            item {
                ArchitecturalCard(containerColor = GraphiteDeep, borderColor = GraphiteDeep) {
                    Text("Tu costo real vs. Tu ganancia neta", style = MaterialTheme.typography.labelLarge, color = Color(0xFFB5BDC7))
                    Spacer(modifier = Modifier.height(6.dp))
                    SummaryLine("Costo directo (MO + Mat + Eq)", formatMxnCompact(directCost), Color.White)
                    SummaryLine("Indirectos + Imprevistos", formatMxnCompact(indirectAmount + contingencyAmount), Color(0xFFCFD6DE))
                    SummaryLine("Ganancia neta proyectada", formatMxnCompact(profitAmount), EmeraldBright)
                    SummaryLine("Visita bonificable descontada", "-${formatMxnCompact(draft.visitCreditMxn)}", CopperContainer)
                    if (draft.includeIva) SummaryLine("IVA 16%", formatMxnCompact(ivaAmount), Color(0xFFCFD6DE))
                    HorizontalDivider(color = Color(0xFF3A434D), modifier = Modifier.padding(vertical = 8.dp))
                    SummaryLine("TOTAL CLIENTE", formatMxn(grandTotal), AmberHighlight, bold = true)
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onSaveQuote(subtotalBeforeCredit, honestSeal) },
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("emit_quote_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Emitir Cotización (Guardar en Room)")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showExecutivePdfDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AmberHighlight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_executive_pdf_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = AmberHighlight)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("PDF Ejecutivo (Carta / A4)", color = Color.White)
                    }
                }
            }

            // Reference Materials Saltillo
            item {
                Text("Materiales de Referencia (Saltillo)", style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
            }
            items(SeedData.referenceMaterials, key = { it.id }) { mat ->
                Surface(
                    color = PureSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SubtleOutline, RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${mat.brand} · ${mat.product}", style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                            Text("${formatMxnCompact(mat.priceMxn)} / ${mat.unit} · ${mat.storeName}", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                        }
                        TextButton(onClick = { openExternalUrl(context, mat.storeUrl) }) {
                            Text("Verificar precio")
                        }
                    }
                }
            }
        } else {
            // --- VISTA CLIENTE (Hoja PDF con Logo) ---
            item {
                ArchitecturalCard(borderColor = GraphiteDeep) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("CONSTRUCTION MAP · SALTILLO", style = MaterialTheme.typography.labelMedium, color = CopperDark)
                            Text(draft.projectTitle, style = MaterialTheme.typography.headlineSmall, color = GraphiteDeep)
                            Text("Cliente: ${draft.clientName} · Col. ${draft.zoneName}", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                        }
                        if (honestSeal) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = "Cotización honesta", tint = EmeraldVerified, modifier = Modifier.size(30.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = GraphiteDeep.copy(alpha = 0.2f))
                    Spacer(modifier = Modifier.height(10.dp))

                    val scaleFactor = if (directCost > 0) subtotalBeforeCredit / directCost else 1.0
                    draft.lines.forEach { line ->
                        val integratedUnit = ((line.effectiveLaborUnit + line.materialUnitCost) * scaleFactor)
                        val integratedTotal = integratedUnit * line.quantity
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(line.concept, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                                Text("${line.quantity.toInt()} ${line.unit} × ${formatMxnCompact(integratedUnit)} · Mat: ${line.materialBrand}", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                            }
                            Text(formatMxnCompact(integratedTotal), style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = SubtleOutline)
                    Spacer(modifier = Modifier.height(8.dp))
                    SummaryLine("Bonificación visita de levantamiento", "-${formatMxnCompact(draft.visitCreditMxn)}", EmeraldVerified)
                    if (draft.includeIva) SummaryLine("IVA (16%)", formatMxnCompact(ivaAmount), GraphiteMuted)
                    SummaryLine("TOTAL INTEGRADO", formatMxn(grandTotal), GraphiteDeep, bold = true)
                    Spacer(modifier = Modifier.height(12.dp))

                    Spacer(modifier = Modifier.height(10.dp))

                    // Approval status pill
                    val statusColors = when (draft.approvalStatus) {
                        QuoteApprovalStatus.APROBADA -> EmeraldContainer to EmeraldVerified
                        QuoteApprovalStatus.RECHAZADA -> AlertCrimsonContainer to AlertCrimson
                        QuoteApprovalStatus.PENDIENTE -> WarningAmberContainer to WarningAmber
                    }
                    Surface(
                        color = statusColors.first,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quote_approval_status_badge")
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Estado: ${draft.approvalStatus.label}",
                                style = MaterialTheme.typography.labelLarge,
                                color = statusColors.second
                            )
                            if (draft.approvalStatus == QuoteApprovalStatus.RECHAZADA && draft.rejectionReason.isNotBlank()) {
                                Text(
                                    text = "Motivo: ${draft.rejectionReason}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColors.second
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Read-only delivery checklist for Client (no private margins or floor prices exposed)
                    DeliveryChecklistCard(
                        lines = draft.lines,
                        isEditableByPro = false,
                        onToggleCheck = { _, _ -> },
                        onPickFinalPhoto = {},
                        onUpdateNote = { _, _ -> }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Read-only Antes / Propuesta comparison for Client & Pro PDF preview
                    BeforeProposalComparisonCard(
                        draft = draft,
                        isEditableByPro = false,
                        onPickBefore = {},
                        onPickProposal = {},
                        onUpdateLabel = { _, _ -> }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Read-only Bitácora Diaria de Obra
                    DailySiteLogCard(
                        logs = draft.dailyLogs,
                        isEditableByPro = false,
                        onAddClick = {},
                        onRemove = {}
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Hitos de Pago con Evidencia Fotográfica", style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                    Spacer(modifier = Modifier.height(6.dp))
                    MilestoneRow("30% Inicio y suministro", grandTotal * 0.30)
                    MilestoneRow("40% Avance físico con foto", grandTotal * 0.40)
                    MilestoneRow("30% Entrega y cierre bilateral", grandTotal * 0.30)

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Exclusiones: trabajos fuera de partidas aprobadas se documentan únicamente mediante Anexo de Cambio de Alcance. Cero custodia de dinero en app.",
                        style = MaterialTheme.typography.labelSmall,
                        color = GraphiteMuted
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (isClientRole) {
                        // Cliente: SOLO Aprobar / Rechazar (+ compartir resumen)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    rejectReason = draft.rejectionReason
                                    showRejectDialog = true
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("client_reject_quote_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Rechazar", maxLines = 1)
                            }
                            Button(
                                onClick = { onApproveQuote() },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("client_approve_quote_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Aprobar Cotización", maxLines = 1)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { showExecutivePdfDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = GraphiteDeep),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_executive_pdf_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PDF Ejecutivo (Carta / A4)")
                        }
                    } else {
                        // Pro preview: NEVER show "Aprobar Cotización"
                        Surface(
                            color = WarningAmberContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pro_preview_no_approve_notice")
                        ) {
                            Text(
                                text = "Vista previa para el Cliente: solo el Cliente puede aprobar o rechazar esta cotización desde su cuenta.",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showExecutivePdfDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = GraphiteDeep),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("open_executive_pdf_button")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("PDF Ejecutivo", maxLines = 1)
                            }
                            Button(
                                onClick = { onSaveQuote(subtotalBeforeCredit, honestSeal) },
                                colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("pro_emit_quote_preview_button")
                            ) {
                                Text("Emitir Cotización", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }

    if (showRejectDialog && isClientRole) {
        Dialog(
            onDismissRequest = { showRejectDialog = false },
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
                    .testTag("reject_quote_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Rechazar cotización",
                        style = MaterialTheme.typography.titleLarge,
                        color = GraphiteDeep
                    )
                    Text(
                        "Indica brevemente el motivo del rechazo (opcional). La visita de levantamiento se rige por las condiciones de bonificación pactadas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GraphiteMuted
                    )
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        label = { Text("Motivo (opcional)") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reject_quote_reason_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { showRejectDialog = false },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancelar")
                        }
                        Button(
                            onClick = {
                                onRejectQuote(rejectReason)
                                showRejectDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("confirm_reject_quote_button")
                        ) {
                            Text("Confirmar rechazo", maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    if (showAddConceptDialog && !isClientRole) {
        AlertDialog(
            onDismissRequest = { showAddConceptDialog = false },
            title = { Text("Tabulador Piso Saltillo") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.tabulador, key = { it.id }) { item ->
                        Surface(
                            onClick = {
                                onAddLine(item)
                                showAddConceptDialog = false
                            },
                            color = SoftStoneSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.concept, style = MaterialTheme.typography.titleSmall)
                                    Text("${item.trade.label} · ${item.defaultMaterialBrand}", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                                }
                                Text("${formatMxnCompact(item.floorPriceMxn)}/${item.unit}", style = MaterialTheme.typography.labelLarge, color = CopperDark)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddConceptDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showAddDailyLogDialog && !isClientRole) {
        AddDailyLogDialog(
            selectedPhotoUri = pendingDailyLogPhotoUri,
            onPickPhoto = {
                try {
                    dailyLogPhotoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                } catch (e: Throwable) {
                    onMessage("No se pudo abrir la galería: ${e.message ?: "error inesperado"}")
                }
            },
            onSave = { dateLabel, pct, note ->
                val ok = onAddDailyLog(dateLabel, pct, pendingDailyLogPhotoUri, note)
                if (ok) {
                    pendingDailyLogPhotoUri = null
                    showAddDailyLogDialog = false
                }
            },
            onDismiss = {
                pendingDailyLogPhotoUri = null
                showAddDailyLogDialog = false
            }
        )
    }

    if (showExecutivePdfDialog) {
        val activeContractor = state.activePro ?: state.contractors.firstOrNull()
        val logoPath = state.localProfilePhotoPaths[state.activeAccountType]
            ?.takeIf { it.isNotBlank() }
        ExecutivePdfPreviewDialog(
            draft = draft,
            contractor = activeContractor,
            logoPhotoUri = logoPath,
            onDismiss = { showExecutivePdfDialog = false },
            onMessage = onMessage
        )
    }
}

@Composable
private fun QuoteLineEditorRow(
    line: QuoteLineItem,
    onChangeQty: (Double) -> Unit,
    onAttemptLowerPrice: (Double) -> Unit,
    onRemove: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(line.concept, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                Text(
                    "Piso protegido: ${formatMxnCompact(line.floorPriceMxn)}/${line.unit} · Mat: ${line.materialBrand} (${formatMxnCompact(line.materialUnitCost)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = GraphiteMuted
                )
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar partida", tint = GraphiteMuted)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Cant: ", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                IconButton(onClick = { onChangeQty(line.quantity - 2.0) }) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Menos cantidad", modifier = Modifier.size(18.dp))
                }
                Text("${line.quantity.toInt()} ${line.unit}", style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = { onChangeQty(line.quantity + 2.0) }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Más cantidad", modifier = Modifier.size(18.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onAttemptLowerPrice(-15.0) }) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Intentar bajar precio", tint = CopperDark, modifier = Modifier.size(16.dp))
                }
                Text("${formatMxnCompact(line.effectiveLaborUnit)}", style = MaterialTheme.typography.labelLarge, color = GraphiteDeep)
                IconButton(onClick = { onAttemptLowerPrice(15.0) }) {
                    Icon(Icons.Rounded.ArrowDropUp, contentDescription = "Subir precio", tint = EmeraldVerified, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun SliderControl(
    label: String,
    value: Double,
    min: Double,
    max: Double,
    suffix: String,
    onChange: (Double) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = GraphiteDeep)
            Text("${String.format("%.0f", value)}$suffix", style = MaterialTheme.typography.labelLarge, color = CopperDark)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toDouble()) },
            valueRange = min.toFloat()..max.toFloat(),
            colors = SliderDefaults.colors(thumbColor = CopperPrimary, activeTrackColor = CopperPrimary)
        )
    }
}

@Composable
private fun SummaryLine(label: String, value: String, valueColor: Color, bold: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = if (bold) Color.White else Color(0xFFD0D6DE)
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.labelLarge,
            color = valueColor
        )
    }
}

@Composable
private fun DeliveryChecklistCard(
    lines: List<QuoteLineItem>,
    isEditableByPro: Boolean,
    onToggleCheck: (String, Boolean) -> Unit,
    onPickFinalPhoto: (String) -> Unit,
    onUpdateNote: (String, String) -> Unit
) {
    val completeCount = lines.count { it.isDeliveryComplete }
    ArchitecturalCard(
        borderColor = if (lines.isNotEmpty() && completeCount == lines.size) EmeraldVerified else SubtleOutline,
        modifier = Modifier.testTag(if (isEditableByPro) "delivery_checklist_pro_card" else "delivery_checklist_client_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Checklist de Entrega por Partida",
                    style = MaterialTheme.typography.titleSmall,
                    color = GraphiteDeep
                )
                Text(
                    text = if (isEditableByPro) "Verifica m²/unidad y adjunta evidencia fotográfica final por concepto."
                    else "Consulta el avance entregado y su evidencia fotográfica por partida.",
                    style = MaterialTheme.typography.labelSmall,
                    color = GraphiteMuted
                )
            }
            StatusBadge(
                text = "$completeCount/${lines.size}",
                containerColor = if (lines.isNotEmpty() && completeCount == lines.size) EmeraldContainer else SoftStoneSurface,
                contentColor = if (lines.isNotEmpty() && completeCount == lines.size) EmeraldVerified else GraphiteDeep,
                icon = Icons.Rounded.Checklist
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (lines.isEmpty()) {
            Text(
                text = "Aún no hay partidas registradas en esta cotización.",
                style = MaterialTheme.typography.bodySmall,
                color = GraphiteMuted
            )
        } else {
            lines.forEach { line ->
                val hasPhoto = !line.finalEvidencePhotoUri.isNullOrBlank()
                Surface(
                    color = if (line.isDeliveryComplete) EmeraldContainer.copy(alpha = 0.45f) else SoftStoneSurface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .border(
                            1.dp,
                            if (line.isDeliveryComplete) EmeraldVerified.copy(alpha = 0.4f) else SubtleOutline,
                            RoundedCornerShape(10.dp)
                        )
                        .testTag("delivery_item_${line.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isEditableByPro) {
                                Checkbox(
                                    checked = line.deliveryChecked,
                                    onCheckedChange = { checked -> onToggleCheck(line.id, checked) },
                                    colors = CheckboxDefaults.colors(checkedColor = EmeraldVerified),
                                    modifier = Modifier.testTag("delivery_check_${line.id}")
                                )
                            } else {
                                Icon(
                                    imageVector = if (line.isDeliveryComplete) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (line.isDeliveryComplete) "Partida entregada" else "Partida pendiente",
                                    tint = if (line.isDeliveryComplete) EmeraldVerified else GraphiteMuted,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = line.concept,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = GraphiteDeep
                                )
                                Text(
                                    text = "${line.quantity.toInt()} ${line.unit} · Mat: ${line.materialBrand}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GraphiteMuted
                                )
                            }
                            StatusBadge(
                                text = when {
                                    line.isDeliveryComplete -> "Lista ✓"
                                    line.deliveryChecked && !hasPhoto -> "Falta foto"
                                    else -> "Pendiente"
                                },
                                containerColor = when {
                                    line.isDeliveryComplete -> EmeraldContainer
                                    line.deliveryChecked && !hasPhoto -> WarningAmberContainer
                                    else -> Color.White
                                },
                                contentColor = when {
                                    line.isDeliveryComplete -> EmeraldVerified
                                    line.deliveryChecked && !hasPhoto -> WarningAmber
                                    else -> GraphiteMuted
                                }
                            )
                        }

                        if (isEditableByPro) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onPickFinalPhoto(line.id) },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("delivery_photo_button_${line.id}")
                                ) {
                                    Icon(
                                        imageVector = if (hasPhoto) Icons.Rounded.Verified else Icons.Rounded.AddAPhoto,
                                        contentDescription = "Evidencia fotográfica final de ${line.concept}",
                                        tint = if (hasPhoto) EmeraldVerified else CopperDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (hasPhoto) "Foto final ✓" else "Subir evidencia")
                                }
                                Text(
                                    text = if (hasPhoto) "Evidencia adjunta" else "Foto requerida",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasPhoto) EmeraldVerified else WarningAmber,
                                    modifier = Modifier.testTag("delivery_photo_badge_${line.id}")
                                )
                            }
                            OutlinedTextField(
                                value = line.deliveryNote,
                                onValueChange = { onUpdateNote(line.id, it) },
                                label = { Text("Nota de entrega (opcional)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("delivery_note_${line.id}")
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (hasPhoto) Icons.Rounded.PhotoCamera else Icons.Rounded.HourglassBottom,
                                    contentDescription = null,
                                    tint = if (hasPhoto) EmeraldVerified else GraphiteMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (hasPhoto) "Evidencia fotográfica final adjunta ✓" else "Evidencia fotográfica final pendiente",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasPhoto) EmeraldVerified else GraphiteMuted,
                                    modifier = Modifier.testTag("delivery_client_photo_status_${line.id}")
                                )
                            }
                            if (line.deliveryNote.isNotBlank()) {
                                Text(
                                    text = "Nota: ${line.deliveryNote}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GraphiteDeep
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MilestoneRow(label: String, amount: Double) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(SoftStoneSurface)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = GraphiteDeep)
        Text(formatMxnCompact(amount), style = MaterialTheme.typography.labelLarge, color = EmeraldVerified)
    }
}

@Composable
private fun BeforeProposalComparisonCard(
    draft: QuoteDraft,
    isEditableByPro: Boolean,
    onPickBefore: () -> Unit,
    onPickProposal: () -> Unit,
    onUpdateLabel: (Boolean, String) -> Unit
) {
    ArchitecturalCard(
        modifier = Modifier.testTag(if (isEditableByPro) "before_proposal_pro_card" else "before_proposal_readonly_card")
    ) {
        Text(
            text = "Comparativa Visual: Antes / Propuesta",
            style = MaterialTheme.typography.titleSmall,
            color = GraphiteDeep
        )
        Text(
            text = if (isEditableByPro) "Se incluye en la hoja 2 del PDF ejecutivo en formato carta/A4 sin recortar."
            else "Referencia visual del estado inicial y la propuesta técnica.",
            style = MaterialTheme.typography.labelSmall,
            color = GraphiteMuted
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple(true, "ANTES", draft.beforePhotoUri to draft.beforeLabel),
                Triple(false, "PROPUESTA", draft.proposalPhotoUri to draft.proposalLabel)
            ).forEach { (isBefore, tag, uriAndLabel) ->
                val (uri, label) = uriAndLabel
                val hasPhoto = !uri.isNullOrBlank()
                Surface(
                    color = SoftStoneSurface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, SubtleOutline, RoundedCornerShape(10.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusBadge(
                            text = if (hasPhoto) "$tag ✓" else tag,
                            containerColor = if (isBefore) Color.White else CopperContainer,
                            contentColor = if (isBefore) GraphiteDeep else CopperDark
                        )
                        Text(
                            text = label.ifBlank { if (isBefore) "Estado actual" else "Propuesta técnica" },
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteDeep,
                            maxLines = 2
                        )
                        if (isEditableByPro) {
                            OutlinedButton(
                                onClick = { if (isBefore) onPickBefore() else onPickProposal() },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag(if (isBefore) "pick_before_photo_button" else "pick_proposal_photo_button")
                            ) {
                                Icon(
                                    imageVector = if (hasPhoto) Icons.Rounded.Verified else Icons.Rounded.AddAPhoto,
                                    contentDescription = "Foto $tag",
                                    tint = if (hasPhoto) EmeraldVerified else CopperDark,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (hasPhoto) "Cambiar" else "Subir", maxLines = 1)
                            }
                            OutlinedTextField(
                                value = label,
                                onValueChange = { onUpdateLabel(isBefore, it) },
                                label = { Text("Etiqueta", style = MaterialTheme.typography.labelSmall) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Text(
                                text = if (hasPhoto) "Foto adjunta ✓" else "Foto pendiente",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasPhoto) EmeraldVerified else GraphiteMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailySiteLogCard(
    logs: List<DailySiteLogEntry>,
    isEditableByPro: Boolean,
    onAddClick: () -> Unit,
    onRemove: (String) -> Unit
) {
    ArchitecturalCard(
        modifier = Modifier.testTag(if (isEditableByPro) "daily_log_pro_card" else "daily_log_readonly_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Bitácora Diaria de Obra",
                    style = MaterialTheme.typography.titleSmall,
                    color = GraphiteDeep
                )
                Text(
                    text = "Fecha, % de avance, foto y nota incluidos en el PDF.",
                    style = MaterialTheme.typography.labelSmall,
                    color = GraphiteMuted
                )
            }
            if (isEditableByPro) {
                TextButton(
                    onClick = onAddClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_daily_log_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Registrar")
                }
            } else {
                StatusBadge(
                    text = "${logs.size} reg.",
                    containerColor = SoftStoneSurface,
                    contentColor = GraphiteDeep
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (logs.isEmpty()) {
            Text(
                text = "Sin registros aún en la bitácora diaria.",
                style = MaterialTheme.typography.bodySmall,
                color = GraphiteMuted
            )
        } else {
            logs.forEach { entry ->
                Surface(
                    color = SoftStoneSurface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .border(1.dp, SubtleOutline, RoundedCornerShape(10.dp))
                        .testTag("daily_log_item_${entry.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${entry.dateLabel} · ${entry.progressPct}% avance",
                                style = MaterialTheme.typography.labelMedium,
                                color = GraphiteDeep
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (!entry.photoUri.isNullOrBlank()) "Foto ✓" else "Sin foto",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!entry.photoUri.isNullOrBlank()) EmeraldVerified else GraphiteMuted
                                )
                                if (isEditableByPro) {
                                    IconButton(
                                        onClick = { onRemove(entry.id) },
                                        modifier = Modifier.testTag("remove_daily_log_${entry.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Eliminar registro de bitácora",
                                            tint = GraphiteMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { entry.progressPct.coerceIn(0, 100) / 100f },
                            color = EmeraldVerified,
                            trackColor = Color.White,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        if (entry.note.isNotBlank()) {
                            Text(
                                text = entry.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = GraphiteMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddDailyLogDialog(
    selectedPhotoUri: String?,
    onPickPhoto: () -> Unit,
    onSave: (String, Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    var dateLabel by remember { mutableStateOf(formatReceiptDate(System.currentTimeMillis())) }
    var progressFloat by remember { mutableFloatStateOf(35f) }
    var note by remember { mutableStateOf("") }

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
                .testTag("add_daily_log_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Nuevo registro de Bitácora",
                    style = MaterialTheme.typography.titleLarge,
                    color = GraphiteDeep
                )
                OutlinedTextField(
                    value = dateLabel,
                    onValueChange = { dateLabel = it.take(20) },
                    label = { Text("Fecha (dd/MM/yyyy)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_log_date_input")
                )
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Avance físico", style = MaterialTheme.typography.bodySmall, color = GraphiteDeep)
                        Text("${progressFloat.toInt()}%", style = MaterialTheme.typography.labelLarge, color = EmeraldVerified)
                    }
                    Slider(
                        value = progressFloat,
                        onValueChange = { progressFloat = it },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = EmeraldVerified, activeTrackColor = EmeraldVerified)
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(240) },
                    label = { Text("Nota de avance (materiales, hallazgos, etc.)") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_log_note_input")
                )
                OutlinedButton(
                    onClick = onPickPhoto,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("daily_log_pick_photo_button")
                ) {
                    Icon(
                        imageVector = if (!selectedPhotoUri.isNullOrBlank()) Icons.Rounded.Verified else Icons.Rounded.AddAPhoto,
                        contentDescription = "Foto de bitácora",
                        tint = if (!selectedPhotoUri.isNullOrBlank()) EmeraldVerified else CopperDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (!selectedPhotoUri.isNullOrBlank()) "Foto adjunta ✓" else "Adjuntar foto (opcional)")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        onClick = { onSave(dateLabel, progressFloat.toInt(), note) },
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("save_daily_log_button")
                    ) {
                        Text("Guardar registro", maxLines = 1)
                    }
                }
            }
        }
    }
}
