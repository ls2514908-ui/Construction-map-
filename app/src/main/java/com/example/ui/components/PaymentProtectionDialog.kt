package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.ui.theme.*

@Composable
fun PaymentProtectionDialog(
    project: ActiveProject,
    role: AppRole,
    visitMeter: VisitMeterState,
    payment: PaymentProtectionState,
    contractorClabe: String,
    onVerifyPin: (String) -> Unit,
    onClientCashDelivered: () -> Unit,
    onProCashReceived: () -> Unit,
    onSubmitTransfer: (proofUri: String?, amountText: String, reference: String) -> TransferValidationResult,
    onDismiss: () -> Unit
) {
    val isProMode = role == AppRole.CONTRATISTA || role == AppRole.ARQUITECTO
    var selectedMethod by remember(project.id, payment.method) {
        mutableStateOf(payment.method)
    }
    var proPinInput by remember(project.id) { mutableStateOf("") }
    var transferProofUri by remember(project.id, payment.transferProofUri) {
        mutableStateOf(payment.transferProofUri)
    }
    var transferAmountText by remember(project.id, payment.transferAmountMxn) {
        mutableStateOf(payment.transferAmountMxn?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "")
    }
    var transferRef by remember(project.id, payment.transferReference) {
        mutableStateOf(payment.transferReference)
    }
    var transferError by remember(project.id) { mutableStateOf<String?>(null) }

    val proofPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            transferProofUri = uri.toString()
            transferError = null
        }
    }

    val liveTransferCheck = remember(transferAmountText, transferProofUri, project.grandTotalMxn) {
        if (transferAmountText.isBlank()) null
        else {
            val cleaned = transferAmountText.trim().replace(",", "").replace("$", "")
            val parsed = cleaned.toDoubleOrNull()
            if (parsed != null && parsed.isFinite() && parsed > 0.0 && kotlin.math.abs(parsed - project.grandTotalMxn) > 0.5) {
                "Aviso: el monto ingresado (${formatMxn(parsed)}) difiere del saldo pendiente (${formatMxn(project.grandTotalMxn)}). Puedes continuar si es abono o pago parcial."
            } else null
        }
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
                .padding(horizontal = 18.dp)
                .widthIn(max = 430.dp)
                .testTag("payment_protection_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pago con protección bilateral",
                            style = MaterialTheme.typography.titleLarge,
                            color = GraphiteDeep
                        )
                        Text(
                            text = "${project.title} · Saldo: ${formatMxn(project.grandTotalMxn)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("payment_dialog_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = GraphiteMuted)
                    }
                }

                // Dispute freeze notice if applicable
                if (project.isCloseFrozenByDispute) {
                    Surface(
                        color = AlertCrimsonContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Disputa 48 h activa: el recibo se guarda como evidencia, pero el cierre definitivo permanece congelado.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AlertCrimson,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                // Method selector tabs (EFECTIVO / TRANSFERENCIA)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedMethod == VisitPaymentMethod.EFECTIVO_AL_LLEGAR,
                        onClick = { selectedMethod = VisitPaymentMethod.EFECTIVO_AL_LLEGAR },
                        label = { Text("Efectivo (PIN)", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("payment_tab_cash")
                    )
                    FilterChip(
                        selected = selectedMethod == VisitPaymentMethod.TRANSFERENCIA_PREVIA,
                        onClick = { selectedMethod = VisitPaymentMethod.TRANSFERENCIA_PREVIA },
                        label = { Text("Transferencia", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("payment_tab_transfer")
                    )
                }

                if (selectedMethod == VisitPaymentMethod.EFECTIVO_AL_LLEGAR) {
                    // STRICT PIN PRIVACY: visible ONLY to CLIENTE
                    if (!isProMode) {
                        Surface(
                            color = AgendaBlueContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, AgendaBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .testTag("payment_client_only_pin_box")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Tu PIN secreto de efectivo",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AgendaBlue
                                    )
                                    Text(
                                        text = "Visible solo para ti (Cliente). Díselo al profesional únicamente al llegar.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GraphiteDeep
                                    )
                                }
                                Text(
                                    text = visitMeter.verificationPin,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = GraphiteDeep,
                                    modifier = Modifier.testTag("payment_client_only_pin_value")
                                )
                            }
                        }
                    } else {
                        // PRO validates 4-digit PIN (never revealed in Pro UI)
                        if (visitMeter.pinVerifiedAtMillis == null) {
                            Surface(
                                color = SoftStoneSurface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Pide al cliente su PIN de 4 dígitos para validar tu llegada y habilitar 'Efectivo recibido'.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GraphiteDeep
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = proPinInput,
                                            onValueChange = { raw -> proPinInput = raw.filter { it.isDigit() }.take(4) },
                                            label = { Text("PIN cliente") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("payment_pro_pin_input")
                                        )
                                        Button(
                                            onClick = { onVerifyPin(proPinInput) },
                                            colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("payment_pro_verify_pin_button")
                                        ) {
                                            Text("Validar PIN")
                                        }
                                    }
                                }
                            }
                        } else {
                            StatusBadge(
                                text = "PIN validado correctamente ✓",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldVerified,
                                icon = Icons.Rounded.VerifiedUser
                            )
                        }
                    }

                    // Double Confirmation Progress
                    Surface(
                        color = SoftStoneSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Doble confirmación de efectivo", style = MaterialTheme.typography.labelLarge, color = GraphiteDeep)
                            Text(
                                text = "• Cliente ('Entregué efectivo'): ${if (payment.clientCashDelivered) "Confirmado ✓" else "Pendiente"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (payment.clientCashDelivered) EmeraldVerified else GraphiteMuted
                            )
                            Text(
                                text = "• Profesional ('Efectivo recibido'): ${if (payment.proCashReceived) "Confirmado ✓" else "Pendiente"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (payment.proCashReceived) EmeraldVerified else GraphiteMuted
                            )
                        }
                    }

                    if (!isProMode) {
                        Button(
                            onClick = onClientCashDelivered,
                            enabled = !payment.clientCashDelivered,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("client_delivered_cash_button")
                        ) {
                            Text(if (payment.clientCashDelivered) "Entregué efectivo ✓" else "Entregué efectivo")
                        }
                    } else {
                        Button(
                            onClick = onProCashReceived,
                            enabled = !payment.proCashReceived && visitMeter.pinVerifiedAtMillis != null,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pro_received_cash_button")
                        ) {
                            Text(if (payment.proCashReceived) "Efectivo recibido ✓" else "Efectivo recibido")
                        }
                    }

                    // Digital Receipt (generated once BOTH sides confirm)
                    if (payment.isCashDoubleConfirmed) {
                        DigitalReceiptCard(
                            folio = payment.receiptFolio.orEmpty(),
                            amountMxn = payment.receiptAmountMxn ?: project.grandTotalMxn,
                            timestampMillis = payment.receiptTimestampMillis ?: System.currentTimeMillis(),
                            gpsLabel = payment.receiptGpsLabel ?: "${project.clientZoneName}, Saltillo",
                            methodLabel = "Efectivo · Doble confirmación",
                            reference = null,
                            projectId = project.id
                        )
                    }
                } else {
                    // TRANSFERENCIA: exige archivo + monto numérico > 0 + folio/referencia opcional
                    Surface(
                        color = AgendaBlueContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("CLABE Transferencia Directa", style = MaterialTheme.typography.labelSmall, color = AgendaBlue)
                            Text(contractorClabe, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                        }
                    }

                    if (payment.transferStatus == TransferStatus.COMPROBANTE_ENVIADO && payment.receiptFolio != null) {
                        Surface(
                            color = EmeraldContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transfer_sent_banner_${project.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Comprobante enviado ✓",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmeraldVerified
                                )
                                Text(
                                    text = "Monto: ${formatMxn(payment.transferAmountMxn ?: 0.0)}" +
                                        if (payment.transferReference.isNotBlank()) " · Ref: ${payment.transferReference}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GraphiteDeep
                                )
                                if (payment.transferMismatchWarning != null) {
                                    Text(
                                        text = payment.transferMismatchWarning,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WarningAmber
                                    )
                                }
                            }
                        }
                        DigitalReceiptCard(
                            folio = payment.receiptFolio,
                            amountMxn = payment.transferAmountMxn ?: project.grandTotalMxn,
                            timestampMillis = payment.transferSentAtMillis ?: System.currentTimeMillis(),
                            gpsLabel = payment.receiptGpsLabel ?: "${project.clientZoneName}, Saltillo",
                            methodLabel = "Transferencia · Comprobante enviado",
                            reference = payment.transferReference.ifBlank { null },
                            projectId = project.id
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            proofPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("transfer_pick_file_button")
                    ) {
                        Icon(
                            imageVector = if (transferProofUri != null) Icons.Rounded.CheckCircle else Icons.Rounded.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (transferProofUri != null) EmeraldVerified else CopperPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (transferProofUri != null) "Archivo adjunto ✓ (cambiar)" else "Adjuntar archivo comprobante *")
                    }

                    OutlinedTextField(
                        value = transferAmountText,
                        onValueChange = {
                            transferAmountText = it
                            transferError = null
                        },
                        label = { Text("Monto transferido MXN *") },
                        placeholder = { Text("Ej. ${project.grandTotalMxn.toInt()}") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transfer_amount_input")
                    )

                    OutlinedTextField(
                        value = transferRef,
                        onValueChange = { transferRef = it },
                        label = { Text("Folio / referencia bancaria (opcional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transfer_reference_input")
                    )

                    if (liveTransferCheck != null && transferError == null) {
                        Surface(
                            color = WarningAmberContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transfer_mismatch_warning")
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    text = liveTransferCheck,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarningAmber
                                )
                            }
                        }
                    }

                    if (transferError != null) {
                        Surface(
                            color = AlertCrimsonContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transfer_error_banner")
                        ) {
                            Text(
                                text = transferError.orEmpty(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AlertCrimson,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            when (val result = onSubmitTransfer(transferProofUri, transferAmountText, transferRef)) {
                                is TransferValidationResult.Invalid -> transferError = result.message
                                is TransferValidationResult.Valid -> transferError = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("transfer_submit_button")
                    ) {
                        Text("Enviar comprobante")
                    }
                }
            }
        }
    }
}

