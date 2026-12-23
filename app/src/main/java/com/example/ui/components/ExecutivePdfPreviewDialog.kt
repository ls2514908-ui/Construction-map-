package com.example.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.ui.theme.*
import com.example.util.ExecutiveQuotePdfGenerator
import com.example.util.GeneratedPdfResult
import java.io.File
import java.io.FileInputStream
import java.util.Locale

@Composable
fun ExecutivePdfPreviewDialog(
    draft: QuoteDraft,
    contractor: ContractorProfile?,
    logoPhotoUri: String? = null,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedFormat by remember { mutableStateOf(PdfPaperFormat.LETTER) }
    var generatedResult by remember { mutableStateOf<GeneratedPdfResult?>(null) }
    var generationError by remember { mutableStateOf<String?>(null) }
    var isGenerating by remember { mutableStateOf(true) }
    var showFallbackNotice by remember { mutableStateOf(false) }

    val breakdown = remember(draft, contractor) {
        computeExecutiveQuoteBreakdown(draft, contractor)
    }
    val (issueDate, validUntil) = remember(draft.validityDays) {
        ExecutiveQuotePdfGenerator.computeIssueAndValidityDates(draft.validityDays)
    }

    LaunchedEffect(selectedFormat, draft, contractor, logoPhotoUri) {
        isGenerating = true
        generationError = null
        val res = ExecutiveQuotePdfGenerator.generate(
            context = context,
            draft = draft,
            contractor = contractor,
            format = selectedFormat,
            logoPhotoUri = logoPhotoUri
        )
        res.onSuccess { pdf ->
            generatedResult = pdf
            isGenerating = false
        }.onFailure { err ->
            generatedResult = null
            generationError = "No se pudo generar el archivo PDF: ${err.message ?: err::class.java.simpleName}"
            isGenerating = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = SoftStoneSurface,
            modifier = Modifier
                .fillMaxSize()
                .testTag("executive_pdf_preview_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top App Bar
                Surface(
                    color = GraphiteDeep,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PDF Ejecutivo (Solo lectura)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Folio ${breakdown.folio} · Sin campos editables",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFF5C49E)
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("pdf_preview_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cerrar vista previa PDF",
                                    tint = Color.White
                                )
                            }
                        }
                        // Paper Format Switcher (Carta / A4)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Tamaño:",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCFD6DE)
                            )
                            PdfPaperFormat.entries.forEach { fmt ->
                                val active = selectedFormat == fmt
                                val tag = if (fmt == PdfPaperFormat.LETTER) "pdf_format_letter" else "pdf_format_a4"
                                Surface(
                                    onClick = { selectedFormat = fmt },
                                    color = if (active) CopperPrimary else Color(0xFF2E3640),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .weight(1f)
                                        .testTag(tag)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = if (fmt == PdfPaperFormat.LETTER) "Carta (8.5×11\")" else "A4 (210×297 mm)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Metadata Status Strip
                Surface(
                    color = PureSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SubtleOutline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Solo lectura",
                                tint = EmeraldVerified,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Solo lectura · ${selectedFormat.name}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = EmeraldVerified
                            )
                        }
                        val pdfInfo = generatedResult
                        Text(
                            text = when {
                                isGenerating -> "Generando PDF..."
                                pdfInfo != null -> {
                                    val kb = (pdfInfo.fileSizeBytes / 1024L).coerceAtLeast(1L)
                                    "${pdfInfo.pageCount} págs · ${kb} KB · Listo"
                                }
                                else -> "Vista previa activa"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteMuted,
                            modifier = Modifier.testTag("pdf_status_summary")
                        )
                    }
                }

                // Error or Fallback Banner
                if (!generationError.isNullOrBlank()) {
                    Surface(
                        color = AlertCrimsonContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .testTag("pdf_error_banner")
                    ) {
                        Text(
                            text = generationError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = AlertCrimson,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (showFallbackNotice) {
                    Surface(
                        color = WarningAmberContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, WarningAmber.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .testTag("pdf_fallback_notice")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Print,
                                contentDescription = "Respaldo de vista previa",
                                tint = WarningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Si el WebView o visor bloquea la descarga directa, usa esta Vista Previa o Imprimir / Guardar PDF. El texto de WhatsApp solo acompaña al PDF real.",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber
                            )
                        }
                    }
                }

                // Live Read-Only Visual Sheet Preview (Safe margins, ZERO private margins!)
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("pdf_preview_scroll"),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Simulated Paper Sheet 1: Header + Table + Totals + Milestones
                    item {
                        Surface(
                            color = PureSurface,
                            shape = RoundedCornerShape(12.dp),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .border(1.dp, SubtleOutline, RoundedCornerShape(12.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Executive Header
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GraphiteDeep)
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        // Uncropped logo container
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(PureSurface)
                                                .padding(4.dp)
                                        ) {
                                            val hasLogo = !logoPhotoUri.isNullOrBlank() && !logoPhotoUri.startsWith("blob:", true)
                                            if (hasLogo) {
                                                SafeFitPreviewImage(
                                                    uriString = logoPhotoUri,
                                                    contentDescription = "Logo del profesional",
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                val initials = (contractor?.businessName ?: "CM")
                                                    .split(" ")
                                                    .filter { it.isNotBlank() }
                                                    .take(2)
                                                    .joinToString("") { it.first().uppercase() }
                                                    .ifBlank { "CM" }
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(CopperContainer)
                                                ) {
                                                    Text(
                                                        text = initials,
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = CopperDark
                                                    )
                                                }
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = contractor?.businessName?.ifBlank { "Profesional Construction Map" }
                                                    ?: "Profesional Construction Map",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Especialidad: ${contractor?.trade?.label ?: "Construcción y Remodelación"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFE8A36D)
                                            )
                                            Text(
                                                text = "Tel: ${contractor?.phone ?: "844 000 0000"}${contractor?.whatsappDigits?.takeIf { it.isNotBlank() }?.let { " · WA: $it" } ?: ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFDCE2E8)
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = CopperPrimary, thickness = 2.dp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text("FOLIO: ${breakdown.folio}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                                            Text("HASH: ${breakdown.verificationHash}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB5BDC7))
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("Emisión: $issueDate", style = MaterialTheme.typography.labelSmall, color = Color(0xFFDCE2E8))
                                            Text("Vigencia: $validUntil", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF5C49E))
                                        }
                                    }
                                }

                                // Project Summary
                                Surface(
                                    color = LimestoneBg,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, SubtleOutline, RoundedCornerShape(8.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(draft.projectTitle, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
                                            Text(
                                                "Cliente: ${draft.clientName} · Col. ${draft.zoneName}, Saltillo",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GraphiteMuted
                                            )
                                        }
                                        if (breakdown.honestSealActive) {
                                            StatusBadge(
                                                text = "Sello Honesto",
                                                containerColor = EmeraldContainer,
                                                contentColor = EmeraldVerified,
                                                icon = Icons.Rounded.VerifiedUser
                                            )
                                        }
                                    }
                                }

                                // Clean Table (ZERO private margins)
                                Text(
                                    text = "1. Partidas (Precios Integrados MXN)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = GraphiteDeep
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, SubtleOutline, RoundedCornerShape(8.dp))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(GraphiteDeep)
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Concepto / Material", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.weight(1.8f))
                                        Text("Cant.", style = MaterialTheme.typography.labelSmall, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.7f))
                                        Text("Importe", style = MaterialTheme.typography.labelSmall, color = Color.White, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                                    }
                                    breakdown.rows.forEachIndexed { idx, row ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(if (idx % 2 == 1) LimestoneBg else PureSurface)
                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1.8f)) {
                                                Text(row.concept, style = MaterialTheme.typography.labelMedium, color = GraphiteDeep)
                                                Text(
                                                    "P.U. ${formatMxnCompact(row.integratedUnitMxn)} · ${row.materialBrand}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = GraphiteMuted
                                                )
                                            }
                                            Text(
                                                row.quantityLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GraphiteDeep,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.weight(0.7f)
                                            )
                                            Text(
                                                formatMxnCompact(row.integratedTotalMxn),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = GraphiteDeep,
                                                textAlign = TextAlign.End,
                                                modifier = Modifier.weight(0.9f)
                                            )
                                        }
                                        if (idx < breakdown.rows.lastIndex) {
                                            HorizontalDivider(color = SubtleOutline, thickness = 0.6.dp)
                                        }
                                    }
                                }

                                // Totals & Visit Bonus
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(LimestoneBg)
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    PdfTotalRow("Subtotal integrado", formatMxnCompact(breakdown.subtotalBeforeCreditMxn), GraphiteDeep)
                                    PdfTotalRow("Bonificación visita aplicada", "-${formatMxnCompact(breakdown.visitCreditMxn)}", EmeraldVerified)
                                    if (draft.includeIva) {
                                        PdfTotalRow("IVA (16%)", formatMxnCompact(breakdown.ivaAmountMxn), GraphiteMuted)
                                    }
                                    HorizontalDivider(color = SubtleOutline, modifier = Modifier.padding(vertical = 3.dp))
                                    PdfTotalRow("TOTAL NETO", formatMxn(breakdown.grandTotalMxn), GraphiteDeep, bold = true)
                                }

                                // Milestones 30% / 40% / 30%
                                Text(
                                    text = "2. Hitos de Pago (30% / 40% / 30%)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = GraphiteDeep
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PdfMilestoneBox("30% Inicio", breakdown.milestone30StartMxn, Modifier.weight(1f))
                                    PdfMilestoneBox("40% Avance", breakdown.milestone40ProgressMxn, Modifier.weight(1f))
                                    PdfMilestoneBox("30% Entrega", breakdown.milestone30DeliveryMxn, Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Simulated Paper Sheet 2: Antes / Propuesta + Bitácora Diaria
                    item {
                        Surface(
                            color = PureSurface,
                            shape = RoundedCornerShape(12.dp),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .border(1.dp, SubtleOutline, RoundedCornerShape(12.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "3. Comparativa Visual · Antes / Propuesta",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = GraphiteDeep
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    PdfComparisonTile(
                                        badge = "ANTES",
                                        badgeBg = SoftStoneSurface,
                                        badgeFg = GraphiteDeep,
                                        caption = draft.beforeLabel.ifBlank { "Estado actual" },
                                        photoUri = draft.beforePhotoUri,
                                        modifier = Modifier.weight(1f)
                                    )
                                    PdfComparisonTile(
                                        badge = "PROPUESTA",
                                        badgeBg = CopperContainer,
                                        badgeFg = CopperDark,
                                        caption = draft.proposalLabel.ifBlank { "Propuesta técnica" },
                                        photoUri = draft.proposalPhotoUri,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                HorizontalDivider(color = SubtleOutline)

                                Text(
                                    text = "4. Bitácora Diaria de Obra (${draft.dailyLogs.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = GraphiteDeep
                                )
                                if (draft.dailyLogs.isEmpty()) {
                                    Surface(
                                        color = LimestoneBg,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Sin registros en la bitácora aún. Agrega fecha, % avance, foto y nota desde el Cotizador.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = GraphiteMuted,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                } else {
                                    draft.dailyLogs.forEach { entry ->
                                        Surface(
                                            color = LimestoneBg,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, SubtleOutline, RoundedCornerShape(8.dp))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(8.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(54.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(PureSurface)
                                                        .border(1.dp, SubtleOutline, RoundedCornerShape(6.dp))
                                                ) {
                                                    val hasPhoto = !entry.photoUri.isNullOrBlank() && !entry.photoUri.startsWith("blob:", true)
                                                    if (hasPhoto) {
                                                        SafeFitPreviewImage(
                                                            uriString = entry.photoUri,
                                                            contentDescription = "Foto bitácora ${entry.dateLabel}",
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PhotoCamera,
                                                            contentDescription = "Foto pendiente",
                                                            tint = GraphiteMuted,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(entry.dateLabel, style = MaterialTheme.typography.labelMedium, color = GraphiteDeep)
                                                        Text("${entry.progressPct}% avance", style = MaterialTheme.typography.labelMedium, color = EmeraldVerified)
                                                    }
                                                    LinearProgressIndicator(
                                                        progress = { (entry.progressPct.coerceIn(0, 100) / 100f) },
                                                        color = EmeraldVerified,
                                                        trackColor = SoftStoneSurface,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(6.dp)
                                                            .clip(RoundedCornerShape(3.dp))
                                                    )
                                                    Text(
                                                        entry.note.ifBlank { "Sin nota adicional." },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = GraphiteMuted
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = "Documento de solo lectura sin campos editables. El mensaje de WhatsApp es solo acompañante del PDF real.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GraphiteMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }

                // Bottom Action Bar (Open / Print Fallback / Share real PDF)
                Surface(
                    color = PureSurface,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SubtleOutline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val file = generatedResult?.file
                                if (file == null || !file.exists()) {
                                    showFallbackNotice = true
                                    onMessage("Usa Imprimir / Guardar PDF como respaldo si el archivo aún se genera.")
                                    return@OutlinedButton
                                }
                                val opened = ExecutiveQuotePdfGenerator.openPdfOrFallback(context, file)
                                if (!opened) {
                                    showFallbackNotice = true
                                    onMessage("Sin visor PDF externo: usa esta Vista Previa o Imprimir / Guardar PDF.")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pdf_open_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Abrir", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val file = generatedResult?.file
                                if (file == null || !file.exists()) {
                                    showFallbackNotice = true
                                    onMessage("Generando PDF; intenta Imprimir en un segundo.")
                                    return@OutlinedButton
                                }
                                val printed = ExecutiveQuotePdfGenerator.printExecutivePdf(
                                    context = context,
                                    pdfFile = file,
                                    jobName = "Cotizacion_${breakdown.folio}"
                                )
                                if (!printed) {
                                    showFallbackNotice = true
                                    onMessage("Impresión no disponible en este dispositivo; puedes compartir el PDF.")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("pdf_print_button")
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Imprimir", maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val file = generatedResult?.file
                                if (file == null || !file.exists()) {
                                    showFallbackNotice = true
                                    onMessage("El archivo PDF aún no está listo.")
                                    return@Button
                                }
                                val accompanying = ExecutiveQuotePdfGenerator.buildWhatsappAccompanimentText(
                                    draft = draft,
                                    contractor = contractor,
                                    breakdown = breakdown,
                                    format = selectedFormat
                                )
                                val shared = ExecutiveQuotePdfGenerator.shareExecutivePdf(context, file, accompanying)
                                if (!shared) {
                                    showFallbackNotice = true
                                    onMessage("No se pudo abrir el menú de compartir. Usa Imprimir / Guardar PDF.")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .heightIn(min = 48.dp)
                                .testTag("pdf_share_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Enviar PDF", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfTotalRow(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall,
            color = if (bold) GraphiteDeep else GraphiteMuted
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.labelLarge,
            color = color
        )
    }
}

@Composable
private fun PdfMilestoneBox(title: String, amount: Double, modifier: Modifier = Modifier) {
    Surface(
        color = EmeraldContainer,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.border(1.dp, EmeraldVerified.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = EmeraldVerified, maxLines = 1)
            Text(
                formatMxnCompact(amount),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = GraphiteDeep,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PdfComparisonTile(
    badge: String,
    badgeBg: Color,
    badgeFg: Color,
    caption: String,
    photoUri: String?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, SubtleOutline, RoundedCornerShape(8.dp))
            .background(PureSurface)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = badgeFg,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(LimestoneBg)
                .padding(4.dp)
        ) {
            val valid = !photoUri.isNullOrBlank() && !photoUri.startsWith("blob:", true)
            if (valid) {
                SafeFitPreviewImage(
                    uriString = photoUri,
                    contentDescription = caption,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = "Imagen pendiente",
                        tint = GraphiteMuted,
                        modifier = Modifier.size(22.dp)
                    )
                    Text("Pendiente", style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
                }
            }
        }
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall,
            color = GraphiteDeep,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SafeFitPreviewImage(
    uriString: String?,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, uriString) {
        value = if (uriString.isNullOrBlank() || uriString.startsWith("blob:", true)) {
            null
        } else {
            runCatching {
                val uri = Uri.parse(uriString)
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                val stream = when (uri.scheme?.lowercase(Locale.US)) {
                    "file" -> FileInputStream(File(uri.path.orEmpty()))
                    "content" -> context.contentResolver.openInputStream(uri)
                    null -> File(uriString).takeIf { it.exists() }?.let { FileInputStream(it) }
                    else -> null
                }
                stream?.use { BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap() }
            }.getOrNull()
        }
    }

    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier
        )
    } else {
        Icon(
            imageVector = Icons.Rounded.PhotoCamera,
            contentDescription = contentDescription,
            tint = GraphiteMuted,
            modifier = Modifier.size(22.dp)
        )
    }
}
