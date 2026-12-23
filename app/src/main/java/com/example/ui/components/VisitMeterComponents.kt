package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun VisitBreakdownRows(
    breakdown: VisitFeeBreakdown,
    vehicleLabel: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SoftStoneSurface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        BreakdownLine(
            label = "Traslado $vehicleLabel (${String.format("%.1f", breakdown.distanceKm)} km × ${formatMxnCompact(breakdown.perKmRateMxn)}/km)",
            amount = formatMxnCompact(breakdown.travelCostMxn)
        )
        BreakdownLine(
            label = "Tarifa base levantamiento / cotización",
            amount = formatMxnCompact(breakdown.surveyBaseFeeMxn)
        )
        if (breakdown.foreignSurchargeMxn > 0.0) {
            BreakdownLine(
                label = "Cargo zona foránea",
                amount = formatMxnCompact(breakdown.foreignSurchargeMxn)
            )
        }
        if (breakdown.urgentSurchargeMxn > 0.0) {
            BreakdownLine(
                label = "Urgencia 2 h",
                amount = formatMxnCompact(breakdown.urgentSurchargeMxn)
            )
        }
        BreakdownLine(
            label = "Cronómetro (${breakdown.blocks30Min} bloque${if (breakdown.blocks30Min == 1) "" else "s"} de 30 min × ${formatMxnCompact(breakdown.ratePer30MinMxn)})",
            amount = formatMxnCompact(breakdown.timeBlocksCostMxn),
            highlight = breakdown.blocks30Min > 0
        )
        HorizontalDivider(color = SubtleOutline, modifier = Modifier.padding(vertical = 2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Total visita en vivo",
                style = MaterialTheme.typography.titleSmall,
                color = GraphiteDeep
            )
            Text(
                text = formatMxn(breakdown.totalMxn),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = CopperDark
            )
        }
    }
}

@Composable
private fun BreakdownLine(
    label: String,
    amount: String,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) CopperDark else GraphiteMuted,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = amount,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.SemiBold
            ),
            color = if (highlight) CopperDark else GraphiteDeep
        )
    }
}

