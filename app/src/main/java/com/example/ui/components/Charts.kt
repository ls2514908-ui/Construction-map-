package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MonthlyMetric
import com.example.ui.theme.*
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RevenueBarChart(
    metrics: List<MonthlyMetric>,
    modifier: Modifier = Modifier
) {
    if (metrics.isEmpty()) return
    val maxVal = (metrics.maxOfOrNull { maxOf(it.quotedMxn, it.closedMxn) } ?: 1.0).coerceAtLeast(1.0)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Cotizado vs. Cerrado (MXN)",
                style = MaterialTheme.typography.titleSmall,
                color = GraphiteDeep
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChartLegendItem(GraphiteDeep.copy(alpha = 0.25f), "Cotizado")
                ChartLegendItem(CopperPrimary, "Cerrado")
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val w = size.width
            val h = size.height
            val slotW = w / metrics.size
            val barW = slotW * 0.28f

            // Baseline & mid guide lines
            for (line in 0..2) {
                val y = h * (line / 2f)
                drawLine(
                    color = SubtleOutline,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.5f
                )
            }

            metrics.forEachIndexed { idx, m ->
                val centerX = idx * slotW + slotW / 2f
                val qHeight = ((m.quotedMxn / maxVal) * (h - 12f)).toFloat().coerceAtLeast(6f)
                val cHeight = ((m.closedMxn / maxVal) * (h - 12f)).toFloat().coerceAtLeast(6f)

                drawRoundRect(
                    color = GraphiteDeep.copy(alpha = 0.22f),
                    topLeft = Offset(centerX - barW - 3f, h - qHeight),
                    size = Size(barW, qHeight),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = CopperPrimary,
                    topLeft = Offset(centerX + 3f, h - cHeight),
                    size = Size(barW, cHeight),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            metrics.forEach { m ->
                Text(
                    text = m.month,
                    style = MaterialTheme.typography.labelSmall,
                    color = GraphiteMuted
                )
            }
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(2.dp))
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
    }
}

@Composable
fun ReputationThermometer(
    rating: Double,
    quarantined: Boolean,
    modifier: Modifier = Modifier
) {
    val normalized = ((rating - 3.0) / 2.0).coerceIn(0.0, 1.0).toFloat()
    val gaugeColor = when {
        rating < 3.5 -> AlertCrimson
        rating < 4.0 || quarantined -> WarningAmber
        rating < 4.5 -> AgendaBlue
        else -> EmeraldVerified
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier.size(116.dp, 72.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 16f
                val arcSize = Size(size.width - stroke, (size.height - stroke / 2f) * 2f)
                val topLeft = Offset(stroke / 2f, stroke / 2f)

                drawArc(
                    color = SoftStoneSurface,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = gaugeColor,
                    startAngle = 180f,
                    sweepAngle = 180f * normalized,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                val angleRad = Math.toRadians((180.0 + 180.0 * normalized))
                val cx = size.width / 2f
                val cy = size.height - 4f
                val r = (size.width / 2f) - 22f
                val nx = cx + (r * cos(angleRad)).toFloat()
                val ny = cy + (r * sin(angleRad)).toFloat()
                drawLine(
                    color = GraphiteDeep,
                    start = Offset(cx, cy),
                    end = Offset(nx, ny),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = GraphiteDeep, radius = 7f, center = Offset(cx, cy))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Termómetro de Reputación",
                style = MaterialTheme.typography.titleSmall,
                color = GraphiteDeep
            )
            Text(
                text = String.format("%.2f ★", rating) + when {
                    rating < 3.5 -> " · Baja automática (< 3.5★)"
                    quarantined || rating < 4.0 -> " · En cuarentena (< 4.0★)"
                    rating >= 4.5 -> " · Prioridad en mapa 4.5★–5★"
                    else -> " · Estándar"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = gaugeColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Mínimo 4.5★ para aparecer en el filtro principal.",
                style = MaterialTheme.typography.labelSmall,
                color = GraphiteMuted
            )
        }
    }
}
