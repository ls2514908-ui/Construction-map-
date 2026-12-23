package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.model.ContractorProfile
import com.example.data.model.DailySiteLogEntry
import com.example.data.model.ExecutiveQuoteBreakdown
import com.example.data.model.PdfPaperFormat
import com.example.data.model.QuoteDraft
import com.example.data.model.computeExecutiveQuoteBreakdown
import com.example.data.model.formatMxn
import com.example.data.model.formatMxnCompact
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GeneratedPdfResult(
    val file: File,
    val pageCount: Int,
    val format: PdfPaperFormat,
    val folio: String,
    val verificationHash: String,
    val fileSizeBytes: Long,
    val issueDateLabel: String,
    val validUntilLabel: String
)

object ExecutiveQuotePdfGenerator {

    private const val MARGIN_X = 38f
    private const val MARGIN_TOP = 40f
    private const val MARGIN_BOTTOM = 42f

    // Palette matching Construction Map architectural design system
    private val COLOR_GRAPHITE = Color.parseColor("#1E252D")
    private val COLOR_GRAPHITE_DARK = Color.parseColor("#181C20")
    private val COLOR_MUTED = Color.parseColor("#5A6470")
    private val COLOR_COPPER = Color.parseColor("#C86D2D")
    private val COLOR_COPPER_LIGHT = Color.parseColor("#FBE9DC")
    private val COLOR_EMERALD = Color.parseColor("#0D7A56")
    private val COLOR_EMERALD_LIGHT = Color.parseColor("#E1F4EC")
    private val COLOR_STONE = Color.parseColor("#F6F5F1")
    private val COLOR_ZEBRA = Color.parseColor("#F8F7F4")
    private val COLOR_BORDER = Color.parseColor("#D5D1C7")
    private val COLOR_WHITE = Color.WHITE
    private val COLOR_AMBER = Color.parseColor("#9E6408")
    private val COLOR_AMBER_LIGHT = Color.parseColor("#FEF3D6")

