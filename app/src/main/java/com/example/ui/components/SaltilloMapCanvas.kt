package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AvailabilityStatus
import com.example.data.model.ContractorProfile
import com.example.data.model.SaltilloZone
import com.example.ui.theme.*

@Composable
fun SaltilloMapCanvas(
    zones: List<SaltilloZone>,
    contractors: List<ContractorProfile>,
    selectedContractorId: String,
    routeFromZoneId: String?,
    routeToZoneId: String?,
    isOfflineCached: Boolean,
    mapVersion: String,
    onContractorSelected: (ContractorProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "map_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )

    val fromZone = zones.firstOrNull { it.id == routeFromZoneId }
    val toZone = zones.firstOrNull { it.id == routeToZoneId }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(315.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, SubtleOutline, RoundedCornerShape(20.dp))
            .background(Color(0xFFECE9E1))
    ) {
        val widthDp = maxWidth
        val heightDp = maxHeight

        // Base cartographic architectural map of Saltillo, Coahuila
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Subtle desert/valley terrain wash
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFF2EFE8), Color(0xFFE7E3D8), Color(0xFFDFDAD0)),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )

            // Sierra de Zapalinamé subtle contour silhouette (bottom-right)
            val sierra = Path().apply {
                moveTo(w * 0.58f, h)
                cubicTo(w * 0.72f, h * 0.80f, w * 0.85f, h * 0.76f, w, h * 0.68f)
                lineTo(w, h)
                close()
            }
            drawPath(sierra, color = Color(0xFFD5D1C5).copy(alpha = 0.65f))
            drawPath(
                sierra,
                color = Color(0xFFB4B0A3).copy(alpha = 0.45f),
                style = Stroke(width = 2f)
            )

            // Fine architectural coordinate grid (represents cached offline vector tiles)
            val stepX = w / 10f
            val stepY = h / 8f
            for (i in 1..9) {
                drawLine(
                    color = Color(0xFFD3CFC4).copy(alpha = 0.45f),
                    start = Offset(i * stepX, 0f),
                    end = Offset(i * stepX, h),
                    strokeWidth = 1f
                )
            }
            for (j in 1..7) {
                drawLine(
                    color = Color(0xFFD3CFC4).copy(alpha = 0.45f),
                    start = Offset(0f, j * stepY),
                    end = Offset(w, j * stepY),
                    strokeWidth = 1f
                )
            }

            // Major urban blocks near Centro / República
            val blocks = listOf(
                Triple(0.36f, 0.48f, 0.16f to 0.12f),
                Triple(0.38f, 0.30f, 0.14f to 0.11f),
                Triple(0.54f, 0.22f, 0.18f to 0.12f),
                Triple(0.62f, 0.45f, 0.18f to 0.14f),
                Triple(0.18f, 0.58f, 0.13f to 0.13f)
            )
            blocks.forEach { (bx, by, bSize) ->
                drawRoundRect(
                    color = Color(0xFFE0DCD1),
                    topLeft = Offset(w * bx, h * by),
                    size = Size(w * bSize.first, h * bSize.second),
                    cornerRadius = CornerRadius(12f, 12f)
                )
            }

            // Arterial roads — Saltillo real layout inspiration
            val roadOuter = Color(0xFFD1CCC0)
            val roadInner = Color(0xFFFFFFFF)

            // Blvd. Venustiano Carranza (North-South spine)
            val vcPath = Path().apply {
                moveTo(w * 0.46f, h * 0.85f)
                quadraticTo(w * 0.47f, h * 0.50f, w * 0.56f, h * 0.24f)
                lineTo(w * 0.86f, h * 0.12f) // Toward Ramos Arizpe
            }
            drawPath(vcPath, roadOuter, style = Stroke(width = 16f, cap = StrokeCap.Round))
            drawPath(vcPath, roadInner, style = Stroke(width = 11f, cap = StrokeCap.Round))

            // Periférico Luis Echeverría (loop)
            val periPath = Path().apply {
                moveTo(w * 0.18f, h * 0.65f)
                cubicTo(w * 0.25f, h * 0.28f, w * 0.68f, h * 0.24f, w * 0.78f, h * 0.58f)
                cubicTo(w * 0.72f, h * 0.82f, w * 0.30f, h * 0.82f, w * 0.18f, h * 0.65f)
            }
            drawPath(periPath, roadOuter, style = Stroke(width = 12f, cap = StrokeCap.Round))
            drawPath(periPath, roadInner, style = Stroke(width = 8f, cap = StrokeCap.Round))

            // Blvd. Fundadores (East toward Arteaga)
            val fundPath = Path().apply {
                moveTo(w * 0.45f, h * 0.56f)
                quadraticTo(w * 0.68f, h * 0.58f, w * 0.92f, h * 0.76f)
            }
            drawPath(fundPath, roadOuter, style = Stroke(width = 13f, cap = StrokeCap.Round))
            drawPath(fundPath, roadInner, style = Stroke(width = 9f, cap = StrokeCap.Round))

            // Dashed active route Punto A -> Punto B
            if (fromZone != null && toZone != null && fromZone.id != toZone.id) {
                val pA = Offset(w * fromZone.mapX, h * fromZone.mapY)
                val pB = Offset(w * toZone.mapX, h * toZone.mapY)
                val mid = Offset((pA.x + pB.x) / 2f, minOf(pA.y, pB.y) - 34f)
                val routePath = Path().apply {
                    moveTo(pA.x, pA.y)
                    quadraticTo(mid.x, mid.y, pB.x, pB.y)
                }
                drawPath(
                    path = routePath,
                    color = CopperPrimary,
                    style = Stroke(
                        width = 8f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                    )
                )
                drawCircle(color = GraphiteDeep, radius = 12f, center = pA)
                drawCircle(color = Color.White, radius = 6f, center = pA)
                drawCircle(color = CopperPrimary, radius = 13f, center = pB)
                drawCircle(color = Color.White, radius = 5f, center = pB)
            }

            // Pulse ring around selected contractor pin
            val sel = contractors.firstOrNull { it.id == selectedContractorId }
            if (sel != null) {
                val center = Offset(w * sel.mapX, h * sel.mapY)
                val color = when (sel.availability) {
                    AvailabilityStatus.DISPONIBLE -> EmeraldVerified
                    AvailabilityStatus.AGENDA -> AgendaBlue
                    AvailabilityStatus.OCUPADO -> UnavailableGray
                }
                drawCircle(
                    color = color.copy(alpha = (1.5f - pulse).coerceIn(0f, 0.45f)),
                    radius = 22f * pulse,
                    center = center
                )
            }
        }

        // Zone labels (offline cached colonias)
        zones.forEach { zone ->
            val x = (widthDp * zone.mapX) - 34.dp
            val y = (heightDp * zone.mapY) + 10.dp
            Text(
                text = if (zone.isForeign) "↗ ${zone.name}" else zone.name,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (zone.isForeign) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 9.5.sp
                ),
                color = if (zone.isForeign) CopperDark else GraphiteMuted,
                maxLines = 1,
                modifier = Modifier
                    .offset(x = x.coerceIn(4.dp, widthDp - 78.dp), y = y.coerceIn(4.dp, heightDp - 20.dp))
                    .background(
                        Color.White.copy(alpha = 0.72f),
                        RoundedCornerShape(4.dp)
                    )
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }

        // Clickable contractor pins with 48.dp touch target centered on exact map coordinates
        contractors.forEach { pro ->
            val isSelected = pro.id == selectedContractorId
            val pinColor = when {
                pro.quarantined -> AlertCrimson
                pro.availability == AvailabilityStatus.DISPONIBLE -> EmeraldVerified
                pro.availability == AvailabilityStatus.AGENDA -> AgendaBlue
                else -> UnavailableGray
            }
            val pinX = (widthDp * pro.mapX) - 24.dp
            val pinY = (heightDp * pro.mapY) - 24.dp

            Box(
                modifier = Modifier
                    .offset(x = pinX.coerceIn(0.dp, widthDp - 48.dp), y = pinY.coerceIn(0.dp, heightDp - 48.dp))
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onContractorSelected(pro) }
                    .testTag("map_pin_${pro.id}"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 34.dp else 28.dp)
                        .shadow(if (isSelected) 6.dp else 2.dp, CircleShape)
                        .clip(CircleShape)
                        .background(pinColor)
                        .border(if (isSelected) 3.dp else 2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (pro.isArchitect) Icons.Rounded.Architecture else when (pro.trade.name) {
                            "PLOMERIA" -> Icons.Rounded.Plumbing
                            "ELECTRICIDAD" -> Icons.Rounded.Bolt
                            "PINTURA" -> Icons.Rounded.FormatPaint
                            "TABLAROCA" -> Icons.Rounded.Layers
                            "HERRERIA" -> Icons.Rounded.Handyman
                            else -> Icons.Rounded.Construction
                        },
                        contentDescription = "${pro.businessName} — ${pro.availability.label}",
                        tint = Color.White,
                        modifier = Modifier.size(if (isSelected) 18.dp else 15.dp)
                    )
                }
            }
        }

        // Top-left Saltillo offline map tile badge
        Surface(
            color = GraphiteDeep.copy(alpha = 0.88f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.OfflinePin,
                    contentDescription = "Mapa guardado offline",
                    tint = EmeraldBright,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (isOfflineCached) "Saltillo Offline · $mapVersion" else "Saltillo en vivo",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Bottom-left compact pin legend
        Surface(
            color = Color.White.copy(alpha = 0.94f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
                .border(1.dp, SubtleOutline, RoundedCornerShape(10.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(EmeraldVerified, "Hoy 2h")
                LegendDot(AgendaBlue, "Agenda")
                LegendDot(UnavailableGray, "Ocupado")
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = GraphiteDeep
        )
    }
}
