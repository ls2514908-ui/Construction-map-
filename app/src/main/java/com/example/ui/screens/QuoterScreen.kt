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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val draft = state.quoteDraft
    var showAddConceptDialog by remember { mutableStateOf(false) }

    val machineryEvidencePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUpdateDraft { it.copy(heavyMachineryEvidenceUri = uri.toString(), heavyMachineryCost = 1450.0) }
            onMessage("Evidencia/ticket de maquinaria adjunto ($1,450 MXN)")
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
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Dual View Toggle (Vista Privada vs. Vista Cliente PDF)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Cotizador Blindado", style = MaterialTheme.typography.headlineSmall, color = GraphiteDeep)
                        Text("Tabulador piso Saltillo protegido al alza", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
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

                // Segmented view toggle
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
                                .heightIn(min = 44.dp)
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

        if (!state.quoteClientView) {
            // --- VISTA PRIVADA (CONTRATISTA) ---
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
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val text = buildString {
                                    appendLine("Cotización Construction Map — Saltillo, Coahuila")
                                    appendLine("Obra: ${draft.projectTitle}")
                                    appendLine("Cliente: ${draft.clientName} (${draft.zoneName})")
                                    appendLine("Total: ${formatMxn(grandTotal)}")
                                    appendLine("Hitos: 30% Inicio / 40% Avance / 30% Entrega")
                                }
                                shareTextSummary(context, "Cotización ${draft.projectTitle}", text)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Compartir PDF/Texto")
                        }
                        Button(
                            onClick = { onSaveQuote(subtotalBeforeCredit, honestSeal) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Aprobar Cotización")
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }

    if (showAddConceptDialog) {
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