@Composable
fun VisitMeterProPanel(
    project: ActiveProject,
    isArchitect: Boolean,
    meter: VisitMeterState,
    onVerifyPin: (String) -> Unit,
    onToggleTimer: () -> Unit,
    onAdd30MinBlock: () -> Unit,
    onToggleBonusRefundable: (Boolean) -> Unit,
    onSetQuoteDecision: (QuoteDecision) -> Unit,
    onRegisterGps: () -> Unit,
    onReportNoShowOrUnpaid: () -> Unit,
    onOpenBilateralPayment: () -> Unit = {}
) {
    var pinInput by remember(project.id) { mutableStateOf("") }
    var nowMillis by remember(meter.timerRunning, meter.lastStartedAtMillis, meter.accumulatedSeconds) {
        mutableLongStateOf(System.currentTimeMillis())
    }

    LaunchedEffect(meter.timerRunning, meter.lastStartedAtMillis) {
        if (meter.timerRunning) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                delay(1000L)
            }
        } else {
            nowMillis = System.currentTimeMillis()
        }
    }

    val elapsedSeconds = meter.currentElapsedSeconds(nowMillis)
    val activeBlocks = meter.billed30MinBlocks(nowMillis)
    val breakdown = remember(
        project.vehicle,
        project.distanceKm,
        isArchitect,
        project.isForeign,
        project.isUrgent2h,
        activeBlocks
    ) {
        calculateVisitBreakdown(
            vehicle = project.vehicle,
            distanceKm = project.distanceKm,
            isArchitect = isArchitect,
            isForeign = project.isForeign,
            isUrgent2h = project.isUrgent2h,
            blocks30Min = activeBlocks
        )
    }

    // 15-minute GPS wait window countdown
    var waitRemainingSeconds by remember(project.gpsArrivedAtMillis, project.waitMinutesLimit) {
        mutableIntStateOf(
            if (project.gpsArrivedAtMillis != null) {
                val elapsed = ((System.currentTimeMillis() - project.gpsArrivedAtMillis) / 1000L).toInt()
                (project.waitMinutesLimit * 60 - elapsed).coerceAtLeast(0)
            } else project.waitMinutesLimit * 60
        )
    }
    LaunchedEffect(project.gpsArrivedAtMillis) {
        if (project.gpsArrivedAtMillis != null && !meter.noShowReported) {
            while (waitRemainingSeconds > 0) {
                delay(1000L)
                waitRemainingSeconds = (waitRemainingSeconds - 1).coerceAtLeast(0)
            }
        }
    }

    Surface(
        color = Color(0xFFFAFBFD),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CopperPrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .testTag("visit_meter_panel_${project.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = CopperPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Taxímetro de Visita (Pro)",
                        style = MaterialTheme.typography.titleSmall,
                        color = GraphiteDeep
                    )
                }
                StatusBadge(
                    text = if (meter.pinVerifiedAtMillis != null) "En vivo" else "Esperando PIN",
                    containerColor = if (meter.pinVerifiedAtMillis != null) EmeraldContainer else CopperContainer,
                    contentColor = if (meter.pinVerifiedAtMillis != null) EmeraldVerified else CopperDark
                )
            }

            // Itemized breakdown
            VisitBreakdownRows(
                breakdown = breakdown,
                vehicleLabel = project.vehicle.shortLabel
            )

            // 4-digit PIN gate & live 30-min block chronometer
            if (meter.pinVerifiedAtMillis == null) {
                Surface(
                    color = AgendaBlueContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Pide al cliente su PIN de 4 dígitos (visible solo para él) para iniciar el cronómetro por bloques de 30 min.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteDeep
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = { raw -> pinInput = raw.filter { it.isDigit() }.take(4) },
                                label = { Text("PIN 4 dígitos") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("visit_pin_input_${project.id}")
                            )
                            Button(
                                onClick = { onVerifyPin(pinInput) },
                                colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("verify_pin_button_${project.id}")
                            ) {
                                Text("Iniciar")
                            }
                        }
                    }
                }
            } else {
                val mm = elapsedSeconds / 60
                val ss = elapsedSeconds % 60
                Surface(
                    color = GraphiteDeep,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "CRONÓMETRO EN VIVO · BLOQUE #$activeBlocks (30 min)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFCFD6DE)
                                )
                                Text(
                                    text = String.format("%02d:%02d", mm, ss),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = EmeraldBright,
                                    modifier = Modifier.testTag("visit_timer_display_${project.id}")
                                )
                            }
                            Text(
                                text = formatMxnCompact(breakdown.timeBlocksCostMxn),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onToggleTimer,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("toggle_meter_timer_${project.id}")
                            ) {
                                Icon(
                                    imageVector = if (meter.timerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (meter.timerRunning) "Pausar" else "Reanudar")
                            }
                            Button(
                                onClick = onAdd30MinBlock,
                                colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("add_30min_block_${project.id}")
                            ) {
                                Text("+30 min")
                            }
                        }
                    }
                }
            }

            // 15-min GPS wait window + "Cliente no se presentó / Sin pago"
            Surface(
                color = if (meter.noShowReported) AlertCrimsonContainer else SoftStoneSurface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (project.gpsArrivedAtMillis != null) {
                                "Espera GPS: ${String.format("%02d:%02d", waitRemainingSeconds / 60, waitRemainingSeconds % 60)} min"
                            } else {
                                "Ventana de espera GPS: 15:00 min"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (meter.noShowReported) AlertCrimson else GraphiteDeep
                        )
                        Text(
                            text = "Cliente: ${String.format("%.1f", project.clientReputation)}★",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (project.clientReputation < 4.5) AlertCrimson else EmeraldVerified
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (project.gpsArrivedAtMillis == null) {
                            OutlinedButton(
                                onClick = onRegisterGps,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("meter_gps_start_${project.id}")
                            ) {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Llegada GPS", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = onReportNoShowOrUnpaid,
                            enabled = !meter.noShowReported,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("report_no_show_unpaid_${project.id}")
                        ) {
                            Text(
                                text = if (meter.noShowReported) "Incidencia registrada"
                                else "Cliente no se presentó / Sin pago",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 2
                            )
                        }
                    }
                }
            }

            // Refundable bonus toggle (SÍ/NO, default SÍ = 100% bonificable if hired) + Quote outcome
            HorizontalDivider(color = SubtleOutline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bonificable si contrata: ${if (meter.isRefundableIfHired) "SÍ (100%)" else "NO"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = GraphiteDeep
                    )
                    Text(
                        text = meter.bonusStatusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            meter.quoteDecision == QuoteDecision.RECHAZADA -> AlertCrimson
                            meter.isBonusCredited -> EmeraldVerified
                            else -> WarningAmber
                        }
                    )
                }
                Switch(
                    checked = meter.isRefundableIfHired,
                    onCheckedChange = onToggleBonusRefundable,
                    modifier = Modifier.testTag("bonus_refundable_toggle_${project.id}")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = meter.quoteDecision == QuoteDecision.ACEPTADA,
                    onClick = { onSetQuoteDecision(QuoteDecision.ACEPTADA) },
                    label = {
                        Text(
                            if (meter.isRefundableIfHired) "Contrató (bonificar)" else "Contrató",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quote_accepted_button_${project.id}")
                )
                FilterChip(
                    selected = meter.quoteDecision == QuoteDecision.RECHAZADA,
                    onClick = { onSetQuoteDecision(QuoteDecision.RECHAZADA) },
                    label = {
                        Text("Rechazó (sin reembolso)", style = MaterialTheme.typography.labelSmall)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AlertCrimsonContainer,
                        selectedLabelColor = AlertCrimson
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("quote_rejected_button_${project.id}")
                )
            }

            OutlinedButton(
                onClick = onOpenBilateralPayment,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("pro_open_payment_modal_${project.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = EmeraldVerified
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pago bilateral (Efectivo / Transferencia)")
            }
        }
    }
}
