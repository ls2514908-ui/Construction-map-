package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainUiState

@Composable
fun ProfileReelsScreen(
    state: MainUiState,
    onSelectContractor: (String) -> Unit,
    onWhatsappClick: (String) -> Unit,
    onScheduleVisit: (ContractorProfile) -> Unit,
    onUploadMedia: (contractorId: String, isReel: Boolean, title: String, uri: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isProMode = state.role != AppRole.CLIENTE
    val pro = state.selectedContractor ?: state.contractors.firstOrNull()
    var subTab by remember(isProMode) { mutableIntStateOf(0) } // 0 = Reels, 1 = Portafolio, 2 = Estadísticas (Pro only)
    var showUploadDialog by remember { mutableStateOf(false) }
    var uploadIsReel by remember { mutableStateOf(true) }
    var uploadTitle by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri.toString()
        }
    }

    if (pro == null) return

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Profile Header (Instagram + Business Studio aesthetic)
        item {
            ArchitecturalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .border(2.5.dp, if (pro.quarantined) AlertCrimson else EmeraldVerified, CircleShape)
                    ) {
                        ProjectArtwork(
                            resKey = pro.avatarResKey,
                            contentDescription = pro.businessName,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = pro.businessName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = GraphiteDeep,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!pro.quarantined) {
                                Icon(Icons.Rounded.Verified, contentDescription = "Verificado", tint = EmeraldVerified, modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = "${pro.ownerName} · ${pro.trade.label}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = CopperDark
                        )
                        Text(
                            text = "${pro.zoneName}, Saltillo · Tel. ${pro.phone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = pro.bio,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GraphiteDeep
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Quick stats row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SoftStoneSurface)
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatCell(String.format("%.2f ★", pro.rating), "Reputación")
                    StatCell("${pro.completedWorks}", "Obras")
                    StatCell("${pro.reelViewsTotal / 1000}.${(pro.reelViewsTotal % 1000) / 100}k", "Vistas Reels")
                    StatCell("${pro.whatsappClicksTotal}", "Clics WA")
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Giant WhatsApp Directo + Agendar Cita
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onWhatsappClick(pro.id)
                            openWhatsApp(
                                context,
                                pro.whatsappDigits,
                                "Hola ${pro.ownerName}, te contacto desde Construction Map (Saltillo) para cotizar un trabajo de ${pro.trade.label}."
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .heightIn(min = 50.dp)
                            .testTag("whatsapp_direct_button")
                    ) {
                        Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("WhatsApp Directo", maxLines = 1)
                    }
                    Button(
                        onClick = { onScheduleVisit(pro) },
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("profile_schedule_button")
                    ) {
                        Icon(Icons.Rounded.Event, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Agendar Cita", maxLines = 1)
                    }
                }
            }
        }

        // Sub-tabs: Reels | Portafolio Verificado | Estadísticas Studio
        item {
            TabRow(
                selectedTabIndex = subTab,
                containerColor = PureSurface,
                contentColor = CopperPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, SubtleOutline, RoundedCornerShape(12.dp))
            ) {
                val visibleSubTabs = if (isProMode) {
                    listOf("Reels (${pro.reels.size})", "Portafolio", "Studio Stats")
                } else {
                    listOf("Reels (${pro.reels.size})", "Portafolio Verificado")
                }
                val safeSubTab = subTab.coerceIn(0, visibleSubTabs.lastIndex)
                visibleSubTabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = safeSubTab == idx,
                        onClick = { subTab = idx },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("profile_subtab_$idx")
                    )
                }
            }
        }

        when (if (isProMode) subTab else subTab.coerceIn(0, 1)) {
            0 -> {
                if (isProMode) {
                    item {
                        OutlinedButton(
                            onClick = {
                                uploadIsReel = true
                                uploadTitle = ""
                                pickedUri = null
                                showUploadDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("upload_reel_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Subir nuevo Reel / foto de obra (offline-first)")
                        }
                    }
                }
                if (pro.reels.isEmpty()) {
                    item {
                        EmptySectionCard(
                            icon = Icons.Rounded.VideoLibrary,
                            title = "Aún no hay Reels publicados",
                            subtitle = "Comparte avances cortos de obra en Saltillo para aumentar clics a WhatsApp."
                        )
                    }
                } else {
                    items(pro.reels, key = { it.id }) { reel ->
                        ReelShowcaseCard(reel = reel, ownerName = pro.businessName)
                    }
                }
            }
            1 -> {
                if (isProMode) {
                    item {
                        OutlinedButton(
                            onClick = {
                                uploadIsReel = false
                                uploadTitle = ""
                                pickedUri = null
                                showUploadDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Agregar foto de referencia al portafolio")
                        }
                    }
                }
                if (pro.portfolio.isEmpty()) {
                    item {
                        EmptySectionCard(
                            icon = Icons.Rounded.PhotoLibrary,
                            title = "Portafolio en construcción",
                            subtitle = "Las obras concluidas con cierre bilateral reciben automáticamente el sello 'Obra Verificada en App'."
                        )
                    }
                } else {
                    items(pro.portfolio, key = { it.id }) { item ->
                        PortfolioCard(item = item)
                    }
                }
            }
            2 -> {
                item {
                    ArchitecturalCard {
                        RevenueBarChart(metrics = pro.monthlyMetrics)
                    }
                }
                item {
                    ArchitecturalCard {
                        ReputationThermometer(rating = pro.rating, quarantined = pro.quarantined)
                    }
                }
                item {
                    ArchitecturalCard {
                        Text(
                            text = "Conversión Comercial (YouTube Studio)",
                            style = MaterialTheme.typography.titleSmall,
                            color = GraphiteDeep
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val totalQuoted = pro.monthlyMetrics.sumOf { it.quotedMxn }
                        val totalClosed = pro.monthlyMetrics.sumOf { it.closedMxn }
                        val closeRate = if (totalQuoted > 0) (totalClosed / totalQuoted * 100).toInt() else 0
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricMiniCard(
                                label = "Cotizado (6 m)",
                                value = formatMxnCompact(totalQuoted),
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniCard(
                                label = "Cerrado (6 m)",
                                value = formatMxnCompact(totalClosed),
                                accent = EmeraldVerified,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniCard(
                                label = "Tasa cierre",
                                value = "$closeRate%",
                                accent = CopperPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Vehículo registrado: ${pro.vehicle.label} (${formatMxnCompact(pro.vehicle.baseFee)} + $${pro.vehicle.perKmRate.toInt()}/km)",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showUploadDialog) {
        AlertDialog(
            onDismissRequest = { showUploadDialog = false },
            title = { Text(if (uploadIsReel) "Publicar Reel de obra" else "Agregar al portafolio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = uploadTitle,
                        onValueChange = { uploadTitle = it },
                        label = { Text("Descripción corta") },
                        placeholder = { Text("Ej. Colado en San Patricio") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (pickedUri != null) "Foto seleccionada ✓" else "Elegir foto de galería")
                    }
                    Text(
                        text = "Si no tienes señal, se guarda localmente en Room y se sincroniza automáticamente.",
                        style = MaterialTheme.typography.labelSmall,
                        color = GraphiteMuted
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUploadMedia(pro.id, uploadIsReel, uploadTitle, pickedUri)
                        showUploadDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary)
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUploadDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun StatCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
    }
}

@Composable
private fun ReelShowcaseCard(reel: ReelItem, ownerName: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(290.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, SubtleOutline, RoundedCornerShape(18.dp))
    ) {
        ProjectArtwork(
            resKey = reel.imageResKey,
            customUri = reel.customPhotoUri,
            contentDescription = reel.title,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                        startY = 180f
                    )
                )
        )
        Surface(
            color = GraphiteDeep.copy(alpha = 0.75f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text("${reel.durationSec}s · ${reel.zoneName}", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
        ) {
            Text(text = ownerName, style = MaterialTheme.typography.labelMedium, color = CopperContainer)
            Text(text = reel.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("👁 ${reel.views} vistas", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.9f))
                Text("❤ ${reel.likes} me gusta", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.9f))
            }
        }
    }
}

@Composable
private fun PortfolioCard(item: PortfolioItem) {
    ArchitecturalCard {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .clip(RoundedCornerShape(12.dp))
        ) {
            ProjectArtwork(
                resKey = item.imageResKey,
                customUri = item.customPhotoUri,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize()
            )
            StatusBadge(
                text = if (item.verifiedInApp) "Obra Verificada en App" else "Foto de Referencia",
                containerColor = if (item.verifiedInApp) EmeraldVerified else GraphiteDeep.copy(alpha = 0.8f),
                contentColor = Color.White,
                icon = if (item.verifiedInApp) Icons.Rounded.Verified else Icons.Rounded.Photo,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = item.title, style = MaterialTheme.typography.titleMedium, color = GraphiteDeep)
        Text(text = "${item.zoneName}, Saltillo · ${item.projectDate}", style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SoftStoneSurface)
                    .padding(8.dp)
            ) {
                Text("ANTES", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = GraphiteMuted)
                Text(item.beforeSummary, style = MaterialTheme.typography.bodySmall, color = GraphiteDeep)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(EmeraldContainer)
                    .padding(8.dp)
            ) {
                Text("DESPUÉS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = EmeraldVerified)
                Text(item.afterSummary, style = MaterialTheme.typography.bodySmall, color = GraphiteDeep)
            }
        }
    }
}

@Composable
private fun MetricMiniCard(
    label: String,
    value: String,
    accent: Color = GraphiteDeep,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SoftStoneSurface)
            .padding(10.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = GraphiteMuted)
        Text(text = value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = accent)
    }
}

@Composable
private fun EmptySectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    ArchitecturalCard(containerColor = SoftStoneSurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = GraphiteMuted, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = GraphiteDeep)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GraphiteMuted)
        }
    }
}
