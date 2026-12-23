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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.data.remote.AiAppealVerdict
import com.example.data.remote.AiDisputeVerdict
import com.example.ui.components.ArchitecturalCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiArbitrationSheet(
    project: ActiveProject?,
    contractor: ContractorProfile?,
    isEvaluating: Boolean,
    lastDisputeVerdict: AiDisputeVerdict?,
    lastAppealVerdict: AiAppealVerdict?,
    errorMessage: String?,
    onRequestDisputeDecision: (ActiveProject) -> Unit,
    onRequestAppealDecision: (ContractorProfile) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LimestoneBg,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(GraphiteDeep, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Árbitro IA",
                                tint = AmberHighlight
                            )
                        }
                        Column {
                            Text(
                                text = "Árbitro Autónomo IA",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = GraphiteDeep
                            )
                            Text(
                                text = "Sin administrador humano · Solo la IA decide",
                                style = MaterialTheme.typography.labelSmall,
                                color = GraphiteMuted
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = GraphiteDeep)
                    }
                }
            }

            // Governance guarantee card
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GraphiteDeep,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = EmeraldBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Ni el cliente, ni el contratista, ni un administrador manual pueden elegir o modificar el fallo. La IA revisa las evidencias y acciones registradas por ambas partes y aplica la resolución automáticamente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFDDE3EA)
                        )
                    }
                }
            }

            if (project != null) {
                item {
                    ArchitecturalCard(borderColor = CopperPrimary.copy(alpha = 0.5f)) {
                        Text(
                            text = project.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = GraphiteDeep
                        )
                        Text(
                            text = "${project.clientName} vs. ${project.contractorName} · ${project.clientZoneName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusBadge(
                                text = project.status.label,
                                containerColor = AlertCrimsonContainer,
                                contentColor = AlertCrimson
                            )
                            if (project.disputeOutcome == DisputeOutcome.OPEN_48H) {
                                StatusBadge(
                                    text = "${project.disputeRemainingHours}h ${String.format("%02d", project.disputeRemainingMinutes)}m rest.",
                                    containerColor = WarningAmberContainer,
                                    contentColor = WarningAmber
                                )
                            } else if (project.disputeOutcome != null) {
                                StatusBadge(
                                    text = project.disputeOutcome.label,
                                    containerColor = EmeraldContainer,
                                    contentColor = EmeraldVerified
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Evidencia registrada por las partes",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = GraphiteDeep
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "• Cliente: ${project.clientEvidenceNote.ifBlank { "Sin observaciones registradas." }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteDeep
                        )
                        Text(
                            text = "• Contratista: ${project.contractorEvidenceNote.ifBlank { "Sin observaciones registradas." }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteDeep
                        )
                        Text(
                            text = "• Comprobante visita: ${if (project.receiptPhotoUri != null) "Adjunto" else "No adjunto"} · GPS llegada: ${if (project.gpsArrivedAtMillis != null) "Verificado" else "Sin registro"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { onRequestDisputeDecision(project) },
                            enabled = !isEvaluating,
                            colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("request_ai_dispute_verdict_button")
                        ) {
                            if (isEvaluating) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("IA analizando evidencias...")
                            } else {
                                Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Solicitar dictamen automático de IA")
                            }
                        }
                    }
                }
            }

            if (lastDisputeVerdict != null) {
                item {
                    ArchitecturalCard(
                        containerColor = EmeraldContainer.copy(alpha = 0.45f),
                        borderColor = EmeraldVerified
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Dictamen aplicado por IA",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = EmeraldVerified
                            )
                            StatusBadge(
                                text = "${lastDisputeVerdict.confidencePct}% confianza",
                                containerColor = EmeraldVerified,
                                contentColor = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Fallo: ${lastDisputeVerdict.outcome.label}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = GraphiteDeep
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = lastDisputeVerdict.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteDeep
                        )
                        if (lastDisputeVerdict.reasoningPoints.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            lastDisputeVerdict.reasoningPoints.forEach { pt ->
                                Text(
                                    text = "✓ $pt",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = GraphiteDeep
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Acción aplicada: ${lastDisputeVerdict.enforcementAction}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = EmeraldVerified
                        )
                    }
                }
            }

            if (contractor != null && contractor.quarantined) {
                item {
                    ArchitecturalCard(borderColor = WarningAmber.copy(alpha = 0.6f)) {
                        Text(
                            text = "Apelación de cuarentena · ${contractor.businessName}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = GraphiteDeep
                        )
                        Text(
                            text = "Strikes: ${contractor.strikes} · Rating: ${contractor.rating} · Obras completadas: ${contractor.completedWorks}",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onRequestAppealDecision(contractor) },
                            enabled = !isEvaluating,
                            colors = ButtonDefaults.buttonColors(containerColor = GraphiteDeep),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("request_ai_appeal_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Evaluar apelación con IA")
                        }
                    }
                }
            }

            if (lastAppealVerdict != null) {
                item {
                    ArchitecturalCard(
                        containerColor = if (lastAppealVerdict.approveAppeal) EmeraldContainer.copy(alpha = 0.45f) else WarningAmberContainer,
                        borderColor = if (lastAppealVerdict.approveAppeal) EmeraldVerified else WarningAmber
                    ) {
                        Text(
                            text = if (lastAppealVerdict.approveAppeal) "Apelación aprobada por IA" else "Cuarentena mantenida por IA",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = GraphiteDeep
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = lastAppealVerdict.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteDeep
                        )
                        lastAppealVerdict.conditions.forEach { cond ->
                            Text("• $cond", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AlertCrimsonContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AlertCrimson.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AlertCrimson,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}
