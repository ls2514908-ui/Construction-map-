package com.example.ui.screens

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainUiState

@Composable
fun AdminModerationScreen(
    state: MainUiState,
    onApplyInflation: (Double) -> Unit,
    onResolveDispute: (String, DisputeOutcome) -> Unit,
    onApproveAppeal: (String) -> Unit,
    onOpenTermsModal: () -> Unit,
    onOpenSyncCenter: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inflationPct by remember { mutableFloatStateOf(5f) }
    val disputes = state.projects.filter { it.disputeOutcome != null || it.status == ProjectStatus.IMPAGO }
    val quarantinedPros = state.contractors.filter { it.quarantined || it.rating < 4.0 }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Reglas y Moderación", style = MaterialTheme.typography.headlineSmall, color = GraphiteDeep)
                    Text("Piloto Saltillo · Control de calidad y tabulador", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                }
                IconButton(onClick = onOpenTermsModal, modifier = Modifier.testTag("open_terms_admin_button")) {
                    Icon(Icons.Rounded.Gavel, contentDescription = "Ver Términos del Piloto", tint = CopperDark)
                }
            }
        }

        // Offline-First Sync status quick card
        item {
            ArchitecturalCard(containerColor = GraphiteDeep, borderColor = GraphiteDeep) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Persistencia Offline-First (Room)", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text(
                            "${state.offlineStatus.cachedZonesCount} zonas Saltillo · ${state.offlineStatus.cachedContactsCount} contactos · ${state.offlineStatus.cachedProjectsCount} obras · ${state.offlineStatus.pendingQueueCount} pendientes",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCFD6DE)
                        )
                    }
                    Button(
                        onClick = onOpenSyncCenter,
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Sync")
                    }
                }
            }
        }

        // Upward-Only Annual Inflation Simulator
        item {
            ArchitecturalCard(borderColor = CopperPrimary.copy(alpha = 0.5f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = CopperPrimary)
                    Text("Ajuste Anual por Inflación (Solo al alza)", style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Los precios piso de Saltillo no pueden reducirse bajo ninguna circunstancia. Solo admiten incremento porcentual.",
                    style = MaterialTheme.typography.bodySmall,
                    color = GraphiteMuted
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Porcentaje a incrementar:", style = MaterialTheme.typography.labelLarge)
                    Text("+${String.format("%.1f", inflationPct)}%", style = MaterialTheme.typography.titleMedium, color = EmeraldVerified)
                }
                Slider(
                    value = inflationPct,
                    onValueChange = { inflationPct = it },
                    valueRange = 1f..20f,
                    colors = SliderDefaults.colors(thumbColor = CopperPrimary, activeTrackColor = CopperPrimary)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onApplyInflation(-5.0) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson)
                    ) {
                        Text("Probar -5% (Bloq.)")
                    }
                    Button(
                        onClick = { onApplyInflation(inflationPct.toDouble()) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("apply_inflation_button")
                    ) {
                        Text("Aplicar +${inflationPct.toInt()}%")
                    }
                }
            }
        }

        // Centro de Disputas por Impago de Anexo (48 h)
        item {
            Text("Centro de Disputas (Ventana 48 h)", style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
        }
        if (disputes.isEmpty()) {
            item {
                ArchitecturalCard(containerColor = EmeraldContainer.copy(alpha = 0.45f)) {
                    Text("Sin disputas abiertas en Saltillo.", style = MaterialTheme.typography.titleSmall, color = EmeraldVerified)
                }
            }
        } else {
            items(disputes, key = { it.id }) { proj ->
                ArchitecturalCard(borderColor = AlertCrimson.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(proj.title, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                            Text("${proj.clientName} vs. ${proj.contractorName}", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                        }
                        val isCritical = proj.disputeRemainingHours < 6
                        StatusBadge(
                            text = "${proj.disputeRemainingHours}h ${String.format("%02d", proj.disputeRemainingMinutes)}m rest.",
                            containerColor = if (isCritical) AlertCrimson else AlertCrimsonContainer,
                            contentColor = if (isCritical) Color.White else AlertCrimson,
                            icon = if (isCritical) Icons.Rounded.Warning else Icons.Rounded.Timer
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Estado: ${proj.disputeOutcome?.label ?: "Impago abierto"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CopperDark
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // Side-by-side photo/evidence comparator (Cliente vs. Contratista)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SoftStoneSurface)
                                .padding(8.dp)
                        ) {
                            Text("LADO CLIENTE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = GraphiteDeep)
                            Spacer(modifier = Modifier.height(4.dp))
                            ProjectArtwork(
                                resKey = "interior",
                                customUri = proj.clientEvidenceUri,
                                contentDescription = "Evidencia cliente",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                proj.clientEvidenceNote.ifBlank { "Sin nota adjunta." },
                                style = MaterialTheme.typography.labelSmall,
                                color = GraphiteMuted
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(CopperContainer.copy(alpha = 0.45f))
                                .padding(8.dp)
                        ) {
                            Text("LADO CONTRATISTA", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = CopperDark)
                            Spacer(modifier = Modifier.height(4.dp))
                            ProjectArtwork(
                                resKey = "plumbing",
                                customUri = proj.contractorEvidenceUri,
                                contentDescription = "Evidencia contratista",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                proj.contractorEvidenceNote.ifBlank { "Trabajo documentado en app." },
                                style = MaterialTheme.typography.labelSmall,
                                color = GraphiteMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { onResolveDispute(proj.id, DisputeOutcome.CLIENT_DEFAULT_CONFIRMED) },
                            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text("Confirmar impago", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        Button(
                            onClick = { onResolveDispute(proj.id, DisputeOutcome.CONTRACTOR_STRIKE) },
                            colors = ButtonDefaults.buttonColors(containerColor = WarningAmber),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text("Strike Pro", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { onResolveDispute(proj.id, DisputeOutcome.SETTLED) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Confirmar liquidación y levantar bloqueo")
                    }
                }
            }
        }

        // Quarantine Panel (< 4.0★)
        item {
            Text("Modo Cuarentena (< 4.0★) y Apelaciones", style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
        }
        if (quarantinedPros.isEmpty()) {
            item {
                ArchitecturalCard(containerColor = EmeraldContainer.copy(alpha = 0.4f)) {
                    Text("Todos los profesionales están arriba de 4.0★.", style = MaterialTheme.typography.bodySmall, color = EmeraldVerified)
                }
            }
        } else {
            items(quarantinedPros, key = { it.id }) { pro ->
                ArchitecturalCard(borderColor = WarningAmber.copy(alpha = 0.6f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pro.businessName, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                            Text(
                                "${String.format("%.2f ★", pro.rating)} · ${pro.strikes} strike(s) · Fuera del mapa principal",
                                style = MaterialTheme.typography.bodySmall,
                                color = AlertCrimson
                            )
                        }
                        Button(
                            onClick = { onApproveAppeal(pro.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Aprobar apelación", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // Current Floor Tabulador Reference
        item {
            Text("Tabulador Piso Vigente (${state.tabulador.size} conceptos)", style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
        }
        items(state.tabulador, key = { it.id }) { item ->
            Surface(
                color = PureSurface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SubtleOutline, RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.concept, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                        Text(
                            "${item.trade.label} · Base inicial ${formatMxnCompact(item.initialFloorPriceMxn)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteMuted
                        )
                    }
                    Text(
                        text = "${formatMxnCompact(item.floorPriceMxn)}/${item.unit}",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldVerified
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}