    fun computeIssueAndValidityDates(validityDays: Int, nowMillis: Long = System.currentTimeMillis()): Pair<String, String> {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("es", "MX"))
        val safeDays = validityDays.coerceIn(1, 180)
        val issue = sdf.format(Date(nowMillis))
        val validUntil = sdf.format(Date(nowMillis + safeDays * 86_400_000L))
        return issue to validUntil
    }

    fun generate(
        context: Context,
        draft: QuoteDraft,
        contractor: ContractorProfile?,
        format: PdfPaperFormat = PdfPaperFormat.LETTER,
        logoPhotoUri: String? = null
    ): Result<GeneratedPdfResult> = runCatching {
        val breakdown = computeExecutiveQuoteBreakdown(draft, contractor)
        val (issueDate, validUntil) = computeIssueAndValidityDates(draft.validityDays)

        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val safeFolio = breakdown.folio.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val fileName = "${safeFolio}_${format.name.lowercase(Locale.US)}.pdf"
        val outFile = File(dir, fileName)

        val pageW = format.widthPt
        val pageH = format.heightPt
        val contentW = pageW - (MARGIN_X * 2f)
        val maxY = pageH - MARGIN_BOTTOM - 16f

        val nativeResult = runCatching {
            val doc = PdfDocument()
            try {
                var pageNumber = 1
                var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create())
                var canvas = page.canvas
                var cursorY = MARGIN_TOP

            // Paint helpers
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                color = COLOR_BORDER
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_GRAPHITE_DARK
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_GRAPHITE_DARK
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }

            fun finishPageFooter(pCanvas: Canvas, pNum: Int) {
                strokePaint.color = COLOR_BORDER
                strokePaint.strokeWidth = 0.6f
                val lineY = pageH - MARGIN_BOTTOM + 6f
                pCanvas.drawLine(MARGIN_X, lineY, pageW - MARGIN_X, lineY, strokePaint)

                textPaint.color = COLOR_MUTED
                textPaint.textSize = 7.2f
                textPaint.textAlign = Paint.Align.LEFT
                pCanvas.drawText(
                    "Documento ejecutivo de solo lectura · Sin campos editables · Cero custodia de dinero · Construction Map Saltillo",
                    MARGIN_X,
                    lineY + 12f,
                    textPaint
                )
                textPaint.textAlign = Paint.Align.RIGHT
                pCanvas.drawText(
                    "${breakdown.folio} · ${format.name} · Pág. $pNum",
                    pageW - MARGIN_X,
                    lineY + 12f,
                    textPaint
                )
                textPaint.textAlign = Paint.Align.LEFT
            }

            fun startNewContinuationPage(): Float {
                finishPageFooter(canvas, pageNumber)
                doc.finishPage(page)
                pageNumber += 1
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create())
                canvas = page.canvas

                // Compact running header inside safe margins
                fillPaint.color = COLOR_GRAPHITE
                canvas.drawRoundRect(RectF(MARGIN_X, MARGIN_TOP, pageW - MARGIN_X, MARGIN_TOP + 30f), 5f, 5f, fillPaint)
                fillPaint.color = COLOR_COPPER
                canvas.drawRect(MARGIN_X, MARGIN_TOP + 27f, pageW - MARGIN_X, MARGIN_TOP + 30f, fillPaint)

                boldPaint.color = COLOR_WHITE
                boldPaint.textSize = 8.5f
                boldPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(
                    "${contractor?.businessName ?: "Construction Map Saltillo"} · Cotización Ejecutiva",
                    MARGIN_X + 10f,
                    MARGIN_TOP + 18f,
                    boldPaint
                )
                textPaint.color = Color.parseColor("#CFD6DE")
                textPaint.textSize = 7.5f
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(
                    "Folio: ${breakdown.folio} · Hash: ${breakdown.verificationHash}",
                    pageW - MARGIN_X - 10f,
                    MARGIN_TOP + 18f,
                    textPaint
                )
                textPaint.textAlign = Paint.Align.LEFT
                return MARGIN_TOP + 44f
            }

            // ============ PAGE 1: EXECUTIVE HEADER ============
            val headerH = 92f
            val headerRect = RectF(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + headerH)
            fillPaint.color = COLOR_GRAPHITE
            canvas.drawRoundRect(headerRect, 8f, 8f, fillPaint)
            // Bottom copper bar clipped gently inside header width
            fillPaint.color = COLOR_COPPER
            canvas.drawRect(MARGIN_X + 2f, cursorY + headerH - 4f, pageW - MARGIN_X - 2f, cursorY + headerH, fillPaint)

            // Uncropped Logo container (safe inner padding)
            val logoBox = RectF(MARGIN_X + 12f, cursorY + 14f, MARGIN_X + 68f, cursorY + 70f)
            fillPaint.color = COLOR_WHITE
            canvas.drawRoundRect(logoBox, 8f, 8f, fillPaint)
            val logoBitmap = loadSafeBitmap(context, logoPhotoUri, maxPx = 220)
            if (logoBitmap != null) {
                drawBitmapFitCenter(canvas, logoBitmap, RectF(logoBox.left + 4f, logoBox.top + 4f, logoBox.right - 4f, logoBox.bottom - 4f))
                logoBitmap.recycle()
            } else {
                drawMonogramLogo(canvas, logoBox, contractor?.businessName ?: "CM", fillPaint, boldPaint)
            }

            // Business info column
            val infoX = logoBox.right + 12f
            val infoMaxW = (pageW - MARGIN_X - 174f) - infoX
            boldPaint.color = COLOR_WHITE
            boldPaint.textSize = 13f
            boldPaint.textAlign = Paint.Align.LEFT
            val bizName = contractor?.businessName?.ifBlank { "Profesional Construction Map" } ?: "Profesional Construction Map"
            canvas.drawText(ellipsize(bizName, boldPaint, infoMaxW), infoX, cursorY + 26f, boldPaint)

            textPaint.color = Color.parseColor("#E8A36D")
            textPaint.textSize = 8.5f
            val specialty = contractor?.trade?.label ?: "Construcción y Remodelación"
            canvas.drawText("Especialidad: $specialty", infoX, cursorY + 41f, textPaint)

            textPaint.color = Color.parseColor("#DCE2E8")
            textPaint.textSize = 8f
            val phoneStr = contractor?.phone?.ifBlank { "Saltillo, Coah." } ?: "844 000 0000"
            val waStr = contractor?.whatsappDigits?.ifBlank { "" }?.let { " · WA: $it" } ?: ""
            canvas.drawText(ellipsize("Tel: $phoneStr$waStr", textPaint, infoMaxW), infoX, cursorY + 55f, textPaint)
            canvas.drawText(
                ellipsize("Saltillo, Coahuila · Zona base: ${contractor?.zoneName ?: draft.zoneName}", textPaint, infoMaxW),
                infoX,
                cursorY + 68f,
                textPaint
            )

            // Right metadata verification box (Folio / Hash / Date / Validity)
            val metaBox = RectF(pageW - MARGIN_X - 162f, cursorY + 11f, pageW - MARGIN_X - 12f, cursorY + headerH - 12f)
            fillPaint.color = Color.parseColor("#2A333D")
            canvas.drawRoundRect(metaBox, 6f, 6f, fillPaint)
            strokePaint.color = COLOR_COPPER
            strokePaint.strokeWidth = 0.7f
            canvas.drawRoundRect(metaBox, 6f, 6f, strokePaint)

            textPaint.color = Color.parseColor("#F5C49E")
            textPaint.textSize = 6.8f
            canvas.drawText("FOLIO EJECUTIVO", metaBox.left + 8f, metaBox.top + 12f, textPaint)
            boldPaint.color = COLOR_WHITE
            boldPaint.textSize = 9.5f
            canvas.drawText(breakdown.folio, metaBox.left + 8f, metaBox.top + 23f, boldPaint)

            textPaint.color = Color.parseColor("#B5BDC7")
            textPaint.textSize = 6.8f
            canvas.drawText("HASH VERIFICACIÓN: ${breakdown.verificationHash}", metaBox.left + 8f, metaBox.top + 36f, textPaint)
            canvas.drawText("EMISIÓN: $issueDate", metaBox.left + 8f, metaBox.top + 48f, textPaint)
            canvas.drawText("VIGENCIA: $validUntil (${draft.validityDays} días)", metaBox.left + 8f, metaBox.top + 60f, textPaint)

            cursorY += headerH + 12f

            // Project & Client summary box
            val projBoxH = 48f
            val projBox = RectF(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + projBoxH)
            fillPaint.color = COLOR_STONE
            canvas.drawRoundRect(projBox, 6f, 6f, fillPaint)
            strokePaint.color = COLOR_BORDER
            strokePaint.strokeWidth = 0.8f
            canvas.drawRoundRect(projBox, 6f, 6f, strokePaint)

            textPaint.color = COLOR_COPPER
            textPaint.textSize = 7f
            canvas.drawText("COTIZACIÓN DE OBRA · SOLO LECTURA (SIN MÁRGENES PRIVADOS)", MARGIN_X + 10f, cursorY + 13f, textPaint)
            boldPaint.color = COLOR_GRAPHITE_DARK
            boldPaint.textSize = 11.5f
            canvas.drawText(ellipsize(draft.projectTitle, boldPaint, contentW - 150f), MARGIN_X + 10f, cursorY + 27f, boldPaint)
            textPaint.color = COLOR_MUTED
            textPaint.textSize = 8f
            canvas.drawText(
                ellipsize("Cliente: ${draft.clientName} · Col. ${draft.zoneName}, Saltillo · Estado: ${draft.approvalStatus.label}", textPaint, contentW - 150f),
                MARGIN_X + 10f,
                cursorY + 40f,
                textPaint
            )

            // Honest seal badge on right
            val sealW = 122f
            val sealRect = RectF(pageW - MARGIN_X - sealW - 8f, cursorY + 13f, pageW - MARGIN_X - 8f, cursorY + 35f)
            fillPaint.color = if (breakdown.honestSealActive) COLOR_EMERALD_LIGHT else COLOR_AMBER_LIGHT
            canvas.drawRoundRect(sealRect, 11f, 11f, fillPaint)
            boldPaint.color = if (breakdown.honestSealActive) COLOR_EMERALD else COLOR_AMBER
            boldPaint.textSize = 7.4f
            boldPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(
                if (breakdown.honestSealActive) "✓ SELLO HONESTO ACTIVO" else "REVISIÓN DE CANDIDATOS",
                sealRect.centerX(),
                sealRect.centerY() + 2.5f,
                boldPaint
            )
            boldPaint.textAlign = Paint.Align.LEFT

            cursorY += projBoxH + 14f

            // ============ CLEAN LINE-ITEM TABLE (NO PRIVATE MARGINS) ============
            boldPaint.color = COLOR_GRAPHITE_DARK
            boldPaint.textSize = 9.5f
            canvas.drawText("1. Desglose de Partidas (Precios Integrados MXN)", MARGIN_X, cursorY + 10f, boldPaint)
            cursorY += 16f

            val colIdxW = 24f
            val colQtyW = 68f
            val colUnitW = 84f
            val colTotW = 86f
            val colDescW = contentW - colIdxW - colQtyW - colUnitW - colTotW

            val xIdx = MARGIN_X
            val xDesc = xIdx + colIdxW
            val xQty = xDesc + colDescW
            val xUnit = xQty + colQtyW
            val xTot = xUnit + colUnitW

            fun drawTableHeader(y: Float): Float {
                fillPaint.color = COLOR_GRAPHITE
                canvas.drawRoundRect(RectF(MARGIN_X, y, pageW - MARGIN_X, y + 20f), 4f, 4f, fillPaint)
                boldPaint.color = COLOR_WHITE
                boldPaint.textSize = 7.5f
                boldPaint.textAlign = Paint.Align.CENTER
                canvas.drawText("#", xIdx + colIdxW / 2f, y + 13f, boldPaint)
                boldPaint.textAlign = Paint.Align.LEFT
                canvas.drawText("CONCEPTO / MATERIAL INCLUIDO", xDesc + 4f, y + 13f, boldPaint)
                boldPaint.textAlign = Paint.Align.CENTER
                canvas.drawText("CANT.", xQty + colQtyW / 2f, y + 13f, boldPaint)
                boldPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText("P.U. INT.", xUnit + colUnitW - 6f, y + 13f, boldPaint)
                canvas.drawText("IMPORTE", xTot + colTotW - 6f, y + 13f, boldPaint)
                boldPaint.textAlign = Paint.Align.LEFT
                return y + 22f
            }

            cursorY = drawTableHeader(cursorY)

            if (breakdown.rows.isEmpty()) {
                fillPaint.color = COLOR_ZEBRA
                canvas.drawRect(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + 26f, fillPaint)
                textPaint.color = COLOR_MUTED
                textPaint.textSize = 8f
                canvas.drawText("Sin partidas cargadas en el borrador.", MARGIN_X + 10f, cursorY + 16f, textPaint)
                cursorY += 30f
            } else {
                breakdown.rows.forEachIndexed { idx, row ->
                    boldPaint.textSize = 8f
                    val titleLines = wrapText(row.concept, boldPaint, colDescW - 10f).take(2)
                    val matLine = if (row.materialBrand.isNotBlank()) "Material ref.: ${row.materialBrand}" else ""
                    val rowH = (titleLines.size * 10.5f) + (if (matLine.isNotEmpty()) 11f else 2f) + 10f

                    if (cursorY + rowH > maxY) {
                        cursorY = startNewContinuationPage()
                        cursorY = drawTableHeader(cursorY)
                    }

                    if (idx % 2 == 1) {
                        fillPaint.color = COLOR_ZEBRA
                        canvas.drawRect(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + rowH, fillPaint)
                    }
                    strokePaint.color = COLOR_BORDER
                    strokePaint.strokeWidth = 0.45f
                    canvas.drawLine(MARGIN_X, cursorY + rowH, pageW - MARGIN_X, cursorY + rowH, strokePaint)

                    textPaint.color = COLOR_MUTED
                    textPaint.textSize = 7.8f
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText("${row.index}", xIdx + colIdxW / 2f, cursorY + 14f, textPaint)

                    boldPaint.color = COLOR_GRAPHITE_DARK
                    boldPaint.textSize = 8f
                    boldPaint.textAlign = Paint.Align.LEFT
                    var ty = cursorY + 13f
                    titleLines.forEach { lineTxt ->
                        canvas.drawText(lineTxt, xDesc + 4f, ty, boldPaint)
                        ty += 10.5f
                    }
                    if (matLine.isNotEmpty()) {
                        textPaint.color = COLOR_MUTED
                        textPaint.textSize = 6.9f
                        textPaint.textAlign = Paint.Align.LEFT
                        canvas.drawText(ellipsize(matLine, textPaint, colDescW - 10f), xDesc + 4f, ty, textPaint)
                    }

                    textPaint.color = COLOR_GRAPHITE_DARK
                    textPaint.textSize = 7.8f
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(row.quantityLabel, xQty + colQtyW / 2f, cursorY + 14f, textPaint)

                    textPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(formatMxnCompact(row.integratedUnitMxn), xUnit + colUnitW - 6f, cursorY + 14f, textPaint)

                    boldPaint.color = COLOR_GRAPHITE_DARK
                    boldPaint.textSize = 8f
                    boldPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(formatMxnCompact(row.integratedTotalMxn), xTot + colTotW - 6f, cursorY + 14f, boldPaint)
                    boldPaint.textAlign = Paint.Align.LEFT
                    textPaint.textAlign = Paint.Align.LEFT

                    cursorY += rowH
                }
            }

            cursorY += 12f

            // Check if totals + milestones fit; otherwise paginate gracefully
            val neededTotalsAndMilestones = 175f
            if (cursorY + neededTotalsAndMilestones > maxY) {
                cursorY = startNewContinuationPage()
            }

            // ============ TOTALS & VISIT BONUS ============
            val noteBoxW = contentW * 0.50f - 8f
            val totBoxW = contentW * 0.50f - 4f
            val totBoxX = pageW - MARGIN_X - totBoxW
            val totBoxH = if (draft.includeIva) 100f else 84f

            // Left transparency note
            val noteRect = RectF(MARGIN_X, cursorY, MARGIN_X + noteBoxW, cursorY + totBoxH)
            fillPaint.color = COLOR_STONE
            canvas.drawRoundRect(noteRect, 6f, 6f, fillPaint)
            strokePaint.color = COLOR_BORDER
            strokePaint.strokeWidth = 0.6f
            canvas.drawRoundRect(noteRect, 6f, 6f, strokePaint)

            boldPaint.color = COLOR_GRAPHITE_DARK
            boldPaint.textSize = 7.6f
            canvas.drawText("Transparencia y Exclusiones", noteRect.left + 9f, noteRect.top + 14f, boldPaint)
            textPaint.color = COLOR_MUTED
            textPaint.textSize = 6.9f
            val exclText = "Precios unitarios integrados sin desglose de costos ni márgenes internos del profesional. Trabajos fuera de estas partidas requieren Anexo de Cambio de Alcance firmado. Sin custodia de dinero."
            var ny = noteRect.top + 27f
            wrapText(exclText, textPaint, noteBoxW - 18f).take(5).forEach { l ->
                canvas.drawText(l, noteRect.left + 9f, ny, textPaint)
                ny += 9.5f
            }

            // Right totals summary card
            val totRect = RectF(totBoxX, cursorY, pageW - MARGIN_X, cursorY + totBoxH)
            fillPaint.color = COLOR_WHITE
            canvas.drawRoundRect(totRect, 6f, 6f, fillPaint)
            strokePaint.color = COLOR_GRAPHITE
            strokePaint.strokeWidth = 0.8f
            canvas.drawRoundRect(totRect, 6f, 6f, strokePaint)

            var rY = totRect.top + 16f
            fun drawTotLine(label: String, value: String, valColor: Int) {
                textPaint.color = COLOR_MUTED
                textPaint.textSize = 7.8f
                textPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(label, totRect.left + 10f, rY, textPaint)
                boldPaint.color = valColor
                boldPaint.textSize = 8f
                boldPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(value, totRect.right - 10f, rY, boldPaint)
                boldPaint.textAlign = Paint.Align.LEFT
                rY += 15f
            }
            drawTotLine("Subtotal integrado", formatMxnCompact(breakdown.subtotalBeforeCreditMxn), COLOR_GRAPHITE_DARK)
            drawTotLine("Bonificación visita aplicada", "-${formatMxnCompact(breakdown.visitCreditMxn)}", COLOR_EMERALD)
            if (draft.includeIva) {
                drawTotLine("IVA (16%)", formatMxnCompact(breakdown.ivaAmountMxn), COLOR_GRAPHITE_DARK)
            }
            // Grand total bar
            val grandBar = RectF(totRect.left + 6f, totRect.bottom - 29f, totRect.right - 6f, totRect.bottom - 6f)
            fillPaint.color = COLOR_GRAPHITE
            canvas.drawRoundRect(grandBar, 4f, 4f, fillPaint)
            boldPaint.color = COLOR_WHITE
            boldPaint.textSize = 8f
            boldPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("TOTAL NETO", grandBar.left + 8f, grandBar.centerY() + 3f, boldPaint)
            boldPaint.color = Color.parseColor("#F5B076")
            boldPaint.textSize = 10f
            boldPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(formatMxn(breakdown.grandTotalMxn), grandBar.right - 8f, grandBar.centerY() + 3.5f, boldPaint)
            boldPaint.textAlign = Paint.Align.LEFT

            cursorY += totBoxH + 16f

            // ============ MILESTONES 30% / 40% / 30% ============
            boldPaint.color = COLOR_GRAPHITE_DARK
            boldPaint.textSize = 9.5f
            canvas.drawText("2. Esquema de Hitos de Pago (30% / 40% / 30%)", MARGIN_X, cursorY + 10f, boldPaint)
            cursorY += 16f

            val gap = 8f
            val cardW = (contentW - (gap * 2f)) / 3f
            val milestones = listOf(
                Triple("30% · INICIO", "Arranque y suministro", breakdown.milestone30StartMxn),
                Triple("40% · AVANCE", "Avance físico con foto", breakdown.milestone40ProgressMxn),
                Triple("30% · ENTREGA", "Cierre bilateral y fotos", breakdown.milestone30DeliveryMxn)
            )
            milestones.forEachIndexed { i, (pctTitle, sub, amount) ->
                val cx = MARGIN_X + i * (cardW + gap)
                val rect = RectF(cx, cursorY, cx + cardW, cursorY + 52f)
                fillPaint.color = COLOR_EMERALD_LIGHT
                canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
                strokePaint.color = COLOR_EMERALD
                strokePaint.strokeWidth = 0.6f
                canvas.drawRoundRect(rect, 6f, 6f, strokePaint)

                boldPaint.color = COLOR_EMERALD
                boldPaint.textSize = 7.4f
                canvas.drawText(pctTitle, cx + 8f, cursorY + 15f, boldPaint)
                textPaint.color = COLOR_MUTED
                textPaint.textSize = 6.9f
                canvas.drawText(sub, cx + 8f, cursorY + 26f, textPaint)
                boldPaint.color = COLOR_GRAPHITE_DARK
                boldPaint.textSize = 10f
                canvas.drawText(formatMxnCompact(amount), cx + 8f, cursorY + 43f, boldPaint)
            }

            // ============ PAGE 2: ANTES / PROPUESTA + BITÁCORA DIARIA ============
            cursorY = startNewContinuationPage()

            boldPaint.color = COLOR_GRAPHITE_DARK
            boldPaint.textSize = 10f
            canvas.drawText("3. Comparativa Visual · Antes / Propuesta", MARGIN_X, cursorY + 10f, boldPaint)
            cursorY += 16f

            val panelGap = 12f
            val panelW = (contentW - panelGap) / 2f
            val panelH = 186f

            drawComparisonPanel(
                context = context,
                canvas = canvas,
                bounds = RectF(MARGIN_X, cursorY, MARGIN_X + panelW, cursorY + panelH),
                badgeText = "ANTES",
                badgeBg = COLOR_STONE,
                badgeFg = COLOR_GRAPHITE_DARK,
                caption = draft.beforeLabel.ifBlank { "Estado actual del sitio" },
                photoUri = draft.beforePhotoUri,
                placeholderHint = "Fotografía inicial del sitio pendiente",
                fillPaint = fillPaint,
                strokePaint = strokePaint,
                boldPaint = boldPaint,
                textPaint = textPaint
            )

            drawComparisonPanel(
                context = context,
                canvas = canvas,
                bounds = RectF(MARGIN_X + panelW + panelGap, cursorY, pageW - MARGIN_X, cursorY + panelH),
                badgeText = "PROPUESTA",
                badgeBg = COLOR_COPPER_LIGHT,
                badgeFg = COLOR_COPPER,
                caption = draft.proposalLabel.ifBlank { "Propuesta técnica" },
                photoUri = draft.proposalPhotoUri,
                placeholderHint = "Imagen de propuesta técnica pendiente",
                fillPaint = fillPaint,
                strokePaint = strokePaint,
                boldPaint = boldPaint,
                textPaint = textPaint
            )

            cursorY += panelH + 18f

            // Bitácora Diaria de Obra
            boldPaint.color = COLOR_GRAPHITE_DARK
            boldPaint.textSize = 10f
            canvas.drawText(
                "4. Bitácora Diaria de Obra (${draft.dailyLogs.size} registro${if (draft.dailyLogs.size == 1) "" else "s"})",
                MARGIN_X,
                cursorY + 10f,
                boldPaint
            )
            cursorY += 16f

            if (draft.dailyLogs.isEmpty()) {
                val emptyBox = RectF(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + 46f)
                fillPaint.color = COLOR_STONE
                canvas.drawRoundRect(emptyBox, 6f, 6f, fillPaint)
                strokePaint.color = COLOR_BORDER
                strokePaint.strokeWidth = 0.7f
                canvas.drawRoundRect(emptyBox, 6f, 6f, strokePaint)
                textPaint.color = COLOR_MUTED
                textPaint.textSize = 8f
                canvas.drawText(
                    "Sin registros aún. El profesional puede documentar fecha, % avance, foto y nota diaria desde el Cotizador.",
                    emptyBox.left + 12f,
                    emptyBox.centerY() + 3f,
                    textPaint
                )
                cursorY += 56f
            } else {
                draft.dailyLogs.forEach { entry ->
                    val entryH = 62f
                    if (cursorY + entryH > maxY) {
                        cursorY = startNewContinuationPage()
                        boldPaint.color = COLOR_GRAPHITE_DARK
                        boldPaint.textSize = 9.5f
                        canvas.drawText("4. Bitácora Diaria de Obra (continuación)", MARGIN_X, cursorY + 10f, boldPaint)
                        cursorY += 16f
                    }
                    drawDailyLogCard(
                        context = context,
                        canvas = canvas,
                        bounds = RectF(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + entryH),
                        entry = entry,
                        fillPaint = fillPaint,
                        strokePaint = strokePaint,
                        boldPaint = boldPaint,
                        textPaint = textPaint
                    )
                    cursorY += entryH + 7f
                }
            }

            cursorY += 12f

            // Compact Delivery Checklist summary on page 2+
            if (draft.lines.isNotEmpty()) {
                val neededChecklist = 28f + (draft.lines.size.coerceAtMost(4) * 18f)
                if (cursorY + neededChecklist > maxY) {
                    cursorY = startNewContinuationPage()
                }
                boldPaint.color = COLOR_GRAPHITE_DARK
                boldPaint.textSize = 10f
                canvas.drawText(
                    "5. Resumen de Checklist de Entrega (${draft.completedDeliveriesCount}/${draft.lines.size} con foto final)",
                    MARGIN_X,
                    cursorY + 10f,
                    boldPaint
                )
                cursorY += 16f

                draft.lines.forEach { line ->
                    val rowH = 19f
                    if (cursorY + rowH > maxY) {
                        cursorY = startNewContinuationPage()
                    }
                    fillPaint.color = if (line.isDeliveryComplete) COLOR_EMERALD_LIGHT else COLOR_ZEBRA
                    canvas.drawRoundRect(RectF(MARGIN_X, cursorY, pageW - MARGIN_X, cursorY + rowH - 2f), 4f, 4f, fillPaint)
                    textPaint.color = COLOR_GRAPHITE_DARK
                    textPaint.textSize = 7.6f
                    textPaint.textAlign = Paint.Align.LEFT
                    canvas.drawText(
                        ellipsize("${line.concept} (${line.quantity.toInt()} ${line.unit})", textPaint, contentW - 150f),
                        MARGIN_X + 8f,
                        cursorY + 11.5f,
                        textPaint
                    )
                    boldPaint.color = if (line.isDeliveryComplete) COLOR_EMERALD else COLOR_MUTED
                    boldPaint.textSize = 7.2f
                    boldPaint.textAlign = Paint.Align.RIGHT
                    val statusLbl = when {
                        line.isDeliveryComplete -> "✓ Entregada con foto"
                        line.deliveryChecked -> "Marcada · falta foto"
                        else -> "Pendiente"
                    }
                    canvas.drawText(statusLbl, pageW - MARGIN_X - 8f, cursorY + 11.5f, boldPaint)
                    boldPaint.textAlign = Paint.Align.LEFT
                    cursorY += rowH
                }
            }

            finishPageFooter(canvas, pageNumber)
            doc.finishPage(page)

            FileOutputStream(outFile).use { fos ->
                doc.writeTo(fos)
                fos.flush()
            }

            GeneratedPdfResult(
                file = outFile,
                pageCount = pageNumber,
                format = format,
                folio = breakdown.folio,
                verificationHash = breakdown.verificationHash,
                fileSizeBytes = outFile.length(),
                issueDateLabel = issueDate,
                validUntilLabel = validUntil
            )
            } finally {
                runCatching { doc.close() }
            }
        }
        nativeResult.getOrElse {
            generatePurePdf14(
                outFile = outFile,
                draft = draft,
                contractor = contractor,
                breakdown = breakdown,
                format = format,
                issueDate = issueDate,
                validUntil = validUntil
            )
        }
    }

    /**
     * Pure-Kotlin read-only multi-page PDF 1.4 generator (no editable AcroForm fields)
     * used as a seamless fallback when the runtime lacks native Skia PdfDocument support
     * (e.g., restricted JVM/headless/WebView environments).
     */
    private fun generatePurePdf14(
        outFile: File,
        draft: QuoteDraft,
        contractor: ContractorProfile?,
        breakdown: ExecutiveQuoteBreakdown,
        format: PdfPaperFormat,
        issueDate: String,
        validUntil: String
    ): GeneratedPdfResult {
        val pageW = format.widthPt
        val pageH = format.heightPt
        val marginX = MARGIN_X.toInt()
        val usableW = pageW - (marginX * 2)

        fun esc(raw: String): String {
            val sanitized = raw
                .replace("✓", "OK")
                .replace("⚠", "!")
                .replace("×", "x")
                .replace("·", "-")
                .replace("—", "-")
                .replace("–", "-")
                .replace("…", "...")
            val sb = StringBuilder()
            for (ch in sanitized) {
                when (ch) {
                    '\\' -> sb.append("\\\\")
                    '(' -> sb.append("\\(")
                    ')' -> sb.append("\\)")
                    '\n', '\r', '\t' -> sb.append(' ')
                    else -> {
                        if (ch.code in 32..126 || ch.code in 160..255) {
                            sb.append(ch)
                        } else {
                            sb.append('?')
                        }
                    }
                }
            }
            return sb.toString()
        }

        // Helper to emit styled vector boxes & text onto a page stream
        val pageStreams = mutableListOf<String>()

        // Page 1: Header, Project Box, Clean Table, Totals + Visit Bonus, Milestones 30/40/30
        val p1 = StringBuilder()
        var y = pageH - 40 // PDF Y-axis originates at bottom-left
        // Graphite Header Box
        val hHeight = 86
        p1.append("0.118 0.145 0.176 rg $marginX ${y - hHeight} $usableW $hHeight re f\n")
        // Copper Accent Bar
        p1.append("0.784 0.427 0.176 rg $marginX ${y - hHeight} $usableW 4 re f\n")
        // Logo emblem box
        p1.append("1 1 1 rg ${marginX + 12} ${y - 66} 46 46 re f\n")
        val bizName = contractor?.businessName?.ifBlank { "Construction Map" } ?: "Construction Map"
        val initials = bizName.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifBlank { "CM" }
        p1.append("0.784 0.427 0.176 rg BT /F2 15 Tf ${marginX + 23} ${y - 49} Td (${esc(initials)}) Tj ET\n")

        // Business Name, Specialty, Phone/WA
        p1.append("1 1 1 rg BT /F2 12 Tf ${marginX + 68} ${y - 26} Td (${esc(bizName.take(36))}) Tj ET\n")
        p1.append("0.91 0.64 0.43 rg BT /F1 8.5 Tf ${marginX + 68} ${y - 40} Td (${esc("Especialidad: ${contractor?.trade?.label ?: "Construccion"}")}) Tj ET\n")
        p1.append("0.86 0.89 0.91 rg BT /F1 8 Tf ${marginX + 68} ${y - 53} Td (${esc("Tel: ${contractor?.phone ?: "844 000 0000"} WA: ${contractor?.whatsappDigits ?: ""}")}) Tj ET\n")
        p1.append("0.86 0.89 0.91 rg BT /F1 7.5 Tf ${marginX + 68} ${y - 66} Td (${esc("Saltillo, Coahuila - Zona: ${contractor?.zoneName ?: draft.zoneName}")}) Tj ET\n")

        // Folio / Hash / Date / Validity (right-aligned info block)
        val metaX = pageW - marginX - 156
        p1.append("0.165 0.20 0.24 rg $metaX ${y - hHeight + 10} 146 ${hHeight - 20} re f\n")
        p1.append("0.96 0.77 0.62 rg BT /F2 7 Tf ${metaX + 8} ${y - 22} Td (FOLIO: ${esc(breakdown.folio)}) Tj ET\n")
        p1.append("0.82 0.85 0.88 rg BT /F1 6.8 Tf ${metaX + 8} ${y - 34} Td (HASH: ${esc(breakdown.verificationHash)}) Tj ET\n")
        p1.append("0.82 0.85 0.88 rg BT /F1 6.8 Tf ${metaX + 8} ${y - 46} Td (EMISION: ${esc(issueDate)}) Tj ET\n")
        p1.append("0.82 0.85 0.88 rg BT /F1 6.8 Tf ${metaX + 8} ${y - 58} Td (VIGENCIA: ${esc(validUntil)} \\(${draft.validityDays} d\\)) Tj ET\n")

        y -= hHeight + 16
        // Project Summary Strip
        p1.append("0.965 0.961 0.945 rg $marginX ${y - 44} $usableW 44 re f\n")
        p1.append("0.835 0.82 0.78 RG 0.7 w $marginX ${y - 44} $usableW 44 re S\n")
        p1.append("0.784 0.427 0.176 rg BT /F2 7 Tf ${marginX + 10} ${y - 13} Td (COTIZACION EJECUTIVA DE SOLO LECTURA - SIN MARGENES PRIVADOS) Tj ET\n")
        p1.append("0.094 0.11 0.125 rg BT /F2 11 Tf ${marginX + 10} ${y - 27} Td (${esc(draft.projectTitle.take(64))}) Tj ET\n")
        p1.append("0.35 0.39 0.44 rg BT /F1 8 Tf ${marginX + 10} ${y - 38} Td (${esc("Cliente: ${draft.clientName} - Col. ${draft.zoneName}, Saltillo - ${draft.approvalStatus.label}")}) Tj ET\n")

        y -= 62
        // Section 1: Clean Table (NO private margins)
        p1.append("0.094 0.11 0.125 rg BT /F2 9.5 Tf $marginX $y Td (1. Desglose de Partidas \\(Precios Integrados MXN\\)) Tj ET\n")
        y -= 10
        p1.append("0.118 0.145 0.176 rg $marginX ${y - 18} $usableW 18 re f\n")
        p1.append("1 1 1 rg BT /F2 7.5 Tf ${marginX + 8} ${y - 12} Td (#  CONCEPTO / MATERIAL) Tj ET\n")
        p1.append("1 1 1 rg BT /F2 7.5 Tf ${pageW - marginX - 185} ${y - 12} Td (CANT.) Tj ET\n")
        p1.append("1 1 1 rg BT /F2 7.5 Tf ${pageW - marginX - 125} ${y - 12} Td (P.U. INT.) Tj ET\n")
        p1.append("1 1 1 rg BT /F2 7.5 Tf ${pageW - marginX - 60} ${y - 12} Td (IMPORTE) Tj ET\n")
        y -= 20

        breakdown.rows.take(12).forEachIndexed { idx, row ->
            val rH = 26
            if (idx % 2 == 1) {
                p1.append("0.973 0.969 0.957 rg $marginX ${y - rH} $usableW $rH re f\n")
            }
            p1.append("0.094 0.11 0.125 rg BT /F2 7.8 Tf ${marginX + 8} ${y - 11} Td (${row.index}. ${esc(row.concept.take(48))}) Tj ET\n")
            p1.append("0.35 0.39 0.44 rg BT /F1 6.8 Tf ${marginX + 18} ${y - 21} Td (Mat: ${esc(row.materialBrand.take(42))}) Tj ET\n")
            p1.append("0.094 0.11 0.125 rg BT /F1 7.6 Tf ${pageW - marginX - 185} ${y - 13} Td (${esc(row.quantityLabel)}) Tj ET\n")
            p1.append("0.094 0.11 0.125 rg BT /F1 7.6 Tf ${pageW - marginX - 125} ${y - 13} Td (${esc(formatMxnCompact(row.integratedUnitMxn))}) Tj ET\n")
            p1.append("0.094 0.11 0.125 rg BT /F2 7.8 Tf ${pageW - marginX - 68} ${y - 13} Td (${esc(formatMxnCompact(row.integratedTotalMxn))}) Tj ET\n")
            p1.append("0.835 0.82 0.78 RG 0.4 w $marginX ${y - rH} m ${pageW - marginX} ${y - rH} l S\n")
            y -= rH
        }

        y -= 18
        // Totals Box
        val tBoxW = 240
        val tBoxX = pageW - marginX - tBoxW
        val tBoxH = if (draft.includeIva) 86 else 72
        p1.append("0.965 0.961 0.945 rg $tBoxX ${y - tBoxH} $tBoxW $tBoxH re f\n")
        p1.append("0.118 0.145 0.176 RG 0.8 w $tBoxX ${y - tBoxH} $tBoxW $tBoxH re S\n")
        p1.append("0.35 0.39 0.44 rg BT /F1 7.8 Tf ${tBoxX + 10} ${y - 15} Td (Subtotal integrado:) Tj ET\n")
        p1.append("0.094 0.11 0.125 rg BT /F2 8 Tf ${tBoxX + 148} ${y - 15} Td (${esc(formatMxnCompact(breakdown.subtotalBeforeCreditMxn))}) Tj ET\n")
        p1.append("0.051 0.478 0.337 rg BT /F1 7.8 Tf ${tBoxX + 10} ${y - 30} Td (Bonificacion visita:) Tj ET\n")
        p1.append("0.051 0.478 0.337 rg BT /F2 8 Tf ${tBoxX + 148} ${y - 30} Td (-${esc(formatMxnCompact(breakdown.visitCreditMxn))}) Tj ET\n")
        var totOffset = 44
        if (draft.includeIva) {
            p1.append("0.35 0.39 0.44 rg BT /F1 7.8 Tf ${tBoxX + 10} ${y - 44} Td (IVA 16%:) Tj ET\n")
            p1.append("0.094 0.11 0.125 rg BT /F2 8 Tf ${tBoxX + 148} ${y - 44} Td (${esc(formatMxnCompact(breakdown.ivaAmountMxn))}) Tj ET\n")
            totOffset = 58
        }
        p1.append("0.118 0.145 0.176 rg ${tBoxX + 6} ${y - tBoxH + 6} ${tBoxW - 12} 22 re f\n")
        p1.append("1 1 1 rg BT /F2 8 Tf ${tBoxX + 14} ${y - tBoxH + 14} Td (TOTAL NETO:) Tj ET\n")
        p1.append("0.96 0.69 0.46 rg BT /F2 9.5 Tf ${tBoxX + 120} ${y - tBoxH + 14} Td (${esc(formatMxn(breakdown.grandTotalMxn))}) Tj ET\n")

        y -= tBoxH + 22
        // Milestones 30% / 40% / 30%
        p1.append("0.094 0.11 0.125 rg BT /F2 9.5 Tf $marginX $y Td (2. Hitos de Pago \\(30% / 40% / 30%\\)) Tj ET\n")
        y -= 10
        val mGap = 8
        val mW = (usableW - mGap * 2) / 3
        listOf(
            "30% INICIO" to breakdown.milestone30StartMxn,
            "40% AVANCE" to breakdown.milestone40ProgressMxn,
            "30% ENTREGA" to breakdown.milestone30DeliveryMxn
        ).forEachIndexed { idx, (label, amount) ->
            val mx = marginX + idx * (mW + mGap)
            p1.append("0.882 0.957 0.925 rg $mx ${y - 44} $mW 44 re f\n")
            p1.append("0.051 0.478 0.337 RG 0.6 w $mx ${y - 44} $mW 44 re S\n")
            p1.append("0.051 0.478 0.337 rg BT /F2 7.6 Tf ${mx + 8} ${y - 16} Td (${esc(label)}) Tj ET\n")
            p1.append("0.094 0.11 0.125 rg BT /F2 9.5 Tf ${mx + 8} ${y - 33} Td (${esc(formatMxnCompact(amount))}) Tj ET\n")
        }

        // Footer P1
        p1.append("0.835 0.82 0.78 RG 0.5 w $marginX 46 m ${pageW - marginX} 46 l S\n")
        p1.append("0.35 0.39 0.44 rg BT /F1 7 Tf $marginX 34 Td (Documento ejecutivo de solo lectura - Sin campos editables - Construction Map Saltillo) Tj ET\n")
        p1.append("0.35 0.39 0.44 rg BT /F1 7 Tf ${pageW - marginX - 92} 34 Td (${esc(breakdown.folio)} - Pag. 1/2) Tj ET\n")
        pageStreams.add(p1.toString())

        // Page 2: Comparativa Antes / Propuesta + Bitácora Diaria + Checklist
        val p2 = StringBuilder()
        var y2 = pageH - 40
        p2.append("0.118 0.145 0.176 rg $marginX ${y2 - 28} $usableW 28 re f\n")
        p2.append("0.784 0.427 0.176 rg $marginX ${y2 - 28} $usableW 3 re f\n")
        p2.append("1 1 1 rg BT /F2 8.5 Tf ${marginX + 10} ${y2 - 18} Td (${esc(bizName.take(36))} - Folio ${esc(breakdown.folio)} - Hash ${esc(breakdown.verificationHash)}) Tj ET\n")

        y2 -= 50
        p2.append("0.094 0.11 0.125 rg BT /F2 9.5 Tf $marginX $y2 Td (3. Comparativa Visual: Antes / Propuesta) Tj ET\n")
        y2 -= 10
        val cGap = 12
        val cW = (usableW - cGap) / 2
        val cH = 120
        listOf(
            Triple("ANTES", draft.beforeLabel.ifBlank { "Estado actual" }, draft.beforePhotoUri),
            Triple("PROPUESTA", draft.proposalLabel.ifBlank { "Propuesta tecnica" }, draft.proposalPhotoUri)
        ).forEachIndexed { idx, (tag, label, uri) ->
            val cx = marginX + idx * (cW + cGap)
            p2.append("0.965 0.961 0.945 rg $cx ${y2 - cH} $cW $cH re f\n")
            p2.append("0.835 0.82 0.78 RG 0.7 w $cx ${y2 - cH} $cW $cH re S\n")
            p2.append("0.784 0.427 0.176 rg BT /F2 8 Tf ${cx + 10} ${y2 - 18} Td (${esc(tag)}) Tj ET\n")
            p2.append("0.094 0.11 0.125 rg BT /F1 8 Tf ${cx + 10} ${y2 - 36} Td (${esc(label.take(40))}) Tj ET\n")
            val photoStatus = if (!uri.isNullOrBlank()) "Fotografia adjunta (sin recorte)" else "Fotografia pendiente"
            p2.append("0.35 0.39 0.44 rg BT /F1 7.2 Tf ${cx + 10} ${y2 - 58} Td (${esc(photoStatus)}) Tj ET\n")
        }

        y2 -= cH + 26
        p2.append("0.094 0.11 0.125 rg BT /F2 9.5 Tf $marginX $y2 Td (4. Bitacora Diaria de Obra \\(${draft.dailyLogs.size} registros\\)) Tj ET\n")
        y2 -= 12
        if (draft.dailyLogs.isEmpty()) {
            p2.append("0.965 0.961 0.945 rg $marginX ${y2 - 36} $usableW 36 re f\n")
            p2.append("0.35 0.39 0.44 rg BT /F1 7.8 Tf ${marginX + 10} ${y2 - 21} Td (Sin registros diarios todavia.) Tj ET\n")
            y2 -= 48
        } else {
            draft.dailyLogs.take(8).forEach { entry ->
                p2.append("0.965 0.961 0.945 rg $marginX ${y2 - 42} $usableW 42 re f\n")
                p2.append("0.835 0.82 0.78 RG 0.5 w $marginX ${y2 - 42} $usableW 42 re S\n")
                p2.append("0.094 0.11 0.125 rg BT /F2 8 Tf ${marginX + 10} ${y2 - 15} Td (${esc("${entry.dateLabel} - ${entry.progressPct}% avance")}) Tj ET\n")
                val hasPh = if (!entry.photoUri.isNullOrBlank()) "Foto OK" else "Foto pendiente"
                p2.append("0.051 0.478 0.337 rg BT /F1 7.2 Tf ${pageW - marginX - 72} ${y2 - 15} Td (${esc(hasPh)}) Tj ET\n")
                p2.append("0.35 0.39 0.44 rg BT /F1 7.4 Tf ${marginX + 10} ${y2 - 30} Td (${esc(entry.note.take(86))}) Tj ET\n")
                y2 -= 48
            }
        }

        y2 -= 14
        p2.append("0.094 0.11 0.125 rg BT /F2 9.5 Tf $marginX $y2 Td (5. Checklist de Entrega \\(${draft.completedDeliveriesCount}/${draft.lines.size} con foto final\\)) Tj ET\n")
        y2 -= 12
        draft.lines.take(8).forEach { line ->
            val st = when {
                line.isDeliveryComplete -> "Entregada con foto"
                line.deliveryChecked -> "Marcada - falta foto"
                else -> "Pendiente"
            }
            p2.append("0.094 0.11 0.125 rg BT /F1 7.6 Tf ${marginX + 6} ${y2 - 10} Td (${esc("${line.concept.take(46)} (${line.quantity.toInt()} ${line.unit})")}) Tj ET\n")
            p2.append("0.051 0.478 0.337 rg BT /F2 7.4 Tf ${pageW - marginX - 110} ${y2 - 10} Td (${esc(st)}) Tj ET\n")
            y2 -= 16
        }

        // Footer P2
        p2.append("0.835 0.82 0.78 RG 0.5 w $marginX 46 m ${pageW - marginX} 46 l S\n")
        p2.append("0.35 0.39 0.44 rg BT /F1 7 Tf $marginX 34 Td (Solo lectura - El texto de WhatsApp es unicamente acompanante del PDF real.) Tj ET\n")
        p2.append("0.35 0.39 0.44 rg BT /F1 7 Tf ${pageW - marginX - 92} 34 Td (${esc(breakdown.folio)} - Pag. 2/2) Tj ET\n")
        pageStreams.add(p2.toString())

        // Assemble valid PDF 1.4 binary with exact xref byte offsets
        val objects = mutableListOf<String>()
        // 1: Catalog, 2: Pages, 3: Helvetica, 4: Helvetica-Bold
        val kidsRefs = pageStreams.indices.joinToString(" ") { "${5 + it * 2} 0 R" }
        objects.add("<< /Type /Catalog /Pages 2 0 R >>")
        objects.add("<< /Type /Pages /Kids [ $kidsRefs ] /Count ${pageStreams.size} >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")

        pageStreams.forEachIndexed { idx, stream ->
            val contentBytes = stream.toByteArray(Charsets.ISO_8859_1)
            val contentObjNum = 6 + idx * 2
            objects.add(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageW $pageH] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> " +
                    "/Contents $contentObjNum 0 R >>"
            )
            objects.add("<< /Length ${contentBytes.size} >>\nstream\n$stream\nendstream")
        }

        val outBytes = java.io.ByteArrayOutputStream()
        fun writeAscii(s: String) = outBytes.write(s.toByteArray(Charsets.ISO_8859_1))

        writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        val offsets = IntArray(objects.size + 1)
        objects.forEachIndexed { i, body ->
            val objNum = i + 1
            offsets[objNum] = outBytes.size()
            writeAscii("$objNum 0 obj\n$body\nendobj\n")
        }
        val xrefStart = outBytes.size()
        writeAscii("xref\n0 ${objects.size + 1}\n")
        writeAscii("0000000000 65535 f \n")
        for (objNum in 1..objects.size) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[objNum]))
        }
        writeAscii(
            "trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\n" +
                "startxref\n$xrefStart\n%%EOF\n"
        )

        FileOutputStream(outFile).use { fos ->
            fos.write(outBytes.toByteArray())
            fos.flush()
        }

        return GeneratedPdfResult(
            file = outFile,
            pageCount = pageStreams.size,
            format = format,
            folio = breakdown.folio,
            verificationHash = breakdown.verificationHash,
            fileSizeBytes = outFile.length(),
            issueDateLabel = issueDate,
            validUntilLabel = validUntil
        )
    }

    private fun drawMonogramLogo(
        canvas: Canvas,
        box: RectF,
        businessName: String,
        fillPaint: Paint,
        boldPaint: Paint
    ) {
        fillPaint.color = COLOR_COPPER_LIGHT
        canvas.drawRoundRect(
            RectF(box.left + 4f, box.top + 4f, box.right - 4f, box.bottom - 4f),
            6f,
            6f,
            fillPaint
        )
        val initials = businessName
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "CM" }
        boldPaint.color = COLOR_COPPER
        boldPaint.textSize = 18f
        boldPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(initials, box.centerX(), box.centerY() + 6f, boldPaint)
        boldPaint.textAlign = Paint.Align.LEFT
    }

    private fun drawComparisonPanel(
        context: Context,
        canvas: Canvas,
        bounds: RectF,
        badgeText: String,
        badgeBg: Int,
        badgeFg: Int,
        caption: String,
        photoUri: String?,
        placeholderHint: String,
        fillPaint: Paint,
        strokePaint: Paint,
        boldPaint: Paint,
        textPaint: Paint
    ) {
        fillPaint.color = COLOR_WHITE
        canvas.drawRoundRect(bounds, 7f, 7f, fillPaint)
        strokePaint.color = COLOR_BORDER
        strokePaint.strokeWidth = 0.8f
        canvas.drawRoundRect(bounds, 7f, 7f, strokePaint)

        // Pill badge
        val badgeRect = RectF(bounds.left + 9f, bounds.top + 8f, bounds.left + 78f, bounds.top + 23f)
        fillPaint.color = badgeBg
        canvas.drawRoundRect(badgeRect, 7f, 7f, fillPaint)
        boldPaint.color = badgeFg
        boldPaint.textSize = 7f
        boldPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(badgeText, badgeRect.centerX(), badgeRect.centerY() + 2.5f, boldPaint)
        boldPaint.textAlign = Paint.Align.LEFT

        // Inner framed image area (proportional fitCenter, zero clipping)
        val imgRect = RectF(bounds.left + 9f, bounds.top + 29f, bounds.right - 9f, bounds.bottom - 28f)
        fillPaint.color = COLOR_STONE
        canvas.drawRoundRect(imgRect, 5f, 5f, fillPaint)
        val bmp = loadSafeBitmap(context, photoUri, maxPx = 420)
        if (bmp != null) {
            drawBitmapFitCenter(canvas, bmp, RectF(imgRect.left + 3f, imgRect.top + 3f, imgRect.right - 3f, imgRect.bottom - 3f))
            bmp.recycle()
        } else {
            // Subtle architectural blueprint grid placeholder
            strokePaint.color = COLOR_BORDER
            strokePaint.strokeWidth = 0.5f
            val path = Path().apply {
                moveTo(imgRect.left + 20f, imgRect.bottom - 22f)
                lineTo(imgRect.centerX(), imgRect.top + 28f)
                lineTo(imgRect.right - 20f, imgRect.bottom - 22f)
            }
            canvas.drawPath(path, strokePaint)
            textPaint.color = COLOR_MUTED
            textPaint.textSize = 7f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(placeholderHint, imgRect.centerX(), imgRect.bottom - 10f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }

        // Caption
        textPaint.color = COLOR_GRAPHITE_DARK
        textPaint.textSize = 7.6f
        canvas.drawText(
            ellipsize(caption, textPaint, bounds.width() - 18f),
            bounds.left + 9f,
            bounds.bottom - 11f,
            textPaint
        )
    }

    private fun drawDailyLogCard(
        context: Context,
        canvas: Canvas,
        bounds: RectF,
        entry: DailySiteLogEntry,
        fillPaint: Paint,
        strokePaint: Paint,
        boldPaint: Paint,
        textPaint: Paint
    ) {
        fillPaint.color = COLOR_WHITE
        canvas.drawRoundRect(bounds, 6f, 6f, fillPaint)
        strokePaint.color = COLOR_BORDER
        strokePaint.strokeWidth = 0.7f
        canvas.drawRoundRect(bounds, 6f, 6f, strokePaint)

        // Left thumbnail box
        val thumb = RectF(bounds.left + 7f, bounds.top + 7f, bounds.left + 69f, bounds.bottom - 7f)
        fillPaint.color = COLOR_STONE
        canvas.drawRoundRect(thumb, 4f, 4f, fillPaint)
        val bmp = loadSafeBitmap(context, entry.photoUri, maxPx = 180)
        if (bmp != null) {
            drawBitmapFitCenter(canvas, bmp, RectF(thumb.left + 2f, thumb.top + 2f, thumb.right - 2f, thumb.bottom - 2f))
            bmp.recycle()
        } else {
            textPaint.color = COLOR_MUTED
            textPaint.textSize = 6.5f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("Foto", thumb.centerX(), thumb.centerY() + 1f, textPaint)
            canvas.drawText("pendiente", thumb.centerX(), thumb.centerY() + 9f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }

        // Right metadata & note
        val rx = thumb.right + 10f
        val rw = bounds.right - rx - 10f
        boldPaint.color = COLOR_GRAPHITE_DARK
        boldPaint.textSize = 8f
        canvas.drawText(entry.dateLabel, rx, bounds.top + 16f, boldPaint)

        val pct = entry.progressPct.coerceIn(0, 100)
        boldPaint.color = COLOR_EMERALD
        boldPaint.textSize = 8f
        boldPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("$pct% avance", bounds.right - 10f, bounds.top + 16f, boldPaint)
        boldPaint.textAlign = Paint.Align.LEFT

        // Progress bar
        val barTop = bounds.top + 21f
        val barBg = RectF(rx, barTop, rx + rw, barTop + 5f)
        fillPaint.color = COLOR_STONE
        canvas.drawRoundRect(barBg, 2.5f, 2.5f, fillPaint)
        if (pct > 0) {
            fillPaint.color = COLOR_EMERALD
            canvas.drawRoundRect(RectF(rx, barTop, rx + rw * (pct / 100f), barTop + 5f), 2.5f, 2.5f, fillPaint)
        }

        textPaint.color = COLOR_MUTED
        textPaint.textSize = 7.4f
        var ny = bounds.top + 38f
        wrapText(entry.note.ifBlank { "Sin nota adicional." }, textPaint, rw).take(2).forEach { line ->
            canvas.drawText(line, rx, ny, textPaint)
            ny += 9.5f
        }
    }

    private fun loadSafeBitmap(context: Context, uriString: String?, maxPx: Int): Bitmap? {
        if (uriString.isNullOrBlank() || uriString.startsWith("blob:", ignoreCase = true)) return null
        return runCatching {
            val uri = Uri.parse(uriString)
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
            var sample = 1
            while ((boundsOpts.outWidth / sample) > maxPx || (boundsOpts.outHeight / sample) > maxPx) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        }.getOrNull()
    }

    private fun openStream(context: Context, uri: Uri) = runCatching {
        when (uri.scheme?.lowercase(Locale.US)) {
            "file" -> FileInputStream(File(uri.path.orEmpty()))
            "content" -> context.contentResolver.openInputStream(uri)
            null -> {
                val f = File(uri.toString())
                if (f.exists()) FileInputStream(f) else null
            }
            else -> null
        }
    }.getOrNull()

    private fun drawBitmapFitCenter(canvas: Canvas, bitmap: Bitmap, target: RectF) {
        val bw = bitmap.width.toFloat().coerceAtLeast(1f)
        val bh = bitmap.height.toFloat().coerceAtLeast(1f)
        val scale = minOf(target.width() / bw, target.height() / bh)
        val dw = bw * scale
        val dh = bh * scale
        val left = target.centerX() - dw / 2f
        val top = target.centerY() - dh / 2f
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + dw, top + dh), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var trimmed = text
        while (trimmed.length > 3 && paint.measureText("$trimmed…") > maxWidth) {
            trimmed = trimmed.dropLast(1)
        }
        return "$trimmed…"
    }

    /**
     * Short accompanying message for WhatsApp. The real document is the attached PDF file.
     */
    fun buildWhatsappAccompanimentText(
        draft: QuoteDraft,
        contractor: ContractorProfile?,
        breakdown: ExecutiveQuoteBreakdown,
        format: PdfPaperFormat
    ): String = buildString {
        appendLine("Hola ${draft.clientName}, te adjunto la cotización ejecutiva en PDF de solo lectura (${format.name}).")
        appendLine("Obra: ${draft.projectTitle} · Col. ${draft.zoneName}, Saltillo")
        contractor?.businessName?.takeIf { it.isNotBlank() }?.let { appendLine("Profesional: $it (${contractor.trade.label})") }
        appendLine("Folio: ${breakdown.folio} · Hash: ${breakdown.verificationHash}")
        appendLine("Total neto: ${formatMxn(breakdown.grandTotalMxn)} (Hitos: 30% / 40% / 30%)")
        append("Este mensaje solo acompaña al archivo PDF adjunto.")
    }

    fun openPdfOrFallback(context: Context, pdfFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun shareExecutivePdf(
        context: Context,
        pdfFile: File,
        accompanyingText: String
    ): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, accompanyingText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Compartir PDF Ejecutivo").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun printExecutivePdf(
        context: Context,
        pdfFile: File,
        jobName: String
    ): Boolean {
        return runCatching {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
            val adapter = object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder(pdfFile.name)
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    try {
                        FileInputStream(pdfFile).use { input ->
                            FileOutputStream(destination.fileDescriptor).use { output ->
                                val buf = ByteArray(8 * 1024)
                                var read: Int
                                while (input.read(buf).also { read = it } >= 0) {
                                    if (cancellationSignal?.isCanceled == true) {
                                        callback.onWriteCancelled()
                                        return
                                    }
                                    output.write(buf, 0, read)
                                }
                                output.flush()
                            }
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Throwable) {
                        callback.onWriteFailed(e.message ?: "Error al preparar impresión")
                    }
                }
            }
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            true
        }.getOrDefault(false)
    }
}