@Composable
private fun DigitalReceiptCard(
    folio: String,
    amountMxn: Double,
    timestampMillis: Long,
    gpsLabel: String,
    methodLabel: String,
    reference: String?,
    projectId: String
) {
    Surface(
        color = EmeraldContainer.copy(alpha = 0.4f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, EmeraldVerified.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .testTag("digital_cash_receipt_$projectId")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = EmeraldVerified, modifier = Modifier.size(18.dp))
                Text("Recibo Digital Verificado", style = MaterialTheme.typography.titleSmall, color = EmeraldVerified)
            }
            HorizontalDivider(color = EmeraldVerified.copy(alpha = 0.25f))
            Text("Folio: $folio", style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace), color = GraphiteDeep)
            Text("Monto: ${formatMxn(amountMxn)}", style = MaterialTheme.typography.labelLarge, color = GraphiteDeep)
            Text("Fecha: ${formatReceiptDate(timestampMillis)} · Hora: ${formatReceiptTime(timestampMillis)}", style = MaterialTheme.typography.labelSmall, color = GraphiteDeep)
            Text("GPS: $gpsLabel", style = MaterialTheme.typography.labelSmall, color = GraphiteDeep)
            Text("Método: $methodLabel", style = MaterialTheme.typography.labelSmall, color = EmeraldVerified)
            if (!reference.isNullOrBlank()) {
                Text("Referencia: $reference", style = MaterialTheme.typography.labelSmall, color = GraphiteDeep)
            }
        }
    }
}
